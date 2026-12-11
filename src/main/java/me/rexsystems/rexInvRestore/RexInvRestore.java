package me.rexsystems.rexInvRestore;

import me.rexsystems.rexInvRestore.backup.BackupService;
import me.rexsystems.rexInvRestore.command.InvRestoreCommand;
import me.rexsystems.rexInvRestore.config.ConfigManager;
import me.rexsystems.rexInvRestore.gui.ItemFactory;
import me.rexsystems.rexInvRestore.gui.MenuListener;
import me.rexsystems.rexInvRestore.listener.BackupListener;
import me.rexsystems.rexInvRestore.storage.BackupRepository;
import me.rexsystems.rexInvRestore.storage.StorageSettings;
import me.rexsystems.rexInvRestore.util.Messages;
import org.bukkit.command.PluginCommand;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;

public final class RexInvRestore extends JavaPlugin {

    private static final int BSTATS_PLUGIN_ID = 36000;

    private ConfigManager configManager;
    private Messages messages;
    private ItemFactory items;
    private BackupService backups;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.load();
        this.messages = new Messages(configManager);
        this.items = new ItemFactory(configManager);

        StorageSettings storage = configManager.storage();
        BackupRepository repository = new BackupRepository(storage, getLogger());
        try {
            repository.open();
        } catch (Exception ex) {
            getLogger().severe("Could not open the " + storage.dialect().name().toLowerCase() + " database: " + ex.getMessage());
            repository.close();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.backups = new BackupService(this, repository);
        getServer().getPluginManager().registerEvents(new BackupListener(this), this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);

        InvRestoreCommand command = new InvRestoreCommand(this);
        PluginCommand pluginCommand = getCommand("rexinvrestore");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        backups.startTasks();
        new Metrics(this, BSTATS_PLUGIN_ID);
        getLogger().info("RexInvRestore enabled. Storage: " + storage.dialect().name().toLowerCase());
    }

    @Override
    public void onDisable() {
        if (backups != null) {
            backups.shutdown(true);
            backups = null;
        }
        getLogger().info("RexInvRestore disabled.");
    }

    public void reloadPlugin() {
        configManager.reload();
        if (backups != null) {
            backups.startTasks();
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public Messages getMessages() {
        return messages;
    }

    public ItemFactory getItems() {
        return items;
    }

    public BackupService getBackups() {
        return backups;
    }
}
