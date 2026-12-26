package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class TreeScreen extends Screen {
  static int PAPER = 0xff19233b,
      EDGE = 0xff7c98bd,
      INK = 0xffecf1f7,
      MUTED = 0xffacbacb,
      GREEN = 0xff62e995,
      RED = 0xffff5959,
      GOLD = 0xffffcb70,
      TEAL = 0xff73eafc,
      DARK = 0xff080f20;
  static final int TOP = 32, BOTTOM = 18;
  Screen previous;
  final Catalog c;
  final Icons icons;
  final Machines machines = new Machines();
  String selected;
  final Set<String> closed = new HashSet<>();
  boolean firstShow = true, landing74;
  String root;
  boolean combined;
  final Map<String, String> goalLabels = new LinkedHashMap<>();

  void overview() {
    var board = c.project.overview(this);
    if (board != this) minecraft.setScreen(board);
    else manage();
  }

  void manage() {
    minecraft.setScreen(new ProjectMenu(this));
  }

  String stored(String k) {
    return c.chosen(k);
  }

  void writeChoice(String key, String value) {
    if (c.project.active) c.project.overrides.remove(key);
    Profiles.choose(key, value);
    for (var tab : tabs) if (tab.root.equals(key)) tab.initial = null;
  }

  void quickSave() {
    if (c.project.file == null) {
      manage();
      return;
    }
    try {
      c.project.save(this, c.project.name, false, false);
      notice = "Проект сохранён • " + c.project.name;
    } catch (Exception ex) {
      notice = "Не удалось сохранить проект";
      Client.LOG.warn("CraftGraph save", ex);
    }
  }

  Recipe initial;
  Plan p;
  EditBox amount;
  int count = 1, side, area, scroll, maxScroll, page, cycle = -1;
  final Edit72 edit = new Edit72(this);
  final Flow72 flow = new Flow72(this);
  Map<String, List<String>> up = Map.of(), down = Map.of();
  final Map<String, String> primary = new HashMap<>();
  String traced;
  double zoom = 1, dx, dy;
  String modal, notice = "", hover, hint;
  final Set<String> expanded = new HashSet<>(),
      focus = new HashSet<>(),
      red = new HashSet<>(),
      green = new HashSet<>(),
      loop = new HashSet<>();
  final Map<String, Card> cards = new LinkedHashMap<>();
  final List<Hit> hits = new ArrayList<>();
  private final Map<Link, Route> routes = new LinkedHashMap<>();

  private record Route(int first, int last, int endY, int laneY) {}

  private final Map<Integer, Map<String, Long>> summaryRows = new HashMap<>();
  final Map<String, Plan> branches =
      new LinkedHashMap<>(16, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Plan> e) {
          return size() > Options.get("cache72");
        }
      };
  boolean dragging;

  record Card(String id, String key, int x, int y, int w, int h) {}

  record Hit(int x, int y, int w, int h, String key, String hint, Runnable left, Runnable right) {
    boolean contains(double a, double b) {
      return a >= x && b >= y && a < x + w && b < y + h;
    }
  }

  TreeScreen(Screen previous, Catalog c, String root, Recipe first) {
    super(Component.literal("CraftGraph"));
    this.previous = previous;
    this.c = c;
    this.root = root;
    this.initial = first;
    icons = new Icons(c);
    tabs.add(this);
  }

  @Override
  protected void init() {
    B2.refresh();
    flow.tabAt = Options.clock();
    boolean turned = edit.dir >= 0 && edit.dir != Options.get("direction");
    if (combined) root = tabs.getFirst().root;
    if (firstShow && viewKey() != null) edit.camera(Profiles.data.cameras.get(viewKey()));
    double lastZoom = zoom, lastX = dx, lastY = dy;
    amount = new EditBox(font, 0, 0, 50, 16, Component.literal("Количество"));
    setPanel();
    searchW = Math.min(161, width / 4);
    searchX = width - searchW - 31;
    query = new EditBox(font, searchX + 22, 12, searchW - 27, 12, Component.literal("Поиск"));
    query.setBordered(false);
    query.setHint(Component.literal("Поиск"));
    query.setMaxLength(100);
    query.setValue(filter);
    query.setResponder(
        v -> {
          filter = v;
          matchIndex = -1;
          found = null;
          notice = "";
          if (adding) filterItems();
        });
    addWidget(query);
    hits.clear();
    amount.setMaxLength(7);
    amount.setFilter(s -> s.matches("[0-9]*"));
    amount.setValue("" + count);
    amount.setResponder(
        v -> {
          if (!v.isEmpty() && Integer.parseInt(v) > 0) {
            int next = Integer.parseInt(v);
            if (edit.quiet || count == next) return;
            var old = edit.save();
            count = next;
            rebuild();
            edit.commit(old);
          }
        });
    addWidget(amount);
    rebuild();
    if (firstShow && !edit.restored && Options.on("expand")) expand(true);
    if (turned || firstShow && !edit.restored) center();
    else {
      zoom = lastZoom;
      dx = lastX;
      dy = lastY;
    }
    if (firstShow && !edit.restored && Options.get("zoom") > 0) {
      double z = Options.get("zoom") * .01;
      dx = area * .5 + (dx - area * .5) * z / zoom;
      dy = height * .5 + (dy - height * .5) * z / zoom;
      zoom = z;
    }
    firstShow = false;
    if (landing74) {
      startAdd();
      return;
    }
    if (Client.mc.screen == this && Tracker.activeTab != this)
      Tracker.follow(this);
    Mini.dirty = true;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void onClose() {
    if (landing74) {
      minecraft.setScreen(previous);
      return;
    }
    if (adding) {
      endAdd();
      return;
    }
    if (modal != null) {
      modal = null;
      return;
    }
    Session73.save(this);
    if (Tracker.tracks(this)) Pin71.remember();
    minecraft.setScreen(previous);
  }

  Plan solve(String key, long quantity) {
    return solve(key, quantity, Tracker.available(this));
  }

  Plan solve(String key, long quantity, Map<String, Long> pool) {
    return Planner.solve(book73(), key, quantity, pool);
  }

  Book book73() {
    return new Book() {
      public List<Recipe> recipes(String k) {
        return c.recipes(k);
      }

      public String locked(Recipe r) {
        return c.locked(r);
      }

      public String unavailable(String k) {
        return c.unavailable(k);
      }

      public String preference(String k) {
        return initial != null && k.equals(root) ? initial.id() : c.preference(k);
      }

      public List<String> options(String k) {
        return c.options(k);
      }
    };
  }

  private int refresh;
  final PlanCache72 planCache = new PlanCache72();

  private String viewKey() {
    return c.project.file == null
        ? null
        : Orders.key(this)
            + "/"
            + (combined ? "board" : root + "/" + tabs.indexOf(this))
            + "/"
            + Options.get("direction");
  }

  @Override
  public void removed() {
    super.removed();
    if (landing74) return;
    String key = viewKey();
    if (key == null || firstShow || edit.dir != Options.get("direction")) return;
    var views = Profiles.data.cameras;
    Edit72.Camera camera = edit.camera();
    if (!camera.equals(views.put(key, camera))) {
      while (views.size() > 200) views.remove(views.keySet().iterator().next());
      Profiles.save();
    }
  }

  private Map<String, Long> previousStock = Map.of();

  Plan currentPlan() {
    return currentPlan(Tracker.available(this));
  }

  Plan currentPlan(Map<String, Long> pool) {
    return combined ? Planner.solveMany(c, Project.goals(this), pool) : solve(root, count, pool);
  }

  private Set<String> missingStages = Set.of();

  Set<String> checkStages() {
    Set<String> missing = new HashSet<>(), seen = new HashSet<>();
    for (var data : c.industry.values())
      for (String stage : data.stages)
        if (seen.add(stage) && Industry.lock(stage) != null) missing.add(stage);
    return missing;
  }

  @Override
  public void tick() {
    super.tick();
    if (moving == null
        && !edit.box
        && ++refresh % max(2, Options.get("tick") * 2) == 0
        && (!previousStock.equals(Tracker.available(this))
            || !c.industry.isEmpty() && !checkStages().equals(missingStages))) {
      stationPicker.invalidate();
      rebuild();
    }
  }

  private Map<String, String> recentChoices = Map.of(), recentOverrides = Map.of();
  private Map<String, Long> cachedPool = Map.of();
  private Recipe recentInitial;
  private Set<String> recentStages = Set.of();

  void rebuild() {
    cycle = -1;
    scroll = 0;
    summaryRows.clear();
    notice = "";
    try {
      previousStock = Tracker.available(this);
      p = Orders.visual(this, previousStock);
      if (selected != null && !p.need.containsKey(selected)
          && p.steps.values().stream().noneMatch(r -> r.makes(selected))) selected = null;
      if (Tracker.tracks(this)) Tracker.update(true);
    } catch (RuntimeException e) {
      Client.LOG.warn("CraftGraph calculation", e);
      p = new Plan();
      p.root = root;
      notice =
          e instanceof ArithmeticException
              ? "Переполнение количества"
              : "Расчёт недоступен • см. журнал";
    }
    missingStages = checkStages();
    if (!recentChoices.equals(Profiles.values())
        || !recentOverrides.equals(c.project.overrides)
        || recentInitial != initial
        || !recentStages.equals(missingStages)
        || !cachedPool.equals(previousStock)) {
      branches.clear();
      recentChoices = Map.copyOf(Profiles.values());
      recentOverrides = Map.copyOf(c.project.overrides);
      recentInitial = initial;
      recentStages = missingStages;
      cachedPool = Map.copyOf(previousStock);
    } else
      branches
          .entrySet()
          .removeIf(
              e -> !Objects.equals(p.need.get(e.getKey()), e.getValue().goals.get(e.getKey())));
    if (branches.size() > Options.get("cache72")) branches.clear();
    up = Layout72.edges(p.links, true);
    down = Layout72.edges(p.links, false);
    primary.clear();
    for (String k : p.need.keySet()) primary.putIfAbsent(p.node(k), k);
    traced = null;
    flow.observe();
    if (!firstShow && !edit.quiet && edit.preserve.isEmpty() && !cards.isEmpty())
      layoutStable74();
    else layout();
  }

  void center() {
    int l = 0, r = 0, t = 0, b = 0;
    for (var a : cards.values()) {
      l = min(l, a.x);
      r = max(r, a.x + a.w);
      t = min(t, a.y - (goalLabels.containsKey(a.id) ? 30 : 0));
      b = max(b, a.y + a.h);
    }
    for (Route route : routes.values()) {
      if (edit.dir < 2) {
        t = min(t, route.laneY - 3);
        b = max(b, route.laneY + 3);
      } else {
        l = min(l, route.laneY - 3);
        r = max(r, route.laneY + 3);
      }
    }
    zoom =
        max(
            .10,
            min(
                1.3,
                min(
                    (area - LEFT - 22.0) / max(1, r - l),
                    (height - TOP - BOTTOM - 20.0) / max(1, b - t))));
    dx = (area + LEFT - (l + r) * zoom) / 2;
    dy = (height + TOP - BOTTOM - (t + b) * zoom) / 2;
  }

  String mainKey(String id) {
    if (id.startsWith("raw/")) return id.substring(4);
    if (primary.containsKey(id)) return primary.get(id);
    return p.steps.get(id).outputs().get(0).key();
  }

  private String rawQuantity(String key) {
    return "×" + c.unit(key, p.raw.getOrDefault(key, p.need.getOrDefault(key, 0L)));
  }

  void layout() {
    traced = null;
    cards.clear();
    loop.clear();
    for (Cycle er : p.cycles)
      for (String k : er.path().subList(er.from(), er.path().size())) loop.add(p.node(k));
    Map<String, Integer> depth = new LinkedHashMap<>();
    goalLabels.clear();
    if (combined && !p.goals.isEmpty()) {
      p.goals.forEach(
          (key, n) -> {
            String id = p.node(key);
            if (id.startsWith("raw/")
                && !p.raw.containsKey(key)
                && !p.pending.contains(key)
                && !p.locked.containsKey(id)
                && p.taken.getOrDefault(key, 0L) < n) {
              for (var r : p.steps.values())
                if (r.yieldOf(key, true) > 0) {
                  id = r.id();
                  break;
                }
            }
            goalLabels.merge(id, c.name(key) + " ×" + n, (a, b) -> a + " + " + b);
            depth.put(id, 0);
          });
    } else depth.put(p.node(root), 0);
    Layout72.depths(depth, up, expanded, loop);
    Map<String, Integer> lanes = combined ? projectLanes(depth) : Map.of();
    int far = Collections.max(depth.values());
    if (!combined && far >= 2 && far <= 3 && depth.size() <= 12) {
      Map<String, Integer> rank = new LinkedHashMap<>();
      for (Link l : p.links)
        if (depth.containsKey(l.target()) && depth.containsKey(l.source()))
          rank.merge(l.source(), depth.get(l.target()), Math::max);
      var entries = new ArrayList<>(depth.entrySet());
      entries.sort(Comparator.comparingInt(e -> -rank.getOrDefault(e.getKey(), 0)));
      depth.clear();
      for (var entry : entries) {
        String id = entry.getKey();
        depth.put(id, id.startsWith("raw/") && !p.locked.containsKey(id) ? far : entry.getValue());
      }
    }
    int x = 0;
    boolean vertical = Options.get("direction") >= 2;
    var layers = new TreeMap<Integer, List<String>>();
    depth.forEach((k, n) -> layers.computeIfAbsent(n, z -> new ArrayList<>()).add(k));
    Arrange74.order(layers, up, down);
    for (var layer : layers.values()) {
      int y = 0, w = 0;
      List<Card> column = new ArrayList<>();
      for (String id : layer) {
        Recipe r = p.steps.get(id);
        int cols = r == null ? 1 : min(3, max(1, (r.outputs().size() + 2) / 3));
        int cw = r == null ? 132 : 105 + cols * 40;
        int h =
            r == null
                ? 43
                : 43
                    + max(
                            3,
                            max(
                                (r.inputs().size() + 2) / 3,
                                (r.outputs().size() + cols - 1) / cols))
                        * 20;
        if (r == null) {
          String key = id.substring(4);
          String qty = rawQuantity(key);
          cw = max(cw, 110 + font.width(qty));
          if (p.pending.contains(key)) h += 12;
        }
        if (r != null && !r.grid()) {
          Diagram d = c.diagram(r);
          cw = d.width;
          h = d.height;
        }
        if (p.locked.containsKey(id)) {
          cw = 172;
          h = 104;
        }
        if (vertical) {
          int temp = cw;
          cw = h;
          h = temp;
        }
        w = max(w, cw);
        column.add(new Card(id, mainKey(id), x - cw, y, cw, h));
        y += h + Options.get("space");
      }
      for (Card a : column)
        cards.put(a.id, new Card(a.id, a.key, a.x, a.y - (y - Options.get("space")) / 2, a.w, a.h));
      x -= w + Options.get("gap");
    }

    if (combined) separate(lanes, depth);
    edit.place(depth);
    routeLinks(depth);
    Mini.dirty = true;
  }

  // An upstream recipe with multiple owners occupies a single common column.
  Map<String, Integer> projectLanes(Map<String, Integer> depth) {
    Map<String, Integer> owners = new LinkedHashMap<>();
    Map<String, List<String>> parents = new HashMap<>();
    for (Link l : p.links)
      if (expanded.contains(l.target()))
        parents.computeIfAbsent(l.target(), k -> new ArrayList<>()).add(l.source());
    int n = 0;
    for (String goal : goalLabels.keySet()) {
      var todo = new ArrayDeque<String>();
      todo.add(goal);
      var seen = new HashSet<String>();
      while (!todo.isEmpty()) {
        String k = todo.removeFirst();
        if (!seen.add(k) || !depth.containsKey(k)) continue;
        owners.merge(k, n, (a, b) -> -1);
        todo.addAll(parents.getOrDefault(k, List.of()));
      }
      n++;
    }
    if (depth.size() <= 40) {
      Map<Integer, Integer> end = new HashMap<>();
      depth.forEach((id, d) -> end.merge(owners.getOrDefault(id, 0), d, Math::max));
      depth.replaceAll(
          (id, d) ->
              id.startsWith("raw/") && !goalLabels.containsKey(id) && !p.locked.containsKey(id)
                  ? end.get(owners.getOrDefault(id, 0))
                  : d);
    }
    int right = -1, left = Integer.MAX_VALUE;
    for (var e : depth.entrySet()) {
      if (owners.getOrDefault(e.getKey(), 0) < 0) left = min(left, e.getValue());
      else right = max(right, e.getValue());
    }
    if (left <= right) {
      int shift = right + 1 - left;
      depth.replaceAll((id, d) -> owners.getOrDefault(id, 0) < 0 ? d + shift : d);
    }
    return owners;
  }

  void separate(Map<String, Integer> owners, Map<String, Integer> depth) {
    var groups = new TreeMap<Integer, Map<Integer, List<Card>>>();
    for (var a : cards.values())
      groups
          .computeIfAbsent(owners.getOrDefault(a.id, 0), v -> new TreeMap<>())
          .computeIfAbsent(depth.get(a.id), v -> new ArrayList<>())
          .add(a);
    Map<Integer, Integer> heights = new HashMap<>();
    int total = 0;
    for (var e : groups.entrySet()) {
      int h = 0;
      for (var col : e.getValue().values())
        h =
            max(
                h,
                col.stream()
                        .mapToInt(
                            a ->
                                a.h
                                    + (goalLabels.containsKey(a.id) ? 30 : 0)
                                    + Options.get("space"))
                        .sum()
                    - Options.get("space"));
      heights.put(e.getKey(), h);
      if (e.getKey() >= 0) total += h + Options.get("orderGap");
    }
    int top = -(total - Options.get("orderGap")) / 2;
    for (var e : groups.entrySet()) {
      int h = heights.get(e.getKey()), cy = e.getKey() < 0 ? 0 : top + h / 2;
      if (e.getKey() >= 0) top += h + Options.get("orderGap");
      for (var col : e.getValue().values()) {
        int y =
            cy
                - (col.stream()
                            .mapToInt(
                                a ->
                                    a.h
                                        + (goalLabels.containsKey(a.id) ? 30 : 0)
                                        + Options.get("space"))
                            .sum()
                        - Options.get("space"))
                    / 2;
        for (var a : col) {
          if (goalLabels.containsKey(a.id)) y += 30;
          cards.put(a.id, new Card(a.id, a.key, a.x, y, a.w, a.h));
          y += a.h + Options.get("space");
        }
      }
    }
  }

  // Give each material a separate connection at the destination. Route long shared
  // connections around the columns instead of drawing them behind other cards.
  void routeLinks(Map<String, Integer> depth) {
    routes.clear();
    avoid73.reset(this);
    if (edit.dir == 0) routeForward(depth, cards);
    else {
      Map<String, Card> rotated = new LinkedHashMap<>();
      for (Card a : cards.values()) {
        boolean v = edit.dir >= 2;
        int x = v ? a.y : a.x, y = v ? a.x : a.y, w = v ? a.h : a.w, h = v ? a.w : a.h;
        rotated.put(a.id, new Card(a.id, a.key, edit.dir % 2 == 0 ? x : -x - w, y, w, h));
      }
      routeForward(depth, rotated);
    }
  }

  void routeForward(Map<String, Integer> depth, Map<String, Card> cards) {
    Map<String, List<Link>> incoming = new LinkedHashMap<>();
    Map<Integer, Integer> columnLeft = new HashMap<>();
    int top = 0, bottom = 0;
    for (Card a : cards.values()) {
      top = min(top, a.y - (goalLabels.containsKey(a.id) ? 30 : 0));
      bottom = max(bottom, a.y + a.h);
      columnLeft.merge(depth.get(a.id), a.x, Math::min);
    }
    for (Link l : p.links)
      if (cards.containsKey(l.source())
          && cards.containsKey(l.target())
          && expanded.contains(l.target()))
        incoming.computeIfAbsent(l.target(), k -> new ArrayList<>()).add(l);
    Map<String, Integer> lanes = new LinkedHashMap<>();
    Set<Integer> reserved = new HashSet<>();
    Map<Integer, Integer> occupied = new HashMap<>();
    for (var entry : incoming.entrySet()) {
      Card b = cards.get(entry.getKey());
      var links = entry.getValue();
      links.sort(Comparator.comparingInt(l -> cards.get(l.source()).y));
      int pitch = min(14, (b.h - 12) / links.size());
      int index = 0;
      for (Link l : links) {
        Card a = cards.get(l.source());
        int level = depth.get(b.id), sx = a.x + a.w;
        int endY = b.y + b.h / 2 + ((2 * index++ - links.size() + 1) * pitch) / 2;
        int x2 = columnLeft.get(level) - 7 - 4 * ((occupied.merge(level, 1, Integer::sum) - 1) % 7);
        int x1 = x2, laneY = a.y + a.h / 2;
        if (depth.get(a.id) > level + 1) {
          int n = lanes.computeIfAbsent(l.source() + "/" + l.item(), k -> lanes.size());
          x1 = sx + 6 + 4 * (n % 3);
          laneY = a.y + a.h / 2 < 0 ? top - 13 - n * 6 : bottom + 13 + n * 6;
          if (combined && cards.size() <= 140) {
            int sy = a.y + a.h / 2, score = Integer.MAX_VALUE;
            var options = new TreeSet<Integer>();
            options.add(sy);
            options.add(endY);
            options.add((sy + endY) / 2);
            for (Card obstacle : cards.values()) {
              if (obstacle.x >= x2 || obstacle.x + obstacle.w <= x1) continue;
              options.add(obstacle.y - (goalLabels.containsKey(obstacle.id) ? 36 : 10));
              options.add(obstacle.y + obstacle.h + 9);
            }
            outer:
            for (int candidate : options) {
              for (int i = -4; i <= 4; i++) if (reserved.contains(candidate + i)) continue outer;
              for (Card obstacle : cards.values()) {
                if (obstacle.x >= x2 || obstacle.x + obstacle.w <= x1) continue;
                if (candidate > obstacle.y - (goalLabels.containsKey(obstacle.id) ? 33 : 7)
                    && candidate < obstacle.y + obstacle.h + 7) continue outer;
              }
              int cost =
                  abs(sy - candidate)
                      + abs(endY - candidate)
                      + abs(candidate - (sy + endY) / 2) / 3;
              if (cost < score) {
                score = cost;
                laneY = candidate;
              }
            }
            reserved.add(laneY);
          }
        }
        routes.put(l, new Route(x1, x2, endY, laneY));
      }
    }
  }

  void toggle(String id) {
    var old = edit.save();
    flow.begin(id);
    if (!expanded.remove(id)) expanded.add(id);
    layoutStable74();
    flow.finishLayout();
    edit.commit(old);
  }

  final Deque<Edit72.Camera> return74 = new ArrayDeque<>();

  void jump74(String key) {
    if (return74.size() >= 24) return74.removeLast();
    return74.push(edit.camera());
    var old = edit.save();
    flow.begin(p.node(key));
    Orders.open(this, key, false);
    flow.finishLayout();
    edit.commit(old);
  }

  void align74(String branch) {
    var old = edit.save();
    flow.begin(branch == null ? p.node(root) : branch);
    var keep = new LinkedHashMap<>(cards);
    if (branch == null) {
      offsets.clear();
      keep.clear();
    } else {
      var queue = new ArrayDeque<String>();
      queue.add(branch);
      while (!queue.isEmpty()) {
        String id = queue.removeFirst();
        if (keep.remove(id) == null) continue;
        offsets.remove(id);
        if (expanded.contains(id)) queue.addAll(up.getOrDefault(id, List.of()));
      }
    }
    edit.preserve = keep;
    edit.aligning = true;
    try {
      layout();
    } finally {
      edit.aligning = false;
      edit.preserve = Map.of();
    }
    Mini.dirty = true;
    flow.finishLayout();
    edit.commit(old);
  }

  void layoutStable74() {
    edit.preserve = new LinkedHashMap<>(cards);
    try {
      layout();
    } finally {
      edit.preserve = Map.of();
    }
  }

  void showCycle() {
    cycle = (cycle + 1) % p.cycles.size();
    for (String k : p.cycles.get(cycle).path()) expanded.add(p.node(k));
    layout();
    center();
  }

  void hit(int x, int y, int w, int h, String key, String tip, Runnable l, Runnable r) {
    hits.add(new Hit(x, y, w, h, key, tip, l, r));
  }

  void worldHit(int x, int y, int w, int h, String key, String tip, Runnable l, Runnable r) {
    int x1 = max(0, (int) (dx + x * zoom)), y1 = max(TOP, (int) (dy + y * zoom));
    int x2 = min(area, (int) (dx + (x + w) * zoom)),
        y2 = min(height - BOTTOM, (int) (dy + (y + h) * zoom));
    x1 = max(LEFT, x1);
    if (x2 > x1 && y2 > y1) hit(x1, y1, x2 - x1, y2 - y1, key, tip, l, r);
  }

  Hit at(double x, double y) {
    for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).contains(x, y)) return hits.get(i);
    return null;
  }

  final StationPicker stationPicker = new StationPicker();

  void select(String key) {
    stationPicker.invalidate();
    query.setFocused(false);
    modal = key;
    page = 0;
    amount.setFocused(false);
  }

  void choose(String k, String id) {
    edit.choose(k, id);
  }

  void trace() {
    if (Objects.equals(hover, traced) && (hover != null || focus.isEmpty())) return;
    traced = hover;
    Mirror75.trace(p, hover, cards.keySet(), up, down, focus, red, green);
  }

  void box(GuiGraphics g, int x, int y, int w, int h, int edge, int fill) {
    g.fill(x, y, x + w, y + h, edge);
    g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
  }

  void label(GuiGraphics g, String s, int x, int y, int w, int color) {
    g.drawString(font, font.plainSubstrByWidth(s, max(0, w)), x, y, color, false);
  }

  void button(
      GuiGraphics g,
      int x,
      int y,
      int w,
      String text,
      String tip,
      int mx,
      int my,
      Runnable action) {
    boolean over = mx >= x && mx < x + w && my >= y && my < y + 17;
    B2.plate(g, x, y, w, 17, 3, over ? TEAL : B2.PERI, over ? B2.active : PAPER);
    g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x33ffffff);
    String t = font.plainSubstrByWidth(text, w - 4);
    label(g, t, x + (w - font.width(t)) / 2, y + 5, w, over ? TEAL : INK);
    hit(x, y, w, 17, null, tip, action, null);
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float dt) {
    Wires72.frame();
    Hit old = at(mx, my);
    hover = modal == null && !adding && old != null ? old.key : null;
    hint = old == null ? null : old.hint;
    hits.clear();
    String under = hover;
    if (selected != null) hover = selected;
    trace();
    if (exporting) {
      exporting = false;
      exportNow(g);
    }
    g.fill(0, 0, width, height, Options.rgb("back"));
    g.enableScissor(LEFT, TOP, area, height - BOTTOM);
    grid(g, LEFT, TOP, area, height - BOTTOM, dx, dy, zoom);
    g.pose().pushPose();
    drawGraph(g, true);
    g.pose().popPose();
    flow.overlay(g, mx, my);
    g.disableScissor();
    hover = under;
    top(g, mx, my, dt);
    summary(g, mx, my);
    g.fill(0, height - BOTTOM, width, height, PAPER);
    String status =
        Options.on("menu")
            ? "Shift • рамка    Ctrl • выбор    ПКМ • действия    Колесо • масштаб"
            : "ЛКМ • рецепт    ПКМ • ветвь    Колесо • масштаб";
    if (!p.pending.isEmpty())
      status = "Выберите рецепты • " + p.pending.size() + "    Итог предварительный";
    if (c.incomplete) status = "Часть слотов недоступна • расчёт может быть неполным";
    if (!p.random.isEmpty()) status = "Есть случайные выходы • расчёт при успехе, без гарантии";
    if (!p.locked.isEmpty()) status = "Закрыто этапов • " + p.locked.size() + "   Итог неполный";
    if (!p.cycles.isEmpty()) {
      status = "Ошибка: бесконечный цикл";
      if (cycle >= 0)
        status +=
            "   " + String.join(" → ", p.cycles.get(cycle).path().stream().map(c::name).toList());
      hit(
          0,
          height - BOTTOM,
          width,
          BOTTOM,
          null,
          cycle < 0 ? "Показать путь к циклу" : status,
          this::showCycle,
          null);
    }
    if (c.project.active) status = "Проект • " + status;
    if (StockClient.mode > 0 && (!StockClient.valid() || StockClient.partial))
      status = "Склад • данные неполные";
    if (!notice.isEmpty()) status = notice;
    if (!Profiles.error.isEmpty()) status = Profiles.error;
    label(
        g,
        status,
        7,
        height - 13,
        width - 14,
        !p.cycles.isEmpty() ? RED : p.random.isEmpty() ? MUTED : GOLD);
    if (adding) addMenu(g, mx, my);
    else if (modal != null) picker(g, mx, my);
    else if (Options.on("tips") && (hover != null || hint != null)) tooltip(g, mx, my);
  }

  static final int LEFT = 32;
  boolean hideSide, pan, adding;
  int navPage, tabFirst;
  EditBox query;
  final Set<Integer> folded = new HashSet<>();
  String moving;
  final Map<String, int[]> offsets = new HashMap<>();

  List<TreeScreen> tabs = new ArrayList<>();

  final Deque<Edit72.Action> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
  String filter = "";
  int matchIndex = -1;
  String found;
  List<String> results = List.of();
  List<net.minecraft.world.item.ItemStack> library;
  List<net.minecraft.world.item.ItemStack> matches = List.of();
  int searchX, searchW;

  void shift(boolean back) {
    edit.shift(back);
  }

  String scope() {
    return c.project.active ? "project" : "global";
  }

  void recenter() {
    var old = edit.save();
    edit.pins.clear();
    edit.group.clear();
    offsets.clear();
    layout();
    center();
    edit.commit(old);
  }

  boolean allOpen74() {
    return !p.steps.isEmpty() && expanded.containsAll(p.steps.keySet());
  }

  void expand(boolean open) {
    var old = edit.save();
    if (!firstShow) flow.begin(p.node(root));
    expanded.clear();
    if (open) expanded.addAll(p.steps.keySet());
    layoutStable74();
    center();
    if (!firstShow) {
      flow.finishLayout();
      edit.commit(old);
    }
  }

  void setPanel() {
    side = hideSide ? 0 : min(220, max(130, width * 23 / 100));
    area = width - side;
    amount.visible = !hideSide && !combined;
    amount.setX(area + side - 77);
    amount.setY(TOP + 30);
    amount.setFocused(false);
  }

  void fitButton(
      GuiGraphics g,
      int x,
      int y,
      int w,
      String txt,
      boolean active,
      int mx,
      int my,
      String tip,
      Runnable r) {
    boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
    B2.title(g, x, y, w, 20, active || over);
    String s = font.plainSubstrByWidth(txt, w - 6);
    g.drawString(font, s, x + (w - font.width(s)) / 2, y + 6, INK, false);
    hit(x, y, w, 20, null, tip, r, null);
  }

  void openTab(String k) {
    if (landing74) {
      minecraft.setScreen(new TreeScreen(previous, c, k, null));
      return;
    }
    if (tabs.size() >= 24) {
      notice = "Открыто 24 вкладки";
      return;
    }
    var t = new TreeScreen(previous, c, k, null);
    t.tabs = tabs;
    tabs.add(t);
    t.tabFirst = tabFirst;
    minecraft.setScreen(t);
  }

  void closeTab(TreeScreen t) {
    if (!tabs.contains(t)) return;
    if (Tracker.pins.contains(t)
        || tabs.size() == 1 && Tracker.pins.contains(c.project.board)) {
      minecraft.setScreen(
          new net.minecraft.client.gui.screens.ConfirmScreen(
              yes -> {
                if (yes) closeConfirmed(t);
                else minecraft.setScreen(this);
              },
              Component.literal("Закрыть закреплённую вкладку?"),
              Component.literal("«" + Tracker.title(t) + "» будет закрыта. Закрепление снимется.")));
    } else closeConfirmed(t);
  }

  private void closeConfirmed(TreeScreen t) {
    int i = tabs.indexOf(t);
    if (i < 0) return;
    tabs.remove(t);
    if (Tracker.pins.contains(t)) Tracker.remove(t);
    if (!tabs.isEmpty() && this == t) Tracker.follow(tabs.get(max(0, i - 1)));
    if (tabs.isEmpty()) {
      if (Tracker.pins.contains(c.project.board)) Tracker.remove(c.project.board);
      Tracker.update(true);
      Pin71.remember();
    }
    Session73.save(tabs.isEmpty() ? this : this == t ? tabs.get(max(0, i - 1)) : this);
    if (tabs.isEmpty()) minecraft.setScreen(previous);
    else if (this == t) minecraft.setScreen(tabs.get(max(0, i - 1)));
    else if (combined) {
      root = tabs.getFirst().root;
      rebuild();
      center();
      if (minecraft.screen != this) minecraft.setScreen(this);
    } else if (minecraft.screen != this) minecraft.setScreen(this);
  }

  void find(boolean next) {
    String f = filter.toLowerCase(Locale.ROOT).strip();
    if (f.isEmpty()) {
      found = null;
      notice = "";
      return;
    }
    var keys = new ArrayList<String>();
    for (var k : p.need.keySet()) {
      boolean hit =
          switch (f) {
            case "#locked" -> p.locked.containsKey(p.node(k));
            case "#missing" -> p.raw.containsKey(k);
            case "#cycle" -> loop.contains(p.node(k));
            case "#unknown" -> p.pending.contains(k);
            default ->
                f.startsWith("@")
                    ? k.startsWith(f.substring(1) + ":")
                    : c.name(k).toLowerCase(Locale.ROOT).contains(f) || k.contains(f);
          };
      if (hit) keys.add(k);
    }
    if (keys.isEmpty()) {
      found = null;
      notice = "Нет совпадений";
      return;
    }
    if (!keys.equals(results)) matchIndex = -1;
    results = keys;
    matchIndex = Math.floorMod(matchIndex + (next ? 1 : -1), keys.size());
    var key = keys.get(matchIndex);
    found = p.node(key);
    Set<String> path = new HashSet<>();
    path.add(found);
    boolean more;
    do {
      more = false;
      for (Link l : p.links)
        if (path.contains(l.source()) && path.add(l.target())) {
          expanded.add(l.target());
          more = true;
        }
    } while (more);
    layout();
    Card a = cards.get(found);
    if (a == null)
      for (var card : cards.values()) {
        var step = p.steps.get(card.id);
        if (step != null && step.makes(key)) {
          a = card;
          found = a.id;
          break;
        }
      }
    if (a != null) {
      zoom = max(zoom, 1);
      dx = (area + LEFT) / 2.0 - (a.x + a.w / 2.0) * zoom;
      dy = (height + TOP - BOTTOM) / 2.0 - (a.y + a.h / 2.0) * zoom;
    }
    notice =
        (matchIndex + 1)
            + " / "
            + keys.size()
            + "    "
            + c.name(key)
            + (a == null ? " • в запасе" : "");
  }

  void inventoryMode() {
    Profiles.data.inventory = !Profiles.data.inventory;
    Profiles.save();
    rebuild();
    center();
  }

  void startAdd() {
    adding = true;
    query.setValue("");
    navPage = 0;
    setFocused(query);
    query.setFocused(true);
    if (library == null) {
      library = new ArrayList<>();
      for (var i : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
        try {
          var s = i.getDefaultInstance();
          if (!s.isEmpty()) library.add(s);
        } catch (RuntimeException ignored) {
        }
      }
    }
    filterItems();
  }

  void filterItems() {
    navPage = 0;
    String f = filter.strip().toLowerCase(Locale.ROOT);
    if (library != null)
      matches =
          library.stream()
              .filter(
                  s -> {
                    var id =
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());
                    return f.isEmpty()
                        || id.toString().contains(f)
                        || s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(f);
                  })
              .toList();
  }

  void addMenu(GuiGraphics g, int mx, int my) {
    hits.clear();
    g.pose().pushPose();
    g.pose().translate(0, 0, 290);
    g.fill(0, TOP, width, height, 0xda04091c);
    int w = min(368, width - 12), x = (width - w) / 2, y = TOP + 6;
    int per = max(1, (height - TOP - 70) / 21);
    int pages = max(1, (matches.size() + per - 1) / per);
    navPage = max(0, min(navPage, pages - 1));
    B2.plate(g, x, y, w, height - y - 6, 5, TEAL, PAPER);
    label(g, "Новая вкладка • введите название в поиске", x + 8, y + 9, w - 37, TEAL);
    button(g, x + w - 24, y + 4, 18, "×", null, mx, my, this::endAdd);
    if (matches.isEmpty()) label(g, "Ничего не найдено", x + 12, y + 34, w - 24, MUTED);
    for (int i = navPage * per; i < min(matches.size(), (navPage + 1) * per); i++) {
      var item = matches.get(i);
      int yy = y + 25 + 21 * (i % per);
      g.fill(
          x + 6,
          yy,
          x + w - 6,
          yy + 20,
          mx > x && mx < x + w && my >= yy && my < yy + 20 ? B2.active : DARK);
      g.renderItem(item, x + 9, yy + 2);
      label(g, item.getHoverName().getString(), x + 30, yy + 6, w - 41, INK);
      hit(
          x + 6,
          yy,
          w - 12,
          20,
          null,
          null,
          () -> {
            if (!landing74) endAdd();
            openTab(c.item(item));
          },
          null);
    }
    button(g, x + 8, height - 29, 23, "<", null, mx, my, () -> navPage--);
    label(g, (navPage + 1) + " / " + pages, x + 39, height - 24, w - 83, MUTED);
    button(g, x + w - 31, height - 29, 23, ">", null, mx, my, () -> navPage++);
    g.pose().popPose();
  }

  void endAdd() {
    if (landing74) {
      minecraft.setScreen(previous);
      return;
    }
    adding = false;
    query.setValue("");
    setFocused(null);
  }

  void top(GuiGraphics g, int mx, int my, float dt) {
    g.fillGradient(0, 0, width, TOP, B2.header, DARK);
    g.fill(0, TOP - 1, width, TOP, B2.LINE);
    int logo = width >= 570 ? 110 : width >= 423 ? 84 : 28;
    g.pose().pushPose();
    g.pose().translate(6, 7, 0);
    g.pose().scale(1.45f, 1.45f, 1);
    B2.icon(g, 15, 0, 0, B2.SKY);
    g.pose().popPose();
    if (logo > 30) {
      g.pose().pushPose();
      g.pose().translate(30, logo > 100 ? 10 : 12, 0);
      float z = logo > 100 ? 1.27f : .91f;
      g.pose().scale(z, z, 1);
      g.drawString(font, "CraftGraph", 0, 0, INK, false);
      g.pose().popPose();
    }
    int pw = width >= 480 ? 60 : 22;
    int space = searchX - 29 - logo - pw - 77;
    int hx = searchX - pw - 77;
    boolean shown = Profiles.data.hud;
    B2.plate(g, hx, 6, 22, 20, 3, shown ? TEAL : EDGE, B2.header);
    B2.icon(g, 30, hx + 5, 9, shown ? TEAL : INK);
    hit(
        hx,
        6,
        22,
        20,
        null,
        shown ? "Скрыть мини-дерево" : "Показать мини-дерево",
        () -> {
          Profiles.data.hud = !shown;
          Profiles.save();
        },
        null);
    int gear = searchX - pw - 52;
    B2.plate(g, gear, 6, 22, 20, 3, TEAL, B2.header);
    B2.icon(g, 13, gear + 5, 9, TEAL);
    hit(
        gear,
        6,
        22,
        20,
        null,
        "Настройки CraftGraph",
        () -> minecraft.setScreen(new Settings(this)),
        null);
    fitButton(
        g,
        searchX - pw - 27,
        6,
        pw - 3,
        pw > 30 ? "Проект" : "П",
        combined,
        mx,
        my,
        "Все вкладки на одном полотне • Ctrl+P",
        this::overview);
    int fx = searchX - 25;
    B2.plate(g, fx, 6, 22, 20, 3, B2.PERI, B2.header);
    B2.icon(g, 6, fx + 5, 9, c.project.active ? TEAL : INK);
    hit(
        fx,
        6,
        22,
        20,
        null,
        "Проекты • сохранить, открыть, экспортировать",
        this::manage,
        this::quickSave);
    int visible = max(1, space / 93),
        used = min(visible, tabs.size()),
        tw = min(141, space / max(1, used));
    int selected = tabs.indexOf(this);
    tabFirst = min(max(0, selected - visible + 1), max(0, tabs.size() - used));
    for (int j = 0; j < used; j++) {
      var t = tabs.get(j + tabFirst);
      int x = logo + j * tw;
      B2.title(g, x, 4, tw - 2, 25, t == this);
      if (t == this && Flow72.ease(flow.tabAt, 240) < 1)
        g.fill(x + 2, 26, x + 2 + round((tw - 6) * Flow72.ease(flow.tabAt, 240)), 28, TEAL);
      t.icons.draw(g, t.root, x + 4, 8);
      label(g, t.c.name(t.root), x + 23, 12, tw - 41, INK);
      label(g, "×", x + tw - 15, 12, 10, INK);
      hit(
          x,
          4,
          tw - 18,
          25,
          null,
          t.c.name(t.root) + " • Ctrl+Tab",
          () -> {
            if (this != t) minecraft.setScreen(t);
          },
          () -> closeTab(t));
      hit(x + tw - 18, 4, 16, 25, null, "Закрыть вкладку", () -> closeTab(t), null);
    }
    fitButton(
        g,
        logo + used * tw + 1,
        6,
        20,
        "+",
        false,
        mx,
        my,
        "Новая вкладка • Ctrl+T",
        this::startAdd);
    B2.plate(g, searchX, 5, searchW, 21, 3, query.isFocused() ? TEAL : EDGE, DARK);
    B2.icon(g, 9, searchX + 5, 9, MUTED);
    query.render(g, mx, my, dt);
    hit(
        searchX,
        5,
        searchW,
        21,
        null,
        "Поиск • Ctrl+F • Enter    #locked  #missing  #cycle  #unknown  @мод",
        () -> {
          setFocused(query);
          query.setFocused(true);
        },
        null);
    fitButton(g, width - 25, 5, 21, "×", false, mx, my, "Закрыть дерево", this::onClose);
    g.fill(0, TOP, LEFT, height - BOTTOM, DARK);
    g.fill(LEFT - 1, TOP, LEFT, height - BOTTOM, B2.LINE);
    int stride = min(32, (height - TOP - BOTTOM - 4) / 10), sz = min(24, stride - 2);
    tool(
        g,
        0,
        0,
        !pan,
        "Выбор • перетаскивайте карточки за заголовок",
        () -> pan = false,
        null,
        mx,
        my,
        sz,
        stride);
    tool(g, 1, 1, pan, "Перемещение полотна", () -> pan = true, null, mx, my, sz, stride);
    tool(
        g,
        2,
        allOpen74() ? 28 : 26,
        false,
        allOpen74() ? "Свернуть всё дерево" : "ЛКМ • раскрыть всё   ПКМ • свернуть всё",
        () -> expand(!allOpen74()),
        () -> expand(false),
        mx,
        my,
        sz,
        stride);
    tool(
        g,
        3,
        3,
        false,
        "ЛКМ • в центр   ПКМ • сбросить позиции и закрепления",
        this::center,
        this::recenter,
        mx,
        my,
        sz,
        stride);
    tool(
        g,
        4,
        4,
        false,
        "Отменить • Ctrl+Z   Повторить • ПКМ или Ctrl+Y",
        () -> shift(true),
        () -> shift(false),
        mx,
        my,
        sz,
        stride);
    tool(
        g,
        5,
        5,
        false,
        "PNG • ПКМ для CSV • Shift для настроек",
        () -> {
          if (hasShiftDown()) minecraft.setScreen(new ExportMenu(this));
          else exportImage();
        },
        this::exportTable,
        mx,
        my,
        sz,
        stride);
    tool(
        g,
        6,
        7,
        Profiles.data.inventory,
        "Учитывать инвентарь",
        this::inventoryMode,
        null,
        mx,
        my,
        sz,
        stride);
    tool(
        g,
        7,
        11,
        hideSide,
        "Показать или скрыть сводку",
        () -> {
          hideSide = !hideSide;
          setPanel();
          center();
        },
        null,
        mx,
        my,
        sz,
        stride);
    tool(g, 8, 29, false, "Выровнять дерево", () -> align74(null), null, mx, my, sz, stride);
    tool(
        g,
        9,
        31,
        false,
        "Вернуть камеру",
        () -> {
          if (!return74.isEmpty()) edit.camera(return74.pop());
          else notice = "Нет предыдущего положения";
        },
        null,
        mx,
        my,
        sz,
        stride);
    int y = height - BOTTOM - 24;
    if (area > LEFT + 165)
      fitButton(
          g,
          LEFT + 98,
          y,
          66,
          "Склад",
          StockClient.mode > 0 || Tracker.target != null,
          mx,
          my,
          "Хранилища и HUD • Ctrl+H",
          () -> minecraft.setScreen(new StockMenu(this)));
    fitButton(g, LEFT + 4, y, 21, "−", false, mx, my, "Уменьшить", () -> zoomAt(-1));
    fitButton(
        g,
        LEFT + 27,
        y,
        43,
        (int) Math.round(zoom * 100) + "%",
        false,
        mx,
        my,
        "В центр",
        this::center);
    fitButton(g, LEFT + 72, y, 21, "+", false, mx, my, "Увеличить", () -> zoomAt(1));
  }

  void zoomAt(double by) {
    mouseScrolled((area + LEFT) / 2., (height + TOP - BOTTOM) / 2., 0, by);
  }

  void tool(
      GuiGraphics g,
      int n,
      int id,
      boolean active,
      String tip,
      Runnable l,
      Runnable r,
      int mx,
      int my,
      int sz,
      int stride) {
    int x = (LEFT - sz) / 2, y = TOP + 4 + n * stride;
    boolean over = mx >= x && mx < x + sz && my >= y && my < y + sz;
    B2.plate(
        g,
        x,
        y,
        sz,
        sz,
        3,
        active || over ? B2.SKY : B2.PERI,
        active ? B2.active : Palette71.mix(PAPER, B2.active, motion.hover(n, over)));
    B2.icon(g, id, x + (sz - 13) / 2, y + (sz - 13) / 2, active ? B2.SKY : INK);
    hit(x, y, sz, sz, null, tip, l, r);
  }

  private final Motion71 motion = new Motion71();

  net.minecraft.client.gui.Font font72() {
    return font;
  }

  boolean canvasExport, miniPass;

  final Avoid73 avoid73 = new Avoid73();

  // The detailed HUD draws the same visible cards, slots, routes and progress as the canvas.
  void drawGraph(GuiGraphics g, boolean wires) {
    flow.frame();
    flow.transform(g);
    if (wires) drawLinks(g);
    flow.depart(g);
    for (Card a : cards.values()) flow.draw(g, a);
  }

  private void drawLinks(GuiGraphics g) {
    for (var entry : routes.entrySet()) {
      var l = entry.getKey();
      var a = cards.get(l.source());
      var b = cards.get(l.target());
      var route = entry.getValue();
      if (a == null || b == null) continue;
      int along = edit.dir % 2 == 0 ? 1 : -1;
      int low =
          min(
              min(a.x, b.x),
              edit.dir < 2 ? min(route.first * along, route.last * along) : route.laneY);
      int high =
          max(
              max(a.x + a.w, b.x + b.w),
              edit.dir < 2 ? max(route.first * along, route.last * along) : route.laneY);
      int
          above =
              min(
                  min(a.y, b.y),
                  edit.dir < 2 ? route.laneY : min(route.first * along, route.last * along)),
          below =
              max(
                  max(a.y + a.h, b.y + b.h),
                  edit.dir < 2 ? route.laneY : max(route.first * along, route.last * along));
      if (flow.fraction >= 1
          && ((high + 8) * zoom + dx < LEFT
              || (low - 8) * zoom + dx > area
              || (below + 12) * zoom + dy < TOP
              || (above - 12) * zoom + dy > height - BOTTOM)) continue;
      line(g, l);
    }
  }

  int linkColor(Link l) {
    int color = Options.on("original") ? icons.color(l.item()) : Options.rgb("base");
    if (hover != null)
      color =
          red.contains(l.source()) && red.contains(l.target())
              ? Options.rgb("up")
              : green.contains(l.target()) && (green.contains(l.source()) || l.item().equals(hover))
                  ? Options.rgb("down")
                  : NetworkFrame.style() == NetworkFrame.QUARTZ
                      ? Palette71.mix(DARK, EDGE, 21)
                      : PAPER;
    if (cycle >= 0 && loop.contains(l.source()) && loop.contains(l.target())) color = RED;
    return color;
  }

  void line(GuiGraphics g, Link l) {
    Card a = cards.get(l.source()), b = cards.get(l.target());
    if (a == null || b == null || !expanded.contains(b.id)) return;
    int color = linkColor(l);
    boolean ready = hover == null && Progress.done(p, l.item());
    int dir = edit.dir;
    float f = canvasExport ? 1 : flow.fraction;
    if (f < 1) {
      a = flow.card(a);
      b = flow.card(b);
    }
    boolean vert = dir >= 2;
    boolean compact = !canvasExport && zoom * 100 < Options.get("lod");
    int x = a.x + a.w / 2, y = a.y + a.h / 2, t = b.x + b.w / 2, v = b.y + b.h / 2;
    if (!compact && f >= 1) {
      if (vert) {
        y = dir == 2 ? a.y + a.h : a.y;
        v = dir == 2 ? b.y : b.y + b.h;
      } else {
        x = dir == 0 ? a.x + a.w : a.x;
        t = dir == 0 ? b.x : b.x + b.w;
      }
    }
    var wire = new Wires72(this, l.item());
    Route route = routes.get(l);
    int[] bypass = f >= 1 && moving == null ? avoid73.bypass(this, l, a, b, compact) : null;
    if (bypass != null) {
      wire.draw(g, color, ready, 1, false, bypass);
      t = bypass[bypass.length - 2];
      v = bypass[bypass.length - 1];
    } else if (f >= 1
        && !compact
        && (vert ? (dir == 2 ? y < v : y > v) : (dir == 0 ? x < t : x > t))) {
      int sign = dir % 2 == 0 ? 1 : -1;
      int m = sign * route.first, n = sign * route.last, h = route.laneY;
      if (vert) t = route.endY;
      else v = route.endY;
      if (vert && m != n) wire.draw(g, color, ready, 1, false, x, y, x, m, h, m, h, n, t, n, t, v);
      else if (m != n) wire.draw(g, color, ready, 1, false, x, y, m, y, m, h, n, h, n, v, t, v);
      else if (Options.get("curve") == 2) wire.simple(g, color, ready, 1, false, x, y, t, v, vert);
      else if (vert) wire.draw(g, color, ready, 1, false, x, y, x, n, t, n, t, v);
      else wire.draw(g, color, ready, 1, false, x, y, n, y, n, v, t, v);
    } else if (!compact && f >= 1) {
      if (vert) {
        int off = min(a.x, b.x) - 9;
        wire.draw(
            g,
            color,
            ready,
            1,
            false,
            x,
            y,
            x,
            y + (dir == 2 ? 6 : -6),
            off,
            y + (dir == 2 ? 6 : -6),
            off,
            v + (dir == 2 ? -6 : 6),
            t,
            v + (dir == 2 ? -6 : 6),
            t,
            v);
      } else {
        int off = min(a.y, b.y) - 9;
        wire.draw(
            g,
            color,
            ready,
            1,
            false,
            x,
            y,
            x + (dir == 0 ? 6 : -6),
            y,
            x + (dir == 0 ? 6 : -6),
            off,
            t + (dir == 0 ? -6 : 6),
            off,
            t + (dir == 0 ? -6 : 6),
            v,
            t,
            v);
      }
    } else wire.simple(g, color, ready, f, false, x, y, t, v, vert);
    if (ready && Options.get("mode") == 1) color = Options.rgb("ready");
    if (f >= 1 && !compact)
      for (int i = 1; i <= 4; i++) {
        int j = dir % 2 == 0 ? -i : i - 1;
        if (vert) g.fill(t - i + 1, v + j, t + i + 1, v + j + 1, color);
        else g.fill(t + j, v - i + 1, t + j + 1, v + i + 1, color);
      }
  }

  void card(GuiGraphics g, Card a) {
    int x = a.x, y = a.y, w = a.w, h = a.h;
    if (goalLabels.containsKey(a.id)) {
      B2.title(g, x, y - 25, w, 19, true);
      label(g, goalLabels.get(a.id), x + 6, y - 19, w - 12, INK);
      worldHit(x, y - 25, w, 19, null, goalLabels.get(a.id), null, null);
    }
    Recipe r = p.steps.get(a.id);
    int color =
        a.id.equals(found)
            ? GOLD
            : red.contains(a.id)
                ? Options.rgb("up")
                : green.contains(a.id) ? Options.rgb("down") : Options.rgb("edge");
    if (cycle >= 0 && loop.contains(a.id)) color = RED;

    if (focus.contains(a.id)) {
      // Keep at least one visible pixel even when the canvas is zoomed out.
      int pad = max(1, (int) ceil(1 / zoom));
      B2.shape(g, x - pad, y - pad, w + 2 * pad, h + 2 * pad, 6, 0xffffffff);
      if (cycle < 0 || !loop.contains(a.id)) color = 0xffffffff;
    }
    B2.node(g, x, y, w, h, color, r != null || p.locked.containsKey(a.id));
    if (p.locked.containsKey(a.id)) {
      label(g, c.name(a.key), x + 5, y + 5, w - 22, GOLD);
      Chains.draw(this, g, a, p.locked.get(a.id));
    } else if (r == null) {
      boolean pending = p.pending.contains(a.key);
      String qty = rawQuantity(a.key);
      int tw = font.width(qty);
      int y0 = y + (pending ? 14 : 2);
      if (pending) label(g, "Выберите рецепт", x + 8, y + 5, w - 14, GOLD);
      g.pose().pushPose();
      g.pose().translate(x + 6, y0 + (h - (y0 - y) - 22) / 2, 1);
      g.pose().scale(1.34f, 1.34f, 1);
      icons.draw(g, a.key, 0, 0);
      g.pose().popPose();
      String name = c.name(a.key);
      int len = w - 43 - tw;
      var split = font.split(Component.literal(name), max(42, len));
      int yy = y0 + (h - y0 + y) / 2 - 4;
      int lines = min(3, split.size());
      for (int q = 0; q < lines; q++)
        g.drawString(font, split.get(q), x + 32, yy + q * 10 - 5 * (lines - 1), INK, false);
      label(g, qty, x + w - tw - 7, yy, tw + 1, INK);
      worldHit(x, y, w, h, a.key, null, () -> select(a.key), null);
    } else {
      if (Options.on("names"))
        g.drawString(
            font,
            font.plainSubstrByWidth(c.name(a.key), w - 23),
            x + 8,
            y + 5,
            Options.rgb("text"),
            false);
      label(g, expanded.contains(a.id) ? "−" : "+", x + w - 13, y + 4, 11, TEAL);
      worldHit(x, y, w, h, null, null, null, () -> toggle(a.id));
      worldHit(x, y, w, 16, null, "Переключить ветвь", () -> toggle(a.id), () -> toggle(a.id));
      if (!r.grid()) c.diagram(r).draw(this, g, a, r);
      else {
        int left = x + 6, top = y + 20;
        if (r.grid()) for (int i = 0; i < 9; i++) slot(g, left + (i % 3) * 20, top + (i / 3) * 20);
        int i = 0;
        for (Input input : r.inputs()) {
          int cell = r.grid() ? input.cell() : i++;
          int sx = left + cell % 3 * 20, sy = top + cell / 3 * 20;
          String option = null;
          for (Input base : c.originals.getOrDefault(r.id(), r).inputs())
            if (base.cell() == input.cell()
                && !base.key().equals(input.key())
                && !c.options(base.key()).isEmpty()) option = base.key();
          stack(
              g,
              a,
              sx,
              sy,
              input.key(),
              input.count(),
              input.tool() ? "Инструмент или катализатор • возможен износ" : null,
              option);
          if (input.tool()) g.fill(sx, sy, sx + 18, sy + 2, TEAL);
        }
        int arrowY = top + (h - 40) / 2;
        B2.flow(g, x + 69, arrowY, 14);
        for (int j = 0; j < 5; j++)
          g.fill(x + 82 - j, arrowY - j, x + 83 - j, arrowY + j + 2, TEAL);
        int cols = (w - 105) / 40;
        i = 0;
        int rows = (r.outputs().size() + cols - 1) / cols;
        for (Output o : r.outputs()) {
          int sx = x + 90 + (i % cols) * 40,
              sy = top + max(0, (h - 43 - rows * 20) / 2) + (i / cols) * 20;
          i++;
          String tip =
              o.chance() < 0
                  ? "Предмет крафтится с шансом, точный шанс неизвестен"
                  : o.chance() < 1
                      ? "Шанс " + chance(o.chance()) + " • число попыток не гарантировано"
                      : null;
          stack(g, a, sx, sy, o.key(), o.count(), tip, null);
          if (Options.on("chances") && tip != null) {
            g.pose().pushPose();
            g.pose().translate(sx + 20, sy + 6, 0);
            g.pose().scale(.65f, .65f, 1);
            label(g, chance(o.chance()), 0, 0, 45, GOLD);
            g.pose().popPose();
          }
        }
      }
      boolean conditional =
          r.outputs().stream()
              .anyMatch(
                  o ->
                      o.chance() < 1
                          && p.need.containsKey(o.key())
                          && r.yieldOf(o.key(), true) == 0);
      String runs =
          p.runs.containsKey(a.id)
              ? (conditional ? "При успехе ×" : "Запусков ×") + p.runs.get(a.id)
              : "Цикл";
      label(g, runs, x + 5, y + h - 14, w - 28, p.runs.containsKey(a.id) ? TEAL : RED);
      if (!Options.on("machines")) {
      } else if (!r.station().isEmpty()) icons.draw(g, r.station(), x + w - 20, y + h - 20);
      else label(g, "◆", x + w - 16, y + h - 14, 12, GOLD);
      worldHit(x + w - 22, y + h - 21, 21, 20, null, r.method(), null, null);
    }
    if (!miniPass && !p.locked.containsKey(a.id)) {
      if (Progress.done(p, a.key))
        Options.tick(
            g,
            x + w - 13,
            y + 6,
            Options.get("check")
                / 100f
                * (canvasExport
                    ? 1
                    : .4f + .6f * Flow72.ease(flow.ticks.getOrDefault(a.key, 0L), 230)),
            Options.rgb("ready"));
      else if (Options.on("partial") && p.taken.containsKey(a.key)) {
        int len = Mirror75.progressWidth(p, a.key, w - 8);
        g.fill(x + 4, y + h - 3, x + 4 + len, y + h - 1, Options.rgb("ready"));
      }
    }
    if (hover != null && !red.contains(a.id) && !green.contains(a.id)) {
      g.pose().pushPose();
      g.pose().translate(0, 0, 210);
      g.fill(
          x,
          y,
          x + w,
          y + h,
          NetworkFrame.special() ? (0x82000000 | (DARK & 0xffffff)) : 0xb50a1017);
      g.pose().popPose();
    }
  }

  String chance(double v) {
    if (v < 0) return "?%";
    return new java.text.DecimalFormat(
                "0.####", java.text.DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru")))
            .format(v * 100)
        + " %";
  }

  void slot(GuiGraphics g, int x, int y) {
    box(g, x, y, 19, 19, EDGE, DARK);
    g.fill(x + 1, y + 1, x + 18, y + 2, DARK);
  }

  void stack(GuiGraphics g, Card a, int x, int y, String k, long n, String tip, String option) {
    slot(g, x, y);
    icons.draw(g, k, x + 1, y + 1);
    if (Options.on("counts") && n > 1) {
      g.pose().pushPose();
      g.pose().translate(x + 18, y + 12, 205);
      float s = min(.8f, 19f / font.width("" + n));
      g.pose().scale(s, s, 1);
      boolean quartz = NetworkFrame.style() == NetworkFrame.QUARTZ;
      if (quartz) g.fill(-font.width("" + n) - 1, -1, 1, 9, 0xc0152947);
      g.drawString(font, "" + n, -font.width("" + n), 0, quartz ? 0xffffffff : INK);
      g.pose().popPose();
    }
    if (option != null || !c.options(k).isEmpty()) g.fill(x + 1, y + 1, x + 6, y + 3, GOLD);
    if (k.equals(hover)) g.renderOutline(x, y, 19, 19, 0xffffffff);
    if (option != null)
      tip = (tip == null ? "" : tip + " • ") + "Shift + ЛКМ • изменить допустимый вариант";
    worldHit(
        x,
        y,
        19,
        19,
        k,
        tip,
        () -> select(option != null && hasShiftDown() ? option : k),
        () -> toggle(a.id));
  }

  int listTop() {
    return TOP + 54;
  }

  int listEnd() {
    return height - BOTTOM - 31;
  }

  Map<String, Long> summarySection(int part) {
    if (part == -1) return p.goals;
    if (part == 1) return p.raw;
    if (part == 3) return p.taken;
    if (part == 5) return p.leftover;
    Map<String, Long> rows = new LinkedHashMap<>();
    if (part == 0) for (String k : p.pending) rows.put(k, Progress.missing(p, k));
    else
      p.need.forEach(
          (k, v) -> {
            if (p.locked.containsKey(p.node(k))) {
              if (part == 4) rows.put(k, v);
            } else if (part == 2
                && !p.pending.contains(k)
                && !p.raw.containsKey(k)
                && p.taken.getOrDefault(k, 0L) < v) rows.put(k, Progress.missing(p, k));
          });
    return rows;
  }

  void maximum73() {
    if (combined) return;
    try {
      var pool = Tracker.available(this);
      if (c.incomplete || StockClient.mode > 0 && (!StockClient.valid() || StockClient.partial)) {
        notice = "Для точного расчёта нужны полные данные о рецептах и запасах";
        return;
      }
      var result = Capacity73.calculate(book73(), root, pool, 9999999);
      if (c.incomplete) {
        notice = "Часть рецептов недоступна";
        return;
      }
      if (result.count() > 0 && (result.exact() || result.stop() == Capacity73.Stop.LIMIT)) {
        long total =
            Math.min(9999999L, result.count() + Math.min(9999999L, pool.getOrDefault(root, 0L)));
        amount.setValue(Long.toString(total));
      }
      notice =
          (!result.exact() && result.count() > 0 && result.stop() != Capacity73.Stop.LIMIT
                  ? "Доступно от " + result.count() + " • "
                  : "")
              + result.hint();
      if (!result.shortage().isEmpty()) {
        var e = result.shortage().entrySet().iterator().next();
        notice +=
            " • Не хватает "
                + c.name(e.getKey())
                + " ×"
                + c.unit(e.getKey(), e.getValue())
                + (result.shortage().size() > 1
                    ? " и ещё " + (result.shortage().size() - 1) + " поз."
                    : "");
      }
    } catch (RuntimeException | LinkageError e) {
      notice = "Максимум недоступен • проверьте рецепты";
      Client.LOG.warn("CraftGraph capacity", e);
    }
  }

  void summary(GuiGraphics g, int mx, int my) {
    if (hideSide) return;
    g.fill(area, TOP, width, height - BOTTOM, DARK);
    g.fill(area, TOP, area + 1, height - BOTTOM, B2.LINE);
    B2.title(g, area + 5, TOP + 4, side - 10, 20, true);
    label(
        g,
        combined ? "Сводка проекта" : "Сводка",
        area + 11,
        TOP + 10,
        side - (combined ? 21 : 76),
        INK);
    if (!combined)
      button(
          g,
          width - 63,
          TOP + 5,
          55,
          "Макс.",
          "Сколько ещё можно сделать из доступных материалов • без учёта готовой цели",
          mx,
          my,
          this::maximum73);
    if (combined) {
      fitButton(
          g,
          area + 5,
          TOP + 28,
          side - 10,
          c.project.name.isBlank() ? "Сохранить проект" : c.project.name,
          false,
          mx,
          my,
          "Открыть управление проектами",
          this::manage);
    } else {
      icons.draw(g, root, area + 7, TOP + 30);
      if (side > 146) label(g, c.name(root), area + 26, TOP + 35, side - 126, INK);
      hit(area + 5, TOP + 26, Math.max(20, side - 114), 24, root, null, () -> select(root), null);
      button(
          g,
          width - 98,
          TOP + 29,
          17,
          "−",
          "Уменьшить",
          mx,
          my,
          () -> amount.setValue("" + max(1, count - 1)));
      amount.render(g, mx, my, 0);
      button(
          g,
          width - 23,
          TOP + 29,
          17,
          "+",
          "Увеличить",
          mx,
          my,
          () -> amount.setValue("" + min(9999999, count + 1)));
    }
    int start = listTop(), bottom = listEnd();
    int y = start - scroll;
    g.enableScissor(area, start, width, bottom);
    if (Options.on("cost")) y = costSummary(g, y);
    String[] titles = {
      "Выбор рецепта",
      "Сырьё",
      "Этапы",
      Orders.interactive(this)
          ? "Учтено • запасы и отметки"
          : StockClient.mode == 0 ? "Из инвентаря" : "Из запасов",
      "Закрыто",
      "Остаток"
    };
    for (int part = combined ? -1 : 0; part < 6; part++) {
      var rows = summaryRows.computeIfAbsent(part, this::summarySection);
      if (rows.isEmpty() && part != 5) continue;
      int key = part;
      boolean partial =
          part == 5
              && (!p.pending.isEmpty()
                  || !p.locked.isEmpty()
                  || !p.cycles.isEmpty()
                  || !p.random.isEmpty());
      int accent = partial ? GOLD : part == 5 ? GREEN : part == 0 || part == 4 ? GOLD : INK;
      boolean closed = folded.contains(part);
      if (y + 17 > start && y < bottom) {
        B2.plate(g, area + 5, y, side - 10, 17, 2, EDGE, B2.header);
        label(
            g,
            (part == -1 ? "Цели • " + p.goals.size() : titles[part]) + (partial ? " • оценка" : ""),
            area + 11,
            y + 5,
            side - 34,
            accent);
        label(g, closed ? "+" : "−", width - 19, y + 5, 10, accent);
        hit(
            area + 4,
            max(start, y),
            side - 8,
            min(bottom, y + 17) - max(start, y),
            null,
            partial
                ? "Предварительно • есть неопределённые этапы"
                : part == 5 ? "Излишки партий и гарантированные побочные продукты" : null,
            () -> {
              if (!folded.remove(key)) folded.add(key);
            },
            null);
      }
      y += 18;
      if (!closed) {
        if (rows.isEmpty()) {
          label(g, "Нет", area + 11, y + 4, side - 22, MUTED);
          y += 17;
        }
        for (var e : rows.entrySet()) {
          String k = e.getKey();
          long taken = p.taken.getOrDefault(k, 0L);
          boolean breakdown = part == 2 && taken > 0;
          int rowHeight = breakdown ? 33 : 18;
          String stats =
              breakdown
                  ? "Нужно "
                      + c.unit(k, p.need.get(k))
                      + "  •  Учтено "
                      + c.unit(k, taken)
                      + "  •  Ещё "
                      + c.unit(k, e.getValue())
                  : null;
          if (y + rowHeight > start && y < bottom) {
            boolean over = k.equals(hover);
            g.fill(area + 5, y, width - 5, y + rowHeight, over ? B2.active : PAPER);
            g.fill(area + 5, y + rowHeight - 1, width - 5, y + rowHeight, B2.LINE);
            icons.draw(g, k, area + 8, y + 1);
            String n = breakdown ? "" : c.unit(k, e.getValue());
            if (breakdown) {
              int available = side - 25;
              float scale = Math.min(1f, (float) available / Math.max(1, font.width(stats)));
              if (scale >= .78f) {
                g.pose().pushPose();
                g.pose().translate(area + 11, y + 20, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, stats, 0, 0, TEAL, false);
                g.pose().popPose();
              } else {
                String shortText = "Ещё " + e.getValue() + " из " + p.need.get(k);
                label(g, shortText, area + 11, y + 20, available, TEAL);
              }
            }
            float flash = Flow72.ease(flow.changed.getOrDefault(k, 0L), 360);
            if (flash < 1)
              g.fill(
                  area + 5,
                  y,
                  width - 5,
                  y + rowHeight,
                  (round(65 * (1 - flash)) << 24) | (TEAL & 0xffffff));
            int nw = font.width(n);
            label(g, c.name(k), area + 29, y + 5, side - 43 - nw, INK);
            label(
                g,
                n,
                width - 10 - nw,
                y + 5,
                nw + 1,
                part == 5 ? GREEN : p.random.contains(k) ? GOLD : INK);
            hit(
                area + 5,
                max(start, y),
                side - 10,
                min(bottom, y + rowHeight) - max(start, y),
                k,
                breakdown
                    ? stats
                    : part == 5
                        ? "Остаток • " + n
                        : part == -1 ? "Открыть вкладку • изменить количество" : null,
                () -> {
                  if (hasShiftDown()) {
                    minecraft.setScreen(new Locator(this, k));
                    return;
                  }
                  if (key == -1)
                    tabs.stream()
                        .filter(t -> t.root.equals(k))
                        .findFirst()
                        .ifPresent(minecraft::setScreen);
                  else jump74(k);
                },
                () -> toggle(p.node(k)));
          }
          y += rowHeight;
        }
      }
      y += 4;
    }
    g.disableScissor();
    maxScroll = max(0, y + scroll - bottom);
    scroll = min(scroll, maxScroll);
    if (maxScroll > 0) {
      int span = bottom - start,
          bar = max(6, span * span / (span + maxScroll)),
          pos = start + scroll * (span - bar) / maxScroll;
      g.fill(width - 3, pos, width - 1, pos + bar, B2.SKY);
    }
    fitButton(
        g,
        area + 6,
        bottom + 5,
        side - 12,
        "Экспорт PNG",
        true,
        mx,
        my,
        "Сохранить PNG • Shift для настроек",
        () -> {
          if (hasShiftDown()) minecraft.setScreen(new ExportMenu(this));
          else exportImage();
        });
  }

  int costSummary(GuiGraphics g, int y) {
    Set<String> types = new LinkedHashSet<>();
    p.runs.keySet().stream()
        .filter(id -> !p.locked.containsKey(id))
        .forEach(id -> c.costs.getOrDefault(id, List.of()).forEach(co -> types.add(co.type())));
    if (types.isEmpty()) return y;
    var off = Profiles.data.disabledCosts;
    var totals = Costs.total(p, c.costs, off);
    label(g, "Особые затраты", area + 7, y, side - 10, TEAL);
    y += 14;
    for (String type : types) {
      boolean active = !off.contains(type);
      g.fill(area + 5, y, width - 6, y + 14, B2.header);
      label(
          g, (active ? "[+] " : "[−] ") + type, area + 9, y + 3, side - 20, active ? TEAL : MUTED);
      if (y >= listTop() && y + 16 <= listEnd())
        hit(
            area + 5,
            y,
            side - 11,
            14,
            null,
            "ЛКМ • учитывать в итогах",
            () -> {
              if (!off.remove(type)) off.add(type);
              Profiles.save();
              scroll = 0;
            },
            null);
      y += 16;
      for (var row : totals)
        if (row.type().equals(type)) {
          int sx = area + 9;
          if (!row.icon().isEmpty()) {
            icons.draw(g, row.icon(), sx, y);
            sx += 18;
          }
          int tw = font.width(row.display());
          label(g, row.name(), sx, y + 4, width - sx - tw - 10, MUTED);
          label(g, row.display(), width - 6 - tw, y + 4, tw, row.output() ? GREEN : INK);
          if (y >= listTop() && y + 16 <= listEnd())
            hit(area + 4, y, side - 8, 17, null, row.name() + " " + row.display(), null, null);
          y += 18;
        }
    }
    return y + 5;
  }

  void tooltip(GuiGraphics g, int mx, int my) {
    List<Component> text = new ArrayList<>();
    if (hover != null) {
      long n = hint != null && hint.startsWith("Остаток") ? 0L : p.need.getOrDefault(hover, 0L);
      text.add(Component.literal(c.name(hover) + (n > 0 ? " × " + c.unit(hover, n) : "")));
      if (n > 0 && p.taken.getOrDefault(hover, 0L) > 0)
        text.add(
            Component.literal(
                "§aУчтено "
                    + c.unit(hover, p.taken.get(hover))
                    + "  §fОсталось "
                    + c.unit(hover, Progress.missing(p, hover))));
      if (p.stale.contains(hover) && !p.locked.containsKey(p.node(hover)))
        text.add(Component.literal("§cСохранённый рецепт недоступен"));
      if (p.pending.contains(hover)) text.add(Component.literal("§6Выберите рецепт"));
      if (!c.options(hover).isEmpty()) text.add(Component.literal("§6Уточните вариант"));
      String locked = p.locked.get(p.node(hover));
      if (locked != null) text.add(Component.literal("§6Закрыто • " + locked));
      if (n > 0 && locked == null)
        try {
          Plan b = branches.get(hover);
          if (b == null) {
            b = solve(hover, n);
            branches.put(hover, b);
          }
          for (var row : Costs.total(b, c.costs, Profiles.data.disabledCosts))
            text.add(Component.literal("§b" + row.name() + " " + row.display()));
          b.raw.forEach(
              (k, v) -> text.add(Component.literal("§7" + c.name(k) + " × " + c.unit(k, v))));
          if (!b.pending.isEmpty())
            text.add(Component.literal("§6Нужен выбор • " + b.pending.size()));
          if (!b.random.isEmpty()) text.add(Component.literal("§6При успешном выходе"));
          if (!b.cycles.isEmpty()) text.add(Component.literal("§cОшибка: бесконечный цикл"));
        } catch (RuntimeException ignored) {
          text.add(Component.literal("Расчёт недоступен"));
        }
    }
    if (hover != null && StockClient.mode > 0)
      text.add(Component.literal("§bCtrl+L • где хранится"));
    if (hint != null) text.add(Component.literal("§e" + hint));
    if (!text.isEmpty()) {
      int cap = max(3, (height - 30) / 11);
      if (text.size() > cap) {
        int extra = text.size() - cap + 1;
        text.subList(cap - 1, text.size()).clear();
        text.add(Component.literal("§7Ещё позиций • " + extra));
      }
      g.renderComponentTooltip(font, text, mx, my + round(6 * (1 - Flow72.ease(flow.tipAt, 150))));
    }
  }

  void picker(GuiGraphics g, int mx, int my) {
    if (c.options(modal).isEmpty()) {
      stationPicker.draw(this, g, mx, my);
      return;
    }
    hits.clear();
    g.pose().pushPose();
    g.pose().translate(0, 0, 240);
    g.fill(0, 0, width, height, 0xda080c12);
    String k = modal;
    var variants = c.options(k);
    int size = variants.size();
    int per = max(1, (height - 100) / 37);
    page = min(page, max(0, (size - 1) / per));
    int w = min(width - 16, 380), x = (width - w) / 2, y = 15;
    box(g, x, y, w, height - 30, EDGE, PAPER);
    icons.draw(g, k, x + 8, y + 7);
    label(g, "Допустимые варианты • " + c.name(k), x + 29, y + 11, w - 57, TEAL);
    button(g, x + w - 24, y + 6, 18, "×", null, mx, my, () -> modal = null);
    if (size == 0) label(g, "Исходный ресурс • рецептов нет", x + 10, y + 39, w - 18, MUTED);
    for (int i = page * per; i < min(size, (page + 1) * per); i++) {
      int top = y + 30 + (i - page * per) * 37;
      String choice = variants.get(i);
      boolean on = Objects.equals(choice, c.chosen(k));
      boolean over = mx >= x + 6 && mx < x + w - 6 && my >= top && my < top + 34;
      box(g, x + 6, top, w - 12, 34, on ? TEAL : over ? GOLD : EDGE, over ? B2.active : DARK);
      icons.draw(g, choice, x + 12, top + 9);
      label(g, c.name(choice), x + 35, top + 13, w - 46, INK);
      hit(x + 6, top, w - 12, 34, null, null, () -> choose(k, choice), null);
    }
    int by = height - 40;
    if (c.project.active) {
      button(
          g,
          x + 122,
          by,
          min(105, w - 263),
          "Любой",
          "Разрешить все варианты в проекте",
          mx,
          my,
          () -> choose(k, "@any"));
    }
    button(g, x + 7, by, 23, "<", null, mx, my, () -> page = max(0, page - 1));
    label(g, (page + 1) + " / " + max(1, (size + per - 1) / per), x + 37, by + 5, 57, MUTED);
    button(g, x + 96, by, 23, ">", null, mx, my, () -> page++);
    button(
        g,
        x + w - 139,
        by,
        132,
        c.project.active ? "Из профиля" : "Любой подходящий",
        null,
        mx,
        my,
        () -> choose(k, null));
    g.pose().popPose();
  }

  @Override
  public boolean mouseClicked(double x, double y, int b) {
    if (modal == null
        && ((amount.visible && !adding && amount.isMouseOver(x, y)) || query.isMouseOver(x, y)))
      return super.mouseClicked(x, y, b);
    query.setFocused(false);
    flow.press((int) x, (int) y);
    if (b == 0
        && modal == null
        && !adding
        && !pan
        && x >= LEFT
        && x < area
        && y >= TOP
        && y < height - BOTTOM
        && !(x < LEFT + 165 && y >= height - BOTTOM - 24)) {
      amount.setFocused(false);
      if (edit.press(x, y, hasShiftDown(), hasControlDown())) return true;
    }
    if (Options.on("menu")
        && modal == null
        && !adding
        && x >= LEFT
        && y >= TOP
        && y < height - BOTTOM
        && !(x < LEFT + 165 && y >= height - BOTTOM - 24)) {
      var target0 = at(x, y);
      String item = target0 == null ? null : target0.key();
      if (item == null && b == 1 && x < area)
        for (var a : cards.values()) {
          double xx = (x - dx) / zoom - a.x, yy = (y - dy) / zoom - a.y;
          if (xx >= 0 && xx < a.w && yy >= 0 && yy < a.h) {
            item = a.key;
            break;
          }
        }
      if (item != null && b == 1) {
        minecraft.setScreen(new NodeMenu(this, this, item, (int) x, (int) y));
        return true;
      }
      if (item != null && b == 0 && x < area && !pan && !hasShiftDown()) {
        selected = item.equals(selected) ? null : item;
        return true;
      }
    }
    if (modal == null
        && !adding
        && x >= LEFT
        && x < area
        && y >= TOP
        && y < height - BOTTOM
        && !(x < LEFT + 165 && y >= height - BOTTOM - 24)) {
      if (b == 2 || b == 0 && pan) {
        dragging = true;
        return true;
      }
    }
    amount.setFocused(false);
    setFocused(null);
    Hit target = at(x, y);
    if (target != null) {
      Runnable action = b == 0 ? target.left : b == 1 ? target.right : null;
      if (action != null) action.run();
      return true;
    }
    if (!adding && modal == null && x < area && y >= TOP && y < height - BOTTOM && b == 0)
      dragging = true;
    return true;
  }

  @Override
  public boolean mouseDragged(double x, double y, int b, double rx, double ry) {
    if (edit.box || moving != null) {
      edit.move(x, y);
      return true;
    }
    if (dragging) {
      dx += rx;
      dy += ry;
      return true;
    }
    return super.mouseDragged(x, y, b, rx, ry);
  }

  @Override
  public boolean mouseReleased(double x, double y, int b) {
    if (edit.box) {
      edit.box = false;
      return true;
    }
    if (moving != null) {
      if (moved) edit.drop();
      edit.drag.clear();
      String id = moving;
      moving = null;
      if (!moved && edit.group.isEmpty()) {
        if (p.steps.containsKey(id)) toggle(id);
        else select(cards.get(id).key);
      }
      return true;
    }
    dragging = false;
    return super.mouseReleased(x, y, b);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double horizontal, double delta) {
    if (adding) {
      navPage = max(0, navPage - (int) signum(delta));
      return true;
    }
    if (modal != null) {
      page = max(0, page - (int) signum(delta));
      return true;
    }
    if (x >= area) {
      scroll = max(0, min(maxScroll, scroll - (int) (delta * 23)));
      return true;
    }
    zoomAt(x, y, delta);
    return true;
  }

  void zoomAt(double x, double y, double delta) {
    double before = zoom;
    zoom = max(.10, min(3, zoom * pow(1 + Options.get("wheel") / 100., delta)));
    dx = x - (x - dx) * zoom / before;
    dy = y - (y - dy) * zoom / before;
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 256
        && modal == null
        && !adding
        && (edit.box || !edit.group.isEmpty() || moving != null)) {
      edit.box = false;
      edit.group.clear();
      edit.drag.clear();
      moving = null;
      layout();
      return true;
    }
    if (key == 256 && modal == null && !adding && query.isFocused()) {
      query.setValue("");
      setFocused(null);
      return true;
    }
    if (modal == null && !adding && (hasControlDown() || (mods & 2) != 0)) {
      if (key == 76 && hover != null) {
        minecraft.setScreen(new Locator(this, hover));
        return true;
      }
      if (key == 72) {
        minecraft.setScreen(new StockMenu(this));
        return true;
      }
      if (key == 69) {
        minecraft.setScreen(new ExportMenu(this));
        return true;
      }
      if (key == 80) {
        overview();
        return true;
      }
      if (key == 83) {
        quickSave();
        return true;
      }
      if (key == 79) {
        manage();
        return true;
      }
      if (key == 70) {
        setFocused(query);
        query.setFocused(true);
        query.setHighlightPos(0);
        return true;
      }
      if (key == 84) {
        startAdd();
        return true;
      }
      if (key == 258) {
        minecraft.setScreen(
            tabs.get(Math.floorMod(tabs.indexOf(this) + (hasShiftDown() ? -1 : 1), tabs.size())));
        return true;
      }
      if (key == 87) {
        if (combined) minecraft.setScreen(tabs.getFirst());
        else closeTab(this);
        return true;
      }
      if ((key == 90 || key == 89) && moving == null && !edit.box) {
        shift(key == 90);
        return true;
      }
    }
    if (query.isFocused() && key == 257) {
      if (!adding) find(!hasShiftDown());
      else if (!matches.isEmpty()) {
        var item = matches.get(0);
        endAdd();
        openTab(c.item(item));
      }
      return true;
    }
    if (key == 256) {
      onClose();
      return true;
    }
    if (key == 257 && amount.isFocused()) {
      amount.setFocused(false);
      setFocused(null);
      return true;
    }
    if (query.isFocused() && key != 258) {
      query.keyPressed(key, scan, mods);
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  boolean moved, exporting, fullImage;
  int density = 4, background = 0;

  void grid(GuiGraphics g, int l, int t, int w, int h, double px, double py, double z) {
    double unit = Options.get("snap") * z;
    while (unit < 12) unit *= 2;
    int pitch = (int) round(unit);
    if (!Options.on("mesh")) return;
    int mesh = Palette71.mix(DARK, EDGE, Options.get("mesh"));
    if (NetworkFrame.grid(g, l, t, w, h, px, py, pitch, mesh)) return;
    for (int x = l + Math.floorMod((int) px - l, pitch); x < w; x += pitch)
      g.fill(x, t, x + 1, h, mesh);
    for (int y = t + Math.floorMod((int) py - t, pitch); y < h; y += pitch)
      g.fill(l, y, w, y + 1, mesh);
  }

  void exportTable() {
    try {
      notice = GraphExport.csv(this);
    } catch (Exception e) {
      Client.LOG.warn("CraftGraph CSV", e);
      notice = "Ошибка записи CSV";
    }
  }

  void exportImage() {
    exporting = true;
  }

  void exportNow(GuiGraphics g) {
    var open = new HashSet<>(expanded);
    try {
      if (fullImage) {
        expanded.addAll(p.steps.keySet());
        layout();
      }
      notice = GraphExport.png(this, g);
    } catch (Exception e) {
      Client.LOG.warn("CraftGraph PNG", e);
      notice = "Ошибка записи PNG";
    } finally {
      if (fullImage) {
        expanded.clear();
        expanded.addAll(open);
        layout();
      }
    }
  }

  void exportCanvas(GuiGraphics g) {
    canvasExport = true;
    try {
      for (var l : routes.keySet()) line(g, l);
      for (Card a : cards.values()) card(g, a);
    } finally {
      canvasExport = false;
    }
  }

  int[] bounds() {
    int l = Integer.MAX_VALUE, r = Integer.MIN_VALUE, t = l, b = r;
    for (Card a : cards.values()) {
      l = min(l, a.x);
      r = max(r, a.x + a.w);
      t = min(t, a.y - (goalLabels.containsKey(a.id) ? 30 : 0));
      b = max(b, a.y + a.h);
    }
    for (Route a : routes.values()) {
      int s = edit.dir % 2 == 0 ? 1 : -1;
      int low = min(s * a.first, s * a.last), high = max(s * a.first, s * a.last);
      if (edit.dir < 2) {
        t = min(t, a.laneY);
        b = max(b, a.laneY);
        l = min(l, low);
        r = max(r, high);
      } else {
        l = min(l, a.laneY);
        r = max(r, a.laneY);
        t = min(t, low);
        b = max(b, high);
      }
    }
    return new int[] {l - 14, t - 14, r - l + 30, b - t + 30};
  }
}
