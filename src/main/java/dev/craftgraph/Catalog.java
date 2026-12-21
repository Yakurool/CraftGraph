package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import dev.craftgraph.Planner.Recipe;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.fluids.FluidStack;

final class Catalog implements Book {
  interface Draw {
    void at(net.minecraft.client.gui.GuiGraphics g, int x, int y);
  }

  final Project project = new Project();

  String chosen(String key) {
    if (project.active && project.overrides.containsKey(key)) return project.overrides.get(key);
    return Profiles.values().get(key);
  }

  record Extra(String name, Object ingredient, Draw draw) {}

  final Map<String, Extra> extra = new HashMap<>();
  final Map<String, ItemStack> items = new HashMap<>();
  final Map<String, FluidStack> fluids = new HashMap<>();
  final Map<String, List<String>> variants = new HashMap<>();
  final Map<String, List<Recipe>> cache = new HashMap<>();
  final Map<String, Recipe> pinned = new HashMap<>();
  final Map<String, Recipe> originals = new HashMap<>();
  // Recipes with the same stable id can have different input order in JEI and EMI.
  // Variant replacement retains the immutable output list from the source recipe.
  final Map<List<Output>, java.util.function.Supplier<Diagram>> layouts = new IdentityHashMap<>();
  final Map<List<Output>, Diagram> diagrams = new IdentityHashMap<>();

  Diagram diagram(Recipe r) {
    return diagrams.computeIfAbsent(
        r.outputs(),
        k -> {
          var source = layouts.get(k);
          if (source != null)
            try {
              return source.get();
            } catch (RuntimeException | LinkageError e) {
              Client.LOG.debug("CraftGraph layout {}", r.id(), e);
            }
          return Diagram.basic(this, r);
        });
  }

  final Map<String, Industry.Data> industry = new HashMap<>();
  final Map<String, List<Costs.Cost>> costs = new HashMap<>();
  final Set<String> unknown = new HashSet<>();

  public String locked(Recipe r) {
    var d = industry.get(r.id());
    if (d != null)
      for (var stage : d.stages) {
        var why = Industry.lock(stage);
        if (why != null) return why;
      }
    return null;
  }

  public String unavailable(String key) {
    return unknown.contains(key) ? "Данные рецепта недоступны" : null;
  }

  boolean incomplete;

  static boolean info(Object id) {
    String s = String.valueOf(id);
    // Do not treat every possible treasure in a chest or mob drop as a craft output.
    return (s.startsWith("ali:") && !World73.group(id))
        || s.contains("tag_recipes/")
        || s.equals("ftbquests:quest")
        || s.equals("emi:tag")
        || s.equals("emi:info")
        || s.equals("emi:ingredient")
        || s.equals("emi:world_interaction/tag")
        || s.endsWith(":information");
  }

  String item(ItemStack stack) {
    if (stack == null || stack.isEmpty()) return "";
    String k =
        String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()))
            + (!stack.getComponentsPatch().isEmpty() ? stack.getComponentsPatch().toString() : "");
    items.computeIfAbsent(k, x -> stack.copyWithCount(1));
    return k;
  }

  String fluid(FluidStack stack) {
    if (stack == null || stack.isEmpty()) return "";
    String k =
        "fluid/"
            + BuiltInRegistries.FLUID.getKey(stack.getFluid())
            + (!stack.getComponentsPatch().isEmpty() ? stack.getComponentsPatch().toString() : "");
    fluids.computeIfAbsent(k, x -> stack.copy());
    return k;
  }

  String group(Collection<String> options) {
    List<String> keys = options.stream().filter(k -> !k.isEmpty()).distinct().sorted().toList();
    if (keys.size() < 2) return keys.isEmpty() ? "" : keys.get(0);
    String k = "group/" + digest(keys.toString());
    variants.put(k, keys);
    return k;
  }

  static String digest(String s) {
    return UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8)).toString();
  }

  public List<String> options(String k) {
    return variants.getOrDefault(k, List.of());
  }

  String variant(String key) {
    String choice = chosen(key);
    return choice != null && options(key).contains(choice) ? choice : key;
  }

  String representative(String k) {
    return variants.containsKey(k) ? variants.get(k).get(0) : k;
  }

  String name(String k) {
    if (variants.containsKey(k)) {
      var v = variants.get(k);
      if (v.stream().allMatch(s -> s.endsWith("_planks"))) return "Любые доски";
      return "Любой из " + v.size() + " • " + name(v.get(0));
    }
    if (extra.containsKey(k)) return extra.get(k).name();
    if (items.containsKey(k)) return items.get(k).getHoverName().getString();
    if (fluids.containsKey(k)) return fluids.get(k).getHoverName().getString();
    return k;
  }

  String unit(String k, long n) {
    return n + (fluids.containsKey(representative(k)) ? " мВ" : "");
  }

  public String preference(String key) {
    if (variants.containsKey(key)) return null;
    String id = chosen(key);
    if (id == null) return null;
    List<Recipe> available = cache.getOrDefault(key, List.of());
    if (available.stream().anyMatch(r -> r.id().equals(id))) return id;
    var oldChamber = available.stream().filter(r -> isOldChamberId(id, r)).toList();
    if (oldChamber.size() == 1) return oldChamber.getFirst().id();
    // Only accept a provider-specific alias when the full material signature is unique.
    int cut = id.lastIndexOf('#');
    if (cut > 0
        && (id.startsWith("generated#") || id.startsWith("emi:/") || id.startsWith("jei:/"))) {
      var matches = available.stream().filter(r -> r.id().endsWith(id.substring(cut))).toList();
      if (matches.size() == 1) return matches.get(0).id();
    }
    return id;
  }

  private boolean isOldChamberId(String id, Recipe r) {
    if (!r.station().equals("ars_nouveau:imbuement_chamber") || r.inputs().size() < 2) return false;
    int cut = r.id().lastIndexOf('#');
    if (cut < 1 || !id.startsWith(r.id().substring(0, cut + 1))) return false;
    for (boolean oldEmi : new boolean[] {false, true}) {
      var inputs =
          r.inputs().stream()
              .map(
                  i ->
                      i.key()
                          + "*"
                          + i.count()
                          + "/"
                          + (oldEmi && i.tool() && !i.key().startsWith("group/")))
              .sorted()
              .toList();
      var outputs = r.outputs().stream().map(o -> o.key() + "*" + o.count()).sorted().toList();
      if (id.equals(r.id().substring(0, cut + 1) + digest(inputs + "->" + outputs))) return true;
    }
    return false;
  }

  private record Resolved(List<Recipe> source, List<Recipe> value, Map<String, String> choices) {}

  private final Map<String, Resolved> resolved = new HashMap<>();

  public List<Recipe> recipes(String k) {
    if (variants.containsKey(k)) return List.of();
    List<Recipe> base = cache.computeIfAbsent(k, this::lookup);
    Resolved hit = resolved.get(k);
    if (hit != null
        && hit.source == base
        && hit.choices.entrySet().stream().allMatch(e -> e.getValue().equals(variant(e.getKey()))))
      return hit.value;
    Map<String, String> keys = new HashMap<>();
    for (Recipe r : base)
      for (Input i : r.inputs())
        if (variants.containsKey(i.key())) keys.put(i.key(), variant(i.key()));
    List<Recipe> value =
        keys.isEmpty()
            ? List.copyOf(base)
            : base.stream()
                .map(
                    r ->
                        new Recipe(
                            r.id(),
                            r.method(),
                            r.station(),
                            r.grid(),
                            r.inputs().stream()
                                .map(
                                    i -> new Input(variant(i.key()), i.count(), i.cell(), i.tool()))
                                .toList(),
                            r.outputs()))
                .toList();
    resolved.put(k, new Resolved(base, value, keys));
    return value;
  }

  List<Recipe> lookup(String k) {
    List<Recipe> found = new ArrayList<>();
    int before = failures;
    if (Client.emi) safe(() -> EmiBridge.find(this, k, found));
    if (Client.jei) safe(() -> JeiBridge.find(this, k, found));
    found.addAll(pinned.values());
    safe(() -> World73.localOres(this, k, found));
    if (Client.emi
        && k.equals("ae2:certus_quartz_crystal")
        && found.stream()
            .filter(Objects::nonNull)
            .noneMatch(
                r -> r.inputs().stream().anyMatch(i -> i.key().equals("ae2:quartz_cluster")))) {
      QuartzHarvest.add(this, found);
    }
    Map<String, Recipe> unique = new LinkedHashMap<>();
    for (Recipe r : found)
      if (r != null && r.makes(k)) {
        Recipe old = unique.putIfAbsent(r.id(), r);
        if (old != null && old.station().isEmpty() && !r.station().isEmpty()) unique.put(r.id(), r);
      }
    if (failures != before && unique.isEmpty()) unknown.add(k);
    originals.putAll(unique);
    return List.copyOf(unique.values());
  }

  int failures;

  void safe(Runnable loader) {
    try {
      loader.run();
    } catch (RuntimeException | LinkageError e) {
      failures++;
      if (!incomplete) Client.LOG.warn("CraftGraph: recipe category unavailable", e);
      incomplete = true;
    }
  }

  Map<String, Long> bag() {
    Map<String, Long> m = new HashMap<>();
    var player = Minecraft.getInstance().player;
    if (player != null)
      for (ItemStack s : player.getInventory().items)
        if (!s.isEmpty()) m.merge(item(s), (long) s.getCount(), Long::sum);
    return m;
  }

  Map<String, Long> inventory() {
    Map<String, Long> m = Profiles.data.inventory ? bag() : new HashMap<>();
    StockClient.merge(this, m);
    return m;
  }

  Recipe build(
      Object id, String method, String station, boolean grid, List<Input> ins, List<Output> outs) {
    if (outs.isEmpty()) return null;
    // JEI labels both consumed circuit components and the inscriber dies as inputs.
    // Normalize only the four reusable AE2 dies, including duplicate-press recipes.
    if ("ae2:inscriber".equals(station) || String.valueOf(id).startsWith("ae2:inscriber/")) {
      ins =
          ins.stream()
              .map(
                  i ->
                      switch (i.key()) {
                        case "ae2:logic_processor_press",
                                "ae2:calculation_processor_press",
                                "ae2:engineering_processor_press",
                                "ae2:silicon_press" ->
                            new Input(i.key(), i.count(), i.cell(), true);
                        default -> i;
                      })
              .toList();
    }
    var inputs =
        ins.stream()
            .map(i -> i.key() + "*" + i.count() + "/" + i.tool() + (grid ? "/" + i.cell() : ""))
            .sorted()
            .toList();
    var outputs = outs.stream().map(o -> o.key() + "*" + o.count()).sorted().toList();
    String signature = digest(inputs + "->" + outputs);
    String origin = id == null ? "generated" : id.toString().replaceFirst("^jei:/([^/]+)/", "$1:");
    String uid = origin + "#" + signature;
    return new Recipe(uid, method, station, grid, ins, outs);
  }

  Recipe crafting(Object raw) {
    if (!(raw instanceof RecipeHolder<?> holder)
        || !(holder.value() instanceof CraftingRecipe cr)
        || cr.isSpecial()
        || Minecraft.getInstance().level == null) return null;
    ItemStack result = cr.getResultItem(Minecraft.getInstance().level.registryAccess());
    if (result.isEmpty()) return null;
    int w = cr instanceof ShapedRecipe s ? s.getWidth() : 3;
    if (w < 1 || w > 3 || cr.getIngredients().size() > 9) return null;
    List<Input> ins = new ArrayList<>();
    List<Output> outs = new ArrayList<>();
    outs.add(new Output(item(result), result.getCount(), 1));
    int pos = 0;
    for (Ingredient ing : cr.getIngredients()) {
      int cell = (pos / w) * 3 + pos % w;
      pos++;
      if (ing.isEmpty()) continue;
      ItemStack[] list = ing.getItems();
      if (list.length == 0) return null;
      String k = group(Arrays.stream(list).map(this::item).toList());
      String remainder =
          group(
              Arrays.stream(list)
                  .filter(ItemStack::hasCraftingRemainingItem)
                  .map(ItemStack::getCraftingRemainingItem)
                  .map(this::item)
                  .toList());
      boolean tool = k.equals(remainder) || CreateData.kubeTool(cr, cell, list);
      ins.add(new Input(k, 1, cell, tool));
      if (!tool
          && !remainder.isEmpty()
          && Arrays.stream(list).allMatch(ItemStack::hasCraftingRemainingItem))
        outs.add(new Output(remainder, 1, 1));
    }
    return build(
        holder.id(),
        cr instanceof ShapelessRecipe ? "Верстак • без формы" : "Верстак",
        item(new ItemStack(Items.CRAFTING_TABLE)),
        true,
        ins,
        outs);
  }

  // Processing recipes can expose probabilities even when a layout only exposes stacks.
  static Object unwrap(Object raw) {
    return raw instanceof RecipeHolder<?> h ? h.value() : raw;
  }

  static double chance(Object raw, int index, double fallback) {
    raw = unwrap(raw);
    if (raw == null || fallback < 1) return fallback;
    try {
      Object value = raw.getClass().getMethod("getRollableResults").invoke(raw);
      if (value instanceof List<?> results && index < results.size()) {
        Object entry = results.get(index);
        try {
          return ((Number) entry.getClass().getMethod("getChance").invoke(entry)).doubleValue();
        } catch (ReflectiveOperationException e) {
          return -1;
        }
      }
    } catch (ReflectiveOperationException ignored) {
    }
    return fallback;
  }
}
