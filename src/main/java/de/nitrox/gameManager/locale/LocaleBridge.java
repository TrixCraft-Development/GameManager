package de.nitrox.gameManager.locale;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reflection bridge to LocalesManagerAPI so GameManager can load without
 * LocalesManager present on the server.
 */
public final class LocaleBridge {

    private static final String API_CLASS = "de.nitrox.localesManager.api.LocalesManagerAPI";

    private final Logger logger;
    private Class<?> apiClass;
    private Method isAvailable;
    private Method registerNamespace;
    private Method unregisterNamespace;
    private Method getLanguage;
    private Method translateLanguage;
    private boolean available;

    public LocaleBridge(Logger logger) {
        this.logger = logger;
        try {
            Plugin localesManager = Bukkit.getPluginManager().getPlugin("LocalesManager");
            if (localesManager == null) {
                logger.info("LocalesManager plugin not loaded; using fallback translations.");
                this.available = false;
                return;
            }
            ClassLoader loader = localesManager.getClass().getClassLoader();
            this.apiClass = Class.forName(API_CLASS, true, loader);
            this.isAvailable = apiClass.getMethod("isAvailable");
            this.registerNamespace = apiClass.getMethod("registerNamespace", String.class, File.class);
            this.unregisterNamespace = apiClass.getMethod("unregisterNamespace", String.class);
            this.getLanguage = apiClass.getMethod("getLanguage", Player.class);
            this.translateLanguage = apiClass.getMethod("translate", String.class, String.class, Map.class);
            this.available = Boolean.TRUE.equals(isAvailable.invoke(null));
            logger.info("LocalesManagerAPI found via plugin classloader. Available: " + available);
        } catch (ClassNotFoundException e) {
            logger.info("LocalesManager not found; using fallback translations.");
            this.available = false;
        } catch (Exception e) {
            logger.log(Level.WARNING, "Could not bind to LocalesManagerAPI", e);
            this.available = false;
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public boolean registerNamespace(String namespace, File folder) {
        if (!available || registerNamespace == null) {
            logger.info("Cannot register namespace " + namespace + ": LocalesManager not available.");
            return false;
        }
        try {
            Object result = registerNamespace.invoke(null, namespace, folder);
            boolean success = Boolean.TRUE.equals(result);
            logger.info("Register namespace '" + namespace + "' from " + folder + ": " + success);
            return success;
        } catch (Exception e) {
            logger.log(Level.WARNING, "Failed to register namespace " + namespace, e);
            return false;
        }
    }

    public boolean unregisterNamespace(String namespace) {
        if (!available || unregisterNamespace == null) {
            return false;
        }
        try {
            Object result = unregisterNamespace.invoke(null, namespace);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            logger.log(Level.WARNING, "Failed to unregister namespace " + namespace, e);
            return false;
        }
    }

    public Object translate(CommandSender receiver, String namespace, String key, Map<String, String> placeholders) {
        if (!available) {
            return null;
        }
        try {
            String language = null;
            if (receiver instanceof Player player && getLanguage != null) {
                Object result = getLanguage.invoke(null, player);
                if (result instanceof String lang) {
                    language = lang;
                }
            }
            return translateLanguage.invoke(null, language, namespace + "." + key, placeholders);
        } catch (Exception e) {
            logger.log(Level.WARNING, "Failed to translate " + namespace + "." + key, e);
            return null;
        }
    }
}
