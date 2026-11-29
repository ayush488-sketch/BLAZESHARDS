package com.ayush.blazeshard;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class SmartSpawnerManager {

    public static class DropConfig {
        public final Material material;
        public final int min;
        public final int max;
        public final double chance;

        public DropConfig(Material material, int min, int max, double chance) {
            this.material = material;
            this.min = min;
            this.max = max;
            this.chance = chance;
        }
    }

    public static class SpawnerMobConfig {
        public final EntityType type;
        public final String displayName;
        public final int shopSlot;
        public final long cost;
        public final int xpPerCycle;
        public final List<DropConfig> drops;

        public SpawnerMobConfig(EntityType type, String displayName, int shopSlot, long cost, int xpPerCycle, List<DropConfig> drops) {
            this.type = type;
            this.displayName = displayName;
            this.shopSlot = shopSlot;
            this.cost = cost;
            this.xpPerCycle = xpPerCycle;
            this.drops = drops;
        }
    }

    public static class PlacedSpawnerData {
        public final String id;
        public final Location location;
        public final EntityType mobType;
        public int stackSize;
        public int storedXp;
        public final Map<Material, Integer> storedItems = new LinkedHashMap<>();
        public int cycleTicks;

        public PlacedSpawnerData(String id, Location location, EntityType mobType, int stackSize) {
            this.id = id;
            this.location = location;
            this.mobType = mobType;
            this.stackSize = stackSize;
            this.storedXp = 0;
            this.cycleTicks = 0;
        }

        public void addItem(Material material, int amount) {
            if (amount <= 0) return;
            storedItems.put(material, storedItems.getOrDefault(material, 0) + amount);
        }
    }

    private final BlazeShard plugin;
    private final NamespacedKey spawnerTypeKey;
    private final NamespacedKey spawnerStackKey;

    private File spawnerConfigFile;
    private FileConfiguration spawnerConfig;
    private File dataFile;
    private FileConfiguration dataConfig;
    private BukkitTask lootTask;

    private final Map<EntityType, SpawnerMobConfig> mobConfigs = new LinkedHashMap<>();
    private final Map<String, PlacedSpawnerData> spawnersByKey = new HashMap<>();

    public SmartSpawnerManager(BlazeShard plugin) {
        this.plugin = plugin;
        this.spawnerTypeKey = new NamespacedKey(plugin, "smart_spawner_type");
        this.spawnerStackKey = new NamespacedKey(plugin, "smart_spawner_stack");
        loadConfigAndData();
        startLootTask();
    }

    public void loadConfigAndData() {
        this.spawnerConfigFile = new File(plugin.getDataFolder(), "smartspawners.yml");
        if (!this.spawnerConfigFile.exists()) {
            plugin.saveResource("smartspawners.yml", false);
        }
        this.spawnerConfig = YamlConfiguration.loadConfiguration(this.spawnerConfigFile);

        mobConfigs.clear();
        ConfigurationSection mobsSection = spawnerConfig.getConfigurationSection("spawner_mobs");
        if (mobsSection != null) {
            for (String mobKey : mobsSection.getKeys(false)) {
                try {
                    EntityType type = EntityType.valueOf(mobKey.toUpperCase());
                    String base = "spawner_mobs." + mobKey + ".";
                    String displayName = spawnerConfig.getString(base + "display-name", "&e" + mobKey + " Spawner");
                    int shopSlot = spawnerConfig.getInt(base + "shop-slot", 10);
                    long cost = spawnerConfig.getLong(base + "cost", 500L);
                    int xp = spawnerConfig.getInt(base + "xp", 10);

                    List<DropConfig> drops = new ArrayList<>();
                    ConfigurationSection dropsSection = spawnerConfig.getConfigurationSection(base + "drops");
                    if (dropsSection != null) {
                        for (String dropKey : dropsSection.getKeys(false)) {
                            String dBase = base + "drops." + dropKey + ".";
                            String matName = spawnerConfig.getString(dBase + "material", "ROTTEN_FLESH");
                            Material mat = Material.matchMaterial(matName);
                            if (mat == null) continue;
                            int min = spawnerConfig.getInt(dBase + "min", 1);
                            int max = spawnerConfig.getInt(dBase + "max", 1);
                            double chance = spawnerConfig.getDouble(dBase + "chance", 100.0);
                            drops.add(new DropConfig(mat, Math.max(1, min), Math.max(min, max), chance));
                        }
                    }

                    mobConfigs.put(type, new SpawnerMobConfig(type, displayName, shopSlot, cost, xp, drops));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        this.dataFile = new File(plugin.getDataFolder(), "spawners-data.yml");
        if (!this.dataFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                this.dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Could not create spawners-data.yml: " + e.getMessage());
            }
        }
        this.dataConfig = YamlConfiguration.loadConfiguration(this.dataFile);

        spawnersByKey.clear();
        ConfigurationSection placedSection = dataConfig.getConfigurationSection("spawners");
        if (placedSection != null) {
            for (String id : placedSection.getKeys(false)) {
                String base = "spawners." + id + ".";
                String worldName = dataConfig.getString(base + "world");
                if (worldName == null) continue;
                World world = Bukkit.getWorld(worldName);
                if (world == null) continue;

                int x = dataConfig.getInt(base + "x");
                int y = dataConfig.getInt(base + "y");
                int z = dataConfig.getInt(base + "z");
                Location loc = new Location(world, x, y, z);

                String typeStr = dataConfig.getString(base + "type");
                if (typeStr == null) continue;
                try {
                    EntityType type = EntityType.valueOf(typeStr.toUpperCase());
                    int stack = Math.max(1, dataConfig.getInt(base + "stack", 1));
                    PlacedSpawnerData data = new PlacedSpawnerData(id, loc, type, stack);
                    data.storedXp = Math.max(0, dataConfig.getInt(base + "xp", 0));

                    ConfigurationSection itemsSec = dataConfig.getConfigurationSection(base + "items");
                    if (itemsSec != null) {
                        for (String matKey : itemsSec.getKeys(false)) {
                            Material mat = Material.matchMaterial(matKey);
                            if (mat != null) {
                                data.addItem(mat, itemsSec.getInt(matKey, 0));
                            }
                        }
                    }

                    spawnersByKey.put(toKey(loc), data);
                    syncBlockSpawnerType(loc, type);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void saveData() {
        dataConfig.set("spawners", null);
        int idx = 0;
        for (PlacedSpawnerData data : spawnersByKey.values()) {
            String base = "spawners.s_" + (idx++) + ".";
            dataConfig.set(base + "world", data.location.getWorld().getName());
            dataConfig.set(base + "x", data.location.getBlockX());
            dataConfig.set(base + "y", data.location.getBlockY());
            dataConfig.set(base + "z", data.location.getBlockZ());
            dataConfig.set(base + "type", data.mobType.name());
            dataConfig.set(base + "stack", data.stackSize);
            dataConfig.set(base + "xp", data.storedXp);
            for (Map.Entry<Material, Integer> entry : data.storedItems.entrySet()) {
                dataConfig.set(base + "items." + entry.getKey().name(), entry.getValue());
            }
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save spawners-data.yml: " + e.getMessage());
        }
    }

    public ItemStack createSpawnerItem(EntityType type, int amount) {
        int maxStack = Math.min(64, Math.max(1, spawnerConfig.getInt("spawner_properties.default.max_stack_size", 64)));
        int safeAmount = Math.max(1, Math.min(maxStack, amount));

        SpawnerMobConfig cfg = mobConfigs.get(type);
        String name = cfg != null ? cfg.displayName : "&e" + type.name() + " Spawner";

        ItemStack item = new ItemStack(Material.SPAWNER, safeAmount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name + " &7(&a" + safeAmount + "x&7)"));
            meta.setLore(Arrays.asList(
                    ColorUtil.color("&7SmartSpawner &8(&d12s Loot Cycle&8)"),
                    ColorUtil.color("&7Type: &f" + type.name()),
                    ColorUtil.color("&7Stack: &a" + safeAmount + "&7/&f" + maxStack),
                    ColorUtil.color("&ePlace & Right-Click to collect loot & XP!")
            ));
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(spawnerTypeKey, PersistentDataType.STRING, type.name());
            pdc.set(spawnerStackKey, PersistentDataType.INTEGER, safeAmount);
            item.setItemMeta(meta);
        }
        return item;
    }

    public EntityType getSpawnerTypeFromItem(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(spawnerTypeKey, PersistentDataType.STRING);
        if (raw == null) return null;
        try {
            return EntityType.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public int getSpawnerStackFromItem(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) return 1;
        Integer stack = item.getItemMeta().getPersistentDataContainer().get(spawnerStackKey, PersistentDataType.INTEGER);
        return stack == null ? Math.max(1, item.getAmount()) : Math.max(1, stack);
    }

    public PlacedSpawnerData getPlacedSpawner(Location loc) {
        return spawnersByKey.get(toKey(loc));
    }

    public PlacedSpawnerData registerPlacedSpawner(Location loc, EntityType type, int stackSize) {
        int maxStack = Math.min(64, Math.max(1, spawnerConfig.getInt("spawner_properties.default.max_stack_size", 64)));
        int safeStack = Math.max(1, Math.min(maxStack, stackSize));
        String key = toKey(loc);
        PlacedSpawnerData data = new PlacedSpawnerData(key, loc.getBlock().getLocation(), type, safeStack);
        spawnersByKey.put(key, data);
        syncBlockSpawnerType(loc, type);
        spawnParticle(loc, "particle.spawner_stack", Particle.HAPPY_VILLAGER);
        return data;
    }

    public boolean tryStackSpawner(PlacedSpawnerData target, EntityType incomingType, int addCount) {
        if (target == null || target.mobType != incomingType) return false;
        int maxStack = Math.min(64, Math.max(1, spawnerConfig.getInt("spawner_properties.default.max_stack_size", 64)));
        if (target.stackSize >= maxStack) return false;

        int canAdd = Math.min(addCount, maxStack - target.stackSize);
        if (canAdd <= 0) return false;

        target.stackSize += canAdd;
        spawnParticle(target.location, "particle.spawner_stack", Particle.HAPPY_VILLAGER);
        return true;
    }

    public void removePlacedSpawner(Location loc) {
        spawnersByKey.remove(toKey(loc));
    }

    public Map<EntityType, SpawnerMobConfig> getMobConfigs() {
        return Collections.unmodifiableMap(mobConfigs);
    }

    public int getMaxStackSize() {
        return Math.min(64, Math.max(1, spawnerConfig.getInt("spawner_properties.default.max_stack_size", 64)));
    }

    public boolean isNaturalSpawnerProtected() {
        return spawnerConfig.getBoolean("natural_spawner.protect_from_explosions", true)
                || !spawnerConfig.getBoolean("natural_spawner.breakable", false);
    }

    public boolean isExplosionProtected() {
        return spawnerConfig.getBoolean("spawner_properties.default.protect_from_explosions", true);
    }

    public void openSpawnerGui(Player player, PlacedSpawnerData data) {
        String rawTitle = spawnerConfig.getString(
                "spawner_properties.default.gui_title",
                "&8&lSMART SPAWNER &7- &e%type% &7(&a%stack%x&7)"
        );
        String title = ColorUtil.color(rawTitle
                .replace("%type%", data.mobType.name())
                .replace("%stack%", String.valueOf(data.stackSize)));

        Inventory inv = Bukkit.createInventory(null, 27, title);

        ItemStack info = new ItemStack(Material.SPAWNER);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.setDisplayName(ColorUtil.color("&e&l" + data.mobType.name() + " Spawner"));
            infoMeta.setLore(Arrays.asList(
                    ColorUtil.color("&7Stack Size: &a" + data.stackSize + "&7/&f" + getMaxStackSize()),
                    ColorUtil.color("&7Cycle Delay: &d12s"),
                    ColorUtil.color("&7Stored XP: &a" + data.storedXp)
            ));
            info.setItemMeta(infoMeta);
        }
        inv.setItem(11, info);

        ItemStack collectLoot = new ItemStack(Material.CHEST);
        ItemMeta lootMeta = collectLoot.getItemMeta();
        if (lootMeta != null) {
            lootMeta.setDisplayName(ColorUtil.color("&a&lCollect Stored Loot"));
            List<String> lore = new ArrayList<>();
            lore.add(ColorUtil.color("&7Click to claim all stored drops:"));
            for (Map.Entry<Material, Integer> entry : data.storedItems.entrySet()) {
                if (entry.getValue() > 0) {
                    lore.add(ColorUtil.color("&f" + entry.getKey().name() + ": &e" + entry.getValue()));
                }
            }
            if (lore.size() == 1) {
                lore.add(ColorUtil.color("&7No items stored yet."));
            }
            lootMeta.setLore(lore);
            collectLoot.setItemMeta(lootMeta);
        }
        inv.setItem(13, collectLoot);

        ItemStack collectXp = new ItemStack(Material.EXPERIENCE_BOTTLE);
        ItemMeta xpMeta = collectXp.getItemMeta();
        if (xpMeta != null) {
            xpMeta.setDisplayName(ColorUtil.color("&b&lCollect Stored XP"));
            xpMeta.setLore(Collections.singletonList(
                    ColorUtil.color("&7Available XP: &a" + data.storedXp)
            ));
            collectXp.setItemMeta(xpMeta);
        }
        inv.setItem(15, collectXp);

        player.openInventory(inv);
    }

    public void claimLoot(Player player, PlacedSpawnerData data) {
        if (data.storedItems.isEmpty()) {
            player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r") + "&7No loot stored yet!"));
            return;
        }
        int totalClaimed = 0;
        for (Map.Entry<Material, Integer> entry : new HashMap<>(data.storedItems).entrySet()) {
            Material mat = entry.getKey();
            int remaining = entry.getValue();
            while (remaining > 0) {
                int giveAmt = Math.min(remaining, mat.getMaxStackSize());
                ItemStack stack = new ItemStack(mat, giveAmt);
                HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
                remaining -= giveAmt;
                totalClaimed += giveAmt;
            }
            data.storedItems.remove(mat);
        }
        player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r") + "&aCollected &e" + totalClaimed + " &aitems from your spawner!"));
    }

    public void claimXp(Player player, PlacedSpawnerData data) {
        if (data.storedXp <= 0) {
            player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r") + "&7No XP stored yet!"));
            return;
        }
        int xp = data.storedXp;
        data.storedXp = 0;
        player.giveExp(xp);
        player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r") + "&aClaimed &b" + xp + " XP &afrom your spawner!"));
    }

    private void startLootTask() {
        if (lootTask != null) {
            lootTask.cancel();
        }
        lootTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSpawners, 20L, 20L);
    }

    private void tickSpawners() {
        int cycleSeconds = 12;
        int range = Math.max(1, spawnerConfig.getInt("spawner_properties.default.range", 32));
        int minMobs = Math.max(1, spawnerConfig.getInt("spawner_properties.default.min_mobs", 2));
        int maxMobs = Math.max(minMobs, spawnerConfig.getInt("spawner_properties.default.max_mobs", 4));
        int maxXp = Math.max(0, spawnerConfig.getInt("spawner_properties.default.max_stored_exp", 100000000));

        Set<String> toRemove = new HashSet<>();

        for (Map.Entry<String, PlacedSpawnerData> entry : spawnersByKey.entrySet()) {
            PlacedSpawnerData spawner = entry.getValue();
            if (spawner.location.getWorld() == null || spawner.location.getBlock().getType() != Material.SPAWNER) {
                toRemove.add(entry.getKey());
                continue;
            }

            if (!hasNearbyPlayer(spawner.location, range)) {
                continue;
            }

            spawner.cycleTicks++;
            if (spawner.cycleTicks >= cycleSeconds) {
                spawner.cycleTicks = 0;
                generateCycleLoot(spawner, minMobs, maxMobs, maxXp);
            }
        }

        for (String key : toRemove) {
            spawnersByKey.remove(key);
        }
    }

            private void generateCycleLoot(PlacedSpawnerData spawner, int minMobs, int maxMobs, int maxXp) {
        SpawnerMobConfig cfg = mobConfigs.get(spawner.mobType);
        if (cfg == null) return;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int mobsPerSpawner = rng.nextInt(minMobs, maxMobs + 1);
        int totalRolls = mobsPerSpawner * Math.max(1, spawner.stackSize);

        for (DropConfig drop : cfg.drops) {
            int totalAmt = 0;
            int minAmt = Math.min(drop.min, drop.max);
            int maxAmt = Math.max(drop.min, drop.max);
            for (int r = 0; r < totalRolls; r++) {
                if (rng.nextDouble() <= drop.chance) {
                    totalAmt += rng.nextInt(minAmt, maxAmt + 1);
                }
            }
            if (totalAmt > 0) {
                int current = spawner.storedItems.getOrDefault(drop.material, 0);
                spawner.storedItems.put(drop.material, current + totalAmt);
            }
        }

                if (cfg.xpPerCycle > 0) {
                                  
                        long addXp = (long) totalRolls * cfg.xpPerCycle;
                    
            spawner.storedXp = (int) Math.min(maxXp, (long) spawner.storedXp + addXp);
        }
    }

    private void syncBlockSpawnerType(Location loc, EntityType type) {
        if (loc == null || loc.getWorld() == null || type == null) return;
        if (loc.getBlock().getState() instanceof org.bukkit.block.CreatureSpawner cs) {
            cs.setSpawnedType(type);
            cs.update(true);
        }
    }

    private void spawnParticle(Location loc, String particleName, org.bukkit.Particle fallback) {
        if (loc == null || loc.getWorld() == null) return;
        org.bukkit.Particle p = fallback;
        if (particleName != null && !particleName.isBlank()) {
            try {
                p = org.bukkit.Particle.valueOf(particleName.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (p != null) {
            loc.getWorld().spawnParticle(p, loc.clone().add(0.5, 0.5, 0.5), 12, 0.35, 0.35, 0.35, 0.02);
        }
    }

    private boolean hasNearbyPlayer(Location loc, int range) {
        if (loc == null || loc.getWorld() == null) return false;
        double rangeSq = (double) range * range;
        for (Player p : loc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= rangeSq) {
                return true;
            }
        }
        return false;
    }

    private String toKey(Location loc) {
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }
            }
                    
