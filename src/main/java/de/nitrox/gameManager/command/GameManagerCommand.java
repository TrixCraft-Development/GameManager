package de.nitrox.gameManager.command;

import de.nitrox.gameManager.GameManager;
import de.nitrox.gameManager.gamemode.Gamemode;
import de.nitrox.gameManager.server.ManagedServer;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.jspecify.annotations.NonNull;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * In-game admin command for GameManager.
 */
public final class GameManagerCommand implements BasicCommand {

    private final GameManager plugin;

    public GameManagerCommand(GameManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(@NonNull CommandSourceStack source, @NonNull String[] args) {
        CommandSender sender = source.getSender();
        if (!sender.hasPermission("gamemanager.admin")) {
            plugin.sendMessage(sender, "command.no-permission");
            return;
        }

        if (args.length == 0) {
            plugin.sendMessage(sender, "command.usage");
            return;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "status", "s" -> sendStatus(sender);
            case "run", "r" -> runCommand(sender, args);
            case "reload", "rl" -> reloadConfig(sender);
            default -> plugin.sendMessage(sender, "command.unknown-subcommand", "subcommand", sub);
        }
    }

    @Override
    public @NonNull Collection<String> suggest(@NonNull CommandSourceStack source, @NonNull String[] args) {
        // When the player typed "/gamemanager " with a trailing space, args is empty.
        if (args.length == 0 || (args.length == 1 && args[0].isEmpty())) {
            return List.of("status", "run", "reload");
        }
        if (args.length == 1) {
            return filter(List.of("status", "run", "reload"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("run")) {
            return filter(plugin.config().gamemodes().keySet(), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("run")) {
            return filter(plugin.serverManager().validTriggers(), args[2]);
        }
        if (args.length >= 4 && args[0].equalsIgnoreCase("run")) {
            return filter(plugin.serverManager().activeByGamemode(args[1].toLowerCase())
                    .stream().map(ManagedServer::id).toList(), args[3]);
        }
        return List.of();
    }

    private Collection<String> filter(Collection<String> options, String partial) {
        if (partial == null || partial.isEmpty()) {
            return options;
        }
        String lower = partial.toLowerCase();
        return options.stream()
                .filter(s -> s.toLowerCase().startsWith(lower))
                .toList();
    }

    private void sendStatus(CommandSender sender) {
        plugin.sendMessage(sender, "status.header");
        plugin.sendMessage(sender, "status.total", "total", String.valueOf(plugin.serverManager().totalActiveServers()));

        for (Gamemode gamemode : plugin.config().gamemodes().values()) {
            List<ManagedServer> active = plugin.serverManager().activeByGamemode(gamemode.key());
            plugin.sendMessage(sender, "status.gamemode",
                    "gamemode", gamemode.key(),
                    "display_name", gamemode.displayName());
            plugin.sendMessage(sender, "status.servers",
                    "active", String.valueOf(active.size()),
                    "max", String.valueOf(gamemode.maxServers()),
                    "min", String.valueOf(gamemode.minServers()));

            if (active.isEmpty()) {
                plugin.sendMessage(sender, "status.no-servers");
                continue;
            }

            int totalPlayers = active.stream().mapToInt(ManagedServer::playerCount).sum();
            plugin.sendMessage(sender, "status.players",
                    "players", String.valueOf(totalPlayers),
                    "max_players", String.valueOf(gamemode.maxPlayers() * active.size()));

            for (ManagedServer server : active) {
                plugin.sendMessage(sender, "status.countdown",
                        "server_id", server.id(),
                        "remaining", String.valueOf(Math.max(0, server.countdownRemaining())),
                        "countdown", String.valueOf(gamemode.countdownSeconds()));
            }
        }
    }

    private void runCommand(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.sendMessage(sender, "command.usage");
            return;
        }
        String gamemodeKey = args[1].toLowerCase();
        String trigger = args[2].toLowerCase();

        Gamemode gamemode = plugin.config().gamemode(gamemodeKey);
        if (gamemode == null) {
            plugin.sendMessage(sender, "command.gamemode-not-found", "gamemode", gamemodeKey);
            return;
        }
        if (!plugin.serverManager().validTriggers().contains(trigger)) {
            plugin.sendMessage(sender, "command.trigger-not-found", "trigger", trigger);
            return;
        }

        boolean result;
        String serverId = args.length >= 4 ? args[3] : null;
        if (serverId != null && !serverId.isBlank()) {
            ManagedServer server = plugin.serverManager().server(serverId);
            if (server == null) {
                plugin.sendMessage(sender, "command.server-not-found",
                        "server_id", serverId,
                        "gamemode", gamemode.key());
                return;
            }
            result = plugin.serverManager().executeTrigger(server, trigger);
        } else {
            result = plugin.serverManager().executeTrigger(gamemodeKey, trigger);
        }

        if (result) {
            plugin.sendMessage(sender, "command.run-success",
                    "gamemode", gamemode.key(),
                    "trigger", trigger);
        } else {
            plugin.sendMessage(sender, "command.trigger-not-found", "trigger", trigger);
        }
    }

    private void reloadConfig(CommandSender sender) {
        if (plugin.reloadConfiguration()) {
            plugin.sendMessage(sender, "command.reload-success");
        } else {
            plugin.sendMessage(sender, "command.reload-failed");
        }
    }
}
