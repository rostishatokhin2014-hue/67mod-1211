package com.example.zerotoknife;

import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@EventBusSubscriber(modid = ZeroToKnife.MODID)
public class QuestEvents {
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        try {
            QuestManager.rebuild(server);
        } catch (Throwable e) {
            System.err.println("[zero_to_knife] Не удалось создать квесты: " + e);
            e.printStackTrace();
        }
        removeOldDatapack(server);
    }

    /** Убираем датапак со старой версии мода (ванильные достижения больше не используются). */
    private static void removeOldDatapack(MinecraftServer server) {
        try {
            Path dir = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("zero_to_knife_quests");
            if (!Files.exists(dir)) return;
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) Files.delete(p);
            }
            PackRepository repo = server.getPackRepository();
            repo.reload();
            List<String> selected = new ArrayList<>(repo.getSelectedIds());
            selected.remove("file/zero_to_knife_quests");
            server.reloadResources(selected);
        } catch (IOException | RuntimeException e) {
            System.err.println("[zero_to_knife] Не удалось убрать старый датапак: " + e);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            if (QuestManager.quests.isEmpty() && QuestManager.error == null) QuestManager.rebuild(p.server);
            QuestNet.sendAll(p);
            p.sendSystemMessage(Component.literal(QuestManager.quests.isEmpty()
                ? "§6[Квесты]§r §cне созданы: " + QuestManager.error
                : "§6[Квесты]§r Создано заданий: " + QuestManager.quests.size() + ". Открыть: клавиша K (или L)."));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 0) QuestManager.scan(p);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p) {
            QuestManager.killed(p, event.getEntity().getType());
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("zerotoknife")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("regenerate").executes(ctx -> {
                    MinecraftServer server = ctx.getSource().getServer();
                    QuestManager.rebuild(server);
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) QuestNet.sendAll(p);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "Квесты пересозданы: " + QuestManager.quests.size() + " заданий"), true);
                    return Command.SINGLE_SUCCESS;
                }))
        );
    }
}
