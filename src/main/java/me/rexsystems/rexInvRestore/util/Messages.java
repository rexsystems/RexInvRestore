package me.rexsystems.rexInvRestore.util;

import me.rexsystems.rexInvRestore.config.ConfigManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Messages {

    private final ConfigManager config;

    public Messages(ConfigManager config) {
        this.config = config;
    }

    public void send(CommandSender sender, String path) {
        send(sender, path, new Placeholders());
    }

    public void send(CommandSender sender, String path, Placeholders placeholders) {
        if (sender == null) {
            return;
        }
        String raw = config.prefixed(path);
        if (raw == null || raw.isBlank()) {
            return;
        }
        sender.sendMessage(TextParser.parse(placeholders.fill(raw)));
    }

    public void broadcast(String permission, String path, Placeholders placeholders) {
        String raw = config.prefixed(path);
        if (raw == null || raw.isBlank()) {
            return;
        }
        Component message = TextParser.parse(placeholders.fill(raw));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(permission)) {
                player.sendMessage(message);
            }
        }
    }

    public void sendHelp(CommandSender sender) {
        send(sender, "help-header");
        for (String line : config.helpLines()) {
            sender.sendMessage(TextParser.parse(line.replace("{prefix}", config.prefix())));
        }
    }

    /**
     * A config value with the prefix and placeholders filled in, for use inside other messages.
     */
    public String template(String path, Placeholders placeholders) {
        return placeholders.fill(config.prefixed(path));
    }
}
