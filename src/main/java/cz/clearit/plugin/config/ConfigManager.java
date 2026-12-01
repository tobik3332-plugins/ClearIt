package cz.clearit.plugin.config;

import cz.clearit.plugin.ClearItPlugin;
import cz.clearit.plugin.util.MessageUtil.TimeLabels;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ConfigManager {

    public record WarningEntry(int time, String message) {
    }

    public record MessagesConfig(
            String noPermissionClear,
            String noPermissionAdmin,
            String usageLagg,
            String unknownSubcommand,
            String worldNotFound,
            String consoleSpecifyWorld,
            String reloaded,
            TimeLabels timeLabels
    ) {
        public static MessagesConfig defaults() {
            return new MessagesConfig(
                    "&8[&cUpozornění&8] &cNemáš oprávnění &7clearit.clear&c!",
                    "&8[&cUpozornění&8] &cNemáš oprávnění &7clearit.admin&c!",
                    "&8[&cUpozornění&8] &7Použití: &c/lagg clear [svět]&7, &c/lagg reload",
                    "&8[&cUpozornění&8] &7Neznámý pod příkaz. Použij &c/lagg clear&7 nebo &c/lagg reload&7.",
                    "&8[&cUpozornění&8] &cSvět &7+world &cnebyl nalezen!",
                    "&8[&cUpozornění&8] &cZ konzole musíš specifikovat svět: &7/lagg clear <svět>",
                    "&8[&cUpozornění&8] &aKonfigurace pluginu ClearIt byla úspěšně načtena!",
                    TimeLabels.defaults()
            );
        }
    }

    public record RemovalSettings(
            boolean enabled,
            String filterType,
            String broadcastMessage,
            boolean broadcastRemoval,
            int intervalSeconds,
            Set<String> worldFilter,
            boolean boat,
            boolean fallingBlock,
            boolean experienceOrb,
            boolean painting,
            boolean projectile,
            boolean item,
            boolean itemFrame,
            boolean minecart,
            boolean primedTnt,
            Set<String> itemFilter,
            List<String> removeEntities,
            List<WarningEntry> warnings
    ) {
    }

    public record WorldConfig(
            boolean useDefaultSettings,
            RemovalSettings settings
    ) {
    }

    private final ClearItPlugin plugin;
    private boolean perWorldClear;
    private boolean clearNexoItems;
    private MessagesConfig messages;
    private RemovalSettings globalSettings;
    private RemovalSettings commandClearSettings;
    private final Map<String, WorldConfig> worldConfigs = new HashMap<>();

    public ConfigManager(ClearItPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.perWorldClear = cfg.getBoolean("per-world-clear", false);
        this.clearNexoItems = cfg.getBoolean("clear-nexo-items", false);
        this.messages = parseMessages(cfg.getConfigurationSection("messages"));

        ConfigurationSection autoSection = cfg.getConfigurationSection("auto-removal");
        this.globalSettings = parseRemovalSettings(autoSection, true);

        ConfigurationSection cmdSection = cfg.getConfigurationSection("command-clear");
        this.commandClearSettings = parseRemovalSettings(cmdSection, false);

        ensureAllWorldsInConfig(cfg);
        loadWorldConfigs(cfg);
    }

    private MessagesConfig parseMessages(ConfigurationSection section) {
        MessagesConfig defaults = MessagesConfig.defaults();
        if (section == null) {
            return defaults;
        }

        ConfigurationSection timeSec = section.getConfigurationSection("time");
        TimeLabels defaultLabels = TimeLabels.defaults();
        TimeLabels timeLabels = (timeSec == null)
                ? defaultLabels
                : new TimeLabels(
                timeSec.getString("second-singular", defaultLabels.secondSingular()),
                timeSec.getString("second-few", defaultLabels.secondFew()),
                timeSec.getString("second-many", defaultLabels.secondMany()),
                timeSec.getString("minute-singular", defaultLabels.minuteSingular()),
                timeSec.getString("minute-few", defaultLabels.minuteFew()),
                timeSec.getString("minute-many", defaultLabels.minuteMany()),
                timeSec.getString("hour-singular", defaultLabels.hourSingular()),
                timeSec.getString("hour-few", defaultLabels.hourFew()),
                timeSec.getString("hour-many", defaultLabels.hourMany())
        );

        return new MessagesConfig(
                section.getString("no-permission-clear", defaults.noPermissionClear()),
                section.getString("no-permission-admin", defaults.noPermissionAdmin()),
                section.getString("usage-lagg", defaults.usageLagg()),
                section.getString("unknown-subcommand", defaults.unknownSubcommand()),
                section.getString("world-not-found", defaults.worldNotFound()),
                section.getString("console-specify-world", defaults.consoleSpecifyWorld()),
                section.getString("reloaded", defaults.reloaded()),
                timeLabels
        );
    }

    private void ensureAllWorldsInConfig(FileConfiguration cfg) {
        ConfigurationSection worldsSection = cfg.getConfigurationSection("worlds");
        if (worldsSection == null) {
            worldsSection = cfg.createSection("worlds");
        }

        boolean changed = false;
        for (World world : Bukkit.getWorlds()) {
            String worldName = world.getName();
            if (!worldsSection.isConfigurationSection(worldName)) {
                ConfigurationSection ws = worldsSection.createSection(worldName);
                ws.set("use-default-settings", false);
                ws.set("enabled", true);
                ws.set("type", "whitelist");
                ws.set("broadcast-message", "&8[&cUpozornění&8] &aÚspěšně &7bylo odstraněno &a+RemoveAmount&7 itemů!");
                ws.set("broadcast-removal", true);
                ws.set("autoremoval-interval", 600);
                ws.set("boat", false);
                ws.set("falling-block", false);
                ws.set("experience-orb", false);
                ws.set("painting", false);
                ws.set("projectile", false);
                ws.set("item", true);
                ws.set("itemframe", false);
                ws.set("minecart", false);
                ws.set("primed-tnt", true);
                ws.set("item-filter", List.of("Dragon_Egg", "Echo_Shard"));
                ws.set("remove-entities", Collections.emptyList());
                ws.set("warnings", List.of(
                        "time:540 msg:&8[&cVarování&8] &7Všechny dropnuté itemy se odstraní za &c+remaining +remaining-unit&7!",
                        "time:580 msg:&8[&cVarování&8] &7Všechny dropnuté itemy se odstraní za &c+remaining +remaining-unit&7!",
                        "time:597 msg:&8[&cVarování&8] &7Všechny dropnuté itemy se odstraní za &c+remaining +remaining-unit&7!"
                ));
                changed = true;
            }
        }

        if (changed) {
            plugin.saveConfig();
            plugin.reloadConfig();
        }
    }

    private void loadWorldConfigs(FileConfiguration cfg) {
        worldConfigs.clear();
        ConfigurationSection worldsSection = cfg.getConfigurationSection("worlds");
        if (worldsSection == null) {
            return;
        }

        for (String worldName : worldsSection.getKeys(false)) {
            ConfigurationSection ws = worldsSection.getConfigurationSection(worldName);
            if (ws == null) {
                continue;
            }
            boolean useDefault = ws.getBoolean("use-default-settings", false);
            RemovalSettings parsed = parseRemovalSettings(ws, true);
            worldConfigs.put(worldName, new WorldConfig(useDefault, parsed));
        }
    }

    private RemovalSettings parseRemovalSettings(ConfigurationSection section, boolean includeEntitiesAndTimer) {
        if (section == null) {
            return new RemovalSettings(
                    true,
                    "whitelist",
                    "&8[&cUpozornění&8] &aÚspěšně &7bylo odstraněno &a+RemoveAmount&7 itemů!",
                    true,
                    600,
                    Collections.emptySet(),
                    false,
                    false,
                    false,
                    false,
                    false,
                    true,
                    false,
                    false,
                    true,
                    Set.of("DRAGON_EGG", "ECHO_SHARD"),
                    Collections.emptyList(),
                    Collections.emptyList()
            );
        }

        boolean enabled = section.getBoolean("enabled", true);
        String type = section.getString("type", "whitelist");
        String broadcastMsg = section.getString("broadcast-message", "&8[&cUpozornění&8] &aÚspěšně &7bylo odstraněno &a+RemoveAmount&7 itemů!");
        boolean broadcastRemoval = section.getBoolean("broadcast-removal", true);
        int interval = includeEntitiesAndTimer ? section.getInt("autoremoval-interval", 600) : 0;

        Set<String> worldFilter = new HashSet<>(section.getStringList("world-filter"));
        boolean boat = section.getBoolean("boat", false);
        boolean fallingBlock = section.getBoolean("falling-block", false);
        boolean experienceOrb = section.getBoolean("experience-orb", false);
        boolean painting = section.getBoolean("painting", false);
        boolean projectile = section.getBoolean("projectile", false);
        boolean item = section.getBoolean("item", true);
        boolean itemFrame = section.getBoolean("itemframe", false);
        boolean minecart = section.getBoolean("minecart", false);
        boolean primedTnt = section.getBoolean("primed-tnt", true);

        Set<String> itemFilter = new HashSet<>();
        for (String entry : section.getStringList("item-filter")) {
            if (entry != null && !entry.isBlank()) {
                String trimmed = entry.trim();
                if (trimmed.toLowerCase().startsWith("nexo-")) {
                    itemFilter.add("nexo-" + trimmed.substring(5).toLowerCase());
                } else {
                    itemFilter.add(trimmed.toUpperCase());
                }
            }
        }

        List<String> removeEntities = includeEntitiesAndTimer
                ? section.getStringList("remove-entities")
                : Collections.emptyList();

        List<WarningEntry> warnings = section.getStringList("warnings").stream()
                .map(ConfigManager::parseWarningLine)
                .filter(w -> w != null)
                .toList();

        return new RemovalSettings(
                enabled,
                type == null ? "whitelist" : type.toLowerCase(),
                broadcastMsg,
                broadcastRemoval,
                interval,
                worldFilter,
                boat,
                fallingBlock,
                experienceOrb,
                painting,
                projectile,
                item,
                itemFrame,
                minecart,
                primedTnt,
                itemFilter,
                removeEntities,
                warnings
        );
    }

    private static WarningEntry parseWarningLine(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        int time = 0;
        String text = raw.trim();

        if (text.startsWith("time:")) {
            int spaceIdx = text.indexOf(' ');
            if (spaceIdx > 5) {
                try {
                    time = Integer.parseInt(text.substring(5, spaceIdx).trim());
                    text = text.substring(spaceIdx + 1).trim();
                } catch (NumberFormatException ignored) {
                }
            }
        }

        if (text.startsWith("msg:")) {
            text = text.substring(4);
        }

        return new WarningEntry(time, text);
    }

    public boolean isPerWorldClear() {
        return perWorldClear;
    }

    public boolean isClearNexoItems() {
        return clearNexoItems;
    }

    public MessagesConfig getMessages() {
        return messages;
    }

    public RemovalSettings getGlobalSettings() {
        return globalSettings;
    }

    public RemovalSettings getCommandClearSettings() {
        return commandClearSettings;
    }

    public RemovalSettings getEffectiveWorldSettings(String worldName) {
        if (!perWorldClear) {
            return globalSettings;
        }
        WorldConfig wc = worldConfigs.get(worldName);
        if (wc == null || wc.useDefaultSettings()) {
            return globalSettings;
        }
        return wc.settings();
    }
}
