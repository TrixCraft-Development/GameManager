package de.nitrox.gameManager.server;

import de.nitrox.gameManager.GameManager;
import de.nitrox.gameManager.config.GameManagerConfig;
import de.nitrox.gameManager.gamemode.Gamemode;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Manages the lifecycle of all gamemode servers and executes configured commands.
 */
public final class ServerManager {

    private static final List<String> VALID_TRIGGERS = List.of("server_start", "game_start", "game_stop");

    private final GameManager plugin;
    private GameManagerConfig config;
    private final Map<String, ManagedServer> servers = new HashMap<>();
    private BukkitRunnable task;

    public ServerManager(GameManager plugin, GameManagerConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void start() {
        for (Gamemode gamemode : config.gamemodes().values()) {
            if (gamemode.cleanupOnStart()) {
                cleanupWorlds(gamemode);
            }
            int needed = gamemode.minServers() - activeByGamemode(gamemode.key()).size();
            for (int i = 0; i < needed; i++) {
                startServer(gamemode);
            }
        }

        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        };
        task.runTaskTimer(plugin, config.checkIntervalTicks(), config.checkIntervalTicks());
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (ManagedServer server : new ArrayList<>(servers.values())) {
            executeTrigger(server, "game_stop");
        }
        servers.clear();
    }

    public void reload(GameManagerConfig newConfig) {
        this.config = newConfig;
        if (task != null) {
            task.cancel();
        }
        // Restart task with new interval
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        };
        task.runTaskTimer(plugin, config.checkIntervalTicks(), config.checkIntervalTicks());

        // Start missing min servers for new/updated gamemodes
        for (Gamemode gamemode : config.gamemodes().values()) {
            int needed = gamemode.minServers() - activeByGamemode(gamemode.key()).size();
            for (int i = 0; i < needed && activeByGamemode(gamemode.key()).size() < gamemode.maxServers(); i++) {
                startServer(gamemode);
            }
        }
    }

    public ManagedServer startServer(Gamemode gamemode) {
        ManagedServer server = new ManagedServer(gamemode.key());
        servers.put(server.id(), server);

        if (executeTrigger(server, "server_start")) {
            plugin.getLogger().info("Started managed server " + server.id() + " for gamemode " + gamemode.key());
            broadcast("general.server-started", Map.of(
                    "gamemode", gamemode.key(),
                    "display_name", gamemode.displayName(),
                    "server_id", server.id()));
        } else {
            plugin.getLogger().warning("Failed to start managed server " + server.id() + " for gamemode " + gamemode.key());
            broadcast("general.server-start-failed", Map.of(
                    "gamemode", gamemode.key(),
                    "display_name", gamemode.displayName(),
                    "server_id", server.id()));
        }
        return server;
    }

    public boolean stopServer(String serverId) {
        ManagedServer server = servers.remove(serverId);
        if (server == null) {
            return false;
        }
        executeTrigger(server, "game_stop");
        // Fallback: if the configured command did not actually remove the world
        // (e.g. Multiverse reports "not a multiverse world"), delete it directly.
        deleteWorld(server.id());
        broadcast("general.game-stopped", Map.of(
                "gamemode", server.gamemodeKey(),
                "server_id", server.id()));
        return true;
    }

    public boolean executeTrigger(ManagedServer server, String trigger) {
        if (!VALID_TRIGGERS.contains(trigger)) {
            return false;
        }
        Gamemode gamemode = config.gamemode(server.gamemodeKey());
        if (gamemode == null) {
            return false;
        }
        String command = gamemode.command(trigger);
        if (command.isBlank()) {
            return true;
        }
        return executeCommand(replacePlaceholders(command, gamemode, server));
    }

    public boolean executeTrigger(String gamemodeKey, String trigger) {
        Gamemode gamemode = config.gamemode(gamemodeKey);
        if (gamemode == null) {
            return false;
        }
        String command = gamemode.command(trigger);
        if (command.isBlank()) {
            return true;
        }
        ManagedServer dummy = new ManagedServer(gamemodeKey);
        return executeCommand(replacePlaceholders(command, gamemode, dummy));
    }

    private boolean executeCommand(String command) {
        plugin.getLogger().info("Executing command: " + command);
        if (command.startsWith("/")) {
            String consoleCommand = command.substring(1);
            try {
                boolean result = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), consoleCommand);
                if (result) {
                    broadcast("general.command-executed", Map.of("command", command));
                }
                return result;
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to dispatch console command: " + consoleCommand, e);
                broadcast("general.command-failed", Map.of("command", command));
                return false;
            }
        }

        try {
            ProcessBuilder builder = new ProcessBuilder(splitCommand(command));
            builder.directory(plugin.getDataFolder().getParentFile().getParentFile());
            builder.redirectErrorStream(true);
            Process process = builder.start();
            plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), Charset.defaultCharset()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        plugin.getLogger().info("[cmd] " + line);
                    }
                } catch (IOException ignored) {
                }
                try {
                    process.waitFor();
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            broadcast("general.command-executed", Map.of("command", command));
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to execute shell command: " + command, e);
            broadcast("general.command-failed", Map.of("command", command));
            return false;
        }
    }

    private String replacePlaceholders(String command, Gamemode gamemode, ManagedServer server) {
        return command
                .replace("{gamemode}", gamemode.key())
                .replace("{display_name}", gamemode.displayName())
                .replace("{server_id}", server.id())
                .replace("{world_name}", server.id())
                .replace("{min_players}", String.valueOf(gamemode.minPlayers()))
                .replace("{max_players}", String.valueOf(gamemode.maxPlayers()))
                .replace("{countdown}", String.valueOf(gamemode.countdownSeconds()));
    }

    private List<String> splitCommand(String command) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (char c : command.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ' ' && !inQuotes) {
                if (!current.isEmpty()) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }

    private void tick() {
        for (Gamemode gamemode : config.gamemodes().values()) {
            // Sync managed servers with actually existing worlds so the active count
            // is always accurate and dead/orphaned entries get removed.
            syncWorlds(gamemode);

            // Ensure minimum servers are running
            while (activeByGamemode(gamemode.key()).size() < gamemode.minServers()
                    && activeByGamemode(gamemode.key()).size() < gamemode.maxServers()) {
                startServer(gamemode);
            }

            List<ManagedServer> active = activeByGamemode(gamemode.key());

            // Maintain reserve empty servers up to max
            long emptyCount = active.stream().filter(s -> s.playerCount() == 0 && !s.inGame()).count();
            long availableSlots = gamemode.maxServers() - active.size();
            long reserveToStart = Math.min(config.reserveEmptyServers() - emptyCount, availableSlots);
            for (long i = 0; i < reserveToStart; i++) {
                startServer(gamemode);
            }

            // Update player counts from worlds and handle countdowns
            for (ManagedServer server : active) {
                updatePlayerCount(server, gamemode);
                if (server.inGame()) {
                    // Game already running; stop when empty
                    if (server.playerCount() == 0) {
                        stopServer(server.id());
                    }
                    continue;
                }

                if (server.countingDown()) {
                    if (server.playerCount() < gamemode.minPlayers()) {
                        server.resetCountdown(gamemode.countdownSeconds());
                        continue;
                    }
                    if (server.tickCountdown()) {
                        server.inGame(true);
                        server.countingDown(false);
                        executeTrigger(server, "game_start");
                        broadcast("general.game-starting", Map.of(
                                "gamemode", gamemode.key(),
                                "display_name", gamemode.displayName(),
                                "server_id", server.id(),
                                "countdown", String.valueOf(gamemode.countdownSeconds())));
                    }
                } else if (server.playerCount() >= gamemode.minPlayers()) {
                    server.startCountdown(gamemode.countdownSeconds());
                }
            }
        }
    }

    private void syncWorlds(Gamemode gamemode) {
        String prefix = gamemode.worldPrefix().toLowerCase();

        // Add a managed server for every existing world matching this gamemode.
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            String name = world.getName();
            if (!name.toLowerCase().startsWith(prefix)) {
                continue;
            }
            if (servers.containsKey(name)) {
                continue;
            }
            ManagedServer server = new ManagedServer(gamemode.key(), name);
            servers.put(name, server);
            plugin.getLogger().info("Synced existing world " + name + " for gamemode " + gamemode.key());
        }

        // Remove managed servers whose world no longer exists (and are past grace period).
        for (ManagedServer server : new ArrayList<>(activeByGamemode(gamemode.key()))) {
            if (server.isNew()) {
                continue;
            }
            if (Bukkit.getWorld(server.id()) == null) {
                servers.remove(server.id());
                plugin.getLogger().info("Removed orphaned managed server " + server.id() + " for gamemode " + gamemode.key());
            }
        }
    }

    private void cleanupWorlds(Gamemode gamemode) {
        String prefix = gamemode.worldPrefix();
        File worldContainer = Bukkit.getWorldContainer();
        File[] candidates = worldContainer.listFiles(File::isDirectory);
        if (candidates == null) {
            return;
        }

        for (File worldFolder : candidates) {
            String name = worldFolder.getName();
            if (!name.toLowerCase().startsWith(prefix.toLowerCase())) {
                continue;
            }
            deleteWorld(name);
        }
    }

    private void deleteWorld(String worldName) {
        org.bukkit.World world = Bukkit.getWorld(worldName);
        if (world != null) {
            if (!Bukkit.unloadWorld(world, false)) {
                plugin.getLogger().warning("Could not unload world " + worldName + " for deletion.");
                return;
            }
        }
        File worldFolder = new File(Bukkit.getWorldContainer(), worldName);
        if (deleteDirectory(worldFolder)) {
            plugin.getLogger().info("Deleted world folder: " + worldName);
        } else if (worldFolder.exists()) {
            plugin.getLogger().warning("Could not delete world folder: " + worldFolder);
        }
    }

    private boolean deleteDirectory(File directory) {
        if (!directory.exists()) {
            return true;
        }
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteDirectory(file);
                } else {
                    if (!file.delete()) {
                        plugin.getLogger().warning("Could not delete file: " + file);
                    }
                }
            }
        }
        return directory.delete();
    }

    private void updatePlayerCount(ManagedServer server, Gamemode gamemode) {
        org.bukkit.World world = org.bukkit.Bukkit.getWorld(server.id());
        if (world != null) {
            int count = (int) world.getPlayers().stream()
                    .filter(p -> !p.isDead() && p.isOnline())
                    .count();
            server.playerCount(Math.max(0, Math.min(gamemode.maxPlayers(), count)));
        } else {
            server.playerCount(0);
        }
    }

    public List<ManagedServer> activeByGamemode(String gamemodeKey) {
        return servers.values().stream()
                .filter(s -> s.gamemodeKey().equalsIgnoreCase(gamemodeKey))
                .toList();
    }

    public List<ManagedServer> allServers() {
        return List.copyOf(servers.values());
    }

    public ManagedServer server(String id) {
        return servers.get(id);
    }

    public int totalActiveServers() {
        return servers.size();
    }

    public GameManagerConfig config() {
        return config;
    }

    public List<String> validTriggers() {
        return VALID_TRIGGERS;
    }

    private void broadcast(String key, Map<String, String> placeholders) {
        Component message = plugin.translate((CommandSender) null, key, placeholders);
        if (message != null) {
            Bukkit.broadcast(message, "gamemanager.admin");
        }
    }
}
