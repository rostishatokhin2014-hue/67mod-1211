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
    private static final int MAX_ITEMS_PER_MOD = 400;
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
        return String.join(",", installedMods().keySet())
            + "|" + BuiltInRegistries.ITEM.size() + "|" + BuiltInRegistries.ENTITY_TYPE.size();
    }

    public static Result generate(MinecraftServer server, Path packDir) throws IOException {
        deleteRecursively(packDir);
        Files.createDirectories(packDir);
        Files.writeString(packDir.resolve("pack.mcmeta"),
            "{\"pack\":{\"description\":\"Zero To Knife quests\",\"pack_format\":48}}", StandardCharsets.UTF_8);

        RegistryAccess access = server.registryAccess();
        Map<String, String> mods = installedMods();

        // ---- рецепты: кто из чего делается ----
        Map<Item, List<Recipe<?>>> byResult = new HashMap<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            try {
                Recipe<?> r = holder.value();
                ItemStack res = r.getResultItem(access);
                if (res.isEmpty()) continue;
                byResult.computeIfAbsent(res.getItem(), k -> new ArrayList<>()).add(r);
            } catch (Exception ignored) {
                // странные рецепты других модов пропускаем
            }
        }

        // ---- уровни сложности ----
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

        // ---- по каждому моду ----
        int totalQuests = 0;
        int modsWithQuests = 0;
        for (Map.Entry<String, String> mod : mods.entrySet()) {
            String modId = mod.getKey();
            String modName = mod.getValue();

            List<Item> items = new ArrayList<>();
            for (Item it : BuiltInRegistries.ITEM) {
                if (it == Items.AIR) continue;
                if (!BuiltInRegistries.ITEM.getKey(it).getNamespace().equals(modId)) continue;
                items.add(it);
            }
            items.sort(Comparator
                .comparingInt((Item i) -> tier.getOrDefault(i, 0))
                .thenComparing(i -> BuiltInRegistries.ITEM.getKey(i).getPath()));
            items = sample(items, MAX_ITEMS_PER_MOD);

            List<EntityType<?>> mobs = new ArrayList<>();
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                if (!BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(modId)) continue;
                if (t.getCategory() == MobCategory.MISC) continue;
                mobs.add(t);
            }

            if (items.isEmpty() && mobs.isEmpty()) continue;
            modsWithQuests++;

            int maxTier = 0;
            for (Item i : items) maxTier = Math.max(maxTier, tier.getOrDefault(i, 0));
            Set<Item> selected = new HashSet<>(items);

            // корневая вкладка мода
            Item iconItem = items.isEmpty() ? Items.IRON_SWORD : items.get(items.size() - 1);
            writeAdv(packDir, modId, "root", rootJson(modName, iconItem));
            totalQuests++;

            int step = 0;
            for (Item item : items) {
                step++;
                int t = tier.getOrDefault(item, 0);
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);

                String parent = "root";
                Recipe<?> r = best.get(item);
                if (r != null) {
                    Item parentItem = null;
                    int parentTier = -1;
                    for (Ingredient ing : ingredientsOf(r)) {
                        for (ItemStack s : ing.getItems()) {
                            Item a = s.getItem();
                            int at = tier.getOrDefault(a, 0);
                            if (selected.contains(a) && at < t && at > parentTier) {
                                parentItem = a;
                                parentTier = at;
                            }
                        }
                    }
                    if (parentItem != null) parent = itemAdvName(parentItem);
                }

                String frame = "task";
                if (maxTier > 0 && t >= maxTier) frame = "challenge";
                else if (maxTier > 2 && t * 3 >= maxTier * 2) frame = "goal";

                writeAdv(packDir, modId, itemAdvName(item),
                    itemJson(modId, parent, id, item, frame, t, maxTier, step, items.size()));
                totalQuests++;
            }

            for (EntityType<?> type : mobs) {
                writeAdv(packDir, modId, "k_" + BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath().replace('/', '_'),
                    mobJson(modId, type));
                totalQuests++;
            }
        }
        return new Result(modsWithQuests, totalQuests);
    }

    // ---------- JSON ----------

    private static JsonObject rootJson(String modName, Item icon) {
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(BuiltInRegistries.ITEM.getKey(icon)));
        display.add("title", text(modName));
        display.add("description", text("От бомжа до ножа: все предметы и мобы мода, от простого к сложному"));
        display.addProperty("background", "minecraft:textures/gui/advancements/backgrounds/stone.png");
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

    private static JsonObject itemJson(String modId, String parent, ResourceLocation id, Item item,
                                       String frame, int tier, int maxTier, int step, int total) {
        JsonObject display = new JsonObject();
        display.add("icon", iconJson(id));
        JsonObject title = new JsonObject();
        title.addProperty("translate", item.getDescriptionId());
        display.add("title", title);
        display.add("description", text("Получи этот предмет (уровень " + tier + " из " + maxTier + ", шаг " + step + " из " + total + ")"));
        display.addProperty("frame", frame);
        display.addProperty("show_toast", true);
        display.addProperty("announce_to_chat", false);

        JsonObject entry = new JsonObject();
        entry.addProperty("items", id.toString());
        JsonArray items = new JsonArray();
        items.add(entry);
        JsonObject conditions = new JsonObject();
        conditions.add("items", items);
        JsonObject has = new JsonObject();
        has.addProperty("trigger", "minecraft:inventory_changed");
        has.add("conditions", conditions);
        JsonObject criteria = new JsonObject();
        criteria.add("has", has);

        JsonObject adv = new JsonObject();
        adv.addProperty("parent", NS + ":" + modId + "/" + parent);
        adv.add("display", display);
        adv.add("criteria", criteria);
        return adv;
    }

    private static JsonObject mobJson(String modId, EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        SpawnEggItem egg = SpawnEggItem.byId(type);
        ResourceLocation iconId = egg != null ? BuiltInRegistries.ITEM.getKey(egg)
            : BuiltInRegistries.ITEM.getKey(Items.IRON_SWORD);

        JsonObject display = new JsonObject();
        display.add("icon", iconJson(iconId));
        JsonObject title = new JsonObject();
        title.addProperty("translate", type.getDescriptionId());
        display.add("title", title);
        display.add("description", text("Победи этого моба"));
        display.addProperty("frame", "goal");
        display.addProperty("show_toast", true);
        display.addProperty("announce_to_chat", false);

        JsonObject predicate = new JsonObject();
        predicate.addProperty("type", id.toString());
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
        adv.addProperty("parent", NS + ":" + modId + "/root");
        adv.add("display", display);
        adv.add("criteria", criteria);
        return adv;
    }

    private static JsonObject iconJson(ResourceLocation id) {
        JsonObject icon = new JsonObject();
        icon.addProperty("id", id.toString());
        return icon;
    }

    private static JsonObject text(String s) {
        JsonObject o = new JsonObject();
        o.addProperty("text", s);
        return o;
    }

    // ---------- вспомогательное ----------

    private static String itemAdvName(Item item) {
        return "i_" + BuiltInRegistries.ITEM.getKey(item).getPath().replace('/', '_');
    }

    private static List<Ingredient> ingredientsOf(Recipe<?> r) {
        try {
            return r.getIngredients();
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Если предметов слишком много, берём равномерно по сложности и всегда оставляем самые сложные. */
    private static List<Item> sample(List<Item> sorted, int max) {
        if (sorted.size() <= max) return sorted;
        List<Item> out = new ArrayList<>(max);
        double step = (double) (sorted.size() - 1) / (max - 1);
        int last = -1;
        for (int i = 0; i < max; i++) {
            int idx = (int) Math.round(i * step);
            if (idx != last) out.add(sorted.get(idx));
            last = idx;
        }
        return out;
    }

    private static void writeAdv(Path packDir, String modId, String name, JsonObject json) throws IOException {
        Path file = packDir.resolve("data").resolve(NS).resolve("advancement").resolve(modId).resolve(name + ".json");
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
