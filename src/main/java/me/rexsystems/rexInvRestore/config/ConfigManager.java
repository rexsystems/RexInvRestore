package me.rexsystems.rexInvRestore.config;

import me.rexsystems.rexInvRestore.RexInvRestore;
import me.rexsystems.rexInvRestore.backup.BackupCause;
import me.rexsystems.rexInvRestore.storage.StorageSettings;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ConfigManager {

    private final RexInvRestore plugin;
    private FileConfiguration config;
    private DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    public ConfigManager(RexInvRestore plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        new ConfigAutoUpdater(plugin).update();
        plugin.reloadConfig();
        this.config = plugin.getConfig();
        this.dateFormatter = buildFormatter();
    }

    public void reload() {
        load();
    }

    public FileConfiguration raw() {
        return config;
    }

    public StorageSettings storage() {
        String type = config.getString("storage.type", "sqlite");
        StorageSettings.Dialect dialect = type != null && type.trim().equalsIgnoreCase("mysql")
                ? StorageSettings.Dialect.MYSQL
                : StorageSettings.Dialect.SQLITE;
        String prefix = config.getString("storage.table-prefix", "rexinv_");
        if (prefix == null || !prefix.matches("[A-Za-z0-9_]*")) {
            plugin.getLogger().warning("storage.table-prefix may only hold letters, digits and _. Using rexinv_.");
            prefix = "rexinv_";
        }
        String fileName = config.getString("storage.sqlite.file", "backups.db");
        if (fileName == null || fileName.isBlank()) {
            fileName = "backups.db";
        }
        return new StorageSettings(
                dialect,
                new File(plugin.getDataFolder(), fileName),
                config.getString("storage.mysql.host", "localhost"),
                config.getInt("storage.mysql.port", 3306),
                config.getString("storage.mysql.database", "minecraft"),
                config.getString("storage.mysql.username", "root"),
                config.getString("storage.mysql.password", ""),
                config.getBoolean("storage.mysql.use-ssl", false),
                config.getString("storage.mysql.properties", ""),
                prefix);
    }

    public boolean causeEnabled(BackupCause cause) {
        return config.getBoolean("backups.causes." + cause.key(), true);
    }

    public int timerMinutes() {
        return Math.max(0, config.getInt("backups.timer-minutes", 10));
    }

    public boolean timerSkipUnchanged() {
        return config.getBoolean("backups.timer-skip-unchanged", true);
    }

    public boolean skipEmpty() {
        return config.getBoolean("backups.skip-empty", true);
    }

    public boolean saveEnderChest() {
        return config.getBoolean("backups.ender-chest", true);
    }

    public boolean worldDisabled(String world) {
        if (world == null) {
            return false;
        }
        List<String> disabled = config.getStringList("backups.disabled-worlds");
        return disabled.stream().anyMatch(name -> name.equalsIgnoreCase(world));
    }

    public int maxAgeDays() {
        return Math.max(0, config.getInt("retention.max-age-days", 14));
    }

    public int maxPerPlayer(BackupCause cause) {
        return Math.max(0, config.getInt("retention.max-per-player." + cause.key(), 0));
    }

    public int cleanupIntervalMinutes() {
        return Math.max(1, config.getInt("retention.cleanup-interval-minutes", 30));
    }

    public boolean queueOffline() {
        return config.getBoolean("restore.queue-offline", true);
    }

    public boolean notifyPlayer() {
        return config.getBoolean("restore.notify-player", true);
    }

    public boolean inventoryIncludesXp() {
        return config.getBoolean("restore.inventory-includes-xp", false);
    }

    public boolean restoreSoundEnabled() {
        return config.getBoolean("restore.sound.enabled", true);
    }

    public String restoreSound() {
        String sound = config.getString("restore.sound.sound", "");
        return sound == null ? "" : sound.trim();
    }

    public float restoreSoundVolume() {
        return (float) config.getDouble("restore.sound.volume", 1.0);
    }

    public float restoreSoundPitch() {
        return (float) config.getDouble("restore.sound.pitch", 1.0);
    }

    public DateTimeFormatter dateFormatter() {
        return dateFormatter;
    }

    public String causeName(BackupCause cause) {
        String name = config.getString("cause-names." + cause.key(), cause.key());
        return name == null ? cause.key() : name;
    }

    public int browserMaxEntries() {
        return Math.max(1, Math.min(5000, config.getInt("gui.browser.max-entries", 500)));
    }

    public ConfigurationSection section(String path) {
        return config.getConfigurationSection(path);
    }

    public String string(String path, String fallback) {
        String value = config.getString(path, fallback);
        return value == null ? fallback : value;
    }

    public List<String> strings(String path) {
        return config.getStringList(path);
    }

    public String message(String path) {
        if (config.isList("messages." + path)) {
            return "";
        }
        return config.getString("messages." + path, "");
    }

    public String prefix() {
        String prefix = message("prefix");
        return prefix == null ? "" : prefix;
    }

    public String prefixed(String path) {
        String raw = message(path);
        if (raw == null) {
            return "";
        }
        return raw.replace("<prefix>", prefix()).replace("{prefix}", prefix());
    }

    public List<String> helpLines() {
        List<String> copy = new ArrayList<>();
        for (String line : config.getStringList("messages.help")) {
            if (line != null && !line.isBlank()) {
                copy.add(line);
            }
        }
        return copy;
    }

    public String timeUnit(String unit) {
        String value = config.getString("messages.time-units." + unit, unit.substring(0, 1));
        return value == null ? unit.substring(0, 1) : value;
    }

    private DateTimeFormatter buildFormatter() {
        String pattern = config.getString("format.date", "dd.MM.yyyy HH:mm:ss");
        DateTimeFormatter formatter;
        try {
            formatter = DateTimeFormatter.ofPattern(pattern == null ? "dd.MM.yyyy HH:mm:ss" : pattern, Locale.ROOT);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("format.date is not a valid pattern: " + ex.getMessage());
            formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", Locale.ROOT);
        }
        String zone = config.getString("format.time-zone", "");
        ZoneId zoneId = ZoneId.systemDefault();
        if (zone != null && !zone.isBlank()) {
            try {
                zoneId = ZoneId.of(zone.trim());
            } catch (Exception ex) {
                plugin.getLogger().warning("format.time-zone is not a valid zone id: " + zone);
            }
        }
        return formatter.withZone(zoneId);
    }
}
