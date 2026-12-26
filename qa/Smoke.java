package qa;

import dev.craftgraph.Planner;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

@Mod("cgaudit")
@EventBusSubscriber(modid = "cgaudit", value = Dist.CLIENT)
public class Smoke {
  static Minecraft m;
  static int state = 0, ticks = 0;
  static long delay;

  static void log(Object msg) {
    System.out.println("CG_TEST " + msg);
  }

  static void shot(String name) throws Exception {
    try (var i = Screenshot.takeScreenshot(m.getMainRenderTarget())) {
      i.writeToFile(new File(name + ".png"));
    }
  }

  static Object get(Object instance, String key) throws Exception {
    Class<?> c = instance instanceof Class<?> t ? t : instance.getClass();
    var f = c.getDeclaredField(key);
    f.setAccessible(true);
    return f.get(instance);
  }

  static Object call(Object o, String name, Object... args) throws Exception {
    Class<?> c = o instanceof Class<?> t ? t : o.getClass();
    for (var method : c.getDeclaredMethods())
      if (method.getName().equals(name) && method.getParameterCount() == args.length) {
        method.setAccessible(true);
        return method.invoke(o, args);
      }
    throw new NoSuchMethodException(name);
  }

  static boolean auditPending = false;

  @SubscribeEvent
  public static void onDraw(ScreenEvent.Render.Post event) {
    if (auditPending) {
      auditPending = false;
      try {
        J.audit();
      } catch (Throwable ex) {
        log("FAIL " + ex);
        ex.printStackTrace();
      }
    }
  }

  static class J {
    static void audit() throws Exception {
      var rt =
          (mezz.jei.api.runtime.IJeiRuntime)
              get(Class.forName("dev.craftgraph.JeiBridge"), "runtime");
      var mgr = rt.getRecipeManager();
      var empty = rt.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
      var t = m.screen;
      var book = get(t, "c");
      var conv =
          Class.forName("dev.craftgraph.JeiBridge")
              .getDeclaredMethod(
                  "convert", book.getClass(), mezz.jei.api.gui.IRecipeLayoutDrawable.class);
      conv.setAccessible(true);
      var cc = Class.forName("dev.craftgraph.TreeScreen$Card");
      var ctor = cc.getDeclaredConstructors()[0];
      ctor.setAccessible(true);
      var draw =
          t.getClass().getDeclaredMethod("card", net.minecraft.client.gui.GuiGraphics.class, cc);
      draw.setAccessible(true);
      var plan = (Planner.Plan) get(t, "p");
      var gg = new net.minecraft.client.gui.GuiGraphics(m, m.renderBuffers().bufferSource());
      int x = 5, y = 6, row = 0, page = 1;
      double oldZoom = (double) get(t, "zoom");
      var field = t.getClass().getDeclaredField("zoom");
      field.setAccessible(true);
      field.set(t, 1.1);
      gg.pose().pushPose();
      gg.pose().scale(.62f, .62f, 1);
      int wide = (int) (t.width / .62f), high = (int) (t.height / .62f);

      var report = new ArrayList<String>();
      report.add("category,status,examples,recipe,page");
      com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
      gg.fill(0, 0, wide, high, 0xff0c1016);
      for (var cat : mgr.createRecipeCategoryLookup().get().toList()) {
        String id = cat.getRecipeType().getUid().toString(), status = "no-recipes", sample = "";
        int count = 0;
        try {
          var recipes = mgr.createRecipeLookup(cat.getRecipeType()).get().limit(10).toList();
          for (Object obj : recipes) {
            count++;
            var l =
                mgr.createRecipeLayoutDrawable(
                    (mezz.jei.api.recipe.category.IRecipeCategory) cat, obj, empty);
            if (l.isEmpty()) {
              status = "no-layout";
              continue;
            }
            var layout = (mezz.jei.api.gui.IRecipeLayoutDrawable<?>) l.get();
            if (layout
                .getRecipeSlotsView()
                .getSlotViews(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT)
                .isEmpty()) {
              status = "no-output";
              continue;
            }
            if (id.equals("ftbquests:quest") || id.equals("jei:information")) {
              status = "info";
              break;
            }
            Planner.Recipe r = (Planner.Recipe) conv.invoke(null, book, layout);
            if (r == null) {
              status = "unsupported";
              continue;
            }
            String gate = (String) call(book, "locked", r);
            if (gate != null) {
              status = "locked";
              continue;
            }
            Object d = r.grid() ? null : call(book, "diagram", r);
            int w = d == null ? 145 : (int) get(d, "width"),
                h = d == null ? 103 : (int) get(d, "height");
            if (x + w > wide) {
              y += row + 25;
              x = 5;
              row = 0;
            }
            if (y + h + 20 > high) {
              gg.flush();
              shot("audit" + page++);
              x = 5;
              y = 6;
              row = 0;
              com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
              gg.fill(0, 0, wide, high, 0xff0c1016);
            }
            var card = ctor.newInstance(r.id(), r.outputs().get(0).key(), x, y + 12, w, h);
            var old = plan.steps.put(r.id(), r);
            var before = plan.runs.put(r.id(), 1L);
            try {
              gg.drawString(m.font, id, x, y, 0xffc7cfdf);
              draw.invoke(t, gg, card);
              gg.flush();
            } finally {
              if (old != null) plan.steps.put(r.id(), old);
              else plan.steps.remove(r.id());
              if (before != null) plan.runs.put(r.id(), before);
              else plan.runs.remove(r.id());
            }
            row = Math.max(row, h);
            x += Math.max(w, m.font.width(id)) + 14;
            status = d == null ? "grid" : (String) get(d, "kind");
            sample = r.id().split("#")[0];
            break;
          }
        } catch (Throwable err) {
          status = "error";
          log("FAIL " + id + " " + err);
          err.printStackTrace();
        }
        report.add(id + "," + status + "," + count + "," + sample + "," + page);
      }
      gg.flush();
      shot("audit" + page);
      gg.pose().popPose();
      field.set(t, oldZoom);
      Files.write(Path.of("audit.csv"), report);
      log("AUDIT " + report.size());
    }

    static boolean mine73(Object o, String id) {
      try {
        var t = o.getClass().getMethod("type").invoke(o);
        Object block = t.getClass().getMethod("block").invoke(t);
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
            .getKey((Block) block)
            .toString()
            .equals(id);
      } catch (Exception e) {
        return false;
      }
    }

    static void open(String cat, String id) throws Exception {
      var rt =
          (mezz.jei.api.runtime.IJeiRuntime)
              get(Class.forName("dev.craftgraph.JeiBridge"), "runtime");
      var mgr = rt.getRecipeManager();
      var cats = mgr.createRecipeCategoryLookup().get().toList();
      Files.write(
          Path.of("categories.txt"),
          cats.stream().map(x -> x.getRecipeType().getUid().toString()).toList());
      var c =
          cats.stream()
              .filter(
                  x ->
                      cat.equals("block73")
                          ? x.getClass().getName().endsWith(".JeiBlockLoot")
                          : x.getRecipeType().getUid().toString().equals(cat))
              .findFirst()
              .orElseThrow();
      var list = mgr.createRecipeLookup(c.getRecipeType()).get().toList();
      var r =
          list.stream()
              .filter(
                  o ->
                      cat.equals("block73")
                          ? mine73(o, id)
                          : id.equals("*")
                              || o instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h
                                  && h.id().toString().equals(id)
                              || id.equals(
                                  String.valueOf(
                                      ((mezz.jei.api.recipe.category.IRecipeCategory) c)
                                          .getRegistryName(o))))
              .findFirst()
              .orElseThrow();
      log("open " + cat + " " + r);
      rt.getRecipesGui()
          .showRecipes((mezz.jei.api.recipe.category.IRecipeCategory) c, List.of(r), List.of());
    }
  }

  static class E {
    static void ars(String key, String id) {
      var m = dev.emi.emi.api.EmiApi.getRecipeManager();
      var list =
          m.getRecipesByOutput(
              dev.emi.emi.api.stack.EmiStack.of(
                  net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                      ResourceLocation.parse(key))));
      for (var r : list) log("EMI SOURCE " + r.getId() + " " + r.getCategory().getId());
      var r = list.stream().filter(x -> ("" + x.getId()).contains(id)).findFirst().orElseThrow();
      dev.emi.emi.api.EmiApi.displayRecipe(r);
    }

    static void open() {
      dev.emi.emi.api.EmiApi.displayRecipe(
          dev.emi.emi.api.EmiApi.getRecipeManager()
              .getRecipe(ResourceLocation.parse("minecraft:piston")));
    }
  }

  @SubscribeEvent
  public static void frame(RenderFrameEvent.Post e) {
    m = Minecraft.getInstance();
    if (++ticks % 100 == 0) log("state " + state + " " + m.screen);
    if (System.currentTimeMillis() < delay || m.getOverlay() != null) return;
    delay = System.currentTimeMillis() + (ModList.get().isLoaded("miei") ? 600 : 310);
    try {
      if (Files.exists(Path.of("control"))) {
        String[] v = Files.readString(Path.of("control")).trim().split(" ");
        Files.delete(Path.of("control"));
        log(Arrays.toString(v));
        switch (v[0]) {
          case "preview71" ->
              call(m.screen, "select", v[1].equals("root") ? get(m.screen, "root") : v[1]);
          case "scale71" -> {
            m.options.guiScale().set(Integer.parseInt(v[1]));
            m.resizeDisplay();
          }
          case "palette71" -> {
            var opts = get(get(Class.forName("dev.craftgraph.Profiles"), "data"), "options");
            call(Class.forName("dev.craftgraph.Palette71"), "apply", opts, Integer.parseInt(v[1]));
            call(Class.forName("dev.craftgraph.B2"), "refresh");
          }
          case "opts72" -> {
            var opts =
                (Map<String, Integer>)
                    get(get(Class.forName("dev.craftgraph.Profiles"), "data"), "options");
            for (int i = 1; i < v.length; i += 2) {
              if (v[i].equals("perf"))
                call(
                    Class.forName("dev.craftgraph.Options"),
                    "preset",
                    opts,
                    Integer.valueOf(v[i + 1]));
              else opts.put(v[i], Integer.valueOf(v[i + 1]));
            }
            call(m.screen, "layout");
            call(m.screen, "center");
          }
          case "box72", "ctrl72" -> {
            var s = m.screen;
            double x = Double.parseDouble(v[1]), y = Double.parseDouble(v[2]);
            call(get(s, "edit"), "press", x, y, v[0].equals("box72"), v[0].equals("ctrl72"));
            if (v.length > 3) {
              double u = Double.parseDouble(v[3]), w = Double.parseDouble(v[4]);
              s.mouseDragged(u, w, 0, u - x, w - y);
              s.mouseReleased(u, w, 0);
            }
          }
          case "bench72" -> bench72();
          case "undo72", "redo72" -> m.screen.keyPressed(v[0].equals("undo72") ? 90 : 89, 0, 2);
          case "mark72" ->
              call(
                  Class.forName("dev.craftgraph.Orders"),
                  "record",
                  m.screen,
                  v[1],
                  Long.valueOf(v[2]),
                  false);
          case "reset72" -> call(m.screen, "recenter");
          case "save72" -> {
            var t = m.screen;
            Object work = get(get(t, "c"), "project");
            call(work, "save", t, "Test72", false, false);
          }
          case "legacy72" -> {
            var file =
                Files.list(Path.of("config/craftgraph/projects"))
                    .filter(p -> p.toString().endsWith(".json"))
                    .findFirst()
                    .orElseThrow();
            var cls = Class.forName("dev.craftgraph.Project");
            var doc = call(cls, "read", file);
            var board = call(cls, "decode", m.screen, doc, file);
            m.setScreen((Screen) ((List<?>) get(board, "tabs")).getFirst());
          }
          case "write72" -> call(Class.forName("dev.craftgraph.Profiles"), "save");
          case "load72" -> {
            var t = m.screen;
            Object work = get(get(t, "c"), "project");
            var file = get(work, "file");
            var cls = Class.forName("dev.craftgraph.Project");
            var doc = call(cls, "read", file);
            var board = call(cls, "decode", t, doc, file);
            m.setScreen((Screen) ((List<?>) get(board, "tabs")).getFirst());
          }
          case "loot73" -> {
            var s = m.screen;
            var cat = get(s, "c");
            var k = (String) get(s, "root");
            var list = (List<Planner.Recipe>) call(cat, "recipes", k);
            log(
                "LOOT73 "
                    + k
                    + " "
                    + list.stream()
                        .filter(r -> r.id().startsWith("craftgraph:block_drop"))
                        .limit(12)
                        .toList());
            var r =
                list.stream()
                    .filter(a -> a.id().startsWith("craftgraph:block_drop/" + v[1] + "/"))
                    .findFirst();
            if (r.isPresent()) {
              call(s, "choose", k, r.get().id());
              call(s, "expand", true);
            }
          }
          case "esc73" -> m.screen.keyPressed(256, 0, 0);
          case "menu73" -> {
            var s = m.screen;
            var entries = (List<?>) get(s, "entries");
            for (int i = 0; i < entries.size(); i++) {
              if (((String) get(entries.get(i), "name")).startsWith(v[1].replace('_', ' '))) {
                s.mouseClicked((int) get(s, "x") + 42, (int) get(s, "y") + 14 + 19 * i, 0);
                break;
              }
            }
          }
          case "save73" -> tree = m.screen;
          case "resume73" -> {
            var fresh = call(Class.forName("dev.craftgraph.Session73"), "resume", tree);
            m.setScreen((Screen) fresh);
            tree = (Screen) fresh;
          }
          case "inventory74" ->
              m.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(m.player));
          case "invoke74" -> {
            var a = (List<?>) call(Class.forName("dev.craftgraph.Client"), "actions", m.screen);
            if (a.size() != 1) throw new AssertionError("inventory actions " + a.size());
            var button = a.getFirst();
            NeoForge.EVENT_BUS.post(
                new ScreenEvent.MouseButtonPressed.Pre(
                    m.screen, (int) get(button, "x") + 3, (int) get(button, "y") + 3, 0));
            if (!m.screen.getClass().getName().endsWith("TreeScreen"))
              throw new AssertionError(m.screen);
            log("PASS inventory74 " + get(m.screen, "root"));
          }
          case "active74" -> {
            var t = get(Class.forName("dev.craftgraph.Tracker"), "target");
            if (t != m.screen || !v[1].equals(get(t, "root")))
              throw new AssertionError("HUD tab mismatch");
            log("PASS active74 " + v[1]);
          }
          case "align74" ->
              call(
                  m.screen,
                  "align74",
                  v[1].equals("all") ? null : ((Planner.Plan) get(m.screen, "p")).node(v[1]));
          case "jump74" -> call(m.screen, "jump74", v[1]);
          case "settings74" -> call(m.screen, "group", 12);
          case "collide74" -> {
            var t = m.screen;
            var edit = get(t, "edit");
            var pins = (Map<String, Object>) get(edit, "pins");
            var plan = (Planner.Plan) get(t, "p");
            String first = plan.node("minecraft:iron_ingot"), second = plan.node("minecraft:iron_ore");
            if (!pins.containsKey(first)) call(edit, "pin", first);
            if (!pins.containsKey(first)) throw new AssertionError("missing node");
            Object anchor = pins.get(first);
            pins.put(second, anchor);
            call(t, "layout");
            if (!anchor.equals(pins.get(second))) throw new AssertionError("automatic displacement");
            call(t, "align74", first);
            var cards = (Map<?, ?>) get(t, "cards");
            var r = call(edit, "rect", cards.get(first));
            if (pins.size() != 2 || (boolean) call(r, "hits", call(edit, "rect", cards.get(second)), 0, 0))
              throw new AssertionError("overlapping pins");
            call(edit, "shift", true);
            if (!anchor.equals(pins.get(first)) || !anchor.equals(pins.get(second)))
              throw new AssertionError("pin undo");
            call(edit, "shift", false);
            if (pins.get(first).equals(pins.get(second))) throw new AssertionError("pin redo");
            log("PASS collide74");
          }
          case "four74" -> {
            var tracker = Class.forName("dev.craftgraph.Tracker");
            var t = m.screen;
            List<?> tabs = (List<?>) get(t, "tabs");
            if (tabs.size() != 5) throw new AssertionError(tabs.size());
            call(tracker, "pin", tabs.getFirst());
            for (int i = 1; i < 4; i++) call(tracker, "add", tabs.get(i));
            call(tracker, "follow", tabs.getLast());
            if (!tabs.subList(0, 4).equals(get(tracker, "pins")) || get(tracker, "target") != t)
              throw new AssertionError("lost HUD goal");
            log("PASS four74");
          }
          case "goal74" -> {
            var box = (net.minecraft.client.gui.components.EditBox) get(m.screen, "input");
            box.setValue(v[1]);
            m.screen.keyPressed(257, 0, 0);
            var t = get(Class.forName("dev.craftgraph.Tracker"), "target");
            if ((int) get(t, "count") != Integer.parseInt(v[1])) throw new AssertionError("HUD quantity");
            log("PASS goal74");
          }
          case "sync74" -> {
            var cl = Class.forName("dev.craftgraph.Mini");
            call(cl, "sync");
            var t = get(cl, "t");
            var cards = (Map<?, ?>) get(t, "cards");
            if (!cards.keySet().equals(((Map<?, ?>) get(cl, "positions")).keySet())
                || cards.size() != Integer.parseInt(v[1]))
              throw new AssertionError("HUD cards " + cards.size());
            log("PASS sync74 " + v[1]);
          }
          case "favorite74" -> {
            var t = m.screen;
            var ids = (Map<?, ?>) call(Class.forName("dev.craftgraph.Profiles"), "values");
            if (!String.valueOf(ids.get(v[1])).startsWith(v[2]))
              throw new AssertionError("favorite " + ids.get(v[1]));
            log("PASS favorite74 " + v[1]);
          }
          case "status71" -> {
            var tracker = Class.forName("dev.craftgraph.Tracker");
            log(
                "PINS="
                    + ((List<?>) get(tracker, "pins")).size()
                    + " ACTIVE="
                    + call(tracker, "title"));
          }
          case "pin70" -> {
            tree = m.screen;
            call(Class.forName("dev.craftgraph.Tracker"), "pin", tree);
            m.setScreen(null);
          }
          case "hotkey" -> {
            var key = (KeyMapping) get(Class.forName("dev.craftgraph.StockKeys"), "interact");
            KeyMapping.click(key.getKey());
          }
          case "interact" -> {
            var ctor = Class.forName("dev.craftgraph.Mini").getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            m.setScreen((Screen) ctor.newInstance((Object) null));
          }
          case "tap" -> {
            int a = Integer.parseInt(v[1]), b = Integer.parseInt(v[2]), c = Integer.parseInt(v[3]);
            var s = m.screen;
            s.mouseClicked(a, b, c);
            if (s == m.screen) s.mouseReleased(a, b, c);
          }
          case "pull" -> {
            int x = Integer.parseInt(v[1]),
                y = Integer.parseInt(v[2]),
                a = Integer.parseInt(v[3]),
                b = Integer.parseInt(v[4]);
            var s = m.screen;
            s.mouseClicked(x, y, 0);
            s.mouseDragged(a, b, 0, a - x, b - y);
            s.mouseReleased(a, b, 0);
          }
          case "scroll70" ->
              m.screen.mouseScrolled(
                  Integer.parseInt(v[1]), Integer.parseInt(v[2]), 0, Integer.parseInt(v[3]));
          case "frame70" -> {
            var c = Class.forName("dev.craftgraph.Mini");
            var data = new java.util.TreeMap<String, Object>();
            for (String n :
                new String[] {
                  "panels",
                  "areas",
                  "scroll",
                  "zoom",
                  "wanted",
                  "selection",
                  "scale",
                  "panX",
                  "panY",
                  "rows"
                }) data.put(n, get(c, n));
            data.put("plan", get(Class.forName("dev.craftgraph.Tracker"), "plan"));
            Files.writeString(
                Path.of(v[1] + ".json"),
                new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(data));
            shot(v[1]);
          }
          case "item70" -> {
            var server = m.getSingleplayerServer();
            var uuid = m.player.getUUID();
            server.execute(
                () -> {
                  var player = server.getPlayerList().getPlayer(uuid);
                  if (player != null && player.isCreative()) {
                    player
                        .getInventory()
                        .setItem(0, new ItemStack(Items.IRON_INGOT, Integer.parseInt(v[1])));
                    player.inventoryMenu.broadcastChanges();
                  }
                });
          }
          case "amount" ->
              ((net.minecraft.client.gui.components.EditBox) get(m.screen, "amount"))
                  .setValue(v[1]);
          case "title" -> {
            var box = (net.minecraft.client.gui.components.EditBox) get(m.screen, "title");
            box.setValue(v[1].replace('_', ' '));
          }
          case "offset" -> {
            var t = m.screen;
            var a =
                ((Map<?, ?>) get(t, "cards"))
                    .values().stream()
                        .filter(card -> v[1].equals(readKey(card)))
                        .findFirst()
                        .orElseThrow();
            double z = (double) get(t, "zoom"),
                x = (double) get(t, "dx") + ((int) get(a, "x") + 14) * z,
                y = (double) get(t, "dy") + ((int) get(a, "y") + 6) * z;
            t.mouseClicked(x, y, 0);
            t.mouseDragged(x + 12, y + 7, 0, 12, 7);
            t.mouseReleased(x + 12, y + 7, 0);
          }
          case "shot" -> shot(v[1]);
          case "stock" -> recordStock(v[1]);
          case "locate" -> {
            var c = Class.forName("dev.craftgraph.Locator").getDeclaredConstructors()[0];
            c.setAccessible(true);
            m.setScreen((Screen) c.newInstance(tree, v[1]));
          }
          case "huddrag" -> {
            m.screen.mouseClicked(750, 28, 0);
            m.screen.mouseDragged(100, 109, 0, -650, 81);
            m.screen.mouseReleased(100, 109, 0);
          }
          case "priority" -> call(api(), "first", Integer.parseInt(v[1]));
          case "world" -> fixture(v[1]);
          case "remember" -> tree = m.screen;
          case "show" -> m.setScreen(tree);
          case "hide" -> m.setScreen(null);
          case "close" -> m.player.closeContainer();
          case "request" -> call(api(), "send", Integer.parseInt(v[1]));
          case "preset" -> {
            var f = get(Class.forName("dev.craftgraph.Profiles"), "data");
            var field = f.getClass().getDeclaredField("preset");
            field.setAccessible(true);
            field.set(f, Integer.parseInt(v[1]));
            call(Class.forName("dev.craftgraph.Tracker"), "update", true);
          }
          case "link" -> {
            var a = api();
            var s = (AbstractContainerScreen<?>) m.screen;
            NeoForge.EVENT_BUS.post(
                new ScreenEvent.MouseButtonPressed.Pre(
                    s, (int) call(a, "linkX", s) + 5, (int) call(a, "linkY", s) + 5, 0));
          }
          case "stop" -> m.stop();
          case "open" -> {
            if (v[1].startsWith("output=")) E.ars(v[1].substring(7), v[2]);
            else J.open(v[1], v[2]);
            state = 3;
          }
          case "click" ->
              m.screen.mouseClicked(Double.parseDouble(v[1]), Double.parseDouble(v[2]), 0);
          case "zoom" -> m.screen.mouseScrolled(290, 238, 0, Double.parseDouble(v[1]));
          case "back" -> m.screen.onClose();
          case "expand" -> call(m.screen, "expand", true);
          case "dump" -> dump();
          case "fold" -> call(m.screen, "expand", false);
          case "find" -> {
            var s = m.screen;
            var box = (net.minecraft.client.gui.components.EditBox) get(s, "query");
            box.setValue(v[1]);
            call(s, "find", true);
          }
          case "tab" -> {
            var s = m.screen;
            var key =
                call(
                    get(s, "c"),
                    "item",
                    new net.minecraft.world.item.ItemStack(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            ResourceLocation.parse(v[1]))));
            call(s, "openTab", key);
          }
          case "history" -> call(m.screen, "shift", v[1].equals("undo"));
          case "pref" -> {
            var t = m.screen;
            var c = get(t, "c");
            var k = v[1];
            if (k.equals("planks")) {
              var p = (Planner.Plan) get(t, "p");
              k =
                  p.need.keySet().stream()
                      .filter(
                          key ->
                              key.startsWith("group/")
                                  && ((List) unchecked(c, key)).contains("minecraft:oak_planks"))
                      .findFirst()
                      .orElseThrow();
            }
            var list = (List<Planner.Recipe>) call(c, "recipes", k);
            log("CHOICES " + k + " " + list.stream().map(Planner.Recipe::id).limit(12).toList());
            String id = v[2];
            if (id.equals("raw")) id = "@raw";
            else if (!k.startsWith("group/"))
              id =
                  list.stream()
                      .filter(r -> r.id().startsWith(v[2] + "#"))
                      .findFirst()
                      .orElseThrow()
                      .id();
            call(t, "choose", k, id);
          }
          case "choices" -> {
            var t = m.screen;
            var c = get(t, "c");
            var p = (Planner.Plan) get(t, "p");
            for (var k : p.pending)
              log(
                  "OPTIONS "
                      + k
                      + " "
                      + ((List<Planner.Recipe>) call(c, "recipes", k))
                          .stream().map(Planner.Recipe::id).limit(8).toList());
          }
          case "key" -> m.screen.keyPressed(Integer.parseInt(v[1]), 0, 0);
          case "png" -> call(m.screen, "exportImage");
          case "csv" -> call(m.screen, "exportTable");
          case "drag" -> {
            var t = m.screen;
            t.mouseClicked(200, 190, 0);
            t.mouseDragged(215, 195, 0, 15, 5);
            t.mouseReleased(215, 195, 0);
          }
          case "right" -> m.screen.mouseClicked(Integer.parseInt(v[1]), Integer.parseInt(v[2]), 1);
          case "audit" -> auditPending = true;
          case "move" -> {
            var w = m.getWindow();
            long id = w.getWindow();
            var cb = org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback(id, null);
            org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback(id, cb);
            cb.invoke(
                id,
                Integer.parseInt(v[1]) * w.getGuiScale(),
                Integer.parseInt(v[2]) * w.getGuiScale());
          }
          case "hover" -> {
            var screen = m.screen;
            var hits = (List<?>) get(screen, "hits");
            for (Object h : hits)
              if (v[1].equals(get(h, "key"))) {
                var w = m.getWindow();
                long id = w.getWindow();
                var cb = org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback(id, null);
                org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback(id, cb);
                cb.invoke(
                    id,
                    ((int) get(h, "x") + 3) * w.getGuiScale(),
                    ((int) get(h, "y") + 3) * w.getGuiScale());
                break;
              }
          }
          case "pick" -> {
            var t = m.screen;
            for (var h : (List<?>) get(t, "hits"))
              if (v[1].equals(get(h, "key"))) {
                t.mouseClicked((int) get(h, "x") + 3, (int) get(h, "y") + 3, 0);
                break;
              }
          }
          case "stage" -> {
            if (m.getSingleplayerServer() == null || !m.player.isCreative())
              throw new IllegalStateException();
            var stages = m.player.getClass().getMethod("kjs$getStages").invoke(m.player);
            var iface = Class.forName("dev.latvian.mods.kubejs.stages.Stages");
            log(
                "TEST FIXTURE "
                    + iface
                        .getMethod(
                            v[1].equals("add") ? "addNoUpdate" : "removeNoUpdate", String.class)
                        .invoke(stages, "ftb_team_dyson_50"));
          }
        }
        return;
      }
      if (state == 0 && m.screen instanceof TitleScreen) {
        log("TITLE");
        state++;
        if (Files.exists(Path.of("saves/Test/level.dat")))
          m.createWorldOpenFlows().openWorld("Test", () -> log("load failed"));
        else
          m.createWorldOpenFlows()
              .createFreshLevel(
                  "Test",
                  new LevelSettings(
                      "Test",
                      GameType.CREATIVE,
                      false,
                      net.minecraft.world.Difficulty.PEACEFUL,
                      true,
                      new GameRules(),
                      WorldDataConfiguration.DEFAULT),
                  new WorldOptions(1L, false, false),
                  WorldPresets::createNormalWorldDimensions,
                  m.screen);
      } else if (state == 1 && m.player != null && m.screen == null) {
        log("WORLD");
        m.setScreen(new InventoryScreen(m.player));
        state++;
        delay += 3900;
      } else if (state == 2) {
        state++;
        if (ModList.get().isLoaded("emi")) E.open();
        else if (ModList.get().isLoaded("miei"))
          J.open("modern_industrialization:efab_mk3", "ftb:efab/mk3/reality_casing");
        else J.open("minecraft:crafting", "minecraft:piston");
      } else if (state == 3) {
        shot("viewer");
        var actions = (List<?>) call(Class.forName("dev.craftgraph.Client"), "actions", m.screen);
        if (!ModList.get().isLoaded("miei")) {
          boolean tested = false;
          for (var a : actions) {
            if (!(boolean) get(a, "star")) continue;
            boolean wasFavorite = (boolean) call(a, "favorite74");
            for (boolean selected : wasFavorite ? new boolean[] {false, true}
                                                : new boolean[] {true, false, true}) {
              NeoForge.EVENT_BUS.post(
                  new ScreenEvent.MouseButtonPressed.Pre(
                      m.screen, (int) get(a, "x") + 3, (int) get(a, "y") + 3, 0));
              if ((boolean) call(a, "favorite74") != selected)
                throw new AssertionError("star " + selected);
            }
            tested = true;
            log("PASS star74");
            break;
          }
          if (!tested) throw new AssertionError("no viewer star");
        }
        for (var a : actions)
          if (!(boolean) get(a, "star")) {
            NeoForge.EVENT_BUS.post(
                new ScreenEvent.MouseButtonPressed.Pre(
                    m.screen, (int) get(a, "x") + 4, (int) get(a, "y") + 4, 0));
            if (!m.screen.getClass().getName().equals("dev.craftgraph.TreeScreen"))
              throw new AssertionError(m.screen);
            log("PASS BUTTON");
            state++;
            return;
          }
        throw new AssertionError("no action " + m.screen);
      } else if (state == 4) {
        shot("initial");
        dump();
        state++;
      }
    } catch (Throwable ex) {
      log("FAIL " + ex);
      ex.printStackTrace();
      state = 99;
    }
  }

  static Object unchecked(Object c, String k) {
    try {
      return call(c, "options", k);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  static String readKey(Object a) {
    try {
      return (String) get(a, "key");
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  static Screen tree;
  static BlockPos base;

  static Class<?> api() throws Exception {
    return Class.forName("dev.craftgraph.StockClient");
  }

  static void recordStock(String label) throws Exception {
    var a = api();
    var tracker = Class.forName("dev.craftgraph.Tracker");
    var data = new LinkedHashMap<String, Object>();
    for (String k :
        List.of(
            "mode",
            "menu",
            "active",
            "allowed",
            "automatic",
            "linked",
            "partial",
            "ready",
            "sources",
            "limit",
            "dimension")) data.put(k, get(a, k));
    data.put("supported", call(a, "supported"));
    data.put("valid", call(a, "valid"));
    Map<String, Integer> stacks = new TreeMap<>();
    for (ItemStack item : (List<ItemStack>) get(a, "stacks"))
      stacks.merge(
          net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).toString(),
          item.getCount(),
          Integer::sum);
    data.put("stacks", stacks);
    Map<String, Long> fluids = new TreeMap<>();
    for (Object entry : (List<?>) get(a, "contents")) {
      if (get(entry, "fluid") instanceof net.neoforged.neoforge.fluids.FluidStack f)
        fluids.merge(
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()).toString(),
            (Long) get(entry, "count"),
            Long::sum);
    }
    data.put("fluids", fluids);
    data.put("pins", ((List<?>) get(tracker, "pins")).size());
    data.put(
        "panel",
        List.of(get(tracker, "bx"), get(tracker, "by"), get(tracker, "bw"), get(tracker, "bh")));
    var orders = new ArrayList<Object>();
    for (var t : (List<?>) get(tracker, "pins")) {
      Planner.Plan order = (Planner.Plan) ((Map<?, ?>) get(tracker, "plans")).get(t);
      if (order != null) orders.add(List.of(order.goals, order.spent));
    }
    data.put("queue", orders);
    data.put("view", get(tracker, "view"));
    var plan = (Planner.Plan) get(tracker, "plan");
    if (plan != null) {
      data.put("need", plan.need);
      data.put("raw", plan.raw);
      data.put("taken", plan.taken);
      data.put("runs", plan.runs);
      data.put("goals", plan.goals);
      data.put("leftover", plan.leftover);
    }
    Files.writeString(
        Path.of(label + ".json"),
        new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(data));
    log(
        "STORE "
            + label
            + " mode="
            + data.get("mode")
            + " valid="
            + data.get("valid")
            + " active="
            + data.get("active")
            + " stacks="
            + stacks);
  }

  static void fixture(String op) {
    var server = m.getSingleplayerServer();
    var id = m.player.getUUID();
    server.execute(
        () -> {
          try {
            var player = server.getPlayerList().getPlayer(id);
            var level = player.serverLevel();
            if (!player.isCreative()) throw new IllegalStateException();
            if (op.startsWith("test-")) {
              ModFixture.run(player, base, op.substring(5));
            } else if (op.equals("resume")) {
              base = player.blockPosition();
            } else if (op.equals("prepare") || op.equals("field")) {
              base =
                  op.equals("field")
                      ? new BlockPos(397, 142, 0)
                      : player.blockPosition().offset(0, 12, 0);
              for (int i = -5; i < 18; i++)
                for (int j = -6; j <= 4; j++)
                  level.setBlockAndUpdate(
                      base.offset(i, -1, j), Blocks.STONE_BRICKS.defaultBlockState());
              player.teleportTo(base.getX() + .5, base.getY(), base.getZ() + .5);
              player.connection.teleport(base.getX() + .5, base.getY(), base.getZ() + .5, 180, 15);
              player.getInventory().clearContent();
              level.setBlock(
                  base.offset(0, 0, -3),
                  Blocks.CHEST
                      .defaultBlockState()
                      .setValue(ChestBlock.FACING, Direction.NORTH)
                      .setValue(ChestBlock.TYPE, ChestType.LEFT),
                  2);
              level.setBlock(
                  base.offset(1, 0, -3),
                  Blocks.CHEST
                      .defaultBlockState()
                      .setValue(ChestBlock.FACING, Direction.NORTH)
                      .setValue(ChestBlock.TYPE, ChestType.RIGHT),
                  2);
              level.setBlockAndUpdate(base.offset(-1, 0, -2), Blocks.BARREL.defaultBlockState());
              level.setBlockAndUpdate(
                  base.offset(2, 0, -2), Blocks.SHULKER_BOX.defaultBlockState());
              ((Container) level.getBlockEntity(base.offset(0, 0, -3)))
                  .setItem(0, new ItemStack(Items.OAK_PLANKS, 1));
              ((Container) level.getBlockEntity(base.offset(1, 0, -3)))
                  .setItem(0, new ItemStack(Items.OAK_PLANKS, 2));
              ((Container) level.getBlockEntity(base.offset(-1, 0, -2)))
                  .setItem(0, new ItemStack(Items.COBBLESTONE, 4));
              ((Container) level.getBlockEntity(base.offset(2, 0, -2)))
                  .setItem(0, new ItemStack(Items.IRON_INGOT, 1));
            } else if (op.equals("far") || op.equals("near")) {
              player.connection.teleport(
                  base.getX() + .5 + (op.equals("far") ? 12 : 0),
                  base.getY(),
                  base.getZ() + .5,
                  180,
                  15);
            } else if (op.equals("transfer")) {
              ((Container) level.getBlockEntity(base.offset(1, 0, -3))).setItem(0, ItemStack.EMPTY);
              player.getInventory().setItem(5, new ItemStack(Items.OAK_PLANKS, 2));
            } else if (op.equals("finish")) {
              player.getInventory().setItem(6, new ItemStack(Items.PISTON, 1));
            } else if (op.equals("break")) {
              level.removeBlock(base.offset(-1, 0, -2), false);
            } else {
              var pos =
                  switch (op) {
                    case "left" -> base.offset(0, 0, -3);
                    case "right" -> base.offset(1, 0, -3);
                    case "barrel" -> base.offset(-1, 0, -2);
                    case "box" -> base.offset(2, 0, -2);
                    default -> throw new IllegalArgumentException(op);
                  };
              var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
              log(
                  "OPEN "
                      + op
                      + " "
                      + player.gameMode.useItemOn(
                          player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit));
            }
          } catch (Throwable ex) {
            log("FAIL " + ex);
            ex.printStackTrace();
          }
        });
  }

  static void put(Object t, String key, Object value) throws Exception {
    var f = t.getClass().getDeclaredField(key);
    f.setAccessible(true);
    f.set(t, value);
  }

  static void bench72() throws Exception {
    var t = m.screen;
    String root = (String) get(t, "root");
    var items = (Map<String, ItemStack>) get(get(t, "c"), "items");
    var expanded = (Set<String>) get(t, "expanded");
    var old = new HashSet<>(expanded);
    StringBuilder out = new StringBuilder("nodes,iteration,solve_us,layout_us,gui_us\n");
    try {
      for (int size : new int[] {100, 500, 1000, 3000}) {
        Map<String, List<Planner.Recipe>> map = new HashMap<>();
        for (int i = 1; i <= size; i++) {
          String key = i == 1 ? root : "qa:node" + i;
          if (i > 1) items.put(key, new ItemStack(Items.IRON_INGOT));
          if (i * 2 > size) continue;
          var inputs = new ArrayList<Planner.Input>();
          for (int j = i * 2; j <= size && j < i * 2 + 2; j++)
            inputs.add(new Planner.Input("qa:node" + j, 1, j % 2, false));
          map.put(
              key,
              List.of(
                  new Planner.Recipe(
                      "qa:r" + i,
                      "Верстак",
                      "",
                      true,
                      inputs,
                      List.of(new Planner.Output(key, 1, 1)))));
        }
        var fake =
            new Planner.Book() {
              public List<Planner.Recipe> recipes(String k) {
                return map.getOrDefault(k, List.of());
              }

              public String preference(String k) {
                return null;
              }
            };
        for (int rep = 0; rep < 6; rep++) {
          long a = System.nanoTime();
          var plan = Planner.solve(fake, root, 1, Map.of());
          long b = System.nanoTime();
          put(t, "p", plan);
          for (String k : List.of("up", "down"))
            put(
                t,
                k,
                call(
                    Class.forName("dev.craftgraph.Layout72"), "edges", plan.links, k.equals("up")));
          ((Map) get(t, "summaryRows")).clear();
          var primary = (Map<String, String>) get(t, "primary");
          primary.clear();
          plan.need.keySet().forEach(k -> primary.put(plan.node(k), k));
          expanded.clear();
          expanded.addAll(plan.steps.keySet());
          call(t, "layout");
          call(t, "center");
          long c = System.nanoTime();
          var gg = new net.minecraft.client.gui.GuiGraphics(m, m.renderBuffers().bufferSource());
          t.render(gg, -8, -8, 0);
          gg.flush();
          long d = System.nanoTime();
          if (((Map) get(t, "cards")).size() != size || plan.links.size() != size - 1)
            throw new IllegalStateException("Tree size " + size);
          String line =
              size + "," + rep + "," + (b - a) / 1000 + "," + (c - b) / 1000 + "," + (d - c) / 1000;
          log("BENCH72 " + line);
          out.append(line).append("\n");
        }
      }
      Files.writeString(Path.of("bench72.csv"), out.toString());
    } finally {
      items.keySet().removeIf(k -> k.startsWith("qa:node"));
      expanded.clear();
      expanded.addAll(old);
      call(t, "rebuild");
      call(t, "center");
    }
  }

  static void dump() throws Exception {
    var t = m.screen;
    var plan = get(t, "p");
    var res = new LinkedHashMap<String, Object>();
    for (var f : plan.getClass().getFields()) res.put(f.getName(), f.get(plan));
    res.put("combined", get(t, "combined"));
    res.put("offsets", get(t, "offsets"));
    for (String key : List.of("zoom", "dx", "dy", "count")) res.put(key, get(t, key));
    if (Files.notExists(Path.of("legacy.flag")))
      for (String key : List.of("pins", "group", "dir")) res.put(key, get(get(t, "edit"), key));
    res.put("opts", get(get(Class.forName("dev.craftgraph.Profiles"), "data"), "options"));
    res.put("expanded", get(t, "expanded"));
    res.put("overrides", get(get(get(t, "c"), "project"), "overrides"));
    res.put("costs", get(get(t, "c"), "costs"));
    List<String> roots = new ArrayList<>();
    for (var tab : (List<?>) get(t, "tabs")) roots.add((String) get(tab, "root"));
    res.put("tabs", roots);
    res.put("cards", get(t, "cards"));
    res.put("incomplete", get(get(t, "c"), "incomplete"));
    Files.writeString(
        Path.of("plan.json"),
        new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(res));
    log("PLAN " + res.get("root"));
  }
}
