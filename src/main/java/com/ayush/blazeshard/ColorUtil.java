package com.ayush.blazeshard;

import net.md_5.bungee.api.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern GRADIENT_PATTERN = Pattern.compile("<gradient:(#[0-9a-fA-F]{6}):(#[0-9a-fA-F]{6})>(.*?)</gradient>", Pattern.DOTALL);

    public static String color(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        Matcher gradientMatcher = GRADIENT_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (gradientMatcher.find()) {
            String startHex = gradientMatcher.group(1);
            String endHex = gradientMatcher.group(2);
            String content = gradientMatcher.group(3);
            gradientMatcher.appendReplacement(sb, Matcher.quoteReplacement(applyGradient(content, startHex, endHex)));
        }
        gradientMatcher.appendTail(sb);
        String processed = sb.toString();

        processed = processed.replaceAll("<b>", "&l").replaceAll("</b>", "");

        Matcher hexMatcher = HEX_PATTERN.matcher(processed);
        StringBuffer hexSb = new StringBuffer();
        while (hexMatcher.find()) {
            String hex = hexMatcher.group();
            hexMatcher.appendReplacement(hexSb, Matcher.quoteReplacement(ChatColor.of(hex).toString()));
        }
        hexMatcher.appendTail(hexSb);

        return ChatColor.translateAlternateColorCodes('&', hexSb.toString());
    }

    private static String applyGradient(String text, String startHex, String endHex) {
        if (text.isEmpty()) return "";
        int r1 = Integer.parseInt(startHex.substring(1, 3), 16);
        int g1 = Integer.parseInt(startHex.substring(3, 5), 16);
        int b1 = Integer.parseInt(startHex.substring(5, 7), 16);

        int r2 = Integer.parseInt(endHex.substring(1, 3), 16);
        int g2 = Integer.parseInt(endHex.substring(3, 5), 16);
        int b2 = Integer.parseInt(endHex.substring(5, 7), 16);

        int len = text.length();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < len; i++) {
            float ratio = (len == 1) ? 0f : (float) i / (float) (len - 1);
            int r = Math.round(r1 + (r2 - r1) * ratio);
            int g = Math.round(g1 + (g2 - g1) * ratio);
            int b = Math.round(b1 + (b2 - b1) * ratio);
            String hex = String.format("#%02x%02x%02x", r, g, b);
            out.append(ChatColor.of(hex)).append(text.charAt(i));
        }
        return out.toString();
    }
                                        }
                               
