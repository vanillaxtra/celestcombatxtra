package com.shyamstudio.celestcombatXtra.listeners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.bukkit.entity.ThrowableProjectile;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.configs.ApplyWhen;
import com.shyamstudio.celestcombatXtra.configs.DedicatedModuleMaterials;
import com.shyamstudio.celestcombatXtra.configs.BlockUsageWhen;
import com.shyamstudio.celestcombatXtra.configs.ConfigCompat;
import com.shyamstudio.celestcombatXtra.configs.RestrictionConfigPaths;
import com.shyamstudio.celestcombatXtra.cooldown.ItemCooldownManager;
import com.shyamstudio.celestcombatXtra.cooldown.ItemCooldownManager.CooldownKey;
import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;
import com.shyamstudio.celestcombatXtra.language.ColorUtil;
import com.shyamstudio.celestcombatXtra.language.MessageService;
import com.shyamstudio.celestcombatXtra.util.SpearMaterials;

import io.papermc.paper.event.player.PlayerArmSwingEvent;

import net.md_5.bungee.api.chat.TextComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class GeneralItemCooldownListener implements Listener {

  // Not all Paper versions expose a COPPER_HORN Material constant; use matchMaterial for safety.
  private static final Material COPPER_HORN_MATERIAL = Material.matchMaterial("COPPER_HORN");
  private static final Material ICE_BOMB_MATERIAL = Material.matchMaterial("ICE_BOMB");
  private static final CooldownKey MACE_COOLDOWN_KEY = new CooldownKey(Material.MACE, null);

  private final CelestCombatPro plugin;
  private final ItemCooldownManager cooldownManager;
  private final MessageService messageService;

  private boolean enabled;
  private final Map<Material, List<GeneralCooldownDefinition>> defsByMaterial = new ConcurrentHashMap<>();
  private MaceRestrictionSettings maceSettings;

  public GeneralItemCooldownListener(CelestCombatPro plugin, ItemCooldownManager cooldownManager) {
    this.plugin = plugin;
    this.cooldownManager = cooldownManager;
    this.messageService = plugin.getMessageService();
    reloadFromConfig();
  }

  /**
   * Re-reads toggles, mace settings, and cooldowned item entries (call after config reload).
   *
   * @return materials skipped because they use dedicated modules (pearls, trident, wind charge, elytra, mace)
   */
  public List<String> reloadFromConfig() {
    String ir = RestrictionConfigPaths.itemRestrictionsRoot(plugin.getConfig());
    boolean masterIr = plugin.getConfig().getBoolean(ir + ".enabled", false)
        || plugin.getConfig().getBoolean("general_item_cooldowns.enabled", false);
    this.enabled = masterIr;
    this.maceSettings = loadMaceSettings();
    return loadDefinitions();
  }

  private MaceRestrictionSettings loadMaceSettings() {
    boolean useNewBlock = plugin.getConfig().get("mace") != null;

    boolean maceEnabled = useNewBlock
            ? plugin.getConfig().getBoolean("mace.enabled", true)
            : plugin.getConfig().getBoolean("mace_restrictions.enabled", true);

    String modeRaw = useNewBlock
            ? plugin.getConfig().getString("mace.attack_mode", "player_hit_only")
            : plugin.getConfig().getString("mace_restrictions.attack_mode", "player_hit_only");
    MaceAttackMode mode = "any_attack".equalsIgnoreCase(modeRaw)
            ? MaceAttackMode.ANY_ATTACK
            : MaceAttackMode.PLAYER_HIT_ONLY;

    String durationStr;
    if (useNewBlock) {
      Object d = plugin.getConfig().get("mace.duration");
      durationStr = d != null ? d.toString() : "5s";
    } else {
      durationStr = plugin.getConfig().getString("mace_restrictions.cooldown.duration", "5s");
    }
    long durationTicks = plugin.getTimeFormatter().parseTimeToTicks(durationStr, 5L * 20L);
    long cooldownMs = Math.max(0L, durationTicks * 50L);

    ApplyWhen maceWhen = ConfigCompat.applyWhen(plugin.getConfig(), "mace", ApplyWhen.ALWAYS);

    return new MaceRestrictionSettings(maceEnabled, mode, cooldownMs, maceWhen);
  }

  private List<String> loadDefinitions() {
    defsByMaterial.clear();
    List<String> skippedReserved = new ArrayList<>();

    if (!enabled) {
      return skippedReserved;
    }

    String entriesPath = RestrictionConfigPaths.cooldownedEntriesPath(plugin.getConfig());
    List<Map<?, ?>> entries = plugin.getConfig().getMapList(entriesPath);
    for (Map<?, ?> raw : entries) {
      String materialStr = raw.get("material") != null ? raw.get("material").toString() : null;
      if (materialStr == null) continue;

      Material material = Material.matchMaterial(materialStr);
      if (material == null) {
        // Some items (or renamed materials) can be missing depending on the Paper API version.
        // Avoid noisy warnings for known optional materials.
        if (!isKnownOptionalMissingMaterial(materialStr)) {
          plugin.getLogger().warning("[CelestCombatXtra] Invalid material in cooldowned_items: " + materialStr);
        }
        continue;
      }

      if (DedicatedModuleMaterials.hasDedicatedModule(material)) {
        skippedReserved.add(material.name());
        plugin.getLogger().warning(
            "[CelestCombatXtra] Ignoring cooldowned_items entry for " + material.name()
                + " — use " + DedicatedModuleMaterials.dedicatedSectionHint(material.name()) + " instead.");
        continue;
      }

      PotionType potionType = null;
      Object metaObj = raw.get("meta");
      if (metaObj instanceof Map<?, ?> metaMap) {
        Object potionTypeStr = metaMap.get("potion_type");
        if (potionTypeStr != null) {
          try {
            potionType = PotionType.valueOf(potionTypeStr.toString().toUpperCase());
          } catch (IllegalArgumentException ignored) {
            plugin.getLogger().warning("[CelestCombatXtra] Invalid potion_type for " + materialStr + ": " + potionTypeStr);
          }
        }
      }

      BlockUsageWhen blockUsage = ConfigCompat.entryBlockUsage(raw);
      boolean disableInCombat = blockUsage == BlockUsageWhen.IN_COMBAT || blockUsage == BlockUsageWhen.ALWAYS;
      boolean disableOutOfCombat = blockUsage == BlockUsageWhen.OUT_OF_COMBAT || blockUsage == BlockUsageWhen.ALWAYS;
      ApplyWhen scope = ConfigCompat.entryCooldownScope(raw, ApplyWhen.ALWAYS);

      long durationMs = parseCooldownDurationMs(raw);
      if (durationMs <= 0 && blockUsage == BlockUsageWhen.NONE) continue;

      defsByMaterial.computeIfAbsent(material, k -> new ArrayList<>()).add(
          new GeneralCooldownDefinition(
              material, potionType, durationMs, disableInCombat, disableOutOfCombat, scope)
      );
    }
    return skippedReserved;
  }

  private long parseCooldownDurationMs(Map<?, ?> raw) {
    Object cooldownObj = raw.get("cooldown");
    if (cooldownObj == null) {
      return 0L;
    }
    if (cooldownObj instanceof String s) {
      long ticks = plugin.getTimeFormatter().parseTimeToTicks(s, 10L * 20L);
      return ticks * 50L;
    }
    if (cooldownObj instanceof Number n) {
      return n.longValue() * 50L;
    }
    if (cooldownObj instanceof Map<?, ?> cooldownMap) {
      Object durationStr = cooldownMap.get("duration");
      if (durationStr instanceof Number num) {
        return num.longValue() * 50L;
      }
      if (durationStr != null) {
        long ticks = plugin.getTimeFormatter().parseTimeToTicks(durationStr.toString(), 10L * 20L);
        return ticks * 50L;
      }
    }
    return 0L;
  }

  private boolean skipCooldownScope(Player player, GeneralCooldownDefinition def) {
    return player == null || !def.scope().appliesWhile(plugin.getCombatManager().isInCombat(player));
  }

  /** True when this use must be stopped (not allowed right now, or still on cooldown). Tells the player why. */
  private boolean refuses(Player player, GeneralCooldownDefinition def) {
    boolean inCombat = plugin.getCombatManager().isInCombat(player);
    String itemName = ItemRestrictionListener.formatItemName(def.material);
    if (inCombat ? def.disableInCombat : def.disableOutOfCombat) {
      UseCooldowns.applyUseCooldownIfKnown(player, def.material);
      messageService.sendMessage(player,
          inCombat ? "general_item_disabled_in_combat" : "general_item_disabled_out_of_combat",
          Map.of("item", itemName));
      return true;
    }

    CooldownKey key = toKey(def);
    if (!cooldownManager.isGeneralItemOnCooldown(player, key)) return false;
    UseCooldowns.showRemaining(player, def.material, cooldownManager.getRemainingGeneralItemCooldownTicks(player, key));
    int remaining = cooldownManager.getRemainingGeneralItemCooldown(player, key);
    if (def.material == Material.MACE) {
      sendMaceCooldownActionBar(player, remaining);
    } else if (!shouldSkipCooldownActionBar(player)) {
      messageService.sendMessage(player, "general_item_cooldown",
          Map.of("item", itemName, "time", String.valueOf(remaining)));
    }
    return true;
  }

  private void startCooldown(Player player, GeneralCooldownDefinition def) {
    cooldownManager.startGeneralCooldown(player, toKey(def), def.cooldownMs);
  }

  /** One tick later: vanilla uses the item after the event and refuses if it is already on cooldown. */
  private void startCooldownNextTick(Player player, GeneralCooldownDefinition def) {
    Scheduler.runEntityTaskLater(player, () -> {
      if (player.isOnline() && !cooldownManager.isGeneralItemOnCooldown(player, toKey(def))) startCooldown(player, def);
    }, 1L);
  }

  /**
   * Cancels arm swing while the mace is on plugin cooldown,
   * so the client does not play attack animations for a hit that will not land.
   */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onMaceSwing(PlayerArmSwingEvent event) {
    if (!maceSettings.enabled()) return;

    Player player = event.getPlayer();
    ItemStack inHand = event.getHand() == EquipmentSlot.HAND
        ? player.getInventory().getItemInMainHand()
        : player.getInventory().getItemInOffHand();
    if (inHand == null || inHand.getType() != Material.MACE) return;

    if (!maceSettings.when().appliesWhile(plugin.getCombatManager().isInCombat(player))) return;
    if (!cooldownManager.isGeneralItemOnCooldown(player, MACE_COOLDOWN_KEY)) {
      return;
    }

    event.setCancelled(true);
    int remaining = cooldownManager.getRemainingGeneralItemCooldown(player, MACE_COOLDOWN_KEY);
    int remainingTicks = cooldownManager.getRemainingGeneralItemCooldownTicks(player, MACE_COOLDOWN_KEY);
    if (remainingTicks > 0) {
      UseCooldowns.showRemaining(player, Material.MACE, remainingTicks);
    }
    sendMaceCooldownActionBar(player, remaining);
  }

  private void sendMaceCooldownActionBar(Player player, int remainingSeconds) {
    if (player == null || !player.isOnline()) return;
    String line = plugin.getLanguageManager().getActionBar(
        "mace_cooldown", Map.of("time", String.valueOf(remainingSeconds)));
    if (line == null) return;
    plugin.sendActionBar(player,
        TextComponent.fromLegacyText(ColorUtil.translateHexColorCodes(line)));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onConsume(PlayerItemConsumeEvent event) {
    handleUse(event, event.getPlayer(), matchDefinition(event.getItem()));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onBlockPlace(BlockPlaceEvent event) {
    handleUse(event, event.getPlayer(), matchDefinition(event.getItemInHand()));
  }

  private void handleUse(Cancellable event, Player player, GeneralCooldownDefinition def) {
    if (!enabled || def == null || skipCooldownScope(player, def)) return;
    if (refuses(player, def)) {
      event.setCancelled(true);
    } else {
      startCooldown(player, def);
    }
  }

  /**
   * Right-click items that fire no event of their own: horns, shields and rockets.
   * Clicks in the air arrive already "cancelled" (there is no block to use), so look at the item result instead.
   */
  @EventHandler(priority = EventPriority.HIGH)
  public void onInteract(PlayerInteractEvent event) {
    if (!enabled || !event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY) return;
    if (UseCooldowns.clicksBlockNotItem(event)) return;

    Player player = event.getPlayer();
    ItemStack item = event.getItem();
    if (item == null) return;
    Material type = item.getType();
    boolean rocket = type == Material.FIREWORK_ROCKET
        && (player.isGliding() || event.getAction() == Action.RIGHT_CLICK_BLOCK);
    if (!rocket && type != Material.GOAT_HORN && type != Material.SHIELD && type != COPPER_HORN_MATERIAL) return;

    GeneralCooldownDefinition def = matchDefinition(item);
    if (def == null || skipCooldownScope(player, def)) return;
    if (refuses(player, def)) {
      event.setCancelled(true);
    } else {
      startCooldownNextTick(player, def);
    }
  }

  /** Thrown items: snowballs, eggs, splash and lingering potions, experience bottles, and spears. */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onProjectileLaunch(ProjectileLaunchEvent event) {
    if (!(event.getEntity().getShooter() instanceof Player player)) return;

    GeneralCooldownDefinition def;
    if (event.getEntity() instanceof ThrowableProjectile thrown) {
      def = matchDefinition(thrown.getItem());
    } else {
      Material mainHand = player.getInventory().getItemInMainHand().getType();
      if (!SpearMaterials.isSpear(mainHand) && (ICE_BOMB_MATERIAL == null || mainHand != ICE_BOMB_MATERIAL)) return;
      def = matchDefinition(player.getInventory().getItemInMainHand());
    }
    handleUse(event, player, def);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onShootBow(EntityShootBowEvent event) {
    if (event.getEntity() instanceof Player player) handleUse(event, player, matchDefinition(event.getBow()));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onEntityDamage(EntityDamageByEntityEvent event) {
    if (!(event.getDamager() instanceof Player attacker) || attacker.equals(event.getEntity())) return;
    // A sweep belongs to the hit that just started the cooldown, and thorns is not a hit at all
    if (event.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK
        || event.getCause() == EntityDamageEvent.DamageCause.THORNS) return;

    ItemStack weapon = attacker.getInventory().getItemInMainHand();
    if (!isHitWeapon(weapon.getType())) return;
    if (!enabled && weapon.getType() != Material.MACE) return;

    GeneralCooldownDefinition def = resolveDefinitionForHit(weapon, event.getEntity() instanceof Player);
    if (def == null || skipCooldownScope(attacker, def)) return;
    if (refuses(attacker, def)) {
      event.setCancelled(true);
    } else {
      startCooldown(attacker, def);
    }
  }

  /** Food, blocks and other right-click items keep their cooldown for using them, not for punching with them. */
  private static boolean isHitWeapon(Material type) {
    return !type.isAir() && !type.isEdible() && !type.isBlock() && switch (type) {
      case POTION, SPLASH_POTION, LINGERING_POTION, SNOWBALL, EGG, EXPERIENCE_BOTTLE, GOAT_HORN, SHIELD,
          FIREWORK_ROCKET, BOW, CROSSBOW -> false;
      default -> true;
    };
  }

  private boolean shouldSkipCooldownActionBar(Player player) {
    if (player == null) return true;
    // During merged combat/pearl/trident action bars we don't want a standalone cooldown
    // action bar to overwrite the merged output.
    return plugin.getCombatManager().isInCombat(player)
        || plugin.getCombatManager().isEnderPearlOnCooldown(player)
        || plugin.getCombatManager().isTridentOnCooldown(player);
  }

  private GeneralCooldownDefinition resolveDefinitionForHit(ItemStack weapon, boolean targetIsPlayer) {
    if (weapon == null) return null;

    if (weapon.getType() == Material.MACE && maceSettings.enabled()) {
      if (maceSettings.attackMode() == MaceAttackMode.PLAYER_HIT_ONLY && !targetIsPlayer) {
        return null;
      }
      return new GeneralCooldownDefinition(
              Material.MACE,
              null,
              maceSettings.cooldownMs(),
              false,
              false,
              maceSettings.when()
      );
    }

    return matchDefinition(weapon);
  }

  private GeneralCooldownDefinition matchDefinition(ItemStack item) {
    if (item == null) return null;

    Material material = item.getType();
    List<GeneralCooldownDefinition> candidates = defsByMaterial.get(material);
    if (candidates == null || candidates.isEmpty()) return null;

    PotionType potionType = getPotionType(item);
    if (potionType != null) {
      for (GeneralCooldownDefinition def : candidates) {
        if (def.potionType != null && def.potionType.equals(potionType)) {
          return def;
        }
      }
    }

    // fallback: first "material-only" definition
    for (GeneralCooldownDefinition def : candidates) {
      if (def.potionType == null) {
        return def;
      }
    }

    return null;
  }

  private PotionType getPotionType(ItemStack item) {
    if (item == null) return null;
    if (!(item.getItemMeta() instanceof PotionMeta meta)) return null;

    try {
      return meta.getBasePotionType();
    } catch (Exception ignored) {
      return null;
    }
  }

  private boolean isKnownOptionalMissingMaterial(String materialStr) {
    if (materialStr == null) return false;
    String m = materialStr.trim();
    return m.equalsIgnoreCase("COPPER_HORN") || m.equalsIgnoreCase("ICE_BOMB");
  }

  private static CooldownKey toKey(GeneralCooldownDefinition def) {
    return new CooldownKey(def.material, def.potionType != null ? def.potionType.name() : null);
  }

  private record GeneralCooldownDefinition(
      Material material,
      PotionType potionType,
      long cooldownMs,
      boolean disableInCombat,
      boolean disableOutOfCombat,
      ApplyWhen scope
  ) {}

  private enum MaceAttackMode {
    ANY_ATTACK,
    PLAYER_HIT_ONLY
  }

  private record MaceRestrictionSettings(
      boolean enabled,
      MaceAttackMode attackMode,
      long cooldownMs,
      ApplyWhen when
  ) {}
}

