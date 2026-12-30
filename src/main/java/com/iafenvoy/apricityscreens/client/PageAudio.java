package com.iafenvoy.apricityscreens.client;

import com.google.gson.JsonObject;
import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.mixin.AudioEngineAccess;
import com.iafenvoy.apricityscreens.mixin.AudioManagerAccess;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Client audio event bridge for page-owned sound instances.
 */
@EventBusSubscriber(modid = ApricityScreens.MOD_ID, value = Dist.CLIENT)
public final class PageAudio {
    private static PageAudio active;
    private static int releaseTicks;
    private final List<SoundInstance> effects = new ArrayList<>();
    private final String namespace;
    private final Object level = Minecraft.getInstance().level;
    private Playlist playlist;
    private Track track;
    private int index;
    private boolean paused;
    private boolean stopping;
    private float gain;
    private long lastTime;

    PageAudio(String namespace) {
        this.namespace = namespace;
    }

    private static SoundManager sounds() {
        return Minecraft.getInstance().getSoundManager();
    }

    /**
     * Advances fades and playlists and stops orphaned tracks.
     */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (active == null) return;
        if (active.level != Minecraft.getInstance().level || releaseTicks > 0 && --releaseTicks == 0) {
            active.stop();
            return;
        }
        active.advance();
    }

    static void releaseAll() {
        if (active != null) active.stop();
    }

    String read(String name) {
        if (active != this) return name.equals("state") ? "stopped" : "";
        return switch (name) {
            case "state" -> this.paused ? "paused" : this.stopping ? "stopping" : "playing";
            case "track" -> this.track.getIdentifier().toString();
            case "index" -> Integer.toString(this.index);
            default -> "";
        };
    }

    boolean perform(String action, String value, JsonObject args) {
        if ("sound".equals(action)) {
            this.effects.removeIf(effect -> !sounds().isActive(effect));
            if (this.effects.size() >= 16) return false;
            Track sound = new Track(Identifier.parse(value), SoundSource.MASTER, volume(args));
            if (sounds().play(sound) == SoundEngine.PlayResult.NOT_STARTED) return false;
            this.effects.add(sound);
            return true;
        }
        if ("stop_sound".equals(action)) {
            Identifier id = Identifier.parse(value);
            this.effects.removeIf(effect -> {
                if (!effect.getIdentifier().equals(id)) return false;
                sounds().stop(effect);
                return true;
            });
            return true;
        }
        if ("music".equals(action)) {
            Playlist requested = new Playlist(Arrays.stream(value.split(",", 33)).map(String::trim).map(Identifier::parse).toList(),
                    volume(args), flag(args, "loop"), flag(args, "random"), flag(args, "shared"),
                    args.has("fade_ms") ? Math.clamp(args.get("fade_ms").getAsInt(), 0, 10000) : 0);
            if (requested.ids().size() > 32 || requested.ids().stream().anyMatch(id -> sounds().getSoundEvent(id) == null))
                return false;
            if (active != null && requested.shared() && requested.equals(active.playlist) &&
                    active.namespace.equals(this.namespace) && active.level == this.level) {
                this.track = active.track;
                this.index = active.index;
                this.paused = active.paused;
                this.gain = active.gain;
                this.lastTime = System.nanoTime();
                this.playlist = requested;
                active = this;
                releaseTicks = 0;
                return true;
            }
            releaseAll();
            this.playlist = requested;
            return this.play(requested.random() ? ThreadLocalRandom.current().nextInt(requested.ids().size()) : 0);
        }
        if (active != this) return false;
        switch (action) {
            case "pause" -> {
                this.channel(Channel::pause);
                this.paused = true;
            }
            case "resume" -> {
                this.channel(Channel::unpause);
                this.paused = false;
            }
            case "previous" -> {
                return this.play(Math.floorMod(this.index - 1, this.playlist.ids().size()));
            }
            case "next" -> {
                return this.play((this.index + 1) % this.playlist.ids().size());
            }
            case "stop_music" -> {
                if (this.paused || this.playlist.fadeMs() == 0) this.stop();
                else this.stopping = true;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean flag(JsonObject args, String field) {
        return args.has(field) && args.get(field).getAsBoolean();
    }

    private static float volume(JsonObject args) {
        float volume = args.has("volume") ? args.get("volume").getAsFloat() : 1f;
        if (!Float.isFinite(volume)) throw new IllegalArgumentException("volume");
        return Math.clamp(volume, 0f, 1f);
    }

    private boolean play(int position) {
        if (active == this) this.stop();
        this.index = position;
        this.gain = this.playlist.fadeMs() > 0 ? 0.001f : 1f;
        this.track = new Track(this.playlist.ids().get(this.index), SoundSource.MUSIC, this.gain * this.playlist.volume());
        if (sounds().play(this.track) == SoundEngine.PlayResult.NOT_STARTED) return false;
        if (Minecraft.getInstance().getMusicManager().getCurrentMusicTranslationKey() != null)
            Minecraft.getInstance().getMusicManager().stopPlaying();
        this.paused = this.stopping = false;
        active = this;
        releaseTicks = 0;
        this.lastTime = System.nanoTime();
        return true;
    }

    private void advance() {
        if (Minecraft.getInstance().getMusicManager().getCurrentMusicTranslationKey() != null)
            Minecraft.getInstance().getMusicManager().stopPlaying();
        if (!sounds().isActive(this.track)) {
            if (this.stopping || !this.playlist.loop() && this.index + 1 >= this.playlist.ids().size()) this.stop();
            else
                this.play(this.playlist.random() && this.playlist.loop() ? ThreadLocalRandom.current().nextInt(this.playlist.ids().size()) :
                        (this.index + 1) % this.playlist.ids().size());
            return;
        }
        long now = System.nanoTime();
        float delta = (now - this.lastTime) / (1_000_000f * Math.max(1, this.playlist.fadeMs()));
        this.lastTime = now;
        if (this.paused) {
            this.channel(Channel::pause);
        } else if (this.stopping || this.gain < 1f) {
            this.gain = Math.clamp(this.gain + (this.stopping ? -delta : delta), 0f, 1f);
            if (this.gain == 0) {
                this.stop();
                return;
            }
            this.track.setGain(this.gain * this.playlist.volume());
            float adjusted = engine().apricityScreens$gain(this.track);
            this.channel(channel -> channel.setVolume(adjusted));
        }
    }

    private static AudioEngineAccess engine() {
        return (AudioEngineAccess) ((AudioManagerAccess) sounds()).apricityScreens$engine();
    }

    private void channel(Consumer<Channel> action) {
        ChannelAccess.ChannelHandle handle = engine().apricityScreens$channels().get(this.track);
        if (handle != null) handle.execute(action);
    }

    private void stop() {
        sounds().stop(this.track);
        this.track = null;
        active = null;
        releaseTicks = 0;
    }

    void close() {
        this.effects.forEach(sounds()::stop);
        this.effects.clear();
        if (active != this) return;
        if (this.playlist.shared()) releaseTicks = 2;
        else this.stop();
    }

    private record Playlist(List<Identifier> ids, float volume, boolean loop, boolean random, boolean shared,
                            int fadeMs) {
    }

    private static final class Track extends SimpleSoundInstance {
        Track(Identifier id, SoundSource source, float volume) {
            super(id, source, volume, 1, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        }

        void setGain(float gain) {
            this.volume = gain;
        }
    }
}
