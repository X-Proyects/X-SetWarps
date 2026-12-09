package com.fabian.xsetwarps.commands;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class MainCommand implements CommandExecutor {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public MainCommand(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        debug.debug("MainCommand", "onCommand() called by " + sender.getName() + ", args: " + String.join(" ", args));
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length == 0) {
            if (!sender.hasPermission("xsetwarps.admin")) {
                TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
                return true;
            }
            if (plugin.getConfig().getBoolean("commands.help-message", true)) {
                sendHelp(sender);
            } else {
                TextUtil.send(sender, lang.getMessage(sender, "help-brief"));
            }
            return true;
        }

        String subCommand = args[0].toLowerCase(Locale.ROOT);

        // export and import have their own dedicated permissions (admin OR specific perm)
        switch (subCommand) {
            case "export":
                if (!sender.hasPermission("xsetwarps.admin") && !sender.hasPermission("xsetwarps.export")) {
                    TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
                    return true;
                }
                handleExportCommand(sender, args);
                return true;
            case "import":
                if (!sender.hasPermission("xsetwarps.admin") && !sender.hasPermission("xsetwarps.import")) {
                    TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
                    return true;
                }
                handleImportCommand(sender, args);
                return true;
            default:
                break;
        }

        // All other subcommands require xsetwarps.admin
        if (!sender.hasPermission("xsetwarps.admin")) {
            TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
            return true;
        }

        switch (subCommand) {
            case "reload":
                debug.debug("MainCommand", "Executing reload subcommand");
                plugin.getConfigManager().reload();
                debug.setDebug(plugin.getConfig().getBoolean("debug", false));
                plugin.getLanguageManager().loadLanguage();
                plugin.getWarpManager().loadAllWarps();
                plugin.getGuiManager().reload();
                TextUtil.send(sender, lang.getMessage(sender, "reload-success"));
                debug.debug("MainCommand", "Reload complete");
                break;
            case "update":
                if (plugin.getUpdateChecker() != null) {
                    plugin.getUpdateChecker().checkForUpdates(sender);
                } else {
                    TextUtil.send(sender, lang.getMessage(sender, "update-error"));
                }
                break;
            case "version":
                TextUtil.send(sender, lang.getMessage(sender, "version-info", "%version%", plugin.getDescription().getVersion()));
                break;
            case "locate":
                handleLocateCommand(sender, args);
                break;
            case "setwarpcooldown":
                handleSetWarpCooldown(sender, args);
                break;
            case "forcemessages":
                if (!sender.hasPermission("xsetwarps.admin.forcemessages")) {
                    TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
                    return true;
                }
                handleForceMessagesCommand(sender, args);
                break;
            case "debug":
                handleDebugCommand(sender);
                break;
            case "help":
                sendHelp(sender);
                break;
            default:
                sendHelp(sender);
                break;
        }

        return true;
    }

    private void handleDebugCommand(CommandSender sender) {
        String prefix = plugin.getConfig().getString("prefix", "&8[&bX-SetWarps&8] &7");
        if (sender instanceof Player) {
            Player player = (Player) sender;
            UUID currentDebugPlayer = debug.getDebugPlayer();
            if (currentDebugPlayer != null && currentDebugPlayer.equals(player.getUniqueId())) {
                debug.setDebugPlayer(null);
                TextUtil.sendMessage(player, prefix + "&7Debug mode: &cdisabled");
            } else {
                debug.setDebugPlayer(player.getUniqueId());
                TextUtil.sendMessage(player, prefix + "&7Debug mode: &aenabled &7(messages sent to you)");
            }
        } else {
            boolean newDebugState = !plugin.getConfig().getBoolean("debug", false);
            plugin.getConfigManager().setValuePreservingComments("debug", newDebugState);
            debug.setDebug(newDebugState);
            TextUtil.send(sender, TextUtil.translateColors(
                    prefix + "&7Debug mode: " + (newDebugState ? "&aenabled &7(console)" : "&cdisabled")));
        }
    }

    private void handleLocateCommand(CommandSender sender, String[] args) {
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length < 2) {
            String current = lang.getCurrentLanguage().toLowerCase(Locale.ROOT);
            List<String> available = lang.getAvailableLanguages();
            TextUtil.send(sender, lang.getMessage(sender, "language-current", "%language%", current));
            TextUtil.send(sender, lang.getMessage(sender, "language-list", "%list%", String.join(", ", available)));
            return;
        }

        String newLang = args[1].toLowerCase(Locale.ROOT);
        boolean success = lang.setLanguage(newLang);

        if (success) {
            String current = lang.getCurrentLanguage().toLowerCase(Locale.ROOT);
            TextUtil.send(sender, lang.getMessage(sender, "language-changed", "%language%", current));
        } else {
            List<String> available = lang.getAvailableLanguages();
            TextUtil.send(sender, lang.getMessage(sender, "language-not-found", "%list%", String.join(", ", available)));
        }
    }

    private void sendHelp(CommandSender sender) {
        LanguageManager lang = plugin.getLanguageManager();
        TextUtil.send(sender, lang.getMessage(sender, "help-header"));
        TextUtil.send(sender, lang.getMessage(sender, "help-reload"));
        TextUtil.send(sender, lang.getMessage(sender, "help-update"));
        TextUtil.send(sender, lang.getMessage(sender, "help-version"));
        TextUtil.send(sender, lang.getMessage(sender, "help-locate"));
        TextUtil.send(sender, lang.getMessage(sender, "help-export"));
        TextUtil.send(sender, lang.getMessage(sender, "help-import"));
        TextUtil.send(sender, lang.getMessage(sender, "help-setwarpcooldown"));
        TextUtil.send(sender, lang.getMessage(sender, "help-forcemessages"));
        TextUtil.send(sender, lang.getMessage(sender, "help-setwarp"));
        TextUtil.send(sender, lang.getMessage(sender, "help-warp"));
        TextUtil.send(sender, lang.getMessage(sender, "help-delwarp"));
        TextUtil.send(sender, lang.getMessage(sender, "help-warps"));
        TextUtil.send(sender, lang.getMessage(sender, "help-warpinfo"));
    }

    private void handleExportCommand(CommandSender sender, String[] args) {
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length < 2) {
            TextUtil.send(sender, lang.getMessage(sender, "usage-export"));
            return;
        }

        String fileName = args[1];
        String identifier = args.length >= 3 ? args[2] : null;

        int count = plugin.getWarpManager().exportWarps(identifier, fileName);
        if (count >= 0) {
            String displayFile = fileName.endsWith(".yml") ? fileName : fileName + ".yml";
            TextUtil.send(sender, lang.getMessage(sender, "export-success",
                    "%count%", String.valueOf(count), "%file%", displayFile));
        } else if (count == -2) {
            TextUtil.send(sender, lang.getMessage(sender, "invalid-file-name"));
        } else {
            TextUtil.send(sender, lang.getMessage(sender, "export-failed"));
        }
    }

    private void handleImportCommand(CommandSender sender, String[] args) {
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length < 2) {
            TextUtil.send(sender, lang.getMessage(sender, "usage-import"));
            return;
        }

        String rawTarget = args[1];
        String target = rawTarget.toLowerCase(Locale.ROOT);

        switch (target) {
            case "essentials":
                handleImportPlugin(sender, "Essentials", "essentials");
                return;
            case "cmi":
                handleImportPlugin(sender, "CMI", "cmi");
                return;
            case "all":
                handleImportAll(sender);
                return;
            default:
                int count = plugin.getWarpManager().importWarps(rawTarget);
                if (count >= 0) {
                    TextUtil.send(sender, lang.getMessage(sender, "import-success", "%count%", String.valueOf(count)));
                    plugin.getWarpManager().loadAllWarps();
                } else if (count == -2) {
                    TextUtil.send(sender, lang.getMessage(sender, "invalid-file-name"));
                } else {
                    TextUtil.send(sender, lang.getMessage(sender, "import-file-not-found", "%file%", rawTarget));
                }
                break;
        }
    }

    private void handleImportPlugin(CommandSender sender, String displayName, String pluginName) {
        LanguageManager lang = plugin.getLanguageManager();

        int count;
        if (pluginName.equals("essentials")) {
            count = plugin.getWarpManager().importEssentialsWarps();
        } else if (pluginName.equals("cmi")) {
            count = plugin.getWarpManager().importCMIWarps();
        } else {
            count = -2;
        }

        if (count >= 0) {
            TextUtil.send(sender, lang.getMessage(sender, "import-plugin-success",
                    "%plugin%", displayName, "%count%", String.valueOf(count)));
            plugin.getWarpManager().loadAllWarps();
        } else if (count == -2) {
            TextUtil.send(sender, lang.getMessage(sender, "import-plugin-not-found", "%plugin%", displayName));
        } else {
            TextUtil.send(sender, lang.getMessage(sender, "import-file-not-found",
                    "%file%", displayName + "/warps.yml"));
        }
    }

    private void handleImportAll(CommandSender sender) {
        LanguageManager lang = plugin.getLanguageManager();

        Map<String, Integer> results = plugin.getWarpManager().importFromAllPlugins();
        if (results.isEmpty()) {
            TextUtil.send(sender, lang.getMessage(sender, "import-all-no-plugins"));
            return;
        }

        int total = 0;
        for (Map.Entry<String, Integer> entry : results.entrySet()) {
            int count = entry.getValue();
            if (count >= 0) {
                TextUtil.send(sender, lang.getMessage(sender, "import-all-result",
                        "%plugin%", entry.getKey(), "%count%", String.valueOf(count)));
                total += count;
            } else if (count == -1) {
                TextUtil.send(sender, lang.getMessage(sender, "import-file-not-found",
                        "%file%", entry.getKey() + "/warps.yml"));
            }
        }

        if (total > 0) {
            plugin.getWarpManager().loadAllWarps();
            TextUtil.send(sender, lang.getMessage(sender, "import-success", "%count%", String.valueOf(total)));
        }
    }

    private void handleForceMessagesCommand(CommandSender sender, String[] args) {
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length == 1) {
            String current = lang.getCurrentLanguage().toLowerCase(Locale.ROOT);
            List<String> available = lang.getAvailableLanguages();
            TextUtil.send(sender, lang.getMessage(sender, "force-messages-current", "%lang%", current));
            TextUtil.send(sender, lang.getMessage(sender, "language-list", "%list%", String.join(", ", available)));
            TextUtil.send(sender, lang.getMessage(sender, "force-messages-usage"));
            return;
        }

        String mode = args[1].toLowerCase(Locale.ROOT);

        if (args.length == 2) {
            TextUtil.send(sender, lang.getMessage(sender, "force-messages-usage"));
            return;
        }

        String target = args[2].toLowerCase(Locale.ROOT);
        List<String> available = lang.getAvailableLanguages();

        if (mode.equals("new")) {
            if (target.equals("all")) {
                int count = lang.forceResetAllMessages();
                TextUtil.send(sender, lang.getMessage(sender, "force-messages-reset-all", "%count%", String.valueOf(count)));
            } else {
                boolean executed = lang.forceResetMessages(target);
                if (!executed) {
                    TextUtil.send(sender, lang.getMessage(sender, "language-not-found", "%list%", String.join(", ", available)));
                } else if (lang.isCurrentLanguage(target)) {
                    TextUtil.send(sender, lang.getMessage(sender, "force-messages-reset-success", "%file%", target));
                } else {
                    TextUtil.send(sender, lang.getMessage(sender, "force-messages-reset-no-active", "%file%", target));
                }
            }
            return;
        }

        if (mode.equals("keep")) {
            if (target.equals("all")) {
                int count = lang.forceReloadAllMessages();
                TextUtil.send(sender, lang.getMessage(sender, "force-messages-all", "%count%", String.valueOf(count)));
            } else {
                boolean executed = lang.forceReloadMessages(target);
                if (!executed) {
                    TextUtil.send(sender, lang.getMessage(sender, "language-not-found", "%list%", String.join(", ", available)));
                } else if (lang.isCurrentLanguage(target)) {
                    TextUtil.send(sender, lang.getMessage(sender, "force-messages-success", "%file%", target));
                } else {
                    TextUtil.send(sender, lang.getMessage(sender, "force-messages-no-changes", "%file%", target));
                }
            }
            return;
        }

        TextUtil.send(sender, lang.getMessage(sender, "force-messages-invalid-mode"));
        TextUtil.send(sender, lang.getMessage(sender, "force-messages-usage"));
    }

    private void handleSetWarpCooldown(CommandSender sender, String[] args) {
        LanguageManager lang = plugin.getLanguageManager();

        if (args.length < 3) {
            TextUtil.send(sender, lang.getMessage(sender, "usage-setwarpcooldown"));
            return;
        }

        String warpName = args[1];
        String cooldownStr = args[2];
        int cooldown;

        if (cooldownStr.equalsIgnoreCase("default") || cooldownStr.equalsIgnoreCase("-1")) {
            cooldown = -1;
        } else {
            try {
                cooldown = Integer.parseInt(cooldownStr);
                if (cooldown < 0) {
                    TextUtil.send(sender, lang.getMessage(sender, "setwarpcooldown-invalid"));
                    return;
                }
            } catch (NumberFormatException e) {
                TextUtil.send(sender, lang.getMessage(sender, "setwarpcooldown-invalid"));
                return;
            }
        }

        Warp warp = plugin.getWarpManager().getWarp(warpName);
        if (warp == null) {
            TextUtil.send(sender, lang.getMessage(sender, "warp-not-found", "%warp%", warpName));
            return;
        }

        warp.setCooldown(cooldown);
        plugin.getWarpManager().saveWarp(warp, true);

        if (cooldown == -1) {
            TextUtil.send(sender, lang.getMessage(sender, "setwarpcooldown-reset", "%warp%", warp.getName()));
        } else {
            TextUtil.send(sender, lang.getMessage(sender, "setwarpcooldown-set",
                    "%warp%", warp.getName(), "%seconds%", String.valueOf(cooldown)));
        }
    }
}
