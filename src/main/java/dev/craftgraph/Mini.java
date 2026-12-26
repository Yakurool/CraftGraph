package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** All hit boxes are in the same scaled GUI space as the panels. */
final class Mini extends Screen {
  record Box(int x, int y, int w, int h, String key) {
    boolean has(double a, double b) {
      return a >= x && b >= y && a < x + w && b < y + h;
    }
  }

  record Point(int level, int row, String key) {}

  final Screen parent;
  static Plan branch;
  static int percent;
  static final List<Box> areas = new ArrayList<>();
  static final Box[] panels = new Box[2];
  static final Map<String, Point> positions = new LinkedHashMap<>();
  static final Set<String> upstream = new HashSet<>(), downstream = new HashSet<>();
  static final List<String> rows = new ArrayList<>();
  static final Set<String> wanted = new HashSet<>();
  static int[] depthSizes;
  static float scale;
  static int sw, sh, scroll, limit, graphAreas;
  static TreeScreen t;
  static Plan p;
  static String selection;
  static boolean dirty = true, resizeX, resizeY;
  static int drag = -1, action;
  static long lastClick;
  static String lastKey;
  static int zoom = 100, panX, panY;

  private Card dragged;
  private double grabX, grabY;
  private static boolean detailed;

  void switchTab(int step) {
    if (t == null || t.tabs.isEmpty() || drag >= 0) return;
    var tabs = t.tabs;
    int index = tabs.indexOf(t);
    TreeScreen next = tabs.get(Math.floorMod(index < 0 && step < 0 ? -1 : index + step, tabs.size()));
    if (next == t) return;
    next.init(minecraft, width, height);
    Tracker.follow(next);
    sync();
    persist74();
  }

  Mini(Screen parent) {
    super(Component.literal("Дерево и этапы"));
    this.parent = parent;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    finishDrag();
    drag = -1;
    persist74();
    store();
    minecraft.setScreen(parent);
  }

  static void persist74() {
    dirty = true;
    if (t != null && t == Tracker.target) {
      Session73.save(t);
      Pin71.remember();
    }
  }

  static double ratio74 = 1;

  static void put(String k, int n) {
    Profiles.data.options.put(k, n);
  }

  static void clear() {
    p = null;
    branch = null;
    t = null;
    selection = null;
    xy.clear();
    positions.clear();
    areas.clear();
    wanted.clear();
    scroll = 0;
    dirty = true;
    drag = -1;
    lastKey = null;
  }

  static void recenter() {
    dirty = true;
    panX = panY = 0;
    zoom = 100;
    if (t != null && t.p != null) t.center();
  }

  static void store() {
    if (Options.on("autoSave")) {
      put("panX", panX);
      put("panY", panY);
      put("magnify", zoom);
      Profiles.save();
    }
  }

  static int get(String key, int def) {
    return Profiles.data.options.getOrDefault(key, def);
  }

  static boolean active() {
    return Tracker.target != null
        && Tracker.plan != null
        && Profiles.data.hud
        && Options.on("modern");
  }

  static long changedAt;
  static final Map<String, int[]> xy = new HashMap<>();

  static void sync() {
    if (t != Tracker.target) {
      clear();
      t = Tracker.target;
      panX = panY = 0;
      zoom = Math.clamp(get("magnify", 100), 40, 600);
    }
    if (t == null || Tracker.plan == null) return;
    if (t.p != Tracker.plan && t.amount != null) {
      if (t.moving != null) return;
      t.rebuild();
    }
    if (p == Tracker.plan && !dirty && Objects.equals(selection, t.selected)) return;
    if (dirty
        || p == null
        || !p.need.equals(Tracker.plan.need)
        || !p.steps.keySet().equals(Tracker.plan.steps.keySet())) changedAt = Options.clock();
    p = Tracker.plan;
    dirty = false;
    if (t.selected != null && !p.need.containsKey(t.selected)) t.selected = null;
    if (!Objects.equals(selection, t.selected)) scroll = 0;
    selection = t.selected;
    upstream.clear();
    downstream.clear();
    rows.clear();
    wanted.clear();
    positions.clear();
    var incoming = new HashMap<String, List<Link>>();
    var outgoing = new HashMap<String, List<Link>>();
    for (var l : p.links) {
      if (p.locked.containsKey(l.target())) continue;
      incoming.computeIfAbsent(l.target(), x -> new ArrayList<>()).add(l);
      outgoing.computeIfAbsent(l.source(), x -> new ArrayList<>()).add(l);
    }
    var queue = new ArrayDeque<String>();
    for (var a : t.cards.values()) positions.put(a.id(), new Point(0, 0, a.key()));
    if (selection != null) {
      String id = p.node(selection);
      upstream.add(id);
      queue.add(id);
      while (!queue.isEmpty())
        for (var l : incoming.getOrDefault(queue.removeFirst(), List.of()))
          if (upstream.add(l.source())) queue.add(l.source());
      queue.add(id);
      while (!queue.isEmpty())
        for (var l : outgoing.getOrDefault(queue.removeFirst(), List.of()))
          if (downstream.add(l.target())) queue.add(l.target());
    }
    percent = Tracker.baseline == null ? 0 : Progress.percent(Tracker.baseline, p);
    branch = p;
    if (selection != null
        && !p.locked.containsKey(p.node(selection))
        && p.need.getOrDefault(selection, 0L) > 0) {
      try {
        branch = t.solve(selection, p.need.get(selection), new HashMap<>(p.taken));
      } catch (RuntimeException ex) {
        branch = p;
      }
    }
    var visible = new LinkedHashSet<String>();
    for (var r : branch.steps.values())
      if (!branch.locked.containsKey(r.id()) && (selection == null || upstream.contains(r.id()))) {
        for (var i : r.inputs()) if (!i.tool() || Options.on("tools")) visible.add(i.key());
      }
    if (selection == null) visible.addAll(p.goals.keySet());
    else visible.add(selection);
    for (String k : visible) {
      if (p.locked.containsKey(p.node(k)) || !branch.need.containsKey(k)) continue;
      if (Progress.missing(branch, k) > 0) {
        wanted.add(k);
        wanted.addAll(t.c.options(k));
      }
      if (Options.on("hideRows") && Progress.done(branch, k)
          || !Options.on("fluids") && t.c.fluids.containsKey(k)) continue;
      if (!k.equals(selection == null ? p.root : selection)) rows.add(k);
    }
    if (Options.on("sort")) rows.sort(Comparator.comparing(k -> Progress.done(branch, k)));
  }

  static void draw(GuiGraphics g, int mx, int my, boolean container) {
    if (!active()) return;
    sync();
    areas.clear();
    graphAreas = 0;
    scale = min(1f, min(g.guiWidth() / 780f, g.guiHeight() / 430f)) * Options.get("scale") / 100f;
    sw = round(g.guiWidth() / scale);
    sh = round(g.guiHeight() / scale);
    int head = 17;
    int[] w = new int[2], h = new int[2];
    for (int i = 0; i < 2; i++) {
      w[i] = max(119, round(sw * Options.get("w" + i) / 100f));
      h[i] =
          Options.on("fold" + i)
              ? head
              : max(i == 0 ? 55 : 68, round(sh * Options.get("h" + i) / 100f) - (i == 0 ? 2 : 1));
    }
    if (container) {
      h[0] = 0;
      h[1] = max(68, h[1]);
    }
    int total = h[0] + h[1] + 3;
    if (total > sh - 8) {
      h[0] = head;
      h[1] = min(h[1], sh - head - 11);
      total = h[0] + h[1] + 3;
    }
    int width = max(w[0], w[1]),
        x = Math.clamp(sw * get("anchorX", 1000) / 1000, width + 3, sw - 4),
        y = Math.clamp(sh * get("anchorY", 10) / 1000, 3, sh - total - 3);
    g.pose().pushPose();
    g.pose().scale(scale, scale, 1);
    try {
      for (int i = 0; i < 2; i++) {
        int l = x - w[i];
        panels[i] = new Box(l, y, w[i], h[i], null);
        if (h[i] == 0) continue;
        B2.plate(
            g,
            l,
            y,
            w[i],
            h[i],
            3,
            B2.LINE,
            (Options.get("opacity") * 255 / 100 << 24) | (DARK & 0xffffff));
        B2.title(g, l, y, w[i], head, true);
        B2.icon(g, i == 0 ? 21 : 14, l + 3, y + 2, INK);
        boolean tabs = i == 0 && (t.combined || t.tabs.size() > 1);
        String pct = i == 1 ? percent + "%" : tabs ? "‹   ›" : "";
        text(
            g,
            i == 0 ? (tabs ? Tracker.title(t) : "Дерево крафта") : "Этапы крафта",
            l + 19,
            y + 5,
            w[i] - (tabs ? 53 : 37) - font().width(pct),
            INK);
        if (tabs) {
          text(g, "<", x - 46, y + 5, 10, INK);
          text(g, ">", x - 30, y + 5, 10, INK);
        } else text(g, pct, x - 18 - font().width(pct), y + 5, 32, INK);
        text(g, h[i] == head ? "+" : "−", x - 12, y + 5, 10, INK);
        if (h[i] > head) {
          g.enableScissor(l + 1, y + head, x - 1, y + h[i] - 1);
          try {
            if (i == 0) {
              graph(g, l, y + head, w[i], h[i] - head);
              graphAreas = areas.size();
            } else list(g, l, y + head, w[i], h[i] - head);
          } finally {
            g.disableScissor();
          }
          if (mx >= 0)
            for (int d = 0; d < 3; d++)
              g.fill(
                  l + 2 + 3 * d, y + h[i] - 4 - 3 * d, l + 4 + 3 * d, y + h[i] - 2 - 3 * d, TEAL);
        }
        y += h[i] + 3;
      }
    } finally {
      g.pose().popPose();
    }
    if (mx >= 0 && Options.on("info") && drag < 0) {
      Box b = hit(mx / scale, my / scale);
      if (b != null)
        g.renderTooltip(
            font(),
            Component.literal(
                t.c.name(b.key) + " × " + t.c.unit(b.key, p.need.getOrDefault(b.key, 0L))),
            mx,
            my);
    }
  }

  static net.minecraft.client.gui.Font font() {
    return Minecraft.getInstance().font;
  }

  static void text(GuiGraphics g, String str, int x, int y, int w, int color) {
    if (w <= 0) return;
    var f = font();
    String s = f.width(str) > w ? f.plainSubstrByWidth(str, max(0, w - 6)) + "…" : str;
    g.drawString(
        f,
        s,
        x,
        y,
        color,
        Options.get("theme") != 1 && NetworkFrame.style() != NetworkFrame.QUARTZ);
  }

  static void graph(GuiGraphics g, int left, int top, int w, int h) {
    Wires72.frame();
    detailed = false;
    if (positions.isEmpty()) return;
    if (t.area <= LEFT || t.height <= TOP + BOTTOM) return;
    ratio74 = min((w - 6.) / (t.area - LEFT), (h - 6.) / (t.height - TOP - BOTTOM));
    if (ratio74 <= 0) return;
    zoom = (int) round(t.zoom * 100);
    if (zoom >= Options.get("detailZoom")
        && Options.on("detail")
        && positions.size() <= Options.get("limit")) {
      String key = selection == null ? p.root : selection;
      String id = p.node(key);
      var recipe = p.steps.get(id);
      if (recipe != null && !p.locked.containsKey(id)) {
        detailed = true;
        detail(g, left, top, w, h, id, key, recipe);
        return;
      }
    }
    double z = t.zoom;
    int rad = Math.clamp((int) round(29 * z * ratio74), 4, 13);
    xy.keySet().retainAll(positions.keySet());
    float f = Options.on("miniMotion") ? Flow72.ease(changedAt, Options.get("slide")) : 1;
    t.flow.frame();
    for (var e : positions.entrySet()) {
      var a = t.cards.get(e.getKey());
      if (a == null) { dirty = true; return; }
      if (Options.on("miniMotion")) a = t.flow.card(a);
      int[] pt = xy.computeIfAbsent(e.getKey(), k -> new int[2]);
      pt[0] =
          left
              + w / 2
              + (int) round(((a.x() + a.w() / 2.) * z + t.dx - (t.area + LEFT) * .5) * ratio74);
      pt[1] =
          top
              + h / 2
              + (int)
                  round(
                      ((a.y() + a.h() / 2.) * z + t.dy - (t.height + TOP - BOTTOM) * .5) * ratio74);
    }
    if (Options.on("wires"))
      for (var link : p.links) {
        int[] a = xy.get(link.source()), b = xy.get(link.target());
        if (a == null
            || b == null
            || !t.expanded.contains(link.target())
            || p.locked.containsKey(link.target())) continue;
        if (max(a[0], b[0]) < left
            || min(a[0], b[0]) > left + w
            || max(a[1], b[1]) < top
            || min(a[1], b[1]) > top + h) continue;
        int col = Options.on("original") ? t.icons.color(link.item()) : Options.rgb("base");
        if (selection != null)
          col =
              upstream.contains(link.target())
                  ? Options.rgb("up")
                  : downstream.contains(link.target())
                          && (downstream.contains(link.source()) || link.item().equals(selection))
                      ? Options.rgb("down")
                      : B2.header;
        boolean ready = selection == null && Progress.done(p, link.item());
        new Wires72(t, link.item())
            .simple(g, col, ready, f, true, a[0], a[1], b[0], b[1], t.edit.dir >= 2);
      }
    for (var e : positions.entrySet()) {
      var n = e.getValue();
      String id = e.getKey(), k = n.key;
      int[] center = xy.get(id);
      int x = center[0] - rad, y = center[1] - rad, d = rad * 2;
      boolean focus = k.equals(selection), locked = p.locked.containsKey(id);
      if (x + d < left || x > left + w || y + d < top || y > top + h) continue;
      int edge =
          focus
              ? 0xffffffff
              : selection == null
                  ? Options.rgb("edge")
                  : upstream.contains(id)
                      ? Options.rgb("up")
                      : downstream.contains(id) ? Options.rgb("down") : B2.LINE;
      B2.plate(g, x, y, d, d, 3, edge, Options.rgb("back"));
      if (focus && Options.on("miniMotion") && Options.time() > 0) {
        int pos = (int) (Options.time() / 26 % (d * 2));
        if (pos > d) pos = 2 * d - pos;
        g.fill(x + pos - 1, y - 1, x + pos + 2, y + 2, TEAL);
        g.fill(x + d - pos - 1, y + d - 2, x + d - pos + 2, y + d + 1, TEAL);
      }
      if (locked) {
        for (int a = 2; a < d - 2; a += 3) {
          g.fill(x + a, y + a, x + a + 2, y + a + 2, MUTED);
          g.fill(x + d - a - 2, y + a, x + d - a, y + a + 2, MUTED);
        }
        g.renderOutline(x + rad - 3, y + rad - 6, 6, 7, GOLD);
        g.fill(x + rad - 5, y + rad - 1, x + rad + 5, y + rad + 6, GOLD);
        g.fill(x + rad - 1, y + rad + 1, x + rad + 1, y + rad + 4, DARK);
      } else {
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 2, 0);
        float s = (d - 4) / 16f;
        g.pose().scale(s, s, 1);
        t.icons.draw(g, k, 0, 0);
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(x + d - 1, y + d - 7, 220);
        g.pose().scale(.75f, .75f, 1);
        String q = "" + p.need.getOrDefault(k, 1L);
        boolean quartz = NetworkFrame.style() == NetworkFrame.QUARTZ;
        if (quartz) g.fill(-font().width(q) - 1, -1, 1, 9, 0xc0152947);
        g.drawString(font(), q, -font().width(q), 0, quartz ? 0xffffffff : INK);
        g.pose().popPose();
        if (Progress.done(p, k))
          Options.tick(
              g,
              x + d - 7,
              y + 2,
              .78f * (.5f + .5f * f) * Options.get("check") / 100f,
              Options.rgb("ready"));
        else if (p.taken.containsKey(k) && Options.on("partial"))
          g.fill(
              x + 1,
              y + d - 2,
              x + 1 + (int) ((d - 2.) * p.taken.get(k) / p.need.get(k)),
              y + d,
              GREEN);
        if (p.steps.containsKey(id) && !t.expanded.contains(id)) text(g, "+", x, y, 8, TEAL);
        if (selection != null && !upstream.contains(id) && !downstream.contains(id)) {
          g.pose().pushPose();
          g.pose().translate(0, 0, 230);
          g.fill(x, y, x + d, y + d, 0x94041121);
          g.pose().popPose();
        }
      }
      if (t.edit.pins.containsKey(id)) g.fill(x + d - 3, y, x + d, y + 3, GOLD);
      areas.add(new Box(x, y, d, d, k));
    }
  }

  static void detail(GuiGraphics g, int x, int y, int w, int h, String id, String k, Recipe r) {
    int cw = r.grid() ? 145 : t.c.diagram(r).width, ch = r.grid() ? 103 : t.c.diagram(r).height;
    float z = min((w - 6f) / cw, (h - 6f) / ch) * zoom / (float) Options.get("detailZoom");
    var old = t.p;
    String oldHover = t.hover;
    int prior = t.hits.size();
    double zoom0 = t.zoom;
    g.fill(x, y, x + w, y + h, DARK);
    g.pose().pushPose();
    g.pose().translate(x + (w - cw * z) / 2 + panX, y + (h - ch * z) / 2 + panY, 0);
    g.pose().scale(z, z, 1);
    try {
      t.p = p;
      t.zoom = z;
      t.hover = null;
      t.card(g, new Card(id, k, 0, 0, cw, ch));
    } finally {
      t.p = old;
      t.zoom = zoom0;
      t.hover = oldHover;
      t.hits.subList(prior, t.hits.size()).clear();
      g.pose().popPose();
    }
    areas.clear();
    areas.add(new Box(x, y, w, h, k));
  }

  static void list(GuiGraphics g, int x, int y, int w, int h) {
    String key = selection == null ? p.root : selection;
    long n = p.need.getOrDefault(key, 0L), have = p.taken.getOrDefault(key, 0L);
    boolean locked = p.locked.containsKey(p.node(key));
    String amount = locked ? "Закрыто" : have + "/" + n;
    int aw = font().width(amount);
    t.icons.draw(g, key, x + 4, y + 4);
    text(g, t.c.name(key), x + 23, y + 4, w - 31 - aw, INK);
    text(g, amount, x + w - 5 - aw, y + 4, aw + 1, locked ? GOLD : TEAL);
    g.fill(x + 23, y + 15, x + w - 5, y + 17, B2.LINE);
    if (n > 0) g.fill(x + 23, y + 15, x + 23 + (int) ((w - 28.) * have / n), y + 17, TEAL);
    areas.add(new Box(x, y, w, 21, key));
    String note =
        locked
            ? "Этап закрыт"
            : Progress.done(p, key)
                ? "Готово"
                : "Осталось " + t.c.unit(key, Progress.missing(p, key));
    if (!branch.cycles.isEmpty()) note = "Ошибка: бесконечный цикл";
    else if (!branch.locked.isEmpty() && !locked) note += " • закрыто " + branch.locked.size();
    else if (!branch.pending.isEmpty() && !locked) note += " • выбор " + branch.pending.size();
    text(g, note, x + 5, y + 22, w - 10, locked || !p.cycles.isEmpty() ? GOLD : MUTED);
    int num = max(1, min(Options.get("rows"), (h - 33) / 16));
    limit = max(0, rows.size() - num);
    scroll = Math.clamp(scroll, 0, limit);
    int yy = y + 33;
    for (int i = scroll; i < min(scroll + num, rows.size()); i++, yy += 16) {
      String k = rows.get(i);
      boolean done = Progress.done(branch, k);
      long need = branch.need.getOrDefault(k, 0L);
      String q = branch.taken.getOrDefault(k, 0L) + "/" + need;
      int len = font().width(q);
      g.fill(x + 3, yy, x + w - 4, yy + 1, 0x60475b80);
      g.pose().pushPose();
      g.pose().translate(x + 4, yy + 1, 0);
      g.pose().scale(.85f, .85f, 1);
      t.icons.draw(g, k, 0, 0);
      g.pose().popPose();
      text(
          g,
          t.c.name(k),
          x + 21,
          yy + 4,
          w - 42 - len,
          p.steps.containsKey(p.node(k)) ? TEAL : INK);
      text(g, q, x + w - 16 - len, yy + 4, len + 1, done ? GREEN : GOLD);
      if (done) Options.tick(g, x + w - 14, yy + 7, .85f, GREEN);
      areas.add(new Box(x, yy, w, 16, k));
    }
    if (limit > 0) {
      int at = y + 33 + (h - 41) * scroll / limit;
      g.fill(x + w - 3, at, x + w - 1, at + 7, TEAL);
    }
  }

  static Box hit(double x, double y) {
    for (int i = areas.size() - 1; i >= 0; i--) {
      var b = areas.get(i);
      var panel = panels[i < graphAreas ? 0 : 1];
      if (b.has(x, y) && panel != null && panel.has(x, y) && y >= panel.y + 17) return b;
    }
    return null;
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    draw(g, mx, my, false);
  }

  public boolean mouseClicked(double mx, double my, int b) {
    if (!active()) return false;
    double x = mx / scale, y = my / scale;
    for (int i = 0; i < 2; i++) {
      Box panel = panels[i];
      if (panel == null || !panel.has(x, y)) continue;
      resizeX = x < panel.x + 7;
      resizeY = y > panel.y + panel.h - 6;
      if (y < panel.y + 17 && b == 0) {
        double right = panel.x + panel.w - x;
        if (i == 0 && (t.combined || t.tabs.size() > 1) && right >= 18 && right < 50) {
          switchTab(right < 34 ? 1 : -1);
          return true;
        }
        drag = i;
        action = 1;
        return true;
      }
      if ((resizeX || resizeY) && b == 0) {
        drag = i;
        action = 2;
        return true;
      }
      var node = hit(x, y);
      if (node != null && b == 1) {
        if (!Options.on("menu")) {
          String id = p.node(node.key);
          t.toggle(id);
          persist74();
          dirty = true;
          return true;
        }
        minecraft.setScreen(new NodeMenu(this, t, node.key, (int) mx, (int) my));
        return true;
      }
      if (b == 2) {
        recenter();
        return true;
      }
      if (b == 0) {
        drag = i;
        action = i == 0 ? 3 : 4;
        dragged = i == 0 && node != null && !detailed ? t.cards.get(p.node(node.key)) : null;
        grabX = x;
        grabY = y;
        return true;
      }
    }
    return false;
  }

  public boolean mouseDragged(double mx, double my, int b, double rx, double ry) {
    if (drag < 0) return false;
    var panel = panels[drag];
    double x = mx / scale, y = my / scale;
    if (action == 1 || action == 5) {
      action = 5;
      put(
          "anchorX",
          Math.clamp((int) ((panels[0].x + panels[0].w + rx / scale) * 1000 / sw), 0, 1000));
      put("anchorY", Math.clamp((int) ((panels[0].y + ry / scale) * 1000 / sh), 0, 1000));
    } else if (action == 2) {
      if (resizeX)
        put("w" + drag, Math.clamp((int) round(100 * (panel.x + panel.w - x) / sw), 12, 75));
      if (resizeY) put("h" + drag, Math.clamp((int) round(100 * (y - panel.y) / sh), 10, 65));
    } else if (drag == 0 && dragged != null) {
      if (action != 7 && hypot(x - grabX, y - grabY) < 2) return true;
      if (action != 7) {
        t.edit.drag.clear();
        t.edit.drag.put(dragged.id(), dragged);
        t.moving = dragged.id();
        t.moved = false;
        t.edit.startX = t.edit.startY = 0;
        action = 7;
      }
      t.edit.move((x - grabX) / ratio74, (y - grabY) / ratio74);
    } else if (drag == 0) {
      t.dx += rx / scale / ratio74;
      t.dy += ry / scale / ratio74;
      if (detailed) {
        panX += round(rx / scale);
        panY += round(ry / scale);
      }
      action = 6;
    }
    return true;
  }

  private void finishDrag() {
    if (dragged != null && action == 7 && t != null && dragged.id().equals(t.moving)) {
      if (t.moved && t.cards.containsKey(t.moving)) t.edit.drop();
      t.moving = null;
      t.edit.drag.clear();
      persist74();
    }
    dragged = null;
  }

  public boolean mouseReleased(double mx, double my, int b) {
    if (drag < 0) return false;
    int i = drag;
    finishDrag();
    drag = -1;
    if (action == 1) put("fold" + i, Options.on("fold" + i) ? 0 : 1);
    if (action == 3 || action == 4) {
      var node = hit(mx / scale, my / scale);
      if (node != null) {
        long now = net.minecraft.Util.getMillis();
        if (node.key.equals(lastKey) && now - lastClick < 320) {
          lastKey = null;
          Orders.open(t, node.key, false);
          return true;
        }
        lastKey = node.key;
        lastClick = now;
        t.selected = node.key.equals(selection) ? null : node.key;
        dirty = true;
      }
    }
    store();
    return true;
  }

  public boolean mouseScrolled(double mx, double my, double h, double v) {
    if (!active()) return false;
    double x = mx / scale, y = my / scale;
    if (panels[1] != null && panels[1].has(x, y))
      scroll = Math.clamp(scroll - (int) signum(v), 0, limit);
    else if (panels[0] != null && panels[0].has(x, y)) {
      if (drag >= 0) return true;
      if (y < panels[0].y + 17) {
        switchTab(v > 0 ? -1 : 1);
        return true;
      }
      double old = t.zoom;
      t.zoom = Math.clamp(old * pow(1 + Options.get("wheel") * .01, v), .10, 3.);
      double cx = (t.area + LEFT) * .5, cy = (t.height + TOP - BOTTOM) * .5;
      t.dx = cx + (t.dx - cx) * t.zoom / old;
      t.dy = cy + (t.dy - cy) * t.zoom / old;
      zoom = (int) round(t.zoom * 100);
      panX = panY = 0;
    }
    return true;
  }

  public void tick() {
    if (!active()) {
      onClose();
      return;
    }
    if (Options.on("hold")
        && StockKeys.interact.getKey().getType()
            == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM
        && !com.mojang.blaze3d.platform.InputConstants.isKeyDown(
            minecraft.getWindow().getWindow(), StockKeys.interact.getKey().getValue())) onClose();
  }

  public boolean keyPressed(int k, int s, int m) {
    if (active() && k == 258 && drag < 0) {
      switchTab(hasShiftDown() ? -1 : 1);
      return true;
    }
    if (active() && drag < 0 && hasControlDown() && (k == 90 || k == 89)) {
      t.edit.shift(k == 90);
      persist74();
      return true;
    }
    if (StockKeys.interact.matches(k, s)) {
      if (!Options.on("hold")) onClose();
      return true;
    }
    return super.keyPressed(k, s, m);
  }

  public boolean keyReleased(int k, int s) {
    if (Options.on("hold") && StockKeys.interact.matches(k, s)) {
      onClose();
      return true;
    }
    return false;
  }
}
