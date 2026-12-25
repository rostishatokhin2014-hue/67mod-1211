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
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = ZeroToKnife.MODID)
public class QuestEvents {
    private static String pendingMessage = null;

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        try {
            run(event.getServer(), false);
        } catch (Exception e) {
            System.err.println("[zero_to_knife] Не удалось создать квесты: " + e);
            e.printStackTrace();
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (pendingMessage != null && event.getEntity() instanceof ServerPlayer player) {
            player.sendSystemMessage(Component.literal(pendingMessage));
            pendingMessage = null;
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("zerotoknife")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("regenerate").executes(ctx -> {
                    MinecraftServer server = ctx.getSource().getServer();
                    try {
                        QuestGenerator.Result r = run(server, true);
                        ctx.getSource().sendSuccess(() -> Component.literal(
                            "Квесты пересозданы: " + r.quests() + " заданий по " + r.mods() + " модам"), true);
                    } catch (Exception e) {
                        ctx.getSource().sendFailure(Component.literal("Ошибка: " + e));
                    }
                    return Command.SINGLE_SUCCESS;
                }))
        );
    }

    /** Создаёт датапак с квестами для этого мира (или пересоздаёт, если набор модов изменился). */
    static QuestGenerator.Result run(MinecraftServer server, boolean force) throws IOException {
        Path packDir = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(QuestGenerator.PACK_NAME);
        Path state = server.getWorldPath(LevelResource.ROOT).resolve("zero_to_knife.state");
        String signature = QuestGenerator.signature();

        if (!force && Files.exists(packDir) && Files.exists(state)
            && Files.readString(state, StandardCharsets.UTF_8).trim().equals(signature)) {
            return null; // для этого мира всё уже построено
        }

        QuestGenerator.Result result = QuestGenerator.generate(server, packDir);
        Files.writeString(state, signature, StandardCharsets.UTF_8);

        // Включаем датапак и перезагружаем ресурсы, чтобы достижения появились сразу
        PackRepository repo = server.getPackRepository();
        repo.reload();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        String id = "file/" + QuestGenerator.PACK_NAME;
        if (!selected.contains(id)) selected.add(id);
        server.reloadResources(selected);

        pendingMessage = "§6[От бомжа до ножа]§r Создано " + result.quests() + " заданий по "
            + result.mods() + " модам. Открой окно достижений (клавиша L).";
        return result;
    }
}
