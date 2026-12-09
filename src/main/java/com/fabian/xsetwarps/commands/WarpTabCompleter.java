package com.fabian.xsetwarps.commands;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.WarpManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.util.StringUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WarpTabCompleter implements TabCompleter {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public WarpTabCompleter(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        debug.debug("WarpTabCompleter", "Tab complete for command '" + command.getName() + "', args length: " + args.length);

        String cmdName = command.getName().toLowerCase();

        // Handle xsetwarp subcommands
        if (cmdName.equals("xsetwarp")) {
            boolean isAdmin = sender.hasPermission("xsetwarps.admin");
            boolean canExport = isAdmin || sender.hasPermission("xsetwarps.export");
            boolean canImport = isAdmin || sender.hasPermission("xsetwarps.import");

            if (args.length == 1) {
                List<String> subCommands = new ArrayList<>();
                if (isAdmin) {
                    subCommands.addAll(Arrays.asList("reload", "update", "version", "locate", "setwarpcooldown", "debug"));
                    if (sender.hasPermission("xsetwarps.admin.forcemessages")) {
                        subCommands.add("forcemessages");
                    }
                }
                if (canExport) {
                    subCommands.add("export");
                }
                if (canImport) {
                    subCommands.add("import");
                }
                StringUtil.copyPartialMatches(args[0], subCommands, completions);
                Collections.sort(completions);
            } else if (args.length == 2) {
                String sub = args[0].toLowerCase();
                if (sub.equals("locate") && isAdmin) {
                    List<String> languages = plugin.getLanguageManager().getAvailableLanguages();
                    StringUtil.copyPartialMatches(args[1], languages, completions);
                    Collections.sort(completions);
                } else if (sub.equals("import") && canImport) {
                    List<String> candidates = new ArrayList<>(Arrays.asList("essentials", "cmi", "all"));
                    File exportDir = new File(plugin.getDataFolder(), "exports");
                    if (exportDir.exists() && exportDir.isDirectory()) {
                        File[] files = exportDir.listFiles((dir, name) -> name.endsWith(".yml"));
                        if (files != null) {
                            for (File f : files) {
                                String fileName = f.getName();
                                candidates.add(fileName.substring(0, fileName.length() - 4));
                            }
                        }
                    }
                    StringUtil.copyPartialMatches(args[1], candidates, completions);
                    Collections.sort(completions);
                } else if (sub.equals("forcemessages") && isAdmin && sender.hasPermission("xsetwarps.admin.forcemessages")) {
                    StringUtil.copyPartialMatches(args[1], Arrays.asList("new", "keep"), completions);
                    Collections.sort(completions);
                } else if (sub.equals("setwarpcooldown") && isAdmin) {
                    List<String> warpNames = new ArrayList<>();
                    for (Warp warp : plugin.getWarpManager().getAllWarps()) {
                        warpNames.add(warp.getName());
                    }
                    StringUtil.copyPartialMatches(args[1], warpNames, completions);
                    Collections.sort(completions);
                }
            } else if (args.length == 3) {
                String sub = args[0].toLowerCase();
                if (sub.equals("setwarpcooldown") && isAdmin) {
                    StringUtil.copyPartialMatches(args[2], Arrays.asList("default", "0", "5", "10", "30", "60"), completions);
                    Collections.sort(completions);
                } else if (sub.equals("forcemessages") && isAdmin && sender.hasPermission("xsetwarps.admin.forcemessages")) {
                    if (args[1].equalsIgnoreCase("new") || args[1].equalsIgnoreCase("keep")) {
                        List<String> targets = new ArrayList<>();
                        targets.add("all");
                        targets.addAll(plugin.getLanguageManager().getAvailableLanguages());
                        StringUtil.copyPartialMatches(args[2], targets, completions);
                        Collections.sort(completions);
                    }
                } else if (sub.equals("export") && canExport) {
                    List<String> identifiers = new ArrayList<>(plugin.getWarpManager().getIdentifiers());
                    StringUtil.copyPartialMatches(args[2], identifiers, completions);
                    Collections.sort(completions);
                }
            }
            return completions;
        }

        // Handle warp-related commands (/warp, /delwarp, /warpinfo)
        if (args.length == 1) {
            WarpManager warpManager = plugin.getWarpManager();
            List<String> warpNames = new ArrayList<>();

            if (cmdName.equals("delwarp")) {
                if (sender.hasPermission("xsetwarps.delwarp")) {
                    for (Warp warp : warpManager.getAllWarps()) {
                        warpNames.add(warp.getName());
                    }
                }
            } else if (cmdName.equals("warpinfo")) {
                if (sender.hasPermission("xsetwarps.warpinfo")) {
                    for (Warp warp : warpManager.getAllWarps()) {
                        warpNames.add(warp.getName());
                    }
                }
            } else {
                if (sender.hasPermission("xsetwarps.warp")) {
                    for (Warp warp : warpManager.getAllWarps()) {
                        if (warpManager.hasWarpAccess(sender, warp)) {
                            warpNames.add(warp.getName());
                        }
                    }
                }
            }

            StringUtil.copyPartialMatches(args[0], warpNames, completions);
            Collections.sort(completions);
        }

        return completions;
    }
}
