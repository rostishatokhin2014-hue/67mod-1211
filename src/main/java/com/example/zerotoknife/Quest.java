package com.example.zerotoknife;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** kind: 0 корень, 1 этап (ранг), 2 предмет, 3 моб. parent: индекс в списке, -1 у корня. */
public record Quest(int kind, String target, int parent, int rank, int ranks, String mod, int hp, int how, List<String> ing) {
    public String key() {
        return kind == 1 ? "m:" + rank : kind + ":" + target;
    }

    public int ni() {
        return Ranks.nameIdx(rank, ranks);
    }

    public void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(kind);
        b.writeUtf(target);
        b.writeVarInt(parent + 1);
        b.writeVarInt(rank);
        b.writeVarInt(ranks);
        b.writeUtf(mod);
        b.writeVarInt(hp);
        b.writeVarInt(how);
        b.writeVarInt(ing.size());
        for (String s : ing) b.writeUtf(s);
    }

    public static Quest read(RegistryFriendlyByteBuf b) {
        int kind = b.readVarInt();
        String target = b.readUtf();
        int parent = b.readVarInt() - 1;
        int rank = b.readVarInt();
        int ranks = b.readVarInt();
        String mod = b.readUtf();
        int hp = b.readVarInt();
        int how = b.readVarInt();
        int n = b.readVarInt();
        List<String> ing = new ArrayList<>(n);
        for (int i = 0; i < n; i++) ing.add(b.readUtf());
        return new Quest(kind, target, parent, rank, ranks, mod, hp, how, ing);
    }
}
