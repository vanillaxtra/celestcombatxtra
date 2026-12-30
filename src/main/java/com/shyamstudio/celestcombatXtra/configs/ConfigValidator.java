package com.shyamstudio.celestcombatXtra.configs;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.features.itemlimit.ItemLimits;
import com.shyamstudio.celestcombatXtra.listeners.EnchantLimiterListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ConfigValidator {

  private ConfigValidator() {}

  public static List<String> collectIssues(CelestCombatPro plugin) {
    List<String> issues = new ArrayList<>();
    FileConfiguration config = plugin.getConfig();

    if (config.getBoolean("safezone_protection.enabled", false) && !CelestCombatPro.hasWorldGuard) {
      issues.add("safezone_protection.enabled is true but WorldGuard is not installed");
    }
    if (config.getBoolean("claim_protection.enabled", false)) {
      String backend = config.getString("claim_protection.backend", "auto").toLowerCase(Locale.ROOT);
      if ("griefprevention".equals(backend) && !CelestCombatPro.hasGriefPrevention) {
        issues.add("claim_protection.backend is griefprevention but GriefPrevention is missing");
      } else if ("lands".equals(backend) && !CelestCombatPro.hasLands) {
        issues.add("claim_protection.backend is lands but Lands is missing");
      } else if ("auto".equals(backend) && !CelestCombatPro.hasGriefPrevention && !CelestCombatPro.hasLands) {
        issues.add("claim_protection.enabled is true but no claim plugin was found");
      }
    }
    if (config.getBoolean("husksync.enabled", false) && !CelestCombatPro.hasHuskSync) {
      issues.add("husksync.enabled is true but HuskSync is not installed");
    }

    warnUnknownWorlds(config, "newbie_protection.worlds", issues);
    warnUnknownWorlds(config, "safezone_protection.worlds", issues);
    warnUnknownWorlds(config, "claim_protection.worlds", issues);
    warnUnknownWorlds(config, "enchant_limiter.worlds", issues);
    warnUnknownWorlds(config, "item_limiter.worlds", issues);
    warnUnknownWorlds(config, "trident.worlds", issues);
    warnUnknownWorlds(config, "trident.cooldown.worlds", issues);
    warnUnknownWorlds(config, "enderpearl.worlds", issues);
    warnUnknownWorlds(config, "enderpearl.cooldown.worlds", issues);

    checkReservedCooldownMaterials(config, issues);
    checkReservedDisabledMaterials(config, issues);
    checkBarrierMaterial(config, "safezone_protection.barrier_material", issues);
    checkBarrierMaterial(config, "claim_protection.barrier_material", issues);

    if (config.getBoolean("kill_rewards.enabled", false)) {
      List<String> commands = config.getStringList("kill_rewards.commands");
      if (commands == null || commands.isEmpty()) {
        issues.add("kill_rewards.enabled is true but commands list is empty");
      }
    }

    checkEnchantLimits(config, issues);
    checkItemLimits(config, issues);
    checkPois(config, issues);

    return issues;
  }

  private static void checkEnchantLimits(FileConfiguration config, List<String> issues) {
    if (!config.getBoolean("enchant_limiter.enabled", false)) {
      return;
    }
    ConfigurationSection limits = config.getConfigurationSection("enchant_limiter.limits");
    if (limits == null || limits.getKeys(false).isEmpty()) {
      issues.add("enchant_limiter.enabled is true but enchant_limiter.limits is empty");
      return;
    }
    for (String key : limits.getKeys(false)) {
      if (EnchantLimiterListener.parseEnchantment(key) == null) {
        issues.add("enchant_limiter.limits has unknown enchantment '" + key + "' (use ids like sharpness)");
      } else if (!limits.isInt(key)) {
        issues.add("enchant_limiter.limits." + key + " must be a whole number");
      }
    }
  }

  private static void checkItemLimits(FileConfiguration config, List<String> issues) {
    if (!config.getBoolean("item_limiter.enabled", false)) {
      return;
    }
    if (ItemLimits.parse(config.getConfigurationSection(ItemLimits.PATH), issues).isEmpty()) {
      issues.add("item_limiter.enabled is true but it has no usable limits (add some with /ccx itemLimit)");
    }
    String excess = config.getString("item_limiter.excess", "DROP");
    if (!"DROP".equalsIgnoreCase(excess) && !"DELETE".equalsIgnoreCase(excess)) {
      issues.add("item_limiter.excess must be DROP or DELETE, not '" + excess + "'");
    }
  }

  private static void checkPois(FileConfiguration config, List<String> issues) {
    if (!config.getBoolean("pois.enabled", false)) {
      return;
    }
    ConfigurationSection defs = config.getConfigurationSection("pois.definitions");
    if (defs == null || defs.getKeys(false).isEmpty()) {
      issues.add("pois.enabled is true but pois.definitions is empty");
      return;
    }
    boolean needsWg = false;
    for (String id : defs.getKeys(false)) {
      ConfigurationSection sec = defs.getConfigurationSection(id);
      if (sec == null) {
        issues.add("pois.definitions." + id + " is not a section");
        continue;
      }
      String world = sec.getString("world");
      if (world == null || world.isBlank()) {
        issues.add("pois.definitions." + id + " is missing world");
      } else if (Bukkit.getWorld(world) == null) {
        issues.add("pois.definitions." + id + " world '" + world + "' does not exist on this server");
      }
      String typeRaw = sec.getString("type", "");
      String type = typeRaw.toLowerCase(Locale.ROOT);
      if ("worldguard".equals(type) || "wg".equals(type)) {
        needsWg = true;
        List<String> regions = sec.getStringList("regions");
        if (regions == null || regions.isEmpty()) {
          issues.add("pois.definitions." + id + " (worldguard) needs a non-empty regions list");
        }
      } else if ("cuboid".equals(type) || "box".equals(type) || "bounds".equals(type)) {
        ConfigurationSection min = sec.getConfigurationSection("min");
        ConfigurationSection max = sec.getConfigurationSection("max");
        if (min == null || max == null) {
          issues.add("pois.definitions." + id + " (cuboid) needs min and max sections");
        }
      } else if (!typeRaw.isBlank()) {
        issues.add("pois.definitions." + id + " has unknown type '" + typeRaw + "' (use worldguard or cuboid)");
      } else {
        issues.add("pois.definitions." + id + " is missing type");
      }
    }
    if (needsWg && !CelestCombatPro.hasWorldGuard) {
      issues.add("pois has worldguard definitions but WorldGuard is not installed");
    }
  }

  public static void logIssues(CelestCombatPro plugin, List<String> issues) {
    for (String issue : issues) {
      plugin.getLogger().warning("[config] " + issue);
    }
  }

  private static void warnUnknownWorlds(FileConfiguration config, String path, List<String> issues) {
    ConfigurationSection sec = config.getConfigurationSection(path);
    if (sec == null) {
      return;
    }
    for (String worldName : sec.getKeys(false)) {
      World world = Bukkit.getWorld(worldName);
      if (world == null) {
        issues.add("worlds entry '" + worldName + "' under " + path + " does not exist on this server");
      }
    }
  }

  private static void checkBarrierMaterial(FileConfiguration config, String path, List<String> issues) {
    String name = config.getString(path);
    if (name == null || name.isBlank()) {
      return;
    }
    Material material = Material.matchMaterial(name);
    if (material == null || !material.isBlock()) {
      issues.add(path + " is not a valid block material: " + name);
    }
  }

  private static void checkReservedDisabledMaterials(FileConfiguration config, List<String> issues) {
    String root = RestrictionConfigPaths.itemRestrictionsRoot(config);
    List<String> disabled = config.getStringList(root + ".disabled_items.items");
    if (disabled.isEmpty()) {
      disabled = config.getStringList(root + ".disabled_items");
    }
    for (String name : disabled) {
      if (DedicatedModuleMaterials.isDedicatedConfigName(name)) {
        issues.add("disabled_items lists " + name + " — use " + DedicatedModuleMaterials.dedicatedSectionHint(name) + " instead");
      }
    }
  }

  private static void checkReservedCooldownMaterials(FileConfiguration config, List<String> issues) {
    String entriesPath = RestrictionConfigPaths.cooldownedEntriesPath(config);
    List<Map<?, ?>> entries = config.getMapList(entriesPath);
    for (Map<?, ?> raw : entries) {
      Object materialStr = raw.get("material");
      if (materialStr == null) {
        continue;
      }
      Material material = Material.matchMaterial(materialStr.toString());
      if (material == null) {
        continue;
      }
      if (DedicatedModuleMaterials.hasDedicatedModule(material)) {
        issues.add("Material " + material.name() + " in cooldowned_items should use "
            + DedicatedModuleMaterials.dedicatedSectionHint(material.name()) + " instead");
      }
    }
  }

}
