package com.example.zerotoknife.client;

import com.example.zerotoknife.ClientQuests;
import com.example.zerotoknife.ZeroToKnife;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Кнопка достижений (L) теперь открывает наше окно квестов. */
@EventBusSubscriber(modid = ZeroToKnife.MODID, value = Dist.CLIENT)
public class ClientEvents {
    @SubscribeEvent
    public static void onOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof AdvancementsScreen && !ClientQuests.quests.isEmpty()) {
            event.setNewScreen(new QuestScreen());
        }
    }
}
