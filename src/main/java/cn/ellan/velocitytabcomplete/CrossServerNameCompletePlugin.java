package cn.ellan.velocitytabcomplete;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.TimeUnit;

public final class CrossServerNameCompletePlugin extends JavaPlugin implements Listener, PluginMessageListener {
    private static final String BUNGEE_CHANNEL = "BungeeCord";
    private static final Set<String> SINGLE_PLAYER_ARGUMENT_COMMANDS = Set.of(
            "tpa", "tpahere", "tphere", "tpignore"
    );
    private static final Set<String> DOUBLE_PLAYER_ARGUMENT_COMMANDS = Set.of(
            "tp", "teleport"
    );
    private static final Set<String> MONEY_PLAYER_SUBCOMMANDS = Set.of(
            "pay"
    );

    private final ConcurrentSkipListSet<String> onlineNames = new ConcurrentSkipListSet<>(String.CASE_INSENSITIVE_ORDER);

    @Override
    public void onEnable() {
        getServer().getMessenger().registerOutgoingPluginChannel(this, BUNGEE_CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, BUNGEE_CHANNEL, this);
        getServer().getPluginManager().registerEvents(this, this);
        refreshLocalNames();
        getServer().getAsyncScheduler().runAtFixedRate(this, task -> requestProxyPlayerList(),
                1L, 3L, TimeUnit.SECONDS);
    }

    @Override
    public void onDisable() {
        getServer().getAsyncScheduler().cancelTasks(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, BUNGEE_CHANNEL);
        getServer().getMessenger().unregisterIncomingPluginChannel(this, BUNGEE_CHANNEL, this);
        onlineNames.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        onlineNames.add(event.getPlayer().getName());
        requestProxyPlayerListVia(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        getServer().getAsyncScheduler().runDelayed(this, task -> requestProxyPlayerList(),
                1L, TimeUnit.SECONDS);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAsyncTabComplete(AsyncTabCompleteEvent event) {
        if (!event.isCommand()) {
            return;
        }

        CompletionRequest request = CompletionRequest.from(event.getBuffer());
        if (!request.shouldCompletePlayerName()) {
            return;
        }

        List<String> suggestions = getSuggestions(request.prefix());
        if (suggestions.isEmpty()) {
            return;
        }

        event.setCompletions(suggestions);
        event.setHandled(true);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!BUNGEE_CHANNEL.equals(channel)) {
            return;
        }

        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(message))) {
            String subChannel = input.readUTF();
            if (!"PlayerList".equals(subChannel)) {
                return;
            }

            input.readUTF();
            Set<String> refreshed = new ConcurrentSkipListSet<>(String.CASE_INSENSITIVE_ORDER);
            String names = input.readUTF();
            if (!names.isBlank()) {
                for (String name : names.split(", ")) {
                    if (!name.isBlank()) {
                        refreshed.add(name);
                    }
                }
            }

            if (!refreshed.isEmpty()) {
                onlineNames.clear();
                onlineNames.addAll(refreshed);
            } else {
                refreshLocalNames();
            }
        } catch (IOException e) {
            getLogger().warning("Failed to read proxy player list: " + e.getMessage());
        }
    }

    private void requestProxyPlayerList() {
        Player player = Bukkit.getOnlinePlayers().stream().findAny().orElse(null);
        if (player == null || !player.isOnline()) {
            onlineNames.clear();
            return;
        }
        refreshLocalNames();
        requestProxyPlayerListVia(player);
    }

    private void requestProxyPlayerListVia(Player player) {
        player.getScheduler().run(this, task -> {
            if (!player.isOnline()) {
                return;
            }
            try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                 DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeUTF("PlayerList");
                output.writeUTF("ALL");
                player.sendPluginMessage(this, BUNGEE_CHANNEL, bytes.toByteArray());
            } catch (IOException e) {
                getLogger().warning("Failed to request proxy player list: " + e.getMessage());
            }
        }, null);
    }

    private void refreshLocalNames() {
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            onlineNames.clear();
            return;
        }
        players.stream().map(Player::getName).forEach(onlineNames::add);
    }

    private List<String> getSuggestions(String prefix) {
        String normalizedPrefix = prefix.toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        for (String name : onlineNames) {
            if (name.toLowerCase(Locale.ROOT).startsWith(normalizedPrefix)) {
                suggestions.add(name);
            }
        }
        suggestions.sort(Comparator.comparing(name -> name.toLowerCase(Locale.ROOT)));
        return suggestions;
    }

    private record CompletionRequest(String command, List<String> arguments, int argumentIndex, String prefix) {
        private static CompletionRequest from(String buffer) {
            String normalized = buffer.startsWith("/") ? buffer.substring(1) : buffer;
            String[] parts = normalized.split(" ", -1);
            String command = parts.length == 0 ? "" : stripNamespace(parts[0].toLowerCase(Locale.ROOT));
            int argumentIndex = Math.max(0, parts.length - 1);
            String prefix = parts.length == 0 ? "" : parts[parts.length - 1];
            List<String> arguments = new ArrayList<>();
            for (int index = 1; index < parts.length; index++) {
                arguments.add(parts[index].toLowerCase(Locale.ROOT));
            }
            return new CompletionRequest(command, arguments, argumentIndex, prefix);
        }

        private boolean shouldCompletePlayerName() {
            if (argumentIndex < 1) {
                return false;
            }
            if (SINGLE_PLAYER_ARGUMENT_COMMANDS.contains(command)) {
                return argumentIndex == 1;
            }
            if (DOUBLE_PLAYER_ARGUMENT_COMMANDS.contains(command)) {
                return argumentIndex == 1 || argumentIndex == 2;
            }
            if ("money".equals(command)) {
                if (argumentIndex == 1) {
                    return true;
                }
                return argumentIndex == 2 && !arguments.isEmpty()
                        && MONEY_PLAYER_SUBCOMMANDS.contains(arguments.get(0));
            }
            return false;
        }

        private static String stripNamespace(String command) {
            int separator = command.indexOf(':');
            if (separator < 0) {
                return command;
            }
            return command.substring(separator + 1);
        }
    }
}