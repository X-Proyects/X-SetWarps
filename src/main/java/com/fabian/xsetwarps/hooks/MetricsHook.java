package com.fabian.xsetwarps.hooks;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.metrics.Metrics;
import com.fabian.xsetwarps.XSetWarps;

public final class MetricsHook {

    private final XSetWarps plugin;
    private Metrics metrics;

    public MetricsHook(XSetWarps plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("metrics", true)) {
            return;
        }
        try {
            this.metrics = XAPI.createMetrics(plugin, 31698);
            this.metrics.addCustomChart(new Metrics.SimplePie("language", () ->
                    plugin.getConfig().getString("language", "en")));
            this.metrics.addCustomChart(new Metrics.SingleLineChart("warps_count", () ->
                    plugin.getWarpManager().getTotalWarpCount()));
            this.metrics.addCustomChart(new Metrics.SimplePie("gui_enabled", () ->
                    String.valueOf(plugin.getConfig().getBoolean("gui.enabled", true))));
            this.metrics.addCustomChart(new Metrics.SimplePie("per_warp_permission", () ->
                    String.valueOf(plugin.getConfig().getBoolean("warps.per-warp-permission", false))));
        } catch (Exception e) {
            plugin.logWarning("Could not start bStats Metrics: " + e.getMessage());
        }
    }

    public void shutdown() {
        if (metrics != null) {
            try {
                metrics.shutdown();
            } catch (Throwable ignored) {
            }
            metrics = null;
        }
    }
}
