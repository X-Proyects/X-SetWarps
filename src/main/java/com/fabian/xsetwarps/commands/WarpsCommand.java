package com.fabian.xsetwarps.commands;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.managers.WarpManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class WarpsCommand implements CommandExecutor {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public WarpsCommand(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        debug.debug("WarpsCommand", "onCommand() called by " + sender.getName() + " (label=" + label + ")");
        LanguageManager lang = plugin.getLanguageManager();

        boolean isGuiAlias = label != null && label.equalsIgnoreCase("warpgui");
        boolean hasPermission = isGuiAlias
                ? (sender.hasPermission("xsetwarps.warpgui") || sender.hasPermission("xsetwarps.warps"))
                : (sender.hasPermission("xsetwarps.warps") || sender.hasPermission("xsetwarps.warpgui"));

        if (!hasPermission) {
            TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
            return true;
        }

        if (!(sender instanceof Player)) {
            TextUtil.send(sender, lang.getMessage("only-players"));
            return true;
        }

        Player player = (Player) sender;
        WarpManager warpManager = plugin.getWarpManager();

        // Direct teleport support when called as /warpgui <warp> or /warps <warp>
        if (args.length > 0) {
            Warp directWarp = warpManager.getWarp(args[0]);
            if (directWarp != null) {
                plugin.getTeleportManager().initiateTeleport(player, directWarp);
                return true;
            }
            player.sendMessage(lang.getMessage(player, "warp-not-found", "%warp%", args[0]));
            return true;
        }

        // If GUI is enabled (or explicitly invoked via /warpgui), open the warps list GUI
        if (plugin.getConfig().getBoolean("gui.enabled", true) || isGuiAlias) {
            debug.debug("WarpsCommand", "Opening GUI for " + sender.getName());
            plugin.getGuiManager().openWarpsListGUI(player, 1);
            return true;
        }

        // Fallback to text list if GUI disabled
        List<Warp> accessibleWarps = new ArrayList<>();
        for (Warp warp : warpManager.getAllWarps()) {
            if (warpManager.hasWarpAccess(player, warp)) {
                accessibleWarps.add(warp);
            }
        }

        if (accessibleWarps.isEmpty()) {
            debug.debug("WarpsCommand", "No accessible warps to list");
            player.sendMessage(lang.getMessage(player, "warps-list-empty"));
            return true;
        }

        accessibleWarps.sort(Comparator.comparing(Warp::getName, String.CASE_INSENSITIVE_ORDER));

        player.sendMessage(lang.getMessage(player, "warps-list-header",
                "%count%", String.valueOf(accessibleWarps.size())));
        debug.debug("WarpsCommand", "Listing " + accessibleWarps.size() + " warp(s) via text");

        for (Warp warp : accessibleWarps) {
            player.sendMessage(lang.getMessage(player, "warps-list-entry",
                    "%warp%", warp.getName(),
                    "%world%", warp.getWorldName(),
                    "%desc%", warp.getDescription().isEmpty() ? "-" : warp.getDescription()));
        }
        return true;
    }
}
