package com.shyamstudio.celestcombatXtra.updates;

import com.shyamstudio.celestcombatXtra.configs.DedicatedModuleMaterials;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Remaps flattened legacy config paths to the current schema before {@link ConfigTextMerger} runs.
 */
public final class ConfigValueMigrator {

  private static final Set<String> DROPPED_KEYS = Set.of(
      "item_restrictions.disabled_items.enabled",
      "item_restrictions.cooldowned_items.enabled",
      "combat.item_restrictions.disabled_items.enabled",
      "combat.item_restrictions.cooldowned_items.enabled",
      "regearing.enabled",
      "combat.regearing.enabled",
      "explosive_controls.enabled",
      "harming.enabled"
  );

  private ConfigValueMigrator() {}

  public static Map<String, Object> migrate(Map<String, Object> userValues) {
    Map<String, Object> out = new LinkedHashMap<>(userValues);
    for (String dropped : DROPPED_KEYS) {
      out.remove(dropped);
    }

    migrateApplyWhen(out, "windcharge", "windcharge.in_combat_only");
    migrateApplyWhen(out, "spear_control", "spear_control.in_combat_only");
    migrateApplyWhen(out, "trident", "trident.cooldown.in_combat_only");
    migrateApplyWhen(out, "enderpearl", "enderpearl.cooldown.in_combat_only");

    migrateMaceApplyWhen(out);
    migrateDeathAnimationApplyWhen(out);
    migrateTridentCooldown(out);
    migrateEnderPearlCooldown(out);
    migrateWindchargeBlockUsage(out);
    migrateElytraTempBreak(out);
    migrateItemLimiterDurations(out);
    migrateTridentWorlds(out);
    migrateNestedItemRestrictions(out);
    stripDedicatedFromDisabledItems(out);
    migrateRegearingEnabled(out);

    return out;
  }

  private static void migrateRegearingEnabled(Map<String, Object> out) {
    Object enabled = out.remove("regearing.enabled");
    if (enabled == null) {
      enabled = out.remove("combat.regearing.enabled");
    }
    if (!Boolean.FALSE.equals(enabled)) {
      return;
    }
    out.put("regearing.block_enderchest", false);
    out.put("regearing.block_shulker_boxes", false);
    out.put("regearing.block_bundle_access", false);
  }

  private static void stripDedicatedFromDisabledItems(Map<String, Object> out) {
    stripDedicatedListKey(out, "item_restrictions.disabled_items.items");
    stripDedicatedListKey(out, "item_restrictions.disabled_items");
    stripDedicatedListKey(out, "combat.item_restrictions.disabled_items.items");
    stripDedicatedListKey(out, "combat.item_restrictions.disabled_items");
  }

  @SuppressWarnings("unchecked")
  private static void stripDedicatedListKey(Map<String, Object> out, String path) {
    Object raw = out.get(path);
    if (!(raw instanceof List<?> list)) {
      return;
    }
    List<Object> filtered = new ArrayList<>();
    for (Object item : list) {
      if (item == null) {
        continue;
      }
      String name = String.valueOf(item);
      if (DedicatedModuleMaterials.isDedicatedConfigName(name)) {
        continue;
      }
      filtered.add(item);
    }
    out.put(path, filtered);
  }

  private static void migrateNestedItemRestrictions(Map<String, Object> out) {
    Object master = out.get("item_restrictions.enabled");
    if (!(master instanceof Boolean masterOn) || masterOn) {
      return;
    }
    // master off: inner "enabled: true" misled admins — do not carry inner toggles forward
    out.remove("item_restrictions.disabled_items.enabled");
    out.remove("item_restrictions.cooldowned_items.enabled");
  }

  private static void migrateApplyWhen(Map<String, Object> out, String section, String legacyPath) {
    String target = section + ".apply_when";
    if (out.containsKey(target) || !out.containsKey(legacyPath)) {
      return;
    }
    boolean inCombatOnly = Boolean.TRUE.equals(out.get(legacyPath));
    out.put(target, inCombatOnly ? "in_combat" : "always");
    out.remove(legacyPath);
  }

  private static void migrateMaceApplyWhen(Map<String, Object> out) {
    if (out.containsKey("mace.apply_when")) {
      return;
    }
    if (!out.containsKey("mace.allow_out_of_combat")) {
      return;
    }
    boolean allow = Boolean.TRUE.equals(out.get("mace.allow_out_of_combat"));
    out.put("mace.apply_when", allow ? "always" : "in_combat");
  }

  private static void migrateDeathAnimationApplyWhen(Map<String, Object> out) {
    if (out.containsKey("death_animation.apply_when")) {
      return;
    }
    if (!out.containsKey("death_animation.only_player_kill")) {
      return;
    }
    boolean playerKill = Boolean.TRUE.equals(out.get("death_animation.only_player_kill"));
    out.put("death_animation.apply_when", playerKill ? "player_kill" : "always");
  }

  private static void migrateTridentCooldown(Map<String, Object> out) {
    if (!out.containsKey("trident.cooldown.duration") && out.containsKey("trident.cooldown.in_combat_only")) {
      // nested section only — duration merge handled elsewhere
    }
    if (out.containsKey("trident.cooldown.duration") && !out.containsKey("trident.cooldown")) {
      out.put("trident.cooldown", out.remove("trident.cooldown.duration"));
    }
    if (out.containsKey("trident.cooldown.enabled") && !out.containsKey("trident.enabled")) {
      out.put("trident.enabled", out.get("trident.cooldown.enabled"));
    }
  }

  private static void migrateEnderPearlCooldown(Map<String, Object> out) {
    if (out.containsKey("enderpearl.cooldown.duration") && !out.containsKey("enderpearl.cooldown")) {
      out.put("enderpearl.cooldown", out.remove("enderpearl.cooldown.duration"));
    }
    if (out.containsKey("enderpearl.cooldown.enabled") && !out.containsKey("enderpearl.enabled")) {
      out.put("enderpearl.enabled", out.get("enderpearl.cooldown.enabled"));
    }
  }

  private static void migrateWindchargeBlockUsage(Map<String, Object> out) {
    if (out.containsKey("windcharge.block_usage_when")) {
      return;
    }
    boolean in = Boolean.TRUE.equals(out.get("windcharge.cooldown.disable_in_combat"));
    boolean outOf = Boolean.TRUE.equals(out.get("windcharge.cooldown.disable_out_of_combat"));
    if (!in && !outOf) {
      return;
    }
    String when;
    if (in && outOf) {
      when = "always";
    } else if (in) {
      when = "in_combat";
    } else {
      when = "out_of_combat";
    }
    out.put("windcharge.block_usage_when", when);
  }

  private static void migrateElytraTempBreak(Map<String, Object> out) {
    if (out.containsKey("elytra.abuse_prevention.temp_break_duration")) {
      return;
    }
    Object sec = out.get("elytra.abuse_prevention.temp_break_duration_seconds");
    if (sec instanceof Number n) {
      out.put("elytra.abuse_prevention.temp_break_duration", n.intValue() + "s");
    }
  }

  private static void migrateItemLimiterDurations(Map<String, Object> out) {
    copyTicksAsDuration(out, "item_limiter.deny_message_cooldown_ticks", "item_limiter.deny_message_cooldown", 100);
    Object cooldown = out.remove("item_limiter.deny_message_cooldown");
    if (cooldown != null) {
      out.putIfAbsent("item_limiter.message_cooldown", cooldown);
    }
    Object drop = out.remove("item_limiter.drop_excess");
    if (drop != null) {
      out.putIfAbsent("item_limiter.excess", Boolean.FALSE.equals(drop) ? "DELETE" : "DROP");
    }
    // 1.4.5 checks items as they arrive, so the timed scan and its settings are gone
    for (String unused : List.of("scan_interval", "swap_grace", "grace_period", "players_per_tick", "message_interval")) {
      out.remove("item_limiter." + unused);
      out.remove("item_limiter." + unused + "_ticks");
    }
  }

  private static void copyTicksAsDuration(Map<String, Object> out, String ticksKey, String durationKey, int defaultTicks) {
    if (out.containsKey(durationKey) || !out.containsKey(ticksKey)) {
      return;
    }
    Object v = out.get(ticksKey);
    long ticks = v instanceof Number n ? n.longValue() : defaultTicks;
    out.put(durationKey, formatTickDuration(ticks));
    out.remove(ticksKey);
  }

  private static String formatTickDuration(long ticks) {
    if (ticks % 20 == 0) {
      return (ticks / 20) + "s";
    }
    return ticks + "t";
  }

  private static void migrateTridentWorlds(Map<String, Object> out) {
    if (out.containsKey("trident.worlds")) {
      return;
    }
    Set<String> toMove = new HashSet<>();
    String prefix = "trident.cooldown.worlds.";
    for (String key : out.keySet()) {
      if (key.startsWith(prefix)) {
        toMove.add(key);
      }
    }
    if (toMove.isEmpty()) {
      return;
    }
    Map<String, Object> worlds = new HashMap<>();
    for (String key : toMove) {
      worlds.put(key.substring(prefix.length()), out.remove(key));
    }
    out.put("trident.worlds", worlds);
  }

  @SuppressWarnings("unchecked")
  static void migrateCooldownEntryMaps(List<Map<?, ?>> entries) {
    if (entries == null) {
      return;
    }
    for (Map<?, ?> raw : entries) {
      if (!(raw instanceof Map)) {
        continue;
      }
      Map<String, Object> map = (Map<String, Object>) raw;
      if (!map.containsKey("apply_when") && map.containsKey("cooldown_out_of_combat")) {
        boolean outOfCombat = Boolean.TRUE.equals(map.get("cooldown_out_of_combat"));
        map.put("apply_when", outOfCombat ? "always" : "in_combat");
      }
    }
  }
}
