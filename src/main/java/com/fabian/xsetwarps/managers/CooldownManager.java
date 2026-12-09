package com.fabian.xsetwarps.managers;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CooldownManager {

    private final DebugLogger.Context debug;

    // UUID -> (warpName -> timestamp of last use)
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();

    // UUID -> timestamp of last ANY warp use
    private final Map<UUID, Long> globalCooldowns = new ConcurrentHashMap<>();

    public CooldownManager(XSetWarps plugin) {
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
        debug.debug("CooldownManager", "CooldownManager initialized");
    }

    /**
     * Returns true if the player is still on cooldown for the given warp.
     */
    public boolean isOnCooldown(UUID uuid, String warpName, int cooldownSeconds) {
        if (uuid == null || warpName == null || cooldownSeconds <= 0) return false;
        Map<String, Long> playerCooldowns = cooldowns.get(uuid);
        if (playerCooldowns == null) return false;
        Long lastUse = playerCooldowns.get(warpName.toLowerCase(Locale.ROOT));
        if (lastUse == null) return false;
        boolean onCooldown = (System.currentTimeMillis() - lastUse) < (cooldownSeconds * 1000L);
        if (onCooldown) {
            debug.debug("CooldownManager", "Player " + uuid + " is on cooldown for warp: " + warpName);
        }
        return onCooldown;
    }

    /**
     * Returns the remaining cooldown in seconds (0 if not on cooldown).
     */
    public long getRemainingSeconds(UUID uuid, String warpName, int cooldownSeconds) {
        if (uuid == null || warpName == null || cooldownSeconds <= 0) return 0;
        Map<String, Long> playerCooldowns = cooldowns.get(uuid);
        if (playerCooldowns == null) return 0;
        Long lastUse = playerCooldowns.get(warpName.toLowerCase(Locale.ROOT));
        if (lastUse == null) return 0;
        long elapsed = System.currentTimeMillis() - lastUse;
        long remaining = (cooldownSeconds * 1000L) - elapsed;
        return remaining > 0 ? ((remaining - 1) / 1000) + 1 : 0;
    }

    /**
     * Registers a warp use for the given player (sets the cooldown timestamp).
     */
    public void setCooldown(UUID uuid, String warpName) {
        if (uuid == null || warpName == null) return;
        debug.debug("CooldownManager", "Setting cooldown for player " + uuid + " warp: " + warpName);
        cooldowns.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>())
                .put(warpName.toLowerCase(Locale.ROOT), System.currentTimeMillis());
    }

    /**
     * Returns the last warp name used by a player, or null if none.
     */
    public String getLastWarp(UUID uuid) {
        if (uuid == null) return null;
        Map<String, Long> playerCooldowns = cooldowns.get(uuid);
        if (playerCooldowns == null || playerCooldowns.isEmpty()) return null;
        return playerCooldowns.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    /**
     * Returns true if the player is still on global cooldown for ANY warp.
     */
    public boolean isOnGlobalCooldown(UUID uuid, int cooldownSeconds) {
        if (uuid == null || cooldownSeconds <= 0) return false;
        Long lastUse = globalCooldowns.get(uuid);
        if (lastUse == null) return false;
        return (System.currentTimeMillis() - lastUse) < (cooldownSeconds * 1000L);
    }

    /**
     * Returns the remaining global cooldown in seconds (0 if not on cooldown).
     */
    public long getGlobalRemainingSeconds(UUID uuid, int cooldownSeconds) {
        if (uuid == null || cooldownSeconds <= 0) return 0;
        Long lastUse = globalCooldowns.get(uuid);
        if (lastUse == null) return 0;
        long elapsed = System.currentTimeMillis() - lastUse;
        long remaining = (cooldownSeconds * 1000L) - elapsed;
        return remaining > 0 ? ((remaining - 1) / 1000) + 1 : 0;
    }

    /**
     * Registers a global warp use for the given player.
     */
    public void setGlobalCooldown(UUID uuid) {
        if (uuid == null) return;
        debug.debug("CooldownManager", "Setting global cooldown for player " + uuid);
        globalCooldowns.put(uuid, System.currentTimeMillis());
    }

    /**
     * Clears all cooldowns for a player (e.g. on disconnect).
     */
    public void clearCooldowns(UUID uuid) {
        if (uuid == null) return;
        debug.debug("CooldownManager", "Clearing all cooldowns for player " + uuid);
        cooldowns.remove(uuid);
        globalCooldowns.remove(uuid);
    }
}