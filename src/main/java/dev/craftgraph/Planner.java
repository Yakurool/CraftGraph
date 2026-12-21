package dev.craftgraph;

import static java.lang.Math.*;

import java.util.*;

/** Pure resource planner. All quantities are whole items or millibuckets. */
public final class Planner {
  /** An explicit source choice distinguishes mined materials from unknown recipes. */
  public static final String RAW = "@raw";

  public record Input(String key, long count, int cell, boolean tool) {
    public Input {
      if (count < 1) throw new IllegalArgumentException(key);
    }
  }

  /** A negative chance denotes a known random output with no published rate. */
  public record Output(String key, long count, double chance) {
    public Output {
      if (!Double.isFinite(chance) || chance <= 0) chance = -1;
      if (count < 1) throw new IllegalArgumentException(key);
    }
  }

  public record Recipe(
      String id,
      String method,
      String station,
      boolean grid,
      List<Input> inputs,
      List<Output> outputs) {
    public Recipe {
      inputs = List.copyOf(inputs);
      outputs = List.copyOf(outputs);
    }

    long yieldOf(String key, boolean guaranteed) {
      long sum = 0;
      for (Output o : outputs)
        if (o.key.equals(key) && (!guaranteed || o.chance >= 1)) sum = addExact(sum, o.count);
      return sum;
    }

    public boolean makes(String key) {
      return yieldOf(key, false) > 0;
    }
  }

  public interface Book {
    List<Recipe> recipes(String key);

    String preference(String key);

    default String locked(Recipe r) {
      return null;
    }

    default String unavailable(String key) {
      return null;
    }

    default List<String> options(String key) {
      return List.of();
    }
  }

  public record Cycle(List<String> path, int from) {}

  public record Link(String source, String target, String item) {}

  public static final class Plan {
    public final Map<String, Long> goals = new LinkedHashMap<>(),
        need = new LinkedHashMap<>(),
        raw = new LinkedHashMap<>(),
        leftover = new LinkedHashMap<>(),
        runs = new LinkedHashMap<>(),
        taken = new LinkedHashMap<>(),
        spent = new LinkedHashMap<>();
    public final Map<String, Recipe> selected = new LinkedHashMap<>(),
        steps = new LinkedHashMap<>();
    public final Set<String> pending = new LinkedHashSet<>(),
        random = new LinkedHashSet<>(),
        stale = new HashSet<>();
    public final Map<String, String> locked = new LinkedHashMap<>();
    public final Set<Link> links = new LinkedHashSet<>();
    public final List<Cycle> cycles = new ArrayList<>();
    public String root;

    public String node(String k) {
      Recipe r = selected.get(k);
      return r != null && steps.containsKey(r.id) ? r.id : "raw/" + k;
    }
  }

  private final Book book;
  private final Plan p = new Plan();
  private final Set<String> seen = new HashSet<>(), blocked = new HashSet<>();
  private final List<String> stack = new ArrayList<>();
  private final Map<String, Recipe> all = new LinkedHashMap<>();
  private final Map<String, List<String>> claims = new LinkedHashMap<>();
  private final Map<String, List<Recipe>> supply = new HashMap<>();
  private final Map<String, Long> stock;

  private Planner(Book book, Map<String, Long> goals, Map<String, Long> stock) {
    this.book = book;
    if (goals.isEmpty()) throw new IllegalArgumentException("Пустой проект");
    goals.forEach(
        (key, n) -> {
          if (key == null || key.isBlank() || n == null || n < 1)
            throw new IllegalArgumentException("Недопустимая цель");
          p.goals.put(key, n);
        });
    p.root = p.goals.keySet().iterator().next();
    this.stock = stock;
  }

  public static Plan solve(Book book, String root, long amount, Map<String, Long> inventory) {
    return solveMany(book, Map.of(root, amount), inventory);
  }

  public static Plan solveMany(Book book, Map<String, Long> goals, Map<String, Long> inventory) {
    Planner calc = new Planner(book, goals, inventory);
    for (String k : calc.p.goals.keySet()) calc.visit(k);
    calc.balance();
    return calc.p;
  }

  private void visit(String k) {
    int start = stack.indexOf(k);
    if (start >= 0) {
      List<String> path = new ArrayList<>(stack);
      path.add(k);
      Cycle cycle = new Cycle(List.copyOf(path), start);
      if (!p.cycles.contains(cycle)) p.cycles.add(cycle);
      blocked.addAll(stack.subList(start, stack.size()));
      return;
    }
    if (!seen.add(k)) return;
    if (stack.size() > 512 || seen.size() > 10000)
      throw new IllegalStateException("Слишком большой граф");
    List<Recipe> list = book.recipes(k).stream().distinct().toList();
    String pref = book.preference(k);
    if (RAW.equals(pref)) return;
    Recipe r = null;
    if (pref != null) {
      for (Recipe candidate : list)
        if (candidate.id.equals(pref)) {
          r = candidate;
          break;
        }
      if (r == null) p.stale.add(k);
    } else if (list.size() == 1) r = list.get(0);
    if (r == null) {
      String reason = book.unavailable(k);
      if (list.isEmpty() && (pref != null || reason != null))
        p.locked.put(p.node(k), reason == null ? "Сохранённый рецепт недоступен" : reason);
      else if (!list.isEmpty() && list.stream().allMatch(v -> book.locked(v) != null))
        p.locked.put(p.node(k), book.locked(list.getFirst()));
      else if (!list.isEmpty() || pref != null) p.pending.add(k);
      return;
    }
    String lock = book.locked(r);
    if (lock != null) {
      p.locked.put(p.node(k), lock);
      return;
    }
    // A copy using an existing reusable template cannot produce the first template.
    if (pref == null && r.inputs.stream().anyMatch(i -> i.tool && i.key.equals(k))) return;
    if (!r.makes(k)) throw new IllegalArgumentException("Нет выхода " + k);
    p.selected.put(k, r);
    claims.computeIfAbsent(r.id, x -> new ArrayList<>()).add(k);
    if (all.putIfAbsent(r.id, r) == null) {
      for (Output out : r.outputs)
        if (out.chance >= 1) {
          var producers = supply.computeIfAbsent(out.key, x -> new ArrayList<>());
          if (!producers.contains(r)) producers.add(r);
        }
    }
    stack.add(k);
    for (Input in : r.inputs) visit(in.key);
    stack.remove(stack.size() - 1);
  }

  private static void plus(Map<String, Long> map, String key, long n) {
    if (n > 0) map.merge(key, n, Math::addExact);
  }

  private long runs(Recipe r) {
    return p.runs.getOrDefault(r.id, 0L);
  }

  private long deficit(String k, Recipe own) {
    long left = p.need.getOrDefault(k, 0L) - p.taken.getOrDefault(k, 0L);
    for (Recipe other : supply.getOrDefault(k, List.of())) {
      if (other != own && left > 0 && !dependsOn(other, k, new HashSet<>()))
        left -= multiplyExact(runs(other), other.yieldOf(k, true));
    }
    return max(0, left);
  }

  // A by-product cannot seed a process which depends on that same resource.
  private boolean dependsOn(Recipe r, String k, Set<String> checked) {
    if (!checked.add(r.id)) return false;
    for (Input i : r.inputs) {
      Recipe child = p.selected.get(i.key);
      if (i.key.equals(k) || child != null && dependsOn(child, k, checked)) return true;
    }
    return false;
  }

  private void demand() {
    p.need.clear();
    p.taken.clear();
    p.spent.clear();
    p.need.putAll(p.goals);
    Map<String, Long> tools = new HashMap<>();
    for (Recipe r : all.values())
      if (runs(r) > 0) {
        Map<String, Long> simultaneous = new HashMap<>();
        for (Input i : r.inputs) {
          if (i.tool) plus(simultaneous, i.key, i.count);
          else plus(p.need, i.key, multiplyExact(runs(r), i.count));
        }
        simultaneous.forEach((k, v) -> tools.merge(k, v, Math::max));
      }
    tools.forEach((k, v) -> plus(p.need, k, v));
    if (stock.isEmpty()) return;
    Map<String, Long> left = new HashMap<>(stock);
    // Reserve exact items first, then consume accepted alternatives once.
    p.need.forEach((k, v) -> take(left, k, k, v));
    p.need.forEach(
        (k, v) -> {
          for (String option : book.options(k))
            take(left, k, option, v - p.taken.getOrDefault(k, 0L));
        });
  }

  private void take(Map<String, Long> left, String key, String variant, long desired) {
    long have = left.getOrDefault(variant, 0L), used = min(desired, have);
    if (used > 0) {
      plus(p.taken, key, used);
      plus(p.spent, variant, used);
      left.put(variant, have - used);
    }
  }

  // Allocate spare guaranteed co-products to alternative slots only after
  // reserving all exact requirements. A surplus unit can cover one slot.
  private final Map<String, Long> groupedUse = new HashMap<>();

  private void applySurplus() {
    Map<String, Long> spare = new LinkedHashMap<>();
    Map<String, Set<String>> contributors = new HashMap<>();
    for (Recipe r : p.steps.values())
      for (Output o : r.outputs)
        if (o.chance >= 1 && runs(r) > 0) {
          plus(spare, o.key, multiplyExact(runs(r), o.count));
          contributors.computeIfAbsent(o.key, k -> new LinkedHashSet<>()).add(r.id);
        }
    spare.replaceAll(
        (k, n) -> max(0, n - (p.need.getOrDefault(k, 0L) - p.taken.getOrDefault(k, 0L))));
    for (String group : new ArrayList<>(p.raw.keySet())) {
      long left = p.raw.get(group);
      for (String option : book.options(group)) {
        long available = spare.getOrDefault(option, 0L);
        if (available == 0) continue;
        var ids = contributors.get(option);
        if (ids.stream().anyMatch(id -> dependsOn(p.steps.get(id), group, new HashSet<>())))
          continue;
        long used = min(left, available);
        spare.put(option, available - used);
        plus(groupedUse, option, used);
        left -= used;
        for (Recipe r : p.steps.values())
          if (r.inputs.stream().anyMatch(i -> i.key.equals(group)))
            for (String id : ids) p.links.add(new Link(id, r.id, group));
        if (left == 0) break;
      }
      if (left == 0) p.raw.remove(group);
      else p.raw.put(group, left);
    }
  }

  private void balance() {
    // Recompute total demand before rounding. Revisit upstream batches when
    // another branch starts producing a usable surplus.
    int limit = 4 * all.size() + 16;
    while (true) {
      demand();
      boolean changed = false;
      for (Recipe r : all.values()) {
        long n = 0;
        for (String k : claims.get(r.id)) {
          if (blocked.contains(k)) continue;
          long missing = deficit(k, r);
          if (missing == 0) continue;
          long batch = r.yieldOf(k, true);
          if (batch == 0) batch = r.yieldOf(k, false);
          n = max(n, 1 + (missing - 1) / batch);
        }
        if (n != runs(r)) {
          if (n == 0) p.runs.remove(r.id);
          else p.runs.put(r.id, n);
          changed = true;
        }
      }
      if (!changed) break;
      if (--limit < 0) throw new IllegalStateException("Не удалось согласовать побочные выходы");
    }
    p.cycles.removeIf(
        c ->
            p.need.getOrDefault(c.path.get(c.from), 0L)
                <= p.taken.getOrDefault(c.path.get(c.from), 0L));
    Set<String> cycleKeys = new HashSet<>();
    for (Cycle c : p.cycles) cycleKeys.addAll(c.path.subList(c.from, c.path.size()));
    for (Recipe r : all.values())
      if (runs(r) > 0 || claims.get(r.id).stream().anyMatch(cycleKeys::contains)) {
        p.steps.put(r.id, r);
        for (Output o : r.outputs) if (o.chance < 1) p.random.add(o.key);
      }
    for (String k : p.need.keySet()) {
      Recipe own = p.selected.get(k);
      long missing = deficit(k, own);
      if (missing == 0) {
        p.pending.remove(k);
        p.locked.remove(p.node(k));
      } else if (p.locked.containsKey(p.node(k))) continue;
      else if (own == null && !p.pending.contains(k)) p.raw.put(k, missing);
    }
    p.pending.retainAll(p.need.keySet());
    p.locked.keySet().removeIf(id -> !p.need.containsKey(id.substring(4)));
    applySurplus();
    for (Recipe r : p.steps.values())
      for (Input i : r.inputs) {
        String k = i.key;
        if (p.raw.containsKey(k)
            || p.pending.contains(k)
            || p.steps.containsKey(p.node(k))
            || p.locked.containsKey(p.node(k))) p.links.add(new Link(p.node(k), r.id, k));
        for (Recipe other : supply.getOrDefault(k, List.of()))
          if (other != r && runs(other) > 0 && !dependsOn(other, k, new HashSet<>()))
            p.links.add(new Link(other.id, r.id, k));
      }
    // Propagate only along dependencies still needed after stock and co-product credits.
    var consumers = new HashMap<String, List<Link>>();
    for (Link l : p.links) consumers.computeIfAbsent(l.source(), x -> new ArrayList<>()).add(l);
    var queue = new ArrayDeque<>(p.locked.keySet());
    while (!queue.isEmpty()) {
      var source = queue.removeFirst();
      for (Link l : consumers.getOrDefault(source, List.of())) {
        if (p.locked.putIfAbsent(l.target(), p.locked.get(source)) == null) queue.add(l.target());
      }
    }

    // Only credit actual, guaranteed output. Never expose the output of a gated step,
    // or count the player's unused inventory as newly crafted surplus.
    for (Recipe r : p.steps.values()) {
      if (p.locked.containsKey(r.id) || runs(r) == 0) continue;
      for (Output o : r.outputs)
        if (o.chance >= 1) plus(p.leftover, o.key, multiplyExact(runs(r), o.count));
    }
    p.leftover.replaceAll(
        (key, made) -> {
          long reserved = p.need.getOrDefault(key, 0L) - p.taken.getOrDefault(key, 0L);
          return max(0, made - reserved - groupedUse.getOrDefault(key, 0L));
        });
    p.leftover.values().removeIf(n -> n == 0);
  }
}
