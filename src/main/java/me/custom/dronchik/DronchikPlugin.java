package me.custom.dronchik;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Set;

public class DronchikPlugin extends JavaPlugin implements Listener {

    private NamespacedKey customWeaponKey;

    private static final Set<Enchantment> EXTRA_ENCHANTS = Set.of(
            Enchantment.SHARPNESS,
            Enchantment.LUNGE,
            Enchantment.KNOCKBACK,
            Enchantment.LOOTING,
            Enchantment.SWEEPING_EDGE
    );

    @Override
    public void onEnable() {
        customWeaponKey = new NamespacedKey(this, "dronchik_mace");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!command.getName().equalsIgnoreCase("dronchik")) return false;

        Player target;
        if (args.length > 0) {
            target = Bukkit.getPlayer(args[0]);
            if (target == null) {
                sender.sendMessage(Component.text("Игрок не найден!", NamedTextColor.RED));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(Component.text("Укажите ник: /dronchik <ник>", NamedTextColor.RED));
            return true;
        }

        target.getInventory().addItem(createDronchikMace());
        target.sendMessage(Component.text("Вы получили Копьё-Булаву!", NamedTextColor.GREEN));
        return true;
    }

    public ItemStack createDronchikMace() {
        ItemStack item = new ItemStack(Material.MACE);
        item.setData(DataComponentTypes.ITEM_MODEL, Key.key("minecraft", "netherite_spear"));

        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Копьё-Булава", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));

        meta.getPersistentDataContainer().set(customWeaponKey, PersistentDataType.BYTE, (byte) 1);

        NamespacedKey reachKey = new NamespacedKey(this, "spear_reach");
        AttributeModifier reachModifier = new AttributeModifier(
                reachKey,
                1.5,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.MAINHAND
        );
        meta.addAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE, reachModifier);

        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onAnvilPrepare(PrepareAnvilEvent event) {
        ItemStack first = event.getInventory().getFirstItem();
        ItemStack second = event.getInventory().getSecondItem();

        if (first == null || second == null || second.getType() != Material.ENCHANTED_BOOK) return;
        if (!first.hasItemMeta() || !first.getItemMeta().getPersistentDataContainer().has(customWeaponKey)) return;

        if (second.getItemMeta() instanceof EnchantmentStorageMeta bookMeta) {
            ItemStack result = event.getResult() != null ? event.getResult().clone() : first.clone();
            boolean modified = false;

            for (Map.Entry<Enchantment, Integer> entry : bookMeta.getStoredEnchants().entrySet()) {
                Enchantment ench = entry.getKey();
                int level = entry.getValue();

                if (EXTRA_ENCHANTS.contains(ench) || ench.canEnchantItem(first)) {
                    int currentLevel = result.getEnchantmentLevel(ench);
                    int finalLevel = (currentLevel == level && level < ench.getMaxLevel()) ? level + 1 : Math.max(currentLevel, level);
                    result.addUnsafeEnchantment(ench, finalLevel);
                    modified = true;
                }
            }

            if (modified) {
                event.setResult(result);
                if (event.getView().getRepairCost() <= 0) {
                    event.getView().setRepairCost(5);
                }
            }
        }
    }
}
