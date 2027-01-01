package com.shyamstudio.celestcombatXtra.protection;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.language.MessageService;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-cleaning: right after a kill, the killer is shielded from "fresh" third parties
 * (anyone who was not already in their fight) so they cannot be picked off at low health.
 * <ul>
 *   <li>{@code block}: third-party damage to the killer is cancelled.</li>
 *   <li>{@code no_rewards}: damage goes through, but killing them gives no kill rewards.</li>
 * </ul>
 * The killer loses the shield early if they attack an outsider themselves.
 */
public class AntiCleanManager implements Listener {

  private static final String ROOT = "anti_cleaning";

  private record Shield(long until, Set<UUID> allowed) {}

  private final CelestCombatPro plugin;
  private final CombatManager combatManager;
  private final MessageService messageService;
  private final Map<UUID, Shield> shields = new ConcurrentHashMap<>();

  public AntiCleanManager(CelestCombatPro plugin, CombatManager combatManager) {
    this.plugin = plugin;
    this.combatManager = combatManager;
    this.messageService = plugin.getMessageService();
  }

  private boolean enabled() {
    return plugin.getConfig().getBoolean(ROOT + ".enabled", false);
  }

  private boolean blockMode() {
    return !"no_rewards".equalsIgnoreCase(plugin.getConfig().getString(ROOT + ".mode", "block"));
  }

  /**
   * Call when {@code killer} is credited with killing {@code victim}, before combat state is cleared,
   * so the killer's current opponents can still be read.
   */
  public void recordKill(Player killer, Player victim) {
    if (!enabled() || killer == null || victim == null || killer.equals(victim)) return;
    long ticks = plugin.getTimeFromConfig(ROOT + ".duration", "10s");
    if (ticks <= 0) return;

    // People already fighting the killer may keep fighting; only newcomers are kept out.
    Set<UUID> allowed = combatManager.getCombatOpponentIds(killer);
    allowed.remove(victim.getUniqueId());

    shields.put(killer.getUniqueId(), new Shield(System.currentTimeMillis() + ticks * 50L, Set.copyOf(allowed)));
    messageService.sendMessage(killer, "anti_clean_protected", Map.of("time", String.valueOf(Math.max(1, ticks / 20))));
  }

  /** True when {@code target} has a shield and {@code attacker} is a third party to it. */
  public boolean isShieldedFrom(Player target, Player attacker) {
    Shield shield = activeShield(target);
    return shield != null && !shield.allowed().contains(attacker.getUniqueId());
  }

  /** In {@code no_rewards} mode: should rewards for this kill be skipped? */
  public boolean shouldDenyReward(Player killer, Player victim) {
    if (!enabled() || blockMode() || killer == null || victim == null) return false;
    return isShieldedFrom(victim, killer);
  }

  private Shield activeShield(Player player) {
    if (player == null) return null;
    Shield shield = shields.get(player.getUniqueId());
    if (shield == null) return null;
    if (System.currentTimeMillis() > shield.until()) {
      shields.remove(player.getUniqueId());
      return null;
    }
    return shield;
  }

  // Runs before the tagging listener (HIGH, ignoreCancelled), so blocked hits never tag anyone.
  @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
  public void onDamage(EntityDamageByEntityEvent event) {
    if (!enabled() || shields.isEmpty()) return;
    if (!(event.getEntity() instanceof Player target)) return;
    Player attacker = resolveAttacker(event);
    if (attacker == null || attacker.equals(target)) return;

    // The shielded player starts a new fight with an outsider: shield ends.
    if (plugin.getConfig().getBoolean(ROOT + ".end_on_attack", true) && isShieldedFrom(attacker, target)) {
      shields.remove(attacker.getUniqueId());
      messageService.sendMessage(attacker, "anti_clean_ended");
    }

    if (blockMode() && isShieldedFrom(target, attacker)) {
      event.setCancelled(true);
      if (event.getDamager() instanceof Projectile projectile) {
        projectile.remove();
      }
      messageService.sendMessage(attacker, "anti_clean_blocked", Map.of("player", target.getName()));
    }
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    shields.remove(event.getPlayer().getUniqueId());
  }

  private static Player resolveAttacker(EntityDamageByEntityEvent event) {
    Entity damager = event.getDamager();
    if (damager instanceof Player p) return p;
    if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player p) return p;
    // Crystals and TNT: the player who set them off
    return event.getDamageSource().getCausingEntity() instanceof Player p ? p : null;
  }

  public void shutdown() {
    shields.clear();
  }
}
