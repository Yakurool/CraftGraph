package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

/** Keep the baseline separate from the plan with inventory and HUD completion links. */
final class PlanCache72 {
  record Key(
      Map<String, Long> goals,
      Map<String, Long> stock,
      Map<String, String> global,
      Map<String, String> overrides,
      Set<String> gates,
      Recipe first,
      boolean combined,
      boolean hide,
      boolean project) {}

  record Entry(Key key, Plan result) {}

  private Entry baseline, live;

  private static Key inputs(TreeScreen t, Map<String, Long> stock) {
    return new Key(
        t.combined ? Map.copyOf(Project.goals(t)) : Map.of(t.root, (long) t.count),
        Map.copyOf(stock),
        Map.copyOf(Profiles.values()),
        Map.copyOf(t.c.project.overrides),
        t.checkStages(),
        t.initial,
        t.combined,
        Options.on("hide"),
        t.c.project.active);
  }

  Plan solve(TreeScreen t, Map<String, Long> pool, boolean full) {
    Entry prev = full ? baseline : live;
    if (prev != null && prev.key.equals(inputs(t, pool))) return prev.result;
    Plan p = t.currentPlan(pool);
    if (!full && !Options.on("hide")) Progress.completedLinks(p);
    Entry next = new Entry(inputs(t, pool), p);
    if (full) baseline = next;
    else live = next;
    return p;
  }
}
