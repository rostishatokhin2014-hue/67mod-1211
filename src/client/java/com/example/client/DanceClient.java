package com.example.client;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Клиентское хранилище: какие мобы сейчас танцуют (id -> [старт, конец] в тиках мира). */
public final class DanceClient {
    private static final Map<Integer, long[]> DANCING = new ConcurrentHashMap<>();

    private DanceClient() {}

    public static void start(int entityId, long startTick, int duration) {
        DANCING.put(entityId, new long[]{startTick, startTick + duration});
    }

    /** Сколько тиков (дробно) идёт танец, или -1, если моб не танцует. */
    public static float elapsed(LivingEntity e, float partial) {
        long[] d = DANCING.get(e.getId());
        if (d == null) return -1f;
        float now = e.level().getGameTime() + partial;
        if (now >= d[1]) {
            DANCING.remove(e.getId());
            return -1f;
        }
        return Math.max(0f, now - d[0]);
    }

    /** Плавное включение/выключение 0..1. */
    public static float intensity(LivingEntity e, float partial) {
        long[] d = DANCING.get(e.getId());
        if (d == null) return 0f;
        float now = e.level().getGameTime() + partial;
        float in = Math.min(1f, Math.max(0f, now - d[0]) / 6f);
        float out = Math.min(1f, Math.max(0f, d[1] - now) / 8f);
        return Math.min(in, out);
    }
}
