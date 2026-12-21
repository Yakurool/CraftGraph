package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import com.google.gson.*;
import dev.craftgraph.Planner.Recipe;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * EMI does not always publish the Certus growth page. Use only a recognized local loot table, never
 * extrapolate from a client jar to a remote server.
 */
final class QuartzHarvest {
  private static final String CLUSTER = "ae2:quartz_cluster";
  private static final String CRYSTAL = "ae2:certus_quartz_crystal";

  static void add(Catalog c, List<Recipe> found) {
    var server = Minecraft.getInstance().getSingleplayerServer();
    if (server == null) return;
    var table =
        ResourceLocation.fromNamespaceAndPath("ae2", "loot_table/blocks/quartz_cluster.json");
    var resource = server.getResourceManager().getResource(table);
    if (resource.isEmpty()) return;
    try (var reader = resource.get().openAsReader()) {
      int n = count(JsonParser.parseReader(reader).getAsJsonObject());
      var block = BuiltInRegistries.ITEM.get(ResourceLocation.parse(CLUSTER));
      if (n <= 0 || block == null || !CLUSTER.equals(c.item(block.getDefaultInstance()))) return;
      found.add(
          c.build(
              null,
              "Добыча друзы без чар",
              "",
              false,
              List.of(new Input(CLUSTER, 1, 0, false)),
              List.of(new Output(CRYSTAL, n, 1))));
    } catch (IOException | RuntimeException ignored) {
      // A replacement data pack may use an arbitrary loot function. Leave the choice open.
    }
  }

  private static int count(JsonObject table) {
    var pools = table.getAsJsonArray("pools");
    if (pools.size() != 1 || table.has("functions")) return 0;
    var pool = pools.get(0).getAsJsonObject();
    var entries = pool.getAsJsonArray("entries");
    if (pool.has("conditions")
        || pool.has("functions")
        || entries.size() != 1
        || pool.get("rolls").getAsDouble() != 1
        || pool.get("bonus_rolls").getAsDouble() != 0) return 0;
    var alternatives = entries.get(0).getAsJsonObject();
    if (!"minecraft:alternatives".equals(alternatives.get("type").getAsString())
        || alternatives.has("conditions")) return 0;
    var children = alternatives.getAsJsonArray("children");
    if (children.size() != 2) return 0;
    var silk = children.get(0).getAsJsonObject();
    var drop = children.get(1).getAsJsonObject();
    if (!CLUSTER.equals(silk.get("name").getAsString())
        || !silk.get("conditions")
            .equals(
                JsonParser.parseString(
                    """
                    [{"condition":"minecraft:match_tool","predicate":{"enchantments":[
                      {"enchantment":"minecraft:silk_touch","levels":{"min":1}}]}}]
                    """))
        || drop.has("conditions")
        || !"minecraft:item".equals(drop.get("type").getAsString())
        || !CRYSTAL.equals(drop.get("name").getAsString())) return 0;
    var functions = drop.getAsJsonArray("functions");
    int n = 0;
    for (var element : functions) {
      var f = element.getAsJsonObject();
      switch (f.get("function").getAsString()) {
        case "minecraft:set_count" -> {
          if (f.has("conditions") || n != 0 || f.get("add").getAsBoolean()) return 0;
          n = f.get("count").getAsBigDecimal().intValueExact();
        }
        case "minecraft:apply_bonus" -> {
          if (!"minecraft:fortune".equals(f.get("enchantment").getAsString())
              || !"minecraft:uniform_bonus_count".equals(f.get("formula").getAsString())) return 0;
        }
        case "minecraft:explosion_decay" -> {}
        default -> {
          return 0;
        }
      }
    }
    return n;
  }
}
