package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;

final class Flow72 {
  final TreeScreen t;
  final Map<String, Card> previous = new HashMap<>(), tween = new HashMap<>();
  final Set<String> ready = new HashSet<>(), locked = new HashSet<>();
  Map<String, Long> need = Map.of();
  final Map<String, Long> changed = new HashMap<>(),
      ticks = new HashMap<>(),
      locks = new HashMap<>();
  String anchor, tip;
  Edit72.Camera camera;
  long began, pressed, tipAt, tabAt;
  int pressX, pressY;
  float fraction = 1;

  Flow72(TreeScreen t) {
    this.t = t;
  }

  static float ease(long start, int ms) {
    long now = Options.clock();
    if (ms <= 0 || start == 0 || now == 0 || start > now || !Options.on("motion")) return 1;
    float f = Math.clamp((now - start) / (float) ms, 0f, 1f);
    return f * f * (3 - 2 * f);
  }

  void observe() {
    if (!previous.isEmpty()
        && previous.values().stream()
            .anyMatch(a -> !a.id().startsWith("raw/") && !t.p.steps.containsKey(a.id())))
      previous.clear();
    tween.clear();
    fraction = 1;
    long now = Options.clock();
    if (!need.isEmpty()) {
      for (var entry : t.p.need.entrySet())
        if (!Objects.equals(entry.getValue(), need.get(entry.getKey())))
          changed.put(entry.getKey(), now);
      for (String id : t.p.locked.keySet()) if (!locked.contains(id)) locks.put(id, now);
      for (String id : locked)
        if (!t.p.locked.containsKey(id))
          locks.put(id.startsWith("raw/") ? t.p.node(id.substring(4)) : id, now);
    }
    need = t.p.need;
    locked.clear();
    locked.addAll(t.p.locked.keySet());
    for (String k : need.keySet()) {
      if (Progress.done(t.p, k)) {
        if (ready.add(k)) ticks.put(k, now);
      } else ready.remove(k);
    }
    ready.retainAll(need.keySet());
    ticks.keySet().retainAll(ready);
    changed.keySet().retainAll(need.keySet());
    locks.entrySet().removeIf(e -> ease(e.getValue(), 360) >= 1);
  }

  void begin(String id) {
    previous.clear();
    tween.clear();
    anchor = id;
    camera = t.edit.camera();
    if (Options.clock() != 0 && Options.get("slide") > 0 && Options.on("motion"))
      previous.putAll(t.cards);
  }

  void finishLayout() {
    began = Options.clock();
  }

  void press(int x, int y) {
    pressX = x;
    pressY = y;
    pressed = Options.clock();
  }

  void frame() {
    fraction = previous.isEmpty() ? 1 : ease(began, Options.get("slide"));
    tween.clear();
    if (fraction >= 1
        || t.moving != null
        || max(previous.size(), t.cards.size()) > Options.get("transitionLimit")) {
      previous.clear();
      fraction = 1;
      return;
    }
    Card root = t.cards.get(anchor);
    for (Card c : t.cards.values()) {
      Card a = previous.get(c.id());
      if (a == null && root != null) a = origin(root);
      if (a != null) tween.put(c.id(), mix(a, c, fraction));
    }
  }

  Card origin(Card root) {
    int dir = t.edit.dir;
    var p = Layout72.origin(root.x(), root.y(), root.w(), root.h(), dir);
    return new Card(root.id(), root.key(), p.x(), p.y(), 0, 0);
  }

  void transform(GuiGraphics g) {
    double f = fraction;
    double x = f == 1 ? t.dx : camera.x() * (1 - f) + t.dx * f;
    double y = f == 1 ? t.dy : camera.y() * (1 - f) + t.dy * f;
    float z = (float) (f == 1 ? t.zoom : camera.z() * (1 - f) + t.zoom * f);
    g.pose().translate(x, y, 0);
    g.pose().scale(z, z, 1);
  }

  Card mix(Card a, Card c, float f) {
    return Edit72.at(
        c,
        Layout72.mix(a.x(), a.w(), c.x(), c.w(), f),
        Layout72.mix(a.y(), a.h(), c.y(), c.h(), f));
  }

  Card card(Card c) {
    return tween.getOrDefault(c.id(), c);
  }

  boolean visible(Card c) {
    return c.x() * t.zoom + t.dx < t.area
        && (c.x() + c.w() + 6) * t.zoom + t.dx > LEFT
        && (c.y() - 30) * t.zoom + t.dy < t.height - BOTTOM
        && (c.y() + c.h() + 5) * t.zoom + t.dy > TOP;
  }

  // Scale centre distances and dimensions uniformly. Transient slots must not receive clicks.
  void scaled(GuiGraphics g, Card a, float z) {
    if (z < .055f) return;
    int cx = a.x() + a.w() / 2, cy = a.y() + a.h() / 2, first = t.hits.size();
    g.pose().pushPose();
    g.pose().translate(cx, cy, 0);
    g.pose().scale(z, z, 1);
    g.pose().translate(-cx, -cy, 0);
    if (t.zoom * 100 < Options.get("lod")) compact(g, a);
    else t.card(g, a);
    g.pose().popPose();
    t.hits.subList(first, t.hits.size()).clear();
  }

  void depart(GuiGraphics g) {
    if (fraction >= 1) return;
    Card root = t.cards.get(anchor);
    if (root == null) return;
    for (Card old : previous.values())
      if (!t.cards.containsKey(old.id())) {
        Card a = mix(origin(root), old, 1 - fraction);
        if (visible(a)) scaled(g, a, 1 - fraction);
      }
  }

  static void pin(GuiGraphics g, int x, int y, int col) {
    g.fill(x + 1, y, x + 8, y + 2, col);
    g.fill(x + 2, y + 2, x + 7, y + 6, col);
    g.fill(x, y + 5, x + 9, y + 7, col);
    g.fill(x + 4, y + 7, x + 5, y + 11, col);
  }

  void compact(GuiGraphics g, Card c) {
    int x = c.x() + c.w() / 2, y = c.y() + c.h() / 2;
    int edge =
        t.focus.contains(c.id())
            ? 0xffffffff
            : t.red.contains(c.id())
                ? Options.rgb("up")
                : t.green.contains(c.id()) ? Options.rgb("down") : EDGE;
    if (t.loop.contains(c.id()) && t.cycle >= 0) edge = RED;
    boolean lock = t.p.locked.containsKey(c.id());
    g.pose().pushPose();
    g.pose().translate(x, y, 0);
    float z = Layout72.iconScale(c.w(), c.h(), t.zoom);
    g.pose().scale(z, z, 1);
    B2.plate(g, -17, -12, 34, 24, 2, edge, PAPER);
    if (lock) {
      g.renderOutline(-5, -8, 10, 10, GOLD);
      g.fill(-8, -3, 8, 7, GOLD);
    } else {
      t.icons.draw(g, c.key(), -14, -9);
      String count = "×" + t.c.unit(c.key(), t.p.need.getOrDefault(c.key(), 1L));
      int width = t.font72().width(count);
      float scale = min(.97f, 25f / max(1, width));
      g.pose().translate(16, 3, 200);
      g.pose().scale(scale, scale, 1);
      g.fill(-width - 1, -1, 0, 9, 0xc0152947);
      g.drawString(t.font72(), count, -width, 0, 0xffffffff, true);
    }
    g.pose().popPose();
    int w = round(17 * z), h = round(12 * z);
    t.worldHit(
        x - w,
        y - h,
        w * 2,
        h * 2,
        c.key(),
        lock ? t.p.locked.get(c.id()) : null,
        () -> t.select(c.key()),
        () -> t.toggle(c.id()));
  }

  void draw(GuiGraphics g, Card a) {
    Card c = card(a);
    if (!visible(c)) return;
    if (fraction < 1 && !previous.containsKey(c.id())) {
      scaled(g, c, fraction);
      return;
    }
    if (t.zoom * 100 < Options.get("lod")) compact(g, c);
    else t.card(g, c);
    int x = c.x(), y = c.y(), w = c.w(), h = c.h();
    boolean small = t.zoom * 100 < Options.get("lod");
    if (small) {
      float z = Layout72.iconScale(w, h, t.zoom);
      x += w / 2 - round(17 * z);
      y += h / 2 - round(12 * z);
      w = 2 * round(17 * z);
      h = 2 * round(12 * z);
    }
    if (t.edit.group.contains(a.id())) {
      int pad = small ? 2 : max(2, (int) ceil(1.6 / t.zoom));
      for (int i = 1; i <= pad; i++) g.renderOutline(x - i, y - i, w + i * 2, h + i * 2, TEAL);
      g.fill(x - 3, y - 3, x + 4, y + 4, TEAL);
      g.fill(x + w - 4, y + h - 4, x + w + 3, y + h + 3, TEAL);
    }
    if (t.edit.pins.containsKey(c.id())) {
      if (small) {
        g.pose().pushPose();
        g.pose().translate(x + w - 16, y, 230);
        g.pose().scale(1.5f, 1.5f, 1);
        pin(g, 0, 0, GOLD);
        g.pose().popPose();
      } else pin(g, x + w - 28, y + 2, GOLD);
    }
    float f = ease(changed.getOrDefault(c.key(), 0L), 360);
    if (f < 1) g.fill(x + 2, y + h - 3, x + 2 + round((w - 4) * (1 - f)), y + h - 1, TEAL);
    float lock = ease(locks.getOrDefault(c.id(), 0L), 320);
    if (lock < 1) {
      g.pose().pushPose();
      g.pose().translate(0, 0, 230);
      g.fill(x, y, x + w, y + round(h * (1 - lock)), 0xb0000000 | (DARK & 0xffffff));
      if (!locked.contains(c.id())) {
        int cx = x + w / 2, cy = y + round((h / 2f) * (1 - lock));
        g.renderOutline(cx - 5, cy - 7, 10, 9, GOLD);
        g.fill(cx - 7, cy - 1, cx + 7, cy + 7, GOLD);
      }
      g.pose().popPose();
    }
  }

  void overlay(GuiGraphics g, int mx, int my) {
    if (t.edit.box) {
      int x = (int) min(t.edit.startX, t.edit.endX), y = (int) min(t.edit.startY, t.edit.endY);
      int w = (int) abs(t.edit.endX - t.edit.startX), h = (int) abs(t.edit.endY - t.edit.startY);
      g.fill(x, y, x + w, y + h, 0x35000000 | (TEAL & 0xffffff));
      g.renderOutline(x, y, w, h, TEAL);
    }
    float f = ease(pressed, 170);
    if (f < 1 && t.modal == null) {
      int r = 3 + round(6 * f);
      g.renderOutline(
          pressX - r, pressY - r, r * 2, r * 2, ((int) (180 * (1 - f)) << 24) | (TEAL & 0xffffff));
    }
    String key = t.hover != null ? t.hover : t.hint;
    if (!Objects.equals(tip, key)) {
      tip = key;
      tipAt = Options.clock();
    }
  }
}
