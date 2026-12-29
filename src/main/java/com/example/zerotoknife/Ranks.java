package com.example.zerotoknife;

import net.minecraft.ChatFormatting;

public final class Ranks {
    public static final String[] NAMES = {"Бомж", "Бродяга", "Подсобник", "Работяга", "Мастеровой",
        "Умелец", "Мастер", "Эксперт", "Легенда", "Нож"};
    public static final ChatFormatting[] COLORS = {ChatFormatting.GRAY, ChatFormatting.WHITE, ChatFormatting.GREEN,
        ChatFormatting.DARK_GREEN, ChatFormatting.AQUA, ChatFormatting.BLUE, ChatFormatting.GOLD,
        ChatFormatting.RED, ChatFormatting.LIGHT_PURPLE, ChatFormatting.DARK_RED};
    public static final String[] HOW = {"скрафти на верстаке", "переплавь в печи", "переплавь в плавильне",
        "приготовь в коптильне", "приготовь на костре", "распили на камнерезе", "создай на кузнечном столе",
        "создай особым способом"};

    private Ranks() {}

    public static int nameIdx(int rank, int ranks) {
        if (ranks <= 1) return 0;
        return (int) Math.round(rank * 9.0 / (ranks - 1));
    }

    /** 0 = задание, 1 = цель, 2 = испытание */
    public static int frame(int rank, int ranks) {
        double f = ranks <= 1 ? 0 : (double) rank / (ranks - 1);
        if (f >= 0.85) return 2;
        if (f >= 0.6) return 1;
        return 0;
    }
}
