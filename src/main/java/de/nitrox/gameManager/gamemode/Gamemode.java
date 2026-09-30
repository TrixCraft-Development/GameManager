package de.nitrox.gameManager.gamemode;

import java.util.Map;

/**
 * Immutable description of a configurable gamemode.
 */
public final class Gamemode {

    private final String key;
    private final String displayName;
    private final int minServers;
    private final int maxServers;
    private final int minPlayers;
    private final int maxPlayers;
    private final int countdownSeconds;
    private final boolean cleanupOnStart;
    private final Map<String, String> commands;

    public Gamemode(String key, String displayName, int minServers, int maxServers,
                    int minPlayers, int maxPlayers, int countdownSeconds,
                    boolean cleanupOnStart, Map<String, String> commands) {
        this.key = key;
        this.displayName = displayName != null && !displayName.isBlank() ? displayName : key;
        this.minServers = Math.max(0, minServers);
        this.maxServers = Math.max(this.minServers, maxServers);
        this.minPlayers = Math.max(1, minPlayers);
        this.maxPlayers = Math.max(this.minPlayers, maxPlayers);
        this.countdownSeconds = Math.max(0, countdownSeconds);
        this.cleanupOnStart = cleanupOnStart;
        this.commands = commands != null ? Map.copyOf(commands) : Map.of();
    }

    public String key() {
        return key;
    }

    public String displayName() {
        return displayName;
    }

    public int minServers() {
        return minServers;
    }

    public int maxServers() {
        return maxServers;
    }

    public int minPlayers() {
        return minPlayers;
    }

    public int maxPlayers() {
        return maxPlayers;
    }

    public int countdownSeconds() {
        return countdownSeconds;
    }

    public boolean cleanupOnStart() {
        return cleanupOnStart;
    }

    public Map<String, String> commands() {
        return commands;
    }

    public String command(String trigger) {
        return commands.getOrDefault(trigger, "");
    }

    public String worldPrefix() {
        return key + "-";
    }

    @Override
    public String toString() {
        return "Gamemode{" + key + "," + displayName + "}";
    }
}
