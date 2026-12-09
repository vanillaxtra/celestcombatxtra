package com.shyamstudio.celestcombatXtra.features.poi;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;

import org.bukkit.Location;

import java.util.Set;

/** WorldGuard region membership for POI zones. */
final class PoiWorldGuardMatcher {

  private PoiWorldGuardMatcher() {}

  static boolean isInAnyRegion(Location location, Set<String> regionIds) {
    if (location == null || location.getWorld() == null || regionIds == null || regionIds.isEmpty()) {
      return false;
    }
    try {
      RegionManager manager = WorldGuard.getInstance().getPlatform()
          .getRegionContainer().get(BukkitAdapter.adapt(location.getWorld()));
      if (manager == null) {
        return false;
      }
      BlockVector3 pos = BlockVector3.at(location.getX(), location.getY(), location.getZ());
      ApplicableRegionSet set = manager.getApplicableRegions(pos);
      for (ProtectedRegion region : set) {
        if (regionIds.contains(region.getId())) {
          return true;
        }
      }
      return false;
    } catch (Throwable t) {
      return false;
    }
  }

  static boolean regionExists(String worldName, String regionId) {
    try {
      org.bukkit.World bukkitWorld = org.bukkit.Bukkit.getWorld(worldName);
      if (bukkitWorld == null) {
        return false;
      }
      RegionManager manager = WorldGuard.getInstance().getPlatform()
          .getRegionContainer().get(BukkitAdapter.adapt(bukkitWorld));
      return manager != null && manager.hasRegion(regionId);
    } catch (Throwable t) {
      return false;
    }
  }
}
