package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;

import java.util.Map;
import java.util.WeakHashMap;

public class Mod67 implements ModInitializer {

    // Сколько градусов подряд нужно "дёрнуть" камеру вверх, чтобы сработало
    private static final float SWING_THRESHOLD = 50f;
    // Пауза между срабатываниями (тиков), 40 = 2 секунды
    private static final int COOLDOWN_TICKS = 40;
    private static final int COW_COUNT = 5;

    private static class State {
        float lastPitch;
        float swing;
        int cooldown;
        boolean initialized;
    }

    private final Map<ServerPlayer, State> states = new WeakHashMap<>();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tick(player);
            }
        });
    }

    private void tick(ServerPlayer player) {
        State s = states.computeIfAbsent(player, p -> new State());
        float pitch = player.getXRot(); // вверх = отрицательные значения

        if (!s.initialized) {
            s.lastPitch = pitch;
            s.initialized = true;
            return;
        }

        if (s.cooldown > 0) s.cooldown--;

        float delta = s.lastPitch - pitch; // положительное = камера пошла вверх
        s.lastPitch = pitch;

        // Только в прыжке / в воздухе
        if (player.onGround()) {
            s.swing = 0;
            return;
        }

        if (delta > 0) {
            s.swing += delta;
        } else {
            s.swing = 0;
        }

        if (s.swing >= SWING_THRESHOLD && s.cooldown == 0) {
            s.swing = 0;
            s.cooldown = COOLDOWN_TICKS;
            spawnCows(player);
        }
    }

    private void spawnCows(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();

        for (int i = 0; i < COW_COUNT; i++) {
            double angle = 2 * Math.PI * i / COW_COUNT;
            double x = player.getX() + Math.cos(angle) * 2;
            double z = player.getZ() + Math.sin(angle) * 2;

            Cow cow = EntityType.COW.create(level);
            if (cow == null) continue;

            cow.moveTo(x, player.getY(), z, level.random.nextFloat() * 360f, 0f);
            cow.setCustomName(Component.literal("67"));
            cow.setCustomNameVisible(true);
            level.addFreshEntity(cow);
        }
    }
}
