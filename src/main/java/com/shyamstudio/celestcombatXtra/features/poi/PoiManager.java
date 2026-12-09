package com.shyamstudio.celestcombatXtra.features.poi;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads POI definitions, tracks who is inside which POI, and drives enter/leave combat state.
 */
public final class PoiManager {

  public static final String BYPASS_PERMISSION = "celestcombatxtra.bypass.poi";

  private final CelestCombatPro plugin;
  private volatile boolean enabled;
  private volatile List<PoiDefinition> definitions = List.of();
  private final Map<UUID, String> activePoiByPlayer = new ConcurrentHashMap<>();
  private final Set<String> warnedMissingRegions = ConcurrentHashMap.newKeySet();

  public PoiManager(CelestCombatPro plugin) {
    this.plugin = plugin;
    reloadFromConfig();
  }

  public void reloadFromConfig() {
    warnedMissingRegions.clear();
    var config = plugin.getConfig();
    enabled = config.getBoolean("pois.enabled", false);

    // shared rules for every definition (geometry-only entries below)
    String sharedMode = config.contains("pois.command_block_mode")
        ? config.getString("pois.command_block_mode")
        : null;
    List<String> sharedBlocked = config.getStringList("pois.blocked_commands");
    List<String> sharedUnblocked = config.getStringList("pois.unblocked_commands");

    List<PoiDefinition> loaded = new ArrayList<>();
    ConfigurationSection defs = config.getConfigurationSection("pois.definitions");
    if (defs != null) {
      for (String id : defs.getKeys(false)) {
        ConfigurationSection sec = defs.getConfigurationSection(id);
        if (sec == null) {
          continue;
        }
        PoiDefinition parsed = parseDefinition(id, sec, sharedMode, sharedBlocked, sharedUnblocked);
        if (parsed != null) {
          loaded.add(parsed);
        }
      }
    }
    definitions = List.copyOf(loaded);
    plugin.debug("Loaded " + definitions.size() + " POI definition(s), enabled=" + enabled);
  }

  private PoiDefinition parseDefinition(
      String id,
      ConfigurationSection sec,
      String sharedMode,
      List<String> sharedBlocked,
      List<String> sharedUnblocked) {
    String name = sec.getString("name", id);
    String world = sec.getString("world");
    if (world == null || world.isBlank()) {
      plugin.getLogger().warning("[pois] Skipping '" + id + "': missing world");
      return null;
    }
    PoiDefinition.Type type = PoiDefinition.parseType(sec.getString("type"));
    if (type == null) {
      plugin.getLogger().warning("[pois] Skipping '" + id + "': type must be worldguard or cuboid");
      return null;
    }

    // shared defaults; optional per-definition override if someone needs one exception
    String mode = sec.contains("command_block_mode") ? sec.getString("command_block_mode") : sharedMode;
    List<String> blocked = sec.contains("blocked_commands")
        ? sec.getStringList("blocked_commands")
        : sharedBlocked;
    List<String> unblocked = sec.contains("unblocked_commands")
        ? sec.getStringList("unblocked_commands")
        : sharedUnblocked;

    if (type == PoiDefinition.Type.WORLDGUARD) {
      List<String> regions = sec.getStringList("regions");
      if (regions.isEmpty()) {
        plugin.getLogger().warning("[pois] Skipping '" + id + "': worldguard type needs regions list");
        return null;
      }
      if (!CelestCombatPro.hasWorldGuard) {
        plugin.getLogger().warning("[pois] Skipping '" + id + "': WorldGuard is not installed");
        return null;
      }
      for (String regionId : regions) {
        if (regionId == null || regionId.isBlank()) {
          continue;
        }
        if (!PoiWorldGuardMatcher.regionExists(world, regionId)
            && warnedMissingRegions.add(id + ":" + regionId)) {
          plugin.getLogger().warning("[pois] Region '" + regionId + "' for POI '" + id
              + "' was not found in world '" + world + "' (yet)");
        }
      }
      return PoiDefinition.worldGuard(id, name, world, regions, mode, blocked, unblocked);
    }

    ConfigurationSection min = sec.getConfigurationSection("min");
    ConfigurationSection max = sec.getConfigurationSection("max");
    if (min == null || max == null) {
      plugin.getLogger().warning("[pois] Skipping '" + id + "': cuboid needs min and max");
      return null;
    }
    return PoiDefinition.cuboid(
        id, name, world,
        min.getInt("x"), min.getInt("y"), min.getInt("z"),
        max.getInt("x"), max.getInt("y"), max.getInt("z"),
        mode, blocked, unblocked);
  }

  public boolean isEnabled() {
    return enabled;
  }

  public List<PoiDefinition> definitions() {
    return definitions;
  }

  public boolean isInPoiCombat(UUID uuid) {
    return uuid != null && activePoiByPlayer.containsKey(uuid);
  }

  public boolean isInPoiCombat(Player player) {
    return player != null && isInPoiCombat(player.getUniqueId());
  }

  public PoiDefinition getActivePoi(Player player) {
    if (player == null) {
      return null;
    }
    String id = activePoiByPlayer.get(player.getUniqueId());
    if (id == null) {
      return null;
    }
    for (PoiDefinition def : definitions) {
      if (def.id().equals(id)) {
        return def;
      }
    }
    return null;
  }

  public String getActivePoiId(UUID uuid) {
    return uuid == null ? null : activePoiByPlayer.get(uuid);
  }

  /** First matching POI in config order, or null. */
  public PoiDefinition resolvePoi(Location location) {
    if (!enabled || location == null || location.getWorld() == null) {
      return null;
    }
    for (PoiDefinition def : definitions) {
      if (!def.matchesWorld(location)) {
        continue;
      }
      if (def.type() == PoiDefinition.Type.CUBOID) {
        if (def.containsCuboid(location)) {
          return def;
        }
      } else if (def.type() == PoiDefinition.Type.WORLDGUARD) {
        if (CelestCombatPro.hasWorldGuard
            && PoiWorldGuardMatcher.isInAnyRegion(location, new HashSet<>(def.regionIds()))) {
          return def;
        }
      }
    }
    return null;
  }

  public void updatePlayerLocation(Player player) {
    if (player == null || !player.isOnline()) {
      return;
    }
    if (!enabled) {
      leavePoi(player);
      return;
    }
    if (player.hasPermission(BYPASS_PERMISSION)) {
      leavePoi(player);
      return;
    }

    PoiDefinition match = resolvePoi(player.getLocation());
    String currentId = activePoiByPlayer.get(player.getUniqueId());

    if (match == null) {
      if (currentId != null) {
        leavePoi(player);
      }
      return;
    }

    if (currentId == null) {
      enterPoi(player, match);
    } else if (!currentId.equals(match.id())) {
      leavePoi(player);
      enterPoi(player, match);
    }
  }

  private void enterPoi(Player player, PoiDefinition poi) {
    activePoiByPlayer.put(player.getUniqueId(), poi.id());
    CombatManager combat = plugin.getCombatManager();
    if (combat != null) {
      combat.onPoiEnter(player, poi);
    }
    plugin.debug(player.getName() + " entered POI " + poi.id());
  }

  private void leavePoi(Player player) {
    String removed = activePoiByPlayer.remove(player.getUniqueId());
    if (removed == null) {
      return;
    }
    CombatManager combat = plugin.getCombatManager();
    if (combat != null) {
      combat.onPoiLeave(player);
    }
    plugin.debug(player.getName() + " left POI " + removed);
  }

  public void clearPlayer(UUID uuid) {
    if (uuid != null) {
      activePoiByPlayer.remove(uuid);
    }
  }

  public void rescanOnlinePlayers() {
    for (Player player : Bukkit.getOnlinePlayers()) {
      updatePlayerLocation(player);
    }
    // players who were in a removed POI but still have a stale id
    for (UUID uuid : new HashSet<>(activePoiByPlayer.keySet())) {
      String id = activePoiByPlayer.get(uuid);
      boolean stillExists = false;
      for (PoiDefinition def : definitions) {
        if (def.id().equals(id)) {
          stillExists = true;
          break;
        }
      }
      if (!stillExists || !enabled) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
          leavePoi(player);
        } else {
          activePoiByPlayer.remove(uuid);
        }
      }
    }
  }

  public void shutdown() {
    activePoiByPlayer.clear();
  }

  public Map<String, Object> debugSnapshot() {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("enabled", enabled);
    map.put("definitions", definitions.size());
    map.put("activePlayers", activePoiByPlayer.size());
    return Collections.unmodifiableMap(map);
  }
}
