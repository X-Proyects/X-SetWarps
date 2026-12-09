package com.fabian.xsetwarps.commands;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.managers.WarpManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.Locale;

public class SetWarpCommand implements CommandExecutor {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public SetWarpCommand(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        debug.debug("SetWarpCommand", "onCommand() called by " + sender.getName() + ", args: " + String.join(" ", args));
        LanguageManager lang = plugin.getLanguageManager();

        if (!(sender instanceof Player)) {
            sender.sendMessage(lang.getMessage("only-players"));
            return true;
        }

        Player player = (Player) sender;
        if (!player.hasPermission("xsetwarps.setwarp")) {
            player.sendMessage(lang.getMessage(player, "no-permission"));
            return true;
        }

        if (args.length < 1) {
            player.sendMessage(lang.getMessage(player, "usage-setwarp"));
            return true;
        }

        String warpName = args[0];
        if (!WarpManager.isValidWarpName(warpName)) {
            player.sendMessage(lang.getMessage(player, "invalid-warp-name"));
            return true;
        }

        String identifier = Warp.DEFAULT_IDENTIFIER;
        StringBuilder descriptionBuilder = new StringBuilder();

        // Parse arguments: /setwarp <name> [id:<category>|existing_id] [description...]
        if (args.length >= 2) {
            String secondArg = args[1];
            String lowerSecond = secondArg.toLowerCase(Locale.ROOT);
            int descStartIndex = 1;

            if (lowerSecond.startsWith("id:") || lowerSecond.startsWith("cat:")) {
                String explicitId = lowerSecond.substring(lowerSecond.indexOf(':') + 1);
                if (WarpManager.isValidWarpName(explicitId)) {
                    identifier = explicitId;
                    descStartIndex = 2;
                }
            } else {
                File identifierFile = new File(plugin.getDataFolder(), "warps/" + lowerSecond + ".yml");
                if (lowerSecond.equals("warps") || identifierFile.exists()) {
                    identifier = lowerSecond;
                    descStartIndex = 2;
                }
            }

            for (int i = descStartIndex; i < args.length; i++) {
                if (descriptionBuilder.length() > 0) descriptionBuilder.append(" ");
                descriptionBuilder.append(args[i]);
            }
        }

        String description = descriptionBuilder.toString();
        debug.debug("SetWarpCommand", "Creating warp: " + warpName + ", identifier: " + identifier + ", desc: " + description);

        boolean bypassLimit = player.hasPermission("xsetwarps.bypass-limit");
        Warp warp = new Warp(warpName, player.getLocation(), description, player.getName(), identifier);
        boolean saved = plugin.getWarpManager().saveWarp(warp, bypassLimit);

        if (!saved) {
            int maxWarps = plugin.getConfig().getInt("warps.max-warps", -1);
            debug.debug("SetWarpCommand", "Max warps limit reached (" + maxWarps + ") for warp: " + warpName);
            player.sendMessage(lang.getMessage(player, "warps-limit-reached", "%limit%", String.valueOf(maxWarps)));
            return true;
        }

        player.sendMessage(lang.getMessage(player, "warp-set", "%warp%", warpName));
        return true;
    }
}
