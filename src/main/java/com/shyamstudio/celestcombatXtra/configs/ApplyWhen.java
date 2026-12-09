package com.shyamstudio.celestcombatXtra.configs;

/**
 * When a rule or cooldown applies. Replaces scattered {@code in_combat_only},
 * {@code cooldown_out_of_combat}, and similar booleans.
 */
public enum ApplyWhen {
  ALWAYS,
  IN_COMBAT,
  OUT_OF_COMBAT,
  /** Death animations: only when killed by another player. */
  PLAYER_KILL;

  public static ApplyWhen parse(String raw, ApplyWhen fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    return switch (raw.trim().toLowerCase().replace('-', '_')) {
      case "always", "all" -> ALWAYS;
      case "in_combat", "combat", "tagged" -> IN_COMBAT;
      case "out_of_combat", "out_of_combat_only", "peaceful" -> OUT_OF_COMBAT;
      case "player_kill", "player_kills", "pvp_kill" -> PLAYER_KILL;
      default -> fallback;
    };
  }

  /** Whether cooldown/rule logic runs in the given combat state. */
  public boolean appliesWhile(boolean inCombat) {
    return switch (this) {
      case ALWAYS -> true;
      case IN_COMBAT -> inCombat;
      case OUT_OF_COMBAT -> !inCombat;
      case PLAYER_KILL -> true;
    };
  }
}
