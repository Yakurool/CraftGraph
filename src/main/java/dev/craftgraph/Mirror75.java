package dev.craftgraph;

import java.util.*;

/** Shared graph selection. This code has no client or rendering dependencies. */
final class Mirror75 {
  private Mirror75() {}

  static <T> T target(boolean interactive, T activeTab, List<T> pins) {
    if (interactive) return activeTab;
    return pins.isEmpty() ? null : pins.getFirst();
  }

  static void trace(
      Planner.Plan plan, String key, Set<String> visible,
      Map<String, List<String>> inputs, Map<String, List<String>> consumers,
      Set<String> focus, Set<String> red, Set<String> green) {
    focus.clear();
    red.clear();
    green.clear();
    if (key == null) return;
    focus.add(plan.node(key));
    for (String id : visible) {
      var recipe = plan.steps.get(id);
      if (recipe != null && recipe.makes(key)) focus.add(id);
    }
    // Only the chosen output starts a green path, even if its producer has co-products.
    for (var link : plan.links) {
      if (!link.item().equals(key)) continue;
      focus.add(link.source());
      green.add(link.target());
    }
    red.addAll(focus);
    Layout72.reach(red, inputs);
    Layout72.reach(green, consumers);
  }

  static int progressWidth(Planner.Plan p, String key, int width) {
    long need = p.need.getOrDefault(key, 0L);
    if (need <= 0 || width <= 0) return 0;
    long have = p.taken.getOrDefault(key, 0L);
    if (have <= 0) return 0;
    if (have >= need) return width;
    return Math.clamp((long) (width * ((double) have / need)), 1, Math.max(1, width - 1));
  }
}
