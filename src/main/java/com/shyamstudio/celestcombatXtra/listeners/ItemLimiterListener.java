package com.shyamstudio.celestcombatXtra.listeners;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BundleMeta;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.configs.ConfigCompat;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimits;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimits.Limit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Caps how many of an item a player carries. Clicks and pickups are stopped at the source, so the extra stays where
 * it was. Everything else ({@code /give}, kits, other plugins) is caught by the slot change and trimmed a tick later.
 */
public final class ItemLimiterListener implements Listener {

  private record Settings(boolean enabled, boolean dropExcess, boolean excessMessages, long messageCooldownMs,
      boolean opBypasses, String bypassPermission, Map<String, Boolean> worlds) {
  }

  private final CelestCombatPro plugin;
  private final ItemLimits limits;
  private volatile Settings settings;
  private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
  private final Map<UUID, Map<String, Long>> lastMessage = new ConcurrentHashMap<>();

  public ItemLimiterListener(CelestCombatPro plugin) {
    this.plugin = plugin;
    this.limits = new ItemLimits(plugin);
    loadSettings();
  }

  public ItemLimits limits() {
    return limits;
  }

  /** Call after the config changes; new limits apply to items players already hold. */
  public void reloadLimits() {
    loadSettings();
    if (!settings.enabled()) return;
    for (Player player : plugin.getServer().getOnlinePlayers()) {
      Scheduler.runEntityTask(player, () -> enforce(player));
    }
  }

  private void loadSettings() {
    FileConfiguration config = plugin.getConfig();
    Map<String, Boolean> worlds = new HashMap<>();
    ConfigurationSection section = config.getConfigurationSection("item_limiter.worlds");
    if (section != null) {
      for (String world : section.getKeys(false)) worlds.put(world, section.getBoolean(world, true));
    }
    settings = new Settings(
        config.getBoolean("item_limiter.enabled", false),
        !"DELETE".equalsIgnoreCase(config.getString("item_limiter.excess", "DROP")),
        config.getBoolean("item_limiter.send_excess_messages", true),
        ConfigCompat.durationTicks(config, plugin.getTimeFormatter(), "item_limiter.message_cooldown", null, 100L) * 50L,
        config.getBoolean("item_limiter.op_bypasses", false),
        config.getString("item_limiter.bypass_permission", "celestcombatxtra.bypass.item_limit"),
        worlds);
    limits.reload();
  }

  private boolean applies(Player player) {
    Settings s = settings;
    if (!s.enabled() || limits.isEmpty()) return false;
    if (!s.worlds().getOrDefault(player.getWorld().getName(), true)) return false;
    // ops hold every permission, so they only skip limits when the config says so
    return player.isOp() ? !s.opBypasses() : !player.hasPermission(s.bypassPermission());
  }

  /** Returns true if the player is already at the limit for this material. */
  public boolean wouldExceedLimit(Player player, Material material, int addAmount) {
    if (player == null || material == null || addAmount <= 0 || !applies(player)) return false;
    Limit limit = limits.of(material);
    return limit != null && room(player, limit) == 0;
  }

  // ---- keeping items out ----

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onPickup(PlayerAttemptPickupItemEvent event) {
    Player player = event.getPlayer();
    Item entity = event.getItem();
    ItemStack stack = entity.getItemStack();
    Limit limit = limits.of(stack.getType());
    if (limit == null || !applies(player)) return;
    int room = room(player, limit);
    if (stack.getAmount() <= room) return;

    event.setCancelled(true);
    if (room == 0) {
      deny(player, limit);
      return;
    }
    // Taking part of a stack by hand skips the normal pickup event, so loot protection has to be asked here
    if (!new EntityPickupItemEvent(player, entity, stack.getAmount() - room).callEvent()) return;
    int taken = give(player, stack, room);
    if (taken == 0) return;
    entity.setItemStack(stack.asQuantity(stack.getAmount() - taken));
    player.playPickupItemAnimation(entity, taken);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onClick(InventoryClickEvent event) {
    if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null) return;
    boolean own = event.getRawSlot() >= event.getView().getTopInventory().getSize();
    boolean result = event.getSlotType() == InventoryType.SlotType.RESULT;
    boolean shift = event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY;
    ItemStack current = event.getCurrentItem();

    ItemStack incoming;
    ItemStack outgoing = null;
    int amount;
    if (own) {
      incoming = event.getCursor();
      switch (event.getAction()) {
        case PLACE_ONE -> amount = 1;
        case PLACE_ALL -> amount = incoming.getAmount();
        case PLACE_SOME -> amount = current == null ? incoming.getAmount()
            : Math.max(0, current.getMaxStackSize() - current.getAmount());
        case SWAP_WITH_CURSOR -> {
          amount = incoming.getAmount();
          outgoing = current;
        }
        default -> {
          return;
        }
      }
    } else {
      if (current == null || current.getType().isAir()) return;
      incoming = current;
      amount = current.getAmount();
      if (event.getClick() == ClickType.NUMBER_KEY) {
        outgoing = player.getInventory().getItem(event.getHotbarButton());
      } else if (event.getClick() == ClickType.SWAP_OFFHAND) {
        outgoing = player.getInventory().getItemInOffHand();
      } else if (shift && result) {
        amount *= maxRepeats(event.getInventory());
      } else if (!shift && !result) {
        return; // only onto the cursor; checked when it is put down
      }
    }

    Limit limit = limits.of(incoming.getType());
    if (limit == null || !applies(player)) return;
    if (outgoing != null && limits.of(outgoing.getType()) == limit) amount -= outgoing.getAmount();
    int room = room(player, limit);
    if (amount <= room) return;

    event.setCancelled(true);
    // Only real containers: in another plugin's menu this would hand out its display items
    if (shift && room > 0 && event.getSlotType() == InventoryType.SlotType.CONTAINER
        && event.getClickedInventory().getLocation() != null) {
      int taken = give(player, current, room);
      if (taken > 0) event.setCurrentItem(current.asQuantity(current.getAmount() - taken));
      return;
    }
    deny(player, limit);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onDrag(InventoryDragEvent event) {
    if (!(event.getWhoClicked() instanceof Player player)) return;
    Limit limit = limits.of(event.getOldCursor().getType());
    if (limit == null || !applies(player)) return;
    int topSize = event.getView().getTopInventory().getSize();
    int added = 0;
    for (Map.Entry<Integer, ItemStack> slot : event.getNewItems().entrySet()) {
      if (slot.getKey() < topSize) continue;
      ItemStack before = event.getView().getItem(slot.getKey());
      added += slot.getValue().getAmount() - (before == null || before.getType().isAir() ? 0 : before.getAmount());
    }
    if (added > room(player, limit)) {
      event.setCancelled(true);
      deny(player, limit);
    }
  }

  /** Most times one shift-click can repeat a craft or trade. */
  private static int maxRepeats(Inventory top) {
    if (top instanceof CraftingInventory crafting) {
      int smallest = 64;
      for (ItemStack ingredient : crafting.getMatrix()) {
        if (ingredient != null && !ingredient.getType().isAir()) smallest = Math.min(smallest, ingredient.getAmount());
      }
      return smallest;
    }
    if (top instanceof MerchantInventory merchant) {
      MerchantRecipe trade = merchant.getSelectedRecipe();
      if (trade != null) return Math.clamp(trade.getMaxUses() - trade.getUses(), 1, 64);
    }
    return 1;
  }

  /** Adds up to {@code amount} of the stack and returns how many really fitted. */
  private static int give(Player player, ItemStack stack, int amount) {
    int left = 0;
    for (ItemStack rest : player.getInventory().addItem(stack.asQuantity(amount)).values()) left += rest.getAmount();
    return amount - left;
  }

  // ---- trimming what got in anyway ----

  /** Fires for every inventory change whatever caused it, so it only looks at the new item. */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onSlotChange(PlayerInventorySlotChangeEvent event) {
    Material type = event.getNewItemStack().getType();
    if (type.isAir() || (limits.of(type) == null && !isBundle(type))) return;
    enforceSoon(event.getPlayer(), 1L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    enforceSoon(event.getPlayer(), 2L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onWorldChange(PlayerChangedWorldEvent event) {
    enforceSoon(event.getPlayer(), 1L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(PlayerQuitEvent event) {
    pending.remove(event.getPlayer().getUniqueId());
    lastMessage.remove(event.getPlayer().getUniqueId());
  }

  /** Waits for the action to finish: moving a stack changes two slots, one after the other. */
  private void enforceSoon(Player player, long delay) {
    if (!settings.enabled() || !pending.add(player.getUniqueId())) return;
    Scheduler.runEntityTaskLater(player, () -> {
      pending.remove(player.getUniqueId());
      enforce(player);
    }, delay);
  }

  private void enforce(Player player) {
    if (!player.isOnline() || player.isDead() || !applies(player)) return;
    PlayerInventory inventory = player.getInventory();
    Map<Limit, Integer> carried = new HashMap<>();
    for (ItemStack stack : inventory.getContents()) countInto(stack, carried);

    for (Map.Entry<Limit, Integer> entry : carried.entrySet()) {
      Limit limit = entry.getKey();
      if (entry.getValue() <= limit.amount()) continue;
      int[] excess = {count(player, limit) - limit.amount()};
      List<ItemStack> removed = new ArrayList<>();
      for (int slot : trimOrder(inventory.getSize())) {
        if (excess[0] <= 0) break;
        ItemStack before = inventory.getItem(slot);
        ItemStack after = trim(before, limit, excess, removed);
        if (after != before) inventory.setItem(slot, after);
      }
      if (removed.isEmpty()) continue;

      boolean drop = settings.dropExcess();
      if (drop) removed.forEach(stack -> player.getWorld().dropItemNaturally(player.getLocation(), stack));
      if (settings.excessMessages()) {
        message(player, limit, drop ? "item_limiter_excess_dropped" : "item_limiter_excess_removed");
      }
    }
  }

  /** Backpack from the end first, then the hotbar, then armor and offhand: what is in use goes last. */
  private static int[] trimOrder(int size) {
    int[] order = new int[size];
    int n = 0;
    for (int slot = 35; slot >= 0; slot--) order[n++] = slot;
    for (int slot = 36; slot < size; slot++) order[n++] = slot;
    return order;
  }

  /** Same reference = unchanged, null = the whole stack went. */
  private static ItemStack trim(ItemStack stack, Limit limit, int[] excess, List<ItemStack> removed) {
    if (stack == null || stack.getType().isAir() || excess[0] <= 0) return stack;
    if (limit.items().contains(stack.getType())) {
      int take = Math.min(excess[0], stack.getAmount());
      excess[0] -= take;
      removed.add(stack.asQuantity(take));
      return take == stack.getAmount() ? null : stack.asQuantity(stack.getAmount() - take);
    }
    if (!isBundle(stack.getType()) || !(stack.getItemMeta() instanceof BundleMeta bundle)) return stack;
    int before = excess[0];
    List<ItemStack> kept = new ArrayList<>();
    for (ItemStack inside : bundle.getItems()) {
      ItemStack left = trim(inside, limit, excess, removed);
      if (left != null) kept.add(left);
    }
    if (excess[0] == before) return stack;
    bundle.setItems(kept);
    ItemStack copy = stack.clone();
    copy.setItemMeta(bundle);
    return copy;
  }

  // ---- counting ----

  private int room(Player player, Limit limit) {
    return Math.max(0, limit.amount() - count(player, limit));
  }

  private int count(Player player, Limit limit) {
    Map<Limit, Integer> carried = new HashMap<>();
    for (ItemStack stack : player.getInventory().getContents()) countInto(stack, carried);
    return carried.getOrDefault(limit, 0);
  }

  private void countInto(ItemStack stack, Map<Limit, Integer> carried) {
    if (stack == null || stack.getType().isAir()) return;
    Limit limit = limits.of(stack.getType());
    if (limit != null) carried.merge(limit, stack.getAmount(), Integer::sum);
    if (isBundle(stack.getType()) && stack.getItemMeta() instanceof BundleMeta bundle) {
      for (ItemStack inside : bundle.getItems()) countInto(inside, carried);
    }
  }

  /** Every colour; the tag for them does not exist on the oldest supported versions. */
  private static boolean isBundle(Material type) {
    return type.name().endsWith("BUNDLE");
  }

  // ---- messages ----

  private void deny(Player player, Limit limit) {
    message(player, limit, "item_limiter_denied");
  }

  private void message(Player player, Limit limit, String key) {
    long now = System.currentTimeMillis();
    Map<String, Long> last = lastMessage.computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>());
    Long previous = last.get(limit.key());
    if (previous != null && now - previous < settings.messageCooldownMs()) return;
    last.put(limit.key(), now);
    plugin.getMessageService().sendMessage(player, key, Map.of(
        "limit", String.valueOf(limit.amount()),
        "material", limit.displayName()));
  }
}
