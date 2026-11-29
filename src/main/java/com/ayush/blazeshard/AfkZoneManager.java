package com.ayush.blazeshard;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class AfkZoneManager {

    public static class AfkZoneRegion {
        public final String name;
        public final String worldName;
        public final int minX, minY, minZ;
        public final int maxX, maxY, maxZ;

        public AfkZoneRegion(String name, String worldName, Location a, Location b) {
            this.name = name;
            this.worldName = worldName;
            this.minX = Math.min(a.getBlockX(), b.getBlockX());
            this.minY = Math.min(a.getBlockY(), b.getBlockY());
            this.minZ = Math.min(a.getBlockZ(), b.getBlockZ());
            this.maxX = Math.max(a.getBlockX(), b.getBlockX());
            this.maxY = Math.max(a.getBlockY(), b.getBlockY());
            this.maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        }

        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null) return false;
            if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) return false;
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    private final BlazeShard plugin;
    private final ShardsManager shardsManager;
    private final NamespacedKey wandKey;

    private File zoneFile;
    private FileConfiguration zoneConfig;
    private BukkitTask tickerTask;

    private final Map<String, AfkZoneRegion> zones = new HashMap<>();
    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();

    private final Map<UUID, String> activeZoneByPlayer = new HashMap<>();
    private final Map<UUID, Integer> elapsedSecondsMap = new HashMap<>();
    private final Map<UUID, Integer> displayTimerMap = new HashMap<>();
    private final Map<UUID, BossBar> playerBossBars = new HashMap<>();

    public AfkZoneManager(BlazeShard plugin, ShardsManager shardsManager) {
        this.plugin = plugin;
        this.shardsManager = shardsManager;
        this.wandKey = new NamespacedKey(plugin, "afk_zone_wand");
        loadConfigAndZones();
        startTask();
    }

    public void loadConfigAndZones() {
        this.zoneFile = new File(plugin.getDataFolder(), "axafkzone.yml");
        if (!this.zoneFile.exists()) {
            plugin.saveResource("axafkzone.yml", false);
        }
        this.zoneConfig = YamlConfiguration.loadConfiguration(this.zoneFile);

        zones.clear();
        ConfigurationSection section = zoneConfig.getConfigurationSection("zones");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String worldName = section.getString(key + ".world");
                if (worldName == null) continue;
                World world = Bukkit.getWorld(worldName);
                if (world == null) continue;

                Location p1 = new Location(
                        world,
                        section.getInt(key + ".pos1.x"),
                        section.getInt(key + ".pos1.y"),
                        section.getInt(key + ".pos1.z")
                );
                Location p2 = new Location(
                        world,
                        section.getInt(key + ".pos2.x"),
                        section.getInt(key + ".pos2.y"),
                        section.getInt(key + ".pos2.z")
                );
                zones.put(key.toLowerCase(), new AfkZoneRegion(key, worldName, p1, p2));
            }
        }
    }

    public void saveZones() {
        zoneConfig.set("zones", null);
        for (AfkZoneRegion region : zones.values()) {
            String base = "zones." + region.name + ".";
            zoneConfig.set(base + "world", region.worldName);
            zoneConfig.set(base + "pos1.x", region.minX);
            zoneConfig.set(base + "pos1.y", region.minY);
            zoneConfig.set(base + "pos1.z", region.minZ);
            zoneConfig.set(base + "pos2.x", region.maxX);
            zoneConfig.set(base + "pos2.y", region.maxY);
            zoneConfig.set(base + "pos2.z", region.maxZ);
        }
        try {
            zoneConfig.save(zoneFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save axafkzone.yml: " + e.getMessage());
        }
    }

    public ItemStack createWand() {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color("&5&lAFK Zone Selection Wand"));
            meta.setLore(Arrays.asList(
                    ColorUtil.color("&7Left-Click block: &dSet Pos 1"),
                    ColorUtil.color("&7Right-Click block: &dSet Pos 2"),
                    ColorUtil.color("&7Then run: &f/axafkzone create <name>")
            ));
            meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        return wand;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        Byte val = item.getItemMeta().getPersistentDataContainer().get(wandKey, PersistentDataType.BYTE);
        return val != null && val == (byte) 1;
    }

    public void setPos1(Player player, Location loc) {
        pos1Map.put(player.getUniqueId(), loc.clone());
        player.sendMessage(ColorUtil.color(getPrefix() + "&dPos 1 &aset at &f" + formatCoords(loc)));
    }

    public void setPos2(Player player, Location loc) {
        pos2Map.put(player.getUniqueId(), loc.clone());
        player.sendMessage(ColorUtil.color(getPrefix() + "&dPos 2 &aset at &f" + formatCoords(loc)));
    }

    public boolean createZone(Player player, String name) {
        UUID uuid = player.getUniqueId();
        Location p1 = pos1Map.get(uuid);
        Location p2 = pos2Map.get(uuid);
        if (p1 == null || p2 == null) {
            player.sendMessage(ColorUtil.color(getPrefix() + "&cSelect both Pos 1 and Pos 2 with the wand first!"));
            return false;
        }
        if (p1.getWorld() == null || p2.getWorld() == null || !p1.getWorld().equals(p2.getWorld())) {
            player.sendMessage(ColorUtil.color(getPrefix() + "&cPos 1 and Pos 2 must be in the same world!"));
            return false;
        }
        String cleanName = name.replaceAll("[^a-zA-Z0-9_-]", "");
        if (cleanName.isEmpty()) {
            player.sendMessage(ColorUtil.color(getPrefix() + "&cInvalid zone name!"));
            return false;
        }
        AfkZoneRegion region = new AfkZoneRegion(cleanName, p1.getWorld().getName(), p1, p2);
        zones.put(cleanName.toLowerCase(), region);
        saveZones();
        player.sendMessage(ColorUtil.color(getPrefix() + "&aCreated AFK Zone &d" + cleanName + "&a!"));
        return true;
    }

    public boolean deleteZone(String name) {
        AfkZoneRegion removed = zones.remove(name.toLowerCase());
        if (removed == null) return false;
        saveZones();
        return true;
    }

    public Set<String> getZoneNames() {
        return Collections.unmodifiableSet(zones.keySet());
    }

    public String getCurrentZone(Player player) {
        return activeZoneByPlayer.get(player.getUniqueId());
    }

    public boolean isInAfkZone(Player player) {
        return activeZoneByPlayer.containsKey(player.getUniqueId());
    }

    public int getSecondsRemaining(Player player) {
        int interval = Math.max(1, zoneConfig.getInt("reward-interval-seconds", 60));
        int elapsed = elapsedSecondsMap.getOrDefault(player.getUniqueId(), 0);
        return Math.max(1, interval - elapsed);
    }

    public String getFormattedTimer(Player player) {
        int interval = Math.max(1, zoneConfig.getInt("reward-interval-seconds", 60));
        int elapsed = elapsedSecondsMap.getOrDefault(player.getUniqueId(), 0);
        boolean resetAfterReward = zoneConfig.getBoolean("reset-after-reward", false);
        int direction = zoneConfig.getInt("bossbar-direction", 0);

        int sec;
        if (resetAfterReward && elapsed == 0 && activeZoneByPlayer.containsKey(player.getUniqueId())) {
            sec = interval;
        } else if (direction == 1) {
            sec = Math.min(interval, elapsed);
        } else {
            sec = Math.max(1, interval - elapsed);
        }

        int format = zoneConfig.getInt("timer-format", 3);
        return formatSeconds(sec, format);
    }

    private String formatSeconds(int totalSeconds, int format) {
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;

        if (format == 1) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else if (format == 2) {
            if (hours > 0) return hours + "h";
            if (minutes > 0) return minutes + "m";
            return seconds + "s";
        } else {
            StringBuilder sb = new StringBuilder();
            if (hours > 0) sb.append(hours).append("h ");
            if (minutes > 0) sb.append(minutes).append("m ");
            sb.append(seconds).append("s");
            return sb.toString().trim();
        }
    }

    private void startTask() {
        if (tickerTask != null) {
            tickerTask.cancel();
        }
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayers, 20L, 20L);
    }

    private void tickPlayers() {
        int interval = Math.max(1, zoneConfig.getInt("reward-interval-seconds", 60));
        int ipLimit = zoneConfig.getInt("zone-per-ip-limit", -1);
        boolean resetAfterReward = zoneConfig.getBoolean("reset-after-reward", false);
        int bossbarDirection = zoneConfig.getInt("bossbar-direction", 0);

        Map<String, Integer> ipCounts = new HashMap<>();
        if (ipLimit > 0) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (findMatchingZone(p.getLocation()) != null && p.getAddress() != null) {
                    String ip = p.getAddress().getAddress().getHostAddress();
                    ipCounts.put(ip, ipCounts.getOrDefault(ip, 0) + 1);
                }
            }
        }

        Set<UUID> onlineIds = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            onlineIds.add(uuid);

            AfkZoneRegion matched = findMatchingZone(player.getLocation());
            String previousZone = activeZoneByPlayer.get(uuid);

            if (matched != null) {
                if (!player.hasPermission("blazeshard.afkzone.use") && !player.isOp()) {
                    handleLeave(player, previousZone);
                    continue;
                }

                if (ipLimit > 0 && player.getAddress() != null) {
                    String ip = player.getAddress().getAddress().getHostAddress();
                    if (ipCounts.getOrDefault(ip, 0) > ipLimit) {
                        handleLeave(player, previousZone);
                        String ipMsg = zoneConfig.getString("messages.ip-limit-reached", "&cMax players per IP reached in this AFK zone!");
                        player.sendMessage(ColorUtil.color(getPrefix() + ipMsg));
                        continue;
                    }
                }

                if (previousZone == null || !previousZone.equalsIgnoreCase(matched.name)) {
                    activeZoneByPlayer.put(uuid, matched.name);
                    elapsedSecondsMap.put(uuid, 0);
                    String enterMsg = zoneConfig.getString("messages.zone-entered", "&aEntered AFK Zone &d%zone%&a!");
                    player.sendMessage(ColorUtil.color(getPrefix() + enterMsg.replace("%zone%", matched.name)));
                }

                int elapsed = elapsedSecondsMap.getOrDefault(uuid, 0) + 1;
                if (elapsed >= interval) {
                    giveShardReward(player);
                    elapsed = 0;
                    elapsedSecondsMap.put(uuid, resetAfterReward ? 0 : 0);
                } else {
                    elapsedSecondsMap.put(uuid, elapsed);
                }

                int remaining = Math.max(1, interval - elapsed);
                displayTimerMap.put(uuid, remaining);

                double progress;
                if (bossbarDirection == 1) {
                    progress = Math.max(0.0, Math.min(1.0, (double) elapsed / (double) interval));
                } else {
                    progress = Math.max(0.0, Math.min(1.0, (double) remaining / (double) interval));
                }

                updateBossBar(player, matched.name, remaining, progress);
                updateActionBar(player, matched.name, remaining);
            } else {
                handleLeave(player, previousZone);
            }
        }

        for (UUID uuid : new HashSet<>(activeZoneByPlayer.keySet())) {
            if (!onlineIds.contains(uuid)) {
                activeZoneByPlayer.remove(uuid);
                elapsedSecondsMap.remove(uuid);
                displayTimerMap.remove(uuid);
                removeBossBar(uuid);
            }
        }
    }

    private void handleLeave(Player player, String previousZone) {
        UUID uuid = player.getUniqueId();
        if (previousZone != null) {
            activeZoneByPlayer.remove(uuid);
            elapsedSecondsMap.remove(uuid);
            displayTimerMap.remove(uuid);
            removeBossBar(uuid);
            String leaveMsg = zoneConfig.getString("messages.zone-left", "&cLeft AFK Zone &d%zone%&c.");
            player.sendMessage(ColorUtil.color(getPrefix() + leaveMsg.replace("%zone%", previousZone)));
        }
    }

    private void giveShardReward(Player player) {
        boolean enabled = zoneConfig.getBoolean("rewards.shards.enabled", true);
        if (!enabled) return;

        long amount = zoneConfig.getLong("rewards.shards.amount", 1L);
        double chance = zoneConfig.getDouble("rewards.shards.chance", 100.0);
        double roll = ThreadLocalRandom.current().nextDouble(0.0, 100.0);

        if (chance >= 100.0 || roll < chance) {
            shardsManager.addShards(player.getUniqueId(), amount);
            String msg = zoneConfig.getString("messages.reward-given", "&aYou earned &d+%shards% Shard &afor staying in the AFK Zone!");
            player.sendMessage(ColorUtil.color(getPrefix() + msg.replace("%shards%", String.valueOf(amount))));
        }
    }

    private void updateBossBar(Player player, String zoneName, int remainingSeconds, double progress) {
        if (!zoneConfig.getBoolean("bossbar.enabled", true)) {
            removeBossBar(player.getUniqueId());
            return;
        }

        String rawTitle = zoneConfig.getString("bossbar.title", "&5&lAFK ZONE &7| &fNext Shard in &d%time% &7| &fShards: &5%shards%");
        String formattedTime = formatSeconds(remainingSeconds, zoneConfig.getInt("timer-format", 3));
        String shardsStr = shardsManager.formatNumber(shardsManager.getShards(player.getUniqueId()));

        String title = ColorUtil.color(rawTitle
                .replace("%time%", formattedTime)
                .replace("%seconds%", String.valueOf(remainingSeconds))
                .replace("%shards%", shardsStr)
                .replace("%zone%", zoneName));

        BossBar bar = playerBossBars.get(player.getUniqueId());
        if (bar == null) {
            BarColor color = parseBarColor(zoneConfig.getString("bossbar.color", "PURPLE"));
            BarStyle style = parseBarStyle(zoneConfig.getString("bossbar.style", "SOLID"));
            bar = Bukkit.createBossBar(title, color, style);
            bar.addPlayer(player);
            playerBossBars.put(player.getUniqueId(), bar);
        } else {
            bar.setTitle(title);
            if (!bar.getPlayers().contains(player)) {
                bar.addPlayer(player);
            }
        }
        bar.setProgress(progress);
    }

    private void updateActionBar(Player player, String zoneName, int remainingSeconds) {
        if (!zoneConfig.getBoolean("actionbar.enabled", true)) return;
        String rawMsg = zoneConfig.getString("actionbar.message", "&d✦ AFK Zone &7| &f+1 Shard in &e%time%");
        String formattedTime = formatSeconds(remainingSeconds, zoneConfig.getInt("timer-format", 3));
        String msg = ColorUtil.color(rawMsg
                .replace("%time%", formattedTime)
                .replace("%seconds%", String.valueOf(remainingSeconds))
                .replace("%zone%", zoneName));
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(msg));
    }

    private void removeBossBar(UUID uuid) {
        BossBar bar = playerBossBars.remove(uuid);
        if (bar != null) {
            bar.removeAll();
        }
    }

    public void cleanup() {
        if (tickerTask != null) {
            tickerTask.cancel();
        }
        for (UUID uuid : new HashSet<>(playerBossBars.keySet())) {
            removeBossBar(uuid);
        }
    }

    private AfkZoneRegion findMatchingZone(Location loc) {
        if (loc == null) return null;
        for (AfkZoneRegion region : zones.values()) {
            if (region.contains(loc)) {
                return region;
            }
        }
        return null;
    }

    private BarColor parseBarColor(String name) {
        try {
            return BarColor.valueOf(name.toUpperCase());
        } catch (Exception ignored) {
            return BarColor.PURPLE;
        }
    }

    private BarStyle parseBarStyle(String name) {
        try {
            return BarStyle.valueOf(name.toUpperCase());
        } catch (Exception ignored) {
            return BarStyle.SOLID;
        }
    }

    private String getPrefix() {
        return zoneConfig.getString("prefix", plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r"));
    }

    private String formatCoords(Location loc) {
        return loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ();
    }
              }
      
