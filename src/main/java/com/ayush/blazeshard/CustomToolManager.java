package com.ayush.blazeshard;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class CustomToolManager {

    private final BlazeShard plugin;
    private final NamespacedKey toolTypeKey;
    private final NamespacedKey expireAtKey;

    public CustomToolManager(BlazeShard plugin) {
        this.plugin = plugin;
        this.toolTypeKey = new NamespacedKey(plugin, "custom_tool_type");
        this.expireAtKey = new NamespacedKey(plugin, "expire_at_millis");
    }

    public ItemStack createAmethystPickaxe() {
        int expireDays = Math.max(1, plugin.getConfig().getInt("weapons.expire-days", 30));
        long expireAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(expireDays);

        ItemStack item = new ItemStack(Material.NETHERITE_PICKAXE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String rawName = plugin.getConfig().getString(
                    "weapons.amethyst-pickaxe.name",
                    "&5&lAMETHYST DRILL NETHERITE PICKAXE"
            );
            meta.setDisplayName(ColorUtil.color(rawName));

            meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            meta.addEnchant(Enchantment.FORTUNE, 3, true);

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(toolTypeKey, PersistentDataType.STRING, "AMETHYST_PICKAXE");
            pdc.set(expireAtKey, PersistentDataType.LONG, expireAt);

            meta.setLore(buildLore("weapons.amethyst-pickaxe.lore", expireAt));
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createAmethystAxe() {
        int expireDays = Math.max(1, plugin.getConfig().getInt("weapons.expire-days", 30));
        long expireAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(expireDays);

        ItemStack item = new ItemStack(Material.NETHERITE_AXE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String rawName = plugin.getConfig().getString(
                    "weapons.amethyst-axe.name",
                    "&5&lAMETHYST AXE"
            );
            meta.setDisplayName(ColorUtil.color(rawName));

            meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            meta.addEnchant(Enchantment.SHARPNESS, 5, true);

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(toolTypeKey, PersistentDataType.STRING, "AMETHYST_AXE");
            pdc.set(expireAtKey, PersistentDataType.LONG, expireAt);

            meta.setLore(buildLore("weapons.amethyst-axe.lore", expireAt));
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> buildLore(String path, long expireAt) {
        List<String> rawLore = plugin.getConfig().getStringList(path);
        String remainingText = formatRemaining(expireAt - System.currentTimeMillis());
        List<String> formatted = new ArrayList<>();
        for (String line : rawLore) {
            formatted.add(ColorUtil.color(line.replace("%time_left%", remainingText)));
        }
        return formatted;
    }

    public String getToolType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(toolTypeKey, PersistentDataType.STRING);
    }

    public Long getExpireAt(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(expireAtKey, PersistentDataType.LONG);
    }

    public boolean isCustomTool(ItemStack item) {
        return getToolType(item) != null;
    }

    public boolean checkAndHandleExpiry(Player player, ItemStack item) {
        String type = getToolType(item);
        Long expireAt = getExpireAt(item);
        if (type == null || expireAt == null) return false;

        if (System.currentTimeMillis() >= expireAt) {
            String itemName = item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                    ? item.getItemMeta().getDisplayName()
                    : type;
            item.setAmount(0);
            String msg = plugin.getConfig().getString(
                    "messages.tool-expired",
                    "&cYour %item% &chas expired after 30 days and shattered!"
            );
            player.sendMessage(ColorUtil.color(msg.replace("%item%", itemName)));
            return true;
        }
        return false;
    }

    public boolean isPlayerInCombat(Player player) {
        Plugin pvpManager = Bukkit.getPluginManager().getPlugin("PvPManager");
        if (pvpManager == null || !pvpManager.isEnabled()) {
            return false;
        }
        try {
            Method getPlayerHandler = pvpManager.getClass().getMethod("getPlayerHandler");
            Object playerHandler = getPlayerHandler.invoke(pvpManager);
            if (playerHandler == null) return false;

            Method getPvpPlayer = playerHandler.getClass().getMethod("get", Player.class);
            Object pvpPlayer = getPvpPlayer.invoke(playerHandler, player);
            if (pvpPlayer == null) return false;

            Method isInCombat = pvpPlayer.getClass().getMethod("isInCombat");
            Object result = isInCombat.invoke(pvpPlayer);
            return result instanceof Boolean && (Boolean) result;
        } catch (Exception ignored) {
            return false;
        }
    }

    public List<Block> get3x3Blocks(Block center) {
        List<Block> blocks = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    Block target = center.getRelative(dx, dy, dz);
                    Material type = target.getType();
                    if (type == Material.AIR || type == Material.BEDROCK || type == Material.BARRIER || type == Material.SPAWNER) {
                        continue;
                    }
                                    if (type.getHardness() < 0) continue;
                    
                    blocks.add(target);
                }
            }
        }
        return blocks;
    }

    public List<Block> getConnectedTreeBlocks(Block start) {
        List<Block> result = new ArrayList<>();
        Set<Block> visited = new HashSet<>();
        Queue<Block> queue = new LinkedList<>();

        visited.add(start);
        queue.add(start);

        int maxBlocks = 250;
        while (!queue.isEmpty() && result.size() < maxBlocks) {
            Block current = queue.poll();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block next = current.getRelative(dx, dy, dz);
                        if (visited.contains(next)) continue;

                        Material mat = next.getType();
                        boolean isLog = Tag.LOGS.isTagged(mat);
                        boolean isLeaf = Tag.LEAVES.isTagged(mat);

                        if (isLog || isLeaf) {
                            visited.add(next);
                            result.add(next);
                            if (isLog) {
                                queue.add(next);
                            }
                        }
                    }
                }
            }
        }
        return result;
    }

    private String formatRemaining(long millis) {
        if (millis <= 0) return "Expired";
        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        return Math.max(1L, minutes) + "m";
    }
                                                               }
          
