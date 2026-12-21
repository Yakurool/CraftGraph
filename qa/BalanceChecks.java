package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import java.util.*;

/** Independent topological reference for shared batches, stock and secondary outputs. */
public final class BalanceChecks implements Book {
  final Map<String, Recipe> recipes = new HashMap<>();

  public List<Recipe> recipes(String k) {
    return recipes.containsKey(k) ? List.of(recipes.get(k)) : List.of();
  }

  public String preference(String key) {return null;}

  static void put(Map<String, Long> m, String k, long v) {
    if (v > 0) m.merge(k, v, Math::addExact);
  }

  public static void main(String[] args) {
    Random random = new Random(1201211L);
    for (int test = 0; test < 10000; test++) {
      BalanceChecks b = new BalanceChecks();
      int size = 2 + random.nextInt(14);
      Map<String,Long> inv = new HashMap<>(), demand = new HashMap<>(), raw = new HashMap<>();
      Map<String,Long> batches = new HashMap<>(), surplus = new HashMap<>(), taken = new HashMap<>();
      long goal = 1 + random.nextInt(42);
      Map<String,Long> goals=new LinkedHashMap<>();
      goals.put("p0",goal);
      if(test>=5000) {
        goals.put("p1",1L+random.nextInt(20));
        int extra=random.nextInt(18);
        for(int i=0;i<extra;i++)put(goals,"p"+random.nextInt(size+4),1L+random.nextInt(20));
        goals.put("scrap1",1L+random.nextInt(50));
      }
      demand.putAll(goals);
      for (int i = 0; i < size; i++) {
        String key = "p" + i;
        List<Input> in = new ArrayList<>();
        int count = 1 + random.nextInt(4);
        for (int t = 0; t < count; t++) {
          int j = i + 1 + random.nextInt(size + 3 - i);
          in.add(new Input("p" + j, 1 + random.nextInt(4), t, false));
        }
        List<Output> out = new ArrayList<>();
        out.add(new Output(key,1 + random.nextInt(7),1));
        out.add(new Output("scrap" + random.nextInt(3),1 + random.nextInt(4),1));
        out.add(new Output("rare" + i,3,random.nextBoolean() ? .125 : -1));
        b.recipes.put(key,new Recipe("r" + i,"","",false,in,out));
      }
      for (int i = 0; i < size+4; i++) {
        String k = "p" + i;
        long have = random.nextInt(9);
        put(inv,k,have);
        long need = demand.getOrDefault(k,0L);
        put(taken,k,Math.min(need,have));
        long missing = need - have;
        if (missing <= 0) continue;
        Recipe r = b.recipes.get(k);
        if (r == null) {put(raw,k,missing);continue;}
        long batch = r.outputs().getFirst().count();
        long n = Math.ceilDiv(missing,batch);
        put(batches,r.id(),n);
        put(surplus,k,n*batch-missing);
        Output side = r.outputs().get(1);
        put(surplus,side.key(),side.count()*n);
        for (Input a : r.inputs()) put(demand,a.key(),n*a.count());
      }
      if(test>=5000){
        long diff=surplus.getOrDefault("scrap1",0L)-goals.get("scrap1");
        surplus.remove("scrap1");
        put(surplus,"scrap1",diff);
        put(raw,"scrap1",-diff);
      }
      Plan p = test<5000 ? Planner.solve(b,"p0",goal,inv) : Planner.solveMany(b,goals,inv);
      if(test>=5000) {
        var reversed=new LinkedHashMap<String,Long>();
        new ArrayList<>(goals.keySet()).reversed().forEach(k->reversed.put(k,goals.get(k)));
        Plan again=Planner.solveMany(b,reversed,inv);
        if(!again.raw.equals(p.raw)||!again.leftover.equals(p.leftover)||!again.runs.equals(p.runs))
          throw new AssertionError("Order changed result at "+test);
      }
      if (!demand.equals(p.need) || !raw.equals(p.raw) || !batches.equals(p.runs)
          || !surplus.equals(p.leftover) || !taken.equals(p.taken)) {
        throw new AssertionError("case " + test + " | " + surplus + " vs " + p.leftover);
      }
    }
    System.out.println("PASS 5000 single and 5000 multi-goal DAG cases with reversed order, seed 1201211. Demand, stock, runs, raw, surplus.");
  }
}
