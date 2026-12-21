package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.math.BigDecimal;
import java.util.*;

final class Costs {
  record Cost(String type, String name, BigDecimal value, boolean output, String icon) {
    Cost scale(long n) {
      return new Cost(type, name, value.multiply(BigDecimal.valueOf(n)), output, icon);
    }

    String display() {
      return (output ? "+ " : "") + value.stripTrailingZeros().toPlainString().replace('.', ',');
    }
  }

  static List<Cost> total(Plan p, Map<String, List<Cost>> data, Set<String> hidden) {
    var sums = new LinkedHashMap<List<String>, Cost>();
    p.runs.forEach(
        (id, n) -> {
          if (p.locked.containsKey(id)) return;
          for (Cost c : data.getOrDefault(id, List.of()))
            if (!hidden.contains(c.type))
              sums.merge(
                  List.of(c.type, c.name, "" + c.output),
                  c.scale(n),
                  (a, b) -> new Cost(a.type, a.name, a.value.add(b.value), a.output, a.icon));
        });
    return List.copyOf(sums.values());
  }
}
