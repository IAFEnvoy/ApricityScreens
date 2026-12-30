package com.iafenvoy.apricityscreens.registry.binding;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.function.Function;

/**
 * Reads client snapshots only. No menu actions, item components or network lookups.
 */
final class PlayerBindings {
    private PlayerBindings() {
    }

    static void register() {
        player("hotbar", p -> p.getInventory().getSelectedSlot());
        player("max_health", LocalPlayer::getMaxHealth);
        player("health_percent", p -> percent(p.getHealth(), p.getMaxHealth()));
        player("absorption", LocalPlayer::getAbsorptionAmount);
        player("saturation", p -> p.getFoodData().getSaturationLevel());
        player("hunger_percent", p -> percent(p.getFoodData().getFoodLevel(), 20));
        player("armor", LocalPlayer::getArmorValue);
        player("armor_percent", p -> percent(p.getArmorValue(), 20));
        player("experience", p -> p.totalExperience);
        player("experience_percent", p -> percent(p.experienceProgress, 1));
        player("oxygen", LocalPlayer::getAirSupply);
        player("max_oxygen", LocalPlayer::getMaxAirSupply);
        player("oxygen_percent", p -> percent(p.getAirSupply(), p.getMaxAirSupply()));
        player("x", p -> p.blockPosition().getX());
        player("y", p -> p.blockPosition().getY());
        player("z", p -> p.blockPosition().getZ());
        player("biome_name", p -> p.level().getBiome(p.blockPosition()).unwrapKey()
                .map(key -> ClientValues.translated("biome", key.identifier())).orElse(""));
        player("direction", p -> p.getDirection().getName());
        player("sprinting", LocalPlayer::isSprinting);
        player("sneaking", LocalPlayer::isShiftKeyDown);
        player("swimming", LocalPlayer::isSwimming);
        player("gliding", LocalPlayer::isFallFlying);
        player("using_item", LocalPlayer::isUsingItem);
        player("effect_count", p -> p.getActiveEffects().size());
        player("effects", p -> {
            JsonArray list = new JsonArray();
            p.getActiveEffects().stream().sorted(Comparator.reverseOrder())
                    .forEach(effect -> list.add(effectId(effect)));
            return list;
        });
    }

    private static int percent(float value, float max) {
        return max <= 0 ? 0 : Math.clamp((int) (value * 100 / max), 0, 100);
    }

    private static String effectId(MobEffectInstance effect) {
        return effect.getEffect().unwrapKey().map(k -> k.identifier().toString()).orElse("");
    }

    private static void player(String key, Function<LocalPlayer, Object> reader) {
        ScreenBindings.register(Identifier.parse("player:" + key), ScreenBindings.Refresh.TICK, screen -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return null;
            Object value = reader.apply(player);
            return switch (value) {
                case Number n -> new JsonPrimitive(n);
                case Boolean b -> new JsonPrimitive(b);
                case JsonElement json -> json;
                default -> new JsonPrimitive(value.toString());
            };
        });
    }

    static JsonElement lookup(Identifier key, Screen screen) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return null;
        String path = key.getPath();
        if (key.getNamespace().equals("effect")) {
            Identifier id = resource(path);
            if (id == null) return null;
            return new JsonPrimitive(player.getActiveEffects().stream().anyMatch(effect -> effect.getEffect().is(id)));
        }
        Inventory inventory = player.getInventory();
        if (key.getNamespace().equals("inventory")) {
            if (!path.equals("count") && !path.startsWith("count/")) return null;
            Identifier id = path.equals("count") ? null : resource(path.substring(6));
            if (id == null && !path.equals("count")) return null;
            int count = 0;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack item = inventory.getItem(i);
                if (!item.isEmpty() && (id == null || id.equals(BuiltInRegistries.ITEM.getKey(item.getItem()))))
                    count += item.getCount();
            }
            return new JsonPrimitive(count);
        }
        int separator = path.indexOf('/');
        if (separator < 1) return null;
        String slot = path.substring(0, separator);
        ItemStack stack;
        switch (slot) {
            case "hovered" -> {
                if (!(screen instanceof AbstractContainerScreen<?> container) || container.getHoveredSlot() == null)
                    return null;
                stack = container.getHoveredSlot().getItem();
            }
            case "carried" -> stack = player.containerMenu.getCarried();
            case "selected" -> stack = player.getMainHandItem();
            case "offhand" -> stack = player.getOffhandItem();
            default -> {
                int index;
                try {
                    index = Integer.parseInt(slot);
                } catch (NumberFormatException ignored) {
                    return null;
                }
                if (index < 0 || index >= inventory.getContainerSize()) return null;
                stack = inventory.getItem(index);
            }
        }
        return property(stack, path.substring(separator + 1));
    }

    private static JsonElement property(ItemStack stack, String field) {
        if (field.equals("present")) return new JsonPrimitive(!stack.isEmpty());
        if (field.equals("count")) return new JsonPrimitive(stack.getCount());
        if (stack.isEmpty()) return null;
        if (field.startsWith("tag/")) {
            Identifier tag = resource(field.substring(4));
            if (tag == null) return null;
            return new JsonPrimitive(stack.is(holder -> holder.is(TagKey.create(Registries.ITEM, tag))));
        }
        if (field.equals("name")) return new JsonPrimitive(stack.getHoverName().getString());
        if (field.equals("id")) return new JsonPrimitive(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (!stack.isDamageableItem()) return null;
        int max = stack.getMaxDamage();
        int damage = stack.getDamageValue();
        return switch (field) {
            case "max" -> new JsonPrimitive(max);
            case "damage" -> new JsonPrimitive(damage);
            case "remaining" -> new JsonPrimitive(max - damage);
            case "percent" -> new JsonPrimitive(percent(max - damage, max));
            default -> null;
        };
    }

    static JsonElement tag(String path) {
        int split = path.indexOf('/');
        int marker = path.indexOf("/in/", split + 1);
        if (split < 1 || marker <= split) return null;
        Identifier key = resource(path.substring(split + 1, marker));
        Identifier tag = resource(path.substring(marker + 4));
        if (key == null || tag == null) return null;
        return switch (path.substring(0, split)) {
            case "item" -> new JsonPrimitive(BuiltInRegistries.ITEM.get(key)
                    .map(holder -> holder.is(TagKey.create(Registries.ITEM, tag))).orElse(false));
            case "block" -> new JsonPrimitive(BuiltInRegistries.BLOCK.get(key)
                    .map(holder -> holder.is(TagKey.create(Registries.BLOCK, tag))).orElse(false));
            default -> null;
        };
    }

    private static Identifier resource(String value) {
        int slash = value.indexOf('/');
        if (slash < 1 || slash == value.length() - 1) return null;
        return Identifier.tryParse(value.substring(0, slash) + ":" + value.substring(slash + 1));
    }
}
