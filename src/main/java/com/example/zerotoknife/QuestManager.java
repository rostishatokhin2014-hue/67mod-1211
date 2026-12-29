package com.example.zerotoknife;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class QuestManager {
    public static volatile List<Quest> quests = List.of();
    public static volatile String error = null;
    private static Map<Item, Integer> itemQuest = new HashMap<>();
    private static Map<EntityType<?>, Integer> mobQuest = new HashMap<>();

    private QuestManager() {}

    public static void rebuild(MinecraftServer server) {
        error = null;
        List<Quest> q;
        try {
            q = QuestGenerator.generate(server);
        } catch (Throwable t) {
            error = t.toString();
            t.printStackTrace();
            q = List.of();
        }
        Map<Item, Integer> im = new HashMap<>();
        Map<EntityType<?>, Integer> mm = new HashMap<>();
        for (int i = 0; i < q.size(); i++) {
            Quest x = q.get(i);
            try {
                if (x.kind() == 2) im.put(BuiltInRegistries.ITEM.get(ResourceLocation.parse(x.target())), i);
                if (x.kind() == 3) mm.put(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(x.target())), i);
            } catch (Exception ignored) {
            }
        }
        itemQuest = im;
        mobQuest = mm;
        quests = q;
    }

    public static class Saved extends SavedData {
        final Map<UUID, Set<String>> done = new HashMap<>();

        public static final SavedData.Factory<Saved> FACTORY =
            new SavedData.Factory<>(Saved::new, Saved::load, DataFixTypes.LEVEL);

        static Saved load(CompoundTag tag, HolderLookup.Provider p) {
            Saved s = new Saved();
            CompoundTag players = tag.getCompound("players");
            for (String k : players.getAllKeys()) {
                Set<String> set = new HashSet<>();
                for (Tag t : players.getList(k, Tag.TAG_STRING)) set.add(t.getAsString());
                try {
                    s.done.put(UUID.fromString(k), set);
                } catch (IllegalArgumentException ignored) {
                }
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
            CompoundTag players = new CompoundTag();
            for (Map.Entry<UUID, Set<String>> e : done.entrySet()) {
                ListTag l = new ListTag();
                for (String s : e.getValue()) l.add(StringTag.valueOf(s));
                players.put(e.getKey().toString(), l);
            }
            tag.put("players", players);
            return tag;
        }
    }

    static Saved data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Saved.FACTORY, "zero_to_knife_progress");
    }

    static Set<String> doneKeys(ServerPlayer p) {
        return data(p.server).done.computeIfAbsent(p.getUUID(), k -> new HashSet<>());
    }

    /** Битовая карта выполненного, включая производные этапы. */
    public static long[] progressBits(ServerPlayer p) {
        List<Quest> q = quests;
        Set<String> d = doneKeys(p);
        long[] bits = new long[(q.size() + 63) / 64 + 1];
        Set<Integer> rankDone = new HashSet<>();
        for (int i = 0; i < q.size(); i++) {
            Quest x = q.get(i);
            if (x.kind() == 0) set(bits, i);
            else if (x.kind() >= 2 && d.contains(x.key())) {
                set(bits, i);
                rankDone.add(x.rank());
            }
        }
        for (int i = 0; i < q.size(); i++) {
            Quest x = q.get(i);
            if (x.kind() == 1 && rankDone.contains(x.rank())) set(bits, i);
        }
        return bits;
    }

    private static void set(long[] bits, int i) {
        bits[i >> 6] |= 1L << (i & 63);
    }

    public static void complete(ServerPlayer p, int index) {
        Quest x = quests.get(index);
        if (!doneKeys(p).add(x.key())) return;
        data(p.server).setDirty();
        Component name = x.kind() == 2
            ? Component.translatable(BuiltInRegistries.ITEM.get(ResourceLocation.parse(x.target())).getDescriptionId())
            : Component.translatable(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(x.target())).getDescriptionId());
        Component msg = Component.literal("§6[Квест]§r §a✔§r ").append(name.copy().withStyle(Ranks.COLORS[x.ni()]));
        p.sendSystemMessage(msg);
        p.displayClientMessage(msg, true);
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.5f);
        QuestNet.sendProgress(p);
    }

    public static void scan(ServerPlayer p) {
        if (quests.isEmpty()) return;
        Set<String> d = doneKeys(p);
        int size = p.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            Integer idx = itemQuest.get(s.getItem());
            if (idx != null && !d.contains(quests.get(idx).key())) complete(p, idx);
        }
    }

    public static void killed(ServerPlayer p, EntityType<?> type) {
        Integer idx = mobQuest.get(type);
        if (idx != null) complete(p, idx);
    }
}
