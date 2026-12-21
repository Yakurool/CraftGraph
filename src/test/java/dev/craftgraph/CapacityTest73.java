package dev.craftgraph;

import static dev.craftgraph.Capacity73.*;
import static dev.craftgraph.Planner.*;

import java.util.*;

public final class CapacityTest73 implements Book {
  final Map<String, List<Recipe>> recipes = new HashMap<>();
  final Set<String> locked = new HashSet<>();
  final Map<String, String> selected = new HashMap<>();
  static int tests;

  public List<Recipe> recipes(String k) {
    return recipes.getOrDefault(k, List.of());
  }

  public String preference(String k) {
    return selected.get(k);
  }

  public String locked(Recipe r) {
    return locked.contains(r.id()) ? "Этап" : null;
  }

  public List<String> options(String k) {
    return k.equals("planks") ? List.of("birch", "oak") : List.of();
  }

  static void check(boolean b, String description) {
    if (!b) throw new AssertionError(description);
    System.out.println("PASS " + (++tests) + " " + description);
  }

  static Input in(String id, long n) {
    return new Input(id, n, 0, false);
  }

  static Input tool(String id) {
    return new Input(id, 1, 1, true);
  }

  static Output out(String id, long n) {
    return new Output(id, n, 1);
  }

  void add(String id, List<Input> in, Output... out) {
    var r = new Recipe(id, id, "", false, in, List.of(out));
    for (var o : out) recipes.computeIfAbsent(o.key(), k -> new ArrayList<>()).add(r);
  }

  Result cap(String k, Map<String, Long> stock) {
    return calculate(this, k, stock, 9999999);
  }

  public static void main(String[] args) {
    new CapacityTest73().run();
  }

  void run() {
    add(
        "piston",
        List.of(in("planks", 3), in("stone", 4), in("dust", 1), in("iron", 1)),
        out("piston", 1));
    var supply =
        Map.of("birch", 6L, "oak", 6L, "stone", 32L, "dust", 8L, "iron", 4L, "piston", 20L);
    var p = cap("piston", supply);
    check(
        p.count() == 4 && p.exact() && p.shortage().equals(Map.of("iron", 1L, "planks", 3L)),
        "4 more pistons, grouped planks, next shortage");
    check(supply.get("piston") == 20 && supply.get("iron") == 4, "inventory unchanged");
    add(
        "mekanism:sawing/planks",
        List.of(in("planks", 1)),
        out("stick", 6),
        new Output("sawdust", 1, .25));
    check(
        cap("stick", Map.of("oak", 3L)).count() == 18, "18 guaranteed sticks with random sawdust");
    check(cap("sawdust", Map.of("oak", 3L)).stop() == Stop.CHANCE, "sawdust not guaranteed");
    add("tfmg:motor", List.of(in("shaft", 1)), new Output("motor", 1, 120.0 / 128));
    check(cap("motor", Map.of("shaft", 900L)).stop() == Stop.CHANCE, "weighted random target");
    add("chance", List.of(in("ore", 1)), new Output("bonus", 1, -1));
    check(cap("bonus", Map.of("ore", 1L)).stop() == Stop.CHANCE, "unpublished chance");
    add("ae2:logic_processor_print", List.of(tool("press"), in("gold", 1)), out("printed", 1));
    check(cap("printed", Map.of("gold", 32L, "press", 1L)).count() == 32, "one reusable press");
    check(cap("printed", Map.of("gold", 32L)).count() == 0, "press required");
    add(
        "assembly",
        List.of(in("printed", 1), in("silicon", 1), in("dust", 1)),
        out("processor", 1));
    check(
        cap(
                    "processor",
                    Map.of("printed", 3L, "press", 1L, "gold", 2L, "silicon", 10L, "dust", 12L))
                .count()
            == 5,
        "partially made processors");
    add("cool", List.of(in("fluid/water", 250), in("ingot", 1)), out("plate", 2));
    check(
        cap("plate", Map.of("fluid/water", 999L, "ingot", 8L)).count() == 6,
        "integer mB and batches");
    add("bucket", List.of(in("milk", 3)), out("cake", 1), out("empty", 3));
    check(cap("cake", Map.of("milk", 9L)).count() == 3, "return stacks not spent as inputs");
    add("one", List.of(in("b", 1)), out("a", 1));
    add("two", List.of(in("a", 1)), out("b", 1));
    check(cap("a", Map.of()).stop() == Stop.CYCLE, "cycle");
    add("efab", List.of(in("casing", 2), in("plate2", 4), in("beam", 2)), out("reality", 4));
    locked.add("efab");
    var pack = Map.of("casing", 5L, "plate2", 8L, "beam", 5L);
    check(cap("reality", pack).stop() == Stop.LOCKED, "gated recipe");
    locked.clear();
    check(cap("reality", pack).count() == 8, "two Reality Casing batches");
    add("alt", List.of(in("steel", 1)), out("reality", 1));
    check(cap("reality", pack).stop() == Stop.CHOICE, "no automatic choice");
    selected.put("reality", "efab");
    check(cap("reality", pack).count() == 8, "explicit choice");
    check(cap("ore", Map.of("ore", 9L)).stop() == Stop.NO_RECIPE, "raw root");
    check(cap("stick", Map.of("oak", 9999999L)).stop() == Stop.LIMIT, "display cap");
    add("coupled", List.of(in("feed", 1)), out("alloy", 1), out("slag", 2));
    add("finished", List.of(in("alloy", 1), in("slag", 1)), out("finished", 1));
    selected.put("slag", Planner.RAW);
    Map<String, Long> tricky = Map.of("feed", 1L, "alloy", 1L);
    // One goal uses the ingot already held and has no slag. Two goals activate a batch supplying
    // both pieces of slag.
    check(
        !Planner.solve(this, "finished", 1, tricky).raw.isEmpty()
            && Planner.solve(this, "finished", 2, tricky).raw.isEmpty(),
        "feasibility can be non-monotone");
    check(
        cap("finished", tricky).exact() && cap("finished", tricky).count() == 2,
        "recover exact coupled maximum without monotonicity");
    for (int feed = 0; feed < 14; feed++)
      for (int alloy = 0; alloy < 13; alloy++) {
        var stock = Map.of("feed", (long) feed, "alloy", (long) alloy);
        long highest = 0;
        for (int n = 1; n <= feed + alloy + 1; n++)
          if (Planner.solve(this, "finished", n, stock).raw.isEmpty()) highest = n;
        var result = cap("finished", stock);
        if (!result.exact() || result.count() != highest)
          throw new AssertionError(stock + " " + result + " " + highest);
      }
    check(true, "182 cross-branch capacity checks by exhaustive search");
    check(
        calculate(
                    n -> {
                      throw new ArithmeticException();
                    },
                    9999999)
                .stop()
            == Stop.OVERFLOW,
        "arithmetic overflow");
    check(calculate(n -> null, 5).stop() == Stop.INCOMPLETE, "unavailable data");
    add("mi", List.of(in("steel", 8), in("fluid/lava", 1000)), out("trash_can", 1));
    check(
        cap("trash_can", Map.of("steel", 32L, "fluid/lava", 3999L)).count() == 3,
        "MI assembler 3999 mB supports three runs");
    add(
        "if",
        List.of(in("dust", 2), in("glass", 2), in("emerald", 4), in("fluid/latex", 1000)),
        out("range", 1));
    check(
        cap("range", Map.of("dust", 20L, "glass", 12L, "emerald", 9L, "fluid/latex", 5000L)).count()
            == 2,
        "IF dissolution chamber, emeralds limit output");
    int cases = 0;
    for (int n = 0; n < 65; n++)
      for (int x = 0; x < 32; x++) {
        var stock =
            Map.of("press", 1L, "gold", (long) n, "printed", (long) x, "silicon", 52L, "dust", 62L);
        var result = cap("processor", stock);
        if (result.count() != Math.min(n + x, 52) || !result.exact())
          throw new AssertionError(stock + " " + result);
        cases++;
      }
    check(true, cases + " comparisons against closed-form batch capacity");
  }
}
