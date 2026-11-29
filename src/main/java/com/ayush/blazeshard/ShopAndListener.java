package com.ayush.blazeshard;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ShopAndListener implements Listener {

    private final BlazeShard plugin;
    private final ShardsManager shardsManager;
    private final AfkZoneManager afkZoneManager;
    private final SmartSpawnerManager spawnerManager;
    private final CustomToolManager toolManager;

    private final Map<UUID, SmartSpawnerManager.PlacedSpawnerData> openSpawnerGuis = new HashMap<>();
    private final Set<UUID> activeBatchMining = new HashSet<>();

    public ShopAndListener(
            BlazeShard plugin,
            ShardsManager shardsManager,
            AfkZoneManager afkZoneManager,
            SmartSpawnerManager spawnerManager,
            CustomToolManager toolManager
    ) {
        this.plugin = plugin;
        this.shardsManager = shardsManager;
        this.afkZoneManager = afkZoneManager;
        this.spawnerManager = spawnerManager;
        this.toolManager = toolManager;
    }

    public void openShop(Player player) {
        String title = ColorUtil.color(plugin.getConfig().getString("shop.title", "&8&lAFK SHARDS SHOP &7- &5✦"));
        int rows = Math.max(3, Math.min(6, plugin.getConfig().getInt("shop.rows", 4)));
        Inventory inv = Bukkit.createInventory(null, rows * 9, title);

        Material fillerMat = Material.matchMaterial(plugin.getConfig().getString("shop.filler-material", "PURPLE_STAINED_GLASS_PANE"));
        if (fillerMat == null) fillerMat = Material.PURPLE_STAINED_GLASS_PANE;

        ItemStack filler = new ItemStack(fillerMat);
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.setDisplayName(" ");
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }

        for (SmartSpawnerManager.SpawnerMobConfig mobCfg : spawnerManager.getMobConfigs().values()) {
            if (mobCfg.shopSlot < 0 || mobCfg.shopSlot >= inv.getSize()) continue;
            ItemStack icon = new ItemStack(Material.SPAWNER);
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.color(mobCfg.displayName));
                meta.setLore(Arrays.asList(
                        ColorUtil.color("&7Type: &f" + mobCfg.type.name()),
                        ColorUtil.color("&7Cycle: &d12s &7| &7Max Stack: &a64"),
                        ColorUtil.color("&7Cost: &d" + shardsManager.formatNumber(mobCfg.cost) + " Shards"),
                        ColorUtil.color("&eClick to purchase!")
                ));
                icon.setItemMeta(meta);
            }
            inv.setItem(mobCfg.shopSlot, icon);
        }

        if (plugin.getConfig().getBoolean("weapons.amethyst-pickaxe.enabled", true)) {
            int slot = plugin.getConfig().getInt("weapons.amethyst-pickaxe.slot", 29);
            long price = plugin.getConfig().getLong("weapons.amethyst-pickaxe.price", 2500L);
            String name = plugin.getConfig().getString("weapons.amethyst-pickaxe.name", "&5&lAMETHYST DRILL NETHERITE PICKAXE");
            if (slot >= 0 && slot < inv.getSize()) {
                ItemStack pick = new ItemStack(Material.NETHERITE_PICKAXE);
                ItemMeta meta = pick.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(ColorUtil.color(name));
                    List<String> lore = new ArrayList<>();
                    for (String line : plugin.getConfig().getStringList("weapons.amethyst-pickaxe.lore")) {
                        lore.add(ColorUtil.color(line.replace("%time_left%", "30d 0h")));
                    }
                    lore.add(ColorUtil.color("&7Cost: &d" + shardsManager.formatNumber(price) + " Shards"));
                    lore.add(ColorUtil.color("&eClick to purchase!"));
                    meta.setLore(lore);
                    pick.setItemMeta(meta);
                }
                inv.setItem(slot, pick);
            }
        }

        if (plugin.getConfig().getBoolean("weapons.amethyst-axe.enabled", true)) {
            int slot = plugin.getConfig().getInt("weapons.amethyst-axe.slot", 33);
            long price = plugin.getConfig().getLong("weapons.amethyst-axe.price", 2000L);
            String name = plugin.getConfig().getString("weapons.amethyst-axe.name", "&5&lAMETHYST AXE");
            if (slot >= 0 && slot < inv.getSize()) {
                ItemStack axe = new ItemStack(Material.NETHERITE_AXE);
                ItemMeta meta = axe.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(ColorUtil.color(name));
                    List<String> lore = new ArrayList<>();
                    for (String line : plugin.getConfig().getStringList("weapons.amethyst-axe.lore")) {
                        lore.add(ColorUtil.color(line.replace("%time_left%", "30d 0h")));
                    }
                    lore.add(ColorUtil.color("&7Cost: &d" + shardsManager.formatNumber(price) + " Shards"));
                    lore.add(ColorUtil.color("&eClick to purchase!"));
                    meta.setLore(lore);
                    axe.setItemMeta(meta);
                }
                inv.setItem(slot, axe);
            }
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        SmartSpawnerManager.PlacedSpawnerData spawnerData = openSpawnerGuis.get(player.getUniqueId());
        if (spawnerData != null && event.getView().getTopInventory().equals(event.getInventory())) {
            event.setCancelled(true);
            if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
                return;
            }
            int rawSlot = event.getRawSlot();
            if (rawSlot == 13) {
                spawnerManager.claimLoot(player, spawnerData);
                spawnerManager.openSpawnerGui(player, spawnerData);
            } else if (rawSlot == 15) {
                spawnerManager.claimXp(player, spawnerData);
                spawnerManager.openSpawnerGui(player, spawnerData);
            }
            return;
        }

        String shopTitle = ColorUtil.color(plugin.getConfig().getString("shop.title", "&8&lAFK SHARDS SHOP &7- &5✦"));
        if (!event.getView().getTitle().equals(shopTitle)) return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        int slot = event.getRawSlot();
        int pickSlot = plugin.getConfig().getInt("weapons.amethyst-pickaxe.slot", 29);
        int axeSlot = plugin.getConfig().getInt("weapons.amethyst-axe.slot", 33);

        if (slot == pickSlot && plugin.getConfig().getBoolean("weapons.amethyst-pickaxe.enabled", true)) {
            long cost = plugin.getConfig().getLong("weapons.amethyst-pickaxe.price", 2500L);
            String display = plugin.getConfig().getString("weapons.amethyst-pickaxe.name", "&5&lAMETHYST DRILL NETHERITE PICKAXE");
            handlePurchase(player, cost, display, toolManager.createAmethystPickaxe(), true);
            return;
        }

        if (slot == axeSlot && plugin.getConfig().getBoolean("weapons.amethyst-axe.enabled", true)) {
            long cost = plugin.getConfig().getLong("weapons.amethyst-axe.price", 2000L);
            String display = plugin.getConfig().getString("weapons.amethyst-axe.name", "&5&lAMETHYST AXE");
            handlePurchase(player, cost, display, toolManager.createAmethystAxe(), true);
            return;
        }

        for (SmartSpawnerManager.SpawnerMobConfig mobCfg : spawnerManager.getMobConfigs().values()) {
            if (mobCfg.shopSlot == slot) {
                handlePurchase(player, mobCfg.cost, mobCfg.displayName, spawnerManager.createSpawnerItem(mobCfg.type, 1), false);
                return;
            }
        }
    }

    private void handlePurchase(Player player, long cost, String itemDisplayName, ItemStack rewardItem, boolean broadcast) {
        long balance = shardsManager.getShards(player.getUniqueId());
        String prefix = plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r");

        if (balance < cost) {
            String notEnough = plugin.getConfig().getString(
                    "messages.not-enough-shards",
                    "&cYou need &e%cost% Shards &cto buy this! (You have &d%shards%&c)"
            );
            player.sendMessage(ColorUtil.color(prefix + notEnough
                    .replace("%cost%", shardsManager.formatNumber(cost))
                    .replace("%shards%", shardsManager.formatNumber(balance))));
            return;
        }

        if (!shardsManager.removeShards(player.getUniqueId(), cost)) {
            return;
        }

        HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(rewardItem);
        for (ItemStack extra : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), extra);
        }

        String boughtMsg = plugin.getConfig().getString(
                "messages.purchased",
                "&aSuccessfully bought %item% &afor &d%cost% Shards&a!"
        );
        player.sendMessage(ColorUtil.color(prefix + boughtMsg
                .replace("%item%", itemDisplayName)
                .replace("%cost%", shardsManager.formatNumber(cost))));

        if (broadcast) {
            String bcast = plugin.getConfig().getString(
                    "shop.broadcast-special-buy",
                    "&5&l[BLAZESHARD] &d%player% &fhas just bought %item%&f!"
            );
            Bukkit.broadcastMessage(ColorUtil.color(bcast
                    .replace("%player%", player.getName())
                    .replace("%item%", itemDisplayName)));
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        openSpawnerGuis.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        for (ItemStack item : player.getInventory().getContents()) {
            toolManager.checkAndHandleExpiry(player, item);
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack hand = event.getItem();

        if (afkZoneManager.isWand(hand) && event.getClickedBlock() != null) {
            event.setCancelled(true);
            if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                afkZoneManager.setPos1(player, event.getClickedBlock().getLocation());
            } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                afkZoneManager.setPos2(player, event.getClickedBlock().getLocation());
            }
            return;
        }

        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Block clicked = event.getClickedBlock();
            if (clicked.getType() == Material.SPAWNER) {
                SmartSpawnerManager.PlacedSpawnerData data = spawnerManager.getPlacedSpawner(clicked.getLocation());
                if (data != null) {
                    EntityType incomingType = spawnerManager.getSpawnerTypeFromItem(hand);
                    if (incomingType != null && incomingType == data.mobType) {
                        int incomingStack = spawnerManager.getSpawnerStackFromItem(hand);
                        int toAdd = player.isSneaking() ? Math.max(1, hand.getAmount()) : 1;
                        if (spawnerManager.tryStackSpawner(data, incomingType, toAdd * incomingStack)) {
                            event.setCancelled(true);
                            int newAmt = hand.getAmount() - toAdd;
                            if (newAmt <= 0) {
                                player.getInventory().setItemInMainHand(null);
                            } else {
                                hand.setAmount(newAmt);
                            }
                            player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r")
                                    + "&aStacked spawner! Current stack: &d" + data.stackSize + "x"));
                            return;
                        }
                    }

                    if (!player.isSneaking()) {
                        event.setCancelled(true);
                        openSpawnerGuis.put(player.getUniqueId(), data);
                        spawnerManager.openSpawnerGui(player, data);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        EntityType spawnerType = spawnerManager.getSpawnerTypeFromItem(item);
        if (spawnerType != null) {
            int singleStack = spawnerManager.getSpawnerStackFromItem(item);
            int placeCount = event.getPlayer().isSneaking()
                    ? Math.min(spawnerManager.getMaxStackSize(), Math.max(1, item.getAmount()) * singleStack)
                    : singleStack;

            spawnerManager.registerPlacedSpawner(event.getBlockPlaced().getLocation(), spawnerType, placeCount);
            event.getPlayer().sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r")
                    + "&aPlaced &e" + spawnerType.name() + " Spawner &7(&a" + placeCount + "x&7)"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        ItemStack tool = player.getInventory().getItemInMainHand();

        if (toolManager.isCustomTool(tool)) {
            if (toolManager.checkAndHandleExpiry(player, tool)) {
                event.setCancelled(true);
                return;
            }
        }

        if (block.getType() == Material.SPAWNER) {
            SmartSpawnerManager.PlacedSpawnerData data = spawnerManager.getPlacedSpawner(block.getLocation());
            if (data == null) {
                if (spawnerManager.isNaturalSpawnerProtected() && !player.isOp()) {
                    event.setCancelled(true);
                    player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r")
                            + "&cNatural spawners are protected!"));
                }
                return;
            }

            if (!tool.containsEnchantment(Enchantment.SILK_TOUCH)) {
                event.setCancelled(true);
                player.sendMessage(ColorUtil.color(plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r")
                        + "&cYou need &dSilk Touch &cto break a SmartSpawner!"));
                return;
            }

            event.setCancelled(true);
            int removeCount = player.isSneaking() ? Math.min(data.stackSize, 64) : 1;
            ItemStack dropped = spawnerManager.createSpawnerItem(data.mobType, removeCount);

            if (removeCount >= data.stackSize) {
                spawnerManager.claimLoot(player, data);
                spawnerManager.claimXp(player, data);
                spawnerManager.removePlacedSpawner(block.getLocation());
                block.setType(Material.AIR);
            } else {
                data.stackSize -= removeCount;
            }

            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), dropped);
            return;
        }

        if (activeBatchMining.contains(player.getUniqueId())) {
            return;
        }

        String toolType = toolManager.getToolType(tool);
        if (toolType == null) return;

        if (toolManager.isPlayerInCombat(player)) {
            return;
        }

        activeBatchMining.add(player.getUniqueId());
        try {
            if ("AMETHYST_PICKAXE".equals(toolType)) {
                for (Block target : toolManager.get3x3Blocks(block)) {
                    target.breakNaturally(tool);
                }
            } else if ("AMETHYST_AXE".equals(toolType)) {
                for (Block target : toolManager.getConnectedTreeBlocks(block)) {
                    if (!target.equals(block)) {
                        target.breakNaturally(tool);
                    }
                }
            }
        } finally {
            activeBatchMining.remove(player.getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!spawnerManager.isExplosionProtected()) return;
        event.blockList().removeIf(b -> b.getType() == Material.SPAWNER && spawnerManager.getPlacedSpawner(b.getLocation()) != null);
    }
  }
  
