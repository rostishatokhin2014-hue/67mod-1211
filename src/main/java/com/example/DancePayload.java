package com.example;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Сервер -> клиент: какие мобы сейчас танцуют и сколько тиков. */
public record DancePayload(List<Integer> ids, int duration) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<DancePayload> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mod67", "dance"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DancePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DancePayload::ids,
        ByteBufCodecs.VAR_INT, DancePayload::duration,
        DancePayload::new
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
