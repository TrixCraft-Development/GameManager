package de.nitrox.gameManager;

import de.nitrox.gameManager.command.GameManagerCommand;
import de.nitrox.gameManager.config.GameManagerConfig;
import de.nitrox.gameManager.locale.LocaleBridge;
import de.nitrox.gameManager.server.ServerManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Map;
import java.util.logging.Level;

public final class GameManager extends JavaPlugin {

    private static final String NAMESPACE = "gamemanager";
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private GameManagerConfig config;
    private ServerManager serverManager;
    private LocaleBridge localeBridge;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveLocaleResources();

        localeBridge = new LocaleBridge(getLogger());
        if (localeBridge.isAvailable()) {
            File localesFolder = new File(getDataFolder(), "locales");
            if (localeBridge.registerNamespace(NAMESPACE, localesFolder)) {
                getLogger().info("Registered namespace '" + NAMESPACE + "' with LocalesManager.");
            } else {
                getLogger().warning("LocalesManager is available but namespace registration failed.");
            }
        }

        try {
            config = GameManagerConfig.load(this);
            serverManager = new ServerManager(this, config);
            serverManager.start();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Failed to load configuration", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register("gamemanager", "Manage GameManager servers and gamemodes",
                        java.util.List.of("gm", "gmanager"), new GameManagerCommand(this)));

        getLogger().info("GameManager enabled.");
    }

    @Override
    public void onDisable() {
        if (serverManager != null) {
            serverManager.stop();
        }
        if (localeBridge != null) {
            localeBridge.unregisterNamespace(NAMESPACE);
        }
        getLogger().info("GameManager disabled.");
    }

    private void saveLocaleResources() {
        File localesFolder = new File(getDataFolder(), "locales");
        if (!localesFolder.exists()) {
            localesFolder.mkdirs();
        }
        for (String name : java.util.List.of("en_us.yml", "de_de.yml")) {
            File out = new File(localesFolder, name);
            if (!out.exists()) {
                saveResource("locales/" + name, false);
            }
        }
    }

    public boolean reloadConfiguration() {
        try {
            config = GameManagerConfig.load(this);
            serverManager.reload(config);
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Failed to reload configuration", e);
            return false;
        }
    }

    public void sendMessage(CommandSender receiver, String key, String... placeholders) {
        Component message = translate(key, placeholders);
        if (message != null) {
            receiver.sendMessage(message);
        }
    }

    public void sendMessage(CommandSender receiver, String key, Map<String, String> placeholders) {
        Component message = translate(receiver, key, placeholders);
        if (message != null) {
            receiver.sendMessage(message);
        }
    }

    public Component translate(String key, String... placeholders) {
        return translate(null, key, toMap(placeholders));
    }

    public Component translate(CommandSender receiver, String key, String... placeholders) {
        return translate(receiver, key, toMap(placeholders));
    }

    public Component translate(String key, Map<String, String> placeholders) {
        return translate(null, key, placeholders);
    }

    @SuppressWarnings("unchecked")
    public Component translate(CommandSender receiver, String key, Map<String, String> placeholders) {
        if (localeBridge != null && localeBridge.isAvailable()) {
            try {
                Object result = localeBridge.translate(receiver, NAMESPACE, key, placeholders);
                if (result instanceof Component component) {
                    return component;
                }
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to translate key " + key, e);
            }
        }
        String raw = "[" + NAMESPACE + "." + key + "]";
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                raw = raw.replace("{" + entry.getKey() + "}", entry.getValue());
                raw = raw.replace("%" + entry.getKey() + "%", entry.getValue());
            }
        }
        try {
            return MINI_MESSAGE.deserialize(raw);
        } catch (Exception e) {
            return Component.text(raw);
        }
    }

    public GameManagerConfig config() {
        return config;
    }

    public ServerManager serverManager() {
        return serverManager;
    }

    public boolean localesAvailable() {
        return localeBridge != null && localeBridge.isAvailable();
    }

    private Map<String, String> toMap(String... placeholders) {
        if (placeholders.length == 0) {
            return Map.of();
        }
        if (placeholders.length % 2 != 0) {
            throw new IllegalArgumentException("Placeholders must be key/value pairs");
        }
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < placeholders.length; i += 2) {
            map.put(placeholders[i], placeholders[i + 1]);
        }
        return map;
    }
}
