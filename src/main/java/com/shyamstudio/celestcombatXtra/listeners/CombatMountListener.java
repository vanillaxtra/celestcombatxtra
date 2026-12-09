package com.shyamstudio.celestcombatXtra.listeners;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.api.events.CombatEvent;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.language.MessageService;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stops combat-tagged players from riding horses, boats, minecarts, happy ghasts and other mounts,
 * so they cannot outrun a fight. Optionally throws them off their mount when they get tagged.
 */
public class CombatMountListener implements Listener {

  private static final String BYPASS_PERM = "celestcombatxtra.bypass.mounting";
  private static final String ROOT = "combat.block_mounting";

  private final CelestCombatPro plugin;
  private final CombatManager combatManager;
  private final MessageService messageService;

  public CombatMountListener(CelestCombatPro plugin, CombatManager combatManager) {
    this.plugin = plugin;
    this.combatManager = combatManager;
    this.messageService = plugin.getMessageService();
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onMount(EntityMountEvent event) {
    if (!(event.getEntity() instanceof Player player)) return;
    if (!appliesTo(player, event.getMount())) return;

    event.setCancelled(true);
    messageService.sendMessage(player, "mount_blocked_in_combat", Map.of("mount", prettyName(event.getMount())));
  }

  /** Fired by this plugin after a player gets tagged. */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onTagged(CombatEvent event) {
    if (!plugin.getConfig().getBoolean(ROOT + ".dismount_on_tag", true)) return;
    Player player = event.getPlayer();
    Entity vehicle = player.getVehicle();
    if (vehicle == null || !appliesTo(player, vehicle)) return;

    // Run on the player's own scheduler (Folia-safe); the tag may come from another entity's damage.
    Scheduler.runEntityTask(player, () -> {
      Entity current = player.getVehicle();
      if (current == null) return;
      String name = prettyName(current);
      if (player.leaveVehicle()) {
        messageService.sendMessage(player, "dismounted_in_combat", Map.of("mount", name));
      }
    });
  }

  private boolean appliesTo(Player player, Entity mount) {
    if (!plugin.getConfig().getBoolean(ROOT + ".enabled", false)) return false;
    if (mount == null || !combatManager.isInCombat(player)) return false;
    if (player.hasPermission(BYPASS_PERM)) return false;

    // Empty list = every mount is blocked.
    List<String> types = plugin.getConfig().getStringList(ROOT + ".entities");
    return types.isEmpty() || matches(types, mount.getType());
  }

  private static boolean matches(List<String> entries, EntityType type) {
    String enumName = type.name();
    String key = type.getKey().getKey();
    for (String entry : entries) {
      if (entry == null) continue;
      String e = entry.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
      if (e.equals(key) || e.equalsIgnoreCase(enumName)) return true;
    }
    return false;
  }

  private static String prettyName(Entity entity) {
    String key = entity.getType().getKey().getKey().replace('_', ' ');
    StringBuilder out = new StringBuilder();
    for (String word : key.split(" ")) {
      if (word.isEmpty()) continue;
      if (!out.isEmpty()) out.append(' ');
      out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
    }
    return out.toString();
  }
}
