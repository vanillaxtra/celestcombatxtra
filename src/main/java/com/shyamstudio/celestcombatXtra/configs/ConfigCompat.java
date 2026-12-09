package com.shyamstudio.celestcombatXtra.configs;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Map;

/** Reads new config keys with fallbacks for legacy paths and booleans. */
public final class ConfigCompat {

  private ConfigCompat() {}

  public static ApplyWhen applyWhen(FileConfiguration config, String sectionPath, ApplyWhen fallback) {
    String applyPath = sectionPath + ".apply_when";
    if (config.contains(applyPath)) {
      return ApplyWhen.parse(config.getString(applyPath), fallback);
    }
    String inCombatOnlyPath = sectionPath + ".in_combat_only";
    if (config.contains(inCombatOnlyPath)) {
      boolean inCombatOnly = config.getBoolean(inCombatOnlyPath);
      return inCombatOnly ? ApplyWhen.IN_COMBAT : ApplyWhen.ALWAYS;
    }
    if ("mace".equals(sectionPath) || sectionPath.endsWith(".mace")) {
      String path = sectionPath.equals("mace") ? "mace.allow_out_of_combat" : sectionPath + ".allow_out_of_combat";
      if (config.contains(path)) {
        return config.getBoolean(path, true) ? ApplyWhen.ALWAYS : ApplyWhen.IN_COMBAT;
      }
    }
    return fallback;
  }

  public static ApplyWhen deathAnimationApplyWhen(FileConfiguration config) {
    if (config.contains("death_animation.apply_when")) {
      return ApplyWhen.parse(config.getString("death_animation.apply_when"), ApplyWhen.PLAYER_KILL);
    }
    if (config.getBoolean("death_animation.only_player_kill", true)) {
      return ApplyWhen.PLAYER_KILL;
    }
    return ApplyWhen.ALWAYS;
  }

  public static BlockUsageWhen blockUsageWhen(FileConfiguration config, String sectionPath) {
    String path = sectionPath + ".block_usage_when";
    if (config.contains(path)) {
      return BlockUsageWhen.parse(config.getString(path), BlockUsageWhen.NONE);
    }
    boolean inCombat = config.getBoolean(sectionPath + ".cooldown.disable_in_combat", false);
    boolean outOfCombat = config.getBoolean(sectionPath + ".cooldown.disable_out_of_combat", false);
    if (!sectionPath.contains("cooldown")) {
      inCombat = config.getBoolean(sectionPath + ".disable_in_combat", inCombat);
      outOfCombat = config.getBoolean(sectionPath + ".disable_out_of_combat", outOfCombat);
    }
    return BlockUsageWhen.fromLegacyBooleans(inCombat, outOfCombat);
  }

  public static ApplyWhen entryCooldownScope(Map<?, ?> raw, ApplyWhen fallback) {
    if (raw == null) {
      return fallback;
    }
    if (raw.containsKey("apply_when")) {
      return ApplyWhen.parse(String.valueOf(raw.get("apply_when")), fallback);
    }
    if (raw.containsKey("cooldown_out_of_combat")) {
      boolean outOfCombat = parseBool(raw.get("cooldown_out_of_combat"), true);
      return outOfCombat ? ApplyWhen.ALWAYS : ApplyWhen.IN_COMBAT;
    }
    if (raw.containsKey("in_combat_only")) {
      return parseBool(raw.get("in_combat_only"), false) ? ApplyWhen.IN_COMBAT : ApplyWhen.ALWAYS;
    }
    return fallback;
  }

  public static BlockUsageWhen entryBlockUsage(Map<?, ?> raw) {
    if (raw != null && raw.containsKey("block_usage_when")) {
      return BlockUsageWhen.parse(String.valueOf(raw.get("block_usage_when")), BlockUsageWhen.NONE);
    }
    boolean disableInCombat = raw != null && parseBool(raw.get("disable_in_combat"), false);
    boolean disableOutOfCombat = raw != null && parseBool(raw.get("disable_out_of_combat"), false);
    return BlockUsageWhen.fromLegacyBooleans(disableInCombat, disableOutOfCombat);
  }

  public static boolean sectionEnabled(FileConfiguration config, String sectionPath, boolean defaultEnabled) {
    if (config.contains(sectionPath + ".enabled")) {
      return config.getBoolean(sectionPath + ".enabled", defaultEnabled);
    }
    return defaultEnabled;
  }

  public static boolean enderPearlFeatureEnabled(FileConfiguration config) {
    if (config.contains("enderpearl.enabled")) {
      return config.getBoolean("enderpearl.enabled", true);
    }
    return config.getBoolean("enderpearl.cooldown.enabled",
        config.getBoolean("enderpearl_cooldown.enabled", true));
  }

  public static boolean tridentFeatureEnabled(FileConfiguration config) {
    if (config.contains("trident.enabled")) {
      return config.getBoolean("trident.enabled", true);
    }
    if (config.contains("trident.cooldown.enabled")) {
      return config.getBoolean("trident.cooldown.enabled", true);
    }
    return config.getBoolean("trident_cooldown.enabled", true);
  }

  public static String tridentCooldownDurationPath(FileConfiguration config) {
    Object flat = config.get("trident.cooldown");
    if (flat != null && !(flat instanceof org.bukkit.configuration.ConfigurationSection)) {
      return "trident.cooldown";
    }
    if (config.contains("trident.cooldown.duration")) {
      return "trident.cooldown.duration";
    }
    if (config.contains("trident_cooldown.duration")) {
      return "trident_cooldown.duration";
    }
    return "trident.cooldown";
  }

  public static String tridentWorldsPath(FileConfiguration config) {
    if (config.isConfigurationSection("trident.worlds")) {
      return "trident.worlds";
    }
    if (config.isConfigurationSection("trident.cooldown.worlds")) {
      return "trident.cooldown.worlds";
    }
    return "trident_cooldown.worlds";
  }

  public static String enderPearlWorldsPath(FileConfiguration config) {
    if (config.isConfigurationSection("enderpearl.worlds")) {
      return "enderpearl.worlds";
    }
    if (config.isConfigurationSection("enderpearl.cooldown.worlds")) {
      return "enderpearl.cooldown.worlds";
    }
    return "enderpearl_cooldown.worlds";
  }

  public static String enderPearlPath(String suffix, FileConfiguration config) {
    if ("duration".equals(suffix) && config.contains("enderpearl.cooldown")
        && !(config.get("enderpearl.cooldown") instanceof org.bukkit.configuration.ConfigurationSection)) {
      return "enderpearl.cooldown";
    }
    String nested = "enderpearl." + suffix;
    if (config.contains(nested) || config.isConfigurationSection(nested)) {
      return nested;
    }
    nested = "enderpearl.cooldown." + suffix;
    if (config.contains(nested) || config.isConfigurationSection(nested)) {
      return nested;
    }
    return "enderpearl_cooldown." + suffix;
  }

  public static long durationTicks(FileConfiguration config, TimeFormatter formatter,
      String durationPath, String legacyTicksPath, long defaultTicks) {
    if (config.contains(durationPath)) {
      Object v = config.get(durationPath);
      if (v instanceof Number n) {
        return n.longValue();
      }
      return formatter.parseTimeToTicks(String.valueOf(v), defaultTicks);
    }
    if (legacyTicksPath != null && config.contains(legacyTicksPath)) {
      return config.getLong(legacyTicksPath, defaultTicks);
    }
    return defaultTicks;
  }

  public static int durationTicksInt(FileConfiguration config, TimeFormatter formatter,
      String durationPath, String legacyTicksPath, int defaultTicks) {
    long ticks = durationTicks(config, formatter, durationPath, legacyTicksPath, defaultTicks);
    return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, ticks));
  }

  private static boolean parseBool(Object v, boolean defaultValue) {
    if (v instanceof Boolean b) {
      return b;
    }
    if (v instanceof String s) {
      if ("true".equalsIgnoreCase(s)) return true;
      if ("false".equalsIgnoreCase(s)) return false;
    }
    if (v != null) {
      return Boolean.parseBoolean(String.valueOf(v));
    }
    return defaultValue;
  }
}
