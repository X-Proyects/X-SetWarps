package com.fabian.xsetwarps;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.config.ConfigManager;
import com.fabian.xapi.listeners.CommandFilterListener;
import com.fabian.xapi.metrics.Metrics;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.CommandUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.commands.*;
import com.fabian.xsetwarps.hooks.PlaceholderHook;
import com.fabian.xsetwarps.listeners.PlayerJoinListener;
import com.fabian.xsetwarps.managers.CooldownManager;
import com.fabian.xsetwarps.managers.GUIManager;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.managers.TeleportManager;
import com.fabian.xsetwarps.managers.WarpManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.Locale;

public class XSetWarps extends JavaPlugin {

    private static XSetWarps instance;

    private ConfigManager configManager;
    private DebugLogger.Context debug;
    private WarpManager warpManager;
    private LanguageManager languageManager;
    private CooldownManager cooldownManager;
    private TeleportManager teleportManager;
    private UpdateChecker updateChecker;
    private GUIManager guiManager;
    private CommandFilterListener commandFilterListener;
    private Metrics metrics;

    public static XSetWarps getInstance() {
        return instance;
    }

    public void logInfo(String message) {
        getLogger().info(message);
    }

    public void logWarning(String message) {
        getLogger().warning(message);
    }

    public void logError(String message) {
        getLogger().severe(message);
    }

    @Override
    public void onLoad() {
        instance = this;
        XAPI.init(this);

        try {
            XAPI.loadAdventureLibraries();
        } catch (Throwable t) {
            logWarning("Could not pre-load Adventure libraries via X-API: " + t.getMessage());
        }
    }

    @Override
    public void onEnable() {
        instance = this;

        try {
            saveDefaultConfig();
            migrateLegacyConfigKeysIfNeeded();

            this.configManager = XAPI.createConfigManager(this, "code");
            this.debug = DebugLogger.forPlugin(this, "X-SetWarps");
            this.debug.setDebug(getConfig().getBoolean("debug", false));
            this.debug.debug("Config", "ConfigManager initialized via X-API");

            this.languageManager = new LanguageManager(this);
            this.debug.debug("Config", "LanguageManager initialized");
        } catch (Exception e) {
            getLogger().severe("Failed to initialize config/language managers: " + e.getMessage());
            e.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        try {
            this.debug.debug("Init", "Initializing remaining managers...");
            this.warpManager = new WarpManager(this);
            this.cooldownManager = new CooldownManager(this);
            this.teleportManager = new TeleportManager(this);
            this.guiManager = new GUIManager(this);
            this.debug.debug("Init", "All managers initialized");

            // Register Commands via X-API CommandUtil
            this.debug.debug("Command", "Registering commands...");
            WarpTabCompleter tabCompleter = new WarpTabCompleter(this);

            PluginCommand mainCmd = getCommand("xsetwarp");
            if (mainCmd != null) {
                mainCmd.setExecutor(new MainCommand(this));
                mainCmd.setTabCompleter(tabCompleter);
            }

            CommandUtil.registerCommand(this, "setwarp", new SetWarpCommand(this), null,
                    "Create a warp", "/setwarp <name> [id:<category>] [description]", null, new String[0]);
            CommandUtil.registerCommand(this, "warp", new WarpCommand(this), tabCompleter,
                    "Teleport to a warp", "/warp <name>", null, new String[0]);
            CommandUtil.registerCommand(this, "delwarp", new DelWarpCommand(this), tabCompleter,
                    "Delete a warp", "/delwarp <name>", null, new String[0]);
            CommandUtil.registerCommand(this, "warps", new WarpsCommand(this), null,
                    "List warps or open the warps GUI", "/warps", null, new String[]{"warpgui"});
            CommandUtil.registerCommand(this, "warpinfo", new WarpInfoCommand(this), tabCompleter,
                    "View warp details", "/warpinfo <name>", null, new String[0]);
            this.debug.debug("Command", "All commands registered");

            // Register Listeners via X-API
            Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(this), this);
            XAPI.registerMenuListener(this);
            this.commandFilterListener = new CommandFilterListener(
                    this,
                    Arrays.asList("xsetwarps", "x-setwarps"),
                    false, false, false, false,
                    null,
                    () -> null
            );
            this.debug.debug("Init", "Listeners registered");

            // PlaceholderAPI Integration
            if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
                this.debug.debug("PAPI", "PlaceholderAPI found, registering hook");
                new PlaceholderHook(this).register();
            } else {
                this.debug.debug("PAPI", "PlaceholderAPI not found, skipping hook");
            }
        } catch (Exception e) {
            this.debug.debug("Init", "Failed to initialize managers", e);
            e.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // Check for updates via X-API
        if (getConfig().getBoolean("updates.check", true)) {
            this.debug.debug("Update", "Update checker enabled via X-API");
            this.updateChecker = XAPI.createUpdateChecker(this, 132480, key -> languageManager.getRawForUpdater(key));
            this.updateChecker.checkForUpdates();
        }

        // Initialize bStats Metrics via X-API
        setupMetrics();

        String version = getDescription().getVersion();
        String lang = getConfig().getString("language", "EN").toUpperCase(Locale.ROOT);

        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8] &7----------------------------------------------"));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8]   &aEnabled v" + version + "! Enjoy warping!"));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8]   &fStorage: &eYAML &7| &fLanguage: &e" + lang + " &7| &fX-API: &bv" + XAPI.getVersion()));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8] &7----------------------------------------------"));
    }

    @Override
    public void onDisable() {
        if (debug != null) {
            debug.debug("Init", "Plugin disabling...");
        }
        if (teleportManager != null) {
            teleportManager.cancelAll();
        }
        CommandUtil.unregisterCommand(this, "setwarp");
        CommandUtil.unregisterCommand(this, "warp");
        CommandUtil.unregisterCommand(this, "delwarp");
        CommandUtil.unregisterCommand(this, "warps");
        CommandUtil.unregisterCommand(this, "warpinfo");

        if (commandFilterListener != null) {
            commandFilterListener.unregister();
            commandFilterListener = null;
        }
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
        DebugLogger.unregister(this);

        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8] &7----------------------------------------------"));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8]   &cDisabled v" + getDescription().getVersion() + "! Out."));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-SetWarps&8] &7----------------------------------------------"));
    }

    private void setupMetrics() {
        if (getConfig().getBoolean("metrics", true)) {
            try {
                this.metrics = XAPI.createMetrics(this, 31698);
                this.metrics.addCustomChart(new Metrics.SimplePie("language", () ->
                        getConfig().getString("language", "en")));
                this.metrics.addCustomChart(new Metrics.SingleLineChart("warps_count", () ->
                        warpManager.getTotalWarpCount()));
                this.metrics.addCustomChart(new Metrics.SimplePie("gui_enabled", () ->
                        String.valueOf(getConfig().getBoolean("gui.enabled", true))));
                this.metrics.addCustomChart(new Metrics.SimplePie("per_warp_permission", () ->
                        String.valueOf(getConfig().getBoolean("warps.per-warp-permission", false))));
            } catch (Exception e) {
                logWarning("Could not start bStats Metrics: " + e.getMessage());
            }
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public WarpManager getWarpManager() {
        return warpManager;
    }

    public LanguageManager getLanguageManager() {
        return languageManager;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public TeleportManager getTeleportManager() {
        return teleportManager;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public GUIManager getGuiManager() {
        return guiManager;
    }

    /**
     * Migrates pre-v1.1 flat config keys only if any legacy key actually exists on disk,
     * keeping modern config comments completely untouched.
     */
    private void migrateLegacyConfigKeysIfNeeded() {
        reloadConfig();
        FileConfiguration config = getConfig();
        boolean changed = false;

        if (config.contains("metrics.enabled")) {
            if (!config.contains("metrics") || config.isConfigurationSection("metrics")) {
                boolean enabled = config.getBoolean("metrics.enabled", true);
                config.set("metrics.enabled", null);
                if (!config.isConfigurationSection("metrics") || config.getConfigurationSection("metrics").getKeys(false).isEmpty()) {
                    config.set("metrics", enabled);
                }
            }
            changed = true;
        }

        if (config.contains("check-updates")) {
            if (!config.contains("updates.check")) {
                config.set("updates.check", config.getBoolean("check-updates", true));
            }
            config.set("check-updates", null);
            changed = true;
        }

        String[][] migrations = {
                {"help-message", "commands.help-message"},
                {"max-warps", "warps.max-warps"},
                {"per-warp-permission", "warps.per-warp-permission"},
                {"cooldown", "teleport.cooldown"},
                {"delay", "teleport.delay"},
                {"delay-cancel-on-move", "teleport.cancel-on-move"},
                {"delay-move-tolerance", "teleport.move-tolerance"}
        };

        for (String[] migration : migrations) {
            if (config.contains(migration[0])) {
                if (!config.contains(migration[1])) {
                    config.set(migration[1], config.get(migration[0]));
                }
                config.set(migration[0], null);
                changed = true;
            }
        }

        if (config.contains("lenguage")) {
            if (!config.contains("language")) {
                config.set("language", config.get("lenguage"));
            }
            config.set("lenguage", null);
            changed = true;
        }

        if (changed) {
            saveConfig();
            reloadConfig();
        }
    }
}