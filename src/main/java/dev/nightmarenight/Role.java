package dev.nightmarenight;

import net.minecraft.ChatFormatting;

/** The creatures the two wheels can land on. Original takes on public folklore / creepypasta. */
public enum Role {
    // ---- Saviours (blue wheel) ----
    SASQUATCH("sasquatch", "Sasquatch", Team.SAVIOUR, 3, "Forest Roar", 25, 1.35,
            "Pacific Northwest legend. Shrugs off blows; roars enemies away.", ChatFormatting.DARK_GREEN, MobKind.ZOMBIE),
    MOTHMAN("mothman", "Mothman", Team.SAVIOUR, 3, "Red-Eyed Omen", 30, 1.10,
            "Point Pleasant harbinger. Marks nightmares so everyone can see them.", ChatFormatting.RED, MobKind.ZOMBIE),
    EL_SILBON("el_silbon", "El Silbon", Team.SAVIOUR, 4, "The Whistle", 28, 1.05,
            "Llanos legend. His whistle freezes the guilty in place.", ChatFormatting.YELLOW, MobKind.ZOMBIE),
    KRAMPUS("krampus", "Krampus", Team.SAVIOUR, 4, "Chain Lash", 22, 1.20,
            "Alpine winter demon turned guardian. Drags enemies into reach.", ChatFormatting.GOLD, MobKind.ZOMBIE),
    KITSUNE("kitsune", "Kitsune", Team.SAVIOUR, 3, "Foxfire Veil", 26, 0.95,
            "Japanese fox spirit. Vanishes and strikes from the foxfire.", ChatFormatting.AQUA, MobKind.ZOMBIE),

    // ---- Nightmares (red wheel) ----
    WENDIGO("wendigo", "Wendigo", Team.NIGHTMARE, 5, "Famine Howl", 24, 1.50,
            "Algonquian winter spirit of hunger. Starves and slows its prey.", ChatFormatting.DARK_RED, MobKind.HUSK),
    BANSHEE("banshee", "Banshee", Team.NIGHTMARE, 3, "Death Wail", 22, 1.00,
            "Irish herald of death. Her wail wrecks senses. Flies through walls.", ChatFormatting.WHITE, MobKind.VEX),
    KUCHISAKE_ONNA("kuchisake_onna", "Kuchisake-Onna", Team.NIGHTMARE, 5, "Am I Pretty?", 20, 1.00,
            "Japanese urban legend. Appears behind you.", ChatFormatting.LIGHT_PURPLE, MobKind.ZOMBIE),
    DOPPELGANGER("doppelganger", "Doppelganger", Team.NIGHTMARE, 4, "Borrowed Place", 26, 1.00,
            "German double-walker. Swaps places with its prey, then hides.", ChatFormatting.GRAY, MobKind.ZOMBIE),
    HOLLOW_WARDEN("hollow_warden", "The Hollow Warden", Team.NIGHTMARE, 5, "Lights Out", 35, 1.55,
            "Original. Keeper of the unlit hours. Drowns its prey in darkness.", ChatFormatting.DARK_GRAY, MobKind.ZOMBIE);

    public enum MobKind { ZOMBIE, HUSK, VEX }

    public final String id, display, abilityName, blurb;
    public final Team team;
    public final int stars, cooldownSeconds;
    public final double scale;
    public final ChatFormatting color;
    public final MobKind mobKind;

    Role(String id, String display, Team team, int stars, String abilityName, int cooldownSeconds, double scale,
         String blurb, ChatFormatting color, MobKind mobKind) {
        this.id = id; this.display = display; this.team = team; this.stars = stars;
        this.abilityName = abilityName; this.cooldownSeconds = cooldownSeconds; this.scale = scale;
        this.blurb = blurb; this.color = color; this.mobKind = mobKind;
    }

    public String stars() { return "\u2605".repeat(stars) + "\u2606".repeat(5 - stars); }
}
