package com.fabian.xsetwarps.listeners;

import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.LanguageManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerJoinListener implements Listener {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    public PlayerJoinListener(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        debug.debug("PlayerJoinListener", "Player joined: " + player.getName());

        if (!player.hasPermission("xsetwarps.admin")) return;

        UpdateChecker updateChecker = plugin.getUpdateChecker();
        if (updateChecker != null && plugin.getConfig().getBoolean("updates.notify-on-join", true)) {
            if (updateChecker.isUpdateAvailable()) {
                debug.debug("PlayerJoinListener", "Notifying admin " + player.getName() + " about update");
                LanguageManager lang = plugin.getLanguageManager();
                String current = plugin.getDescription().getVersion();
                String latest = updateChecker.getLatestVersion();

                player.sendMessage(lang.getMessage(player, "update-available", "%current%", current, "%latest%", latest));
                player.sendMessage(lang.getMessage(player, "update-download", "%url%", updateChecker.getDownloadUrl()));
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        debug.debug("PlayerJoinListener", "Player quit: " + player.getName());
        plugin.getTeleportManager().cancelPending(player.getUniqueId());
        plugin.getCooldownManager().clearCooldowns(player.getUniqueId());
        if (player.getUniqueId().equals(debug.getDebugPlayer())) {
            debug.setDebugPlayer(null);
        }
    }
}