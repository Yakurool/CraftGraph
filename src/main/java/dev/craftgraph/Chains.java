package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;

final class Chains {
  static void draw(TreeScreen t, GuiGraphics g, Card a, String why) {
    int x = a.x(), y = a.y(), w = a.w(), h = a.h(), cx = x + w / 2, cy = y + 16 + (h - 16) / 2;
    g.fill(x + 1, y + 16, x + w - 1, y + h - 1, 0xff121922);
    for (int dir : new int[] {-1, 1}) {
      var pose = g.pose();
      pose.pushPose();
      pose.translate(cx, cy, 1);
      pose.mulPose(Axis.ZP.rotation((float) Math.atan2(dir * (h - 27), w - 14)));
      int len = (int) Math.hypot(w - 14, h - 27) / 2;
      for (int i = -len + 5; i <= len - 5; i += 10) {
        t.box(g, i - 6, -3, 13, 7, 0xff343b48, 0xff8795a7);
        g.fill(i - 4, -1, i + 5, 2, DARK);
        g.fill(i - 5, -3, i + 5, -2, 0xffced4dd);
        t.box(g, i + 2, -1, 8, 3, 0xff3d4858, 0xffccd1d9);
      }
      pose.popPose();
    }
    var pose = g.pose();
    pose.pushPose();
    pose.translate(cx, cy, 5);
    t.box(g, -9, -16, 18, 18, 0xff0a0e14, 0xffc7cfda);
    g.fill(-5, -12, 5, 0, DARK);
    t.box(g, -13, -5, 26, 19, 0xff392a1b, 0xffdda341);
    g.fill(-12, -4, 12, 0, GOLD);
    g.fill(-3, 1, 3, 6, 0xff38281b);
    g.fill(-1, 5, 1, 10, 0xff38281b);
    pose.popPose();
    t.worldHit(
        x,
        y,
        w,
        h,
        a.key(),
        "ЛКМ • посмотреть варианты",
        () -> t.select(a.key()),
        () -> t.toggle(a.id()));
    if (!a.id().startsWith("raw/")) {
      t.label(g, t.expanded.contains(a.id()) ? "−" : "+", x + w - 13, y + 4, 11, TEAL);
      t.worldHit(x, y, w, 16, null, why, () -> t.toggle(a.id()), () -> t.toggle(a.id()));
    }
  }
}
