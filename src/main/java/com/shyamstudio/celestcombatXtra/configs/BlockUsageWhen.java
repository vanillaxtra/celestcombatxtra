package com.shyamstudio.celestcombatXtra.configs;

/** When item use is fully blocked (not just cooldown scope). */
public enum BlockUsageWhen {
  NONE,
  IN_COMBAT,
  OUT_OF_COMBAT,
  ALWAYS;

  public static BlockUsageWhen parse(String raw, BlockUsageWhen fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    return switch (raw.trim().toLowerCase().replace('-', '_')) {
      case "none", "never", "off" -> NONE;
      case "in_combat", "combat" -> IN_COMBAT;
      case "out_of_combat", "peaceful" -> OUT_OF_COMBAT;
      case "always", "both", "all" -> ALWAYS;
      default -> fallback;
    };
  }

  public static BlockUsageWhen fromLegacyBooleans(boolean disableInCombat, boolean disableOutOfCombat) {
    if (disableInCombat && disableOutOfCombat) {
      return ALWAYS;
    }
    if (disableInCombat) {
      return IN_COMBAT;
    }
    if (disableOutOfCombat) {
      return OUT_OF_COMBAT;
    }
    return NONE;
  }

  public boolean blocksWhile(boolean inCombat) {
    return switch (this) {
      case NONE -> false;
      case IN_COMBAT -> inCombat;
      case OUT_OF_COMBAT -> !inCombat;
      case ALWAYS -> true;
    };
  }
}
