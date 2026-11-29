package com.ayush.blazeshard;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class CommandManager implements CommandExecutor, TabCompleter {

    private final BlazeShard plugin;
    private final ShardsManager shardsManager;
    private final AfkZoneManager afkZoneManager;
    private final SmartSpawnerManager spawnerManager;
    private final CustomToolManager toolManager;
    private final ShopAndListener shopAndListener;

    public CommandManager(
            BlazeShard plugin,
            ShardsManager shardsManager,
            AfkZoneManager afkZoneManager,
            SmartSpawnerManager spawnerManager,
            CustomToolManager toolManager,
            ShopAndListener shopAndListener
    ) {
        this.plugin = plugin;
        this.shardsManager = shardsManager;
        this.afkZoneManager = afkZoneManager;
        this.spawnerManager = spawnerManager;
        this.toolManager = toolManager;
        this.shopAndListener = shopAndListener;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        String prefix = plugin.getConfig().getString("prefix", "&5&l[BLAZESHARD] &r");

        if (cmd.equals("shards")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ColorUtil.color(prefix + "&cOnly players can check their shards like this!"));
                return true;
            }
            long amount = shardsManager.getShards(player.getUniqueId());
            player.sendMessage(ColorUtil.color(prefix + "&fYour Shards: &5" + shardsManager.formatNumber(amount) + " ✦"));
            return true;
        }

        if (cmd.equals("afkshop")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ColorUtil.color(prefix + "&cOnly players can open the AFK Shop!"));
                return true;
            }
            shopAndListener.openShop(player);
            return true;
        }

        if (cmd.equals("axafkzone") || cmd.equals("afkzone") || cmd.equals("axaz")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ColorUtil.color(prefix + "&cOnly players can use AFK Zone commands!"));
                return true;
            }
            if (!player.hasPermission("blazeshard.afkzone.admin") && !player.isOp()) {
                player.sendMessage(ColorUtil.color(prefix + plugin.getConfig().getString("messages.no-permission", "&cYou do not have permission to do that!")));
                return true;
            }
            if (args.length == 0) {
                player.sendMessage(ColorUtil.color(prefix + "&d/axafkzone wand &7- Get selection wand"));
                player.sendMessage(ColorUtil.color(prefix + "&d/axafkzone create <name> &7- Create AFK zone"));
                player.sendMessage(ColorUtil.color(prefix + "&d/axafkzone delete <name> &7- Delete AFK zone"));
                player.sendMessage(ColorUtil.color(prefix + "&d/axafkzone list &7- List AFK zones"));
                return true;
            }

            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "wand" -> {
                    player.getInventory().addItem(afkZoneManager.createWand());
                    player.sendMessage(ColorUtil.color(prefix + "&aGiven AFK Zone selection wand!"));
                }
                case "create" -> {
                    if (args.length < 2) {
                        player.sendMessage(ColorUtil.color(prefix + "&cUsage: /axafkzone create <name>"));
                        return true;
                    }
                    afkZoneManager.createZone(player, args[1]);
                }
                case "delete" -> {
                    if (args.length < 2) {
                        player.sendMessage(ColorUtil.color(prefix + "&cUsage: /axafkzone delete <name>"));
                        return true;
                    }
                    if (afkZoneManager.deleteZone(args[1])) {
                        player.sendMessage(ColorUtil.color(prefix + "&aDeleted AFK Zone &d" + args[1] + "&a!"));
                    } else {
                        player.sendMessage(ColorUtil.color(prefix + "&cAFK Zone not found: &f" + args[1]));
                    }
                }
                case "list" -> {
                    if (afkZoneManager.getZoneNames().isEmpty()) {
                        player.sendMessage(ColorUtil.color(prefix + "&7No AFK zones configured yet."));
                    } else {
                        player.sendMessage(ColorUtil.color(prefix + "&aAFK Zones: &d" + String.join(", ", afkZoneManager.getZoneNames())));
                    }
                }
                default -> player.sendMessage(ColorUtil.color(prefix + "&cUnknown subcommand. Use &f/axafkzone&c."));
            }
            return true;
        }

        if (cmd.equals("blazeshard")) {
            if (!sender.hasPermission("blazeshard.admin") && !sender.isOp()) {
                sender.sendMessage(ColorUtil.color(prefix + plugin.getConfig().getString("messages.no-permission", "&cYou do not have permission to do that!")));
                return true;
            }
            if (args.length == 0) {
                sender.sendMessage(ColorUtil.color(prefix + "&d/blazeshard reload"));
                sender.sendMessage(ColorUtil.color(prefix + "&d/blazeshard shards <give|set|take> <player> <amount>"));
                sender.sendMessage(ColorUtil.color(prefix + "&d/blazeshard spawner <player> <mobType> [stack]"));
                sender.sendMessage(ColorUtil.color(prefix + "&d/blazeshard tool <player> <pickaxe|axe>"));
                return true;
            }

            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("reload")) {
                plugin.reloadAllConfigs();
                sender.sendMessage(ColorUtil.color(prefix + plugin.getConfig().getString("messages.reloaded", "&aAll BLAZESHARD configs reloaded!")));
                return true;
            }

            if (sub.equals("shards")) {
                if (args.length < 4) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cUsage: /blazeshard shards <give|set|take> <player> <amount>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cPlayer not found: &f" + args[2]));
                    return true;
                }
                long amount;
                try {
                    amount = Long.parseLong(args[3]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cInvalid number: &f" + args[3]));
                    return true;
                }

                String action = args[1].toLowerCase(Locale.ROOT);
                switch (action) {
                    case "give" -> {
                        shardsManager.addShards(target.getUniqueId(), amount);
                        sender.sendMessage(ColorUtil.color(prefix + "&aGave &d" + shardsManager.formatNumber(amount) + " Shards &ato &f" + target.getName()));
                    }
                    case "set" -> {
                        shardsManager.setShards(target.getUniqueId(), amount);
                        sender.sendMessage(ColorUtil.color(prefix + "&aSet &f" + target.getName() + "&a's shards to &d" + shardsManager.formatNumber(amount)));
                    }
                    case "take" -> {
                        shardsManager.removeShards(target.getUniqueId(), amount);
                        sender.sendMessage(ColorUtil.color(prefix + "&aTook &d" + shardsManager.formatNumber(amount) + " Shards &afrom &f" + target.getName()));
                    }
                    default -> sender.sendMessage(ColorUtil.color(prefix + "&cUse give, set, or take."));
                }
                return true;
            }

            if (sub.equals("spawner")) {
                if (args.length < 3) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cUsage: /blazeshard spawner <player> <mobType> [stack]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cPlayer not found: &f" + args[1]));
                    return true;
                }
                EntityType mobType;
                try {
                    mobType = EntityType.valueOf(args[2].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cInvalid mob type: &f" + args[2]));
                    return true;
                }
                int stack = 1;
                if (args.length >= 4) {
                    try {
                        stack = Integer.parseInt(args[3]);
                    } catch (NumberFormatException ignored) {
                    }
                }
                ItemStack spawnerItem = spawnerManager.createSpawnerItem(mobType, stack);
                target.getInventory().addItem(spawnerItem);
                sender.sendMessage(ColorUtil.color(prefix + "&aGave &e" + mobType.name() + " Spawner &7(&a" + stack + "x&7) &ato &f" + target.getName()));
                return true;
            }

            if (sub.equals("tool")) {
                if (args.length < 3) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cUsage: /blazeshard tool <player> <pickaxe|axe>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cPlayer not found: &f" + args[1]));
                    return true;
                }
                String kind = args[2].toLowerCase(Locale.ROOT);
                if (kind.equals("pickaxe")) {
                    target.getInventory().addItem(toolManager.createAmethystPickaxe());
                    sender.sendMessage(ColorUtil.color(prefix + "&aGave Amethyst Drill Netherite Pickaxe to &f" + target.getName()));
                } else if (kind.equals("axe")) {
                    target.getInventory().addItem(toolManager.createAmethystAxe());
                    sender.sendMessage(ColorUtil.color(prefix + "&aGave Amethyst Axe to &f" + target.getName()));
                } else {
                    sender.sendMessage(ColorUtil.color(prefix + "&cUse pickaxe or axe."));
                }
                return true;
            }
        }

        return false;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("axafkzone") || cmd.equals("afkzone") || cmd.equals("axaz")) {
            if (args.length == 1) {
                return Arrays.asList("wand", "create", "delete", "list");
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("delete")) {
                return new ArrayList<>(afkZoneManager.getZoneNames());
            }
        } else if (cmd.equals("blazeshard")) {
            if (args.length == 1) {
                return Arrays.asList("reload", "shards", "spawner", "tool");
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("shards")) {
                return Arrays.asList("give", "set", "take");
            }
            if (args.length == 2 && (args[0].equalsIgnoreCase("spawner") || args[0].equalsIgnoreCase("tool"))) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    names.add(p.getName());
                }
                return names;
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("shards")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    names.add(p.getName());
                }
                return names;
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("tool")) {
                return Arrays.asList("pickaxe", "axe");
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("spawner")) {
                List<String> mobs = new ArrayList<>();
                for (EntityType type : spawnerManager.getMobConfigs().keySet()) {
                    mobs.add(type.name());
                }
                return mobs;
            }
        }
        return Collections.emptyList();
    }
          }
          
