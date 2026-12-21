package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.phys.Vec3;

public class Mod67 implements ModInitializer {

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(
                Commands.literal("67").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 pos = ctx.getSource().getPosition();

                    int count = 5;
                    for (int i = 0; i < count; i++) {
                        double angle = 2 * Math.PI * i / count;
                        double x = pos.x + Math.cos(angle) * 2;
                        double z = pos.z + Math.sin(angle) * 2;

                        Cow cow = EntityType.COW.create(level);
                        if (cow == null) continue;

                        cow.moveTo(x, pos.y, z, level.random.nextFloat() * 360f, 0f);
                        cow.setCustomName(Component.literal("67"));
                        cow.setCustomNameVisible(true);
                        level.addFreshEntity(cow);
                    }
                    return 1;
                })
            )
        );
    }
}
