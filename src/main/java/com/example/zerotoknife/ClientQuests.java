package com.example.zerotoknife;

import java.util.ArrayList;
import java.util.List;

/** Данные квестов на стороне клиента (без классов, которые есть только на клиенте). */
public final class ClientQuests {
    public static volatile List<Quest> quests = new ArrayList<>();
    public static volatile long[] done = new long[0];
    public static volatile int version = 0;

    private ClientQuests() {}

    static void onChunk(QuestNet.Chunk c) {
        List<Quest> l = c.offset() == 0 ? new ArrayList<>() : new ArrayList<>(quests);
        l.addAll(c.list());
        quests = l;
        version++;
    }

    static void onProgress(long[] bits) {
        done = bits;
    }

    public static boolean isDone(int i) {
        int w = i >> 6;
        return w < done.length && (done[w] & (1L << (i & 63))) != 0;
    }
}
