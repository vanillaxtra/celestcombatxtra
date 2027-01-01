package com.shyamstudio.celestcombatXtra.cooldown;

import com.shyamstudio.celestcombatXtra.util.SpearMaterials;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Vanilla "use cooldown" overlays (what the client shows when you consume/use an item).
 * <p>
 * This is used when we cancel item usage due to combat rules, so players still get
 * the expected cooldown overlay behavior instead of only action bar countdowns.
 */
public final class UseCooldowns {

  /** Small differences come from server lag and rounding, and are not worth a visible restart. */
  private static final int SWEEP_TOLERANCE_TICKS = 5;

  private static final Map<Material, Integer> USE_COOLDOWN_TICKS = new HashMap<>();

  static {
    // 1 second / 20 ticks
    add("ENDER_PEARL", 20);
    add("CHORUS_FRUIT", 20);
    add("ICE_BOMB", 20); // Java might not have this material; matchMaterial handles it.
    add("WIND_CHARGE", 20);
    add("SPEAR", 20);
    add("FIREWORK_ROCKET", 20);
    for (Material spear : SpearMaterials.all()) {
      USE_COOLDOWN_TICKS.putIfAbsent(spear, 20);
    }

    // 7 seconds / 140 ticks
    add("GOAT_HORN", 140);
    add("COPPER_HORN", 140);

    // 5 seconds / 100 ticks
    add("SHIELD", 100);

    // 0.2 seconds / 4 ticks
    add("SNOWBALL", 4);
    add("EGG", 4);
  }

  private static void add(String materialName, int ticks) {
    Material material = Material.matchMaterial(materialName);
    if (material != null && ticks > 0) {
      USE_COOLDOWN_TICKS.put(material, ticks);
    }
  }

  private UseCooldowns() {}

  /** True when this click opens a door, chest or similar, so the held item is not being used. */
  public static boolean clicksBlockNotItem(PlayerInteractEvent event) {
    return event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
        && event.getClickedBlock().getType().isInteractable() && !event.getPlayer().isSneaking();
  }

  public static int getUseCooldownTicks(Material material) {
    if (material == null) return -1;
    return USE_COOLDOWN_TICKS.getOrDefault(material, -1);
  }

  public static void applyUseCooldownIfKnown(Player player, Material material) {
    if (player == null || material == null) return;
    int ticks = getUseCooldownTicks(material);
    if (ticks <= 0) return;
    // Already showing one (this or a longer plugin cooldown): sending again would restart it.
    if (player.hasCooldown(material)) return;
    player.setCooldown(material, ticks);
  }

  /**
   * Makes the hotbar sweep match {@code remainingTicks} without restarting one that is already right.
   * The client draws every cooldown it is sent as a full sweep, so re-sending "4s left" on each
   * blocked click looks like the cooldown started over.
   */
  public static void showRemaining(Player player, Material material, int remainingTicks) {
    if (player == null || material == null || remainingTicks <= 0) return;
    if (Math.abs(player.getCooldown(material) - remainingTicks) <= SWEEP_TOLERANCE_TICKS) return;
    player.setCooldown(material, remainingTicks);
  }
}

