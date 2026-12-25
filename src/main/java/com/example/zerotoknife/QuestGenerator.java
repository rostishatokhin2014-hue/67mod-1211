package com.example.zerotoknife;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Строит датапак с достижениями ("квестами") по всем установленным модам.
 * Предметы каждого мода выстраиваются в дерево по сложности крафта: от предметов без рецепта
 * ("голые руки") до самых сложных. Отдельные задания на убийство мобов мода.
 */
public final class QuestGenerator {
    public static final String PACK_NAME = "zero_to_knife_quests";
    private static final String NS = ZeroToKnife.MODID;
    private static final int MAX_ITEMS_PER_MOD = 100000;
    private static final int MAX_ITEMS_TOTAL = 6000;
    private static final int MAX_MOBS_PER_MOD = 100000;
    private static final int MAX_MOBS_TOTAL = 1500;
    private static final int MAX_RANKS = 10;
    private static final int INF = Integer.MAX_VALUE / 2;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    public record Result(int mods, int quests) {}

    private QuestGenerator() {}

    /** Какие моды учитываем: все, кроме игры, самого NeoForge и этого мода. */
    public static Map<String, String> installedMods() {
        Map<String, String> mods = new TreeMap<>();
        for (IModInfo info : ModList.get().getMods()) {
            String id = info.getModId();
            if (id.equals("minecraft") || id.equals("neoforge") || id.equals(NS)) continue;
            mods.put(id, info.getDisplayName());
        }
        return mods;
    }

    /** Подпись набора модов: если изменилась, квесты строятся заново. */
    public static String signature() {
        return "v3|" + String.join(",", installedMods().keySet())
            + "|" + BuiltInRegistries.ITEM.size() + "|" + BuiltInRegistries.ENTITY_TYPE.size();
    }

    private record ItemQ(Item item, String modId, String modName, int tier, ResourceLocation id) {}
    private record MobQ(EntityType<?> type, String modId, String modName, double hp, ResourceLocation id) {}

    private static final String[] RANK_NAMES = {"Бомж", "Бродяга", "Подсобник", "Работяга", "Мастеровой",
        "Умелец", "Мастер", "Эксперт", "Легенда", "Нож"};
    private static final String[] RANK_COLORS = {"gray", "white", "green", "dark_green", "aqua",
        "blue", "gold", "red", "light_purple", "dark_red"};
    private static final String[] RANK_ICONS = {"minecraft:stick", "minecraft:flint", "minecraft:wooden_pickaxe",
        "minecraft:stone_pickaxe", "minecraft:iron_pickaxe", "minecraft:gold_ingot", "minecraft:diamond_pickaxe",
        "minecraft:netherite_ingot", "minecraft:nether_star", "minecraft:netherite_sword"};

    public static Result generate(MinecraftServer server, Path packDir) throws IOException {
        deleteRecursively(packDir);
        Files.createDirectories(packDir);
        Files.writeString(packDir.resolve("pack.mcmeta"),
            "{\"pack\":{\"description\":\"Zero To Knife quests\",\"pack_format\":48}}", StandardCharsets.UTF_8);

        RegistryAccess access = server.registryAccess();
        Map<String, String> mods = installedMods();

        // ---- рецепты ----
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

        // ---- уровни сложности предметов ----
        Map<Item, Integer> tier = new HashMap<>();
        Map<Item, Recipe<?>> best = new HashMap<>();
        for (Item it : BuiltInRegistries.ITEM) {
            tier.put(it, byResult.containsKey(it) ? INF : 0);
        }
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
                        for (ItemStack s : ing.getItems()) {
                            bestAlt = Math.min(bestAlt, tier.getOrDefault(s.getItem(), INF));
                        }
                        if (bestAlt >= INF) { ok = false; break; }
                        worst = Math.max(worst, bestAlt);
                    }
                    if (!ok) continue;
                    int cand = worst + 1;
                    if (cand < cur) {
                        cur = cand;
                        tier.put(item, cur);
                        best.put(item, r);
                        changed = true;
                    }
                }
            }
            if (!changed) break;
        }
        for (Map.Entry<Item, Integer> e : tier.entrySet()) {
            if (e.getValue() >= INF) e.setValue(0);
        }

        // ---- собираем кандидатов со всех модов ----
        List<ItemQ> items = new ArrayList<>();
        List<MobQ> mobs = new ArrayList<>();
        Set<String> activeMods = new HashSet<>();
        for (Map.Entry<String, String> mod : mods.entrySet()) {
            String modId = mod.getKey();
            List<ItemQ> mi = new ArrayList<>();
            for (Item it : BuiltInRegistries.ITEM) {
                if (it == Items.AIR || it instanceof SpawnEggItem) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(it);
                if (!id.getNamespace().equals(modId)) continue;
                mi.add(new ItemQ(it, modId, mod.getValue(), tier.getOrDefault(it, 0), id));
            }
            mi.sort(Comparator.comparingInt(ItemQ::tier).thenComparing(q -> q.id().getPath()));
            mi = sample(mi, MAX_ITEMS_PER_MOD);

            List<MobQ> mm = new ArrayList<>();
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(t);
                if (!id.getNamespace().equals(modId)) continue;
                if (t.getCategory() == MobCategory.MISC) continue;
                mm.add(new MobQ(t, modId, mod.getValue(), maxHealth(t), id));
            }
            mm.sort(Comparator.comparingDouble(MobQ::hp).thenComparing(q -> q.id().getPath()));
            mm = sample(mm, MAX_MOBS_PER_MOD);

            if (!mi.isEmpty() || !mm.isEmpty()) activeMods.add(modId);
            items.addAll(mi);
            mobs.addAll(mm);
        }
        items.sort(Comparator.comparingInt(ItemQ::tier)
            .thenComparing(ItemQ::modId).thenComparing(q -> q.id().getPath()));
        items = sample(items, MAX_ITEMS_TOTAL);
        mobs.sort(Comparator.comparingDouble(MobQ::hp).thenComparing(MobQ::modId).thenComparing(q -> q.id().getPath()));
        mobs = sample(mobs, MAX_MOBS_TOTAL);

        Map<Item, ItemQ> selected = new HashMap<>();
        for (ItemQ q : items) selected.put(q.item(), q);

        // ---- ранги ----
        int ranks = Math.max(1, Math.min(MAX_RANKS, Math.max(items.size() / 6, mobs.isEmpty() ? 1 : 3)));
        List<List<ItemQ>> byRank = new ArrayList<>();
        for (int i = 0; i < ranks; i++) byRank.add(new ArrayList<>());
        for (int i = 0; i < items.size(); i++) {
            byRank.get(Math.min(ranks - 1, (int) ((long) i * ranks / Math.max(1, items.size())))).add(items.get(i));
        }

        int total = 0;
        // корень
        writeAdv(packDir, "root", rootJson());
        total++;

        // цепочка рангов
        for (int r = 0; r < ranks; r++) {
            String parent = r == 0 ? "root" : "m_" + (r - 1);
            writeAdv(packDir, "m_" + r, milestoneJson(parent, r, ranks, byRank.get(r)));
            total++;
        }

        // предметы
        for (int r = 0; r < ranks; r++) {
            for (ItemQ q : byRank.get(r)) {
                String parent = NS + ":m_" + r;
                Recipe<?> rec = best.get(q.item());
                if (rec != null) {
                    ItemQ pq = null;
                    for (Ingredient ing : ingredientsOf(rec)) {
                        for (ItemStack st : ing.getItems()) {
                            ItemQ c = selected.get(st.getItem());
                            if (c != null && c.tier() < q.tier() && (pq == null || c.tier() > pq.tier())) pq = c;
                        }
                    }
                    if (pq != null) parent = NS + ":i/" + pq.modId() + "/" + flat(pq.id());
                }
                writeAdv(packDir, "i/" + q.modId() + "/" + flat(q.id()), itemJson(q, r, ranks, parent, rec));
                total++;
            }
        }

        // мобы
        for (MobQ q : mobs) {
            int r = mobRank(q.hp(), ranks);
            writeAdv(packDir, "k/" + q.modId() + "/" + flat(q.id()), mobJson(q, r, ranks));
            total++;
        }
        return new Result(activeMods.size(), total);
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

    private static int nameIdx(int rank, int ranks) {
        if (ranks <= 1) return 0;
        return (int) Math.round(rank * 9.0 / (ranks - 1));
    }

    private static String frameFor(int rank, int ranks) {
        double f = ranks <= 1 ? 0 : (double) rank / (ranks - 1);
        if (f >= 0.85) return "challenge";
        if (f >= 0.6) return "goal";
        return "task";
    }

    // ---------- JSON ----------

    private static JsonObject rootJson() {
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(NS + ":logo"));
        display.add("title", colored("От бомжа до ножа", "gold"));
        display.add("description", text("Единое дерево заданий по всем твоим модам: от простого к сложному"));
        display.addProperty("background", NS + ":textures/gui/advancements/bg.png");
        display.addProperty("frame", "task");
        display.addProperty("show_toast", false);
        display.addProperty("announce_to_chat", false);

        JsonObject auto = new JsonObject();
        auto.addProperty("trigger", "minecraft:tick");
        JsonObject criteria = new JsonObject();
        criteria.add("auto", auto);

        JsonObject root = new JsonObject();
        root.add("display", display);
        root.add("criteria", criteria);
        return root;
    }

    private static JsonObject milestoneJson(String parent, int rank, int ranks, List<ItemQ> bucket) {
        int ni = nameIdx(rank, ranks);
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(NS + ":m_" + ni));
        display.add("title", colored("Ранг: " + RANK_NAMES[ni], RANK_COLORS[ni]));
        display.add("description", text("Этап " + (rank + 1) + " из " + ranks + ". Как выполнить: получи любой предмет этого ранга"));
        display.addProperty("frame", rank == ranks - 1 ? "challenge" : "goal");
        display.addProperty("show_toast", true);
        display.addProperty("announce_to_chat", rank == ranks - 1);

        JsonObject criteria = new JsonObject();
        JsonArray group = new JsonArray();
        List<ItemQ> pick = sample(bucket, 12);
        int n = 0;
        for (ItemQ q : pick) {
            String name = "c" + n++;
            criteria.add(name, hasItem(q.id().toString()));
            group.add(name);
        }
        if (n == 0) {
            JsonObject auto = new JsonObject();
            auto.addProperty("trigger", "minecraft:tick");
            criteria.add("auto", auto);
        }

        JsonObject adv = new JsonObject();
        adv.addProperty("parent", NS + ":" + parent);
        adv.add("display", display);
        adv.add("criteria", criteria);
        if (n > 0) {
            JsonArray req = new JsonArray();
            req.add(group);
            adv.add("requirements", req);
        }
        return adv;
    }

    private static JsonObject itemJson(ItemQ q, int rank, int ranks, String parent, Recipe<?> rec) {
        int ni = nameIdx(rank, ranks);
        String frame = frameFor(rank, ranks);
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(NS + ":q_" + ni));
        JsonObject title = new JsonObject();
        title.addProperty("translate", q.item().getDescriptionId());
        title.addProperty("color", RANK_COLORS[ni]);
        display.add("title", title);
        display.add("description", howItem(q, rec, RANK_NAMES[ni], RANK_COLORS[ni]));
        display.addProperty("frame", frame);
        display.addProperty("show_toast", !frame.equals("task"));
        display.addProperty("announce_to_chat", false);

        JsonObject criteria = new JsonObject();
        criteria.add("has", hasItem(q.id().toString()));

        JsonObject adv = new JsonObject();
        adv.addProperty("parent", parent);
        adv.add("display", display);
        adv.add("criteria", criteria);
        return adv;
    }

    private static JsonObject mobJson(MobQ q, int rank, int ranks) {
        int ni = nameIdx(rank, ranks);
        
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(NS + ":k_" + ni));
        JsonObject title = new JsonObject();
        title.addProperty("translate", q.type().getDescriptionId());
        title.addProperty("color", RANK_COLORS[ni]);
        display.add("title", title);
        display.add("description", howMob(q, RANK_NAMES[ni], RANK_COLORS[ni]));
        display.addProperty("frame", rank >= ranks - 2 ? "challenge" : "goal");
        display.addProperty("show_toast", true);
        display.addProperty("announce_to_chat", false);

        JsonObject predicate = new JsonObject();
        predicate.addProperty("type", q.id().toString());
        JsonObject cond = new JsonObject();
        cond.addProperty("condition", "minecraft:entity_properties");
        cond.addProperty("entity", "this");
        cond.add("predicate", predicate);
        JsonArray entity = new JsonArray();
        entity.add(cond);
        JsonObject conditions = new JsonObject();
        conditions.add("entity", entity);
        JsonObject kill = new JsonObject();
        kill.addProperty("trigger", "minecraft:player_killed_entity");
        kill.add("conditions", conditions);
        JsonObject criteria = new JsonObject();
        criteria.add("kill", kill);

        JsonObject adv = new JsonObject();
        adv.addProperty("parent", NS + ":m_" + rank);
        adv.add("display", display);
        adv.add("criteria", criteria);
        return adv;
    }

    private static JsonObject hasItem(String itemId) {
        JsonObject entry = new JsonObject();
        entry.addProperty("items", itemId);
        JsonArray arr = new JsonArray();
        arr.add(entry);
        JsonObject conditions = new JsonObject();
        conditions.add("items", arr);
        JsonObject has = new JsonObject();
        has.addProperty("trigger", "minecraft:inventory_changed");
        has.add("conditions", conditions);
        return has;
    }

    private static JsonObject tr(String key) {
        JsonObject o = new JsonObject();
        o.addProperty("translate", key);
        o.addProperty("color", "white");
        return o;
    }

    private static JsonArray howItem(ItemQ q, Recipe<?> rec, String rankName, String rankColor) {
        JsonArray a = new JsonArray();
        if (rec == null) {
            a.add(colored("Как выполнить: ", "yellow"));
            a.add(colored("найди или добудь в мире, рецепта крафта нет", "gray"));
        } else {
            String type = BuiltInRegistries.RECIPE_TYPE.getKey(rec.getType()).getPath();
            String how = switch (type) {
                case "crafting" -> "скрафти на верстаке";
                case "smelting" -> "переплавь в печи";
                case "blasting" -> "переплавь в плавильне";
                case "smoking" -> "приготовь в коптильне";
                case "campfire_cooking" -> "приготовь на костре";
                case "stonecutting" -> "распили на камнерезе";
                case "smithing" -> "создай на кузнечном столе";
                default -> "создай (" + type + ")";
            };
            a.add(colored("Как выполнить: ", "yellow"));
            a.add(colored(how + " из: ", "gray"));
            List<String> seen = new ArrayList<>();
            int n = 0;
            for (Ingredient ing : ingredientsOf(rec)) {
                if (ing.isEmpty()) continue;
                ItemStack[] opts = ing.getItems();
                if (opts.length == 0) continue;
                String key = opts[0].getItem().getDescriptionId();
                if (seen.contains(key)) continue;
                seen.add(key);
                if (n++ > 0) a.add(colored(", ", "gray"));
                if (n > 6) { a.add(colored("…", "gray")); break; }
                a.add(tr(key));
            }
        }
        a.add(colored("\nМод: ", "gray"));
        a.add(colored(q.modName(), "white"));
        a.add(colored(" · ранг ", "gray"));
        a.add(colored(rankName, rankColor));
        return a;
    }

    private static JsonArray howMob(MobQ q, String rankName, String rankColor) {
        JsonArray a = new JsonArray();
        a.add(colored("Как выполнить: ", "yellow"));
        a.add(colored("найди и убей ", "gray"));
        a.add(tr(q.type().getDescriptionId()));
        a.add(colored(" (здоровье " + (int) Math.round(q.hp()) + ")", "gray"));
        a.add(colored("\nМод: ", "gray"));
        a.add(colored(q.modName(), "white"));
        a.add(colored(" · ранг ", "gray"));
        a.add(colored(rankName, rankColor));
        return a;
    }

    private static JsonArray describe(String action, String modName, String rankName, String rankColor) {
        JsonArray a = new JsonArray();
        a.add(colored(action + " · ", "gray"));
        a.add(colored(modName, "white"));
        a.add(colored(" · ранг ", "gray"));
        a.add(colored(rankName, rankColor));
        return a;
    }

    private static JsonObject iconJson(String id) {
        JsonObject icon = new JsonObject();
        icon.addProperty("id", id);
        return icon;
    }

    private static JsonObject text(String s) {
        JsonObject o = new JsonObject();
        o.addProperty("text", s);
        return o;
    }

    private static JsonObject colored(String s, String color) {
        JsonObject o = text(s);
        o.addProperty("color", color);
        return o;
    }

    // ---------- вспомогательное ----------

    private static String flat(ResourceLocation id) {
        return id.getPath().replace('/', '_');
    }

    private static List<Ingredient> ingredientsOf(Recipe<?> r) {
        try {
            return r.getIngredients();
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Если элементов слишком много, берём равномерно и всегда оставляем последние (самые сложные). */
    private static <T> List<T> sample(List<T> sorted, int max) {
        if (sorted.size() <= max) return sorted;
        if (max <= 1) return new ArrayList<>(sorted.subList(sorted.size() - 1, sorted.size()));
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

    private static void writeAdv(Path packDir, String name, JsonObject json) throws IOException {
        Path file = packDir.resolve("data").resolve(NS).resolve("advancement").resolve(name + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json), StandardCharsets.UTF_8);
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
        }
    }
}
