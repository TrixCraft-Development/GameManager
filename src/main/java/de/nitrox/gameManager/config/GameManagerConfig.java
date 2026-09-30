package de.nitrox.gameManager.config;

import de.nitrox.gameManager.gamemode.Gamemode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads and exposes GameManager configuration values.
 */
public final class GameManagerConfig {

    private final int checkIntervalTicks;
    private final int reserveEmptyServers;
    private final Map<String, Gamemode> gamemodes;

    private GameManagerConfig(int checkIntervalTicks, int reserveEmptyServers,
                              Map<String, Gamemode> gamemodes) {
        this.checkIntervalTicks = checkIntervalTicks;
        this.reserveEmptyServers = reserveEmptyServers;
        this.gamemodes = Map.copyOf(gamemodes);
    }

    public static GameManagerConfig load(Plugin plugin) {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        int checkInterval = plugin.getConfig().getInt("check-interval-ticks", 20);
        if (checkInterval < 1) {
            checkInterval = 20;
        }
        int reserveEmpty = Math.max(0, plugin.getConfig().getInt("reserve-empty-servers", 1));

        Map<String, Gamemode> gamemodes = new LinkedHashMap<>();
        ConfigurationSection gamemodesSection = plugin.getConfig().getConfigurationSection("gamemodes");
        if (gamemodesSection != null) {
            for (String key : gamemodesSection.getKeys(false)) {
                ConfigurationSection section = gamemodesSection.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }
                gamemodes.put(key.toLowerCase(), loadGamemode(key, section));
            }
        }

        return new GameManagerConfig(checkInterval, reserveEmpty, gamemodes);
    }

    private static Gamemode loadGamemode(String key, ConfigurationSection section) {
        String displayName = section.getString("display-name", key);
        int minServers = section.getInt("min-servers", 1);
        int maxServers = section.getInt("max-servers", minServers);
        int minPlayers = section.getInt("min-players", 2);
        int maxPlayers = section.getInt("max-players", 8);
        int countdown = section.getInt("countdown-seconds", 30);

        Map<String, String> commands = new HashMap<>();
        ConfigurationSection commandsSection = section.getConfigurationSection("commands");
        if (commandsSection != null) {
            for (String trigger : commandsSection.getKeys(false)) {
                String command = commandsSection.getString(trigger, "");
                if (command != null && !command.isBlank()) {
                    commands.put(trigger, command.trim());
                }
            }
        }

        boolean cleanupOnStart = section.getBoolean("cleanup-on-start", false);

        return new Gamemode(key.toLowerCase(), displayName, minServers, maxServers,
                minPlayers, maxPlayers, countdown, cleanupOnStart, commands);
    }

    public int checkIntervalTicks() {
        return checkIntervalTicks;
    }

    public int reserveEmptyServers() {
        return reserveEmptyServers;
    }

    public Map<String, Gamemode> gamemodes() {
        return gamemodes;
    }

    public Gamemode gamemode(String key) {
        return gamemodes.get(key.toLowerCase());
    }
}
