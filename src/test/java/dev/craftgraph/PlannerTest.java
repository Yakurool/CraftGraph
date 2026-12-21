package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

public final class PlannerTest implements Book {
  Map<String, List<Recipe>> index = new HashMap<>();
  Map<String, String> prefs = new HashMap<>();
  int cases;
  Set<String> gated = new HashSet<>();

  public String locked(Recipe r) {
    return gated.contains(r.id()) ? "Доступ после этапа" : null;
  }

  public List<Recipe> recipes(String k) {
    return index.getOrDefault(k, List.of());
  }

  public String preference(String k) {
    return prefs.get(k);
  }

  public List<String> options(String k) {
    return k.equals("planks") ? List.of("oak", "birch") : List.of();
  }

  Input in(String k, long n) {
    return new Input(k, n, 0, false);
  }

  Output out(String k, long n) {
    return new Output(k, n, 1);
  }

  void add(String id, List<Output> products, Input... items) {
    Recipe recipe = new Recipe(id, "", "", false, List.of(items), products);
    for (Output o : products) index.computeIfAbsent(o.key(), k -> new ArrayList<>()).add(recipe);
  }

  void make(String key, long batch, Input... ins) {
    add(key, List.of(out(key, batch)), ins);
  }

  void check(String title, boolean valid) {
    if (!valid) throw new AssertionError(title);
    System.out.println("PASS " + (++cases) + " " + title);
  }

  void test() {
    make("table", 1, in("planks", 4));
    check("one grouped input", solve(this, "table", 1, Map.of()).raw.equals(Map.of("planks", 4L)));
    make("stick", 4, in("planks", 2));
    make("ladder", 3, in("stick", 7));
    make("torch", 4, in("stick", 1), in("coal", 1));
    make("kit", 1, in("ladder", 3), in("torch", 4));
    Plan p = solve(this, "kit", 1, Map.of());
    check(
        "shared batch", p.runs.get("stick") == 2 && p.raw.equals(Map.of("planks", 4L, "coal", 1L)));
    check(
        "one producer, two consumers",
        p.links.stream().filter(l -> l.source().equals("stick")).count() == 2);
    check("round up", solve(this, "ladder", 4, Map.of()).runs.get("stick") == 4);
    make("desk", 1, in("planks", 3), in("birch", 2));
    p = solve(this, "desk", 1, Map.of("birch", 3L, "oak", 1L));
    check("reserve exact before grouped", p.raw.equals(Map.of("planks", 1L)));
    add("mill", List.of(out("meal", 2), out("bran", 1)), in("wheat", 1));
    make("food", 1, in("meal", 3), in("bran", 3));
    p = solve(this, "food", 1, Map.of());
    check("co-products same recipe", p.runs.get("mill") == 3 && p.raw.equals(Map.of("wheat", 3L)));
    make("bran", 1, in("husk", 2));
    prefs.put("bran", "bran");
    p = solve(this, "food", 1, Map.of());
    check("credit byproduct to another chain", p.raw.equals(Map.of("husk", 2L, "wheat", 2L)));
    add("wash", List.of(out("dust", 1), new Output("nugget", 1, 0.125)), in("ore", 1));
    p = solve(this, "nugget", 1, Map.of());
    check(
        "chance does not inflate attempts", p.random.contains("nugget") && p.runs.get("wash") == 1);
    add("sift", List.of(new Output("gem", 1, -1)), in("sand", 3));
    p = solve(this, "gem", 1, Map.of());
    check("unknown chance", p.raw.get("sand") == 3 && p.random.contains("gem"));
    make("nugget", 1, in("metal", 1));
    prefs.put("nugget", "nugget");
    make("mix", 1, in("dust", 2), in("nugget", 1));
    check("no guaranteed random credit", solve(this, "mix", 1, Map.of()).raw.get("metal") == 1);
    make("a", 1, in("b", 1));
    make("b", 1, in("a", 1));
    make("final", 1, in("a", 1), in("table", 1));
    p = solve(this, "final", 1, Map.of());
    check(
        "cycle, full path and independent sibling",
        p.cycles.equals(List.of(new Cycle(List.of("final", "a", "b", "a"), 1)))
            && p.raw.get("planks") == 4);
    make("self", 1, in("self", 1));
    check("self loop", solve(this, "self", 1, Map.of()).cycles.size() == 1);
    add(
        "cut",
        List.of(out("cutting", 1), out("bucket", 1)),
        new Input("blade", 1, 1, true),
        in("water", 250));
    make("clean", 1, in("cutting", 3), in("bucket", 2));
    p = solve(this, "clean", 1, Map.of());
    check(
        "reusable tool, returned container and fluid",
        p.raw.equals(Map.of("blade", 1L, "water", 750L)));
    add("saw", List.of(out("beam", 1), out("birch", 3)), in("log", 1));
    make("shelf", 1, in("beam", 1), in("planks", 4), in("birch", 2));
    p = solve(this, "shelf", 1, Map.of());
    check(
        "surplus fills only one alternative after exact demand",
        p.raw.equals(Map.of("log", 1L, "planks", 3L)));
    make("simple", 3, in("piece", 1));
    check(
        "partial stock before batch rounding",
        solve(this, "simple", 7, Map.of("simple", 1L)).raw.get("piece") == 2);
    add("roll", List.of(out("stone", 1), new Output("stone", 1, .75)), in("rock", 1));
    check(
        "optional output on same item doesn't increase base yield",
        solve(this, "stone", 3, Map.of()).raw.get("rock") == 3);
    check("non-numeric chance stays unknown", new Output("mod", 1, Double.NaN).chance() < 0);
    add("duplicate", List.of(out("press", 1)), new Input("press", 1, 0, true), in("iron_block", 1));
    add("print", List.of(out("plate", 1)), new Input("press", 1, 0, true), in("silicon", 1));
    p = solve(this, "plate", 40, Map.of());
    check(
        "one existing die, no copy loop",
        p.cycles.isEmpty() && p.raw.equals(Map.of("press", 1L, "silicon", 40L)));
    make("raw_metal", 9, in("packed", 1));
    make("packed", 1, in("raw_metal", 9));
    prefs.put("raw_metal", RAW);
    p = solve(this, "raw_metal", 3, Map.of());
    check(
        "use mined metal, not decompression",
        p.raw.get("raw_metal") == 3 && p.cycles.isEmpty() && p.pending.isEmpty());
    prefs.clear();
    p = solve(this, "bran", 1, Map.of());
    check("wait for explicit choice", p.pending.contains("bran") && p.runs.isEmpty());
    prefs.put("stick", "removed");
    check("unavailable choice", solve(this, "stick", 1, Map.of()).stale.contains("stick"));
    prefs.clear();
    make("sealed", 1, in("secret", 4));
    make("child", 1, in("sealed", 2));
    make("other", 1, in("rock", 2));
    make("gated_final", 1, in("child", 1), in("other", 3));
    gated.add("sealed");
    p = solve(this, "gated_final", 1, Map.of());
    check(
        "lock transitive including root",
        p.locked.keySet().equals(Set.of("raw/sealed", "child", "gated_final")));
    check(
        "secret ingredients absent",
        !p.need.containsKey("secret")
            && !p.steps.containsKey("sealed")
            && !p.raw.containsKey("sealed"));
    check(
        "independent branch remains available",
        p.raw.equals(Map.of("rock", 6L)) && p.links.size() == 4);
    check(
        "sufficient stock removes blocked path",
        solve(this, "gated_final", 1, Map.of("sealed", 2L)).locked.isEmpty());
    check(
        "partial stock still blocked",
        solve(this, "gated_final", 1, Map.of("sealed", 1L)).locked.size() == 3);
    add("alternate", List.of(out("child", 1)), in("metal", 1));
    prefs.put("child", "alternate");
    p = solve(this, "gated_final", 1, Map.of());
    check("alternative bypasses lock", p.locked.isEmpty() && p.raw.get("metal") == 1);
    prefs.put("child", "child");
    gated.clear();
    check(
        "unlock recomputes demand", solve(this, "gated_final", 1, Map.of()).raw.get("secret") == 8);
    var led = new Plan();
    led.runs.put("machine", 3L);
    led.runs.put("other", 2L);
    var eu = new Costs.Cost("Энергия", "EU", java.math.BigDecimal.valueOf(10800), false, "");
    var matter =
        new Costs.Cost("Материя", "Квантовая", new java.math.BigDecimal("0.25"), false, "");
    var result = new Costs.Cost("Материя", "Квантовая", new java.math.BigDecimal("2.50"), true, "");
    var data = Map.of("machine", List.of(eu, matter), "other", List.of(eu, result));
    var all = Costs.total(led, data, Set.of());
    check("energy across two machines", all.getFirst().display().equals("54000"));
    check(
        "fractional costs and outputs kept separate",
        all.size() == 3
            && all.get(1).display().equals("0,75")
            && all.get(2).display().equals("+ 5"));
    check("independent category switch", Costs.total(led, data, Set.of("Энергия")).size() == 2);
    led.locked.put("other", "Этап");
    check(
        "no costs from locked machine",
        Costs.total(led, data, Set.of()).getFirst().display().equals("32400"));
    check("inventory at root", solve(this, "kit", 2, Map.of("kit", 2L)).runs.isEmpty());
    make("second_child", 1, in("sealed", 1));
    make("shared_root", 1, in("gated_final", 1), in("second_child", 1));
    gated.add("sealed");
    p = solve(this, "shared_root", 1, Map.of());
    check(
        "both users of a locked item and their consumers",
        p.locked
                .keySet()
                .equals(Set.of("raw/sealed", "child", "second_child", "gated_final", "shared_root"))
            && p.links.stream().filter(l -> l.source().equals("raw/sealed")).count() == 2);
    gated.add("other");
    gated.remove("sealed");
    p = solve(this, "shared_root", 1, Map.of());
    check(
        "one remaining lock keeps only its own chain blocked",
        p.locked.keySet().equals(Set.of("raw/other", "gated_final", "shared_root"))
            && p.raw.equals(Map.of("secret", 12L)));
    gated.clear();
    add("split", List.of(out("pieceA", 1), out("pieceB", 2)), in("sealed", 1));
    make("pieceC", 1, in("pieceB", 2));
    make("useBoth", 1, in("pieceA", 1), in("pieceC", 1));
    gated.add("sealed");
    p = solve(this, "useBoth", 1, Map.of());
    check(
        "locked co-product also blocks its consumer",
        p.locked.keySet().equals(Set.of("raw/sealed", "split", "pieceC", "useBoth")));
    gated.clear();
    check(
        "unlocked co-product counted once",
        solve(this, "useBoth", 1, Map.of()).raw.equals(Map.of("secret", 4L)));

    make("boards", 4, in("oak_log", 1));
    make("piston", 1, in("boards", 3), in("cobble", 4), in("redstone", 1), in("bar", 1));
    check(
        "one piston leaves one plank",
        solve(this, "piston", 1, Map.of()).leftover.equals(Map.of("boards", 1L)));
    check("no excess for exact batches", solve(this, "piston", 4, Map.of()).leftover.isEmpty());
    check(
        "stock reserved before surplus",
        solve(this, "piston", 1, Map.of("boards", 1L)).leftover.equals(Map.of("boards", 2L)));
    check(
        "ignore old inventory", solve(this, "piston", 1, Map.of("boards", 8L)).leftover.isEmpty());
    check(
        "target batch extra",
        solve(this, "boards", 5, Map.of()).leftover.equals(Map.of("boards", 3L)));
    check(
        "shared production consumes full batch",
        solve(this, "kit", 1, Map.of()).leftover.isEmpty());
    check("group only credited once", solve(this, "shelf", 1, Map.of()).leftover.isEmpty());
    check(
        "return containers less usage",
        solve(this, "clean", 1, Map.of()).leftover.equals(Map.of("bucket", 1L)));
    add(
        "wash",
        List.of(
            out("gravel", 3),
            out("fluid/water", 500),
            new Output("rare", 1, .2),
            new Output("rare2", 1, -1)),
        in("ore", 1));
    make("washout", 1, in("gravel", 2), in("fluid/water", 125));
    check(
        "only deterministic surplus and fluid",
        solve(this, "washout", 1, Map.of())
            .leftover
            .equals(Map.of("gravel", 1L, "fluid/water", 375L)));
    gated.add("wash");
    check("no hidden outputs", solve(this, "washout", 1, Map.of()).leftover.isEmpty());
    gated.clear();
    make("protected", 4, in("sealed", 1));
    gated.add("sealed");
    check("no propagated locked batch", solve(this, "protected", 1, Map.of()).leftover.isEmpty());
    gated.clear();
    make("mixed", 1, in("protected", 1), in("a", 1));
    check(
        "independent surplus despite loop",
        solve(this, "mixed", 1, Map.of()).leftover.equals(Map.of("protected", 3L)));
    make("button", 1, in("boards", 1));
    make("gate", 1, in("boards", 2));
    var pair = Map.of("button", 1L, "gate", 1L);
    p = solveMany(this, pair, Map.of());
    check(
        "two goals, one batch",
        p.raw.equals(Map.of("oak_log", 1L))
            && p.runs.get("boards") == 1L
            && p.leftover.equals(Map.of("boards", 1L)));
    check(
        "common node linked to both consumers",
        p.links.stream().filter(l -> l.source().equals("boards")).count() == 2);
    p = solveMany(this, pair, Map.of("boards", 2L));
    check(
        "same stock cannot be reused",
        p.raw.equals(Map.of("oak_log", 1L))
            && p.taken.get("boards") == 2
            && p.leftover.get("boards") == 3);
    check("stock covers all", solveMany(this, pair, Map.of("boards", 3L)).raw.isEmpty());
    p = solveMany(this, Map.of("piston", 1L, "boards", 1L), Map.of());
    check("goal consumed by another goal", p.need.get("boards") == 4 && p.leftover.isEmpty());
    p = solveMany(this, Map.of("gravel", 2L, "fluid/water", 625L), Map.of());
    check(
        "fluid and solid share machine",
        p.runs.equals(Map.of("wash", 2L))
            && p.leftover.equals(Map.of("gravel", 4L, "fluid/water", 375L)));
    p = solveMany(this, Map.of("a", 1L, "button", 1L), Map.of());
    check("loop in separate goal", !p.cycles.isEmpty() && p.raw.get("oak_log") == 1L);
    gated.add("sealed");
    p = solveMany(this, Map.of("protected", 1L, "gate", 1L), Map.of());
    check(
        "lock isolated",
        p.locked.containsKey("protected")
            && !p.locked.containsKey("gate")
            && p.leftover.equals(Map.of("boards", 2L)));
    gated.clear();
    make("goalA", 1, in("pieceA", 1));
    make("goalB", 1, in("pieceB", 2));
    p = solveMany(this, Map.of("goalA", 1L, "goalB", 1L), Map.of());
    check("co-product between goals", p.runs.get("split") == 1 && p.leftover.isEmpty());
    p = solveMany(this, Map.of("boards", 2L, "button", 2L), Map.of("button", 2L));
    check(
        "stock on goal before downstream demand",
        !p.runs.containsKey("button") && p.leftover.get("boards") == 2L);
    boolean bad = false;
    try {
      solveMany(this, Map.of(), Map.of());
    } catch (IllegalArgumentException ex) {
      bad = true;
    }
    check("reject empty project", bad);
    bad = false;
    try {
      solveMany(this, Map.of("gate", 0L), Map.of());
    } catch (IllegalArgumentException ex) {
      bad = true;
    }
    check("reject zero order", bad);
    p = solveMany(this, Map.of("button", 2L, "gate", 1L), Map.of("button", 1L, "boards", 2L));
    var v = HudRows.make(p, 0, false);
    check(
        "HUD weighted equally per goal",
        v.ready() == 0 && v.goals() == 2 && v.percent() == 25 && v.lines().isEmpty());
    check(
        "HUD missing materials",
        HudRows.make(p, 1, false).lines().equals(List.of(new HudRows.Row("oak_log", 1, 0, 1))));
    check("HUD runs", HudRows.make(p, 2, false).lines().size() == 3);
    check(
        "HUD target progress",
        HudRows.make(p, 3, false).lines().contains(new HudRows.Row("button", 1, 2, 3)));
    check(
        "HUD stock",
        HudRows.make(p, 4, false).lines().contains(new HudRows.Row("boards", 2, 0, 4)));
    check("HUD summary", HudRows.make(p, 5, false).lines().size() == 8);
    check("HUD missing source data", HudRows.make(p, 1, true).uncertain());
    gated.add("sealed");
    p = solve(this, "gated_final", 1, Map.of());
    v = HudRows.make(p, 5, false);
    check(
        "HUD stage concealment",
        v.uncertain()
            && v.lines().contains(new HudRows.Row("other", 3, 0, 2))
            && v.lines().stream()
                .noneMatch(
                    r -> r.key().equals("secret") || (r.kind() == 2 && !r.key().equals("other"))));
    gated.clear();
    check("HUD cycle warning", HudRows.make(solve(this, "a", 1, Map.of()), 0, false).uncertain());
    check(
        "HUD unfinished",
        HudRows.make(solve(this, "button", 1000, Map.of("button", 999L)), 0, false).percent()
            == 99);
    check(
        "HUD completed",
        HudRows.make(solve(this, "button", 1, Map.of("button", 1L)), 0, false).percent() == 100);
    var pool = new HashMap<>(Map.of("oak", 3L, "birch", 2L));
    var desk = solve(this, "desk", 1, pool);
    check("reserve grouped variants only once", desk.spent.equals(Map.of("oak", 3L, "birch", 2L)));
    Ledger.debit(pool, desk.spent);
    check(
        "next project sees no duplicated stock",
        pool.isEmpty() && solve(this, "table", 1, pool).raw.equals(Map.of("planks", 4L)));
    var bins =
        List.of(Map.of("oak", 3L), Map.of("oak", 6L, "birch", 1L), Map.of("fluid/water", 9000L));
    check(
        "locations of alternatives",
        Ledger.locate(bins, Set.of("oak", "birch")).equals(Map.of(0, 3L, 1, 7L)));
    check(
        "reservations skip previous orders",
        Ledger.distribute(bins, Set.of("oak"), Map.of("oak", 2L), Map.of("oak", 5L))
            .equals(Map.of(0, 1L, 1, 4L)));
    check(
        "priority is deterministic",
        Ledger.distribute(bins.reversed(), Set.of("oak"), Map.of(), Map.of("oak", 5L))
            .equals(Map.of(1, 5L)));
    check("fluid lookup", Ledger.locate(bins, Set.of("fluid/water")).equals(Map.of(2, 9000L)));
    check("large count safe", Ledger.plus(Long.MAX_VALUE - 2, 500) == Long.MAX_VALUE);
    check(
        "no duplicate stock in separate orders",
        Ledger.distribute(bins, Set.of("oak"), Map.of("oak", 9L), Map.of("oak", 4L)).isEmpty());
    var network = solve(this, "boards", 20, Map.of("boards", 3000000000L));
    check(
        "large network items",
        network.spent.equals(Map.of("boards", 20L)) && network.runs.isEmpty());
  }

  public static void main(String[] args) {
    new PlannerTest().test();
  }
}
