package com.shyamstudio.celestcombatXtra.features.itemlimit;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimits.Limit;
import com.shyamstudio.celestcombatXtra.listeners.ItemLimiterListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code /ccx itemLimit}: edit limits by clicking. Changes are saved at once and applied to players on close. */
public final class ItemLimitMenu implements Listener {

  public static final String PERMISSION = "celestcombatxtra.command.itemlimit";

  private static final int SIZE = 54;
  private static final int PER_PAGE = 45;
  private static final int SLOT_PREVIOUS = 45, SLOT_TOGGLE = 47, SLOT_HELP = 49, SLOT_EXCESS = 51, SLOT_NEXT = 53;
  private static final TextColor WHITE = TextColor.color(0xFFFFFF), TEXT = TextColor.color(0xAAAAAA),
      GREEN = TextColor.color(0x55FF55), RED = TextColor.color(0xFF5555), CYAN = TextColor.color(0x55FFFF);

  private static final class Holder implements InventoryHolder {
    private Inventory inventory;
    private List<String> keys = List.of();
    private int page;

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  private final CelestCombatPro plugin;
  private final ItemLimiterListener limiter;

  public ItemLimitMenu(CelestCombatPro plugin, ItemLimiterListener limiter) {
    this.plugin = plugin;
    this.limiter = limiter;
  }

  public void open(Player player) {
    Holder holder = new Holder();
    holder.inventory = Bukkit.createInventory(holder, SIZE, Component.text("Item Limits"));
    draw(holder);
    player.openInventory(holder.inventory);
    play(player, Sound.BLOCK_BARREL_OPEN, 0.6f);
  }

  public void closeAll() {
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) player.closeInventory();
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void onClick(InventoryClickEvent event) {
    if (!(event.getInventory().getHolder() instanceof Holder holder)) return;
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null) return;
    if (!player.hasPermission(PERMISSION)) {
      play(player, Sound.ENTITY_VILLAGER_NO, 0.7f);
      return;
    }
    if (event.getClick() == ClickType.DOUBLE_CLICK) return; // the two clicks already counted

    int slot = event.getRawSlot();
    if (slot >= SIZE) {
      add(player, holder, event.getCurrentItem());
    } else if (slot < PER_PAGE) {
      edit(player, holder, slot, event.getClick());
    } else {
      button(player, holder, slot);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void onDrag(InventoryDragEvent event) {
    if (event.getInventory().getHolder() instanceof Holder) event.setCancelled(true);
  }

  @EventHandler
  public void onClose(InventoryCloseEvent event) {
    if (event.getInventory().getHolder() instanceof Holder && plugin.isEnabled()) limiter.reloadLimits();
  }

  /** New limits start at what the admin carries, so nothing drops while they are still choosing a number. */
  private void add(Player player, Holder holder, ItemStack item) {
    if (item == null || item.getType().isAir()) return;
    if (limiter.limits().of(item.getType()) != null) {
      play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f);
      return;
    }
    int carried = 0;
    for (ItemStack stack : player.getInventory().getContents()) {
      if (stack != null && stack.getType() == item.getType()) carried += stack.getAmount();
    }
    limiter.limits().setAmount(item.getType(), carried);
    holder.page = (limiter.limits().all().size() - 1) / PER_PAGE;
    draw(holder);
    play(player, Sound.ENTITY_ITEM_FRAME_ADD_ITEM, 0.6f);
  }

  private void edit(Player player, Holder holder, int slot, ClickType click) {
    int index = holder.page * PER_PAGE + slot;
    if (index >= holder.keys.size()) return;
    Limit limit = limiter.limits().find(holder.keys.get(index));
    if (limit == null) { // removed by someone else meanwhile
      draw(holder);
      return;
    }
    int change = switch (click) {
      case LEFT -> 1;
      case RIGHT -> -1;
      case SHIFT_LEFT -> 10;
      case SHIFT_RIGHT -> -10;
      default -> 0;
    };
    if (click == ClickType.DROP) {
      limiter.limits().remove(limit);
      play(player, Sound.ENTITY_ITEM_BREAK, 0.7f);
    } else if (change == 0) {
      return;
    } else if (change < 0 && limit.amount() == 0) {
      play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f);
      return;
    } else {
      limiter.limits().setAmount(limit, limit.amount() + change);
      play(player, Sound.UI_BUTTON_CLICK, 0.5f);
    }
    draw(holder);
  }

  private void button(Player player, Holder holder, int slot) {
    switch (slot) {
      case SLOT_TOGGLE -> {
        boolean on = !plugin.getConfig().getBoolean("item_limiter.enabled", false);
        set("item_limiter.enabled", on);
        play(player, on ? Sound.BLOCK_STONE_BUTTON_CLICK_ON : Sound.BLOCK_STONE_BUTTON_CLICK_OFF, 0.6f);
      }
      case SLOT_EXCESS -> {
        set("item_limiter.excess", deletes() ? "DROP" : "DELETE");
        play(player, Sound.UI_BUTTON_CLICK, 0.5f);
      }
      case SLOT_PREVIOUS, SLOT_NEXT -> {
        int page = holder.page + (slot == SLOT_NEXT ? 1 : -1);
        if (page < 0 || page * PER_PAGE >= holder.keys.size()) return;
        holder.page = page;
        play(player, Sound.ITEM_BOOK_PAGE_TURN, 0.6f);
      }
      default -> {
        return;
      }
    }
    draw(holder);
  }

  private void set(String path, Object value) {
    plugin.getConfig().set(path, value);
    plugin.saveConfig();
  }

  private boolean deletes() {
    return "DELETE".equalsIgnoreCase(plugin.getConfig().getString("item_limiter.excess", "DROP"));
  }

  private void draw(Holder holder) {
    List<Limit> all = new ArrayList<>(limiter.limits().all());
    holder.keys = all.stream().map(Limit::key).toList();
    holder.page = Math.min(holder.page, Math.max(0, (all.size() - 1) / PER_PAGE));
    Inventory inv = holder.inventory;
    inv.clear();
    int first = holder.page * PER_PAGE;
    for (int i = first; i < Math.min(all.size(), first + PER_PAGE); i++) inv.setItem(i - first, icon(all.get(i)));

    ItemStack filler = named(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "));
    for (int slot = PER_PAGE; slot < SIZE; slot++) inv.setItem(slot, filler);
    if (holder.page > 0) inv.setItem(SLOT_PREVIOUS, named(Material.ARROW, Component.text("Previous page", WHITE)));
    if (first + PER_PAGE < all.size()) inv.setItem(SLOT_NEXT, named(Material.ARROW, Component.text("Next page", WHITE)));

    boolean on = plugin.getConfig().getBoolean("item_limiter.enabled", false);
    inv.setItem(SLOT_TOGGLE, named(on ? Material.LIME_DYE : Material.GRAY_DYE,
        Component.text("Item limiter: ", WHITE).append(Component.text(on ? "On" : "Off", on ? GREEN : RED))));
    boolean delete = deletes();
    inv.setItem(SLOT_EXCESS, named(delete ? Material.LAVA_BUCKET : Material.HOPPER,
        Component.text("Extra items: ", WHITE).append(delete
            ? Component.text("Deleted", RED) : Component.text("Dropped", GREEN)),
        Component.text(delete ? "Anything over the limit is gone for good." : "Anything over the limit lands at the player's feet.", TEXT)));
    inv.setItem(SLOT_HELP, named(Material.BOOK, Component.text("How to use", CYAN),
        Component.text("Click an item in your inventory to limit it.", TEXT),
        Component.text("Left click: +1 (Shift: +10)", TEXT),
        Component.text("Right click: -1 (Shift: -10)", TEXT),
        Component.text("Drop key: remove the limit", TEXT)));
  }

  private static ItemStack icon(Limit limit) {
    String name = limit.displayName();
    name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    List<Component> lore = new ArrayList<>();
    lore.add(limit.amount() == 0 ? Component.text("Not allowed", RED)
        : Component.text("Limit: ", TEXT).append(Component.text(limit.amount(), GREEN)));
    if (limit.group()) {
      lore.add(Component.text("Shared by " + limit.items().size() + " items:", TEXT));
      limit.items().stream().limit(6).forEach(item ->
          lore.add(Component.text("- " + item.getKey().getKey().replace('_', ' '), TEXT)));
      if (limit.items().size() > 6) lore.add(Component.text("- and " + (limit.items().size() - 6) + " more", TEXT));
    }
    ItemStack icon = named(limit.icon(), Component.text(name, WHITE), lore.toArray(Component[]::new));
    icon.setAmount(Math.clamp(limit.amount(), 1, 64));
    return icon;
  }

  private static ItemStack named(Material material, Component name, Component... lore) {
    ItemStack item = new ItemStack(material);
    item.editMeta(meta -> {
      meta.displayName(name.decoration(TextDecoration.ITALIC, false));
      meta.lore(List.of(lore).stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
      meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
    });
    return item;
  }

  private static void play(Player player, Sound sound, float volume) {
    player.playSound(player.getLocation(), sound, volume, 1f);
  }
}
