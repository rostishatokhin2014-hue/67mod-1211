package com.example.zerotoknife.client;

import com.example.zerotoknife.ClientQuests;
import com.example.zerotoknife.ZeroToKnife;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

public class ClientEvents {
    public static final KeyMapping KEY = new KeyMapping("Квесты (От бомжа до ножа)", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_K, "Zero To Knife");

    @EventBusSubscriber(modid = ZeroToKnife.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(KEY);
        }
    }

    @EventBusSubscriber(modid = ZeroToKnife.MODID, value = Dist.CLIENT)
    public static class GameBus {
        @SubscribeEvent
        public static void onOpening(ScreenEvent.Opening event) {
            if (event.getNewScreen() instanceof AdvancementsScreen && !ClientQuests.quests.isEmpty()) {
                event.setNewScreen(new QuestScreen());
            }
        }

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) {
                if (mc.player == null || mc.screen != null) continue;
                if (ClientQuests.quests.isEmpty()) {
                    mc.player.displayClientMessage(Component.literal("§6[Квесты]§r Квесты не получены от сервера"), false);
                } else {
                    mc.setScreen(new QuestScreen());
                }
            }
        }
    }
}
