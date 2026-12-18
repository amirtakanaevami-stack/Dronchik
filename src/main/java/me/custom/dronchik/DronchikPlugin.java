package me.custom.dronchik;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.KineticWeapon;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DronchikPlugin extends JavaPlugin implements Listener {

    private NamespacedKey customWeaponKey;
    private NamespacedKey speedBonusKey;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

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
        speedBonusKey = new NamespacedKey(this, "spear_no_slow");
        getServer().getPluginManager().registerEvents(this, this);

        // Мгновенно убираем замедление при зажатии ПКМ и сразу возвращаем норму при отпускании
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                AttributeInstance speedAttr = player.getAttribute(Attribute.MOVEMENT_SPEED);
                if (speedAttr == null) continue;

                boolean holdingSpearRmb = player.isHandRaised() && isDronchikMace(player.getInventory().getItemInMainHand());

                if (holdingSpearRmb) {
                    if (speedAttr.getModifier(speedBonusKey) == null) {
                        // Компенсируем замедление от зажатия ПКМ (+250% к базовой скорости во время замедления)
                        speedAttr.addTransientModifier(new AttributeModifier(
                                speedBonusKey,
                                2.5,
                                AttributeModifier.Operation.MULTIPLY_SCALAR_1
                        ));
                    }
                } else {
                    if (speedAttr.getModifier(speedBonusKey) != null) {
                        speedAttr.removeModifier(speedBonusKey);
                    }
                }
            }
        }, 1L, 1L);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!command.getName().equalsIgnoreCase("dronchik")) return false;
        if (!(sender instanceof Player player)) return true;

        player.getInventory().addItem(createDronchikMace());
        player.sendMessage(Component.text("Вы получили Золотое Копьё-Булаву!", NamedTextColor.GOLD));
        return true;
    }

    public ItemStack createDronchikMace() {
        ItemStack item = new ItemStack(Material.MACE);
        ItemStack vanillaSpear = new ItemStack(Material.GOLDEN_SPEAR);

        item.setData(DataComponentTypes.ITEM_MODEL, Key.key("minecraft", "golden_spear"));

        KineticWeapon kinetic = vanillaSpear.getData(DataComponentTypes.KINETIC_WEAPON);
        if (kinetic != null) {
            item.setData(DataComponentTypes.KINETIC_WEAPON, kinetic);
        }

        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Копьё-Булава", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(customWeaponKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);

        ItemAttributeModifiers.Builder attrBuilder = ItemAttributeModifiers.itemAttributes();
        attrBuilder.addModifier(
                Attribute.ATTACK_DAMAGE,
                new AttributeModifier(NamespacedKey.minecraft("base_attack_damage"), 5.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
        );
        attrBuilder.addModifier(
                Attribute.ATTACK_SPEED,
                new AttributeModifier(NamespacedKey.minecraft("base_attack_speed"), -3.4, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
        );
        attrBuilder.addModifier(
                Attribute.ENTITY_INTERACTION_RANGE,
                new AttributeModifier(new NamespacedKey(this, "spear_reach"), 1.5, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
        );

        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, attrBuilder.build());
        return item;
    }

    private boolean isDronchikMace(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(customWeaponKey);
    }

    private void triggerDash(Player player, ItemStack item) {
        int lungeLevel = item.getEnchantmentLevel(Enchantment.LUNGE);
        if (lungeLevel <= 0) return;

        long now = System.currentTimeMillis();
        long lastUse = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now - lastUse < 2000) return;

        cooldowns.put(player.getUniqueId(), now);

        double power = 0.8 + (lungeLevel * 0.35);

        Vector direction = player.getLocation().getDirection().normalize();
        Vector velocity = direction.multiply(power);
        velocity.setY(Math.max(velocity.getY(), 0.35));

        player.setVelocity(velocity);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1.0f, 1.2f);
    }

    @EventHandler
    public void onShiftLeftClickBlockOrAir(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        if (!player.isSneaking()) return;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (!isDronchikMace(mainHand)) return;

        triggerDash(player, mainHand);
    }

    @EventHandler
    public void onShiftLeftClickEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (!player.isSneaking()) return;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (!isDronchikMace(mainHand)) return;

        triggerDash(player, mainHand);
    }

    @EventHandler
    public void onAnvilPrepare(PrepareAnvilEvent event) {
        ItemStack first = event.getInventory().getFirstItem();
        ItemStack second = event.getInventory().getSecondItem();

        if (first == null || second == null || second.getType() != Material.ENCHANTED_BOOK) return;
        if (!isDronchikMace(first)) return;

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
