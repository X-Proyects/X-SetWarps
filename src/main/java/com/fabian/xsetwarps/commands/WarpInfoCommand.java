package com.fabian.xsetwarps.commands;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class WarpInfoCommand implements CommandExecutor {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public WarpInfoCommand(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        debug.debug("WarpInfoCommand", "onCommand() called by " + sender.getName() + ", args: " + String.join(" ", args));
        LanguageManager lang = plugin.getLanguageManager();

        if (!sender.hasPermission("xsetwarps.warpinfo")) {
            TextUtil.send(sender, lang.getMessage(sender, "no-permission"));
            return true;
        }

        if (args.length != 1) {
            TextUtil.send(sender, lang.getMessage(sender, "usage-warpinfo"));
            return true;
        }

        String warpName = args[0];
        Warp warp = plugin.getWarpManager().getWarp(warpName);

        if (warp == null) {
            debug.debug("WarpInfoCommand", "Warp not found: " + warpName);
            TextUtil.send(sender, lang.getMessage(sender, "warp-not-found", "%warp%", warpName));
            return true;
        }

        String desc = warp.getDescription().isEmpty() ? "-" : warp.getDescription();
        String coords = String.format(Locale.ROOT, "%.1f, %.1f, %.1f", warp.getX(), warp.getY(), warp.getZ());
        String created = DATE_FORMAT.format(Instant.ofEpochMilli(warp.getCreatedAt()));
        debug.debug("WarpInfoCommand", "Showing info for warp: " + warp.getName() + " at " + coords);

        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-header", "%warp%", warp.getName()));
        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-desc", "%desc%", desc));
        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-world", "%world%", warp.getWorldName()));
        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-coords", "%coords%", coords));
        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-creator", "%creator%", warp.getCreatedBy()));
        TextUtil.send(sender, lang.getMessage(sender, "warpinfo-created", "%date%", created));
        return true;
    }
}
