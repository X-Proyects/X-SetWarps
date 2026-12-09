package com.fabian.xsetwarps.commands;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class WarpCommand implements CommandExecutor {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public WarpCommand(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        debug.debug("WarpCommand", "onCommand() called by " + sender.getName() + ", args: " + String.join(" ", args));
        LanguageManager lang = plugin.getLanguageManager();

        if (!(sender instanceof Player)) {
            sender.sendMessage(lang.getMessage("only-players"));
            return true;
        }

        Player player = (Player) sender;
        if (!player.hasPermission("xsetwarps.warp")) {
            player.sendMessage(lang.getMessage(player, "no-permission"));
            return true;
        }

        if (args.length != 1) {
            player.sendMessage(lang.getMessage(player, "usage-warp"));
            return true;
        }

        String warpName = args[0];
        Warp warp = plugin.getWarpManager().getWarp(warpName);

        if (warp == null) {
            debug.debug("WarpCommand", "Warp not found: " + warpName);
            player.sendMessage(lang.getMessage(player, "warp-not-found", "%warp%", warpName));
            return true;
        }

        plugin.getTeleportManager().initiateTeleport(player, warp);
        return true;
    }
}
