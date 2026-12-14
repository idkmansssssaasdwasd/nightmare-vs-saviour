package dev.nightmarenight;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/**
 * Players stay players. Two wheels pick CREATURES: saviours (one shared team that fights for everybody)
 * and nightmares (hunt the players and the saviours).
 * IDLE -> VOTING -> WHEEL -> RUNNING -> ENDING -> IDLE.
 */
public final class EventManager {
    public enum Phase { IDLE, VOTING, WHEEL, RUNNING, ENDING }

    private final MinecraftServer server;
    private final NNConfig cfg;
    private final ReturnStore store;
    private final RandomSource rnd = RandomSource.create();

    private Phase phase = Phase.IDLE;
    private long now;
    private long lastEndedAt = -1_000_000;
    private long lastRolledDay = -1;

    // vote
    private final Set<UUID> eligible = new LinkedHashSet<>(), accepts = new HashSet<>(), ignores = new HashSet<>();
    private int voteTicks;
    private boolean wantSpecial;

    // run state
    private boolean special;
    private final Set<UUID> participants = new LinkedHashSet<>(), eliminated = new HashSet<>();
    private final Map<UUID, Set<Holder<MobEffect>>> applied = new HashMap<>();
    private final Map<UUID, Creature> creatures = new LinkedHashMap<>();
    private List<Role> sRoster = List.of(), nRoster = List.of();
    private Role sLead, nLead;
    private SpotSearch search;
    private ServerBossEvent bar;
    private int wheelTicks, wheelTotal, nextFlip, runTicks, endTicks, searchWait, sStart, nStart;
    private final List<Integer> flipTicks = new ArrayList<>();

    public EventManager(MinecraftServer server, NNConfig cfg, ReturnStore store) {
        this.server = server; this.cfg = cfg; this.store = store;
    }

    // =============================================================== queries
    public Phase phase() { return phase; }
    public boolean isActive() { return phase == Phase.WHEEL || phase == Phase.RUNNING || phase == Phase.ENDING; }
    public boolean isEventEntity(UUID id) {
        if (creatures.containsKey(id)) return true;
        for (Creature c : creatures.values()) if (c.owns(id)) return true;
        return false;
    }

    public String status() {
        return "phase=" + phase + (special ? " (special 10v1)" : "") + " players=" + participants.size() + " alivePlayers=" + playersLeft()
                + " saviours=" + saviourCount() + " nightmaresLeft=" + nightmaresLeft() + " votes=" + accepts.size() + "/" + eligible.size();
    }

    Team teamOf(LivingEntity e) {
        if (e instanceof ServerPlayer p) return participants.contains(p.getUUID()) && !eliminated.contains(p.getUUID()) ? Team.SAVIOUR : null;
        Creature c = creatures.get(e.getUUID());
        return c != null && c.alive ? c.role.team : null;
    }

    List<LivingEntity> enemiesNear(LivingEntity u, double r) {
        Team ut = teamOf(u);
        if (ut == null) return List.of();
        return u.level().getEntitiesOfClass(LivingEntity.class, u.getBoundingBox().inflate(r),
                e -> e != u && e.isAlive() && teamOf(e) != null && teamOf(e) != ut && e.distanceToSqr(u) <= r * r);
    }

    /** Called by abilities: make a creature's model vanish for a while. */
    void hide(LivingEntity u, int ticks) {
        Creature c = creatures.get(u.getUUID());
        if (c != null) c.hiddenUntil = now + ticks;
    }

    private int nightmaresLeft() { int n = 0; for (Creature c : creatures.values()) if (c.alive && !c.saviour) n++; return n; }
    private int saviourCount() { int n = 0; for (Creature c : creatures.values()) if (c.alive && c.saviour) n++; return n; }
    private int playersLeft() { int n = 0; for (UUID id : participants) if (!eliminated.contains(id)) n++; return n; }

    // =============================================================== voting
    public String startVote(boolean forceSpecial, boolean ignoreCooldown) {
        if (phase != Phase.IDLE) return "An event is already in progress (" + phase + ").";
        if (!ignoreCooldown && now - lastEndedAt < cfg.cooldownMinutes * 1200L) return "Nightmare Night is on cooldown.";
        List<ServerPlayer> online = eligiblePlayers();
        if (online.size() < cfg.minPlayers || online.isEmpty()) return "Need at least " + Math.max(1, cfg.minPlayers) + " player(s) online.";

        eligible.clear(); accepts.clear(); ignores.clear();
        for (ServerPlayer p : online) eligible.add(p.getUUID());
        wantSpecial = forceSpecial;
        voteTicks = cfg.voteTimeoutSeconds * 20;
        phase = Phase.VOTING;

        MutableComponent msg = Component.literal("A nightmare is coming to invade you, do you accept the nightmare night or do you ignore it? ")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        msg.append(button("[Accept]", ChatFormatting.GREEN, "/nightmareAccept", "Accept the nightmare"));
        msg.append(Component.literal(" "));
        msg.append(button("[Ignore]", ChatFormatting.GRAY, "/nightmareIgnore", "Ignore it and stay safe"));
        broadcast(msg);
        broadcast(voteLine());
        for (ServerPlayer p : online) McCompat.soundTo(server, p, "nightmare_night:event.start", 1f, 1f);
        return null;
    }

    private static Component button(String label, ChatFormatting color, String cmd, String hover) {
        return Component.literal(label).withStyle(s -> s.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(cmd))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private Component voteLine() {
        return Component.literal("Votes: Accept " + accepts.size() + "/" + eligible.size()
                + "  |  Ignore " + ignores.size() + "/" + eligible.size()).withStyle(ChatFormatting.GRAY);
    }

    public void castVote(ServerPlayer p, boolean accept) {
        if (phase != Phase.VOTING) { p.sendSystemMessage(Component.literal("There is no nightmare vote open right now.").withStyle(ChatFormatting.GRAY)); return; }
        if (!eligible.contains(p.getUUID())) { p.sendSystemMessage(Component.literal("You joined after the vote started.").withStyle(ChatFormatting.GRAY)); return; }
        (accept ? accepts : ignores).add(p.getUUID());
        (accept ? ignores : accepts).remove(p.getUUID());
        broadcast(Component.literal(p.getName().getString() + (accept ? " accepted." : " ignored.")).withStyle(accept ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        broadcast(voteLine());
        resolveVote(false);
    }

    private void resolveVote(boolean timeout) {
        int total = eligible.size(), a = accepts.size(), i = ignores.size();
        if (a * 2 > total) { beginEvent(); return; }
        boolean acceptImpossible = (total - i) * 2 <= total;
        if (acceptImpossible || (timeout && a <= i)) {
            broadcast(Component.literal("The nightmare passes... for now.").withStyle(ChatFormatting.GRAY));
            phase = Phase.IDLE; lastEndedAt = now; eligible.clear(); accepts.clear(); ignores.clear();
        } else if (timeout) beginEvent();
    }

    // =============================================================== start of event
    private List<ServerPlayer> eligiblePlayers() {
        List<ServerPlayer> l = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator() && p.isAlive()) l.add(p);
        return l;
    }

    static List<Role> rolesOf(Team t) {
        List<Role> l = new ArrayList<>();
        for (Role r : Role.values()) if (r.team == t) l.add(r);
        return l;
    }

    /** Lead creature (what the wheel lands on) first, then random others (repeats allowed once the pool runs out). */
    private List<Role> roster(Team t, Role lead, int count) {
        List<Role> out = new ArrayList<>();
        out.add(lead);
        List<Role> pool = new ArrayList<>(rolesOf(t));
        pool.remove(lead);
        Collections.shuffle(pool, new Random(rnd.nextLong()));
        Deque<Role> q = new ArrayDeque<>(pool);
        while (out.size() < count) {
            if (q.isEmpty()) { List<Role> again = new ArrayList<>(rolesOf(t)); Collections.shuffle(again, new Random(rnd.nextLong())); q.addAll(again); }
            out.add(q.pop());
        }
        return out.subList(0, Math.max(1, count));
    }

    private void beginEvent() {
        List<ServerPlayer> ps = new ArrayList<>();
        for (UUID id : eligible) { ServerPlayer p = server.getPlayerList().getPlayer(id); if (p != null && !p.isSpectator()) ps.add(p); }
        if (ps.isEmpty()) { phase = Phase.IDLE; return; }

        special = wantSpecial || rnd.nextDouble() < cfg.specialWaveChance;
        participants.clear(); eliminated.clear(); creatures.clear(); applied.clear();
        for (ServerPlayer p : ps) participants.add(p.getUUID());

        int sCount = special ? cfg.specialSaviourCount : cfg.normalSaviourCount;
        int nCount = special ? cfg.specialNightmareCount : cfg.normalNightmareCount;
        List<Role> sPool = rolesOf(Team.SAVIOUR), nPool = rolesOf(Team.NIGHTMARE);
        sLead = sPool.get(rnd.nextInt(sPool.size())); nLead = nPool.get(rnd.nextInt(nPool.size()));
        sRoster = roster(Team.SAVIOUR, sLead, sCount); nRoster = roster(Team.NIGHTMARE, nLead, nCount);

        ServerLevel ow = server.overworld();
        if (cfg.forceFullMoon) McCompat.setFullMoonMidnight(server, ow);
        McCompat.setDaylightCycle(server, false);
        store.daylightFrozenByUs = true; store.save();

        search = new SpotSearch(ow, cfg, ps.get(0).blockPosition(), nRoster.size(), p -> participants.contains(p.getUUID()));

        // the wheels slow down like real wheels, then land on the lead creatures
        wheelTotal = cfg.wheelSeconds * 20; wheelTicks = 0; nextFlip = 0; searchWait = 0; flipTicks.clear();
        for (int t = 0, i = 0; t < wheelTotal - 20; i++) { flipTicks.add(t); t += 2 + (i * i) / 5; }
        sStart = Math.floorMod(sPool.indexOf(sLead) - (flipTicks.size() - 1), sPool.size());
        nStart = Math.floorMod(nPool.indexOf(nLead) - (flipTicks.size() - 1), nPool.size());
        phase = Phase.WHEEL;

        broadcast(Component.literal(special
                ? "THE NIGHT IS UNSKIPPABLE. Ten nightmares hunt a single saviour..."
                : "The night is unskippable. The wheels are turning...").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        for (ServerPlayer p : ps) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 12, 4));
            McCompat.soundTo(server, p, "nightmare_night:wheel.spin", 1f, 1f);
        }
    }

    // =============================================================== main tick
    public void tick() {
        now++;
        switch (phase) {
            case IDLE -> idleTick();
            case VOTING -> {
                if (--voteTicks <= 0) resolveVote(true);
                else if (voteTicks % 20 == 0) for (UUID id : eligible) {
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p != null) p.displayClientMessage(Component.literal("Nightmare vote  " + accepts.size() + "/" + eligible.size() + " accepted  (" + voteTicks / 20 + "s)").withStyle(ChatFormatting.RED), true);
                }
            }
            case WHEEL -> wheelTick();
            case RUNNING -> runTick();
            case ENDING -> { if (--endTicks <= 0) endEvent(); }
        }
    }

    private void idleTick() {
        if (!cfg.randomNightEnabled || now % 20 != 0) return;
        long dt = McCompat.dayTime(server.overworld());
        long day = dt / 24000L, tod = dt % 24000L;
        if (tod >= 13000 && tod < 13200 && day != lastRolledDay) {
            lastRolledDay = day;
            if (rnd.nextDouble() < cfg.randomNightChancePerNight) startVote(false, false);
        }
    }

    private void wheelTick() {
        wheelTicks++;
        if (search != null && !search.done()) search.tick();

        List<Role> sPool = rolesOf(Team.SAVIOUR), nPool = rolesOf(Team.NIGHTMARE);
        while (nextFlip < flipTicks.size() && flipTicks.get(nextFlip) <= wheelTicks) {
            int k = nextFlip++;
            boolean last = k == flipTicks.size() - 1;
            Role s = sPool.get((sStart + k) % sPool.size()), n = nPool.get((nStart + k) % nPool.size());
            Component title = Component.literal("SAVIOUR  \u25C0 " + s.display.toUpperCase(Locale.ROOT) + " \u25B6").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            Component sub = Component.literal("NIGHTMARE  \u25C0 " + n.display.toUpperCase(Locale.ROOT) + " \u25B6").withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
            for (UUID id : participants) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null) continue;
                p.connection.send(new ClientboundSetTitleTextPacket(title));
                p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
                McCompat.soundTo(server, p, last ? "nightmare_night:wheel.reveal" : "nightmare_night:wheel.tick", 1f, last ? 1f : 0.8f + 0.04f * k);
            }
        }

        if (wheelTicks < wheelTotal) return;
        if (search == null || !search.done()) {
            if (++searchWait % 20 == 0) actionbarAll("The nightmare is finding its way...");
            if (searchWait > 20 * 40) abort("Could not find safe nightmare grounds.");
            return;
        }
        if (search.failed) { abort("Could not find safe nightmare grounds. Try again later."); return; }
        deploy();
    }

    private void abort(String why) {
        broadcast(Component.literal("Nightmare Night cancelled: " + why).withStyle(ChatFormatting.RED));
        endEvent();
    }

    // =============================================================== teleport + spawn
    private void deploy() {
        ServerLevel ow = server.overworld();
        // 1) persist return points BEFORE moving anyone
        for (UUID id : participants) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            ReturnStore.Entry e = new ReturnStore.Entry();
            e.dim = McCompat.dimName((ServerLevel) p.level());
            e.x = p.getX(); e.y = p.getY(); e.z = p.getZ(); e.yaw = p.getYRot(); e.pitch = p.getXRot();
            e.gameMode = p.gameMode.getGameModeForPlayer().getName();
            store.players.put(id.toString(), e);
        }
        store.save();

        bar = new ServerBossEvent(Component.literal("NIGHTMARES LEFT"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

        // 2) players: all together at the base
        int buff = special ? cfg.specialPlayerBuffSeconds : cfg.normalPlayerBuffSeconds;
        for (UUID id : participants) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) { eliminated.add(id); continue; }
            BlockPos spot = search.scatterNear(search.base, 6);
            p.stopRiding();
            p.setGameMode(GameType.SURVIVAL);
            McCompat.tp(p, ow, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
            p.setHealth(p.getMaxHealth()); p.getFoodData().setFoodLevel(20);
            if (buff > 0) { Set<Holder<MobEffect>> t = new HashSet<>(); Abilities.allyBuffs(p, buff, t); applied.put(id, t); }
            bar.addPlayer(p);
        }
        // 3) creatures: saviours around the base, nightmares scattered in the forest
        for (Role r : sRoster) spawnCreature(ow, search.scatterNear(search.base, 5), r, true);
        for (int i = 0; i < nRoster.size() && i < search.far.size(); i++) spawnCreature(ow, search.far.get(i), nRoster.get(i), false);

        phase = Phase.RUNNING; runTicks = 0;
        broadcast(Component.literal("Saviours: " + names(sRoster)).withStyle(ChatFormatting.AQUA));
        broadcast(Component.literal("Nightmares: " + names(nRoster)).withStyle(ChatFormatting.RED));
        broadcast(Component.literal("Survive until dawn (" + cfg.eventDurationSeconds / 60 + " min)... or banish every nightmare.").withStyle(ChatFormatting.DARK_RED));
        for (UUID id : participants) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(special ? "10 vs 1" : "SURVIVE").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(nightmaresLeft() + " nightmares are loose").withStyle(ChatFormatting.GRAY)));
        }
        updateBar();
    }

    private static String names(List<Role> l) {
        Map<Role, Integer> m = new LinkedHashMap<>();
        for (Role r : l) m.merge(r, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        for (var e : m.entrySet()) { if (sb.length() > 0) sb.append(", "); sb.append(e.getKey().display); if (e.getValue() > 1) sb.append(" x").append(e.getValue()); }
        return sb.toString();
    }

    private void spawnCreature(ServerLevel lvl, BlockPos pos, Role r, boolean saviour) {
        EntityType<? extends Mob> type = switch (r.mobKind) {
            case HUSK -> EntityType.HUSK;
            case VEX -> EntityType.VEX;
            default -> EntityType.ZOMBIE;
        };
        Mob m = type.spawn(lvl, pos, EntitySpawnReason.EVENT);
        if (m == null) { NightmareNight.LOG.warn("Could not spawn {}", r); return; }
        boolean powered = special && saviour;
        if (m instanceof Zombie z) z.setBaby(false);

        double hp = saviour ? cfg.saviourHealth * (powered ? cfg.poweredMultiplier : 1) : cfg.nightmareHealth;
        double dmg = saviour ? cfg.saviourDamage * (powered ? 1.5 : 1) : cfg.nightmareDamage;
        double spd = saviour ? cfg.saviourSpeed : cfg.nightmareSpeed;
        attr(m, Attributes.MAX_HEALTH, hp);
        attr(m, Attributes.ATTACK_DAMAGE, dmg);
        attr(m, Attributes.MOVEMENT_SPEED, spd);
        attr(m, Attributes.FOLLOW_RANGE, 64);
        attr(m, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
        // hitbox follows the model: vex is tiny, so it needs a larger factor
        attr(m, Attributes.SCALE, r.mobKind == Role.MobKind.VEX ? r.scale * 2.0 : r.scale);
        m.setHealth(m.getMaxHealth());

        m.setCustomName(Component.literal(r.display + (saviour ? " (saviour)" : "")).withStyle(saviour ? ChatFormatting.AQUA : r.color));
        m.setCustomNameVisible(cfg.showNames);
        m.setPersistenceRequired();
        m.setCanPickUpLoot(false);
        m.setSilent(true);
        m.addTag("nn_mob");
        m.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, false, false, false));   // the parts ARE the body
        m.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false, false));
        Abilities.passives(m, r, powered, new HashSet<>());

        Creature c = new Creature(m.getUUID(), r, saviour, powered);
        creatures.put(m.getUUID(), c);
        c.spawnParts(server, lvl, m, cfg);
        c.nextAbilityAt = now + 100;
    }

    private static void attr(Mob m, Holder<Attribute> a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    // =============================================================== running
    private Mob baseOf(Creature c) {
        for (ServerLevel l : server.getAllLevels()) { Entity e = l.getEntity(c.baseId); if (e instanceof Mob m) return m; }
        return null;
    }

    private void runTick() {
        runTicks++;
        if (runTicks % Creature.STEP == 0) {
            for (Creature c : creatures.values()) {
                if (!c.alive) continue;
                Mob m = baseOf(c);
                if (m != null && m.isAlive()) c.tick(server, (ServerLevel) m.level(), m, now, cfg);
            }
        }
        if (runTicks % 10 == 0) creatureAi();
        if (runTicks % 20 != 0) return;
        ambience();
        updateBar();
        int left = cfg.eventDurationSeconds - runTicks / 20;
        if (playersLeft() == 0) finish("The nightmares have won. Nobody saw the dawn.");
        else if (nightmaresLeft() == 0) finish("Every nightmare is banished. You win!");
        else if (left <= 0) finish("Dawn breaks. You survived the night!");
    }

    private void creatureAi() {
        for (Creature c : creatures.values()) {
            if (!c.alive) continue;
            Mob m = baseOf(c);
            if (m == null || !m.isAlive()) continue;
            LivingEntity target = null; double best = Double.MAX_VALUE;
            double range = c.saviour ? 48 : 64;
            for (LivingEntity e : enemiesNear(m, range)) {
                double d = e.distanceToSqr(m);
                if (d < best) { best = d; target = e; }
            }
            if (target != null) {
                m.setTarget(target);
                if (now >= c.nextAbilityAt && best < 100 && Abilities.use(this, (ServerLevel) m.level(), m, c.role)) {
                    c.nextAbilityAt = now + c.role.cooldownSeconds * 20L;
                    c.castTicks = 15;
                }
            } else if (c.saviour) {
                m.setTarget(null);
                ServerPlayer near = null; double nd = Double.MAX_VALUE;
                for (UUID id : participants) {
                    if (eliminated.contains(id)) continue;
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p == null || p.level() != m.level()) continue;
                    double d = p.distanceToSqr(m);
                    if (d < nd) { nd = d; near = p; }
                }
                if (near != null && nd > 9 * 9) m.getNavigation().moveTo(near, 1.15);
            }
        }
    }

    private void updateBar() {
        if (bar == null) return;
        int left = Math.max(0, cfg.eventDurationSeconds - runTicks / 20);
        bar.setName(Component.literal("NIGHTMARES LEFT  " + nightmaresLeft() + "   \u00B7   saviours " + saviourCount()
                + "   \u00B7   dawn in " + left / 60 + ":" + String.format("%02d", left % 60)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        bar.setProgress(Math.max(0f, Math.min(1f, (float) left / Math.max(1, cfg.eventDurationSeconds))));
    }

    private void ambience() {
        for (UUID id : participants) {
            if (eliminated.contains(id)) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            double nearest = Double.MAX_VALUE;
            for (LivingEntity e : enemiesNear(p, 32)) nearest = Math.min(nearest, e.distanceTo(p));
            if (nearest < 32 && runTicks % 40 == 0) McCompat.soundTo(server, p, "nightmare_night:ambient.heartbeat", 1f, (float) (1.6 - nearest / 32.0));
            else if (runTicks % 300 == 0 && rnd.nextInt(2) == 0) McCompat.soundTo(server, p, "nightmare_night:ambient.whisper", 0.8f, 0.8f + rnd.nextFloat() * 0.4f);
        }
    }

    // =============================================================== deaths / damage / disconnects
    /** @return false to cancel the death (players become spectators instead). */
    public boolean allowDeath(LivingEntity e) {
        if (!(e instanceof ServerPlayer p)) return true;
        if (phase != Phase.RUNNING || !participants.contains(p.getUUID()) || eliminated.contains(p.getUUID())) return true;
        eliminated.add(p.getUUID());
        p.setHealth(p.getMaxHealth());
        p.setGameMode(GameType.SPECTATOR);
        broadcast(Component.literal(p.getName().getString() + " has fallen. " + playersLeft() + " left.").withStyle(ChatFormatting.DARK_RED));
        updateBar();
        return false;
    }

    /** Friendly fire off: players and saviours never hurt each other; nightmares don't hurt nightmares. */
    public boolean allowDamage(LivingEntity victim, DamageSource src) {
        if (!isActive()) return true;
        Entity a = src.getEntity();
        if (!(a instanceof LivingEntity attacker)) return true;
        Team at = teamOf(attacker), vt = teamOf(victim);
        return at == null || vt == null || at != vt;
    }

    public void onMobDeath(LivingEntity e) {
        Creature c = creatures.get(e.getUUID());
        if (c == null || !c.alive) return;
        c.alive = false;
        c.remove(server);
        broadcast(Component.literal(c.role.display + (c.saviour ? " (saviour) has fallen." : " has been banished. " + nightmaresLeft() + " left."))
                .withStyle(c.saviour ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        updateBar();
    }

    public void onEntityRemoved(Entity e) {
        Creature c = creatures.get(e.getUUID());
        if (c != null && c.alive && e.isRemoved() && e.getRemovalReason() != null && e.getRemovalReason().shouldDestroy()) {
            c.alive = false; c.remove(server);
        }
    }

    public void onDisconnect(ServerPlayer p) {
        if (phase == Phase.VOTING && eligible.remove(p.getUUID())) { accepts.remove(p.getUUID()); ignores.remove(p.getUUID()); resolveVote(false); return; }
        if (!participants.contains(p.getUUID()) || eliminated.contains(p.getUUID())) return;
        if (phase == Phase.WHEEL) { participants.remove(p.getUUID()); return; }
        eliminated.add(p.getUUID());
        broadcast(Component.literal(p.getName().getString() + " fled the nightmare (disconnected).").withStyle(ChatFormatting.DARK_GRAY));
        // return point stays in the state file; onJoin() sends them home.
    }

    public void onJoin(ServerPlayer p) {
        if (store.players.containsKey(p.getUUID().toString())) {
            eliminated.add(p.getUUID());
            server.execute(() -> restore(p));
        }
    }

    // =============================================================== end / cleanup
    private void finish(String line) {
        broadcast(Component.literal(line).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (UUID id : participants) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(line).withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Returning you home...").withStyle(ChatFormatting.GRAY)));
        }
        phase = Phase.ENDING; endTicks = 100;
    }

    public void forceStop() { if (phase != Phase.IDLE) { broadcast(Component.literal("Nightmare Night was stopped by an admin.").withStyle(ChatFormatting.RED)); endEvent(); } }
    public void shutdown() { if (phase != Phase.IDLE) endEvent(); }

    private void endEvent() {
        for (UUID id : new ArrayList<>(participants)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) restore(p);
        }
        for (Creature c : creatures.values()) {
            c.remove(server);
            Entity e = null;
            for (ServerLevel l : server.getAllLevels()) { e = l.getEntity(c.baseId); if (e != null) break; }
            if (e != null) e.discard();
        }
        if (bar != null) { bar.removeAllPlayers(); bar = null; }

        McCompat.setDaylightCycle(server, true);
        store.daylightFrozenByUs = false; store.save();

        participants.clear(); eliminated.clear(); creatures.clear(); applied.clear();
        eligible.clear(); accepts.clear(); ignores.clear();
        search = null; special = false; phase = Phase.IDLE; lastEndedAt = now;
    }

    /** Sends one player home from the state file (safe-position checked) and clears event buffs. */
    public void restore(ServerPlayer p) {
        Set<Holder<MobEffect>> eff = applied.remove(p.getUUID());
        if (eff != null) for (Holder<MobEffect> e : eff) p.removeEffect(e);
        ReturnStore.Entry e = store.players.remove(p.getUUID().toString());
        if (e == null) { store.save(); return; }

        ServerLevel lvl = McCompat.levelByName(server, e.dim);
        BlockPos want = BlockPos.containing(e.x, e.y, e.z);
        BlockPos safe = findSafeReturn(lvl, want);
        boolean exact = safe.equals(want);
        p.stopRiding();
        McCompat.tp(p, lvl, exact ? e.x : safe.getX() + 0.5, safe.getY(), exact ? e.z : safe.getZ() + 0.5, e.yaw, e.pitch);
        p.setGameMode(GameType.byName(e.gameMode, GameType.SURVIVAL));
        p.fallDistance = 0;
        if (!exact) {
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4));
            p.sendSystemMessage(Component.literal("Your original spot was no longer safe, so you were moved a little.").withStyle(ChatFormatting.GRAY));
        }
        store.save();
    }

    private BlockPos findSafeReturn(ServerLevel lvl, BlockPos want) {
        if (SpotSearch.isSafeStanding(lvl, want)) return want;
        for (int dy = 1; dy <= 24; dy++) {
            if (SpotSearch.isSafeStanding(lvl, want.above(dy))) return want.above(dy);
            if (dy <= 12 && SpotSearch.isSafeStanding(lvl, want.below(dy))) return want.below(dy);
        }
        if (lvl == server.overworld()) {
            for (int r = 1; r <= 8; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                int x = want.getX() + dx, z = want.getZ() + dz;
                BlockPos c = new BlockPos(x, lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (SpotSearch.isSafeStanding(lvl, c)) return c;
            }
        }
        ServerLevel ow = server.overworld();
        return new BlockPos(want.getX(), ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, want.getX(), want.getZ()), want.getZ());
    }

    /** Server start: if a previous run died mid-event, undo global side effects. Players are fixed in onJoin. */
    public void recoverAfterCrash() {
        if (store.daylightFrozenByUs) {
            McCompat.setDaylightCycle(server, true);
            store.daylightFrozenByUs = false; store.save();
            NightmareNight.LOG.warn("Recovered from an unclean shutdown: re-enabled the daylight cycle.");
        }
        if (!store.players.isEmpty())
            NightmareNight.LOG.warn("{} player(s) still need returning; they will be sent home when they next join.", store.players.size());
    }

    // =============================================================== helpers
    private void broadcast(Component c) { server.getPlayerList().broadcastSystemMessage(c, false); }
    private void actionbarAll(String s) {
        for (UUID id : participants) { ServerPlayer p = server.getPlayerList().getPlayer(id); if (p != null) p.displayClientMessage(Component.literal(s).withStyle(ChatFormatting.DARK_RED), true); }
    }
}
