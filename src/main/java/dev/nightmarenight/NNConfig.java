package dev.nightmarenight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** All tunables. Written to config/nightmare_night.json on first start. */
public final class NNConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("nightmare_night.json"); }

    // --- triggering ---
    public boolean randomNightEnabled = true;
    public double randomNightChancePerNight = 0.08;   // rolled once at dusk
    public int cooldownMinutes = 30;
    public int minPlayers = 1;                        // 1 = solo testing works

    // --- voting ---
    public int voteTimeoutSeconds = 45;

    // --- waves (players stay players; the WHEELS pick creatures) ---
    public int normalSaviourCount = 2;                // shared saviour team fighting for everyone
    public int normalNightmareCount = 5;
    public double specialWaveChance = 0.12;           // 10 nightmares vs 1 saviour
    public int specialSaviourCount = 1;
    public int specialNightmareCount = 10;
    public int normalPlayerBuffSeconds = 0;           // temporary buffs for players in a normal wave (0 = none)
    public int specialPlayerBuffSeconds = 180;        // ...in the special wave

    // --- timing ---
    public int wheelSeconds = 8;
    public int eventDurationSeconds = 600;

    // --- world ---
    public boolean forceFullMoon = true;
    public int searchRadius = 700;
    public int minSpacing = 40;
    public int maxNearbyPlayers = 2;
    public int nearbyPlayerRadius = 64;
    public int maxSearchAttempts = 500;
    public boolean preferTaiga = true;
    public long maxInhabitedTicks = 6000;

    // --- creature tuning ---
    public double nightmareHealth = 40.0;
    public double nightmareDamage = 6.0;
    public double nightmareSpeed = 0.28;
    public double saviourHealth = 60.0;
    public double saviourDamage = 7.0;
    public double saviourSpeed = 0.30;
    public double poweredMultiplier = 4.0;            // special-wave saviour health multiplier (damage x1.5)
    public boolean showNames = true;

    // --- model rig (flip these if a test shows the model facing/rotating the wrong way) ---
    public float modelYawOffset = 180f;               // added to the creature's body yaw for the display parts
    public float limbSign = 1f;                       // +1 = positive angle swings limbs forward
    public int partBlockLight = 6;                    // display brightness so creatures are visible in the dark
    public int partSkyLight = 3;

    public static NNConfig load() {
        try {
            if (Files.exists(path())) {
                NNConfig c = GSON.fromJson(Files.readString(path()), NNConfig.class);
                if (c != null) { c.save(); return c; }
            }
        } catch (Exception e) { NightmareNight.LOG.error("Bad config, using defaults", e); }
        NNConfig c = new NNConfig();
        c.save();
        return c;
    }

    public void save() {
        try { Files.writeString(path(), GSON.toJson(this)); }
        catch (Exception e) { NightmareNight.LOG.error("Could not save config", e); }
    }
}
