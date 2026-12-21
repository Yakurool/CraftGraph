package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid = "craftgraph", value = Dist.CLIENT)
public final class Locator extends Screen {
  static BlockPos marker;
  static int until;
  final TreeScreen tree;
  final String key;
  int scroll, max;
  final Map<Integer, BlockPos> targets = new HashMap<>();
  int x, y, w, h;

  Locator(TreeScreen tree, String key) {
    super(Component.literal("Где хранится"));
    this.tree = tree;
    this.key = key;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    minecraft.setScreen(tree);
  }

  static void clear() {
    marker = null;
  }

  static boolean visible() {
    if (marker == null || !StockClient.valid() || StockClient.ticks > until) return false;
    return StockClient.sources.stream().anyMatch(a -> a.active() && marker.equals(a.location()));
  }

  static void mark(BlockPos pos) {
    marker = pos;
    until = StockClient.ticks + 300;
    Minecraft.getInstance().setScreen(null);
  }

  @SubscribeEvent
  public static void outline(RenderLevelStageEvent e) {
    if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !visible()) return;
    var pos = e.getCamera().getPosition();
    var buffer = Minecraft.getInstance().renderBuffers().bufferSource();
    LevelRenderer.renderLineBox(
        e.getPoseStack(),
        buffer.getBuffer(RenderType.lines()),
        new AABB(marker).inflate(.012).move(-pos.x, -pos.y, -pos.z),
        .14f,
        1f,
        .78f,
        1f);
    buffer.endBatch(RenderType.lines());
  }

  @SubscribeEvent
  public static void guide(RenderGuiEvent.Post e) {
    if (!visible() || StockClient.mc.screen != null || StockClient.mc.options.hideGui) return;
    var mc = StockClient.mc;
    var g = e.getGuiGraphics();
    String t =
        marker.toShortString()
            + "   •   "
            + distance(marker)
            + "   •   "
            + ((until - StockClient.ticks + 19) / 20)
            + " с";
    int xx = (g.guiWidth() - mc.font.width(t)) / 2;
    B2.plate(g, xx - 7, g.guiHeight() - 74, mc.font.width(t) + 14, 18, 3, TEAL, DARK);
    g.drawString(mc.font, t, xx, g.guiHeight() - 69, TEAL);
  }

  static String distance(BlockPos pos) {
    return String.format(
        Locale.forLanguageTag("ru"),
        "%.1f м",
        StockClient.mc.player.position().distanceTo(pos.getCenter()));
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    var c = tree.c;
    x = (width - (w = Math.min(388, width - 10))) / 2;
    y = (height - (h = Math.min(292, height - 10))) / 2;
    tree.grid(g, 0, 0, width, height, 0, 0, 1.3);
    B2.plate(g, x, y, w, h, 5, B2.LINE, 0xff121e35);
    B2.title(g, x + 3, y + 3, w - 6, 21, true);
    g.drawString(font, "Где хранится", x + 10, y + 10, INK);
    g.drawString(font, "×", x + w - 18, y + 10, INK);
    tree.icons.draw(g, key, x + 10, y + 32);
    g.drawString(font, font.plainSubstrByWidth(c.name(key), w - 46), x + 34, y + 37, INK);
    List<Map<String, Long>> bins = new ArrayList<>();
    bins.add(new HashMap<>());
    var keys = new HashSet<>(c.options(key));
    keys.add(key);
    if (Profiles.data.inventory)
      for (var it : minecraft.player.getInventory().items)
        if (!it.isEmpty()) bins.getFirst().merge(c.item(it), (long) it.getCount(), Ledger::plus);
    if (StockClient.valid()) {
      for (var source : StockClient.sources) bins.add(new HashMap<>());
      for (var e : StockClient.contents)
        bins.get(e.index() + 1).merge(e.key(c), e.count(), Ledger::plus);
    }
    var found = Ledger.locate(bins, keys);
    var order = Tracker.plans.getOrDefault(tree, tree.p);
    var allocation = Ledger.distribute(bins, keys, java.util.Map.of(), order.spent);
    long total = 0;
    for (long n : found.values()) total = Ledger.plus(total, n);
    g.drawString(
        font,
        "Всего  " + c.unit(key, total) + "    •    Источников  " + found.size(),
        x + 11,
        y + 57,
        TEAL);
    targets.clear();
    int row = 0, cap = (h - 99) / 23;
    max = Math.max(0, found.size() - cap);
    scroll = Math.min(scroll, max);
    if (found.isEmpty()) g.drawString(font, "В доступных запасах нет", x + 12, y + 87, MUTED);
    for (var entry : found.entrySet()) {
      if (row++ < scroll || row - scroll > cap) continue;
      int index = entry.getKey() - 1;
      var source = index < 0 ? null : StockClient.sources.get(index);
      var pos = source == null ? null : source.location();
      int yy = y + 76 + (row - scroll - 1) * 23;
      if (pos != null) targets.put(yy, pos);
      boolean over = mx >= x + 7 && mx < x + w - 7 && my >= yy && my < yy + 21 && pos != null;
      g.fill(x + 7, yy, x + w - 7, yy + 21, over ? 0xff285976 : 0xff1a2a46);
      String name = source == null ? "Инвентарь" : source.name();
      String n = c.unit(key, entry.getValue());
      long used = allocation.getOrDefault(entry.getKey(), 0L);
      if (used > 0) n = used + "/" + n;
      g.drawString(font, font.plainSubstrByWidth(name, w - 245), x + 13, yy + 7, INK);
      if (pos != null)
        g.drawString(
            font,
            font.plainSubstrByWidth(
                pos.toShortString() + " • " + distance(pos), Math.max(1, 214 - font.width(n))),
            x + w - 235,
            yy + 7,
            over ? TEAL : MUTED);
      g.drawString(font, n, x + w - 13 - font.width(n), yy + 7, GREEN);
    }
    g.drawString(
        font,
        StockClient.partial
            ? "Передана только часть запасов"
            : "По плану / всего   •   ЛКМ для подсветки на 15 с",
        x + 11,
        y + h - 17,
        StockClient.partial ? GOLD : MUTED);
  }

  public boolean mouseScrolled(double a, double b, double dx, double dy) {
    scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, max);
    return true;
  }

  public boolean mouseClicked(double a, double b, int button) {
    if (a > x + w - 26 && b < y + 25) {
      onClose();
      return true;
    }
    if (a > x + 7 && a < x + w - 7)
      for (var t : targets.entrySet())
        if (b >= t.getKey() && b < t.getKey() + 21) {
          mark(t.getValue());
          return true;
        }
    return true;
  }
}
