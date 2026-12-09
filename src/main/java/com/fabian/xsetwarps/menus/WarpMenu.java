package com.fabian.xsetwarps.menus;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.menu.PaginatedMenu;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import com.fabian.xsetwarps.managers.GUIManager;
import com.fabian.xsetwarps.managers.LanguageManager;
import com.fabian.xsetwarps.models.Warp;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Per-player paginated warp GUI backed by X-API v1.5 {@link PaginatedMenu}.
 * Computes free content slots dynamically around configured predefined/static/navigation buttons
 * and binds each warp item directly to its click callback.
 */
public class WarpMenu extends PaginatedMenu {

    private final XSetWarps xPlugin;
    private final GUIManager guiManager;
    private final DebugLogger.Context debug;
    private int[] computedContentSlots;

    public WarpMenu(XSetWarps plugin, GUIManager guiManager, Player viewer, int initialPage) {
        super(plugin, viewer);
        this.xPlugin = plugin;
        this.guiManager = guiManager;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
        this.page = Math.max(0, initialPage - 1);
    }

    @Override
    public String getTitle() {
        return TextUtil.applyPapi(viewer, guiManager.getRawTitle());
    }

    @Override
    public int getSize() {
        return guiManager.getNormalizedInventorySize();
    }

    @Override
    protected int[] getContentSlots() {
        return computedContentSlots != null ? computedContentSlots.clone() : super.getContentSlots();
    }

    @Override
    protected void setDecorations() {
        if (inventory == null) return;
        int inventorySize = inventory.getSize();

        ItemStack filler = guiManager.buildFillerItem();
        if (filler != null) {
            for (int i = 0; i < inventorySize; i++) {
                setItem(i, filler.clone());
            }
        }

        Set<Integer> occupiedSlots = new HashSet<>();
        addIfValid(occupiedSlots, guiManager.getCloseSlot(), inventorySize);
        addIfValid(occupiedSlots, guiManager.getPrevPageSlot(), inventorySize);
        addIfValid(occupiedSlots, guiManager.getNextPageSlot(), inventorySize);
        if (guiManager.isPageInfoEnabled()) {
            addIfValid(occupiedSlots, guiManager.getPageInfoSlot(), inventorySize);
        }

        setPreviousButtonSlot(guiManager.getPrevPageSlot());
        setNextButtonSlot(guiManager.getNextPageSlot());

        // Place predefined warp items with direct click callbacks
        for (Map.Entry<String, GUIManager.WarpItemConfig> entry : guiManager.getPredefinedItems().entrySet()) {
            GUIManager.WarpItemConfig config = entry.getValue();
            if (!isValidSlot(config.slot, inventorySize) || occupiedSlots.contains(config.slot)) continue;

            Warp warp = xPlugin.getWarpManager().getWarp(entry.getKey());
            ItemStack item = (warp != null)
                    ? guiManager.buildWarpItem(warp, config)
                    : guiManager.buildStaticItem(config);
            if (item != null) {
                final String targetWarpName = warp != null ? warp.getName() : entry.getKey();
                setItem(config.slot, item, event -> {
                    if (event.getWhoClicked() instanceof Player) {
                        handleWarpClick((Player) event.getWhoClicked(), targetWarpName);
                    }
                });
                occupiedSlots.add(config.slot);
            }
        }

        // Place static decorative items
        for (GUIManager.WarpItemConfig config : guiManager.getStaticItems()) {
            if (!isValidSlot(config.slot, inventorySize) || occupiedSlots.contains(config.slot)) continue;
            ItemStack item = guiManager.buildStaticItem(config);
            if (item != null) {
                setItem(config.slot, item);
                occupiedSlots.add(config.slot);
            }
        }

        // Place close button unless page-info shares its slot
        boolean pageInfoOverridesClose = guiManager.isPageInfoEnabled()
                && guiManager.getPageInfoSlot() == guiManager.getCloseSlot();
        if (!pageInfoOverridesClose && isValidSlot(guiManager.getCloseSlot(), inventorySize)) {
            ItemStack closeItem = guiManager.buildCloseItem();
            if (closeItem != null) {
                setItem(guiManager.getCloseSlot(), closeItem, event -> {
                    if (event.getWhoClicked() instanceof Player) {
                        Player p = (Player) event.getWhoClicked();
                        SchedulerUtil.runEntity(xPlugin, p, () -> {
                            if (p.isOnline()) p.closeInventory();
                        });
                    }
                });
            }
        }

        // Place page-info item if enabled
        if (guiManager.isPageInfoEnabled() && isValidSlot(guiManager.getPageInfoSlot(), inventorySize)) {
            int totalWarps = xPlugin.getWarpManager().getTotalWarpCount();
            ItemStack pageInfoItem = guiManager.buildPageInfoItem(totalWarps);
            if (pageInfoItem != null) {
                setItem(guiManager.getPageInfoSlot(), pageInfoItem);
            }
        }

        // Compute dynamic content slots excluding all reserved/occupied slots
        List<Integer> availableSlots = new ArrayList<>();
        for (int i = 0; i < inventorySize; i++) {
            if (!occupiedSlots.contains(i)) {
                availableSlots.add(i);
            }
        }
        computedContentSlots = new int[availableSlots.size()];
        for (int i = 0; i < availableSlots.size(); i++) {
            computedContentSlots[i] = availableSlots.get(i);
        }
    }

    @Override
    protected List<MenuItem> getEntries() {
        if (computedContentSlots != null && computedContentSlots.length == 0) {
            return Collections.emptyList();
        }
        Map<String, GUIManager.WarpItemConfig> predefined = guiManager.getPredefinedItems();
        List<MenuItem> entries = new ArrayList<>();
        for (Warp warp : xPlugin.getWarpManager().getAllWarps()) {
            if (predefined.containsKey(warp.getName().toLowerCase(Locale.ROOT))) continue;
            ItemStack item = guiManager.buildDynamicWarpItem(warp);
            if (item != null) {
                final String warpName = warp.getName();
                entries.add(MenuItem.of(item, event -> {
                    if (event.getWhoClicked() instanceof Player) {
                        handleWarpClick((Player) event.getWhoClicked(), warpName);
                    }
                }));
            }
        }
        return entries;
    }

    @Override
    protected ItemStack createPreviousButton(int currentPage, int totalPages) {
        return guiManager.buildPrevPageItem(currentPage + 1, totalPages);
    }

    @Override
    protected ItemStack createNextButton(int currentPage, int totalPages) {
        return guiManager.buildNextPageItem(currentPage + 1, totalPages);
    }

    @Override
    protected void onAfterRender() {
        debug.debug("WarpMenu", "Rendered GUI for " + (viewer != null ? viewer.getName() : "?")
                + " page " + getDisplayPage() + "/" + getTotalPages());
    }

    private void handleWarpClick(Player player, String warpName) {
        if (player == null || warpName == null || warpName.isEmpty()) return;
        debug.debug("WarpMenu", "Warp click: " + warpName + " by " + player.getName());
        LanguageManager lang = xPlugin.getLanguageManager();
        Warp warp = xPlugin.getWarpManager().getWarp(warpName);
        if (warp == null) {
            player.sendMessage(lang.getMessage(player, "warp-not-found", "%warp%", warpName));
            SchedulerUtil.runEntity(xPlugin, player, () -> {
                if (player.isOnline()) player.closeInventory();
            });
            return;
        }

        if (xPlugin.getTeleportManager().initiateTeleport(player, warp)) {
            SchedulerUtil.runEntity(xPlugin, player, () -> {
                if (player.isOnline()) player.closeInventory();
            });
        }
    }

    private static boolean isValidSlot(int slot, int inventorySize) {
        return slot >= 0 && slot < inventorySize;
    }

    private static void addIfValid(Set<Integer> set, int slot, int inventorySize) {
        if (isValidSlot(slot, inventorySize)) {
            set.add(slot);
        }
    }
}
