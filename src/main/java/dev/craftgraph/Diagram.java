package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Immutable after construction. All slot references are indices, so a variant change cannot replace
 * a live slot with the ingredient initially displayed by the viewer.
 */
final class Diagram {
  record Point(int x, int y) {}

  record Stage(String type, int first, int end) {}

  private record Machine(String key, String model, String title) {}

  private interface Paint {
    void run(TreeScreen t, GuiGraphics g, Card a, Recipe r, int x, int y);
  }

  private final List<Paint> paint = new ArrayList<>();
  final int width, height;
  final String kind;

  private Diagram(int width, int body, String kind, String title) {
    this.width = max(158, width);
    height = body + 56;
    this.kind = kind;
    paint.add(
        (t, g, a, r, x, y) -> {
          g.fill(x + 5, y - 2, x + a.w() - 5, y + body + 1, DARK);
          t.label(g, title, x + 6, y - 13, a.w() - 10, TEAL);
          t.worldHit(x + 3, y - 15, a.w() - 6, 12, null, title, null, null);
        });
  }

  void draw(TreeScreen t, GuiGraphics g, Card a, Recipe r) {
    for (var op : paint) op.run(t, g, a, r, a.x(), a.y() + 32);
  }

  private void label(int u, int v, int w, String text, java.util.function.IntSupplier color) {
    paint.add(
        (t, g, a, r, x, y) -> {
          g.pose().pushPose();
          g.pose().translate(x + u, y + v, 1);
          float scale =
              min(
                  .8f,
                  w
                      / (float)
                          max(1, net.minecraft.client.Minecraft.getInstance().font.width(text)));
          g.pose().scale(scale, scale, 1);
          t.label(g, text, 0, 0, 999, color.getAsInt());
          g.pose().popPose();
        });
  }

  private void arrow(int u, int v, int len) {
    if (len < 6) return;
    paint.add(
        (t, g, a, r, x, y) -> {
          x += u;
          y += v;
          B2.flow(g, x, y, len);
          for (int i = 0; i < 5; i++) g.fill(x + len - i - 1, y - i, x + len - i, y + i + 2, TEAL);
        });
  }

  private void input(int i, int u, int v, String desc, int loops) {
    paint.add(
        (t, g, a, r, x, y) -> {
          x += u;
          y += v;
          if (i < 0) {
            t.slot(g, x, y);
            return;
          }
          var in = r.inputs().get(i);
          String tip = desc + (in.tool() ? " • инструмент или катализатор" : "");
          if (loops > 1 && !in.tool()) tip += " • за все проходы " + t.c.unit(in.key(), in.count());
          var original = t.c.originals.getOrDefault(r.id(), r).inputs().get(i);
          String option =
              !original.key().equals(in.key()) && !t.c.options(original.key()).isEmpty()
                  ? original.key()
                  : null;
          t.stack(g, a, x, y, in.key(), in.tool() ? in.count() : in.count() / loops, tip, option);
          if (in.tool()) g.fill(x + 1, y + 17, x + 18, y + 19, TEAL);
        });
  }

  private void output(int i, int u, int v) {
    paint.add(
        (t, g, a, r, x, y) -> {
          x += u;
          y += v;
          var o = r.outputs().get(i);
          String tip =
              o.chance() < 0
                  ? "Предмет крафтится с шансом, точный шанс неизвестен"
                  : o.chance() < 1
                      ? "Шанс " + t.chance(o.chance()) + " • число попыток не гарантировано"
                      : "Выход";
          t.stack(g, a, x, y, o.key(), o.count(), tip, null);
          g.renderOutline(x, y, 19, 19, o.key().equals(t.hover) ? 0xffffffff : TEAL);
          if (o.chance() < 1) {
            String chance = t.chance(o.chance());
            g.pose().pushPose();
            g.pose().translate(x + 21, y + 6, 1);
            float s =
                min(.78f, 35f / net.minecraft.client.Minecraft.getInstance().font.width(chance));
            g.pose().scale(s, s, 1);
            t.label(g, chance, 0, 0, 120, GOLD);
            g.pose().popPose();
          }
        });
  }

  private static String icon(Catalog c, String id) {
    var s = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    return s == null ? "" : c.item(s.getDefaultInstance());
  }

  private static Machine machine(Catalog c, Recipe r, String type) {
    return switch (type) {
      case "tfmg:winding" -> new Machine(icon(c, "tfmg:winding_machine"), "", "Намотка");
      case "create:deploying", "create:deployer_application" ->
          new Machine(icon(c, "create:deployer"), "Deployer", "Механическая рука");
      case "create:pressing" -> new Machine(icon(c, "create:mechanical_press"), "Press", "Пресс");
      case "create:cutting", "create:sawing", "create:block_cutting" ->
          new Machine(icon(c, "create:mechanical_saw"), "Saw", "Пила");
      case "create:filling", "create:spout_filling" ->
          new Machine(icon(c, "create:spout"), "Spout", "Дозатор");
      case "create:mixing", "create:automatic_shapeless", "create:automatic_brewing" ->
          new Machine(icon(c, "create:mechanical_mixer"), "Mixer", "Мешалка");
      case "create:milling" -> new Machine(icon(c, "create:millstone"), "Millstone", "Жёрнов");
      case "create:crushing" ->
          new Machine(icon(c, "create:crushing_wheel"), "CrushingWheels", "Дробление");
      case "create:draining" -> new Machine(icon(c, "create:item_drain"), "ItemDrain", "Слив");
      default -> new Machine(r.station(), "", r.method());
    };
  }

  private void station(Machine m, int u, int v, int first, int end) {
    paint.add(
        (t, g, a, r, x, y) -> {
          if (m.key.isEmpty()) {
            t.label(g, "◆", x + u - 4, y + v - 4, 14, GOLD);
            return;
          }
          String fluid = "";
          for (int i = first; i < end; i++) {
            String k = t.c.representative(r.inputs().get(i).key());
            if (t.c.fluids.containsKey(k)) {
              fluid = k;
              break;
            }
          }
          if (fluid.isEmpty())
            for (var out : r.outputs())
              if (t.c.fluids.containsKey(out.key())) {
                fluid = out.key();
                break;
              }
          t.machines.draw(t, g, m.key, m.model, fluid, x + u, y + v, m.title);
        });
  }

  static Diagram assembly(Catalog c, Recipe r, List<Stage> stages, int loops) {
    int n = stages.size(), count = r.outputs().size();
    int extra = stages.stream().mapToInt(s -> s.end - s.first).max().orElse(0);
    int span = max(66, extra * 21 + 14), row = min(6, max(1, n)), rows = (n + row - 1) / row;
    int outputs = min(6, count);
    int w = max(60 + span * row, 55 + outputs * 58), base = rows * 90;
    var d =
        new Diagram(
            w,
            base + 6 + 23 * ((count + outputs - 1) / outputs),
            "sequence",
            (w >= 230 ? "Последовательная сборка • проходов ×" : "Сборка • проходов ×") + loops);
    d.label(10, 6, 46, "Основа", () -> MUTED);
    d.input(0, 17, 40, "Заготовка", 1);
    for (int i = 0; i < n; i++) {
      Stage s = stages.get(i);
      Machine m = machine(c, r, s.type);
      if (m.title.equals(r.method())) m = new Machine("", "", s.type);
      int x = 52 + (i % row) * span + span / 2, y = (i / row) * 90;
      d.arrow(x - span / 2 - 9, y + 49, 14);
      d.label(
          x - span / 2 + 4,
          y + 4,
          span - 5,
          ""
              + (i + 1)
              + "  "
              + switch (m.model) {
                case "Deployer" -> "Установка";
                case "Spout" -> "Заливка";
                default -> m.key.isEmpty() ? "Операция" : m.title;
              },
          () -> TEAL);
      for (int j = s.first; j < s.end; j++)
        d.input(
            j,
            x - (s.end - s.first) * 21 / 2 + 21 * (j - s.first),
            y + 15,
            "За один проход • " + m.title,
            loops);
      d.station(m, x, y + 59, s.first, s.end);
    }
    d.label(10, base + 8, 40, "Итог", () -> MUTED);
    for (int i = 0; i < count; i++) d.output(i, 48 + i % outputs * 58, base + 2 + i / outputs * 23);
    return d;
  }

  private static Object read(Object o, String name) {
    if (o == null) return null;
    try {
      return o.getClass().getMethod(name).invoke(o);
    } catch (ReflectiveOperationException e) {
      return null;
    }
  }

  static Object arsBacking(Object backing, Object viewer) {
    if (backing != null || !viewer.getClass().getName().startsWith("com.hollingsworth.arsnouveau."))
      return backing;
    return read(viewer, "getRecipe");
  }

  private static int sourceCost(Object raw) {
    Object cost = read(raw, "sourceCost");
    if (cost == null) cost = read(raw, "getSource");
    if (cost == null) cost = read(raw, "getSourceCost");
    if (cost == null && raw != null)
      try {
        cost = raw.getClass().getField("source").get(raw);
      } catch (ReflectiveOperationException ignored) {
      }
    return cost instanceof Number n ? max(0, n.intValue()) : 0;
  }

  // Imbuement uses its pedestal stacks as catalysts. The enchanting apparatus consumes them.
  static void chamber(Catalog c, String type, Object raw, List<Input> inputs) {
    if (!"ars_nouveau:imbuement".equals(type) || inputs.size() < 2) return;
    Object recipe = Catalog.unwrap(raw);
    if (recipe == null
        || !recipe
            .getClass()
            .getName()
            .equals("com.hollingsworth.arsnouveau.common.crafting.recipes.ImbuementRecipe")) return;
    if (!(read(recipe, "getInput") instanceof Ingredient center)) return;
    int slot = -1;
    for (int i = 0; i < inputs.size(); i++) {
      var sample = c.items.get(c.representative(inputs.get(i).key()));
      if (sample != null && center.test(sample)) {
        slot = i;
        break;
      }
    }
    if (slot < 0) return;
    for (int i = 0; i < inputs.size(); i++) {
      var old = inputs.get(i);
      inputs.set(i, new Input(old.key(), old.count(), old.cell(), i != slot));
    }
  }

  static void registerSource(Catalog c, Recipe result, String type, Object raw) {
    if (result == null
        || !(type.equals("ars_nouveau:enchanting_apparatus")
            || type.equals("ars_nouveau:imbuement"))) return;
    int amount = sourceCost(Catalog.unwrap(raw));
    if (amount > 0)
      c.costs.put(
          result.id(),
          List.of(
              new Costs.Cost(
                  "Исток",
                  type.endsWith(":imbuement") ? "Исток • накопление" : "Исток",
                  java.math.BigDecimal.valueOf(amount),
                  false,
                  icon(c, "ars_nouveau:source_jar"))));
  }

  private void mote(int cx, int cy, int radius, double angle) {
    paint.add(
        (t, g, a, r, x, y) -> {
          if (t.zoom < .7) return;
          double phase = (Options.time() % 1600L) / 1600.0 + angle / (2 * PI);
          phase -= floor(phase);
          double distance = 14 + (1 - phase) * (radius - 28);
          int u = x + cx + (int) round(distance * sin(angle)),
              v = y + cy - (int) round(distance * cos(angle));
          g.fill(u - 2, v - 2, u + 2, v + 2, 0x665c45bf);
          g.fill(u - 1, v - 1, u + 1, v + 1, 0xffc7a6ff);
        });
  }

  private static int match(Catalog c, Recipe r, Object ingredient, Set<Integer> used) {
    if (ingredient instanceof Ingredient ing && !ing.isEmpty()) {
      for (int i = 0; i < r.inputs().size(); i++)
        if (!used.contains(i)) {
          var item = c.items.get(c.representative(r.inputs().get(i).key()));
          if (item != null && ing.test(item)) {
            used.add(i);
            return i;
          }
        }
    }
    return -1;
  }

  private static int pitch(Recipe r) {
    return r.outputs().stream().anyMatch(o -> o.chance() < 1) ? 58 : 22;
  }

  static Diagram harvest(Recipe r, String why, String bonus) {
    var d = new Diagram(218, 76, "harvest", World73.METHOD);
    d.input(0, 17, 14, "Разрушить блок в мире", 1);
    d.arrow(47, 23, 26);
    d.arrow(115, 23, 26);
    d.output(0, 152, 14);
    d.label(7, 48, 204, why, () -> TEAL);
    d.label(7, 61, 204, bonus, () -> GOLD);
    d.paint.add(
        (t, g, a, z, x, y) -> {
          if (z.station().isEmpty()) {
            B2.flow(g, x + 73, y + 23, 42);
            return;
          }
          g.pose().pushPose();
          try {
            g.pose().translate(x + 93, y + 23, 2);
            g.pose()
                .mulPose(
                    com.mojang.math.Axis.ZP.rotation(
                        (float) (-0.8 + 0.65 * sin(Options.time() / 134.0))));
            t.icons.draw(g, z.station(), -8, -8);
          } finally {
            g.pose().popPose();
          }
          t.worldHit(
              x + 81,
              y + 10,
              24,
              26,
              null,
              "Пример инструмента • " + t.c.name(z.station()),
              null,
              null);
        });
    return d;
  }

  static Diagram of(Catalog c, Recipe r, String type, Object raw, List<Point> ip, List<Point> op) {
    raw = Catalog.unwrap(raw);
    int n = ip.size(), k = op.size();
    var m = machine(c, r, type);
    if (World73.interaction(type) && n > 0 && k > 0) return process(r, m, "Взаимодействие с миром");
    if (type.equals("continuum2:firepit") && n == 1 && k == 1) {
      var d = new Diagram(201, 73, "firepit", "Огнище • обработка на огне");
      d.input(0, 20, 19, "Положить в огнище", 1);
      d.station(m, 99, 29, 0, 1);
      d.arrow(51, 29, 18);
      d.arrow(127, 29, 18);
      d.output(0, 159, 19);
      d.paint.add(
          (t, g, a, z, x, y) -> {
            Hearth.draw(g, x + 99, y + 62);
          });
      return d;
    }
    if ((r.station().equals("ae2:inscriber") || r.id().startsWith("ae2:inscriber/"))
        && k == 1
        && n <= 3) {
      var used = new HashSet<Integer>();
      int[] ids = {
        match(c, r, read(raw, "getTopOptional"), used),
        match(c, r, read(raw, "getMiddleInput"), used),
        match(c, r, read(raw, "getBottomOptional"), used)
      };
      if (used.size() == n) {
        var d = new Diagram(181, 71, "inscriber", "Высекатель");
        for (int i = 0; i < 3; i++) {
          String name = List.of("Верх", "Центр", "Низ").get(i);
          d.label(11, 11 + i * 22, 39, name, () -> MUTED);
          d.input(ids[i], 49, 4 + i * 22, name, 1);
        }
        d.station(m, 94, 35, 0, n);
        d.arrow(115, 34, 16);
        d.output(0, 138, 25);
        return d;
      }
    }
    if ((type.equals("ars_nouveau:enchanting_apparatus") || type.equals("ars_nouveau:imbuement"))
        && n > 0
        && k == 1) {
      int cost = sourceCost(raw);
      boolean chamber = type.equals("ars_nouveau:imbuement");
      int center = match(c, r, read(raw, chamber ? "getInput" : "reagent"), new HashSet<>());
      if (center < 0) center = 0;
      int rad = max(41, (n - 1) * 5), mid = rad + 16;
      var d =
          new Diagram(
              mid * 2 + 112,
              mid * 2 + 1,
              "pedestals",
              r.method() + (cost > 0 ? " • Исток " + cost : ""));
      d.input(center, mid - 9, mid - 9, chamber ? "В камеру наделения" : "В центр аппарата", 1);
      if (chamber && cost > 0) {
        d.label(mid * 2 + 5, mid - 34, 97, "Исток накапливается", () -> TEAL);
        d.label(mid * 2 + 5, mid - 24, 97, "самостоятельно", () -> TEAL);
      }
      for (int j = 0, i = 0; i < n; i++)
        if (i != center) {
          double angle = 2 * PI * j++ / (n - 1);
          d.mote(mid, mid, rad, angle);
          d.input(
              i,
              mid - 9 + (int) round(rad * sin(angle)),
              mid - 9 - (int) round(rad * cos(angle)),
              chamber ? "На пьедестал • не расходуется" : "На пьедестал",
              1);
        }
      d.station(m, mid * 2 + 27, mid, 0, n);
      d.arrow(mid * 2 + 47, mid, 15);
      d.output(0, mid * 2 + 71, mid - 9);
      d.label(
          mid * 2 + 5,
          mid + 23,
          97,
          n == 1 ? "Без пьедесталов" : "Пьедесталы ×" + (n - 1),
          () -> MUTED);
      return d;
    }
    if (n == 1
        && k == 1
        && Set.of(
                "minecraft:furnace",
                "minecraft:smelting",
                "minecraft:blasting",
                "minecraft:smoking")
            .contains(type)) {
      var d =
          new Diagram(
              172,
              71,
              "furnace",
              r.method()
                  + (raw instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe f
                      ? " • " + f.getCookingTime() / 20.0 + " с"
                      : ""));
      d.input(0, 16, 3, "Верхний слот • сырьё", 1);
      String fuel = icon(c, "minecraft:coal");
      d.paint.add(
          (t, g, a, z, x, y) -> {
            t.slot(g, x + 16, y + 47);
            t.icons.draw(g, fuel, x + 17, y + 48);
            t.worldHit(
                x + 16,
                y + 47,
                19,
                19,
                null,
                "Любое топливо • пример, в расчёт не входит",
                null,
                null);
            Hearth.draw(g, x + 25, y + 42);
          });
      d.label(40, 55, 96, "Любое топливо", () -> MUTED);
      d.station(m, 72, 29, 0, n);
      d.arrow(98, 28, 21);
      d.output(0, 130, 19);
      return d;
    }
    String title = r.method();
    String heat = String.valueOf(read(raw, "getRequiredHeat"));
    if (heat.equals("HEATED")) title += " • нагрев";
    if (heat.equals("SUPERHEATED")) title += " • перегрев";
    if (n == 2
        && k == 1
        && (m.model.equals("Deployer")
            || m.model.equals("Spout")
            || type.equals("create:item_application"))) {
      // For dispensing the extra ingredient is the tank; JEI and EMI needn't list it last.
      int top = c.fluids.containsKey(c.representative(r.inputs().get(0).key())) ? 0 : 1;
      if (!m.model.equals("Spout")
          && raw instanceof net.minecraft.world.item.crafting.Recipe<?> recipe
          && !recipe.getIngredients().isEmpty()) {
        int base = match(c, r, recipe.getIngredients().get(0), new HashSet<>());
        if (base >= 0) top = 1 - base;
      }
      var d = new Diagram(154 + pitch(r), 79, "application", title);
      d.input(top, 74, 3, m.model.equals("Spout") ? "В бак дозатора" : "Что применить", 1);
      d.label(10, 9, 61, m.model.equals("Spout") ? "Жидкость" : "Добавить", () -> MUTED);
      d.station(m, 83, 42, 0, n);
      d.input(1 - top, 16, 54, "Заготовка", 1);
      d.label(10, 41, 61, "Основа", () -> MUTED);
      d.arrow(42, 62, 20);
      d.arrow(102, 62, 20);
      d.output(0, 132, 53);
      return d;
    }
    if (n == 3
        && k == 1
        && type.equals("minecraft:smithing")
        && !ip.contains(null)
        && new HashSet<>(ip).size() == 3) {
      var d = new Diagram(238, 61, "smithing", title);
      var sorted = new ArrayList<>(ip);
      sorted.sort(Comparator.comparingInt(Point::x));
      for (int i = 0; i < 3; i++) {
        String desc = List.of("Шаблон", "Основа", "Добавка").get(i);
        d.label(11 + 43 * i, 12, 42, desc, () -> MUTED);
        d.input(ip.indexOf(sorted.get(i)), 16 + 43 * i, 27, desc, 1);
      }
      d.station(m, 155, 33, 0, n);
      d.arrow(180, 32, 14);
      d.output(0, 204, 23);
      return d;
    }
    if (!m.model.isEmpty()) return process(r, m, title);
    if (ip.contains(null) || op.contains(null) || n == 0) return process(r, m, title);
    return nativeLayout(r, m, title, ip, op);
  }

  static Diagram industry(Catalog c, Recipe r, Industry.Data data) {
    int n = r.inputs().size(), k = r.outputs().size(), ic = min(4, max(n, 1)), oc = min(2, k);
    int h = max(67, max((n + ic - 1) / ic, (k + oc - 1) / oc) * 23 + 16), x = 15 + 23 * ic;
    int w = max(229, x + 107 + pitch(r) * oc);
    String title = r.method();
    var d =
        new Diagram(
            w, h + 15 + data.conditions.size() * 12 + data.costs.size() * 12, "machine", title);
    for (int i = 0; i < n; i++) {
      var prob = data.wear.get(i);
      String tip =
          prob == null
              ? "Вход"
              : "Шанс расхода " + Math.round(prob * 100) + " % • расчёт по максимуму";
      int sx = 12 + i % ic * 23, sy = (h - ((n + ic - 1) / ic) * 23) / 2 + 23 * (i / ic);
      d.input(i, sx, sy, tip, 1);
      if (prob != null) d.label(sx + 1, sy - 7, 20, Math.round(prob * 100) + "%", () -> GOLD);
    }
    d.station(machine(c, r, ""), x + 41, h / 2, 0, n);
    d.arrow(x + 1, h / 2, 14);
    d.arrow(x + 66, h / 2, 14);
    for (int i = 0; i < k; i++)
      d.output(i, x + 90 + pitch(r) * (i % oc), (h - ((k + oc - 1) / oc) * 23) / 2 + 23 * (i / oc));
    d.paint.add(
        (t, g, a, z, ox, oy) -> {
          int progress = t.zoom >= 1 ? (int) ((Options.time() / 46) % 48) : 48;
          g.fill(ox + x + 17, oy + h - 10, ox + x + 65, oy + h - 7, EDGE);
          g.fill(ox + x + 17, oy + h - 10, ox + x + 17 + progress, oy + h - 7, TEAL);
        });
    int y = h;
    d.label(
        12,
        y,
        w - 24,
        data.ticks + " тиков • " + (data.eu == 0 ? "без энергии" : data.eu + " EU/т"),
        () -> MUTED);
    for (var co : data.costs)
      d.label(
          12, y += 12, w - 24, co.name() + "   " + co.display(), () -> co.output() ? GREEN : TEAL);
    for (String line : data.conditions) d.label(12, y += 12, w - 24, line, () -> GOLD);
    return d;
  }

  static Diagram basic(Catalog c, Recipe r) {
    return process(r, machine(c, r, ""), r.method());
  }

  private static Diagram process(Recipe r, Machine m, String title) {
    int n = r.inputs().size(), k = r.outputs().size();
    int ic = min(4, max(1, (int) ceil(sqrt(n)))), oc = min(3, max(1, (k + 2) / 3));
    int ir = (n + ic - 1) / ic, or = (k + oc - 1) / oc;
    int h = max(61, max(ir, or) * 22 + 8), mid = h / 2, x = 11 + ic * 22;
    var d = new Diagram(max(175, x + 94 + oc * pitch(r)), h, "process", title);
    for (int i = 0; i < n; i++)
      d.input(i, 11 + i % ic * 22, mid - ir * 11 + i / ic * 22, "Вход", 1);
    if (n > 0) d.arrow(x + 2, mid - 1, 13);
    d.station(m, x + 39, mid, 0, n);
    d.arrow(x + 63, mid - 1, 14);
    for (int i = 0; i < k; i++)
      d.output(i, x + 84 + i % oc * pitch(r), mid - or * 11 + i / oc * 22);
    return d;
  }

  private static Diagram nativeLayout(
      Recipe r, Machine m, String title, List<Point> ip, List<Point> op) {
    List<Point> all = new ArrayList<>(ip);
    all.addAll(op);
    int minX = all.stream().mapToInt(Point::x).min().orElse(0),
        minY = all.stream().mapToInt(Point::y).min().orElse(0);
    int n = ip.size();
    double scale = 1;
    for (int i = 0; i < all.size(); i++)
      for (int j = 0; j < i; j++) {
        int dx = abs(all.get(i).x - all.get(j).x), dy = abs(all.get(i).y - all.get(j).y);
        int span = (all.get(i).x < all.get(j).x ? i : j) >= n ? pitch(r) : 21;
        if (max(dx, dy) < 6) return process(r, m, title);
        scale = max(scale, min(span / (double) dx, 21.0 / dy));
      }
    if (scale > 3) return process(r, m, title);
    int h = 48, w = 0, left = 0, right = Integer.MAX_VALUE;
    for (int i = 0; i < all.size(); i++) {
      Point pt = all.get(i);
      int x = (int) round((pt.x - minX) * scale), y = (int) round((pt.y - minY) * scale);
      if (i < n) left = max(left, x + 19);
      else right = min(right, x);
      w = max(w, x + (i < n ? 19 : pitch(r)));
      h = max(h, y + 27);
      all.set(i, new Point(x, y));
    }
    boolean inGap = right - left >= 49 && !m.key.isEmpty();
    int start = inGap || m.key.isEmpty() ? 12 : 56;
    int shift = (h - 19 - all.stream().mapToInt(Point::y).max().orElse(0)) / 2;
    var d = new Diagram(start + w + 10, h, "viewer", title);
    if (!m.key.isEmpty()) d.station(m, inGap ? start + (left + right) / 2 : 30, h / 2, 0, n);
    if (right - left >= 14 && !inGap) d.arrow(start + left + 4, h / 2 - 1, right - left - 8);
    if (inGap && right - left >= 72) d.arrow(start + right - 16, h / 2 - 1, 12);
    for (int i = 0; i < all.size(); i++) {
      var pt = all.get(i);
      if (i < n) d.input(i, start + pt.x, shift + pt.y, "Вход", 1);
      else d.output(i - n, start + pt.x, shift + pt.y);
    }
    return d;
  }
}
