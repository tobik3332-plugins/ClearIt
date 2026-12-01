package cz.clearit.plugin.task;

import com.nexomc.nexo.api.NexoItems;
import cz.clearit.plugin.ClearItPlugin;
import cz.clearit.plugin.config.ConfigManager;
import cz.clearit.plugin.config.ConfigManager.RemovalSettings;
import cz.clearit.plugin.config.ConfigManager.WarningEntry;
import cz.clearit.plugin.util.MessageUtil;
import cz.clearit.plugin.util.MessageUtil.TimeLabels;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ClearTaskManager {

    private final ClearItPlugin plugin;
    private BukkitTask mainTask;
    private int elapsedSeconds = 0;
    private final Set<String> sentWarnings = new HashSet<>();

    public ClearTaskManager(ClearItPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        this.elapsedSeconds = 0;
        this.sentWarnings.clear();

        this.mainTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSecond, 20L, 20L);
    }

    public void stop() {
        if (mainTask != null) {
            mainTask.cancel();
            mainTask = null;
        }
    }

    public void resetTimer() {
        this.elapsedSeconds = 0;
        this.sentWarnings.clear();
    }

    private void tickSecond() {
        ConfigManager cfg = plugin.getConfigManager();
        TimeLabels labels = cfg.getMessages().timeLabels();
        elapsedSeconds++;

        if (!cfg.isPerWorldClear()) {
            RemovalSettings settings = cfg.getGlobalSettings();
            if (!settings.enabled()) {
                return;
            }
            int interval = Math.max(1, settings.intervalSeconds());
            handleWarningsForSettings(settings, interval, "global", labels);

            if (elapsedSeconds >= interval) {
                runAutoRemovalGlobal(settings, labels);
                elapsedSeconds = 0;
                sentWarnings.clear();
            }
        } else {
            int maxInterval = 1;
            for (World world : Bukkit.getWorlds()) {
                RemovalSettings ws = cfg.getEffectiveWorldSettings(world.getName());
                if (!ws.enabled() || ws.worldFilter().contains(world.getName())) {
                    continue;
                }
                int interval = Math.max(1, ws.intervalSeconds());
                if (interval > maxInterval) {
                    maxInterval = interval;
                }
                handleWarningsForWorld(world, ws, interval, labels);

                if (elapsedSeconds >= interval) {
                    int removed = clearEntitiesInWorld(world, ws, true);
                    if (ws.broadcastRemoval()) {
                        Component msg = MessageUtil.parse(ws.broadcastMessage(), removed, null, world.getName(), labels);
                        world.getPlayers().forEach(p -> p.sendMessage(msg));
                    }
                }
            }
            if (elapsedSeconds >= maxInterval) {
                elapsedSeconds = 0;
                sentWarnings.clear();
            }
        }
    }

    private void handleWarningsForSettings(RemovalSettings settings, int interval, String keyPrefix, TimeLabels labels) {
        for (WarningEntry warning : settings.warnings()) {
            String key = keyPrefix + ":" + warning.time() + ":" + warning.message();
            if (elapsedSeconds == warning.time() && !sentWarnings.contains(key)) {
                sentWarnings.add(key);
                int remaining = Math.max(0, interval - elapsedSeconds);
                for (World world : Bukkit.getWorlds()) {
                    if (!settings.worldFilter().contains(world.getName())) {
                        Component msg = MessageUtil.parse(warning.message(), null, remaining, world.getName(), labels);
                        world.getPlayers().forEach(p -> p.sendMessage(msg));
                    }
                }
            }
        }
    }

    private void handleWarningsForWorld(World world, RemovalSettings settings, int interval, TimeLabels labels) {
        for (WarningEntry warning : settings.warnings()) {
            String key = world.getName() + ":" + warning.time() + ":" + warning.message();
            if (elapsedSeconds == warning.time() && !sentWarnings.contains(key)) {
                sentWarnings.add(key);
                int remaining = Math.max(0, interval - elapsedSeconds);
                Component msg = MessageUtil.parse(warning.message(), null, remaining, world.getName(), labels);
                world.getPlayers().forEach(p -> p.sendMessage(msg));
            }
        }
    }

    private void runAutoRemovalGlobal(RemovalSettings settings, TimeLabels labels) {
        int totalRemoved = 0;
        for (World world : Bukkit.getWorlds()) {
            if (settings.worldFilter().contains(world.getName())) {
                continue;
            }
            totalRemoved += clearEntitiesInWorld(world, settings, true);
        }

        if (settings.broadcastRemoval()) {
            for (World world : Bukkit.getWorlds()) {
                if (!settings.worldFilter().contains(world.getName())) {
                    Component msg = MessageUtil.parse(settings.broadcastMessage(), totalRemoved, null, world.getName(), labels);
                    world.getPlayers().forEach(p -> p.sendMessage(msg));
                }
            }
        }
    }

    public int executeCommandClear(World world) {
        ConfigManager cfg = plugin.getConfigManager();
        RemovalSettings cmdSettings = cfg.getCommandClearSettings();
        TimeLabels labels = cfg.getMessages().timeLabels();

        int removed = clearEntitiesInWorld(world, cmdSettings, false);

        for (WarningEntry warning : cmdSettings.warnings()) {
            Component warnMsg = MessageUtil.parse(warning.message(), removed, 0, world.getName(), labels);
            world.getPlayers().forEach(p -> p.sendMessage(warnMsg));
        }

        if (cmdSettings.broadcastRemoval()) {
            Component doneMsg = MessageUtil.parse(cmdSettings.broadcastMessage(), removed, null, world.getName(), labels);
            world.getPlayers().forEach(p -> p.sendMessage(doneMsg));
        }

        resetTimer();
        return removed;
    }

    private int clearEntitiesInWorld(World world, RemovalSettings settings, boolean allowCustomEntities) {
        int removedCount = 0;
        boolean isWhitelist = !"blacklist".equalsIgnoreCase(settings.filterType());
        boolean clearNexo = plugin.getConfigManager().isClearNexoItems();
        boolean nexoInstalled = Bukkit.getPluginManager().isPluginEnabled("Nexo");

        for (Entity entity : world.getEntities()) {
            if (entity instanceof Item itemEntity) {
                if (!settings.item()) {
                    continue;
                }
                ItemStack stack = itemEntity.getItemStack();
                String nexoId = (nexoInstalled) ? getNexoIdSafe(stack) : null;

                if (nexoId != null) {
                    if (!clearNexo) {
                        continue;
                    }
                    boolean listed = settings.itemFilter().contains("nexo-" + nexoId.toLowerCase());
                    if (isWhitelist && listed) {
                        continue;
                    }
                    if (!isWhitelist && !listed) {
                        continue;
                    }
                } else {
                    String materialName = stack.getType().name().toUpperCase();
                    boolean listed = settings.itemFilter().contains(materialName);
                    if (isWhitelist && listed) {
                        continue;
                    }
                    if (!isWhitelist && !listed) {
                        continue;
                    }
                }

                itemEntity.remove();
                removedCount++;
                continue;
            }

            if (settings.boat() && entity instanceof Boat) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.fallingBlock() && entity instanceof FallingBlock) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.experienceOrb() && entity instanceof ExperienceOrb) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.painting() && entity instanceof Painting) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.projectile() && entity instanceof Projectile) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.itemFrame() && entity instanceof ItemFrame) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.minecart() && entity instanceof Minecart) {
                entity.remove();
                removedCount++;
                continue;
            }
            if (settings.primedTnt() && entity instanceof TNTPrimed) {
                entity.remove();
                removedCount++;
                continue;
            }

            if (allowCustomEntities && matchesCustomEntityRule(entity, settings.removeEntities())) {
                entity.remove();
                removedCount++;
            }
        }

        return removedCount;
    }

    private String getNexoIdSafe(ItemStack stack) {
        try {
            return NexoItems.idFromItem(stack);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean matchesCustomEntityRule(Entity entity, List<String> rules) {
        if (rules == null || rules.isEmpty()) {
            return false;
        }
        for (String rawRule : rules) {
            if (rawRule == null || rawRule.isBlank()) {
                continue;
            }
            String[] parts = rawRule.trim().split("\\s+");
            String typeToken = parts[0].toUpperCase();
            if (!entity.getType().name().equalsIgnoreCase(typeToken)) {
                continue;
            }

            boolean allConditionsMet = true;
            for (int i = 1; i < parts.length; i++) {
                String cond = parts[i];
                if ("onGround".equalsIgnoreCase(cond)) {
                    if (!entity.isOnGround()) {
                        allConditionsMet = false;
                        break;
                    }
                } else if ("!isMounted".equalsIgnoreCase(cond)) {
                    if (!entity.getPassengers().isEmpty() || entity.isInsideVehicle()) {
                        allConditionsMet = false;
                        break;
                    }
                } else if ("!hasName".equalsIgnoreCase(cond)) {
                    if (entity.customName() != null) {
                        allConditionsMet = false;
                        break;
                    }
                } else if (cond.toLowerCase().startsWith("livetime=")) {
                    try {
                        int minTicks = Integer.parseInt(cond.substring(9));
                        if (entity.getTicksLived() < minTicks) {
                            allConditionsMet = false;
                            break;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                } else if (entity instanceof Fireball && "Fireball".equalsIgnoreCase(typeToken)) {
                    // shoda typu
                } else if (entity instanceof LivingEntity && cond.equalsIgnoreCase("living")) {
                    // podpora živých entit
                }
            }

            if (allConditionsMet) {
                return true;
            }
        }
        return false;
    }
}
