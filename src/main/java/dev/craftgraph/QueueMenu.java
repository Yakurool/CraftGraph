package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class QueueMenu extends Screen {
  final StockMenu parent;
  int x, y, w;

  QueueMenu(StockMenu p) {
    super(Component.literal("Цели на HUD"));
    parent = p;
    Tracker.updatePinnedRows();
  }

  public void onClose() {
    minecraft.setScreen(parent);
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    w = Math.min(396, width - 10);
    x = (width - w) / 2;
    y = Math.max(2, (height - 210) / 2);
    g.fill(0, 0, width, height, 0x99081426);
    B2.plate(g, x, y, w, 208, 5, B2.LINE, DARK);
    B2.title(g, x + 3, y + 3, w - 6, 21, true);
    g.drawString(font, "Цели на HUD", x + 11, y + 10, INK);
    g.drawString(font, "×", x + w - 19, y + 10, INK);
    g.drawString(font, "Каждое дерево учитывает запасы отдельно", x + 11, y + 34, TEAL);
    for (int i = 0; i < 4; i++) {
      var t = i < Tracker.pins.size() ? Tracker.pins.get(i) : null;
      int yy = y + 51 + 31 * i;
      boolean over = mx > x + 6 && mx < x + w - 6 && my >= yy && my < yy + 26;
      g.fill(x + 7, yy, x + w - 7, yy + 26, over && t != null ? B2.active : PAPER);
      g.drawString(font, "" + (i + 1), x + 14, yy + 9, MUTED);
      if (t == null) {
        g.drawString(font, "Свободно", x + 38, yy + 9, MUTED);
        continue;
      }
      t.icons.draw(g, t.root, x + 32, yy + 5);
      var v = Tracker.views.get(t);
      g.drawString(font, font.plainSubstrByWidth(Tracker.title(t), w - 147), x + 54, yy + 9, INK);
      g.drawString(font, v == null ? "?" : v.percent() + " %", x + w - 89, yy + 9, TEAL);
      g.drawString(font, "×", x + w - 26, yy + 9, RED);
    }
    g.drawString(font, "ЛКМ • в начало списка     × • убрать цель", x + 11, y + 187, MUTED);
  }

  public boolean mouseClicked(double a, double b, int button) {
    if (a >= x + w - 30 && b <= y + 25) {
      onClose();
      return true;
    }
    if (a >= x + 7 && a < x + w - 7 && b >= y + 51) {
      int i = (int) (b - y - 51) / 31;
      if (i < Tracker.pins.size()) {
        var t = Tracker.pins.get(i);
        if (a >= x + w - 39) Tracker.remove(t);
        else Tracker.promote(t);
      }
    }
    return true;
  }
}
