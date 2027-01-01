package com.shyamstudio.celestcombatXtra.listeners;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.api.events.CombatEndEvent;
import com.shyamstudio.celestcombatXtra.api.events.CombatEvent;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Elytra combat rules live under the top-level {@code elytra:} config section.
 * <p>
 * Blocks starting glide and firework boosts while in combat (when enabled). Optional
 * {@code abuse_prevention} can unequip the elytra after repeated tries; if inventory is
 * full, either temporarily max durability ({@code TEMP_BREAK}) or {@code DROP} at feet.
 */
public final class ElytraCombatAbuseListener implements Listener {

  private final CelestCombatPro plugin;
  private final CombatManager combatManager;

  private final Map<UUID, Integer> strikes = new ConcurrentHashMap<>();
  private final Map<UUID, Scheduler.Task> pendingRestoreTasks = new ConcurrentHashMap<>();
  /** Real damage of an elytra we broke for a while. On the item itself, so it can be repaired wherever it ends up. */
  private final NamespacedKey savedDamageKey;

  public ElytraCombatAbuseListener(CelestCombatPro plugin, CombatManager combatManager) {
    this.plugin = plugin;
    this.combatManager = combatManager;
    this.savedDamageKey = new NamespacedKey(plugin, "elytra_real_damage");
  }

  /** True if the new {@code elytra:} block exists in config (saved default or user-added). */
  private boolean usesNewElytraConfig() {
    return plugin.getConfig().get("elytra") != null;
  }

  private boolean isElytraModuleEnabled() {
    if (usesNewElytraConfig()) {
      return plugin.getConfig().getBoolean("elytra.enabled", true);
    }
    // Legacy: combat.item_restrictions.elytra_abuse.enabled
    return plugin.getConfig().getBoolean("combat.item_restrictions.elytra_abuse.enabled", true);
  }

  private boolean isAbusePreventionEnabled() {
    if (usesNewElytraConfig()) {
      return plugin.getConfig().getBoolean("elytra.abuse_prevention.enabled", true);
    }
    return plugin.getConfig().getBoolean("combat.item_restrictions.elytra_abuse.enabled", true);
  }

  private int strikesBeforeAction() {
    if (usesNewElytraConfig()) {
      return Math.max(1, plugin.getConfig().getInt("elytra.abuse_prevention.strikes_before_action", 2));
    }
    return Math.max(1, plugin.getConfig().getInt("combat.item_restrictions.elytra_abuse.strikes_before_action", 2));
  }

  private int tempBreakSeconds() {
    if (usesNewElytraConfig()) {
      if (plugin.getConfig().contains("elytra.abuse_prevention.temp_break_duration")) {
        long ticks = plugin.getTimeFormatter().parseTimeToTicks(
            plugin.getConfig().getString("elytra.abuse_prevention.temp_break_duration", "10s"), 200L);
        return (int) Math.max(1L, ticks / 20L);
      }
      return plugin.getConfig().getInt("elytra.abuse_prevention.temp_break_duration_seconds", 30);
    }
    return plugin.getConfig().getInt("combat.item_restrictions.elytra_abuse.temp_break_duration_seconds", 30);
  }

  private FullInventoryAction fullInventoryAction() {
    if (usesNewElytraConfig()) {
      String raw = plugin.getConfig().getString("elytra.abuse_prevention.full_inventory_action", "TEMP_BREAK");
      if (raw != null && raw.trim().equalsIgnoreCase("DROP")) {
        return FullInventoryAction.DROP;
      }
    }
    return FullInventoryAction.TEMP_BREAK;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onCombatEnter(CombatEvent event) {
    if (!event.wasAlreadyInCombat()) {
      strikes.remove(event.getPlayer().getUniqueId());
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onCombatEnd(CombatEndEvent event) {
    strikes.remove(event.getPlayer().getUniqueId());
  }

  // Before the combat log punishment (HIGHEST) drops the inventory
  @EventHandler(priority = EventPriority.LOWEST)
  public void onQuit(PlayerQuitEvent event) {
    strikes.remove(event.getPlayer().getUniqueId());
    endTempBreak(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void onDeath(PlayerDeathEvent event) {
    event.getDrops().forEach(this::repair);
    endTempBreak(event.getPlayer());
  }

  /** After a crash the repair never ran. */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    endTempBreak(event.getPlayer());
  }

  /** The broken elytra was dropped or stored during the penalty and comes back after it. */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onSlotChange(PlayerInventorySlotChangeEvent event) {
    if (event.getNewItemStack().getType() != Material.ELYTRA || savedDamage(event.getNewItemStack()) == null) return;
    Player player = event.getPlayer();
    if (pendingRestoreTasks.containsKey(player.getUniqueId())) return;
    Scheduler.runEntityTaskLater(player, () -> {
      if (!pendingRestoreTasks.containsKey(player.getUniqueId())) endTempBreak(player);
    }, 1L);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onToggleGlide(EntityToggleGlideEvent event) {
    if (!isFeatureEnabled()) return;
    if (!(event.getEntity() instanceof Player player)) return;
    if (!event.isGliding()) return;
    if (!combatManager.isInCombat(player)) return;
    if (!playerWearsElytra(player)) return;

    event.setCancelled(true);
    UseCooldowns.applyUseCooldownIfKnown(player, Material.ELYTRA);
    sendBlockedActionBar(player);
    handleStrike(player);
  }

  // Clicks in the air arrive already "cancelled", so look at the item result instead
  @EventHandler(priority = EventPriority.HIGH)
  public void onFireworkBoost(PlayerInteractEvent event) {
    if (!isFeatureEnabled() || event.useItemInHand() == Event.Result.DENY) return;
    if (UseCooldowns.clicksBlockNotItem(event)) return;
    Action action = event.getAction();
    if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

    Player player = event.getPlayer();
    if (!combatManager.isInCombat(player)) return;

    ItemStack item = event.getItem();
    if (item == null || item.getType() != Material.FIREWORK_ROCKET) return;
    if (!playerWearsElytra(player)) return;

    event.setCancelled(true);
    UseCooldowns.applyUseCooldownIfKnown(player, Material.FIREWORK_ROCKET);
    sendBlockedActionBar(player);
    handleStrike(player);
  }

  private boolean isFeatureEnabled() {
    return isElytraModuleEnabled();
  }

  private void handleStrike(Player player) {
    if (!isAbusePreventionEnabled()) return;

    UUID id = player.getUniqueId();
    if (!combatManager.isInCombat(player)) {
      strikes.remove(id);
      return;
    }

    int max = strikesBeforeAction();
    int n = strikes.merge(id, 1, Integer::sum);
    if (n < max) {
      return;
    }

    strikes.remove(id);
    applyElytraPenalty(player);
  }

  private void applyElytraPenalty(Player player) {
    PlayerInventory inv = player.getInventory();
    ItemStack chest = inv.getChestplate();
    if (chest == null || chest.getType() != Material.ELYTRA) return;

    if (tryMoveElytraToInventory(player, inv, chest)) {
      player.setGliding(false);
      sendPenaltyMessage(player, "elytra_removed_combat_abuse", Map.of());
      return;
    }

    player.setGliding(false);

    if (fullInventoryAction() == FullInventoryAction.DROP) {
      cancelPendingRestore(player.getUniqueId());
      ItemStack drop = chest.clone();
      repair(drop);
      inv.setChestplate(null);
      player.getWorld().dropItemNaturally(player.getLocation(), drop);
      player.updateInventory();
      sendPenaltyMessage(player, "elytra_dropped_combat_abuse", Map.of());
      return;
    }

    if (!breakForNow(chest)) {
      return;
    }
    pendingRestoreTasks.computeIfPresent(player.getUniqueId(), (id, old) -> {
      old.cancel();
      return old;
    });
    int seconds = tempBreakSeconds();
    long delayTicks = Math.max(1L, seconds * 20L);

    Map<String, String> ph = Map.of("seconds", String.valueOf(seconds));
    sendPenaltyMessage(player, "elytra_temp_broken_combat_abuse", ph);

    pendingRestoreTasks.put(player.getUniqueId(),
        Scheduler.runEntityTaskLater(player, () -> endTempBreak(player), delayTicks));
    inv.setChestplate(chest);
    player.updateInventory();
  }

  private boolean tryMoveElytraToInventory(Player player, PlayerInventory inv, ItemStack elytraOnChest) {
    ItemStack clone = elytraOnChest.clone();
    inv.setChestplate(null);

    HashMap<Integer, ItemStack> leftover = inv.addItem(clone);
    if (!leftover.isEmpty()) {
      inv.setChestplate(elytraOnChest);
      return false;
    }
    player.updateInventory();
    return true;
  }

  /** Repairs every elytra this player holds that was only broken for a while. */
  private void endTempBreak(Player player) {
    cancelPendingRestore(player.getUniqueId());
    PlayerInventory inv = player.getInventory();
    for (int i = 0; i < inv.getSize(); i++) {
      ItemStack item = inv.getItem(i);
      if (repair(item)) inv.setItem(i, item);
    }
    ItemStack cursor = player.getItemOnCursor();
    if (repair(cursor)) player.setItemOnCursor(cursor);
  }

  private void cancelPendingRestore(UUID uuid) {
    Scheduler.Task t = pendingRestoreTasks.remove(uuid);
    if (t != null) {
      t.cancel();
    }
  }

  private Integer savedDamage(ItemStack item) {
    return item == null || item.getType() != Material.ELYTRA || !item.hasItemMeta() ? null
        : item.getItemMeta().getPersistentDataContainer().get(savedDamageKey, PersistentDataType.INTEGER);
  }

  private boolean breakForNow(ItemStack elytra) {
    if (!(elytra.getItemMeta() instanceof Damageable meta)) return false;
    if (savedDamage(elytra) == null) {
      meta.getPersistentDataContainer().set(savedDamageKey, PersistentDataType.INTEGER, meta.getDamage());
    }
    meta.setDamage(Material.ELYTRA.getMaxDurability());
    elytra.setItemMeta(meta);
    return true;
  }

  private boolean repair(ItemStack item) {
    Integer damage = savedDamage(item);
    if (damage == null || !(item.getItemMeta() instanceof Damageable meta)) return false;
    meta.getPersistentDataContainer().remove(savedDamageKey);
    meta.setDamage(damage);
    item.setItemMeta(meta);
    return true;
  }

  private boolean playerWearsElytra(Player player) {
    ItemStack chest = player.getInventory().getChestplate();
    return chest != null && chest.getType() == Material.ELYTRA;
  }

  private void sendBlockedActionBar(Player player) {
    Map<String, String> placeholders = new HashMap<>();
    placeholders.put("player", player.getName());
    placeholders.put("item", "Elytra");
    plugin.getMessageService().sendMessage(player, "item_use_blocked_in_combat", placeholders);
  }

  private void sendPenaltyMessage(Player player, String key, Map<String, String> placeholders) {
    if (player == null) return;
    plugin.getMessageService().sendMessage(player, key, placeholders);
  }

  private enum FullInventoryAction {
    TEMP_BREAK,
    DROP
  }
}
