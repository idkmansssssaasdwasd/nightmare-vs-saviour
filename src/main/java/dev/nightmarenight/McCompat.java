package dev.nightmarenight;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * EVERY call that is likely to break between Minecraft versions lives here
 * (time, gamerules, permissions, teleport, dimensions). If 1.21.11 -> 26.x changes
 * something, this is the only file you should need to touch.
 */
public final class McCompat {
    private McCompat() {}

    public static boolean run(MinecraftServer s, ServerLevel lvl, String cmd) {
        try {
            CommandSourceStack src = s.createCommandSourceStack().withSuppressedOutput();
            if (lvl != null) src = src.withLevel(lvl);
            s.getCommands().getDispatcher().execute(cmd, src);
            return true;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    // ---- time / rules ----
    public static long dayTime(ServerLevel l) { return l.getDayTime(); }

    /** Jump to the next full-moon night (moon phase 0 = day number divisible by 8) at midnight. */
    public static void setFullMoonMidnight(MinecraftServer s, ServerLevel l) {
        long day = dayTime(l) / 24000L;
        long target = (day % 8 == 0) ? day : day + (8 - day % 8);
        // if it's already a full-moon night but past midnight, keep the same day
        run(s, l, "time set " + (target * 24000L + 18000L));
        run(s, l, "weather clear");
    }

    public static void setDaylightCycle(MinecraftServer s, boolean on) {
        // 1.21.11 renamed gamerules to snake_case; try new name, fall back to the old one.
        if (!run(s, null, "gamerule advance_time " + on)) run(s, null, "gamerule doDaylightCycle " + on);
    }

    // ---- permissions ----
    /** 1.21.11: CommandSourceStack#hasPermission(int) was replaced by Commands.hasPermission(Commands.LEVEL_*). */
    public static Predicate<CommandSourceStack> admin() { return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS); }

    // ---- dimensions (enum, so we never touch Identifier/ResourceLocation) ----
    public static String dimName(ServerLevel l) {
        if (l.dimension() == Level.NETHER) return "NETHER";
        if (l.dimension() == Level.END) return "END";
        return "OVERWORLD";
    }
    public static ServerLevel levelByName(MinecraftServer s, String n) {
        ServerLevel r = switch (n) {
            case "NETHER" -> s.getLevel(Level.NETHER);
            case "END" -> s.getLevel(Level.END);
            default -> s.overworld();
        };
        return r != null ? r : s.overworld();
    }

    // ---- teleport (works for players and mobs) ----
    public static boolean tp(Entity e, ServerLevel l, double x, double y, double z, float yaw, float pitch) {
        return e.teleportTo(l, x, y, z, Set.of(), yaw, pitch, true);
    }
    public static boolean tp(Entity e, ServerLevel l, double x, double y, double z) {
        return tp(e, l, x, y, z, e.getYRot(), e.getXRot());
    }

    // ---- sound: via /playsound so custom sound ids need no registry code ----
    public static void sound(MinecraftServer s, ServerLevel l, String id, double x, double y, double z, float vol, float pitch) {
        run(s, l, String.format(Locale.ROOT, "playsound %s hostile @a %.1f %.1f %.1f %.2f %.2f", id, x, y, z, vol, pitch));
    }
    public static void soundTo(MinecraftServer s, ServerPlayer p, String id, float vol, float pitch) {
        run(s, (ServerLevel) p.level(), String.format(Locale.ROOT, "playsound %s master %s ~ ~ ~ %.2f %.2f",
                id, p.getName().getString(), vol, pitch));
    }
}
