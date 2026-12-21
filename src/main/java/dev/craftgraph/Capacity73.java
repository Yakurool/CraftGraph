package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;
import java.util.function.LongFunction;

/** Calculate additional products using one immutable snapshot of the chosen inputs. */
final class Capacity73 {
  enum Stop {
    STOCK,
    LIMIT,
    LOCKED,
    CHOICE,
    CYCLE,
    CHANCE,
    NO_RECIPE,
    OVERFLOW,
    CO_PRODUCT,
    INCOMPLETE
  }

  record Result(long count, Stop stop, Map<String, Long> shortage) {
    boolean exact() {
      return stop == Stop.STOCK;
    }

    String hint() {
      return switch (stop) {
        case STOCK -> count == 0 ? "Не хватает материалов" : "Можно изготовить ещё " + count;
        case LIMIT -> "Можно изготовить не меньше " + count + " • предел поля количества";
        case LOCKED -> "Дальше нужен закрытый рецепт";
        case CHOICE -> "Для продолжения выберите рецепт";
        case CYCLE -> "Ошибка: бесконечный цикл";
        case CHANCE -> "Результат зависит от случайного выхода";
        case NO_RECIPE -> "Для предмета не выбран способ изготовления";
        case OVERFLOW -> "Количество слишком велико для расчёта";
        case CO_PRODUCT -> "Побочные продукты меняют расход между партиями";
        case INCOMPLETE -> "Недостаточно данных о рецепте";
      };
    }
  }

  static Map<String, Long> materials(Map<String, Long> available, String target) {
    var stock = new HashMap<>(available);
    stock.remove(target);
    return Map.copyOf(stock);
  }

  static Result stop(long n, Stop reason) {
    return new Result(n, reason, Map.of());
  }

  // Only a random output actually required by this plan makes the yield uncertain.
  // Random bonuses (e.g. sawdust from cutting planks) never block the main product.
  private static Stop issue(Plan p) {
    if (!p.cycles.isEmpty()) return Stop.CYCLE;
    if (!p.locked.isEmpty()) return Stop.LOCKED;
    if (!p.pending.isEmpty()) return Stop.CHOICE;
    if (!p.selected.containsKey(p.root)) return Stop.NO_RECIPE;
    for (var entry : p.selected.entrySet()) {
      var key = entry.getKey();
      var r = entry.getValue();
      if (p.runs.getOrDefault(r.id(), 0L) == 0
          || p.need.getOrDefault(key, 0L) <= p.taken.getOrDefault(key, 0L)) continue;
      if (r.yieldOf(key, true) == 0) return Stop.CHANCE;
    }
    return null;
  }

  /**
   * When increasing a batch also makes extra inputs for a different branch, feasibility need not be
   * monotone. Do not label a binary-search bound exact then.
   */
  static boolean sharedOutput(Plan p) {
    Set<String> inputs = new HashSet<>();
    for (Recipe r : p.selected.values()) for (Input i : r.inputs()) inputs.add(i.key());
    for (Recipe r : p.selected.values()) {
      for (Output o : r.outputs()) {
        if (o.chance() < 1 || !inputs.contains(o.key())) continue;
        Recipe other = p.selected.get(o.key());
        if (other == null || !other.id().equals(r.id())) return true;
      }
    }
    return false;
  }

  // With cross-branch byproducts, a higher request may succeed where a lower one
  // fails. Bound the total independently per input, ignoring shared consumption.
  // Relaxation can overestimate production but must never exclude a feasible count.
  private static final class Bound {
    final Book book;
    final Map<String, Long> pool;
    final Map<String, List<Recipe>> supply = new HashMap<>();
    final Map<String, Long> memo = new HashMap<>();

    Bound(Book book, Map<String, Long> pool, Plan p) {
      this.book = book;
      this.pool = pool;
      for (Recipe r : new LinkedHashSet<>(p.selected.values()))
        for (Output o : r.outputs())
          if (o.chance() >= 1) supply.computeIfAbsent(o.key(), k -> new ArrayList<>()).add(r);
    }

    long bound(String k) {
      Long seen = memo.putIfAbsent(k, Long.MAX_VALUE);
      if (seen != null) return seen;
      long total = pool.getOrDefault(k, 0L);
      for (String option : book.options(k)) total = Math.addExact(total, bound(option));
      for (Recipe r : supply.getOrDefault(k, List.of())) {
        long runs = Long.MAX_VALUE;
        for (Input i : r.inputs()) if (!i.tool()) runs = Math.min(runs, bound(i.key()) / i.count());
        if (runs == Long.MAX_VALUE) return Long.MAX_VALUE;
        total = Math.addExact(total, Math.multiplyExact(runs, r.yieldOf(k, true)));
      }
      memo.put(k, total);
      return total;
    }
  }

  static Result calculate(Book book, String root, Map<String, Long> available, long limit) {
    Map<String, Long> pool = materials(available, root);
    LongFunction<Plan> solve = n -> Planner.solve(book, root, n, pool);
    Result basic = calculate(solve, limit);
    if (basic.stop() != Stop.CO_PRODUCT) return basic;
    try {
      Plan base = solve.apply(1);
      long upper = Math.min(limit, new Bound(book, pool, base).bound(root));
      if (upper < basic.count()) return basic;
      // Explicit upper bound on extra plan evaluations in pathological cases.
      int budget = Math.min(64, Math.max(1, 2048 / Math.max(1, base.selected.size())));
      Map<String, Long> missing = Map.of();
      for (long n = upper; n >= basic.count(); n--) {
        if (n == basic.count()) return new Result(n, Stop.STOCK, missing);
        if (budget-- <= 0) return basic;
        Plan candidate = solve.apply(n);
        Stop stop = issue(candidate);
        if (stop != null) return stop(basic.count(), stop);
        if (candidate.raw.isEmpty())
          return new Result(n, n == limit ? Stop.LIMIT : Stop.STOCK, missing);
        missing = Map.copyOf(candidate.raw);
      }
    } catch (ArithmeticException ignored) {
      return basic;
    }
    return basic;
  }

  static Result calculate(LongFunction<Plan> solve, long limit) {
    if (limit < 1 || limit > 9999999) throw new IllegalArgumentException("Предел количества");
    long lo = 0, hi = limit + 1, n = 1;
    boolean coupled = false;
    Result blocked = null;
    while (lo + 1 < hi) {
      Plan p;
      try {
        p = solve.apply(n);
      } catch (ArithmeticException ex) {
        return stop(lo, Stop.OVERFLOW);
      }
      if (p == null) return stop(lo, Stop.INCOMPLETE);
      Stop reason = issue(p);
      coupled |= sharedOutput(p);
      if (reason == null && p.raw.isEmpty()) {
        lo = n;
        if (lo == limit) return stop(lo, Stop.LIMIT);
      } else {
        hi = n;
        blocked =
            reason == null
                ? new Result(0, Stop.STOCK, Collections.unmodifiableMap(new LinkedHashMap<>(p.raw)))
                : stop(0, reason);
      }
      n = hi > limit ? Math.min(limit, lo * 2) : lo + (hi - lo) / 2;
    }
    if (blocked == null) return stop(lo, Stop.LIMIT);
    if (coupled && blocked.stop == Stop.STOCK) return stop(lo, Stop.CO_PRODUCT);
    return new Result(lo, blocked.stop, blocked.shortage);
  }
}
