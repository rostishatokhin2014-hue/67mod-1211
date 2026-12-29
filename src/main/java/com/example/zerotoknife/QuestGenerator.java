package com.example.zerotoknife;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Строит одно общее дерево квестов по всем установленным модам: от простого к сложному. */
public final class QuestGenerator {
    private static final String NS = ZeroToKnife.MODID;
    private static final int MAX_ITEMS_TOTAL = 6000;
    private static final int MAX_MOBS_TOTAL = 1500;
    private static final int MAX_RANKS = 10;
    private static final int INF = Integer.MAX_VALUE / 2;

    private record ItemQ(Item item, String modId, String modName, int tier, ResourceLocation id) {}
    private record MobQ(EntityType<?> type, String modName, double hp, ResourceLocation id) {}

    private QuestGenerator() {}

    public static Map<String, String> installedMods() {
        Map<String, String> mods = new TreeMap<>();
        for (IModInfo info : ModList.get().getMods()) {
            String id = info.getModId();
            if (id.equals("minecraft") || id.equals("neoforge") || id.equals(NS)) continue;
            mods.put(id, info.getDisplayName());
        }
        return mods;
    }

    public static List<Quest> generate(MinecraftServer server) {
        RegistryAccess access = server.registryAccess();
        Map<String, String> mods = installedMods();

        Map<Item, List<Recipe<?>>> byResult = new HashMap<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            try {
                Recipe<?> r = holder.value();
                ItemStack res = r.getResultItem(access);
                if (res.isEmpty()) continue;
                byResult.computeIfAbsent(res.getItem(), k -> new ArrayList<>()).add(r);
            } catch (Exception ignored) {
            }
        }

        Map<Item, Integer> tier = new HashMap<>();
        Map<Item, Recipe<?>> best = new HashMap<>();
        for (Item it : BuiltInRegistries.ITEM) tier.put(it, byResult.containsKey(it) ? INF : 0);
        for (int pass = 0; pass < 40; pass++) {
            boolean changed = false;
            for (Map.Entry<Item, List<Recipe<?>>> e : byResult.entrySet()) {
                Item item = e.getKey();
                int cur = tier.getOrDefault(item, INF);
                for (Recipe<?> r : e.getValue()) {
                    int worst = 0;
                    boolean ok = true;
                    for (Ingredient ing : ingredientsOf(r)) {
                        if (ing.isEmpty()) continue;
                        int bestAlt = INF;
                        for (ItemStack s : ing.getItems()) bestAlt = Math.min(bestAlt, tier.getOrDefault(s.getItem(), INF));
                        if (bestAlt >= INF) { ok = false; break; }
                        worst = Math.max(worst, bestAlt);
                    }
                    if (!ok) continue;
                    if (worst + 1 < cur) {
                        cur = worst + 1;
                        tier.put(item, cur);
                        best.put(item, r);
                        changed = true;
                    }
                }
            }
            if (!changed) break;
        }
        for (Map.Entry<Item, Integer> e : tier.entrySet()) if (e.getValue() >= INF) e.setValue(0);

        List<ItemQ> items = new ArrayList<>();
        List<MobQ> mobs = new ArrayList<>();
        for (Map.Entry<String, String> mod : mods.entrySet()) {
            for (Item it : BuiltInRegistries.ITEM) {
                if (it == Items.AIR || it instanceof SpawnEggItem) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(it);
                if (!id.getNamespace().equals(mod.getKey())) continue;
                items.add(new ItemQ(it, mod.getKey(), mod.getValue(), tier.getOrDefault(it, 0), id));
            }
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(t);
                if (!id.getNamespace().equals(mod.getKey()) || t.getCategory() == MobCategory.MISC) continue;
                mobs.add(new MobQ(t, mod.getValue(), maxHealth(t), id));
            }
        }
        items.sort(Comparator.comparingInt(ItemQ::tier).thenComparing(ItemQ::modId).thenComparing(q -> q.id().getPath()));
        items = sample(items, MAX_ITEMS_TOTAL);
        mobs.sort(Comparator.comparingDouble(MobQ::hp).thenComparing(q -> q.id().toString()));
        mobs = sample(mobs, MAX_MOBS_TOTAL);

        int ranks = Math.max(1, Math.min(MAX_RANKS, Math.max(items.size() / 6, mobs.isEmpty() ? 1 : 3)));

        // индексы: 0 корень, 1..ranks этапы, дальше предметы, потом мобы
        Map<Item, Integer> idxOf = new HashMap<>();
        int[] rankOfItem = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            rankOfItem[i] = Math.min(ranks - 1, (int) ((long) i * ranks / Math.max(1, items.size())));
            idxOf.put(items.get(i).item(), 1 + ranks + i);
        }

        List<Quest> out = new ArrayList<>();
        out.add(new Quest(0, "", -1, 0, ranks, "", 0, 0, List.of()));
        for (int r = 0; r < ranks; r++) {
            out.add(new Quest(1, "", r == 0 ? 0 : r, r, ranks, "", 0, 0, List.of()));
        }
        for (int i = 0; i < items.size(); i++) {
            ItemQ q = items.get(i);
            int r = rankOfItem[i];
            int parent = 1 + r;
            Recipe<?> rec = best.get(q.item());
            int how = 8;
            List<String> ing = new ArrayList<>();
            if (rec != null) {
                how = howCode(rec);
                int bestTier = -1;
                for (Ingredient in : ingredientsOf(rec)) {
                    ItemStack[] opts;
                    try {
                        opts = in.getItems();
                    } catch (Exception e) {
                        continue;
                    }
                    if (opts.length == 0) continue;
                    String key = BuiltInRegistries.ITEM.getKey(opts[0].getItem()).toString();
                    if (!ing.contains(key) && ing.size() < 5) ing.add(key);
                    for (ItemStack st : opts) {
                        Integer pi = idxOf.get(st.getItem());
                        int pt = tier.getOrDefault(st.getItem(), 0);
                        if (pi != null && pt < q.tier() && pt > bestTier) {
                            bestTier = pt;
                            parent = pi;
                        }
                    }
                }
            }
            out.add(new Quest(2, q.id().toString(), parent, r, ranks, q.modName(), 0, how, ing));
        }
        for (MobQ q : mobs) {
            int r = mobRank(q.hp(), ranks);
            out.add(new Quest(3, q.id().toString(), 1 + r, r, ranks, q.modName(), (int) Math.round(q.hp()), 8, List.of()));
        }
        return out;
    }

    private static int howCode(Recipe<?> rec) {
        String type = BuiltInRegistries.RECIPE_TYPE.getKey(rec.getType()).getPath();
        return switch (type) {
            case "crafting" -> 0;
            case "smelting" -> 1;
            case "blasting" -> 2;
            case "smoking" -> 3;
            case "campfire_cooking" -> 4;
            case "stonecutting" -> 5;
            case "smithing" -> 6;
            default -> 7;
        };
    }

    private static double maxHealth(EntityType<?> type) {
        try {
            @SuppressWarnings("unchecked")
            EntityType<? extends LivingEntity> le = (EntityType<? extends LivingEntity>) type;
            if (!DefaultAttributes.hasSupplier(le)) return 20;
            return DefaultAttributes.getSupplier(le).getBaseValue(Attributes.MAX_HEALTH);
        } catch (Throwable t) {
            return 20;
        }
    }

    private static int mobRank(double hp, int ranks) {
        double score = Math.log(Math.max(1, hp) + 1) / Math.log(2);
        int r = (int) Math.floor((score - 2.0) / 8.0 * ranks);
        return Math.max(0, Math.min(ranks - 1, r));
    }

    private static List<Ingredient> ingredientsOf(Recipe<?> r) {
        try {
            return r.getIngredients();
        } catch (Exception e) {
            return List.of();
        }
    }

    private static <T> List<T> sample(List<T> sorted, int max) {
        if (sorted.size() <= max) return sorted;
        List<T> out = new ArrayList<>(max);
        double step = (double) (sorted.size() - 1) / (max - 1);
        int last = -1;
        for (int i = 0; i < max; i++) {
            int idx = (int) Math.round(i * step);
            if (idx != last) out.add(sorted.get(idx));
            last = idx;
        }
        return out;
    }
}
