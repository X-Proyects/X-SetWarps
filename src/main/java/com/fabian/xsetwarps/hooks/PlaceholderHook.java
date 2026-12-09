package com.fabian.xsetwarps.hooks;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.models.Warp;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public class PlaceholderHook extends PlaceholderExpansion {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public PlaceholderHook(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @Override
    public String getIdentifier() {
        return "xsetwarps";
    }

    @Override
    public String getAuthor() {
        return "Fabian";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (params == null) return null;
        debug.debug("PlaceholderHook", "onRequest() params: " + params);

        if (params.equalsIgnoreCase("total")) {
            return String.valueOf(plugin.getWarpManager().getTotalWarpCount());
        }

        if (player == null) return null;

        if (params.equalsIgnoreCase("last_warp")) {
            String last = plugin.getCooldownManager().getLastWarp(player.getUniqueId());
            return last != null ? last : "-";
        }

        if (params.equalsIgnoreCase("global_cooldown")) {
            int globalCooldownSeconds = plugin.getConfig().getInt("teleport.global-cooldown", 0);
            long remaining = plugin.getCooldownManager().getGlobalRemainingSeconds(player.getUniqueId(), globalCooldownSeconds);
            return String.valueOf(remaining);
        }

        if (params.startsWith("cooldown_")) {
            String warpName = params.substring(9);
            Warp warp = plugin.getWarpManager().getWarp(warpName);
            int globalDefault = plugin.getConfig().getInt("teleport.cooldown", 0);
            int effectiveCooldown = warp != null ? warp.getEffectiveCooldown(globalDefault) : globalDefault;
            long remaining = plugin.getCooldownManager().getRemainingSeconds(player.getUniqueId(), warpName, effectiveCooldown);
            debug.debug("PlaceholderHook", "Cooldown placeholder for warp \"" + warpName + "\": " + remaining + "s remaining");
            return String.valueOf(remaining);
        }

        if (params.startsWith("has_")) {
            String warpName = params.substring(4);
            Warp warp = plugin.getWarpManager().getWarp(warpName);
            Player online = player.getPlayer();
            if (warp == null || online == null) {
                return "false";
            }
            return String.valueOf(plugin.getWarpManager().hasWarpAccess(online, warp));
        }

        if (params.startsWith("warp_world_")) {
            String warpName = params.substring(11);
            Warp warp = plugin.getWarpManager().getWarp(warpName);
            return warp != null ? warp.getWorldName() : "-";
        }

        if (params.startsWith("warp_desc_")) {
            String warpName = params.substring(10);
            Warp warp = plugin.getWarpManager().getWarp(warpName);
            return warp != null ? warp.getDescription() : "-";
        }

        debug.debug("PlaceholderHook", "Unresolved placeholder: " + params);
        return null;
    }
}