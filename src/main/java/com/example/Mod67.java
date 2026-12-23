package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Mod67 implements ModInitializer {

    // ===== Настройки =====
    // Рывок камеры вверх -> 5 коров
    private static final float SWING_THRESHOLD = 50f;
    private static final int COOLDOWN_TICKS = 40;
    private static final int COW_COUNT = 5;

    // Сообщение "67" в чате -> танец
    private static final double DANCE_RADIUS = 15.0;
    private static final int DANCE_TICKS = 160;   // 8 секунд
    private static final int BEAT = 6;            // полтакта в тиках (цикл 12 тиков)
    private static final int MAX_MOB_DIGITS = 14; // сколько мобов получают цифру над головой

    // Пиксельный шрифт 5x7
    private static final String[] SIX = {
        ".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."};
    private static final String[] SEVEN = {
        "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."};

    // ===== Рывок камеры =====
    private static class State {
        float lastPitch;
        float swing;
        int cooldown;
        boolean initialized;
    }

    private final Map<ServerPlayer, State> states = new WeakHashMap<>();

    // ===== Танец =====
    private static class Dance {
        final Mob mob;
        int ticksLeft = DANCE_TICKS;
        Dance(Mob mob) { this.mob = mob; }
    }

    private static class Show {
        final ServerPlayer sender;
        int ticksLeft = DANCE_TICKS;
        Show(ServerPlayer sender) { this.sender = sender; }
    }

    private final Queue<ServerPlayer> pendingTriggers = new ConcurrentLinkedQueue<>();
    private final Map<Mob, Dance> dances = new IdentityHashMap<>();
    private final List<Show> shows = new ArrayList<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(DancePayload.TYPE, DancePayload.CODEC);

        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            String text = message.signedContent();
            if (text != null && text.trim().equals("67")) {
                pendingTriggers.add(sender);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerPlayer trigger;
            while ((trigger = pendingTriggers.poll()) != null) {
                startDance(trigger);
            }
            tickDances();
            tickShows();

            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tickCameraSwing(player);
            }
        });
    }

    // ---------- Танец ----------

    private void startDance(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        List<Mob> mobs = level.getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(DANCE_RADIUS),
            m -> m.isAlive() && m.distanceTo(player) <= DANCE_RADIUS
        );

        List<Integer> ids = new ArrayList<>();
        for (Mob mob : mobs) {
            Dance existing = dances.get(mob);
            if (existing != null) {
                existing.ticksLeft = DANCE_TICKS;
            } else {
                dances.put(mob, new Dance(mob));
            }
            ids.add(mob.getId());
        }

        // Крупная "67" перед игроком (перезапускаем, если уже идёт)
        shows.removeIf(s -> s.sender == player);
        shows.add(new Show(player));

        // Сообщаем клиентам, каких мобов анимировать
        DancePayload payload = new DancePayload(ids, DANCE_TICKS);
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(player) <= 64 && ServerPlayNetworking.canSend(p, DancePayload.TYPE)) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    private void tickDances() {
        int digitsShown = 0;
        Iterator<Dance> it = dances.values().iterator();
        while (it.hasNext()) {
            Dance d = it.next();
            Mob mob = d.mob;

            if (mob.isRemoved() || !mob.isAlive()) {
                it.remove();
                continue;
            }

            int elapsed = DANCE_TICKS - d.ticksLeft;
            boolean first = (elapsed / BEAT) % 2 == 0;

            // Стоим на месте
            mob.getNavigation().stop();
            mob.setTarget(null);
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(0, dm.y, 0);

            // Подпрыгиваем в ритм
            if (elapsed % BEAT == 0) {
                mob.getJumpControl().jump();
            }

            // Лошади, ослы, ламы и белые медведи встают на дыбы по-настоящему
            if (mob instanceof AbstractHorse horse) {
                horse.setStanding(first);
            } else if (mob instanceof PolarBear bear) {
                bear.setStanding(first);
            }

            // Маленькая золотая цифра над головой
            if (elapsed % 2 == 0 && digitsShown < MAX_MOB_DIGITS) {
                digitsShown++;
                ServerLevel level = (ServerLevel) mob.level();
                Vec3 right = rightVector(nearestYaw(level, mob));
                Vec3 origin = new Vec3(mob.getX(), mob.getY() + mob.getBbHeight() + 0.5, mob.getZ());
                drawDigit(level, first ? SIX : SEVEN, origin, right, 0.1, 0.12f, 1.0f, 0.85f, 0.1f);
            }
            if (elapsed % BEAT == 0) {
                ((ServerLevel) mob.level()).sendParticles(ParticleTypes.NOTE,
                    mob.getX(), mob.getY() + mob.getBbHeight() + 0.2, mob.getZ(), 1, 0.2, 0, 0.2, 1.0);
            }

            d.ticksLeft--;
            if (d.ticksLeft <= 0) {
                if (mob instanceof AbstractHorse horse) horse.setStanding(false);
                if (mob instanceof PolarBear bear) bear.setStanding(false);
                it.remove();
            }
        }
    }

    private float nearestYaw(ServerLevel level, Mob mob) {
        ServerPlayer p = (ServerPlayer) level.getNearestPlayer(mob, 64);
        return p == null ? 0f : p.getYRot() + 180f;
    }

    // ---------- Крупная разноцветная "67" из частиц ----------

    private void tickShows() {
        Iterator<Show> it = shows.iterator();
        while (it.hasNext()) {
            Show s = it.next();
            ServerPlayer sender = s.sender;
            if (sender.isRemoved() || s.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            int elapsed = DANCE_TICKS - s.ticksLeft;
            s.ticksLeft--;
            if (elapsed % 2 != 0) continue;

            ServerLevel level = (ServerLevel) sender.level();
            float yaw = sender.getYRot();
            Vec3 forward = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
            Vec3 right = rightVector(yaw);

            // Пульсация в такт
            double pulse = 1.0 + 0.12 * Math.sin(elapsed * Math.PI / BEAT);
            double px = 0.38 * pulse;
            double bob = 0.15 * Math.abs(Math.sin(elapsed * Math.PI / BEAT));

            Vec3 center = sender.position().add(forward.scale(6.5)).add(0, 1.2 + bob, 0);
            float hue = (elapsed * 0.012f) % 1f;

            drawRainbowDigit(level, SIX, center.add(right.scale(-1.6)), right, px, hue);
            drawRainbowDigit(level, SEVEN, center.add(right.scale(1.6)), right, px, hue + 0.15f);
        }
    }

    /** Вправо от взгляда игрока с углом yaw (градусы). */
    private static Vec3 rightVector(float yaw) {
        float r = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.cos(r), 0, -Mth.sin(r));
    }

    private void drawRainbowDigit(ServerLevel level, String[] glyph, Vec3 origin, Vec3 right,
                                  double px, float hueBase) {
        for (int r = 0; r < glyph.length; r++) {
            for (int c = 0; c < 5; c++) {
                if (glyph[r].charAt(c) != '#') continue;
                double u = (c - 2) * px;
                double v = (glyph.length - 1 - r) * px;
                float hue = (hueBase + (c + r) * 0.035f) % 1f;
                int rgb = Mth.hsvToRgb(hue, 0.85f, 1.0f);
                float cr = ((rgb >> 16) & 255) / 255f;
                float cg = ((rgb >> 8) & 255) / 255f;
                float cb = (rgb & 255) / 255f;
                level.sendParticles(new DustParticleOptions(new Vector3f(cr, cg, cb), 1.7f),
                    origin.x + right.x * u, origin.y + v, origin.z + right.z * u,
                    1, 0, 0, 0, 0);
            }
        }
    }

    private void drawDigit(ServerLevel level, String[] glyph, Vec3 origin, Vec3 right, double px,
                           float unused, float cr, float cg, float cb) {
        for (int r = 0; r < glyph.length; r++) {
            for (int c = 0; c < 5; c++) {
                if (glyph[r].charAt(c) != '#') continue;
                double u = (c - 2) * px;
                double v = (glyph.length - 1 - r) * px;
                level.sendParticles(new DustParticleOptions(new Vector3f(cr, cg, cb), 0.8f),
                    origin.x + right.x * u, origin.y + v, origin.z + right.z * u,
                    1, 0, 0, 0, 0);
            }
        }
    }

    // ---------- Рывок камеры вверх -> 5 коров ----------

    private void tickCameraSwing(ServerPlayer player) {
        State s = states.computeIfAbsent(player, p -> new State());
        float pitch = player.getXRot();

        if (!s.initialized) {
            s.lastPitch = pitch;
            s.initialized = true;
            return;
        }

        if (s.cooldown > 0) s.cooldown--;

        float delta = s.lastPitch - pitch;
        s.lastPitch = pitch;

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
