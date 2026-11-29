package com.ayush.blazeshard;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;

public class BlazeShardPlaceholder {

    private final BlazeShard plugin;
    private final ShardsManager shardsManager;
    private final AfkZoneManager afkZoneManager;

    public BlazeShardPlaceholder(BlazeShard plugin, ShardsManager shardsManager, AfkZoneManager afkZoneManager) {
        this.plugin = plugin;
        this.shardsManager = shardsManager;
        this.afkZoneManager = afkZoneManager;
    }

    public String resolve(OfflinePlayer offlinePlayer, String params) {
        if (offlinePlayer == null || params == null) return "";
        String key = params.toLowerCase(Locale.ROOT);

        if (key.equals("shards")) {
            return shardsManager.formatNumber(shardsManager.getShards(offlinePlayer.getUniqueId()));
        }
        if (key.equals("shards_raw")) {
            return String.valueOf(shardsManager.getShards(offlinePlayer.getUniqueId()));
        }

        Player online = offlinePlayer.getPlayer();
        if (online == null) {
            return switch (key) {
                case "afk_status" -> ColorUtil.color(plugin.getConfig().getString("placeholders.afk-inactive", "&7Not AFK"));
                case "afk_timer" -> "0s";
                case "afk_zone" -> ColorUtil.color(plugin.getConfig().getString("placeholders.no-zone", "&7None"));
                default -> null;
            };
        }

        return switch (key) {
            case "afk_status" -> {
                if (afkZoneManager.isInAfkZone(online)) {
                    String raw = plugin.getConfig().getString("placeholders.afk-active", "&a&lAFK &7(&d%seconds%s&7)");
                    yield ColorUtil.color(raw.replace("%seconds%", String.valueOf(afkZoneManager.getSecondsRemaining(online))));
                }
                yield ColorUtil.color(plugin.getConfig().getString("placeholders.afk-inactive", "&7Not AFK"));
            }
            case "afk_timer" -> afkZoneManager.getFormattedTimer(online);
            case "afk_seconds" -> String.valueOf(afkZoneManager.getSecondsRemaining(online));
            case "afk_zone" -> {
                String zone = afkZoneManager.getCurrentZone(online);
                yield zone != null ? zone : ColorUtil.color(plugin.getConfig().getString("placeholders.no-zone", "&7None"));
            }
            default -> null;
        };
    }

    public boolean registerIfPresent() {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return false;
        }
        try {
            Class<?> expansionClass = Class.forName("me.clip.placeholderapi.expansion.PlaceholderExpansion");
            Class<?>[] interfaces = new Class<?>[]{expansionClass};

            InvocationHandler handler = (proxy, method, args) -> {
                String name = method.getName();
                if (name.equals("getIdentifier")) {
                    return "blazeshard";
                }
                if (name.equals("getAuthor")) {
                    return "Ayush";
                }
                if (name.equals("getVersion")) {
                    return plugin.getDescription().getVersion();
                }
                if (name.equals("persist")) {
                    return true;
                }
                if (name.equals("canRegister")) {
                    return true;
                }
                if (name.equals("onPlaceholderRequest") && args != null && args.length == 2) {
                    OfflinePlayer p = (OfflinePlayer) args[0];
                    String params = (String) args[1];
                    return resolve(p, params);
                }
                if (method.getReturnType() == boolean.class) {
                    return false;
                }
                return null;
            };

            Object expansionInstance = Proxy.newProxyInstance(
                    expansionClass.getClassLoader(),
                    interfaces,
                    handler
            );
            Method registerMethod = expansionClass.getMethod("register");
            Object result = registerMethod.invoke(expansionInstance);
            return result instanceof Boolean && (Boolean) result;
        } catch (Exception e) {
            plugin.getLogger().warning("Could not hook PlaceholderAPI automatically: " + e.getMessage());
            return false;
        }
    }
            }
                                          
