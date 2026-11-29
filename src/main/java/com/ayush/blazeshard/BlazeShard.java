package com.ayush.blazeshard;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class BlazeShard extends JavaPlugin {

    private ShardsManager shardsManager;
    private AfkZoneManager afkZoneManager;
    private SmartSpawnerManager spawnerManager;
    private CustomToolManager toolManager;
    private ShopAndListener shopAndListener;
    private CommandManager commandManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("axafkzone.yml");
        saveResourceIfMissing("smartspawners.yml");

        this.shardsManager = new ShardsManager(this);
        this.afkZoneManager = new AfkZoneManager(this, shardsManager);
        this.spawnerManager = new SmartSpawnerManager(this);
        this.toolManager = new CustomToolManager(this);
        this.shopAndListener = new ShopAndListener(this, shardsManager, afkZoneManager, spawnerManager, toolManager);
        this.commandManager = new CommandManager(this, shardsManager, afkZoneManager, spawnerManager, toolManager, shopAndListener);

        getServer().getPluginManager().registerEvents(shopAndListener, this);

        registerCommand("shards", commandManager);
        registerCommand("afkshop", commandManager);
        registerCommand("axafkzone", commandManager);
        registerCommand("blazeshard", commandManager);

        BlazeShardPlaceholder placeholder = new BlazeShardPlaceholder(this, shardsManager, afkZoneManager);
        if (placeholder.registerIfPresent()) {
            getLogger().info("Hooked into PlaceholderAPI (%blazeshard_shards% ready for TAB scoreboard)!");
        }

        getLogger().info("BLAZESHARD enabled successfully!");
    }

    @Override
    public void onDisable() {
        if (afkZoneManager != null) {
            afkZoneManager.cleanup();
        }
        if (spawnerManager != null) {
                            spawnerManager.loadConfigAndData();
            
        }
        if (shardsManager != null) {
            shardsManager.saveAll();
        }
        getLogger().info("BLAZESHARD disabled cleanly.");
    }

    public void reloadAllConfigs() {
        reloadConfig();
        if (afkZoneManager != null) {
            afkZoneManager.loadConfigAndZones();
        }
        if (spawnerManager != null) {
            spawnerManager.loadConfigAndData();
        }
        if (shardsManager != null) {
            shardsManager.loadAll();
        }
    }

    private void saveResourceIfMissing(String resourcePath) {
        if (!new java.io.File(getDataFolder(), resourcePath).exists()) {
            saveResource(resourcePath, false);
        }
    }

    private void registerCommand(String name, CommandManager executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }
              }
            
