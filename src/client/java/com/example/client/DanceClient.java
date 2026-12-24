package com.example.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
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

    private static final double CYCLE = 2 * Math.PI / 12.0;

    /** Руки вперёд-вверх, поочерёдно вверх/вниз (для гуманоидов). */
    public static void applyArms(HumanoidModel<?> h, DanceStateAccess d) {
        float t = d.mod67$getTime();
        if (t < 0) return;
        float k = d.mod67$getK();
        float s = Mth.sin((float) (t * CYCLE));
        h.rightArm.xRot = Mth.lerp(k, h.rightArm.xRot, -1.5f - 0.9f * s);
        h.leftArm.xRot = Mth.lerp(k, h.leftArm.xRot, -1.5f + 0.9f * s);
        h.rightArm.yRot = Mth.lerp(k, h.rightArm.yRot, 0f);
        h.leftArm.yRot = Mth.lerp(k, h.leftArm.yRot, 0f);
        h.rightArm.zRot = Mth.lerp(k, h.rightArm.zRot, 0f);
        h.leftArm.zRot = Mth.lerp(k, h.leftArm.zRot, 0f);
    }
}
