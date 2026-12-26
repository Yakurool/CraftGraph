package dev.craftgraph;

import static dev.craftgraph.Layout72.*;
import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;

final class Edit72 {
  final TreeScreen t;
  final Set<String> group = new LinkedHashSet<>();
  final Map<String, Point> pins = new LinkedHashMap<>();
  final Map<String, Card> base = new LinkedHashMap<>(), drag = new LinkedHashMap<>();
  final Map<String, Integer> levels = new HashMap<>();
  Map<String, Card> preserve = Map.of();
  boolean box, restored, quiet, aligning;
  double startX, startY, endX, endY;
  int dir = -1;

  record Camera(double x, double y, double z) {}

  record State(
      Set<String> open,
      Set<String> closed,
      Map<String, int[]> shifts,
      Map<String, Point> fixed,
      int count,
      Planner.Recipe initial,
      Camera camera) {}

  record Mark(long n, long carried) {}

  record Action(
      String scope,
      State from,
      State to,
      String key,
      String before,
      String after,
      Mark oldMark,
      Mark newMark) {}

  Edit72(TreeScreen t) {
    this.t = t;
  }

  Camera camera() {
    return new Camera(t.dx, t.dy, t.zoom);
  }

  void camera(Camera a) {
    if (a == null
        || !Double.isFinite(a.x + a.y + a.z)
        || abs(a.x) > 5000000
        || abs(a.y) > 5000000
        || a.z < .1
        || a.z > 3) return;
    t.dx = a.x;
    t.dy = a.y;
    t.zoom = a.z;
    restored = true;
  }

  State save() {
    return new State(
        Set.copyOf(t.expanded),
        Set.copyOf(t.closed),
        Map.copyOf(t.offsets),
        Map.copyOf(pins),
        t.count,
        t.initial,
        camera());
  }

  void commit(State old) {
    commit(old, null, null, null);
  }

  Mark mark(String k) {
    Progress p = Orders.progress(t);
    return new Mark(p.marked.getOrDefault(k, 0L), p.carried.getOrDefault(k, 0L));
  }

  void commit(State old, String key, String before, Mark m) {
    if (quiet || old == null) return;
    t.redo.clear();
    t.undo.push(
        new Action(
            t.scope(),
            old,
            save(),
            key,
            before,
            key == null || m != null ? null : t.stored(key),
            m,
            m == null ? null : mark(key)));
    if (t.undo.size() > 100) t.undo.removeLast();
  }

  void shift(boolean back) {
    var from = back ? t.undo : t.redo;
    if (from.isEmpty()) {
      t.notice = back ? "История пуста" : "Повторять нечего";
      return;
    }
    Action a = from.peek();
    boolean progress = a.oldMark != null;
    if (!a.scope.equals(t.scope())
        || a.key != null
            && (progress
                ? mark(a.key).n != (back ? a.newMark : a.oldMark).n
                : !Objects.equals(t.stored(a.key), back ? a.after : a.before))) {
      t.notice = "Данные изменились в другой вкладке";
      return;
    }
    State s = back ? a.from : a.to;
    quiet = true;
    try {
      if (progress) {
        Mark m = back ? a.oldMark : a.newMark;
        Orders.progress(t).set(a.key, m.n, min(m.carried, t.c.bag().getOrDefault(a.key, 0L)), true);
        Profiles.save();
      } else if (a.key != null) t.writeChoice(a.key, back ? a.before : a.after);
      group.clear();
      t.expanded.clear();
      t.expanded.addAll(s.open);
      t.closed.clear();
      t.closed.addAll(s.closed);
      t.offsets.clear();
      t.offsets.putAll(s.shifts);
      pins.clear();
      pins.putAll(s.fixed);
      t.count = s.count;
      t.initial = s.initial;
      if (t.amount != null) t.amount.setValue("" + s.count);
      t.stationPicker.invalidate();
      t.rebuild();
      camera(s.camera);
      if (progress || Tracker.tracks(t)) Tracker.update(true);
      Mini.dirty = true;
      from.pop();
      (back ? t.redo : t.undo).push(a);
      t.notice = back ? "Изменение отменено" : "Изменение повторено";
    } finally {
      quiet = false;
    }
  }

  static Card at(Card c, int x, int y) {
    return new Card(c.id(), c.key(), x, y, c.w(), c.h());
  }

  Box rect(Card c) {
    int head = t.goalLabels.containsKey(c.id()) ? 30 : 0;
    return new Box(c.x(), c.y() - head, c.w(), c.h() + head);
  }

  void place(Map<String, Integer> depth) {
    levels.clear();
    levels.putAll(depth);
    int direction = Options.get("direction");
    if (dir != -1 && dir != direction) {
      preserve = Map.of();
      t.offsets.clear();
    }
    dir = direction;
    base.clear();
    t.cards.replaceAll(
        (id, c) -> {
          var p = oriented(c.x(), c.y(), dir < 2 ? c.w() : c.h(), dir < 2 ? c.h() : c.w(), dir);
          Card raw =
              new Card(id, c.key(), p.x(), p.y(), dir < 2 ? c.w() : c.h(), dir < 2 ? c.h() : c.w());
          base.put(id, raw);
          if (pins.containsKey(id)) return at(raw, pins.get(id).x(), pins.get(id).y());
          Card old = preserve.get(id);
          if (old != null) return at(raw, old.x(), old.y());
          int[] o = t.offsets.get(id);
          return o == null ? raw : at(raw, raw.x() + o[0], raw.y() + o[1]);
        });
    if (!pins.isEmpty() || !preserve.isEmpty() || !t.offsets.isEmpty() || dir >= 2) {
      var index = new Index();
      var list = new ArrayList<>(t.cards.values());
      list.sort(
          Comparator.comparingInt(
              c ->
                  aligning && preserve.containsKey(c.id()) ? -1
                      : pins.containsKey(c.id()) ? 0
                      : preserve.containsKey(c.id()) ? 1 : t.offsets.containsKey(c.id()) ? 2 : 3));
      for (Card c : list) {
        // Only an explicit alignment may displace a pin. Outside the branch is immutable.
        if (aligning ? !preserve.containsKey(c.id()) : !pins.containsKey(c.id())) {
          var delta = index.nearest(List.of(rect(c)), 0, 0, 8);
          c = at(c, c.x() + delta.x(), c.y() + delta.y());
          t.cards.put(c.id(), c);
          if (!preserve.isEmpty() || aligning && pins.containsKey(c.id())) store(c);
        }
        index.add(rect(c));
      }
    }
    group.retainAll(t.cards.keySet());
  }

  void store(Card c) {
    Card a = base.get(c.id());
    if (pins.containsKey(c.id())) pins.put(c.id(), new Point(c.x(), c.y()));
    if (a.x() == c.x() && a.y() == c.y()) t.offsets.remove(c.id());
    else t.offsets.put(c.id(), new int[] {c.x() - a.x(), c.y() - a.y()});
  }

  void pin(String id) {
    Card c = t.cards.get(id);
    if (c == null) return;
    State old = save();
    if (pins.remove(id) == null) pins.put(id, new Point(c.x(), c.y()));
    else store(c);
    commit(old);
  }

  void choose(String k, String id) {
    State old = save();
    String before = t.stored(k);
    String prior = t.p.node(k);
    Card anchor = t.cards.get(prior);
    if (anchor == null && t.selected != null) anchor = t.cards.get(t.p.node(t.selected));
    preserve = new LinkedHashMap<>(t.cards);
    t.writeChoice(k, id);
    t.modal = null;
    if (k.equals(t.root)) t.initial = null;
    try {
      t.rebuild();
      String next = t.p.node(t.c.variant(k));
      if (!prior.equals(next)) {
        if (t.expanded.remove(prior) || prior.startsWith("raw/") && !next.startsWith("raw/"))
          t.expanded.add(next);
        if (pins.containsKey(prior)) pins.put(next, pins.remove(prior));
        if (!t.cards.containsKey(prior)) t.offsets.remove(prior);
        if (anchor != null && anchor.id().equals(prior)) preserve.put(next, anchor);
        t.layout();
      }
      Card c = t.cards.get(next);
      if (anchor != null && !anchor.id().equals(prior)) c = t.cards.get(anchor.id());
      if (c != null && anchor != null) {
        t.dx += (anchor.x() + anchor.w() * .5 - c.x() - c.w() * .5) * t.zoom;
        t.dy += (anchor.y() + anchor.h() * .5 - c.y() - c.h() * .5) * t.zoom;
      }
    } finally {
      preserve = Map.of();
    }
    commit(old, k, before, null);
  }

  Card hit(double x, double y) {
    double px = (x - t.dx) / t.zoom, py = (y - t.dy) / t.zoom;
    for (Card c : t.cards.values())
      if (px >= c.x() && px < c.x() + c.w() && py >= c.y() && py < c.y() + c.h()) return c;
    return null;
  }

  boolean press(double x, double y, boolean shift, boolean ctrl) {
    Card a = hit(x, y);
    if (ctrl && a != null) {
      if (!group.remove(a.id())) group.add(a.id());
      return true;
    }
    if (shift) {
      box = true;
      startX = endX = x;
      startY = endY = y;
      group.clear();
      return true;
    }
    if (a == null) {
      group.clear();
      return false;
    }
    if (!group.contains(a.id())) group.clear();
    if (group.contains(a.id())
        || (y - t.dy) / t.zoom - a.y() < 16 && (x - t.dx) / t.zoom - a.x() < a.w() - 20) {
      t.moving = a.id();
      t.moved = false;
      startX = x;
      startY = y;
      drag.clear();
      if (group.isEmpty()) drag.put(a.id(), a);
      else for (String id : group) drag.put(id, t.cards.get(id));
      return true;
    }
    return false;
  }

  void move(double x, double y) {
    endX = x;
    endY = y;
    if (box) {
      group.clear();
      for (var c : t.cards.values())
        if (c.x() * t.zoom + t.dx <= max(x, startX)
            && c.y() * t.zoom + t.dy <= max(y, startY)
            && (c.x() + c.w()) * t.zoom + t.dx >= min(x, startX)
            && (c.y() + c.h()) * t.zoom + t.dy >= min(y, startY)) group.add(c.id());
      return;
    }
    if (!t.moved && hypot(x - startX, y - startY) < 2) return;
    t.moved = true;
    Card a = drag.get(t.moving);
    int grid = Options.get("snap");
    int u = snap(a.x() + (int) round((x - startX) / t.zoom), grid) - a.x(),
        v = snap(a.y() + (int) round((y - startY) / t.zoom), grid) - a.y();
    drag.forEach((id, c) -> t.cards.put(id, at(c, c.x() + u, c.y() + v)));
    t.routeLinks(levels);
  }

  void drop() {
    State old = save();
    var index = new Index();
    for (Card c : t.cards.values()) if (!drag.containsKey(c.id())) index.add(rect(c));
    var boxes = drag.keySet().stream().map(t.cards::get).map(this::rect).toList();
    Point d = index.nearest(boxes, 0, 0, Options.get("snap"));
    for (String id : drag.keySet()) {
      Card c = t.cards.get(id);
      c = at(c, c.x() + d.x(), c.y() + d.y());
      store(c);
      t.cards.put(id, c);
    }
    t.routeLinks(levels);
    commit(old);
  }
}
