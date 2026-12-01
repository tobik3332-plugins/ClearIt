package cz.clearit.plugin.command;

import cz.clearit.plugin.ClearItPlugin;
import cz.clearit.plugin.config.ConfigManager.MessagesConfig;
import cz.clearit.plugin.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LaggCommand implements CommandExecutor, TabCompleter {

    private final ClearItPlugin plugin;

    public LaggCommand(ClearItPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        MessagesConfig msg = plugin.getConfigManager().getMessages();

        if (args.length == 0) {
            sender.sendMessage(MessageUtil.parse(msg.usageLagg(), null, null, null, msg.timeLabels()));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        if ("clear".equals(sub)) {
            if (!sender.hasPermission("clearit.clear")) {
                sender.sendMessage(MessageUtil.parse(msg.noPermissionClear(), null, null, null, msg.timeLabels()));
                return true;
            }

            World targetWorld;
            if (args.length >= 2) {
                targetWorld = Bukkit.getWorld(args[1]);
                if (targetWorld == null) {
                    sender.sendMessage(MessageUtil.parse(msg.worldNotFound(), null, null, args[1], msg.timeLabels()));
                    return true;
                }
            } else if (sender instanceof Player player) {
                targetWorld = player.getWorld();
            } else {
                sender.sendMessage(MessageUtil.parse(msg.consoleSpecifyWorld(), null, null, null, msg.timeLabels()));
                return true;
            }

            plugin.getTaskManager().executeCommandClear(targetWorld);
            return true;
        }

        if ("reload".equals(sub)) {
            if (!sender.hasPermission("clearit.admin")) {
                sender.sendMessage(MessageUtil.parse(msg.noPermissionAdmin(), null, null, null, msg.timeLabels()));
                return true;
            }

            plugin.getConfigManager().reload();
            plugin.getTaskManager().start();
            MessagesConfig reloadedMsg = plugin.getConfigManager().getMessages();
            sender.sendMessage(MessageUtil.parse(reloadedMsg.reloaded(), null, null, null, reloadedMsg.timeLabels()));
            return true;
        }

        sender.sendMessage(MessageUtil.parse(msg.unknownSubcommand(), null, null, null, msg.timeLabels()));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> suggestions = new ArrayList<>();

        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            if (sender.hasPermission("clearit.clear") && "clear".startsWith(input)) {
                suggestions.add("clear");
            }
            if (sender.hasPermission("clearit.admin") && "reload".startsWith(input)) {
                suggestions.add("reload");
            }
            return suggestions;
        }

        if (args.length == 2 && "clear".equalsIgnoreCase(args[0]) && sender.hasPermission("clearit.clear")) {
            String worldInput = args[1].toLowerCase(Locale.ROOT);
            for (World world : Bukkit.getWorlds()) {
                if (world.getName().toLowerCase(Locale.ROOT).startsWith(worldInput)) {
                    suggestions.add(world.getName());
                }
            }
        }

        return suggestions;
    }
}
