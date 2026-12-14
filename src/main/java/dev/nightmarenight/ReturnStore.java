package dev.nightmarenight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.*;
import java.util.*;

/**
 * Crash-safe record of where every participant came from. Written to disk BEFORE
 * anybody is teleported and rewritten atomically, so a crash/restart can always send people home.
 */
public final class ReturnStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class Entry {
        public String dim; public double x, y, z; public float yaw, pitch; public String gameMode;
    }

    public Map<String, Entry> players = new LinkedHashMap<>();
    public boolean daylightFrozenByUs = false;

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("nightmare_night_state.json"); }

    public static ReturnStore load() {
        try {
            if (Files.exists(path())) {
                ReturnStore s = GSON.fromJson(Files.readString(path()), ReturnStore.class);
                if (s != null && s.players != null) return s;
            }
        } catch (Exception e) { NightmareNight.LOG.error("Could not read state file", e); }
        return new ReturnStore();
    }

    public synchronized void save() {
        try {
            Path tmp = path().resolveSibling("nightmare_night_state.json.tmp");
            Files.writeString(tmp, GSON.toJson(this));
            Files.move(tmp, path(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) { NightmareNight.LOG.error("Could not save state file", e); }
    }
}
