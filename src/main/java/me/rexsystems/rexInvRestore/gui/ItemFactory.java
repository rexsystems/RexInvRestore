package me.rexsystems.rexInvRestore.gui;

import me.rexsystems.rexInvRestore.config.ConfigManager;
import me.rexsystems.rexInvRestore.util.Placeholders;
import me.rexsystems.rexInvRestore.util.TextParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds menu items from config sections with material, name and lore.
 */
public final class ItemFactory {

    private final ConfigManager config;

    public ItemFactory(ConfigManager config) {
        this.config = config;
    }

    public Component title(String path, Placeholders placeholders) {
        return TextParser.parse(placeholders.fill(config.string(path, "")));
    }

    public int slot(String path, int fallback) {
        ConfigurationSection section = config.section(path);
        if (section == null) {
            return fallback;
        }
        return section.getInt("slot", fallback);
    }

    public ItemStack button(String path, Placeholders placeholders) {
        return button(path, null, placeholders);
    }

    public ItemStack button(String path, Material override, Placeholders placeholders) {
        ConfigurationSection section = config.section(path);
        if (section == null) {
            return named(new ItemStack(override == null ? Material.STONE : override), path, List.of(), placeholders);
        }
        Material material = override != null ? override : material(section.getString("material"), Material.STONE);
        return named(new ItemStack(material), section.getString("name", ""), section.getStringList("lore"), placeholders);
    }

    public ItemStack named(ItemStack stack, String name, List<String> lore, Placeholders placeholders) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        if (name != null && !name.isEmpty()) {
            meta.displayName(plain(TextParser.parse(placeholders.fill(name))));
        }
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            if (placeholders.hidesLine(line)) {
                continue;
            }
            lines.add(plain(TextParser.parse(placeholders.fill(line))));
        }
        meta.lore(lines.isEmpty() ? null : lines);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    /**
     * Adds lines under an item that came out of a backup, without changing the backup itself.
     */
    public ItemStack withExtraLore(ItemStack original, List<String> extra, Placeholders placeholders) {
        ItemStack display = original.clone();
        if (extra.isEmpty()) {
            return display;
        }
        ItemMeta meta = display.getItemMeta();
        if (meta == null) {
            return display;
        }
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        for (String line : extra) {
            if (line != null && !line.isBlank()) {
                lore.add(plain(TextParser.parse(placeholders.fill(line))));
            }
        }
        meta.lore(lore);
        display.setItemMeta(meta);
        return display;
    }

    public static Material material(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(name.trim());
        return material == null || !material.isItem() ? fallback : material;
    }

    private static Component plain(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
