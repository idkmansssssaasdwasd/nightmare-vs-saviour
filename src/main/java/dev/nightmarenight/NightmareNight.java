package dev.nightmarenight;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NightmareNight implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("NightmareNight");
    private static EventManager mgr;
    private static NNConfig cfg;
    private static ReturnStore store;

    @Override
    public void onInitialize() {
        cfg = NNConfig.load();
        store = ReturnStore.load();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            mgr = new EventManager(server, cfg, store);
            mgr.recoverAfterCrash();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { if (mgr != null) mgr.shutdown(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (mgr != null) mgr.tick(); });

        // ---- commands ----
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> {
            dispatcher.register(Commands.literal("nightmareAccept").executes(c -> vote(c.getSource(), true)));
            dispatcher.register(Commands.literal("nightmareIgnore").executes(c -> vote(c.getSource(), false)));

            LiteralArgumentBuilder<CommandSourceStack> admin = Commands.literal("nightmare").requires(McCompat::isAdmin);
            admin.then(Commands.literal("start")
                    .executes(c -> start(c.getSource(), false))
                    .then(Commands.literal("special").executes(c -> start(c.getSource(), true))));
            admin.then(Commands.literal("stop").executes(c -> { if (mgr != null) mgr.forceStop(); return 1; }));
            admin.then(Commands.literal("status").executes(c -> {
                c.getSource().sendSuccess(() -> Component.literal(mgr == null ? "not ready" : mgr.status()), false); return 1; }));
            admin.then(Commands.literal("reload").executes(c -> {
                NNConfig n = NNConfig.load();
                // copy values in place so the running manager sees them
                try { for (var f : NNConfig.class.getFields()) f.set(cfg, f.get(n)); } catch (Exception ignored) {}
                c.getSource().sendSuccess(() -> Component.literal("Config reloaded."), true); return 1; }));
            dispatcher.register(admin);
        });

        // ---- unskippable night ----
        EntitySleepEvents.ALLOW_SLEEPING.register((entity, pos) -> {
            if (mgr != null && mgr.isActive()) {
                if (entity instanceof ServerPlayer p)
                    p.displayClientMessage(Component.literal("Nightmare Night is unskippable.").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
                return Player.BedSleepingProblem.OTHER_PROBLEM;
            }
            return null;
        });

        // ---- deaths / removals ----
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> mgr == null || mgr.allowDamage(entity, source));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> mgr == null || mgr.allowDeath(entity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> { if (mgr != null) mgr.onMobDeath(entity); });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> { if (mgr != null) mgr.onEntityRemoved(entity); });
        // stray event mobs and model parts (e.g. from a crash) are removed the moment their chunk loads
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if ((entity.getTags().contains("nn_mob") || entity.getTags().contains("nn_part")) && (mgr == null || !mgr.isEventEntity(entity.getUUID())))
                world.getServer().execute(entity::discard);
        });

        // ---- join / leave ----
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> { if (mgr != null) mgr.onJoin(handler.getPlayer()); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> { if (mgr != null) mgr.onDisconnect(handler.getPlayer()); });
    }

    private static int vote(CommandSourceStack src, boolean accept) {
        try { mgr.castVote(src.getPlayerOrException(), accept); return 1; }
        catch (Exception e) { src.sendFailure(Component.literal("Only players can vote.")); return 0; }
    }

    private static int start(CommandSourceStack src, boolean special) {
        String err = mgr.startVote(special, true);
        if (err != null) { src.sendFailure(Component.literal(err)); return 0; }
        return 1;
    }
}
