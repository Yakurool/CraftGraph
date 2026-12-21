package dev.craftgraph;

import java.util.*;

final class Arrange74 {
  // Stable barycentric sweeps. Equal ranks retain the previous relative order.
  static void order(
      NavigableMap<Integer, List<String>> layers,
      Map<String, List<String>> up,
      Map<String, List<String>> down) {
    if (layers.size() < 2) return;
    var rank = new HashMap<String, Double>();
    for (var layer : layers.values()) index(layer, rank);
    for (int pass = 0; pass < 5; pass++) {
      boolean forward = pass % 2 == 0;
      var adjacent = forward ? down : up;
      for (var layer : (forward ? layers : layers.descendingMap()).values()) {
        if (layer.size() < 2) continue;
        var scores = new HashMap<String, Double>();
        for (String id : layer) {
          double sum = 0;
          int n = 0;
          for (String other : adjacent.getOrDefault(id, List.of())) {
            Double r = rank.get(other);
            if (r != null) {
              sum += r;
              n++;
            }
          }
          scores.put(id, n == 0 ? rank.get(id) : sum / n);
        }
        layer.sort(Comparator.comparingDouble(scores::get));
        index(layer, rank);
      }
    }
  }

  private static void index(List<String> layer, Map<String, Double> ranks) {
    for (int i = 0; i < layer.size(); i++) ranks.put(layer.get(i), (i + .5) / layer.size());
  }
}
