package com.fabian.xsetwarps.managers;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.InventoryUtil;
import com.fabian.xapi.utils.ItemBuilder;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.menus.WarpMenu;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.*;

public class GUIManager {

    private final XSetWarps plugin;
    private final DebugLogger.Context debug;

    private String rawTitle;
    private int guiRows;

    private String fillerMaterial;
    private String fillerName;

    private int closeSlot;
    private String closeMaterial;
    private String closeTexture;
    private String closeName;
    private List<String> closeLore;

    private int prevPageSlot;
    private int nextPageSlot;

    private boolean usePlayerHeads;

    private boolean pageInfoEnabled;
    private int pageInfoSlot;
    private String pageInfoMaterial;
    private String pageInfoName;
    private List<String> pageInfoLore;

    private final Map<String, WarpItemConfig> predefinedItems = new LinkedHashMap<>();
    private final List<WarpItemConfig> staticItems = new ArrayList<>();

    public static class WarpItemConfig {
        public final int slot;
        public final String material;
        public final String skullTexture;
        public final String skullPlayer;
        public final String name;
        public final List<String> lore;

        WarpItemConfig(int slot, String material, String skullTexture, String skullPlayer,
                       String name, List<String> lore) {
            this.slot = slot;
            this.material = material;
            this.skullTexture = skullTexture;
            this.skullPlayer = skullPlayer;
            this.name = name;
            this.lore = lore != null ? lore : new ArrayList<>();
        }
    }

    public GUIManager(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
        debug.debug("GUIManager", "Constructing GUIManager...");
        loadConfig();
    }

    public void loadConfig() {
        debug.debug("GUIManager", "Loading GUI config...");
        File guiFile = new File(plugin.getDataFolder(), "gui.yml");
        if (!guiFile.exists()) {
            plugin.saveResource("gui.yml", false);
        }

        FileConfiguration config = YamlConfiguration.loadConfiguration(guiFile);

        rawTitle = config.getString("gui.title", "&8Warps");
        guiRows = Math.max(1, Math.min(6, config.getInt("gui.rows", 4)));
        usePlayerHeads = config.getBoolean("gui.use-player-heads", false);

        fillerMaterial = config.getString("filler.material", "BLACK_STAINED_GLASS_PANE");
        fillerName = config.getString("filler.name", " ");

        closeSlot = config.getInt("buttons.close.slot", 31);
        closeMaterial = config.getString("buttons.close.material", "PLAYER_HEAD");
        closeTexture = config.getString("buttons.close.skull-texture", "");
        closeName = config.getString("buttons.close.name", "&fClose");
        closeLore = config.getStringList("buttons.close.lore");

        prevPageSlot = config.getInt("navigation.prev-page.slot", 27);
        nextPageSlot = config.getInt("navigation.next-page.slot", 35);

        pageInfoEnabled = config.getBoolean("page-info.enabled", false);
        pageInfoSlot = config.getInt("page-info.slot", 31);
        pageInfoMaterial = config.getString("page-info.material", "PAPER");
        pageInfoName = config.getString("page-info.name", "&7Warps: &e%count%");
        pageInfoLore = config.getStringList("page-info.lore");

        predefinedItems.clear();
        staticItems.clear();

        ConfigurationSection warpItemsSection = config.getConfigurationSection("warp-items");
        if (warpItemsSection != null) {
            for (String key : warpItemsSection.getKeys(false)) {
                ConfigurationSection itemSection = warpItemsSection.getConfigurationSection(key);
                if (itemSection == null) continue;

                String warpName = itemSection.getString("warp");
                WarpItemConfig itemConfig = new WarpItemConfig(
                        itemSection.getInt("slot"),
                        itemSection.getString("material"),
                        itemSection.getString("skull-texture"),
                        itemSection.getString("skull-player"),
                        itemSection.getString("name"),
                        itemSection.getStringList("lore")
                );

                if (warpName == null || warpName.isEmpty()) {
                    staticItems.add(itemConfig);
                } else {
                    predefinedItems.put(warpName.toLowerCase(Locale.ROOT), itemConfig);
                }
            }
        }
    }

    public void openWarpsListGUI(Player player, int page) {
        if (player == null) return;
        debug.debug("GUIManager", "Opening GUI for " + player.getName() + ", page " + page);
        new WarpMenu(plugin, this, player, page).open(player);
    }

    public ItemStack buildFillerItem() {
        ItemStack base = InventoryUtil.createItem(fillerMaterial, 1, null);
        if (base == null) {
            base = InventoryUtil.createItem("BLACK_STAINED_GLASS_PANE");
        }
        return InventoryUtil.builder(base)
                .name(fillerName != null ? fillerName : " ")
                .build();
    }

    public ItemStack buildCloseItem() {
        ItemBuilder builder;
        if (isSkullMaterial(closeMaterial)) {
            builder = createSkullBuilder(closeTexture, null);
        } else {
            ItemStack base = InventoryUtil.createItem(closeMaterial, 1, null);
            if (base == null) {
                base = InventoryUtil.createItem("BARRIER");
            }
            builder = ItemBuilder.of(base);
        }

        builder.name(closeName != null ? closeName : "&fClose");
        if (closeLore != null && !closeLore.isEmpty()) {
            builder.lore(closeLore);
        }
        return builder.build();
    }

    public ItemStack buildPrevPageItem(int currentPage, int totalPages) {
        return InventoryUtil.builder("ARROW")
                .name("&e&l\u00ab Previous Page")
                .lore("&7Page " + (currentPage - 1) + " of " + totalPages)
                .build();
    }

    public ItemStack buildNextPageItem(int currentPage, int totalPages) {
        return InventoryUtil.builder("ARROW")
                .name("&e&lNext Page \u00bb")
                .lore("&7Page " + (currentPage + 1) + " of " + totalPages)
                .build();
    }

    public ItemStack buildWarpItem(Warp warp, WarpItemConfig preset) {
        String name = preset.name != null && !preset.name.isEmpty()
                ? preset.name
                : "&e" + warp.getName();

        List<String> lore = preset.lore != null ? preset.lore : Collections.emptyList();

        ItemBuilder builder;
        if (isSkullMaterial(preset.material)) {
            builder = createSkullBuilder(preset.skullTexture, preset.skullPlayer);
        } else {
            ItemStack base = InventoryUtil.createItem(preset.material, 1, null);
            if (base == null) {
                base = InventoryUtil.createItem("ENDER_PEARL");
            }
            builder = ItemBuilder.of(base);
        }

        builder.name(name);
        if (!lore.isEmpty()) {
            builder.lore(lore);
        }
        return builder.build();
    }

    public ItemStack buildStaticItem(WarpItemConfig config) {
        ItemBuilder builder;
        if (isSkullMaterial(config.material)) {
            builder = createSkullBuilder(config.skullTexture, config.skullPlayer);
        } else {
            ItemStack base = InventoryUtil.createItem(config.material, 1, null);
            if (base == null) {
                return null;
            }
            builder = ItemBuilder.of(base);
        }

        builder.name(config.name != null ? config.name : " ");
        if (config.lore != null && !config.lore.isEmpty()) {
            builder.lore(config.lore);
        }
        return builder.build();
    }

    public ItemStack buildDynamicWarpItem(Warp warp) {
        String name = "&e" + warp.getName();
        List<String> lore = new ArrayList<>();
        if (warp.getDescription() != null && !warp.getDescription().isEmpty()) {
            lore.add("&7" + warp.getDescription());
        }
        if (warp.getCreatedBy() != null && !warp.getCreatedBy().equals("unknown")) {
            lore.add("&7Created by: &f" + warp.getCreatedBy());
        }
        lore.add("&7Click to teleport!");

        ItemBuilder builder;
        if (usePlayerHeads && warp.getCreatedBy() != null && !warp.getCreatedBy().equals("unknown")) {
            builder = ItemBuilder.playerSkull(warp.getCreatedBy());
        } else {
            builder = InventoryUtil.builder("ENDER_PEARL");
        }

        return builder.name(name).lore(lore).build();
    }

    public ItemStack buildPageInfoItem(int totalWarps) {
        ItemStack base = InventoryUtil.createItem(pageInfoMaterial, 1, null);
        if (base == null) {
            base = InventoryUtil.createItem("PAPER");
        }

        String name = pageInfoName.replace("%count%", String.valueOf(totalWarps));
        List<String> lore = new ArrayList<>();
        for (String line : pageInfoLore) {
            lore.add(line.replace("%count%", String.valueOf(totalWarps)));
        }

        ItemBuilder builder = ItemBuilder.of(base).name(name);
        if (!lore.isEmpty()) {
            builder.lore(lore);
        }
        return builder.build();
    }

    private ItemBuilder createSkullBuilder(String skullTexture, String skullPlayer) {
        if (skullTexture != null && !skullTexture.isEmpty()) {
            return ItemBuilder.skull(skullTexture);
        }
        if (skullPlayer != null && !skullPlayer.isEmpty()) {
            return ItemBuilder.playerSkull(skullPlayer);
        }
        return ItemBuilder.skull();
    }

    private boolean isSkullMaterial(String materialName) {
        if (materialName == null) return false;
        String upper = materialName.toUpperCase(Locale.ROOT);
        return upper.equals("PLAYER_HEAD") || upper.equals("HEAD")
                || upper.equals("SKULL_ITEM") || upper.equals("SKULL");
    }

    public void reload() {
        debug.debug("GUIManager", "Reloading GUIManager...");
        InventoryUtil.clearSkullCache();
        loadConfig();
        debug.debug("GUIManager", "GUIManager reloaded");
    }

    public String getRawTitle() { return rawTitle; }
    public String getTranslatedTitle() { return TextUtil.translateColors(rawTitle); }
    public int getNormalizedInventorySize() { return guiRows * 9; }
    public int getCloseSlot() { return closeSlot; }
    public int getPrevPageSlot() { return prevPageSlot; }
    public int getNextPageSlot() { return nextPageSlot; }
    public boolean isPageInfoEnabled() { return pageInfoEnabled; }
    public int getPageInfoSlot() { return pageInfoSlot; }
    public Map<String, WarpItemConfig> getPredefinedItems() { return predefinedItems; }
    public List<WarpItemConfig> getStaticItems() { return staticItems; }
}
