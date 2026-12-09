package com.shyamstudio.celestcombatXtra.listeners;

import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.CelestCombatXtra;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.cooldown.ItemCooldownManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/**
 * Vanilla forgets item cooldowns on respawn and rejoin (and the client can on world change),
 * while the plugin's own timers keep running. Without this, the hotbar shows a usable item
 * that the plugin then refuses. Re-sends every active cooldown as the vanilla sweep.
 */
public class ClientCooldownSyncListener implements Listener {

  private final CelestCombatXtra plugin;
  private final ItemCooldownManager itemCooldownManager;

  public ClientCooldownSyncListener(CelestCombatXtra plugin, ItemCooldownManager itemCooldownManager) {
    this.plugin = plugin;
    this.itemCooldownManager = itemCooldownManager;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    scheduleResync(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onRespawn(PlayerRespawnEvent event) {
    scheduleResync(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onWorldChange(PlayerChangedWorldEvent event) {
    scheduleResync(event.getPlayer());
  }

  private void scheduleResync(Player player) {
    if (!plugin.getConfig().getBoolean("client_cooldowns.resync", true)) return;
    // One tick later: the new player entity / client world must exist before cooldown packets land.
    Scheduler.runEntityTaskLater(player, () -> resync(player), 1L);
  }

  private void resync(Player player) {
    if (player == null || !player.isOnline()) return;

    CombatManager combat = plugin.getCombatManager();
    // Only re-send cooldowns that still apply: a client sweep also stops the client from using
    // the item, so showing one for an inactive cooldown (e.g. in-combat-only pearls after death)
    // would wrongly block it.
    if (combat.isEnderPearlOnCooldown(player)) {
      int t = combat.getRemainingEnderPearlCooldownTicks(player);
      if (t > 0) player.setCooldown(Material.ENDER_PEARL, t);
    }
    if (combat.isTridentOnCooldown(player)) {
      int t = combat.getRemainingTridentCooldownTicks(player);
      if (t > 0) player.setCooldown(Material.TRIDENT, t);
    }
    itemCooldownManager.resendClientCooldowns(player);
  }
}
