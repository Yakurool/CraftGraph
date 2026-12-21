package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class HudEdit extends Screen {
  final StockMenu parent;
  int x, y, w, dx, dy;
  boolean drag;

  HudEdit(StockMenu p) {
    super(Component.literal("Настройка HUD"));
    parent = p;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    Profiles.save();
    Tracker.update(true);
    minecraft.setScreen(parent);
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    var d = Profiles.data;
    Tracker.draw(g, true);
    w = Math.min(350, width - 6);
    x = (width - w) / 2;
    y = Tracker.by + Tracker.bh > height - 76 && Tracker.by > height / 2 ? 4 : height - 69;
    B2.plate(g, x, y, w, 65, 4, B2.LINE, DARK);
    String msg =
        Tracker.target == null
            ? "Закрепите цель для предпросмотра"
            : "Перетащите панель • ЛКМ +   ПКМ −";
    g.drawString(font, msg, x + 9, y + 8, TEAL);
    String[] labels = {
      "Размер " + d.scale + " %",
      "Фон " + d.opacity + " %",
      d.hideDone ? "Скрывать готовые" : "Показывать все",
      "По умолчанию",
      "Готово"
    };
    for (int i = 0; i < 5; i++) {
      int n = i < 3 ? (w - 12) / 3 : (w - 12) / 2,
          xx = x + 6 + (i < 3 ? i : i - 3) * n,
          yy = y + (i < 3 ? 21 : 42);
      B2.title(g, xx, yy, n - 2, 18, i == 4 || mx >= xx && mx < xx + n && my >= yy && my < yy + 18);
      var label = font.plainSubstrByWidth(labels[i], n - 5);
      g.drawString(font, label, xx + (n - font.width(label)) / 2, yy + 5, INK);
    }
  }

  public boolean mouseClicked(double a, double b, int button) {
    var d = Profiles.data;
    if (a >= x + 6 && a < x + w - 6 && b >= y && b < y + 65) {
      int sign = button == 1 ? -1 : 1;
      if (b >= y + 42) {
        if (a >= x + w / 2) {
          onClose();
          return true;
        }
        d.scale = 100;
        d.opacity = 92;
        d.hideDone = false;
        d.x = d.y = -1;
        d.corner = 1;
      } else if (b >= y + 21) {
        switch ((int) (a - x - 6) / ((w - 12) / 3)) {
          case 0 -> d.scale = Math.clamp(d.scale + sign * 10, 60, 150);
          case 1 -> d.opacity = Math.clamp(d.opacity + sign * 10, 30, 100);
          default -> d.hideDone = !d.hideDone;
        }
      }
      Tracker.update(true);
      return true;
    }
    if (Tracker.target != null
        && a >= Tracker.bx
        && a < Tracker.bx + Tracker.bw
        && b >= Tracker.by
        && b < Tracker.by + Tracker.bh) {
      drag = true;
      dx = (int) a - Tracker.bx;
      dy = (int) b - Tracker.by;
    }
    return true;
  }

  public boolean mouseDragged(double a, double b, int btn, double da, double db) {
    if (!drag) return false;
    var d = Profiles.data;
    d.x = Math.clamp((int) ((a - dx) * 10000 / Math.max(1, width - Tracker.bw)), 0, 10000);
    d.y = Math.clamp((int) ((b - dy) * 10000 / Math.max(1, height - Tracker.bh)), 0, 10000);
    return true;
  }

  public boolean mouseReleased(double a, double b, int btn) {
    drag = false;
    return true;
  }
}
