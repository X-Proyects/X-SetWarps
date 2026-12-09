package com.fabian.xsetwarps.managers;

import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.FileUtil;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Manages warps from multiple files (identifiers).
 * Each file in warps/ folder represents a group of warps.
 * Example: warps.yml, crates.yml, spawns.yml
 */
public class WarpManager {
    private final XSetWarps plugin;
    private final DebugLogger.Context debug;
    private final Map<String, Map<String, Warp>> warpsByFile; // fileName -> (lowerWarpName -> Warp)
    private final Map<String, FileConfiguration> configsByFile;
    private final Set<String> registeredPermissions = new HashSet<>();
    private final Object warpLock = new Object();

    public WarpManager(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
        this.warpsByFile = new LinkedHashMap<>();
        this.configsByFile = new HashMap<>();
        debug.debug("WarpManager", "Constructing WarpManager, loading warps...");
        loadAllWarps();
    }

    /**
     * Validates a warp name so it never creates nested YAML sections or invalid paths.
     */
    public static boolean isValidWarpName(String name) {
        return name != null && !name.isEmpty() && name.matches("[a-zA-Z0-9_-]+");
    }

    /**
     * Sanitizes a YAML file base name via X-API {@link FileUtil}.
     */
    public static String sanitizeFileName(String fileName) {
        return FileUtil.sanitizeYamlFileName(fileName);
    }

    /**
     * Centralized permission check for accessing a warp (shared across commands, GUI, tab-complete, and PAPI).
     */
    public boolean hasWarpAccess(CommandSender sender, Warp warp) {
        if (sender == null || warp == null) return false;

        if (warp.getPermission() != null && !warp.getPermission().trim().isEmpty()) {
            return sender.hasPermission(warp.getPermission().trim());
        }

        boolean perWarpPermission = plugin.getConfig().getBoolean("warps.per-warp-permission", false);
        boolean emptyPublic = plugin.getConfig().getBoolean("warps.empty-permission-public", true);

        if (perWarpPermission || !emptyPublic) {
            return sender.hasPermission("xsetwarps.warp.*")
                    || sender.hasPermission("xsetwarps.warp." + warp.getName().toLowerCase(Locale.ROOT));
        }

        return true;
    }

    /**
     * Checks whether a sender bypasses warp cooldowns (supports both canonical and legacy node).
     */
    public boolean hasBypassCooldown(CommandSender sender) {
        return sender != null && (sender.hasPermission("xsetwarps.bypass-cooldown")
                || sender.hasPermission("xsetwarps.bypass.cooldown"));
    }

    /**
     * Load all warp files from the warps folder.
     */
    public void loadAllWarps() {
        synchronized (warpLock) {
            debug.debug("WarpManager", "loadAllWarps() called");
            unregisterPermissions();

            warpsByFile.clear();
            configsByFile.clear();

            File warpsFolder = new File(plugin.getDataFolder(), "warps");
            if (!warpsFolder.exists()) {
                warpsFolder.mkdirs();
                debug.debug("WarpManager", "Created warps/ directory");
            }

            File[] files = warpsFolder.listFiles((dir, name) -> name.endsWith(".yml"));
            if (files != null) {
                Arrays.sort(files, Comparator.comparing(File::getName));
                debug.debug("WarpManager", "Found " + files.length + " warp file(s) in warps/");
                for (File file : files) {
                    String identifier = file.getName().substring(0, file.getName().length() - 4);
                    debug.debug("WarpManager", "Loading warp file: " + identifier + ".yml");
                    loadWarpsFromFile(identifier);
                }
            } else {
                debug.debug("WarpManager", "No warp files found in warps/");
            }

            if (!warpsByFile.containsKey("warps")) {
                File defaultFile = new File(warpsFolder, "warps.yml");
                if (!defaultFile.exists()) {
                    plugin.saveResource("warps/warps.yml", false);
                }
                loadWarpsFromFile("warps");
            }

            registerPermissions();
            debug.debug("WarpManager", "All warps loaded, total count: " + getTotalWarpCount());
        }
    }

    private void registerPermissions() {
        boolean perWarpPermission = plugin.getConfig().getBoolean("warps.per-warp-permission", false);
        boolean emptyPublic = plugin.getConfig().getBoolean("warps.empty-permission-public", true);

        for (Warp warp : getAllWarps()) {
            if (warp.getPermission() != null && !warp.getPermission().trim().isEmpty()) {
                registerPermission(warp.getPermission().trim());
            }
            if (perWarpPermission || !emptyPublic) {
                registerPermission("xsetwarps.warp." + warp.getName().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void registerPermission(String permission) {
        if (permission == null || permission.trim().isEmpty()) return;

        try {
            if (Bukkit.getPluginManager().getPermission(permission) == null) {
                Bukkit.getPluginManager().addPermission(
                        new Permission(permission, PermissionDefault.FALSE));
            }
            registeredPermissions.add(permission);
        } catch (Exception e) {
            plugin.logWarning("Failed to register permission: " + permission);
        }
    }

    private void unregisterPermissions() {
        for (String perm : registeredPermissions) {
            try {
                Permission existing = Bukkit.getPluginManager().getPermission(perm);
                if (existing != null) {
                    Bukkit.getPluginManager().removePermission(existing);
                }
            } catch (Exception ignored) {
            }
        }
        registeredPermissions.clear();
    }

    public void registerWarpPermission(Warp warp) {
        if (warp.getPermission() != null && !warp.getPermission().trim().isEmpty()) {
            registerPermission(warp.getPermission().trim());
        }
        if (plugin.getConfig().getBoolean("warps.per-warp-permission", false)
                || !plugin.getConfig().getBoolean("warps.empty-permission-public", true)) {
            registerPermission("xsetwarps.warp." + warp.getName().toLowerCase(Locale.ROOT));
        }
    }

    private void loadWarpsFromFile(String identifier) {
        File warpsFile = new File(plugin.getDataFolder(), "warps/" + identifier + ".yml");

        if (!warpsFile.exists()) {
            warpsFile.getParentFile().mkdirs();
            if (identifier.equals("warps")) {
                plugin.saveResource("warps/warps.yml", false);
            }
        }

        FileConfiguration config = YamlConfiguration.loadConfiguration(warpsFile);
        configsByFile.put(identifier, config);

        Map<String, Warp> warpsInFile = new LinkedHashMap<>();
        int count = 0;

        for (String key : config.getKeys(false)) {
            ConfigurationSection section = config.getConfigurationSection(key);
            if (section == null) continue;

            String worldName = section.getString("world", "world");
            double x = section.getDouble("x");
            double y = section.getDouble("y");
            double z = section.getDouble("z");
            float yaw = (float) section.getDouble("yaw");
            float pitch = (float) section.getDouble("pitch");
            String description = section.getString("description", "");
            String createdBy = section.getString("created-by", "unknown");
            long createdAt = section.getLong("created-at", System.currentTimeMillis());
            String permission = section.getString("permission", "");
            int cooldown = section.getInt("cooldown", -1);

            Warp warp = new Warp(key, worldName, x, y, z, yaw, pitch, description, createdBy, createdAt, identifier);
            warp.setPermission(permission);
            warp.setCooldown(cooldown);
            warpsInFile.put(key.toLowerCase(Locale.ROOT), warp);
            count++;
        }

        warpsByFile.put(identifier, warpsInFile);
        debug.debug("WarpManager", "Loaded " + count + " warp(s) from " + identifier + ".yml");
    }

    public boolean saveWarp(Warp warp) {
        return saveWarp(warp, false);
    }

    /**
     * Save a warp to its respective file based on identifier.
     * Existing warps (same name) can always be updated even if max-warps is reached.
     * If an existing warp is moved to a different category, it is removed from the old file.
     */
    public boolean saveWarp(Warp warp, boolean bypassLimit) {
        if (warp == null || !isValidWarpName(warp.getName())) {
            return false;
        }

        synchronized (warpLock) {
            debug.debug("WarpManager", "Saving warp: " + warp.getName() + " (category: " + warp.getCategory() + ")");
            String identifier = warp.getCategory();
            String lowerName = warp.getName().toLowerCase(Locale.ROOT);

            Warp existing = getWarp(warp.getName());
            boolean isNewWarp = (existing == null);

            if (isNewWarp && !bypassLimit) {
                int maxWarps = plugin.getConfig().getInt("warps.max-warps", -1);
                if (maxWarps > 0 && getTotalWarpCount() >= maxWarps) {
                    debug.debug("WarpManager", "Max warps limit reached (" + maxWarps + "), cannot save warp: " + warp.getName());
                    return false;
                }
            }

            // If updating an existing warp (possibly changing casing or moving category), remove old entry first
            if (existing != null) {
                String oldIdentifier = existing.getCategory();
                if (!oldIdentifier.equals(identifier) || !existing.getName().equals(warp.getName())) {
                    removeEntryFromFile(oldIdentifier, existing);
                }
            }

            Map<String, Warp> warpsInFile = warpsByFile.computeIfAbsent(identifier, k -> new LinkedHashMap<>());
            warpsInFile.put(lowerName, warp);

            FileConfiguration config = configsByFile.computeIfAbsent(identifier, k -> {
                File file = new File(plugin.getDataFolder(), "warps/" + identifier + ".yml");
                return YamlConfiguration.loadConfiguration(file);
            });

            String path = warp.getName();
            config.set(path + ".world", warp.getWorldName());
            config.set(path + ".x", warp.getX());
            config.set(path + ".y", warp.getY());
            config.set(path + ".z", warp.getZ());
            config.set(path + ".yaw", warp.getYaw());
            config.set(path + ".pitch", warp.getPitch());
            config.set(path + ".category", warp.getCategory());
            if (warp.getPermission() != null && !warp.getPermission().isEmpty()) {
                config.set(path + ".permission", warp.getPermission());
            } else {
                config.set(path + ".permission", null);
            }
            if (warp.getCooldown() >= 0) {
                config.set(path + ".cooldown", warp.getCooldown());
            } else {
                config.set(path + ".cooldown", null);
            }
            config.set(path + ".description", warp.getDescription());
            config.set(path + ".created-by", warp.getCreatedBy());
            config.set(path + ".created-at", warp.getCreatedAt());

            try {
                File file = new File(plugin.getDataFolder(), "warps/" + identifier + ".yml");
                if (!file.getParentFile().exists()) {
                    file.getParentFile().mkdirs();
                }
                config.save(file);
                registerWarpPermission(warp);
                debug.debug("WarpManager", "Warp saved successfully: " + warp.getName());
            } catch (IOException e) {
                debug.debug("WarpManager", "Failed to save warp: " + warp.getName(), e);
                e.printStackTrace();
                return false;
            }
            return true;
        }
    }

    private void removeEntryFromFile(String identifier, Warp oldWarp) {
        Map<String, Warp> oldMap = warpsByFile.get(identifier);
        if (oldMap != null) {
            oldMap.remove(oldWarp.getName().toLowerCase(Locale.ROOT));
        }
        FileConfiguration oldConfig = configsByFile.get(identifier);
        if (oldConfig != null) {
            oldConfig.set(oldWarp.getName(), null);
            try {
                File file = new File(plugin.getDataFolder(), "warps/" + identifier + ".yml");
                oldConfig.save(file);
            } catch (IOException e) {
                debug.debug("WarpManager", "Failed to remove old warp entry: " + oldWarp.getName(), e);
            }
        }
    }

    /**
     * Delete a warp from its file.
     */
    public void deleteWarp(String name) {
        if (name == null) return;
        synchronized (warpLock) {
            debug.debug("WarpManager", "Deleting warp: " + name);
            Warp warp = getWarp(name);
            if (warp == null) {
                debug.debug("WarpManager", "Warp not found for deletion: " + name);
                return;
            }

            removeEntryFromFile(warp.getCategory(), warp);
            debug.debug("WarpManager", "Warp deleted successfully: " + name);
        }
    }

    /**
     * Get a warp by name (searches all files).
     */
    public Warp getWarp(String name) {
        if (name == null) return null;
        String lowerName = name.toLowerCase(Locale.ROOT);
        synchronized (warpLock) {
            for (Map<String, Warp> warpsInFile : warpsByFile.values()) {
                Warp warp = warpsInFile.get(lowerName);
                if (warp != null) {
                    return warp;
                }
            }
        }
        return null;
    }

    public boolean warpExists(String name) {
        return getWarp(name) != null;
    }

    public int getTotalWarpCount() {
        synchronized (warpLock) {
            int count = 0;
            for (Map<String, Warp> warpsInFile : warpsByFile.values()) {
                count += warpsInFile.size();
            }
            return count;
        }
    }

    public Set<String> getWarpNames() {
        synchronized (warpLock) {
            Set<String> names = new LinkedHashSet<>();
            for (Map<String, Warp> warpsInFile : warpsByFile.values()) {
                for (Warp warp : warpsInFile.values()) {
                    names.add(warp.getName());
                }
            }
            return names;
        }
    }

    public Map<String, Warp> getWarpsByIdentifier(String identifier) {
        synchronized (warpLock) {
            Map<String, Warp> map = warpsByFile.get(identifier);
            return map != null ? new LinkedHashMap<>(map) : new LinkedHashMap<>();
        }
    }

    public Set<String> getIdentifiers() {
        synchronized (warpLock) {
            return new LinkedHashSet<>(warpsByFile.keySet());
        }
    }

    public List<Warp> getAllWarps() {
        synchronized (warpLock) {
            List<Warp> allWarps = new ArrayList<>();
            for (Map<String, Warp> warpsInFile : warpsByFile.values()) {
                allWarps.addAll(warpsInFile.values());
            }
            return allWarps;
        }
    }

    public Map<String, List<Warp>> getWarpsGroupedByIdentifier() {
        synchronized (warpLock) {
            Map<String, List<Warp>> grouped = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Warp>> entry : warpsByFile.entrySet()) {
                grouped.put(entry.getKey(), new ArrayList<>(entry.getValue().values()));
            }
            return grouped;
        }
    }

    private String resolveValidWorldName(String worldName) {
        if (worldName != null) {
            for (World w : Bukkit.getWorlds()) {
                if (w.getName().equalsIgnoreCase(worldName)) {
                    return w.getName();
                }
            }
        }
        List<World> worlds = Bukkit.getWorlds();
        return worlds.isEmpty() ? (worldName != null ? worldName : "world") : worlds.get(0).getName();
    }

    /**
     * Export warps from a specific identifier (or all) to a YAML file.
     * Returns the number of exported warps, -2 if filename is invalid, or -1 on IO error.
     */
    public int exportWarps(String identifier, String fileName) {
        String actualFileName = sanitizeFileName(fileName);
        if (actualFileName == null) {
            return -2;
        }

        List<Warp> warpsToExport;
        if (identifier != null && !identifier.isEmpty()) {
            warpsToExport = new ArrayList<>(getWarpsByIdentifier(identifier).values());
        } else {
            warpsToExport = getAllWarps();
        }

        YamlConfiguration export = new YamlConfiguration();
        for (Warp warp : warpsToExport) {
            String path = warp.getName();
            export.set(path + ".world", warp.getWorldName());
            export.set(path + ".x", warp.getX());
            export.set(path + ".y", warp.getY());
            export.set(path + ".z", warp.getZ());
            export.set(path + ".yaw", warp.getYaw());
            export.set(path + ".pitch", warp.getPitch());
            export.set(path + ".description", warp.getDescription());
            export.set(path + ".created-by", warp.getCreatedBy());
            export.set(path + ".created-at", warp.getCreatedAt());
            export.set(path + ".category", warp.getCategory());
            if (warp.getPermission() != null && !warp.getPermission().isEmpty()) {
                export.set(path + ".permission", warp.getPermission());
            }
            if (warp.getCooldown() >= 0) {
                export.set(path + ".cooldown", warp.getCooldown());
            }
        }

        File exportDir = new File(plugin.getDataFolder(), "exports");
        if (!exportDir.exists()) exportDir.mkdirs();

        File file = new File(exportDir, actualFileName);
        try {
            export.save(file);
            return warpsToExport.size();
        } catch (IOException e) {
            e.printStackTrace();
            return -1;
        }
    }

    /**
     * Import warps from an export YAML file.
     * Returns the number of imported warps, -1 if file not found, or -2 if filename invalid.
     */
    public int importWarps(String fileName) {
        String actualFileName = FileUtil.sanitizeYamlFileName(fileName);
        if (actualFileName == null) return -2;

        File file = FileUtil.resolveCaseInsensitiveFile(new File(plugin.getDataFolder(), "exports"), actualFileName);
        if (!file.exists()) {
            file = FileUtil.resolveCaseInsensitiveFile(new File(plugin.getDataFolder(), "warps"), actualFileName);
        }
        if (!file.exists()) return -1;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        int count = 0;

        for (String key : config.getKeys(false)) {
            if (!isValidWarpName(key)) continue;
            ConfigurationSection section = config.getConfigurationSection(key);
            if (section == null) continue;

            String worldName = resolveValidWorldName(section.getString("world", "world"));
            double x = section.getDouble("x");
            double y = section.getDouble("y");
            double z = section.getDouble("z");
            float yaw = (float) section.getDouble("yaw");
            float pitch = (float) section.getDouble("pitch");
            String description = section.getString("description", "");
            String createdBy = section.getString("created-by", "imported");
            long createdAt = section.getLong("created-at", System.currentTimeMillis());
            String category = section.getString("category", Warp.DEFAULT_IDENTIFIER);
            if (!isValidWarpName(category)) {
                category = Warp.DEFAULT_IDENTIFIER;
            }
            String permission = section.getString("permission", "");
            int cooldown = section.getInt("cooldown", -1);

            Warp warp = new Warp(key, worldName, x, y, z, yaw, pitch, description, createdBy, createdAt, category);
            warp.setPermission(permission);
            warp.setCooldown(cooldown);

            if (!warpExists(key)) {
                if (saveWarp(warp, true)) {
                    count++;
                }
            }
        }

        return count;
    }

    public int importEssentialsWarps() {
        if (Bukkit.getPluginManager().getPlugin("Essentials") == null) return -2;

        File essentialsWarps = new File("plugins/Essentials/warps.yml");
        if (!essentialsWarps.exists()) return -1;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(essentialsWarps);
        int count = 0;

        for (String key : config.getKeys(false)) {
            if (!isValidWarpName(key)) continue;
            String locStr = config.getString(key);
            if (locStr == null || locStr.isEmpty()) continue;

            String[] parts = locStr.split(":");
            if (parts.length < 5) continue;

            try {
                String worldName = resolveValidWorldName(parts[0]);
                double x = Double.parseDouble(parts[1]);
                double y = Double.parseDouble(parts[2]);
                double z = Double.parseDouble(parts[3]);
                float yaw = Float.parseFloat(parts[4]);
                float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0;

                Warp warp = new Warp(key, worldName, x, y, z, yaw, pitch, "", "Essentials",
                        System.currentTimeMillis(), Warp.DEFAULT_IDENTIFIER);

                if (!warpExists(key) && saveWarp(warp, true)) {
                    count++;
                }
            } catch (NumberFormatException ignored) {
            }
        }

        return count;
    }

    public Map<String, Integer> importFromAllPlugins() {
        Map<String, Integer> results = new LinkedHashMap<>();

        if (Bukkit.getPluginManager().getPlugin("Essentials") != null) {
            results.put("Essentials", importEssentialsWarps());
        }
        if (Bukkit.getPluginManager().getPlugin("CMI") != null) {
            results.put("CMI", importCMIWarps());
        }

        return results;
    }

    public int importCMIWarps() {
        if (Bukkit.getPluginManager().getPlugin("CMI") == null) return -2;

        File cmiWarps = new File("plugins/CMI/warps.yml");
        if (!cmiWarps.exists()) return -1;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(cmiWarps);
        int count = 0;

        for (String key : config.getKeys(false)) {
            if (!isValidWarpName(key)) continue;
            ConfigurationSection section = config.getConfigurationSection(key);
            if (section == null) continue;

            String worldName = resolveValidWorldName(section.getString("World", section.getString("world", "world")));
            double x = section.getDouble("X", section.getDouble("x", 0));
            double y = section.getDouble("Y", section.getDouble("y", 0));
            double z = section.getDouble("Z", section.getDouble("z", 0));
            float yaw = (float) section.getDouble("Yaw", section.getDouble("yaw", 0));
            float pitch = (float) section.getDouble("Pitch", section.getDouble("pitch", 0));

            Warp warp = new Warp(key, worldName, x, y, z, yaw, pitch, "", "CMI",
                    System.currentTimeMillis(), Warp.DEFAULT_IDENTIFIER);

            if (!warpExists(key) && saveWarp(warp, true)) {
                count++;
            }
        }

        return count;
    }
}
