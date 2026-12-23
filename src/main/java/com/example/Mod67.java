package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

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
    // Прыжок камеры вверх -> 5 коров
    private static final float SWING_THRESHOLD = 50f;
    private static final int COOLDOWN_TICKS = 40;
    private static final int COW_COUNT = 5;

    // Сообщение "67" в чате -> мобы танцуют
    private static final double DANCE_RADIUS = 15.0;
    private static final int DANCE_TICKS = 140; // 7 секунд
    private static final int BEAT = 6;          // смена "6" / "7" каждые 6 тиков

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
        final Component oldName;
        final boolean oldNameVisible;
        final ItemStack oldMain;
        final ItemStack oldOff;

        Dance(Mob mob) {
            this.mob = mob;
            this.oldName = mob.getCustomName();
            this.oldNameVisible = mob.isCustomNameVisible();
            this.oldMain = mob.getItemBySlot(EquipmentSlot.MAINHAND).copy();
            this.oldOff = mob.getItemBySlot(EquipmentSlot.OFFHAND).copy();
        }
    }

    private final Queue<ServerPlayer> pendingTriggers = new ConcurrentLinkedQueue<>();
    private final Map<Mob, Dance> dances = new IdentityHashMap<>();

    @Override
    public void onInitialize() {
        // Игрок написал "67" в чат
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

        ItemStack six = new ItemStack(Items.PAPER);
        six.set(DataComponents.CUSTOM_NAME, Component.literal("6"));
        ItemStack seven = new ItemStack(Items.PAPER);
        seven.set(DataComponents.CUSTOM_NAME, Component.literal("7"));

        for (Mob mob : mobs) {
            Dance existing = dances.get(mob);
            if (existing != null) {
                existing.ticksLeft = DANCE_TICKS;
                continue;
            }
            dances.put(mob, new Dance(mob));
            mob.setItemSlot(EquipmentSlot.MAINHAND, six.copy());
            mob.setItemSlot(EquipmentSlot.OFFHAND, seven.copy());
        }
    }

    private void tickDances() {
        List<Dance> finished = new ArrayList<>();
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
            boolean beatStart = elapsed % BEAT == 0;

            // Стоим на месте
            mob.getNavigation().stop();
            mob.setTarget(null);
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(0, dm.y, 0);

            // Имя над головой чередуется: 6 / 7
            mob.setCustomName(Component.literal(first ? "6" : "7"));
            mob.setCustomNameVisible(true);

            if (beatStart) {
                // Подпрыгиваем в ритм
                mob.getJumpControl().jump();
                // Машем "рукой" (у зомби, скелетов и т.п. видно)
                mob.swing(first ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
            }

            // Лошади, ослы, ламы и белые медведи встают на задние лапы
            if (mob instanceof AbstractHorse horse) {
                horse.setStanding(first);
            } else if (mob instanceof PolarBear bear) {
                bear.setStanding(first);
            }

            d.ticksLeft--;
            if (d.ticksLeft <= 0) {
                finished.add(d);
                it.remove();
            }
        }

        for (Dance d : finished) {
            Mob mob = d.mob;
            mob.setCustomName(d.oldName);
            mob.setCustomNameVisible(d.oldNameVisible);
            mob.setItemSlot(EquipmentSlot.MAINHAND, d.oldMain);
            mob.setItemSlot(EquipmentSlot.OFFHAND, d.oldOff);
            if (mob instanceof AbstractHorse horse) horse.setStanding(false);
            if (mob instanceof PolarBear bear) bear.setStanding(false);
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
