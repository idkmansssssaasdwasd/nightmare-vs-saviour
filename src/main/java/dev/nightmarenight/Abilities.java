package dev.nightmarenight;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Passive buffs and active abilities. Works for players AND AI mobs (both are LivingEntity). */
public final class Abilities {
    private Abilities() {}

    // ------------------------------------------------------------------ passives
    /** Infinite, hidden effects. Everything applied is added to {@code track} so it can be stripped afterwards. */
    public static void passives(LivingEntity e, Role r, boolean powered, Set<Holder<MobEffect>> track) {
        switch (r) {
            case SASQUATCH -> { inf(e, MobEffects.RESISTANCE, 0, track); inf(e, MobEffects.STRENGTH, 0, track); }
            case MOTHMAN -> { inf(e, MobEffects.SLOW_FALLING, 0, track); inf(e, MobEffects.NIGHT_VISION, 0, track); inf(e, MobEffects.SPEED, 0, track); }
            case EL_SILBON -> { inf(e, MobEffects.SPEED, 0, track); inf(e, MobEffects.NIGHT_VISION, 0, track); }
            case KRAMPUS -> { inf(e, MobEffects.HEALTH_BOOST, 2, track); inf(e, MobEffects.STRENGTH, 0, track); }
            case KITSUNE -> { inf(e, MobEffects.JUMP_BOOST, 1, track); inf(e, MobEffects.SPEED, 1, track); }
            case WENDIGO -> { inf(e, MobEffects.SPEED, 0, track); inf(e, MobEffects.STRENGTH, 0, track); }
            case BANSHEE -> inf(e, MobEffects.SPEED, 1, track);
            case KUCHISAKE_ONNA -> inf(e, MobEffects.SPEED, 0, track);
            case DOPPELGANGER -> inf(e, MobEffects.NIGHT_VISION, 0, track);
            case HOLLOW_WARDEN -> { inf(e, MobEffects.RESISTANCE, 0, track); inf(e, MobEffects.NIGHT_VISION, 0, track); }
        }
        if (powered) { // the lone saviour of a 10-vs-1 wave
            inf(e, MobEffects.STRENGTH, 2, track);
            inf(e, MobEffects.RESISTANCE, 2, track);
            inf(e, MobEffects.SPEED, 1, track);
            inf(e, MobEffects.REGENERATION, 1, track);
            inf(e, MobEffects.HEALTH_BOOST, 4, track);
            inf(e, MobEffects.NIGHT_VISION, 0, track);
        }
    }

    /** Temporary buffs for everyone else during the special wave. */
    public static void allyBuffs(LivingEntity e, int seconds, Set<Holder<MobEffect>> track) {
        int t = seconds * 20;
        timed(e, MobEffects.STRENGTH, t, 0, track);
        timed(e, MobEffects.SPEED, t, 0, track);
        timed(e, MobEffects.REGENERATION, t, 0, track);
        timed(e, MobEffects.NIGHT_VISION, t, 0, track);
    }

    private static void inf(LivingEntity e, Holder<MobEffect> eff, int amp, Set<Holder<MobEffect>> track) {
        e.addEffect(new MobEffectInstance(eff, -1, amp, false, false, true));
        track.add(eff);
    }
    private static void timed(LivingEntity e, Holder<MobEffect> eff, int ticks, int amp, Set<Holder<MobEffect>> track) {
        e.addEffect(new MobEffectInstance(eff, ticks, amp, false, true, true));
        track.add(eff);
    }
    private static void fx(LivingEntity t, Holder<MobEffect> eff, int ticks, int amp) {
        t.addEffect(new MobEffectInstance(eff, ticks, amp, false, true, true));
    }

    // ------------------------------------------------------------------ actives
    /** @return true if the ability actually fired (so the cooldown should start). */
    public static boolean use(EventManager m, ServerLevel lvl, LivingEntity u, Role r) {
        var srv = lvl.getServer();
        Vec3 p = u.position();
        switch (r) {
            case SASQUATCH -> {
                List<LivingEntity> t = m.enemiesNear(u, 8);
                for (LivingEntity e : t) {
                    Vec3 d = e.position().subtract(p).multiply(1, 0, 1).normalize().scale(1.4).add(0, 0.5, 0);
                    e.setDeltaMovement(d); e.hurtMarked = true;
                    hurt(lvl, u, e, 4f); fx(e, MobEffects.WEAKNESS, 200, 1);
                }
                lvl.sendParticles(ParticleTypes.POOF, p.x, p.y + 1, p.z, 40, 2, 0.6, 2, 0.1);
                McCompat.sound(srv, lvl, "nightmare_night:ability.roar", p.x, p.y, p.z, 2f, 1f);
                return true;
            }
            case MOTHMAN -> {
                List<LivingEntity> t = m.enemiesNear(u, 48);
                for (LivingEntity e : t) fx(e, MobEffects.GLOWING, 160, 0);
                fx(u, MobEffects.SPEED, 80, 2);
                lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y + 1, p.z, 30, 0.5, 1, 0.5, 0.2);
                McCompat.sound(srv, lvl, "nightmare_night:ability.omen", p.x, p.y, p.z, 2f, 1f);
                return true;
            }
            case EL_SILBON -> {
                List<LivingEntity> t = m.enemiesNear(u, 16);
                for (LivingEntity e : t) { fx(e, MobEffects.SLOWNESS, 80, 3); fx(e, MobEffects.NAUSEA, 100, 0); hurt(lvl, u, e, 5f); }
                lvl.sendParticles(ParticleTypes.NOTE, p.x, p.y + 2, p.z, 20, 1.5, 0.5, 1.5, 1);
                McCompat.sound(srv, lvl, "nightmare_night:ability.whistle", p.x, p.y, p.z, 2.5f, 1f);
                return true;
            }
            case KRAMPUS -> {
                LivingEntity t = nearest(m.enemiesNear(u, 14), u);
                if (t == null) return false;
                Vec3 pull = p.subtract(t.position()).normalize().scale(1.6).add(0, 0.3, 0);
                t.setDeltaMovement(pull); t.hurtMarked = true;
                hurt(lvl, u, t, 6f); fx(t, MobEffects.SLOWNESS, 40, 2);
                lvl.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 25, 0.4, 0.6, 0.4, 0.3);
                McCompat.sound(srv, lvl, "nightmare_night:ability.chain", p.x, p.y, p.z, 1.5f, 1f);
                return true;
            }
            case KITSUNE -> {
                m.hide(u, 120); fx(u, MobEffects.SPEED, 120, 2);
                lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y + 1, p.z, 40, 0.6, 1, 0.6, 0.05);
                McCompat.sound(srv, lvl, "nightmare_night:ability.foxfire", p.x, p.y, p.z, 1.5f, 1f);
                return true;
            }
            case WENDIGO -> {
                List<LivingEntity> t = m.enemiesNear(u, 20);
                for (LivingEntity e : t) { fx(e, MobEffects.HUNGER, 200, 2); fx(e, MobEffects.DARKNESS, 160, 0); fx(e, MobEffects.SLOWNESS, 100, 1); }
                lvl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 1, p.z, 60, 3, 1, 3, 0.05);
                McCompat.sound(srv, lvl, "nightmare_night:ability.howl", p.x, p.y, p.z, 3f, 0.9f);
                return true;
            }
            case BANSHEE -> {
                List<LivingEntity> t = m.enemiesNear(u, 12);
                for (LivingEntity e : t) { hurt(lvl, u, e, 6f); fx(e, MobEffects.NAUSEA, 160, 0); fx(e, MobEffects.BLINDNESS, 60, 0); }
                lvl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y + 1, p.z, 1, 0, 0, 0, 0);
                McCompat.sound(srv, lvl, "nightmare_night:ability.wail", p.x, p.y, p.z, 3f, 1f);
                return true;
            }
            case KUCHISAKE_ONNA -> {
                LivingEntity t = nearest(m.enemiesNear(u, 24), u);
                if (t == null) return false;
                Vec3 look = t.getLookAngle().multiply(1, 0, 1).normalize();
                Vec3 dest = t.position().subtract(look.scale(2));
                McCompat.tp(u, lvl, dest.x, t.getY(), dest.z, t.getYRot() , 0f);
                hurt(lvl, u, t, 5f); fx(t, MobEffects.BLINDNESS, 40, 0);
                McCompat.sound(srv, lvl, "nightmare_night:ability.whisper_pretty", dest.x, dest.y, dest.z, 2f, 1f);
                return true;
            }
            case DOPPELGANGER -> {
                LivingEntity t = nearest(m.enemiesNear(u, 24), u);
                if (t == null) return false;
                Vec3 a = u.position(), b = t.position();
                McCompat.tp(u, lvl, b.x, b.y, b.z);
                McCompat.tp(t, lvl, a.x, a.y, a.z);
                m.hide(u, 60); fx(t, MobEffects.NAUSEA, 80, 0);
                McCompat.sound(srv, lvl, "nightmare_night:ability.swap", b.x, b.y, b.z, 1.5f, 1f);
                return true;
            }
            case HOLLOW_WARDEN -> {
                List<LivingEntity> t = m.enemiesNear(u, 30);
                for (LivingEntity e : t) fx(e, MobEffects.DARKNESS, 200, 0);
                m.hide(u, 100); fx(u, MobEffects.SPEED, 100, 1);
                lvl.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y + 1, p.z, 50, 1, 1, 1, 0.1);
                McCompat.sound(srv, lvl, "nightmare_night:ability.lightsout", p.x, p.y, p.z, 3f, 1f);
                return true;
            }
        }
        return false;
    }

    private static void hurt(ServerLevel lvl, LivingEntity src, LivingEntity target, float amt) {
        target.hurtServer(lvl, lvl.damageSources().indirectMagic(src, src), amt);
    }

    private static LivingEntity nearest(List<LivingEntity> l, LivingEntity from) {
        return l.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(from))).orElse(null);
    }
}
