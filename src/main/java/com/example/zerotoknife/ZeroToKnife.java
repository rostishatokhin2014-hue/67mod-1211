package com.example.zerotoknife;

import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ZeroToKnife.MODID)
public class ZeroToKnife {
    public static final String MODID = "zero_to_knife";
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public ZeroToKnife(IEventBus bus) {
        // Иконки заданий: свои предметы-значки (q_N предметы, k_N мобы, m_N ранги, logo)
        for (int i = 0; i < 10; i++) {
            ITEMS.registerSimpleItem("q_" + i, new Item.Properties());
            ITEMS.registerSimpleItem("k_" + i, new Item.Properties());
            ITEMS.registerSimpleItem("m_" + i, new Item.Properties());
        }
        ITEMS.registerSimpleItem("logo", new Item.Properties());
        ITEMS.register(bus);
    }
}
