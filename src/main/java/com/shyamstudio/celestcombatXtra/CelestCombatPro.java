package com.shyamstudio.celestcombatXtra;

import com.shyamstudio.celestcombatXtra.api.CelestCombatAPI;
import com.shyamstudio.celestcombatXtra.api.CombatAPIImpl;
import org.bstats.bukkit.Metrics;
import com.shyamstudio.celestcombatXtra.combat.CombatManager;
import com.shyamstudio.celestcombatXtra.combat.DeathAnimationManager;
import com.shyamstudio.celestcombatXtra.commands.CommandManager;
import com.shyamstudio.celestcombatXtra.configs.TimeFormatter;
import com.shyamstudio.celestcombatXtra.hooks.husksync.HuskSyncHook;
import com.shyamstudio.celestcombatXtra.hooks.protection.GriefPreventionHook;
import com.shyamstudio.celestcombatXtra.hooks.protection.LandsHook;
import com.shyamstudio.celestcombatXtra.hooks.protection.WorldGuardHook;
import com.shyamstudio.celestcombatXtra.language.LanguageManager;
import com.shyamstudio.celestcombatXtra.language.MessageService;
import com.shyamstudio.celestcombatXtra.features.poi.PoiManager;
import com.shyamstudio.celestcombatXtra.listeners.CombatDimensionListener;
import com.shyamstudio.celestcombatXtra.listeners.CombatListeners;
import com.shyamstudio.celestcombatXtra.listeners.EnderPearlListener;
import com.shyamstudio.celestcombatXtra.listeners.EnderchestLister;
import com.shyamstudio.celestcombatXtra.listeners.ElytraCombatAbuseListener;
import com.shyamstudio.celestcombatXtra.listeners.EnchantLimiterListener;
import com.shyamstudio.celestcombatXtra.listeners.ExplosiveControlsListener;
import com.shyamstudio.celestcombatXtra.listeners.ItemRestrictionListener;
import com.shyamstudio.celestcombatXtra.listeners.PoiCombatListener;
import com.shyamstudio.celestcombatXtra.listeners.TridentListener;
import com.shyamstudio.celestcombatXtra.protection.NewbieProtectionManager;
import com.shyamstudio.celestcombatXtra.rewards.KillRewardManager;
import com.shyamstudio.celestcombatXtra.configs.ConfigValidator;
import com.shyamstudio.celestcombatXtra.updates.ConfigUpdater;
import com.shyamstudio.celestcombatXtra.updates.LanguageUpdater;
import com.shyamstudio.celestcombatXtra.updates.UpdateChecker;
import com.sk89q.worldguard.WorldGuard;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

@Getter
@Accessors(chain = false)
public class CelestCombatPro extends JavaPlugin {
  @Getter
  private static CelestCombatPro instance;
  private boolean debugMode = getConfig().getBoolean("debug", false);
  private LanguageManager languageManager;
  private MessageService messageService;
  private UpdateChecker updateChecker;
  private ConfigUpdater configUpdater;
  private LanguageUpdater languageUpdater;
  private TimeFormatter timeFormatter;
  private CommandManager commandManager;
  private CombatManager combatManager;
  private KillRewardManager killRewardManager;
  private CombatListeners combatListeners;
  private EnderchestLister enderchestLister;
  private EnderPearlListener enderPearlListener;
  private TridentListener tridentListener;
  private EnchantLimiterListener enchantLimiterListener;
  private DeathAnimationManager deathAnimationManager;
  private NewbieProtectionManager newbieProtectionManager;
  private com.shyamstudio.celestcombatXtra.protection.AntiCleanManager antiCleanManager;
  private WorldGuardHook worldGuardHook;
  private GriefPreventionHook griefPreventionHook;
  private LandsHook landsHook;
  private HuskSyncHook huskSyncHook;
  private CombatAPIImpl combatAPI;
  private PoiManager poiManager;

  public static boolean hasWorldGuard = false;
  public static boolean hasGriefPrevention = false;
  public static boolean hasLands = false;
  public static boolean hasHuskSync = false;

  @Override
  public void onEnable() {
    long startTime = System.currentTimeMillis();
    instance = this;

    saveDefaultConfig();

    languageManager = new LanguageManager(this, LanguageManager.LanguageFileType.MESSAGES);
    languageUpdater = new LanguageUpdater(this, LanguageUpdater.LanguageFileType.MESSAGES);
    languageUpdater.checkAndUpdateLanguageFiles();

    messageService = new MessageService(this, languageManager);
    updateChecker = new UpdateChecker(this);
    // ports old configs onto the new commented template and writes a backup when needed
    configUpdater = new ConfigUpdater(this);
    configUpdater.checkAndUpdateConfig();
    timeFormatter = new TimeFormatter(this);

    deathAnimationManager = new DeathAnimationManager(this);
    combatManager = new CombatManager(this);
    poiManager = new PoiManager(this);
    killRewardManager = new KillRewardManager(this);
    newbieProtectionManager = new NewbieProtectionManager(this);
    combatListeners = new CombatListeners(this);
    getServer().getPluginManager().registerEvents(combatListeners, this);
    getServer().getPluginManager().registerEvents(new PoiCombatListener(this), this);

    enderchestLister = new EnderchestLister(this);
    getServer().getPluginManager().registerEvents(enderchestLister, this);

    enderPearlListener = new EnderPearlListener(this, combatManager);
    getServer().getPluginManager().registerEvents(enderPearlListener, this);

    tridentListener = new TridentListener(this, combatManager);
    getServer().getPluginManager().registerEvents(tridentListener, this);

    getServer().getPluginManager().registerEvents(new ItemRestrictionListener(this, combatManager), this);
    getServer().getPluginManager().registerEvents(new ElytraCombatAbuseListener(this, combatManager), this);
    getServer().getPluginManager().registerEvents(new ExplosiveControlsListener(this), this);
    enchantLimiterListener = new EnchantLimiterListener(this);
    getServer().getPluginManager().registerEvents(enchantLimiterListener, this);
    getServer().getPluginManager().registerEvents(new CombatDimensionListener(this, combatManager), this);
    getServer().getPluginManager().registerEvents(
        new com.shyamstudio.celestcombatXtra.listeners.CombatMountListener(this, combatManager), this);
    antiCleanManager = new com.shyamstudio.celestcombatXtra.protection.AntiCleanManager(this, combatManager);
    getServer().getPluginManager().registerEvents(antiCleanManager, this);

    // soft-depends can enable after us; wait until every plugin has finished onEnable
    getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener() {
      @org.bukkit.event.EventHandler
      public void onServerLoad(org.bukkit.event.server.ServerLoadEvent event) {
        initializeProtectionIntegrations();
      }
    }, this);

    commandManager = new CommandManager(this);
    commandManager.registerCommands();

    combatAPI = new CombatAPIImpl(this, combatManager);
    CelestCombatAPI.initialize(combatAPI);

    setupBtatsMetrics();

    long loadTime = System.currentTimeMillis() - startTime;
    getLogger().info("CelestCombat Xtra has been enabled! (Loaded in " + loadTime + "ms)");
  }

  @Override
  public void onDisable() {
    if (combatManager != null) {
      combatManager.shutdown();
    }

    if(combatListeners != null) {
      combatListeners.shutdown();
    }

    if (enderPearlListener != null) {
      enderPearlListener.shutdown();
    }

    if (tridentListener != null) {
      tridentListener.shutdown();
    }

    if (worldGuardHook != null) {
      worldGuardHook.cleanup();
    }

    if (griefPreventionHook != null) {
      griefPreventionHook.cleanup();
    }

    if (landsHook != null) {
      landsHook.cleanup();
    }

    if (huskSyncHook != null) {
      huskSyncHook.cleanup();
    }

    if (killRewardManager != null) {
      killRewardManager.shutdown();
    }

    if (newbieProtectionManager != null) {
      newbieProtectionManager.shutdown();
    }

    if (antiCleanManager != null) {
      antiCleanManager.shutdown();
    }

    if (poiManager != null) {
      poiManager.shutdown();
    }

    CelestCombatAPI.shutdown();

    getLogger().info("CelestCombat Xtra has been disabled!");
  }

  private void checkProtectionPlugins() {
    hasWorldGuard = isPluginEnabled("WorldGuard") && isWorldGuardAPIAvailable();
    if (hasWorldGuard) {
      getLogger().info("WorldGuard integration enabled successfully!");
    }

    hasGriefPrevention = isPluginEnabled("GriefPrevention") && isGriefPreventionAPIAvailable();
    if (hasGriefPrevention) {
      getLogger().info("GriefPrevention integration enabled successfully!");
    }

    hasLands = isPluginEnabled("Lands") && isLandsAPIAvailable();
    if (hasLands) {
      getLogger().info("Lands integration enabled successfully!");
    }

    hasHuskSync = isPluginEnabled("HuskSync") && isHuskSyncAPIAvailable();
    if (hasHuskSync) {
      getLogger().info("HuskSync integration enabled successfully!");
    }
  }

  private void initializeProtectionIntegrations() {
    checkProtectionPlugins();

    // WG soft-depend is ready — reload POIs that need region lookups
    if (poiManager != null) {
      poiManager.reloadFromConfig();
      poiManager.rescanOnlinePlayers();
    }

    updateProtectionHooks();
    ConfigValidator.logIssues(this, ConfigValidator.collectIssues(this));
  }

  /** Starts, stops or refreshes each integration so it matches the config. Runs at startup and on every reload. */
  private void updateProtectionHooks() {
    boolean wantsSafeZones = hasWorldGuard && getConfig().getBoolean("safezone_protection.enabled", false);
    if (!wantsSafeZones && worldGuardHook != null) {
      worldGuardHook.cleanup();
      HandlerList.unregisterAll(worldGuardHook);
      worldGuardHook = null;
    } else if (wantsSafeZones && worldGuardHook == null) {
      worldGuardHook = new WorldGuardHook(this, combatManager);
      getServer().getPluginManager().registerEvents(worldGuardHook, this);
    } else if (worldGuardHook != null) {
      worldGuardHook.reloadConfig();
    }

    String backend = getConfig().getString("claim_protection.backend", "auto").toLowerCase(Locale.ROOT);
    boolean claims = getConfig().getBoolean("claim_protection.enabled", false);
    boolean wantsGriefPrevention = claims && hasGriefPrevention
        && ("griefprevention".equals(backend) || "auto".equals(backend));
    boolean wantsLands = claims && hasLands
        && ("lands".equals(backend) || ("auto".equals(backend) && !hasGriefPrevention));
    if (!wantsGriefPrevention && griefPreventionHook != null) {
      griefPreventionHook.cleanup();
      HandlerList.unregisterAll(griefPreventionHook);
      griefPreventionHook = null;
    } else if (wantsGriefPrevention && griefPreventionHook == null) {
      griefPreventionHook = new GriefPreventionHook(this, combatManager);
      getServer().getPluginManager().registerEvents(griefPreventionHook, this);
    } else if (griefPreventionHook != null) {
      griefPreventionHook.reloadConfig();
    }
    if (!wantsLands && landsHook != null) {
      landsHook.cleanup();
      HandlerList.unregisterAll(landsHook);
      landsHook = null;
    } else if (wantsLands && landsHook == null) {
      landsHook = new LandsHook(this, combatManager);
      getServer().getPluginManager().registerEvents(landsHook, this);
    } else if (landsHook != null) {
      landsHook.reloadConfig();
    }

    boolean wantsHuskSync = hasHuskSync && getConfig().getBoolean("husksync.enabled", true);
    if (!wantsHuskSync && huskSyncHook != null) {
      huskSyncHook.cleanup();
      HandlerList.unregisterAll(huskSyncHook);
      huskSyncHook = null;
      combatManager.setHuskSyncHook(null);
    } else if (wantsHuskSync && huskSyncHook == null) {
      huskSyncHook = new HuskSyncHook(this);
      getServer().getPluginManager().registerEvents(huskSyncHook, this);
      combatManager.setHuskSyncHook(huskSyncHook);
    }
    debug("Integrations: safe zones=" + wantsSafeZones + ", GriefPrevention=" + wantsGriefPrevention
        + ", Lands=" + wantsLands + ", HuskSync=" + wantsHuskSync);
  }

  private boolean isPluginEnabled(String pluginName) {
    Plugin plugin = getServer().getPluginManager().getPlugin(pluginName);
    return plugin != null && plugin.isEnabled();
  }

  private boolean isWorldGuardAPIAvailable() {
    try {
      Class.forName("com.sk89q.worldguard.WorldGuard");
      return WorldGuard.getInstance() != null;
    } catch (ClassNotFoundException | NoClassDefFoundError e) {
      return false;
    }
  }

  private boolean isGriefPreventionAPIAvailable() {
    try {
      Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention");
      return true;
    } catch (ClassNotFoundException | NoClassDefFoundError e) {
      return false;
    }
  }

  private boolean isLandsAPIAvailable() {
    try {
      Class.forName("me.angeschossen.lands.api.LandsIntegration");
      return true;
    } catch (ClassNotFoundException | NoClassDefFoundError e) {
      return false;
    }
  }

  private boolean isHuskSyncAPIAvailable() {
    try {
      Class.forName("net.william278.husksync.event.BukkitDataSaveEvent");
      return net.william278.husksync.api.BukkitHuskSyncAPI.getInstance() != null;
    } catch (ClassNotFoundException | NoClassDefFoundError e) {
      return false;
    }
  }

  private void setupBtatsMetrics() {
    Scheduler.runTask(() -> {
      try {
        int pluginId = 30372; // https://bstats.org/plugin/bukkit/celestcombatxtra/30372
        new Metrics(this, pluginId);
        if (debugMode) {
          getLogger().info("bStats metrics enabled (ID: 30372). Data appears on bstats.org within ~30 min.");
        }
      } catch (Throwable t) {
        getLogger().warning("Failed to initialize bStats: " + t.getMessage());
      }
    });
  }

  public long getTimeFromConfig(String path, String defaultValue) {
    return timeFormatter.getTimeFromConfig(path, defaultValue);
  }

  public long getTimeFromConfigInMilliseconds(String path, String defaultValue) {
    long ticks = timeFormatter.getTimeFromConfig(path, defaultValue);
    return ticks * 50L; // Convert ticks to milliseconds
  }

  public void refreshTimeCache() {
    if (timeFormatter != null) {
      timeFormatter.clearCache();
    }
  }

  public void debug(String message) {
    if (debugMode) {
      getLogger().info("[DEBUG] " + message);
    }
  }

  public boolean isActionBarDisabled() {
    return getConfig().getBoolean("disable_actionbar", false);
  }

  public void sendActionBar(Player player, BaseComponent... components) {
    if (isActionBarDisabled() || player == null) return;
    player.spigot().sendMessage(ChatMessageType.ACTION_BAR, components);
  }

  /**
   * Re-reads config.yml and the messages and applies them everywhere.
   *
   * @return materials skipped in {@code item_restrictions.cooldowned_items} because they have their own section
   */
  public List<String> reloadEverything() {
    reloadConfig();
    debugMode = getConfig().getBoolean("debug", false);
    languageManager.reloadLanguages();
    messageService.clearKeyExistsCache();
    refreshTimeCache();

    combatManager.reloadConfig();
    killRewardManager.loadConfig();
    newbieProtectionManager.reloadConfig();
    updateProtectionHooks();
    poiManager.reloadFromConfig();
    poiManager.rescanOnlinePlayers();
    return List.of();
  }
}