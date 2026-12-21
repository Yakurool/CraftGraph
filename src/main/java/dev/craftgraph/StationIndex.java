package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;
import java.util.function.Function;

/** One catalog snapshot per open picker. Hidden recipes never reach the diagram renderer. */
final class StationIndex {
  record Row(Recipe recipe, String reason) {}

  record Group(String id, String label, String icon, List<Row> rows) {}

  record Cursor(String station, int page) {}

  final List<Group> groups;

  static String id(Recipe r) {
    if (r.grid()) return "@craft";
    return r.station().isBlank() ? "@" + r.method() : r.station();
  }

  StationIndex(List<Recipe> recipes, Function<Recipe, String> lock, Set<String> favorites) {
    var map = new LinkedHashMap<String, List<Row>>();
    var seen = new HashSet<String>();
    for (var r : recipes)
      if (seen.add(r.id())) {
        var reason = lock.apply(r);
        map.computeIfAbsent(reason == null ? id(r) : "@closed", k -> new ArrayList<>())
            .add(new Row(r, reason));
      }
    var result = new ArrayList<Group>();
    for (var e : map.entrySet()) {
      var rows = e.getValue();
      boolean closed = e.getKey().equals("@closed");
      if (!closed) rows.sort(Comparator.comparing(a -> !favorites.contains(a.recipe().id())));
      var r = rows.getFirst().recipe();
      result.add(
          new Group(
              e.getKey(),
              closed ? "Закрыто" : r.grid() ? "Верстак" : r.method(),
              closed ? "" : r.station(),
              List.copyOf(rows)));
    }
    result.sort(Comparator.comparing(g -> g.id().equals("@closed")));
    groups = List.copyOf(result);
  }

  Cursor open(Cursor old, String preferred, int per) {
    if (groups.isEmpty()) return new Cursor("", 0);
    if (old != null)
      for (var group : groups)
        if (group.id().equals(old.station()))
          return new Cursor(old.station(), clamp(group, old.page(), per));
    for (var group : groups)
      for (int j = 0; j < group.rows().size(); j++)
        if (group.rows().get(j).recipe().id().equals(preferred))
          return new Cursor(group.id(), j / Math.max(1, per));
    return new Cursor(groups.getFirst().id(), 0);
  }

  static int clamp(Group g, int page, int per) {
    return Math.clamp(page, 0, (g.rows().size() - 1) / Math.max(1, per));
  }
}
