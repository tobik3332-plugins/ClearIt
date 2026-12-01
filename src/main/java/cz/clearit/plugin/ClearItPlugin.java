package cz.clearit.plugin;

import cz.clearit.plugin.command.LaggCommand;
import cz.clearit.plugin.config.ConfigManager;
import cz.clearit.plugin.task.ClearTaskManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ClearItPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private ClearTaskManager taskManager;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.taskManager = new ClearTaskManager(this);

        LaggCommand laggCommand = new LaggCommand(this);
        PluginCommand cmd = getCommand("lagg");
        if (cmd != null) {
            cmd.setExecutor(laggCommand);
            cmd.setTabCompleter(laggCommand);
        }

        this.taskManager.start();
        getLogger().info("ClearIt plugin byl úspěšně zapnut.");
    }

    @Override
    public void onDisable() {
        if (this.taskManager != null) {
            this.taskManager.stop();
        }
        getLogger().info("ClearIt plugin byl vypnut.");
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public ClearTaskManager getTaskManager() {
        return taskManager;
    }
}
