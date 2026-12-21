package dev.craftgraph;

import java.util.*;

final class Ledger {
  static long plus(long a, long b) {
    return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
  }

  static void debit(Map<String, Long> pool, Map<String, Long> spent) {
    spent.forEach((key, n) -> pool.computeIfPresent(key, (k, have) -> have <= n ? null : have - n));
  }

  static Map<Integer, Long> distribute(
      List<Map<String, Long>> bins,
      Set<String> keys,
      Map<String, Long> earlier,
      Map<String, Long> spent) {
    var skip = new HashMap<>(earlier);
    var need = new HashMap<>(spent);
    Map<Integer, Long> result = new LinkedHashMap<>();
    for (int i = 0; i < bins.size(); i++)
      for (String key : keys) {
        long have = bins.get(i).getOrDefault(key, 0L);
        long prior = Math.min(have, skip.getOrDefault(key, 0L));
        if (prior > 0) skip.merge(key, -prior, Long::sum);
        long use = Math.min(have - prior, need.getOrDefault(key, 0L));
        if (use > 0) {
          result.merge(i, use, Ledger::plus);
          need.merge(key, -use, Long::sum);
        }
      }
    return result;
  }

  static Map<Integer, Long> locate(List<Map<String, Long>> bins, Set<String> keys) {
    Map<Integer, Long> result = new LinkedHashMap<>();
    for (int i = 0; i < bins.size(); i++) {
      long n = 0;
      for (String key : keys) n = plus(n, bins.get(i).getOrDefault(key, 0L));
      if (n > 0) result.put(i, n);
    }
    return result;
  }
}
