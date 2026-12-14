package dev.nightmarenight;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A creature = one invisible vanilla "base" mob (pathfinding, hitbox, combat) + six ItemDisplay parts
 * (head, body, two arms, two legs) that the server moves and rotates every few ticks.
 * Part models come from the resource pack (custom_model_data string "part_<role>_<head|body|arm|leg>").
 * Vanilla clients need nothing installed. The same rig works on Paper with Display entities.
 */
public final class Creature {
    static final int STEP = 3;   // ticks between rig updates (matches interpolation duration)

    static final class Part {
        final String name, model; final double ox, oy, oz; final UUID id = UUID.randomUUID();
        Entity ref; int lastSig = Integer.MIN_VALUE;
        Part(String name, String model, double ox, double oy, double oz) { this.name = name; this.model = model; this.ox = ox; this.oy = oy; this.oz = oz; }
    }

    public final UUID baseId; public final Role role; public final boolean saviour, powered; public final double scale;
    public boolean alive = true;
    public long hiddenUntil, nextAbilityAt;
    public int castTicks;
    private final List<Part> parts = new ArrayList<>();
    private double phase; private Vec3 last;

    public Creature(UUID baseId, Role role, boolean saviour, boolean powered) {
        this.baseId = baseId; this.role = role; this.saviour = saviour; this.powered = powered;
        this.scale = role.scale * (powered ? 1.15 : 1.0);
        // local pixel offsets (x = creature's right, y = up from feet, z = forward), 16 px = 1 block
        parts.add(new Part("head", "head", 0, 24, 0));
        parts.add(new Part("body", "body", 0, 18, 0));
        parts.add(new Part("arm_l", "arm", -6, 22, 0));
        parts.add(new Part("arm_r", "arm", 6, 22, 0));
        parts.add(new Part("leg_l", "leg", -2, 12, 0));
        parts.add(new Part("leg_r", "leg", 2, 12, 0));
    }

    public boolean owns(UUID id) { for (Part p : parts) if (p.id.equals(id)) return true; return false; }

    // ------------------------------------------------------------------ spawn / remove
    public void spawnParts(MinecraftServer s, ServerLevel lvl, Mob base, NNConfig cfg) {
        for (Part p : parts) {
            UUID u = p.id;
            String ints = String.format(Locale.ROOT, "[I;%d,%d,%d,%d]",
                    (int) (u.getMostSignificantBits() >> 32), (int) u.getMostSignificantBits(),
                    (int) (u.getLeastSignificantBits() >> 32), (int) u.getLeastSignificantBits());
            String cmd = String.format(Locale.ROOT,
                    "summon minecraft:item_display %.3f %.3f %.3f {UUID:%s,Tags:[\"nn_part\"],"
                            + "item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:custom_model_data\":{strings:[\"part_%s_%s\"]}}},"
                            + "item_display:\"none\",teleport_duration:%d,interpolation_duration:%d,view_range:2.0f,"
                            + "brightness:{block:%d,sky:%d},transformation:%s}",
                    base.getX(), base.getY(), base.getZ(), ints, role.id, p.model, STEP, STEP,
                    cfg.partBlockLight, cfg.partSkyLight, transform(quat(0, 0, 0, 1), scale));
            McCompat.run(s, lvl, cmd);
            p.ref = lvl.getEntity(p.id);
        }
    }

    public void remove(MinecraftServer s) {
        for (Part p : parts) {
            Entity e = p.ref;
            if (e == null || e.isRemoved()) for (ServerLevel l : s.getAllLevels()) { Entity f = l.getEntity(p.id); if (f != null) { e = f; break; } }
            if (e != null) e.discard();
        }
    }

    // ------------------------------------------------------------------ per-update animation
    public void tick(MinecraftServer s, ServerLevel lvl, Mob base, long now, NNConfig cfg) {
        Vec3 pos = base.position();
        double moved = last == null ? 0 : Math.hypot(pos.x - last.x, pos.z - last.z);
        last = pos;
        double v = moved / STEP;                                   // blocks per tick
        if (moved > 0.005) phase += moved * 4.5 / scale;           // stride length scales with size
        double amp = Math.min(1.0, v / 0.20) * 45.0;
        boolean flying = role.mobKind == Role.MobKind.VEX;
        boolean hidden = now < hiddenUntil;
        float sg = cfg.limbSign;

        double legL = flying ? 14 : amp * Math.sin(phase), legR = -legL;
        double idle = 4.0 * Math.sin(now * 0.12);
        double armL = -amp * 0.7 * Math.sin(phase) + idle, armR = -armL + idle;

        LivingEntity tgt = base.getTarget();
        boolean aggro = tgt != null && tgt.isAlive() && base.distanceToSqr(tgt) < 144;
        if (aggro) { armL = 80 + 6 * Math.sin(now * 0.4); armR = 80 - 6 * Math.sin(now * 0.4); }
        float atk = base.getAttackAnim(1f);
        if (atk > 0) armR = 85 + 40 * Math.sin(atk * Math.PI);     // overhead swing
        double headPitch = -base.getXRot(), headYaw = 0;
        if (castTicks > 0) { armL = armR = 160; headPitch = 25; castTicks = Math.max(0, castTicks - STEP); }
        headYaw = -clamp(wrap(base.getYHeadRot() - base.yBodyRot), -60, 60);

        double sc = scale * (castTicks > 0 ? 1.0 + 0.06 * Math.sin(now * 0.8) : 1.0);
        float yaw = base.yBodyRot + cfg.modelYawOffset;
        double by = Math.toRadians(base.yBodyRot);
        double fx = -Math.sin(by), fz = Math.cos(by);               // forward
        double rx = -Math.cos(by), rz = -Math.sin(by);              // creature's right
        double bob = flying ? 0.15 * Math.sin(now * 0.15) : 0;

        for (Part p : parts) {
            float[] q;
            switch (p.name) {
                case "arm_l" -> q = qx(armL * sg);
                case "arm_r" -> q = qx(armR * sg);
                case "leg_l" -> q = qx(legL * sg);
                case "leg_r" -> q = qx(legR * sg);
                case "head" -> q = mul(qy(headYaw), qx(headPitch));
                default -> q = qx(0);
            }
            double px = pos.x + sc * (p.ox * rx + p.oz * fx) / 16.0;
            double py = pos.y + sc * p.oy / 16.0 + bob;
            double pz = pos.z + sc * (p.ox * rz + p.oz * fz) / 16.0;

            Entity e = p.ref;
            if (e == null || e.isRemoved()) { e = lvl.getEntity(p.id); p.ref = e; }
            if (e == null) continue;
            McCompat.tp(e, lvl, px, py, pz, yaw, 0f);

            double ss = hidden ? 0.0 : sc;
            int sig = java.util.Objects.hash(Math.round(q[0] * 60), Math.round(q[1] * 60), Math.round(q[2] * 60), Math.round(ss * 40));
            if (sig == p.lastSig) continue;
            p.lastSig = sig;
            McCompat.run(s, null, String.format(Locale.ROOT,
                    "data merge entity %s {transformation:%s,start_interpolation:0,interpolation_duration:%d}",
                    p.id, transform(q, ss), STEP));
        }
    }

    // ------------------------------------------------------------------ math helpers
    private static String transform(float[] q, double s) {
        return String.format(Locale.ROOT,
                "{left_translation:[0f,0f,0f],left_rotation:[%.4ff,%.4ff,%.4ff,%.4ff],scale:[%.3ff,%.3ff,%.3ff],right_rotation:[0f,0f,0f,1f]}",
                q[0], q[1], q[2], q[3], s, s, s);
    }
    private static float[] quat(float x, float y, float z, float w) { return new float[]{x, y, z, w}; }
    private static float[] qx(double deg) { double h = Math.toRadians(deg) / 2; return quat((float) Math.sin(h), 0, 0, (float) Math.cos(h)); }
    private static float[] qy(double deg) { double h = Math.toRadians(deg) / 2; return quat(0, (float) Math.sin(h), 0, (float) Math.cos(h)); }
    private static float[] mul(float[] a, float[] b) {   // a * b, quaternions as (x,y,z,w)
        return quat(a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
                    a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
                    a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
                    a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]);
    }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double wrap(double d) { d %= 360; if (d > 180) d -= 360; if (d < -180) d += 360; return d; }
}
