package com.shyamstudio.celestcombatXtra.features.poi;

import org.bukkit.Location;

import java.util.List;
import java.util.Locale;

/** Immutable POI zone: WorldGuard regions or world-bound cuboid. */
public final class PoiDefinition {

  public enum Type {
    WORLDGUARD,
    CUBOID
  }

  private final String id;
  private final String displayName;
  private final String worldName;
  private final Type type;
  private final List<String> regionIds;
  private final int minX;
  private final int minY;
  private final int minZ;
  private final int maxX;
  private final int maxY;
  private final int maxZ;
  private final String commandBlockMode;
  private final List<String> blockedCommands;
  private final List<String> unblockedCommands;

  private PoiDefinition(
      String id,
      String displayName,
      String worldName,
      Type type,
      List<String> regionIds,
      int minX,
      int minY,
      int minZ,
      int maxX,
      int maxY,
      int maxZ,
      String commandBlockMode,
      List<String> blockedCommands,
      List<String> unblockedCommands) {
    this.id = id;
    this.displayName = displayName;
    this.worldName = worldName;
    this.type = type;
    this.regionIds = List.copyOf(regionIds);
    this.minX = minX;
    this.minY = minY;
    this.minZ = minZ;
    this.maxX = maxX;
    this.maxY = maxY;
    this.maxZ = maxZ;
    this.commandBlockMode = commandBlockMode;
    this.blockedCommands = List.copyOf(blockedCommands);
    this.unblockedCommands = List.copyOf(unblockedCommands);
  }

  public static PoiDefinition worldGuard(
      String id,
      String displayName,
      String worldName,
      List<String> regionIds,
      String commandBlockMode,
      List<String> blockedCommands,
      List<String> unblockedCommands) {
    return new PoiDefinition(
        id, displayName, worldName, Type.WORLDGUARD, regionIds,
        0, 0, 0, 0, 0, 0,
        commandBlockMode, blockedCommands, unblockedCommands);
  }

  public static PoiDefinition cuboid(
      String id,
      String displayName,
      String worldName,
      int x1, int y1, int z1,
      int x2, int y2, int z2,
      String commandBlockMode,
      List<String> blockedCommands,
      List<String> unblockedCommands) {
    return new PoiDefinition(
        id, displayName, worldName, Type.CUBOID, List.of(),
        Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
        Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2),
        commandBlockMode, blockedCommands, unblockedCommands);
  }

  public String id() {
    return id;
  }

  public String displayName() {
    return displayName;
  }

  public String worldName() {
    return worldName;
  }

  public Type type() {
    return type;
  }

  public List<String> regionIds() {
    return regionIds;
  }

  /** null means inherit global combat.command_block_mode */
  public String commandBlockMode() {
    return commandBlockMode;
  }

  public List<String> blockedCommands() {
    return blockedCommands;
  }

  public List<String> unblockedCommands() {
    return unblockedCommands;
  }

  public boolean matchesWorld(Location location) {
    if (location == null || location.getWorld() == null) {
      return false;
    }
    return worldName.equalsIgnoreCase(location.getWorld().getName());
  }

  public boolean containsCuboid(Location location) {
    if (!matchesWorld(location) || type != Type.CUBOID) {
      return false;
    }
    int x = location.getBlockX();
    int y = location.getBlockY();
    int z = location.getBlockZ();
    return x >= minX && x <= maxX
        && y >= minY && y <= maxY
        && z >= minZ && z <= maxZ;
  }

  public static Type parseType(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT).replace('-', '_')) {
      case "worldguard", "wg", "region", "regions" -> Type.WORLDGUARD;
      case "cuboid", "box", "bounds", "range" -> Type.CUBOID;
      default -> null;
    };
  }
}
