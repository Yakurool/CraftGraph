package dev.craftgraph;

import java.util.*;

final class HudRows {
  static final String[] PRESETS = {
    "Компактный", "Материалы", "Этапы", "Цели", "Запасы", "Подробный"
  };

  record Row(String key, long quantity, long total, int kind) {}

  record View(int ready, int goals, int percent, boolean uncertain, List<Row> lines) {}

  static View make(Planner.Plan p, int preset, boolean partial) {
    List<Row> goals = new ArrayList<>(),
        raw = new ArrayList<>(),
        steps = new ArrayList<>(),
        taken = new ArrayList<>();
    int ready = 0;
    double sum = 0;
    for (var e : p.goals.entrySet()) {
      long n = Math.min(e.getValue(), p.taken.getOrDefault(e.getKey(), 0L));
      goals.add(new Row(e.getKey(), n, e.getValue(), 3));
      if (n == e.getValue()) ready++;
      sum += (double) n / e.getValue();
    }
    p.raw.forEach((k, v) -> raw.add(new Row(k, v, 0, 1)));
    p.runs.forEach(
        (id, n) -> {
          var r = p.steps.get(id);
          if (r != null && !p.locked.containsKey(id)) {
            String k = r.outputs().getFirst().key();
            for (String key : p.goals.keySet())
              if (r.makes(key)) {
                k = key;
                break;
              }
            steps.add(new Row(k, n, 0, 2));
          }
        });
    p.taken.forEach((k, v) -> taken.add(new Row(k, v, 0, 4)));
    List<Row> rows = new ArrayList<>();
    switch (preset) {
      case 1 -> rows.addAll(raw);
      case 2 -> rows.addAll(steps);
      case 3 -> rows.addAll(goals);
      case 4 -> rows.addAll(taken);
      case 5 -> {
        rows.addAll(goals);
        rows.addAll(raw);
        rows.addAll(steps);
        rows.addAll(taken);
      }
      default -> {}
    }
    boolean uncertain =
        partial
            || !p.cycles.isEmpty()
            || !p.locked.isEmpty()
            || !p.random.isEmpty()
            || !p.pending.isEmpty();
    int percent =
        goals.isEmpty()
            ? 0
            : ready == goals.size() ? 100 : Math.min(99, (int) (100 * sum / goals.size()));
    return new View(ready, goals.size(), percent, uncertain, List.copyOf(rows));
  }
}
