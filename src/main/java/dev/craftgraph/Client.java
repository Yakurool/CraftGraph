package dev.craftgraph;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.*;

@net.neoforged.fml.common.EventBusSubscriber(modid = "craftgraph", value = Dist.CLIENT)
public final class Client {
  static final org.slf4j.Logger LOG = LogUtils.getLogger();
  static final boolean jei = ModList.get().isLoaded("jei"), emi = ModList.get().isLoaded("emi");
  static final Minecraft mc = Minecraft.getInstance();

  interface Factory {
    Planner.Recipe read(Catalog c);
  }

  static final Map<Object, List<String>> stars74 = new WeakHashMap<>();

  static void open74(Screen parent) {
    TreeScreen t = Session73.resume(new TreeScreen(parent, new Catalog(), "", null));
    if (t.root.isEmpty()) {
      t.root =
          t.c.item(
              new net.minecraft.world.item.ItemStack(
                  net.minecraft.world.item.Items.CRAFTING_TABLE));
      t.landing74 = true;
    }
    mc.setScreen(t);
  }

  record Action(
      int x, int y, boolean star, Factory factory, Object identity, int width, int height) {
    Action(int x, int y, boolean star, Factory factory) {
      this(x, y, star, factory, null, 12, 12);
    }

    Action(int x, int y, int w, int h) {
      this(x, y, false, null, null, w, h);
    }

    boolean favorite74() {
      if (!star || identity == null) return false;
      var pair =
          stars74.computeIfAbsent(
              identity,
              k -> {
                try {
                  var r = factory.read(new Catalog());
                  if (r != null && !r.outputs().isEmpty())
                    return List.of(r.outputs().getFirst().key(), r.id());
                } catch (RuntimeException | LinkageError ignored) {
                }
                return List.of();
              });
      return pair.size() == 2 && pair.get(1).equals(Profiles.values().get(pair.get(0)));
    }

    boolean hit(double mx, double my) {
      return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    void use(Screen parent) {
      try {
        if (factory == null) {
          open74(parent);
          return;
        }
        Catalog c = new Catalog();
        Planner.Recipe recipe = factory.read(c);
        if (recipe == null) {
          message("Для этого рецепта нет доступных выходов");
          return;
        }
        c.pinned.put(recipe.id(), recipe);
        String root = recipe.outputs().get(0).key();
        if (star) {
          if (c.locked(recipe) != null) {
            message("Рецепт закрыт");
            return;
          }
          boolean clear = recipe.id().equals(Profiles.values().get(root));
          Profiles.choose(root, clear ? null : recipe.id());
          var current = Session73.live != null ? Session73.live : Tracker.target;
          if (current != null) {
            for (var tab : current.tabs) if (tab.root.equals(root)) tab.initial = null;
            current.c.project.overrides.remove(root);
            if (current.amount != null) current.rebuild();
            Session73.save(current);
          }
          message((clear ? "Выбор снят • " : "Выбран рецепт • ") + c.name(root));
        } else {
          if (c.locked(recipe) == null) Profiles.choose(root, recipe.id());
          mc.setScreen(Session73.resume(new TreeScreen(parent, c, root, recipe)));
        }
      } catch (RuntimeException | LinkageError e) {
        LOG.error("CraftGraph open", e);
        message("Не удалось прочитать рецепт. Подробности в журнале.");
      }
    }

    void draw(GuiGraphics g, boolean over) {
      B2.plate(
          g,
          x,
          y,
          width,
          height,
          2,
          over ? TreeScreen.TEAL : TreeScreen.EDGE,
          over ? B2.active : TreeScreen.PAPER);
      g.pose().pushPose();
      g.pose().translate(x + (width - 10) / 2, y + (height - 10) / 2, 1);
      g.pose().scale(.75f, .75f, 1);
      B2.icon(
          g,
          star ? 17 : 15,
          0,
          0,
          star ? (favorite74() ? TreeScreen.GOLD : TreeScreen.MUTED) : TreeScreen.TEAL);
      g.pose().popPose();
    }
  }

  static void message(String msg) {
    if (mc.player != null)
      mc.player.displayClientMessage(Component.literal("CraftGraph • " + msg), false);
  }

  @SubscribeEvent
  public static void login(ClientPlayerNetworkEvent.LoggingIn e) {
    B2.refresh();
    stars74.clear();
    Profiles.migrate74();
    if (!jei && !emi)
      e.getPlayer()
          .displayClientMessage(
              Component.literal("CraftGraph • Установите JEI или EMI для просмотра дерева."),
              false);
  }

  static Object field(Object o, String name) {
    try {
      var f = o.getClass().getDeclaredField(name);
      f.setAccessible(true);
      return f.get(o);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  static boolean warned;

  static List<Action> actions(Screen s) {
    List<Action> result = new ArrayList<>();
    try {
      if (s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
          && Options.on("inventoryButton")) {
        Action button = emi ? EmiBridge.inventory74() : null;
        if (button == null && jei) button = JeiBridge.inventory74();
        if (button != null) result.add(button);
      }
      if (emi && s.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen"))
        EmiBridge.buttons(s, result);
      if (jei && s.getClass().getName().equals("mezz.jei.gui.recipes.RecipesGui"))
        JeiBridge.buttons(s, result);
    } catch (RuntimeException | LinkageError e) {
      if (!warned) LOG.error("CraftGraph viewer layout unavailable", e);
      warned = true;
    }
    return result;
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void render(ScreenEvent.Render.Post e) {
    var g = e.getGuiGraphics();
    for (Action a : actions(e.getScreen())) {
      boolean over = a.hit(e.getMouseX(), e.getMouseY());
      g.pose().pushPose();
      g.pose().translate(0, 0, 320);
      a.draw(g, over);
      if (over)
        g.renderTooltip(
            mc.font,
            Component.literal(
                a.star
                    ? (a.favorite74()
                        ? "CraftGraph • Снять выбор"
                        : "CraftGraph • Выбрать основным")
                    : "CraftGraph • Открыть дерево"),
            e.getMouseX(),
            e.getMouseY());
      g.pose().popPose();
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
    for (Action a : actions(e.getScreen()))
      if (a.hit(e.getMouseX(), e.getMouseY())) {
        e.setCanceled(true);
        if (e.getButton() == 0) a.use(e.getScreen());
        return;
      }
  }
}
