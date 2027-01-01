package com.shyamstudio.celestcombatXtra.listeners;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.features.poi.PoiManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks players entering/leaving POI zones (throttled move checks). */
public final class PoiCombatListener implements Listener {

  private static final long MOVE_THROTTLE_MS = 250L;

  private final CelestCombatPro plugin;
  private final Map<UUID, Long> lastCheckMs = new ConcurrentHashMap<>();

  public PoiCombatListener(CelestCombatPro plugin) {
    this.plugin = plugin;
    // Catches what the throttled move event misses: stopping right at the edge, riding in, respawning inside
    Scheduler.runTaskTimer(() -> {
      PoiManager manager = poiManager();
      if (manager == null || !manager.isEnabled()) {
        return;
      }
      for (Player player : plugin.getServer().getOnlinePlayers()) {
        Scheduler.runEntityTask(player, () -> manager.updatePlayerLocation(player));
      }
    }, 20L, 20L);
  }

  private PoiManager poiManager() {
    return plugin.getPoiManager();
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onMove(PlayerMoveEvent event) {
    Location from = event.getFrom();
    Location to = event.getTo();
    if (to == null) {
      return;
    }
    if (from.getBlockX() == to.getBlockX()
        && from.getBlockY() == to.getBlockY()
        && from.getBlockZ() == to.getBlockZ()
        && from.getWorld() == to.getWorld()) {
      return;
    }
    Player player = event.getPlayer();
    long now = System.currentTimeMillis();
    Long last = lastCheckMs.get(player.getUniqueId());
    if (last != null && now - last < MOVE_THROTTLE_MS) {
      return;
    }
    lastCheckMs.put(player.getUniqueId(), now);
    PoiManager manager = poiManager();
    if (manager != null) {
      manager.updatePlayerLocation(player);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onTeleport(PlayerTeleportEvent event) {
    Player player = event.getPlayer();
    lastCheckMs.put(player.getUniqueId(), System.currentTimeMillis());
    PoiManager manager = poiManager();
    if (manager == null) {
      return;
    }
    Scheduler.runEntityTaskLater(player, () -> {
      if (player.isOnline()) {
        manager.updatePlayerLocation(player);
      }
    }, 1L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    Player player = event.getPlayer();
    PoiManager manager = poiManager();
    if (manager == null) {
      return;
    }
    Scheduler.runEntityTaskLater(player, () -> {
      if (player.isOnline()) {
        manager.updatePlayerLocation(player);
      }
    }, 5L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(PlayerQuitEvent event) {
    UUID uuid = event.getPlayer().getUniqueId();
    lastCheckMs.remove(uuid);
    PoiManager manager = poiManager();
    if (manager == null) {
      return;
    }
    // clear after quit/punish handlers have read isInCombat
    Scheduler.runTaskLater(() -> manager.clearPlayer(uuid), 1L);
  }
}
