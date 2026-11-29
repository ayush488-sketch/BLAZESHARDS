package com.ayush.blazeshard;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class ShardsManager {

    private static final DecimalFormat PLAIN_FORMAT = new DecimalFormat("#,##0");

    private final BlazeShard plugin;
    private final File dataFile;
    private final Map<UUID, Long> balances = new HashMap<>();

    public ShardsManager(BlazeShard plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "shards-data.yml");
        loadAll();
    }

    public void loadAll() {
        balances.clear();
        if (!dataFile.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : cfg.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                long amount = Math.max(0L, cfg.getLong(key, 0L));
                balances.put(uuid, amount);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveAll() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            return;
        }
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Long> entry : balances.entrySet()) {
            cfg.set(entry.getKey().toString(), Math.max(0L, entry.getValue()));
        }
        try {
            cfg.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save shards-data.yml: " + e.getMessage());
        }
    }

    public long getShards(UUID uuid) {
        if (uuid == null) return 0L;
        return Math.max(0L, balances.getOrDefault(uuid, 0L));
    }

    public void setShards(UUID uuid, long amount) {
        if (uuid == null) return;
        balances.put(uuid, Math.max(0L, amount));
        saveAll();
    }

    public void addShards(UUID uuid, long amount) {
        if (uuid == null || amount <= 0L) return;
        long current = getShards(uuid);
        long updated = (Long.MAX_VALUE - current < amount) ? Long.MAX_VALUE : current + amount;
        balances.put(uuid, updated);
        saveAll();
    }

    public boolean removeShards(UUID uuid, long amount) {
        if (uuid == null || amount < 0L) return false;
        long current = getShards(uuid);
        if (current < amount) {
            return false;
        }
        balances.put(uuid, current - amount);
        saveAll();
        return true;
    }

    public boolean hasShards(UUID uuid, long amount) {
        return getShards(uuid) >= Math.max(0L, amount);
    }

    public String formatNumber(long value) {
        boolean compact = plugin.getConfig().getBoolean("shards.compact-format", false);
        if (!compact) {
            return PLAIN_FORMAT.format(Math.max(0L, value));
        }
        double v = Math.max(0L, value);
        if (v >= 1_000_000_000_000.0) {
            return String.format(Locale.US, "%.1fT", v / 1_000_000_000_000.0);
        }
        if (v >= 1_000_000_000.0) {
            return String.format(Locale.US, "%.1fB", v / 1_000_000_000.0);
        }
        if (v >= 1_000_000.0) {
            return String.format(Locale.US, "%.1fM", v / 1_000_000.0);
        }
        if (v >= 1_000.0) {
            return String.format(Locale.US, "%.1fK", v / 1_000.0);
        }
        return PLAIN_FORMAT.format(Math.max(0L, value));
    }
                  }
          
