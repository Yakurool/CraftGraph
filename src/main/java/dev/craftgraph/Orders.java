package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

final class Orders {
  static String key(TreeScreen t) {
    var project = t.c.project;
    if (project.identity == null)
      project.identity =
          project.file == null
              ? "draft/" + Catalog.digest(t.tabs.getFirst().root)
              : project.file.getFileName().toString();
    return Profiles.world() + "/" + project.identity;
  }

  static Progress progress(TreeScreen t) {
    return Profiles.data.progress.computeIfAbsent(key(t), k -> new Progress());
  }

  static void saved(TreeScreen t, boolean copy) {
    var data = Profiles.data.progress;
    String old = key(t);
    t.c.project.identity = t.c.project.file.getFileName().toString();
    if (!old.equals(key(t)) && data.containsKey(old) && !copy) {
      data.put(key(t), data.remove(old));
      Profiles.save();
    }
  }

  static Map<String, Long> inventory(TreeScreen t) {
    var bag = t.c.bag();
    var record = progress(t);

    var storage = new HashMap<String, Long>();
    StockClient.merge(t.c, storage);
    if (record.observeLinked(
        bag, storage, StockClient.valid() && !StockClient.partial, StockClient.ticks))
      Profiles.save();
    return record.combined(Profiles.data.inventory ? bag : Map.of(), storage);
  }

  static void record(TreeScreen t, String k, long n, boolean carried) {
    var old = t.edit.save();
    var before = t.edit.mark(k);
    progress(t).set(k, n, t.c.bag().getOrDefault(k, 0L), carried);
    Profiles.save();
    Tracker.update(true);
    t.rebuild();
    t.edit.commit(old, k, null, before);
  }

  static Plan visual(TreeScreen t, Map<String, Long> pool) {
    return t.planCache.solve(t, pool, false);
  }

  static boolean interactive(TreeScreen t) {
    return Options.on("modern");
  }

  static void open(TreeScreen t, String key, boolean picker) {
    t.selected = key;
    var mc = net.minecraft.client.Minecraft.getInstance();
    if (mc.screen != t) mc.setScreen(t);
    if (picker) {
      t.select(key);
      return;
    }
    String id = t.p.node(key);
    Set<String> chain = new HashSet<>(Set.of(id));
    boolean change = true;
    while (change) {
      change = false;
      for (var edge : t.p.links)
        if (chain.contains(edge.source())) change |= chain.add(edge.target());
    }
    chain.remove(id);
    t.expanded.addAll(chain);
    t.layoutStable74();
    var a = t.cards.get(id);
    if (a != null) {
      t.dx = (t.area + TreeScreen.LEFT) / 2.0 - (a.x() + a.w() / 2.) * t.zoom;
      t.dy = t.height / 2.0 - (a.y() + a.h() / 2.) * t.zoom;
    }
  }
}
