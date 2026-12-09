package com.shyamstudio.celestcombatXtra.configs;

import org.bukkit.Material;

import com.shyamstudio.celestcombatXtra.util.SpearMaterials;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Materials that have their own config sections — not valid in item_restrictions.disabled_items. */
public final class DedicatedModuleMaterials {

  private DedicatedModuleMaterials() {}

  public static boolean hasDedicatedModule(Material material) {
    if (material == null) {
      return false;
    }
    return material == Material.ENDER_PEARL
        || material == Material.TRIDENT
        || material == Material.WIND_CHARGE
        || material == Material.ELYTRA
        || material == Material.MACE
        || SpearMaterials.isSpear(material);
  }

  public static boolean isDedicatedConfigName(String materialName) {
    if (materialName == null || materialName.isBlank()) {
      return false;
    }
    Material material = Material.matchMaterial(materialName.trim().toUpperCase(Locale.ROOT));
    if (material != null) {
      return hasDedicatedModule(material);
    }
    String upper = materialName.toUpperCase(Locale.ROOT);
    return upper.contains("SPEAR")
        || "ENDER_PEARL".equals(upper)
        || "TRIDENT".equals(upper)
        || "WIND_CHARGE".equals(upper)
        || "ELYTRA".equals(upper)
        || "MACE".equals(upper);
  }

  public static String dedicatedSectionHint(String materialName) {
    if (materialName == null) {
      return "a dedicated config section";
    }
    String upper = materialName.toUpperCase(Locale.ROOT);
    if (upper.contains("SPEAR")) {
      return "spear_control";
    }
    return switch (upper) {
      case "ENDER_PEARL" -> "enderpearl";
      case "TRIDENT" -> "trident";
      case "WIND_CHARGE" -> "windcharge";
      case "ELYTRA" -> "elytra";
      case "MACE" -> "mace";
      default -> "a dedicated config section";
    };
  }

  public static List<String> filterDisabledItemNames(List<String> configured, Consumer<String> warnPerSkipped) {
    if (configured == null || configured.isEmpty()) {
      return List.of();
    }
    List<String> out = new ArrayList<>(configured.size());
    for (String entry : configured) {
      if (entry == null || entry.isBlank()) {
        continue;
      }
      if (isDedicatedConfigName(entry)) {
        if (warnPerSkipped != null) {
          warnPerSkipped.accept(entry.trim());
        }
        continue;
      }
      out.add(entry.trim());
    }
    return out;
  }
}
