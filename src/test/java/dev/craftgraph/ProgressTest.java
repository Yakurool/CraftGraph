package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

public final class ProgressTest implements Book {
  final Map<String, Recipe> recipes = new HashMap<>();
  int cases;

  public List<Recipe> recipes(String k) {
    return recipes.containsKey(k) ? List.of(recipes.get(k)) : List.of();
  }

  public String preference(String key) {
    return null;
  }

  Input in(String k, long n) {
    return new Input(k, n, 0, false);
  }

  void make(String key, long batch, Input... ins) {
    recipes.put(
        key, new Recipe(key, "", "", false, List.of(ins), List.of(new Output(key, batch, 1))));
  }

  void check(String msg, boolean valid) {
    if (!valid) throw new AssertionError(msg);
    System.out.println("PASS " + (++cases) + " " + msg);
  }

  void test() {
    var marks = new Progress();
    marks.set("chip", 40, 40, true);
    make("chip", 1, in("silicon", 2));
    var pool = marks.pool(Map.of("chip", 40L));
    var chips = solve(this, "chip", 100, pool);
    check("40 of 100 count once", chips.runs.get("chip") == 60L);
    check("same amount after sorting stacks", !marks.observe(Map.of("chip", 40L)));
    marks.observe(Map.of("chip", 17L));
    check("partial deposit", marks.pool(Map.of("chip", 17L)).get("chip") == 40);
    marks.observe(Map.of());
    check(
        "deposit retains credit",
        solve(this, "chip", 100, marks.pool(Map.of())).runs.get("chip") == 60L);
    marks.set("chip", 8, 0, false);
    pool = marks.pool(Map.of("chip", 4L, "silicon", 3L));
    chips = solve(this, "chip", 20, pool);
    check("8 stored plus 4 carried", chips.runs.get("chip") == 8);
    check("remaining components before raw balance", chips.raw.equals(Map.of("silicon", 13L)));
    check("smaller order", solve(this, "chip", 1, pool).runs.isEmpty());
    check("larger order", solve(this, "chip", 100, pool).runs.get("chip") == 88);
    marks.set("chip", 0, 4, false);
    check("remove mark", marks.pool(Map.of("chip", 4L)).get("chip") == 4);
    marks.set("chip", 6, 6, true);
    check(
        "held plus linked storage",
        marks.combined(Map.of("chip", 6L), Map.of("chip", 4L)).get("chip") == 10);
    marks.observe(Map.of("chip", 2L));
    check(
        "partial move into linked storage",
        marks.combined(Map.of("chip", 2L), Map.of("chip", 4L)).get("chip") == 6);
    marks.observe(Map.of());
    check(
        "complete move into linked storage",
        marks.combined(Map.of(), Map.of("chip", 6L)).get("chip") == 6);
    check(
        "larger linked stock after deposit",
        marks.combined(Map.of(), Map.of("chip", 10L)).get("chip") == 10);
    check("marks only", marks.combined(Map.of(), Map.of()).get("chip") == 6);
    marks.set("chip", 0, 0, false);
    make("all", 1, in("partA", 1), in("partB", 1));
    make("partA", 1, in("shared", 7));
    make("partB", 1, in("shared", 5));
    make("shared", 3, in("metal", 3));
    marks.set("shared", 4, 0, false);
    var order = solve(this, "all", 1, marks.pool(Map.of()));
    check(
        "two branches one credit",
        order.runs.get("shared") == 3 && order.leftover.get("shared") == 1);
    var goals = new TreeMap<String, Long>();
    for (int i = 0; i < 5; i++) {
      goals.put("stage" + i, 2L);
      make("stage" + i, 1, in("resource", 1));
    }
    var base = solveMany(this, goals, Map.of());
    var live = solveMany(this, goals, Map.of("stage0", 2L, "stage1", 2L, "stage2", 1L));
    check("five stages with two complete plus half", Progress.percent(base, live) == 50);
    check("all complete", Progress.percent(base, solveMany(this, goals, goals)) == 100);
    check("empty progress", Progress.percent(new Plan(), new Plan()) == 0);
    var blocked = solve(this, "all", 1, Map.of("shared", 12L));
    Progress.completedLinks(blocked);
    check(
        "completed links to both consumers",
        blocked.links.stream().filter(l -> l.item().equals("shared")).count() == 2
            && !blocked.runs.containsKey("shared"));
    check("coalesced branch inventory", Progress.done(blocked, "shared"));
    check("partial not ready", !Progress.done(live, "stage2"));
  }

  public static void main(String[] args) {
    new ProgressTest().test();
  }
}
