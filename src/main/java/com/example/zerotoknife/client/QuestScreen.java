package com.example.zerotoknife.client;

import com.example.zerotoknife.ClientQuests;
import com.example.zerotoknife.Quest;
import com.example.zerotoknife.Ranks;
import com.example.zerotoknife.ZeroToKnife;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

import java.util.ArrayList;
import java.util.List;

public class QuestScreen extends Screen {
    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(ZeroToKnife.MODID, "textures/gui/advancements/bg.png");
    private static final float DX = 42, DY = 34;
    private static double ox = Double.NaN, oy, zoom = 1.0;

    private List<Quest> quests;
    private int version = -1;
    private float[] nx, ny;
    private ItemStack[] icons;
    private int hover = -1;

    public QuestScreen() {
        super(Component.literal("От бомжа до ножа"));
    }

    @Override
    protected void init() {
        ensureLayout();
        int ranks = 0;
        for (Quest q : quests) if (q.kind() == 1) ranks++;
        addRenderableWidget(Button.builder(Component.literal("Начало"), b -> center(0)).bounds(8, 26, 50, 16).build());
        int w = Math.max(30, Math.min(64, (width - 80) / Math.max(1, ranks)));
        for (int r = 0; r < ranks; r++) {
            int idx = 1 + r;
            Quest q = quests.get(idx);
            String name = Ranks.NAMES[q.ni()];
            addRenderableWidget(Button.builder(Component.literal(name).withStyle(Ranks.COLORS[q.ni()]), b -> center(idx))
                .bounds(62 + r * (w + 2), 26, w, 16).build());
        }
        if (Double.isNaN(ox)) center(0);
    }

    private void center(int idx) {
        ensureLayout();
        if (idx >= nx.length) return;
        ox = width / 2.0 - nx[idx] * DX * zoom;
        oy = (height + 44) / 2.0 - ny[idx] * DY * zoom;
    }

    private void ensureLayout() {
        if (version == ClientQuests.version && nx != null) return;
        version = ClientQuests.version;
        quests = ClientQuests.quests;
        int n = quests.size();
        List<List<Integer>> kids = new ArrayList<>();
        for (int i = 0; i < n; i++) kids.add(new ArrayList<>());
        for (int i = 1; i < n; i++) {
            int p = quests.get(i).parent();
            if (p >= 0 && p < n) kids.get(p).add(i);
        }
        nx = new float[n];
        ny = new float[n];
        icons = new ItemStack[n];
        float[] leaf = {0};
        // итеративный обход, этапы-потомки идут после предметов
        place(0, 0, kids, leaf);
        for (int i = 0; i < n; i++) icons[i] = iconFor(quests.get(i));
    }

    private void place(int node, int depth, List<List<Integer>> kids, float[] leaf) {
        nx[node] = depth;
        List<Integer> c = kids.get(node);
        if (c.isEmpty()) {
            ny[node] = leaf[0]++;
            return;
        }
        c.sort((a, b) -> Integer.compare(quests.get(a).kind() == 1 ? 1 : 0, quests.get(b).kind() == 1 ? 1 : 0));
        for (int k : c) place(k, depth + 1, kids, leaf);
        ny[node] = (ny[c.get(0)] + ny[c.get(c.size() - 1)]) / 2f;
    }

    private ItemStack iconFor(Quest q) {
        try {
            if (q.kind() == 0) return stack("logo");
            if (q.kind() == 1) return stack("m_" + q.ni());
            if (q.kind() == 2) return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.target())));
            EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(q.target()));
            SpawnEggItem egg = SpawnEggItem.byId(t);
            return egg != null ? new ItemStack(egg) : stack("k_" + q.ni());
        } catch (Exception e) {
            return new ItemStack(net.minecraft.world.item.Items.BARRIER);
        }
    }

    private static ItemStack stack(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(ZeroToKnife.MODID, path)));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // фон рисуем сами в render
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        ensureLayout();
        // фон-плитка
        int off = (int) (((ox % 16) + 16) % 16), offY = (int) (((oy % 16) + 16) % 16);
        for (int y = offY - 16; y < height; y += 16) {
            for (int x = off - 16; x < width; x += 16) {
                g.blit(BG, x, y, 0, 0, 16, 16, 16, 16);
            }
        }
        int n = quests.size();
        float z = (float) zoom;
        int line = Math.max(1, Math.round(2 * z));

        // линии
        for (int i = 1; i < n; i++) {
            int p = quests.get(i).parent();
            if (p < 0) continue;
            float px = (float) (ox + nx[p] * DX * z), py = (float) (oy + ny[p] * DY * z);
            float cx = (float) (ox + nx[i] * DX * z), cy = (float) (oy + ny[i] * DY * z);
            if (Math.max(px, cx) < 0 || Math.min(px, cx) > width || Math.max(py, cy) < 0 || Math.min(py, cy) > height) continue;
            boolean d = ClientQuests.isDone(i), pd = ClientQuests.isDone(p);
            int col = d ? 0xFF3DDC84 : pd ? 0xFFB8C0D8 : 0xFF3A4260;
            int mxl = (int) ((px + cx) / 2);
            hline(g, (int) px, mxl, (int) py, line, col);
            vline(g, mxl, (int) py, (int) cy, line, col);
            hline(g, mxl, (int) cx, (int) cy, line, col);
        }

        // узлы
        hover = -1;
        float half = 13 * z;
        for (int i = 0; i < n; i++) {
            float sx = (float) (ox + nx[i] * DX * z), sy = (float) (oy + ny[i] * DY * z);
            if (sx < -20 || sx > width + 20 || sy < -20 || sy > height + 20) continue;
            Quest q = quests.get(i);
            boolean d = ClientQuests.isDone(i);
            if (Math.abs(mx - sx) <= half && Math.abs(my - sy) <= half && my > 44) hover = i;
            if (z < 0.4f) {
                int c = d ? 0xFF3DDC84 : 0xFF5A6488;
                g.fill((int) (sx - half), (int) (sy - half), (int) (sx + half), (int) (sy + half), c);
                continue;
            }
            int fr = q.kind() == 1 ? 1 : q.kind() == 0 ? 2 : Ranks.frame(q.rank(), q.ranks());
            if (q.kind() == 3 && fr == 0) fr = 1;
            String shape = fr == 0 ? "task" : fr == 1 ? "goal" : "challenge";
            ResourceLocation sprite = ResourceLocation.fromNamespaceAndPath(ZeroToKnife.MODID, "node_" + shape + (d ? "_on" : "_off"));
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            g.pose().scale(z, z, 1f);
            g.blitSprite(sprite, -13, -13, 26, 26);
            g.renderFakeItem(icons[i], -8, -8);
            if (!d) g.fill(-8, -8, 8, 8, 0x88101020);
            g.pose().popPose();
        }

        // шапка
        g.fill(0, 0, width, 44, 0xEE0B0D1A);
        g.fill(0, 44, width, 45, 0xFF2EE6C5);
        int total = 0, done = 0;
        for (int i = 0; i < n; i++) {
            if (quests.get(i).kind() >= 2) {
                total++;
                if (ClientQuests.isDone(i)) done++;
            }
        }
        g.drawString(font, Component.literal("ОТ БОМЖА ДО НОЖА").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 8, 8, 0xFFFFFF);
        g.drawString(font, "Выполнено: " + done + " / " + total, width - 8 - font.width("Выполнено: " + done + " / " + total), 8, 0xFFFFFF);
        super.render(g, mx, my, pt);

        if (hover >= 0) g.renderComponentTooltip(font, tooltip(hover), mx, my);
    }

    private static void hline(GuiGraphics g, int x1, int x2, int y, int t, int col) {
        g.fill(Math.min(x1, x2), y - t / 2, Math.max(x1, x2) + t, y - t / 2 + t, col);
    }

    private static void vline(GuiGraphics g, int x, int y1, int y2, int t, int col) {
        g.fill(x - t / 2, Math.min(y1, y2), x - t / 2 + t, Math.max(y1, y2) + t, col);
    }

    private List<Component> tooltip(int i) {
        Quest q = quests.get(i);
        List<Component> l = new ArrayList<>();
        boolean d = ClientQuests.isDone(i);
        ChatFormatting rc = Ranks.COLORS[q.ni()];
        String rn = Ranks.NAMES[q.ni()];
        if (q.kind() == 0) {
            l.add(Component.literal("От бомжа до ножа").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            l.add(Component.literal("Единое дерево квестов по всем твоим модам.").withStyle(ChatFormatting.GRAY));
            l.add(Component.literal("Двигай мышью с зажатой кнопкой, колёсико - масштаб.").withStyle(ChatFormatting.GRAY));
            return l;
        }
        if (q.kind() == 1) {
            l.add(Component.literal("Ранг: " + rn).withStyle(rc, ChatFormatting.BOLD));
            l.add(Component.literal("Как выполнить: ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("выполни любой квест этого ранга").withStyle(ChatFormatting.GRAY)));
        } else if (q.kind() == 2) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.target()));
            l.add(Component.translatable(item.getDescriptionId()).withStyle(rc, ChatFormatting.BOLD));
            if (q.how() == 8) {
                l.add(Component.literal("Как выполнить: ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal("найди или добудь в мире (рецепта нет)").withStyle(ChatFormatting.GRAY)));
            } else {
                l.add(Component.literal("Как выполнить: ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(Ranks.HOW[q.how()] + " из:").withStyle(ChatFormatting.GRAY)));
                for (String s : q.ing()) {
                    Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(s));
                    l.add(Component.literal(" • ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.translatable(it.getDescriptionId()).withStyle(ChatFormatting.WHITE)));
                }
            }
        } else {
            EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(q.target()));
            l.add(Component.translatable(t.getDescriptionId()).withStyle(rc, ChatFormatting.BOLD));
            l.add(Component.literal("Как выполнить: ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("найди и убей этого моба (здоровье " + q.hp() + ")").withStyle(ChatFormatting.GRAY)));
        }
        if (!q.mod().isEmpty()) {
            l.add(Component.literal("Мод: ").withStyle(ChatFormatting.GRAY).append(Component.literal(q.mod()).withStyle(ChatFormatting.WHITE)));
        }
        if (q.kind() >= 2) l.add(Component.literal("Ранг: ").withStyle(ChatFormatting.GRAY).append(Component.literal(rn).withStyle(rc)));
        MutableComponent st = d ? Component.literal("✔ Выполнено").withStyle(ChatFormatting.GREEN)
            : Component.literal("Не выполнено").withStyle(ChatFormatting.DARK_GRAY);
        l.add(st);
        return l;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && my > 44) {
            ox += dx;
            oy += dy;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        double old = zoom;
        zoom = Math.max(0.12, Math.min(2.5, zoom * (sy > 0 ? 1.15 : 1 / 1.15)));
        ox = mx - (mx - ox) * zoom / old;
        oy = my - (my - oy) * zoom / old;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
