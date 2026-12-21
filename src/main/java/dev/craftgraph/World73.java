package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;

/** Each possible drop is a separate choice. Never claim every alternative in a loot pool. */
final class World73 {
  static final String METHOD = "Добыча блока";

  static boolean group(Object id) {
    String name = String.valueOf(id);
    return name.startsWith("ali:") && name.contains("block");
  }

  static boolean blockCat(Object cat) {
    return cat.getClass().getName().endsWith(".JeiBlockLoot");
  }

  static boolean interaction(String id) {
    return id.startsWith("emi:world_interaction") || id.startsWith("inworldrecipes:");
  }

  static Recipe jei(Catalog c, Object wrapper, String want) {
    try {
      Object raw = wrapper.getClass().getMethod("type").invoke(wrapper);
      Block b = (Block) raw.getClass().getMethod("block").invoke(raw);
      List<?> drops = (List<?>) raw.getClass().getMethod("outputs").invoke(raw);
      return from(c, b, drops, want);
    } catch (ReflectiveOperationException | ClassCastException ex) {
      Client.LOG.debug("CraftGraph block loot data", ex);
      return null;
    }
  }

  static Recipe from(Catalog c, Block block, List<?> drops, String want) {
    String source = c.item(block.asItem().getDefaultInstance());
    if (source.isEmpty()) return null;
    for (Object o : drops)
      if (o instanceof ItemStack stack && !stack.isEmpty()) {
        String key = c.item(stack);
        if (source.equals(key) || key.isEmpty() || want != null && !want.equals(key)) continue;
        var exact = ordinary(block, key);
        return make(c, block, key, exact);
      }
    return null;
  }

  record Rule(boolean silk, boolean fortune, int min, double probability) {}

  static JsonObject one(JsonObject object, String name) {
    var array = object.getAsJsonArray(name);
    if (array == null || array.size() != 1) throw new IllegalArgumentException();
    return array.get(0).getAsJsonObject();
  }

  // Interpret a deliberately small, unambiguous subset of the active world's tables.
  // A remote server or any other condition leaves the chance unknown.
  static Rule ordinary(Block block, String target) {
    var server = Minecraft.getInstance().getSingleplayerServer();
    if (server == null) return null;
    var id = block.getLootTable().location();
    var file =
        ResourceLocation.fromNamespaceAndPath(
            id.getNamespace(), "loot_table/" + id.getPath() + ".json");
    try {
      var res = server.getResourceManager().getResource(file);
      if (res.isEmpty()) return null;
      try (var reader = res.get().openAsReader()) {
        var table = JsonParser.parseReader(reader).getAsJsonObject();
        if (table.has("functions") || table.has("conditions")) return null;
        var pool = one(table, "pools");
        if (pool.has("functions")
            || pool.has("conditions")
            || pool.get("rolls").getAsDouble() != 1
            || pool.has("bonus_rolls") && pool.get("bonus_rolls").getAsDouble() != 0) return null;
        var node = one(pool, "entries");
        boolean silk = false, fortune = false;
        if (node.has("conditions")) return null;
        if (node.get("type").getAsString().equals("minecraft:alternatives")) {
          var children = node.getAsJsonArray("children");
          if (children.size() != 2) return null;
          var preserved = children.get(0).getAsJsonObject();
          var condition = one(preserved, "conditions");
          if (!"minecraft:match_tool".equals(condition.get("condition").getAsString())
              || !"minecraft:silk_touch"
                  .equals(
                      one(
                              condition.getAsJsonObject("predicate").getAsJsonObject("predicates"),
                              "minecraft:enchantments")
                          .get("enchantments")
                          .getAsString())) return null;
          silk = true;
          node = children.get(1).getAsJsonObject();
        }
        // The first conditional branch of a fallback pool is tried exactly once.
        if ("minecraft:alternatives".equals(node.get("type").getAsString())
            && !node.has("functions")) {
          if (node.has("conditions")
              && !"minecraft:survives_explosion"
                  .equals(one(node, "conditions").get("condition").getAsString())) return null;
          var choices = node.getAsJsonArray("children");
          if (choices.size() != 2) return null;
          var first = choices.get(0).getAsJsonObject();
          var fallback = choices.get(1).getAsJsonObject();
          if (!"minecraft:item".equals(first.get("type").getAsString())
              || !target.equals(first.get("name").getAsString())
              || !"minecraft:item".equals(fallback.get("type").getAsString())
              || target.equals(fallback.get("name").getAsString())
              || fallback.has("functions")) return null;
          var test = one(first, "conditions");
          if (!"minecraft:table_bonus".equals(test.get("condition").getAsString())
              || !"minecraft:fortune".equals(test.get("enchantment").getAsString())) return null;
          double base = test.getAsJsonArray("chances").get(0).getAsDouble();
          if (!(base > 0 && base < 1)) return null;
          int count = 1;
          if (first.has("functions")) {
            var function = one(first, "functions");
            if (!"minecraft:set_count".equals(function.get("function").getAsString())
                || function.has("conditions")
                || function.has("add") && function.get("add").getAsBoolean()
                || !function.get("count").isJsonPrimitive()
                || !function.get("count").getAsJsonPrimitive().isNumber()) return null;
            count = function.get("count").getAsBigDecimal().intValueExact();
            if (count < 1) return null;
          }
          return new Rule(silk, true, count, base);
        }
        if (!node.get("type").getAsString().equals("minecraft:item")
            || !node.get("name").getAsString().equals(target)
            || node.has("conditions")) return null;
        int amount = 1;
        if (node.has("functions"))
          for (var e : node.getAsJsonArray("functions")) {
            var fn = e.getAsJsonObject();
            if (fn.has("conditions")) return null;
            switch (fn.get("function").getAsString()) {
              case "minecraft:apply_bonus" -> {
                if (!"minecraft:fortune".equals(fn.get("enchantment").getAsString())) return null;
                fortune = true;
              }
              case "minecraft:explosion_decay" -> {}
              case "minecraft:set_count" -> {
                if (fn.has("add") && fn.get("add").getAsBoolean()
                    || !fn.get("count").isJsonPrimitive()) return null;
                amount = fn.get("count").getAsInt();
                if (amount < 1) return null;
              }
              default -> {
                return null;
              }
            }
          }
        return new Rule(silk, fortune, amount, 1);
      }
    } catch (Exception ex) {
      return null;
    }
  }

  static Recipe make(Catalog c, Block b, String key, Rule rule) {
    String source = c.item(b.asItem().getDefaultInstance());
    var state = b.defaultBlockState();
    boolean pick = state.is(BlockTags.MINEABLE_WITH_PICKAXE);
    var tools =
        pick
            ? List.of(
                Items.WOODEN_PICKAXE,
                Items.STONE_PICKAXE,
                Items.IRON_PICKAXE,
                Items.DIAMOND_PICKAXE,
                Items.NETHERITE_PICKAXE)
            : state.is(BlockTags.MINEABLE_WITH_AXE)
                ? List.of(Items.IRON_AXE)
                : state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                    ? List.of(Items.IRON_SHOVEL)
                    : List.<Item>of();
    String tool = "";
    for (var item : tools) {
      var stack = item.getDefaultInstance();
      if (!state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state)) {
        tool = c.item(stack);
        break;
      }
    }
    String why =
        rule == null
            ? "Условия и шанс уточните в просмотрщике"
            : rule.silk ? "Без шёлкового касания" : "Обычная добыча";
    String bonus =
        rule != null && rule.fortune
            ? rule.probability < 1 ? "Базовый шанс без Удачи" : "Удача может увеличить выход"
            : "";
    var result =
        c.build(
            "craftgraph:block_drop/" + source + "/" + key,
            METHOD,
            tool,
            false,
            List.of(new Input(source, 1, 0, false)),
            List.of(
                new Output(
                    key, rule == null ? 1 : rule.min, rule == null ? -1 : rule.probability)));
    c.layouts.put(result.outputs(), () -> Diagram.harvest(result, why, bonus));
    return result;
  }

  static void localOres(Catalog c, String key, List<Recipe> found) {
    if (!Set.of(
            "minecraft:raw_iron",
            "minecraft:raw_gold",
            "minecraft:flint",
            "minecraft:diamond",
            "minecraft:emerald",
            "minecraft:coal",
            "minecraft:quartz")
        .contains(key)) return;
    String name = key.substring(10).replace("raw_", "") + "_ore";
    for (String ore :
        key.equals("minecraft:flint")
            ? List.of("gravel")
            : key.endsWith(":quartz")
                ? List.of("nether_quartz_ore")
                : List.of(name, "deepslate_" + name)) {
      var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:" + ore));
      if (block == null) continue;
      var rule = ordinary(block, key);
      if (rule != null) found.add(make(c, block, key, rule));
    }
  }
}
