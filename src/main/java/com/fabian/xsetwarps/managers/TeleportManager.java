package com.fabian.xsetwarps.managers;

import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.SoundUtil;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.events.WarpTeleportEvent;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified teleportation handler for both commands and GUI clicks.
 * Uses X-API's {@link SchedulerUtil} and {@link SoundUtil} for full Folia and
 * cross-version (1.8.8-26.3+) compatibility, and prevents duplicate pending teleports.
 */
public class TeleportManager {

    private final XSetWarps plugin;
    private final DebugLogger.Context debug;
    private final Map<UUID, SchedulerUtil.TaskWrapper> pendingTeleports = new ConcurrentHashMap<>();

    public TeleportManager(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
    }

    /**
     * Checks permissions, cooldowns, and initiates either a delayed or instant warp teleport.
     *
     * @return true if the player passed checks and the teleport started/executed, false otherwise.
     */
    public boolean initiateTeleport(Player player, Warp warp) {
        if (player == null || warp == null) return false;

        LanguageManager lang = plugin.getLanguageManager();
        WarpManager warpManager = plugin.getWarpManager();

        if (!warpManager.hasWarpAccess(player, warp)) {
            player.sendMessage(lang.getMessage(player, "no-permission"));
            return false;
        }

        CooldownManager cooldownManager = plugin.getCooldownManager();
        int globalDefault = plugin.getConfig().getInt("teleport.cooldown", 0);
        int cooldownSeconds = warp.getEffectiveCooldown(globalDefault);

        if (!warpManager.hasBypassCooldown(player)) {
            if (cooldownManager.isOnCooldown(player.getUniqueId(), warp.getName(), cooldownSeconds)) {
                long remaining = cooldownManager.getRemainingSeconds(player.getUniqueId(), warp.getName(), cooldownSeconds);
                player.sendMessage(lang.getMessage(player, "warp-cooldown",
                        "%warp%", warp.getName(),
                        "%seconds%", String.valueOf(remaining)));
                return false;
            }

            int globalCooldownSeconds = plugin.getConfig().getInt("teleport.global-cooldown", 0);
            if (cooldownManager.isOnGlobalCooldown(player.getUniqueId(), globalCooldownSeconds)) {
                long remaining = cooldownManager.getGlobalRemainingSeconds(player.getUniqueId(), globalCooldownSeconds);
                player.sendMessage(lang.getMessage(player, "warp-global-cooldown",
                        "%seconds%", String.valueOf(remaining)));
                return false;
            }
        }

        int delaySeconds = plugin.getConfig().getInt("teleport.delay", 0);
        if (delaySeconds > 0) {
            startDelayedTeleport(player, warp, delaySeconds);
        } else {
            executeTeleport(player, warp);
        }
        return true;
    }

    private void startDelayedTeleport(Player player, Warp warp, int delaySeconds) {
        cancelPending(player.getUniqueId());
        debug.debug("TeleportManager", "Starting delayed teleport for " + player.getName() + " to " + warp.getName() + " (" + delaySeconds + "s)");

        LanguageManager lang = plugin.getLanguageManager();
        Location startLocation = player.getLocation().clone();
        double tolerance = plugin.getConfig().getDouble("teleport.move-tolerance", 0.5);
        double toleranceSq = tolerance * tolerance;

        player.sendMessage(lang.getMessage(player, "warp-delay",
                "%warp%", warp.getName(),
                "%seconds%", String.valueOf(delaySeconds)));

        UUID uuid = player.getUniqueId();
        final SchedulerUtil.TaskWrapper[] holder = new SchedulerUtil.TaskWrapper[1];
        holder[0] = SchedulerUtil.runEntityTimer(plugin, player, new Runnable() {
            int ticksRemaining = delaySeconds * 20;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancelAndRemove();
                    return;
                }

                if (plugin.getConfig().getBoolean("teleport.cancel-on-move", true)) {
                    Location current = player.getLocation();
                    if (current.getWorld() != startLocation.getWorld()
                            || current.distanceSquared(startLocation) > toleranceSq) {
                        player.sendMessage(lang.getMessage(player, "warp-delay-cancelled", "%warp%", warp.getName()));
                        cancelAndRemove();
                        return;
                    }
                }

                ticksRemaining--;
                if (ticksRemaining <= 0) {
                    cancelAndRemove();
                    executeTeleport(player, warp);
                }
            }

            private void cancelAndRemove() {
                if (holder[0] != null) {
                    pendingTeleports.remove(uuid, holder[0]);
                    holder[0].cancel();
                }
            }
        }, 1L, 1L);

        if (holder[0] != null) {
            pendingTeleports.put(uuid, holder[0]);
        }
    }

    public void executeTeleport(Player player, Warp warp) {
        if (player == null || !player.isOnline() || warp == null) return;

        LanguageManager lang = plugin.getLanguageManager();
        Location loc = warp.getLocation();
        if (loc == null) {
            debug.debug("TeleportManager", "World not loaded for warp " + warp.getName() + ": " + warp.getWorldName());
            player.sendMessage(lang.getMessage(player, "world-not-loaded", "%world%", warp.getWorldName()));
            return;
        }

        WarpTeleportEvent event = new WarpTeleportEvent(player, warp);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            debug.debug("TeleportManager", "Teleport cancelled by WarpTeleportEvent for " + player.getName());
            return;
        }

        int globalDefault = plugin.getConfig().getInt("teleport.cooldown", 0);
        int cooldownSeconds = warp.getEffectiveCooldown(globalDefault);
        if (cooldownSeconds > 0) {
            plugin.getCooldownManager().setCooldown(player.getUniqueId(), warp.getName());
        }

        int globalCooldownSeconds = plugin.getConfig().getInt("teleport.global-cooldown", 0);
        if (globalCooldownSeconds > 0) {
            plugin.getCooldownManager().setGlobalCooldown(player.getUniqueId());
        }

        playConfiguredSound(player.getLocation());

        SchedulerUtil.teleport(plugin, player, loc, () -> {
            if (!player.isOnline()) return;
            playConfiguredSound(player.getLocation());
            player.sendMessage(lang.getMessage(player, "warp-teleport", "%warp%", warp.getName()));
        });
    }

    private void playConfiguredSound(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        if (!plugin.getConfig().getBoolean("teleport.effects.enabled", true)) return;
        if (!plugin.getConfig().getBoolean("teleport.effects.sound.enabled", true)) return;

        String soundName = plugin.getConfig().getString("teleport.effects.sound.name", "ENTITY_ENDERMAN_TELEPORT");
        float volume = (float) plugin.getConfig().getDouble("teleport.effects.sound.volume", 1.0);
        float pitch = (float) plugin.getConfig().getDouble("teleport.effects.sound.pitch", 1.0);

        if (SoundUtil.resolve(soundName) != null) {
            SoundUtil.play(loc, soundName, volume, pitch);
        } else {
            SoundUtil.play(loc, "ENTITY_ENDERMAN_TELEPORT", volume, pitch);
        }
    }

    public void cancelPending(UUID uuid) {
        if (uuid == null) return;
        SchedulerUtil.TaskWrapper task = pendingTeleports.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    public void cancelAll() {
        for (SchedulerUtil.TaskWrapper task : pendingTeleports.values()) {
            if (task != null) {
                task.cancel();
            }
        }
        pendingTeleports.clear();
    }
}
