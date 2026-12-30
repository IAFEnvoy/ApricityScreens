package com.iafenvoy.apricityscreens.registry.binding;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.iafenvoy.apricityscreens.api.LoadingProgress;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class ClientValues {
    private static final Map<String, JsonObject> MODS = new HashMap<>();
    private static JsonArray modList;

    private ClientValues() {
    }

    public static void register() {
        registerCalendar();
        PlayerBindings.register();
        live("game:fullscreen", () -> client().getWindow().isFullscreen());
        live("game:focused", () -> client().isWindowActive());
        constant("game:pack_ids", () -> {
            JsonArray packs = new JsonArray();
            client().getResourcePackRepository().getSelectedIds().forEach(packs::add);
            return packs;
        });
        second("memory:used", () -> usedMemory() / 1_048_576);
        second("memory:max", () -> Runtime.getRuntime().maxMemory() / 1_048_576);
        second("memory:percent", () -> 100L * usedMemory() / Runtime.getRuntime().maxMemory());
        ScreenBindings.register(Identifier.parse("screen:loading"), ScreenBindings.Refresh.TICK, screen -> {
            if (!(screen instanceof LevelLoadingScreen loading)) return null;
            LoadingProgress.Level level = LoadingProgress.level(loading);
            return level.hasProgress() ? new JsonPrimitive((int) (100 * level.serverProgress())) : null;
        });
        live("world:hardcore", () -> client().level != null && client().level.getLevelData().isHardcore());
        live("world:difficulty", () -> client().level == null ? "" : client().level.getDifficulty().getSerializedName());
        live("world:raining", () -> client().level != null && client().level.isRaining());
        live("world:thundering", () -> client().level != null && client().level.isThundering());
        live("world:clear", () -> client().level != null && !client().level.isRaining() && !client().level.isThundering());
        live("world:snowing", () -> client().level != null && client().player != null &&
                client().level.precipitationAt(client().player.blockPosition()) == Biome.Precipitation.SNOW);
        live("world:dimension_name", () -> client().level == null ? "" :
                translated("dimension", client().level.dimension().identifier()));
        live("world:daytime", () -> client().level == null ? "" : client().level.getDefaultClockTime());
        live("world:hour", () -> clock("hour"));
        live("world:hour12", () -> clock("hour12"));
        live("world:minute", () -> clock("minute"));
        constant("game:version", () -> SharedConstants.getCurrentVersion().name());
        constant("game:loader", () -> "NeoForge");
        constant("game:loader_version", () -> mod("neoforge").get("version").getAsString());
        constant("game:mods", () -> ModList.get().size());
        ScreenBindings.register(Identifier.parse("game:mod_list"), ScreenBindings.Refresh.PAGE, screen -> mods());
        ScreenBindings.register(Identifier.parse("game:packs"), ScreenBindings.Refresh.PAGE, screen ->
                new JsonPrimitive(String.join(", ", client().getResourcePackRepository().getSelectedIds())));
        ScreenBindings.register(Identifier.parse("game:fps"), ScreenBindings.Refresh.SECOND, screen -> new JsonPrimitive(client().getFps()));
        constant("game:language", () -> client().getLanguageManager().getSelected());
        live("game:scale", () -> client().getWindow().getGuiScale());
        live("game:width", () -> client().getWindow().getWidth());
        live("game:height", () -> client().getWindow().getHeight());
        live("game:paused", () -> client().isPaused());
        live("world:exists", () -> client().level != null);
        live("world:singleplayer", () -> client().level != null && client().isSingleplayer());
        live("world:multiplayer", () -> client().level != null && !client().isSingleplayer());
        live("world:server", () -> client().getCurrentServer() != null);
        live("world:dimension", () -> client().level == null ? "" : client().level.dimension().identifier().toString());
        live("world:time", () -> client().level == null ? "" : client().level.getOverworldClockTime());
        live("player:exists", () -> client().player != null);
        live("player:name", () -> client().player == null ? client().getUser().getName() : client().player.getName().getString());
        live("player:avatar", () -> client().player == null ? "" : client().player.getSkin().body().texturePath().toString());
        live("player:mode", () -> client().gameMode == null ? "" : client().gameMode.getPlayerMode().getName());
        live("player:level", () -> client().player == null ? "" : client().player.experienceLevel);
        live("player:hunger", () -> client().player == null ? "" : client().player.getFoodData().getFoodLevel());
        live("player:health", () -> client().player == null ? "" : client().player.getHealth());
        live("player:position", () -> client().player == null ? "" : client().player.blockPosition().toShortString());
        live("player:biome", () -> client().player == null || client().level == null ? "" :
                client().level.getBiome(client().player.blockPosition()).unwrapKey().map(key -> key.identifier().toString()).orElse(""));
        ScreenBindings.text(Identifier.parse("screen:current"), screen -> screen == null ? "" : screen.getClass().getName());
        ScreenBindings.text(Identifier.parse("screen:width"), screen -> Integer.toString(screen.width));
        ScreenBindings.text(Identifier.parse("screen:height"), screen -> Integer.toString(screen.height));
    }

    private static void registerCalendar() {
        second("clock:unix_ms", System::currentTimeMillis);
        second("clock:year", () -> LocalDateTime.now().getYear());
        second("clock:month", () -> padded(LocalDateTime.now().getMonthValue()));
        second("clock:day", () -> padded(LocalDateTime.now().getDayOfMonth()));
        second("clock:hour", () -> padded(LocalDateTime.now().getHour()));
        second("clock:hour12", () -> padded((LocalDateTime.now().getHour() + 11) % 12 + 1));
        second("clock:minute", () -> padded(LocalDateTime.now().getMinute()));
        second("clock:second", () -> padded(LocalDateTime.now().getSecond()));
    }

    private static String padded(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    private static long usedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static String clock(String field) {
        if (client().level == null) return "";
        int time = Math.floorMod(client().level.getDefaultClockTime(), 24000);
        int hour = (time / 1000 + 6) % 24;
        return padded(switch (field) {
            case "hour12" -> (hour + 11) % 12 + 1;
            case "minute" -> time % 1000 * 60 / 1000;
            default -> hour;
        });
    }

    static String translated(String family, Identifier id) {
        String key = family + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
        return I18n.exists(key) ? I18n.get(key) : id.toString();
    }

    private static Minecraft client() {
        return Minecraft.getInstance();
    }

    private static JsonElement primitive(Object value) {
        return switch (value) {
            case JsonElement data -> data;
            case Number number -> new JsonPrimitive(number);
            case Boolean flag -> new JsonPrimitive(flag);
            default -> new JsonPrimitive(value.toString());
        };
    }

    private static void constant(String id, Supplier<Object> supplier) {
        ScreenBindings.register(Identifier.parse(id), ScreenBindings.Refresh.PAGE, screen -> primitive(supplier.get()));
    }

    private static void live(String id, Supplier<Object> supplier) {
        ScreenBindings.register(Identifier.parse(id), ScreenBindings.Refresh.TICK, screen -> primitive(supplier.get()));
    }

    private static void second(String id, Supplier<Object> supplier) {
        ScreenBindings.register(Identifier.parse(id), ScreenBindings.Refresh.SECOND, screen -> primitive(supplier.get()));
    }

    public static ScreenBindings.Refresh refresh(Identifier key) {
        return switch (key.getNamespace()) {
            case "inventory", "effect", "slot", "tag" -> ScreenBindings.Refresh.TICK;
            case "keybind" -> ScreenBindings.Refresh.SECOND;
            default -> ScreenBindings.Refresh.PAGE;
        };
    }

    public static JsonElement lookup(Identifier key, Screen screen) {
        switch (key.getNamespace()) {
            case "keybind" -> {
                for (KeyMapping mapping : client().options.keyMappings)
                    if (mapping.getName().equals(key.getPath()))
                        return new JsonPrimitive(mapping.getTranslatedKeyMessage().getString());
                return null;
            }
            case "local" -> {
                String name = key.getPath();
                return I18n.exists(name) ? new JsonPrimitive(I18n.get(name)) : null;
            }
            case "tag" -> {
                return PlayerBindings.tag(key.getPath());
            }
            case "inventory", "effect", "slot" -> {
                return PlayerBindings.lookup(key, screen);
            }
        }
        if (!key.getNamespace().equals("mod")) return null;
        String[] parts = key.getPath().split("/", 2);
        if (parts.length != 2) return null;
        if (parts[0].equals("loaded")) return new JsonPrimitive(ModList.get().isLoaded(parts[1]));
        return mod(parts[1]).get(parts[0]);
    }

    private static JsonArray mods() {
        if (modList == null) {
            modList = new JsonArray();
            for (IModInfo info : ModList.get().getMods()) modList.add(mod(info.getModId()));
        }
        return modList;
    }

    private static JsonObject mod(String id) {
        JsonObject cached = MODS.get(id);
        if (cached != null) return cached;
        JsonObject result = new JsonObject();
        ModList.get().getModContainerById(id).ifPresent(container -> {
            IModInfo info = container.getModInfo();
            result.addProperty("id", id);
            result.addProperty("name", info.getDisplayName());
            result.addProperty("version", info.getVersion().toString());
            result.addProperty("description", info.getDescription());
            result.addProperty("authors", info.getConfig().getConfigElement("authors").map(Object::toString).orElse(""));
            result.addProperty("homepage", info.getModURL().map(Object::toString).orElse(""));
            result.addProperty("icon", info.getLogoFile().orElse(""));
            MODS.put(id, result);
        });
        return result;
    }
}
