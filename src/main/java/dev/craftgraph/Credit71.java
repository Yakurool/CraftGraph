package dev.craftgraph;

import java.util.*;

/**
 * Credits cover the same stock even after it returns to the bag. Separate credits explicitly
 * recorded outside the bag remain independent.
 */
final class Credit71 {
  static long nonnegative(Long x) {
    return x == null ? 0 : Math.max(0, x);
  }

  static long sum(long x, long y) {
    return Long.MAX_VALUE - x < y ? Long.MAX_VALUE : x + y;
  }

  static long available(long bag, long linked, long marked, long inclusive) {
    long physical = sum(bag, linked);
    long distinct = sum(bag - Math.min(bag, Math.min(marked, inclusive)), marked);
    return Math.max(physical, distinct);
  }

  static Map<String, Long> pool(
      Map<String, Long> bag,
      Map<String, Long> linked,
      Map<String, Long> marked,
      Map<String, Long> inclusive) {
    var all = new HashMap<>(bag);
    linked.forEach((k, v) -> all.merge(k, v, Credit71::sum));
    marked.forEach(
        (k, v) ->
            all.put(
                k,
                available(
                    nonnegative(bag.get(k)),
                    nonnegative(linked.get(k)),
                    nonnegative(v),
                    nonnegative(inclusive.get(k)))));
    return all;
  }
}
