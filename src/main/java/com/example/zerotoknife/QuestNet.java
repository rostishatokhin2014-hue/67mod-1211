package com.example.zerotoknife;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = ZeroToKnife.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class QuestNet {
    public record Chunk(int total, int offset, List<Quest> list) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ZeroToKnife.MODID, "chunk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeVarInt(p.total);
                b.writeVarInt(p.offset);
                b.writeVarInt(p.list.size());
                for (Quest q : p.list) q.write(b);
            },
            b -> {
                int total = b.readVarInt();
                int off = b.readVarInt();
                int n = b.readVarInt();
                List<Quest> l = new ArrayList<>(n);
                for (int i = 0; i < n; i++) l.add(Quest.read(b));
                return new Chunk(total, off, l);
            });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Progress(long[] bits) implements CustomPacketPayload {
        public static final Type<Progress> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ZeroToKnife.MODID, "progress"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Progress> CODEC = StreamCodec.of(
            (b, p) -> b.writeLongArray(p.bits),
            b -> new Progress(b.readLongArray()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Chunk.TYPE, Chunk.CODEC, (p, ctx) -> ClientQuests.onChunk(p));
        r.playToClient(Progress.TYPE, Progress.CODEC, (p, ctx) -> ClientQuests.onProgress(p.bits()));
    }

    public static void sendAll(ServerPlayer player) {
        List<Quest> all = QuestManager.quests;
        int step = 300;
        if (all.isEmpty()) {
            PacketDistributor.sendToPlayer(player, new Chunk(0, 0, List.of()));
        }
        for (int off = 0; off < all.size(); off += step) {
            PacketDistributor.sendToPlayer(player, new Chunk(all.size(), off, all.subList(off, Math.min(all.size(), off + step))));
        }
        sendProgress(player);
    }

    public static void sendProgress(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new Progress(QuestManager.progressBits(player)));
    }
}
