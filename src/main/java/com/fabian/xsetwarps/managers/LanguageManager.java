package com.fabian.xsetwarps.managers;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xsetwarps.XSetWarps;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Thin facade around X-API v1.5 {@link com.fabian.xapi.language.LanguageManager},
 * delegating named placeholder formatting, PlaceholderAPI resolution, YAML caching,
 * and {@code forceNew}/{@code forceKeep} counts directly to X-API.
 */
public class LanguageManager {

    private static final String[] DEFAULT_LANGS = { "en", "es", "pt", "ja", "ru" };

    private final XSetWarps plugin;
    private final DebugLogger.Context debug;
    private final com.fabian.xapi.language.LanguageManager delegate;

    public LanguageManager(XSetWarps plugin) {
        this.plugin = plugin;
        this.debug = DebugLogger.forPlugin(plugin, "X-SetWarps");
        String lang = plugin.getConfig().getString("language", "en").toLowerCase(Locale.ROOT);
        String prefix = plugin.getConfig().getString("prefix", "&8[&bX-SetWarps&8] &7");
        this.delegate = XAPI.createLanguageManager(plugin, lang, prefix, false, DEFAULT_LANGS);
        syncConfigLanguageIfFallback();
        debug.debug("LanguageManager", "Initialized via X-API (active=" + getCurrentLanguage() + ")");
    }

    public void loadLanguage() {
        String lang = plugin.getConfig().getString("language", "en").toLowerCase(Locale.ROOT);
        String prefix = plugin.getConfig().getString("prefix", "&8[&bX-SetWarps&8] &7");
        this.delegate.reload(lang, prefix);
        syncConfigLanguageIfFallback();
        debug.debug("LanguageManager", "Reloaded language: " + getCurrentLanguage());
    }

    private void syncConfigLanguageIfFallback() {
        String configured = plugin.getConfig().getString("language", "en").toLowerCase(Locale.ROOT);
        String actual = delegate.getCurrentLanguage();
        if (actual != null && !actual.equalsIgnoreCase(configured) && !configured.equalsIgnoreCase("en")) {
            plugin.getLogger().warning("Language file 'messages_" + configured + ".yml' not found or invalid! Falling back to EN.");
        }
    }

    public List<String> getAvailableLanguages() {
        return delegate.getAvailableLanguages();
    }

    public boolean setLanguage(String lang) {
        if (lang == null || lang.trim().isEmpty()) return false;
        String normalized = normalizeLangCode(lang);
        debug.debug("LanguageManager", "Changing language to: " + normalized);
        boolean success = delegate.setLanguage(normalized);
        if (success) {
            plugin.getConfigManager().setValuePreservingComments("language", delegate.getCurrentLanguage());
            debug.debug("LanguageManager", "Language changed successfully to: " + delegate.getCurrentLanguage());
        }
        return success;
    }

    public String getCurrentLanguage() {
        return delegate.getCurrentLanguage().toUpperCase(Locale.ROOT);
    }

    public boolean isCurrentLanguage(String langCode) {
        return delegate.getCurrentLanguage().equalsIgnoreCase(normalizeLangCode(langCode));
    }

    public String getRawForUpdater(String key) {
        String raw = delegate.getRawMessage(key);
        if (raw == null) return null;
        return raw.replace("%prefix%", delegate.getPrefix());
    }

    public String getMessage(String key) {
        return delegate.getColoredMessage(key);
    }

    public String getMessage(String key, String... placeholders) {
        return delegate.getColoredMessageNamed(key, (Object[]) placeholders);
    }

    public String getMessage(CommandSender sender, String key, String... placeholders) {
        if (placeholders == null || placeholders.length == 0) {
            return delegate.getColoredMessage(sender, key);
        }
        return delegate.getColoredMessageNamed(sender, key, (Object[]) placeholders);
    }

    public String getMessage(Player player, String key, String... placeholders) {
        return getMessage((CommandSender) player, key, placeholders);
    }

    public boolean forceReloadMessages(String langCode) {
        return delegate.forceKeep(normalizeLangCode(langCode));
    }

    public int forceReloadAllMessages() {
        return delegate.forceKeep();
    }

    public boolean forceResetMessages(String langCode) {
        return delegate.forceNew(normalizeLangCode(langCode));
    }

    public int forceResetAllMessages() {
        return delegate.forceNew();
    }

    private String normalizeLangCode(String langCode) {
        if (langCode == null) return "en";
        String code = langCode.trim().toLowerCase(Locale.ROOT);
        if (code.startsWith("messages_")) {
            code = code.substring("messages_".length());
        }
        if (code.endsWith(".yml")) {
            code = code.substring(0, code.length() - 4);
        }
        return code;
    }
}
