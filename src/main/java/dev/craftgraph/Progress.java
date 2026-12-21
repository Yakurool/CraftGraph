package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

/** Only deposited units add to the bag. A partial transfer reduces the overlap. */
final class Progress {
  final Map<String, Long> marked = new TreeMap<>(), carried = new TreeMap<>();

  private transient Map<String, Transfer> tracking;

  private static final class Transfer {
    long bag, storage, in, out, lastIn, lastOut;

    Transfer(long b, long s) {
      bag = b;
      storage = s;
    }
  }

  // Match inventory and container changes in either packet order, within one refresh window.
  boolean observeLinked(
      Map<String, Long> bag, Map<String, Long> storage, boolean valid, long tick) {
    boolean changed = observe(bag);
    if (!valid) {
      tracking = null;
      return changed;
    }
    if (tracking == null) tracking = new HashMap<>();
    for (var k : marked.keySet()) {
      long b = bag.getOrDefault(k, 0L), s = storage.getOrDefault(k, 0L);
      var t = tracking.computeIfAbsent(k, z -> new Transfer(b, s));
      if (tick - t.lastIn > 40 || tick < t.lastIn) t.in = 0;
      if (tick - t.lastOut > 40 || tick < t.lastOut) t.out = 0;
      if (b > t.bag) {
        t.in = Credit71.sum(t.in, b - t.bag);
        t.lastIn = tick;
      } else if (b < t.bag) t.in = Math.max(0, t.in - (t.bag - b));
      if (s < t.storage) {
        t.out = Credit71.sum(t.out, t.storage - s);
        t.lastOut = tick;
      } else if (s > t.storage) t.out = Math.max(0, t.out - (s - t.storage));
      t.bag = b;
      t.storage = s;
      long returned = Math.min(t.in, t.out);
      if (returned > 0) {
        t.in -= returned;
        t.out -= returned;
        long before = carried.getOrDefault(k, 0L);
        long same = Math.min(Math.min(b, marked.get(k)), Credit71.sum(before, returned));
        if (same > before) {
          carried.put(k, same);
          changed = true;
        }
      }
    }
    return changed;
  }

  void set(String key, long n, long bag, boolean includes) {
    if (tracking != null) tracking.remove(key);
    if (n < 0 || bag < 0) throw new IllegalArgumentException();
    if (n == 0) marked.remove(key);
    else marked.put(key, n);
    long same = includes ? Math.min(n, bag) : 0;
    if (same == 0) carried.remove(key);
    else carried.put(key, same);
  }

  boolean observe(Map<String, Long> bag) {
    boolean changed = false;
    for (String k : new ArrayList<>(carried.keySet())) {
      long n = Math.min(marked.getOrDefault(k, 0L), bag.getOrDefault(k, 0L));
      if (n < carried.get(k)) {
        if (n <= 0) carried.remove(k);
        else carried.put(k, n);
        changed = true;
      }
    }
    return changed;
  }

  Map<String, Long> pool(Map<String, Long> bag) {
    var all = new HashMap<>(bag);
    marked.forEach(
        (k, m) -> {
          long n = Math.max(0, bag.getOrDefault(k, 0L) - carried.getOrDefault(k, 0L));
          all.put(k, n > Long.MAX_VALUE - m ? Long.MAX_VALUE : n + m);
        });
    return all;
  }

  // A deposited item may already be visible in a linked container.
  // Never count the same quantity twice when its location is unknown.
  Map<String, Long> combined(Map<String, Long> bag, Map<String, Long> storage) {
    return Credit71.pool(bag, storage, marked, carried);
  }

  static long missing(Plan p, String k) {
    return Math.max(0, p.need.getOrDefault(k, 0L) - p.taken.getOrDefault(k, 0L));
  }

  static boolean done(Plan p, String k) {
    return p.need.containsKey(k) && missing(p, k) == 0;
  }

  static int percent(Plan full, Plan live) {
    double sum = 0;
    int count = 0;
    for (var r : full.steps.values()) {
      if (!full.runs.containsKey(r.id())) continue;
      double remaining = 0;
      for (var out : r.outputs()) {
        String k = out.key();
        if (full.node(k).equals(r.id()))
          remaining =
              Math.max(
                  remaining,
                  (double) missing(live, k) / Math.max(1, full.need.getOrDefault(k, 1L)));
      }
      if (!live.runs.containsKey(r.id())) remaining = 0;
      sum += 1 - Math.min(1, remaining);
      count++;
    }
    if (count == 0)
      for (var e : full.goals.entrySet()) {
        sum += 1 - Math.min(1, (double) missing(live, e.getKey()) / e.getValue());
        count++;
      }
    boolean open =
        !live.pending.isEmpty()
            || !live.cycles.isEmpty()
            || !live.locked.isEmpty()
            || !live.runs.isEmpty()
            || !live.raw.isEmpty();
    return count == 0 ? 0 : Math.min(open ? 99 : 100, (int) Math.round(100 * sum / count));
  }

  static void completedLinks(Plan p) {
    for (var r : p.steps.values())
      if (!p.locked.containsKey(r.id()))
        for (var input : r.inputs())
          if (done(p, input.key()) && !p.node(input.key()).equals(r.id()))
            p.links.add(new Link(p.node(input.key()), r.id(), input.key()));
  }
}
