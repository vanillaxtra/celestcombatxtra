package com.shyamstudio.celestcombatXtra.combat;

import com.shyamstudio.celestcombatXtra.cooldown.UseCooldowns;
import lombok.Getter;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import com.shyamstudio.celestcombatXtra.CelestCombatPro;
import com.shyamstudio.celestcombatXtra.Scheduler;
import com.shyamstudio.celestcombatXtra.api.events.CombatEndEvent;
import com.shyamstudio.celestcombatXtra.configs.ApplyWhen;
import com.shyamstudio.celestcombatXtra.configs.ConfigCompat;
import com.shyamstudio.celestcombatXtra.configs.WindchargeConfigPaths;
import com.shyamstudio.celestcombatXtra.features.poi.PoiDefinition;
import com.shyamstudio.celestcombatXtra.features.poi.PoiManager;
import com.shyamstudio.celestcombatXtra.cooldown.ItemCooldownManager;
import com.shyamstudio.celestcombatXtra.hooks.husksync.HuskSyncHook;
import com.shyamstudio.celestcombatXtra.language.ColorUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CombatManager {
    private final CelestCombatPro plugin;
    @Getter private final Map<UUID, Long> playersInCombat;
    private final Map<UUID, Scheduler.Task> combatTasks;
    private final Map<UUID, UUID> combatOpponents;
    private final Map<UUID, Set<UUID>> combatOpponentGroups;
    private HuskSyncHook huskSyncHook;

    // Single countdown task instead of per-player tasks
    private Scheduler.Task globalCountdownTask;
    private static final long COUNTDOWN_INTERVAL = 20L; // 1 second in ticks

    @Getter private final Map<UUID, Long> enderPearlCooldowns;
    @Getter private final Map<UUID, Long> tridentCooldowns = new ConcurrentHashMap<>();

    // Combat configuration cache to avoid repeated config lookups
    private long combatDurationTicks;
    private long combatDurationSeconds;
    private boolean disableFlightInCombat;
    private long enderPearlCooldownTicks;
    @Getter private long enderPearlCooldownSeconds;
    private Map<String, Boolean> worldEnderPearlSettings = new ConcurrentHashMap<>();
    private ApplyWhen enderPearlWhen = ApplyWhen.ALWAYS;
    private boolean enderPearlEnabled;
    private boolean refreshCombatOnPearlLand;

    // Trident configuration cache
    private long tridentCooldownTicks;
    @Getter private long tridentCooldownSeconds;
    private Map<String, Boolean> worldTridentSettings = new ConcurrentHashMap<>();
    private ApplyWhen tridentWhen = ApplyWhen.IN_COMBAT;
    private boolean tridentEnabled;
    private boolean refreshCombatOnTridentLand;
    private Map<String, Boolean> worldTridentBannedSettings = new ConcurrentHashMap<>();
    private boolean refreshCombatOnWindChargeThrow;
    private boolean refreshCombatOnSpearLunge;

    // Cleanup task for expired cooldowns
    private Scheduler.Task cleanupTask;
    private static final long CLEANUP_INTERVAL = 12000L; // 10 minutes in ticks

    private ItemCooldownManager itemCooldownManager;
    private final CombatNametagManager combatNametagManager;
    private final Map<UUID, BossBar> combatBossBars = new ConcurrentHashMap<>();
    private boolean bossBarEnabled;
    private String bossBarTitleTemplate;
    private BarColor bossBarColor;
    private BarStyle bossBarStyle;

    public CombatManager(CelestCombatPro plugin) {
        this.plugin = plugin;
        this.playersInCombat = new ConcurrentHashMap<>();
        this.combatTasks = new ConcurrentHashMap<>();
        this.combatOpponents = new ConcurrentHashMap<>();
        this.combatOpponentGroups = new ConcurrentHashMap<>();
        this.enderPearlCooldowns = new ConcurrentHashMap<>();

        // Cache configuration values to avoid repeated lookups
        this.combatDurationTicks = plugin.getTimeFromConfig("combat.duration", "20s");
        this.combatDurationSeconds = combatDurationTicks / 20;
        this.disableFlightInCombat = plugin.getConfig().getBoolean("combat.disable_flight", true);

        loadPearlAndTridentSettings();
        this.refreshCombatOnPearlLand = plugin.getConfig().getBoolean("enderpearl.refresh_combat_on_land", false);
        this.refreshCombatOnTridentLand = plugin.getConfig().getBoolean("trident.refresh_combat_on_land", false);
        this.refreshCombatOnWindChargeThrow = plugin.getConfig().getBoolean(
                WindchargeConfigPaths.root(plugin.getConfig()) + ".refresh_combat_on_throw", false);
        this.refreshCombatOnSpearLunge = plugin.getConfig().getBoolean("spear_control.refresh_combat_on_lunge", false);

        // Load per-world settings
        loadWorldTridentSettings();

        // Load per-world settings
        loadWorldEnderPearlSettings();

        // Start the global countdown timer
        startGlobalCountdownTimer();

        this.combatNametagManager = new CombatNametagManager(plugin, this);
        loadBossBarConfig();
    }

    private void loadBossBarConfig() {
        this.bossBarEnabled = plugin.getConfig().getBoolean("combat.bossbar.enabled", false);
        String langTitle = plugin.getLanguageManager().getBossBarTitle("combat_bossbar", java.util.Collections.emptyMap());
        this.bossBarTitleTemplate = langTitle != null ? langTitle : "&c\u2694 Combat: &f%time%s remaining";
        String colorStr = plugin.getConfig().getString("combat.bossbar.color", "RED");
        try {
            this.bossBarColor = BarColor.valueOf(colorStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            this.bossBarColor = BarColor.RED;
        }
        String styleStr = plugin.getConfig().getString("combat.bossbar.style", "SOLID");
        try {
            this.bossBarStyle = BarStyle.valueOf(styleStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            this.bossBarStyle = BarStyle.SOLID;
        }
    }

    private Map<String, String> buildCombatDisplayPlaceholders(Player player, int remainingSeconds) {
        Map<String, String> ph = new HashMap<>();
        ph.put("time", String.valueOf(remainingSeconds));
        ph.put("time_seconds", String.valueOf(remainingSeconds));
        ph.put("time_formatted", formatCombatDisplayTime(remainingSeconds));
        ph.put("max_time", String.valueOf(combatDurationSeconds));
        ph.put("combat_time", String.valueOf(remainingSeconds));
        Player opponent = getCombatOpponent(player);
        ph.put("opponent", opponent != null ? opponent.getName() : "?");
        ph.put("opponent_display", opponent != null ? opponent.getDisplayName() : "?");
        return ph;
    }

    private static String formatCombatDisplayTime(int seconds) {
        if (seconds >= 60) {
            return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
        }
        return seconds + "s";
    }

    public void setItemCooldownManager(ItemCooldownManager manager) {
        this.itemCooldownManager = manager;
    }

    private void loadWorldTridentSettings() {
        worldTridentSettings.clear();
        worldTridentBannedSettings.clear();

        // Load cooldown settings per world
        String tridentWorldsPath = ConfigCompat.tridentWorldsPath(plugin.getConfig());
        if (plugin.getConfig().isConfigurationSection(tridentWorldsPath)) {
            for (String worldName : Objects.requireNonNull(plugin.getConfig().getConfigurationSection(tridentWorldsPath)).getKeys(false)) {
                boolean enabled = plugin.getConfig().getBoolean(tridentWorldsPath + "." + worldName, true);
                worldTridentSettings.put(worldName, enabled);
            }
        }

        loadTridentBannedWorlds();

        // plugin.getLogger().info("Loaded world-specific trident settings: " + worldTridentSettings);
    }

    public void reloadConfig() {
        // Update cached configuration values
        this.combatDurationTicks = plugin.getTimeFromConfig("combat.duration", "20s");
        this.combatDurationSeconds = combatDurationTicks / 20;
        this.disableFlightInCombat = plugin.getConfig().getBoolean("combat.disable_flight", true);

        loadPearlAndTridentSettings();
        this.refreshCombatOnPearlLand = plugin.getConfig().getBoolean("enderpearl.refresh_combat_on_land", false);
        this.refreshCombatOnTridentLand = plugin.getConfig().getBoolean("trident.refresh_combat_on_land", false);
        this.refreshCombatOnWindChargeThrow = plugin.getConfig().getBoolean(
                WindchargeConfigPaths.root(plugin.getConfig()) + ".refresh_combat_on_throw", false);
        this.refreshCombatOnSpearLunge = plugin.getConfig().getBoolean("spear_control.refresh_combat_on_lunge", false);
        loadWorldEnderPearlSettings();
        loadWorldTridentSettings();
        loadBossBarConfig();
    }

    private void loadPearlAndTridentSettings() {
        String pearlDurationPath;
        Object pearlCooldown = plugin.getConfig().get("enderpearl.cooldown");
        if (pearlCooldown instanceof org.bukkit.configuration.ConfigurationSection) {
            pearlDurationPath = "enderpearl.cooldown.duration";
        } else if (plugin.getConfig().contains("enderpearl.cooldown")) {
            pearlDurationPath = "enderpearl.cooldown";
        } else {
            pearlDurationPath = ConfigCompat.enderPearlPath("duration", plugin.getConfig());
        }
        this.enderPearlCooldownTicks = plugin.getTimeFromConfig(pearlDurationPath, "1s");
        this.enderPearlCooldownSeconds = enderPearlCooldownTicks / 20;
        this.enderPearlEnabled = ConfigCompat.enderPearlFeatureEnabled(plugin.getConfig());
        this.enderPearlWhen = ConfigCompat.applyWhen(plugin.getConfig(), "enderpearl", ApplyWhen.ALWAYS);

        String tridentDurationPath = ConfigCompat.tridentCooldownDurationPath(plugin.getConfig());
        this.tridentCooldownTicks = plugin.getTimeFromConfig(tridentDurationPath, "10s");
        this.tridentCooldownSeconds = tridentCooldownTicks / 20;
        this.tridentEnabled = ConfigCompat.tridentFeatureEnabled(plugin.getConfig());
        this.tridentWhen = ConfigCompat.applyWhen(plugin.getConfig(), "trident", ApplyWhen.IN_COMBAT);
    }

    private void loadTridentBannedWorlds() {
        var config = plugin.getConfig();
        java.util.List<String> bannedList = config.getStringList("trident.banned_worlds");
        if (!bannedList.isEmpty()) {
            for (String worldName : bannedList) {
                if (worldName != null && !worldName.isBlank()) {
                    worldTridentBannedSettings.put(worldName, true);
                }
            }
            return;
        }
        if (config.isConfigurationSection("trident.banned_worlds")) {
            for (String worldName : Objects.requireNonNull(config.getConfigurationSection("trident.banned_worlds")).getKeys(false)) {
                boolean banned = config.getBoolean("trident.banned_worlds." + worldName, false);
                worldTridentBannedSettings.put(worldName, banned);
            }
        }
    }

    private void loadWorldEnderPearlSettings() {
        worldEnderPearlSettings.clear();

        String worldsPath = ConfigCompat.enderPearlWorldsPath(plugin.getConfig());
        if (plugin.getConfig().isConfigurationSection(worldsPath)) {
            for (String worldName : Objects.requireNonNull(plugin.getConfig().getConfigurationSection(worldsPath)).getKeys(false)) {
                boolean enabled = plugin.getConfig().getBoolean(worldsPath + "." + worldName, true);
                worldEnderPearlSettings.put(worldName, enabled);
            }
        }
    }

    private void startGlobalCountdownTimer() {
        if (globalCountdownTask != null) {
            globalCountdownTask.cancel();
        }

        globalCountdownTask = Scheduler.runTaskTimer(() -> {
            long currentTime = System.currentTimeMillis();

            // Process all players in a single timer tick
            Set<UUID> toUpdate = new HashSet<>();

            for (Map.Entry<UUID, Long> entry : new HashMap<>(playersInCombat).entrySet()) {
                UUID playerUUID = entry.getKey();
                long combatEndTime = entry.getValue();

                // Check if combat has expired
                if (currentTime > combatEndTime) {
                    Player player = Bukkit.getPlayer(playerUUID);
                    boolean stayViaPoi = player != null && player.isOnline() && isPoiCombat(player);
                    if (stayViaPoi) {
                        // timed tag ended but POI still forces combat
                        playersInCombat.remove(playerUUID);
                        combatOpponents.remove(playerUUID);
                        pruneOpponentGroup(playerUUID);
                        Scheduler.Task task = combatTasks.remove(playerUUID);
                        if (task != null) {
                            task.cancel();
                        }
                        toUpdate.add(playerUUID);
                    } else if (player != null && player.isOnline()) {
                        Player opponent = getCombatOpponent(player);
                        removeFromCombat(player);
                        Bukkit.getPluginManager().callEvent(new CombatEndEvent(
                                player, opponent, CombatEndEvent.CombatEndReason.EXPIRED, combatDurationSeconds * 1000L));
                    } else {
                        // Player is offline, clean up
                        playersInCombat.remove(playerUUID);
                        combatOpponents.remove(playerUUID);
                        pruneOpponentGroup(playerUUID);
                        Scheduler.Task task = combatTasks.remove(playerUUID);
                        if (task != null) {
                            task.cancel();
                        }
                    }
                    continue;
                }
                toUpdate.add(playerUUID);
            }

            PoiManager poiManager = plugin.getPoiManager();
            if (poiManager != null && poiManager.isEnabled()) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (poiManager.isInPoiCombat(online)) {
                        toUpdate.add(online.getUniqueId());
                    }
                }
            }

            // Include players with pearl or trident cooldown (even when not in combat)
            // so action bar shows countdown for full cooldown duration, same as wind charge
            for (Map.Entry<UUID, Long> entry : enderPearlCooldowns.entrySet()) {
                if (currentTime <= entry.getValue() && Bukkit.getPlayer(entry.getKey()) != null) {
                    toUpdate.add(entry.getKey());
                }
            }
            for (Map.Entry<UUID, Long> entry : tridentCooldowns.entrySet()) {
                if (currentTime <= entry.getValue() && Bukkit.getPlayer(entry.getKey()) != null) {
                    toUpdate.add(entry.getKey());
                }
            }

            for (UUID playerUUID : toUpdate) {
                Player player = Bukkit.getPlayer(playerUUID);
                if (player != null && player.isOnline()) {
                    updatePlayerCountdown(player, currentTime);
                }
            }

            // Kept while the player is offline, so rejoining does not skip a cooldown
            enderPearlCooldowns.values().removeIf(end -> currentTime > end);
            tridentCooldowns.values().removeIf(end -> currentTime > end);

        }, 0L, COUNTDOWN_INTERVAL);
    }

    private void updatePlayerCountdown(Player player, long currentTime) {
        if (player == null || !player.isOnline()) return;

        UUID playerUUID = player.getUniqueId();
        boolean timedCombat = hasTimedCombat(player, currentTime);
        boolean poiCombat = isPoiCombat(player);
        boolean inCombat = timedCombat || poiCombat;
        boolean hasPearlCooldown = enderPearlCooldowns.containsKey(playerUUID) &&
                currentTime <= enderPearlCooldowns.get(playerUUID);
        boolean hasTridentCooldown = tridentCooldowns.containsKey(playerUUID) &&
                currentTime <= tridentCooldowns.get(playerUUID);

        if (!inCombat && !hasPearlCooldown && !hasTridentCooldown) {
            return;
        }

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", player.getName());

        if (inCombat) {
            if (poiCombat) {
                PoiDefinition poi = activePoi(player);
                if (poi != null) {
                    placeholders.put("poi_name", poi.displayName());
                    placeholders.put("poi_id", poi.id());
                } else {
                    placeholders.put("poi_name", "?");
                    placeholders.put("poi_id", "?");
                }
                sendPhase1MergedActionBar(player, "combat_poi_countdown", placeholders);
                combatNametagManager.refresh(player);
                updatePoiCombatBossBar(player, placeholders);
                return;
            }

            int remainingCombatTime = getRemainingCombatTime(player, currentTime);
            placeholders.putAll(buildCombatDisplayPlaceholders(player, remainingCombatTime));

            if (hasPearlCooldown && hasTridentCooldown) {
                // All three cooldowns active - show combined message
                int remainingPearlTime = getRemainingEnderPearlCooldown(player, currentTime);
                int remainingTridentTime = getRemainingTridentCooldown(player, currentTime);

                placeholders.put("pearl_time", String.valueOf(remainingPearlTime));
                placeholders.put("trident_time", String.valueOf(remainingTridentTime));
                sendPhase1MergedActionBar(player, "combat_pearl_trident_countdown", placeholders);
            } else if (hasPearlCooldown) {
                // Combat + pearl cooldown active
                int remainingPearlTime = getRemainingEnderPearlCooldown(player, currentTime);
                placeholders.put("pearl_time", String.valueOf(remainingPearlTime));
                sendPhase1MergedActionBar(player, "combat_pearl_countdown", placeholders);
            } else if (hasTridentCooldown) {
                // Combat + trident cooldown active
                int remainingTridentTime = getRemainingTridentCooldown(player, currentTime);
                placeholders.put("trident_time", String.valueOf(remainingTridentTime));
                sendPhase1MergedActionBar(player, "combat_trident_countdown", placeholders);
            } else {
                // Only combat cooldown active (optionally merged with wind like combat + pearl)
                if (remainingCombatTime > 0) {
                    boolean wind = itemCooldownManager != null
                            && itemCooldownManager.isWindChargeOnCooldown(player);
                    if (wind) {
                        placeholders.put("wind_time", String.valueOf(
                                itemCooldownManager.getRemainingWindChargeCooldown(player)));
                        sendPhase1MergedActionBar(player, "combat_wind_countdown", placeholders, false);
                    } else {
                        sendPhase1MergedActionBar(player, "combat_countdown", placeholders);
                    }
                }
            }
        } else if (hasPearlCooldown && hasTridentCooldown) {
            // Both pearl and trident cooldowns but no combat
            int remainingPearlTime = getRemainingEnderPearlCooldown(player, currentTime);
            int remainingTridentTime = getRemainingTridentCooldown(player, currentTime);

            placeholders.put("pearl_time", String.valueOf(remainingPearlTime));
            placeholders.put("trident_time", String.valueOf(remainingTridentTime));
            sendPhase1MergedActionBar(player, "pearl_trident_countdown", placeholders);
        } else if (hasPearlCooldown) {
            // Only pearl cooldown active
            int remainingPearlTime = getRemainingEnderPearlCooldown(player, currentTime);
            if (remainingPearlTime > 0) {
                placeholders.put("time", String.valueOf(remainingPearlTime));
                sendPhase1MergedActionBar(player, "pearl_only_countdown", placeholders);
            }
        } else if (hasTridentCooldown) {
            // Only trident cooldown active
            int remainingTridentTime = getRemainingTridentCooldown(player, currentTime);
            if (remainingTridentTime > 0) {
                placeholders.put("time", String.valueOf(remainingTridentTime));
                sendPhase1MergedActionBar(player, "trident_only_countdown", placeholders);
            }
        }

        if (inCombat) {
            combatNametagManager.refresh(player);
            updateCombatBossBar(player, getRemainingCombatTime(player, currentTime));
        } else {
            // defensive clear in case combat ended without going through removeFromCombat
            combatNametagManager.clear(player);
            clearCombatBossBar(player);
        }
    }

    private void updateCombatBossBar(Player player, int remainingSeconds) {
        if (!bossBarEnabled || player == null || !player.isOnline()) return;

        BossBar bar = combatBossBars.computeIfAbsent(player.getUniqueId(), u -> {
            BossBar b = Bukkit.createBossBar("", bossBarColor, bossBarStyle);
            b.addPlayer(player);
            return b;
        });

        String title = plugin.getLanguageManager().getBossBarTitle(
                "combat_bossbar", buildCombatDisplayPlaceholders(player, remainingSeconds));
        if (title == null) {
            title = bossBarTitleTemplate.replace("%time%", String.valueOf(remainingSeconds));
            title = ColorUtil.translateHexColorCodes(
                    org.bukkit.ChatColor.translateAlternateColorCodes('&', title));
        }
        bar.setTitle(title);
        bar.setProgress(Math.max(0, Math.min(1, remainingSeconds / (double) Math.max(1, combatDurationSeconds))));
        bar.setVisible(true);
    }

    private void updatePoiCombatBossBar(Player player, Map<String, String> placeholders) {
        if (!bossBarEnabled || player == null || !player.isOnline()) return;

        BossBar bar = combatBossBars.computeIfAbsent(player.getUniqueId(), u -> {
            BossBar b = Bukkit.createBossBar("", bossBarColor, bossBarStyle);
            b.addPlayer(player);
            return b;
        });

        String title = plugin.getLanguageManager().getBossBarTitle("combat_poi_bossbar", placeholders);
        if (title == null) {
            String name = placeholders.getOrDefault("poi_name", "?");
            title = ColorUtil.translateHexColorCodes(
                    org.bukkit.ChatColor.translateAlternateColorCodes('&',
                            "&#4A90E2Combat: &#FFFFFFUntil you leave " + name));
        }
        bar.setTitle(title);
        bar.setProgress(1.0);
        bar.setVisible(true);
    }

    private boolean isPoiCombat(Player player) {
        PoiManager poiManager = plugin.getPoiManager();
        return poiManager != null && poiManager.isInPoiCombat(player);
    }

    private PoiDefinition activePoi(Player player) {
        PoiManager poiManager = plugin.getPoiManager();
        return poiManager != null ? poiManager.getActivePoi(player) : null;
    }

    private boolean hasTimedCombat(Player player, long currentTime) {
        if (player == null) return false;
        UUID uuid = player.getUniqueId();
        Long end = playersInCombat.get(uuid);
        return end != null && currentTime <= end;
    }

    /** Called when a player enters a POI zone. */
    public void onPoiEnter(Player player, PoiDefinition poi) {
        if (player == null) return;
        stopFlight(player);
        combatNametagManager.refresh(player);
    }

    private void stopFlight(Player player) {
        if (!disableFlightInCombat || !player.isFlying()) return;
        player.setFlying(false);
        plugin.getMessageService().sendMessage(player, "combat_fly_disabled", Map.of("player", player.getName()));
    }

    /** Called when a player leaves a POI zone. */
    public void onPoiLeave(Player player) {
        if (player == null) return;
        if (!hasTimedCombat(player, System.currentTimeMillis())) {
            combatNametagManager.clear(player);
            clearCombatBossBar(player);
        }
    }

    private void clearCombatBossBar(Player player) {
        if (player == null) return;
        BossBar bar = combatBossBars.remove(player.getUniqueId());
        if (bar != null) {
            bar.removeAll();
        }
    }

    private void sendPhase1MergedActionBar(Player player, String baseActionBarKey, Map<String, String> basePlaceholders) {
        sendPhase1MergedActionBar(player, baseActionBarKey, basePlaceholders, true);
    }

    /**
     * @param appendWindCharge when false, wind is already part of {@code baseActionBarKey} (e.g. combat_wind_countdown).
     */
    private void sendPhase1MergedActionBar(Player player, String baseActionBarKey, Map<String, String> basePlaceholders,
            boolean appendWindCharge) {
        if (player == null || !player.isOnline()) return;
        if (plugin.isActionBarDisabled()) return;

        String baseActionBar = plugin.getLanguageManager().getActionBar(baseActionBarKey, basePlaceholders);
        if (baseActionBar == null) return;

        StringBuilder merged = new StringBuilder(baseActionBar);

        if (itemCooldownManager != null) {
            itemCooldownManager.appendMergedCooldownSuffix(merged, player, appendWindCharge);
        }

        plugin.sendActionBar(player,
                TextComponent.fromLegacyText(ColorUtil.translateHexColorCodes(merged.toString())));
    }

    public void tagPlayer(Player player, Player attacker) {
        if (player == null || attacker == null) return;

        if (player.hasPermission("celestcombatxtra.bypass.tag")) {
            return;
        }

        UUID playerUUID = player.getUniqueId();
        long newEndTime = System.currentTimeMillis() + (combatDurationTicks * 50L);

        boolean alreadyInCombat = playersInCombat.containsKey(playerUUID);
        boolean alreadyInCombatWithAttacker = alreadyInCombat &&
                attacker.getUniqueId().equals(combatOpponents.get(playerUUID));

        if (alreadyInCombatWithAttacker) {
            long currentEndTime = playersInCombat.get(playerUUID);
            if (newEndTime <= currentEndTime) {
                return; // Don't reset the timer if it would make it shorter
            }
        }

        stopFlight(player);

        combatOpponents.put(playerUUID, attacker.getUniqueId());
        combatOpponentGroups.computeIfAbsent(playerUUID, k -> ConcurrentHashMap.newKeySet()).add(attacker.getUniqueId());
        playersInCombat.put(playerUUID, newEndTime);

        // Cancel existing task if any
        Scheduler.Task existingTask = combatTasks.get(playerUUID);
        if (existingTask != null) {
            existingTask.cancel();
        }

        combatNametagManager.refresh(player);
        combatNametagManager.refresh(attacker);
    }

    public void setHuskSyncHook(HuskSyncHook hook) {
        this.huskSyncHook = hook;
    }

    public void punishCombatLogout(Player player) {
        if (player == null) return;

        boolean dropInventory = plugin.getConfig().getBoolean("combat.drop_inventory", true);
        if (dropInventory) {
            // mark before touching inventory so husksync can zero its disconnect snapshot
            if (huskSyncHook != null) {
                huskSyncHook.markPendingPunishment(player);
            }
            dropInventoryOnLogout(player);
        }

        player.setHealth(0);
        removeFromCombat(player);
    }

    private void dropInventoryOnLogout(Player player) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> drops = new ArrayList<>();

        ItemStack[] contents = inventory.getContents();
        collectAndClear(contents, drops);
        inventory.setContents(contents);

        ItemStack[] armor = inventory.getArmorContents();
        collectAndClear(armor, drops);
        inventory.setArmorContents(armor);

        ItemStack offHand = inventory.getItemInOffHand();
        if (!isEmptyItem(offHand)) {
            drops.add(offHand);
        }
        inventory.setItemInOffHand(null);

        if (drops.isEmpty()) {
            return;
        }

        Location dropLocation = player.getLocation().clone();
        Scheduler.runLocationTaskLater(dropLocation, () -> {
            World world = dropLocation.getWorld();
            if (world == null) return;
            for (ItemStack item : drops) {
                world.dropItemNaturally(dropLocation, item);
            }
        }, 1L);
    }

    private void collectAndClear(ItemStack[] slots, List<ItemStack> drops) {
        for (int i = 0; i < slots.length; i++) {
            if (!isEmptyItem(slots[i])) {
                drops.add(slots[i]);
                slots[i] = null;
            }
        }
    }

    private boolean isEmptyItem(ItemStack item) {
        return item == null || item.getType() == Material.AIR;
    }

    public void removeFromCombat(Player player) {
        removeFromCombat(player, "combat_expired");
    }

    public void removeFromCombat(Player player, String messageKey) {
        if (player == null) return;

        UUID playerUUID = player.getUniqueId();

        if (!playersInCombat.containsKey(playerUUID)) {
            return; // Player is not in combat
        }

        combatNametagManager.clear(player);
        clearCombatBossBar(player);

        playersInCombat.remove(playerUUID);
        combatOpponents.remove(playerUUID);
        pruneOpponentGroup(playerUUID);

        Scheduler.Task task = combatTasks.remove(playerUUID);
        if (task != null) {
            task.cancel();
        }

        // Send appropriate message if player was in combat
        if (player.isOnline()) {
            plugin.getMessageService().sendMessage(player, messageKey);
        }
    }

    public void removeFromCombatSilently(Player player) {
        if (player == null) return;

        UUID playerUUID = player.getUniqueId();

        combatNametagManager.clear(player);
        clearCombatBossBar(player);

        playersInCombat.remove(playerUUID);
        combatOpponents.remove(playerUUID);
        pruneOpponentGroup(playerUUID);

        Scheduler.Task task = combatTasks.remove(playerUUID);
        if (task != null) {
            task.cancel();
        }

        // No message is sent
    }

    private void pruneOpponentGroup(UUID playerUUID) {
        Set<UUID> opponents = combatOpponentGroups.remove(playerUUID);
        if (opponents != null) {
            for (UUID oppId : opponents) {
                Set<UUID> oppSet = combatOpponentGroups.get(oppId);
                if (oppSet != null) {
                    oppSet.remove(playerUUID);
                }
            }
        }
    }

    /**
     * When a player leaves combat via quit/kick/death, end combat for opponents
     * who have no other online fighters left in their group.
     */
    public Set<UUID> handlePlayerCombatExit(Player player) {
        if (player == null) return Collections.emptySet();

        UUID playerUUID = player.getUniqueId();
        Set<UUID> opponents = combatOpponentGroups.get(playerUUID);
        if (opponents == null || opponents.isEmpty()) return Collections.emptySet();

        Set<UUID> autoRemovedOpponents = new HashSet<>();

        for (UUID oppId : new HashSet<>(opponents)) {
            // "/ccx tag <player>" makes a player their own opponent; freeing them here would let them log out safely
            if (oppId.equals(playerUUID)) continue;
            Set<UUID> oppSet = combatOpponentGroups.get(oppId);
            if (oppSet != null) {
                oppSet.remove(playerUUID);
            }

            Player opponent = Bukkit.getPlayer(oppId);
            if (opponent == null || !opponent.isOnline()) continue;

            if (isInCombat(opponent) && allRemainingOpponentsOffline(oppId)) {
                removeFromCombat(opponent, "combat_opponent_gone");
                autoRemovedOpponents.add(oppId);
            }
        }

        return autoRemovedOpponents;
    }

    private boolean allRemainingOpponentsOffline(UUID playerUUID) {
        Set<UUID> opponents = combatOpponentGroups.get(playerUUID);
        if (opponents == null || opponents.isEmpty()) return true;

        for (UUID uuid : opponents) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) return false;
        }
        return true;
    }

    /** Copy of everyone this player is currently fighting (empty if none). */
    public Set<UUID> getCombatOpponentIds(Player player) {
        if (player == null) return Collections.emptySet();
        Set<UUID> opponents = combatOpponentGroups.get(player.getUniqueId());
        return opponents == null ? Collections.emptySet() : new HashSet<>(opponents);
    }

    public Player getCombatOpponent(Player player) {
        if (player == null) return null;

        UUID playerUUID = player.getUniqueId();
        if (!playersInCombat.containsKey(playerUUID)) return null;

        UUID opponentUUID = combatOpponents.get(playerUUID);
        if (opponentUUID == null) return null;

        return Bukkit.getPlayer(opponentUUID);
    }

    public boolean isInCombat(Player player) {
        if (player == null) return false;

        if (isPoiCombat(player)) {
            return true;
        }

        // Only a check: the countdown task ends expired combat. Placeholders ask this from other threads.
        return hasTimedCombat(player, System.currentTimeMillis());
    }

    public int getRemainingCombatTime(Player player) {
        return getRemainingCombatTime(player, System.currentTimeMillis());
    }

    private int getRemainingCombatTime(Player player, long currentTime) {
        if (player == null) return 0;

        UUID playerUUID = player.getUniqueId();
        if (!playersInCombat.containsKey(playerUUID)) return 0;

        long endTime = playersInCombat.get(playerUUID);
        return (int) Math.ceil(Math.max(0, (endTime - currentTime) / 1000.0));
    }

    public void updateMutualCombat(Player player1, Player player2) {
        if (player1 != null && player1.isOnline() && player2 != null && player2.isOnline()) {
            tagPlayer(player1, player2);
            tagPlayer(player2, player1);
        }
    }

    // Ender pearl cooldown methods
    public void setEnderPearlCooldown(Player player) {
        if (player == null) return;

        // Only set cooldown if enabled in config
        if (!enderPearlEnabled) {
            return;
        }

        // Check world-specific settings
        String worldName = player.getWorld().getName();
        if (worldEnderPearlSettings.containsKey(worldName) && !worldEnderPearlSettings.get(worldName)) {
            return; // Don't set cooldown in this world
        }

        // Check when the cooldown applies (apply_when)
        if (!enderPearlWhen.appliesWhile(isInCombat(player))) {
            return;
        }

        enderPearlCooldowns.put(player.getUniqueId(),
                System.currentTimeMillis() + (enderPearlCooldownTicks * 50L));

        // Show real client-side item cooldown overlay (config duration).
        // Vanilla applies 1 second on throw, so we re-apply on later ticks to override.
        if (enderPearlCooldownTicks > 0) {
            player.setCooldown(Material.ENDER_PEARL, (int) enderPearlCooldownTicks);
            scheduleEnderPearlClientCooldownRefresh(player);
        }
    }

    public boolean isEnderPearlOnCooldown(Player player) {
        if (player == null) return false;

        // If all ender pearl cooldowns are disabled globally, always return false
        if (!enderPearlEnabled) {
            return false;
        }

        // Check world-specific settings
        String worldName = player.getWorld().getName();
        if (worldEnderPearlSettings.containsKey(worldName) && !worldEnderPearlSettings.get(worldName)) {
            return false; // Cooldown disabled for this specific world
        }

        // Check when the cooldown applies (apply_when)
        if (!enderPearlWhen.appliesWhile(isInCombat(player))) {
            return false;
        }

        UUID playerUUID = player.getUniqueId();
        if (!enderPearlCooldowns.containsKey(playerUUID)) {
            return false;
        }

        long cooldownEndTime = enderPearlCooldowns.get(playerUUID);
        long currentTime = System.currentTimeMillis();

        if (currentTime > cooldownEndTime) {
            enderPearlCooldowns.remove(playerUUID);
            return false;
        }

        return true;
    }

    public void refreshCombatOnPearlLand(Player player) {
        if (player == null || !refreshCombatOnPearlLand) return;
        extendCombatTimerIfTagged(player, "pearl landing");
    }

    public void refreshCombatOnSpearLunge(Player player) {
        if (player == null || !refreshCombatOnSpearLunge) return;
        extendCombatTimerIfTagged(player, "spear lunge");
    }

    private void extendCombatTimerIfTagged(Player player, String reason) {
        if (!hasTimedCombat(player, System.currentTimeMillis())) return;

        UUID playerUUID = player.getUniqueId();
        long newEndTime = System.currentTimeMillis() + (combatDurationTicks * 50L);
        long currentEndTime = playersInCombat.getOrDefault(playerUUID, 0L);

        if (newEndTime > currentEndTime) {
            playersInCombat.put(playerUUID, newEndTime);
            plugin.debug("Refreshed combat time for " + player.getName() + " due to " + reason);
        }
    }

    public int getRemainingEnderPearlCooldown(Player player) {
        return getRemainingEnderPearlCooldown(player, System.currentTimeMillis());
    }

    private int getRemainingEnderPearlCooldown(Player player, long currentTime) {
        if (player == null) return 0;

        UUID playerUUID = player.getUniqueId();
        if (!enderPearlCooldowns.containsKey(playerUUID)) return 0;

        long endTime = enderPearlCooldowns.get(playerUUID);
        return (int) Math.ceil(Math.max(0, (endTime - currentTime) / 1000.0));
    }

    /** Ticks for {@link Player#setCooldown} (20 ticks = 1 second). */
    public int getRemainingEnderPearlCooldownTicks(Player player) {
        if (player == null) return 0;
        UUID playerUUID = player.getUniqueId();
        if (!enderPearlCooldowns.containsKey(playerUUID)) return 0;
        long endTime = enderPearlCooldowns.get(playerUUID);
        long remainingMs = endTime - System.currentTimeMillis();
        if (remainingMs <= 0) return 0;
        return Math.max(1, (int) Math.ceil(remainingMs / 50.0));
    }

    /** Re-applies client cooldown on later ticks so config duration overrides vanilla's 1 second. */
    private void scheduleEnderPearlClientCooldownRefresh(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        Runnable apply = () -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) return;
            int t = getRemainingEnderPearlCooldownTicks(p);
            if (t > 0) {
                UseCooldowns.showRemaining(p, Material.ENDER_PEARL, t);
            }
        };
        Scheduler.runEntityTaskLater(player, apply, 1L);
        Scheduler.runEntityTaskLater(player, apply, 2L);
    }

    public boolean shouldDisableFlight(Player player) {
        if (player == null) return false;

        // If flight is enabled in combat by config or player isn't in combat, don't disable flight
        if (!disableFlightInCombat || !isInCombat(player)) {
            return false;
        }

        // Flight should be disabled - notify the player
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", player.getName());
        plugin.getMessageService().sendMessage(player, "combat_fly_disabled", placeholders);

        return true;
    }

    public void setTridentCooldown(Player player) {
        if (player == null) return;

        // Only set cooldown if enabled in config
        if (!tridentEnabled) {
            return;
        }

        // Check world-specific settings
        String worldName = player.getWorld().getName();
        if (worldTridentSettings.containsKey(worldName) && !worldTridentSettings.get(worldName)) {
            return; // Don't set cooldown in this world
        }

        // Check when the cooldown applies (apply_when)
        if (!tridentWhen.appliesWhile(isInCombat(player))) {
            return;
        }

        tridentCooldowns.put(player.getUniqueId(),
                System.currentTimeMillis() + (tridentCooldownTicks * 50L));

        // Show real client-side item cooldown overlay (config duration).
        if (tridentCooldownTicks > 0) {
            player.setCooldown(Material.TRIDENT, (int) tridentCooldownTicks);
            scheduleTridentClientCooldownRefresh(player);
        }
    }

    public boolean isTridentOnCooldown(Player player) {
        if (player == null) return false;

        // If all trident cooldowns are disabled globally, always return false
        if (!tridentEnabled) {
            return false;
        }

        // Check world-specific settings
        String worldName = player.getWorld().getName();
        if (worldTridentSettings.containsKey(worldName) && !worldTridentSettings.get(worldName)) {
            return false; // Cooldown disabled for this specific world
        }

        // Check when the cooldown applies (apply_when)
        if (!tridentWhen.appliesWhile(isInCombat(player))) {
            return false;
        }

        UUID playerUUID = player.getUniqueId();
        if (!tridentCooldowns.containsKey(playerUUID)) {
            return false;
        }

        long cooldownEndTime = tridentCooldowns.get(playerUUID);
        long currentTime = System.currentTimeMillis();

        if (currentTime > cooldownEndTime) {
            tridentCooldowns.remove(playerUUID);
            return false;
        }

        return true;
    }

    public boolean isTridentBanned(Player player) {
        if (player == null) return false;
        return isTridentBannedInWorld(player.getWorld().getName());
    }

    public boolean isTridentBannedInWorld(String worldName) {
        if (worldName == null) {
            return false;
        }
        return worldTridentBannedSettings.getOrDefault(worldName, false);
    }

    public void refreshCombatOnTridentLand(Player player) {
        if (player == null || !refreshCombatOnTridentLand) return;

        // Only refresh if player is already in combat
        if (!hasTimedCombat(player, System.currentTimeMillis())) return;

        UUID playerUUID = player.getUniqueId();
        long newEndTime = System.currentTimeMillis() + (combatDurationTicks * 50L);
        long currentEndTime = playersInCombat.getOrDefault(playerUUID, 0L);

        // Only extend the combat time, don't shorten it
        if (newEndTime > currentEndTime) {
            playersInCombat.put(playerUUID, newEndTime);

            // Debug message if debug is enabled
            plugin.debug("Refreshed combat time for " + player.getName() + " due to trident landing");
        }
    }

    /** Extends combat timer when a wind charge is thrown (if enabled and already tagged). */
    public void refreshCombatOnWindChargeThrow(Player player) {
        if (player == null || !refreshCombatOnWindChargeThrow) return;
        if (!hasTimedCombat(player, System.currentTimeMillis())) return;

        UUID playerUUID = player.getUniqueId();
        long newEndTime = System.currentTimeMillis() + (combatDurationTicks * 50L);
        long currentEndTime = playersInCombat.getOrDefault(playerUUID, 0L);

        if (newEndTime > currentEndTime) {
            playersInCombat.put(playerUUID, newEndTime);
            plugin.debug("Refreshed combat time for " + player.getName() + " due to wind charge throw");
        }
    }

    public int getRemainingTridentCooldown(Player player) {
        return getRemainingTridentCooldown(player, System.currentTimeMillis());
    }

    /** Ticks for {@link Player#setCooldown} (20 ticks = 1 second). */
    public int getRemainingTridentCooldownTicks(Player player) {
        if (player == null) return 0;
        UUID playerUUID = player.getUniqueId();
        if (!tridentCooldowns.containsKey(playerUUID)) return 0;
        long endTime = tridentCooldowns.get(playerUUID);
        long remainingMs = endTime - System.currentTimeMillis();
        if (remainingMs <= 0) return 0;
        return Math.max(1, (int) Math.ceil(remainingMs / 50.0));
    }

    /** Re-applies client cooldown on later ticks so config duration sticks. */
    private void scheduleTridentClientCooldownRefresh(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        Runnable apply = () -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) return;
            int t = getRemainingTridentCooldownTicks(p);
            if (t > 0) {
                UseCooldowns.showRemaining(p, Material.TRIDENT, t);
            }
        };
        Scheduler.runEntityTaskLater(player, apply, 1L);
        Scheduler.runEntityTaskLater(player, apply, 2L);
    }

    private int getRemainingTridentCooldown(Player player, long currentTime) {
        if (player == null) return 0;

        UUID playerUUID = player.getUniqueId();
        if (!tridentCooldowns.containsKey(playerUUID)) return 0;

        long endTime = tridentCooldowns.get(playerUUID);
        return (int) Math.ceil(Math.max(0, (endTime - currentTime) / 1000.0));
    }


    public void shutdown() {
        // Cancel the global countdown task
        if (globalCountdownTask != null) {
            globalCountdownTask.cancel();
            globalCountdownTask = null;
        }

        // Cancel the cleanup task
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }

        // Cancel all individual tasks
        combatTasks.values().forEach(Scheduler.Task::cancel);
        combatTasks.clear();

        playersInCombat.clear();
        combatOpponents.clear();
        combatOpponentGroups.clear();
        enderPearlCooldowns.clear();
        tridentCooldowns.clear();

        combatNametagManager.clearAllOnline();
        combatBossBars.values().forEach(BossBar::removeAll);
        combatBossBars.clear();
    }
}