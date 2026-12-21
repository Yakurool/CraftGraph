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

  record Action(int x, int y, boolean star, Factory factory) {
    boolean hit(double mx, double my) {
      return mx >= x && mx < x + 12 && my >= y && my < y + 12;
    }

    void use(Screen parent) {
      try {
        Catalog c = new Catalog();
        Planner.Recipe recipe = factory.read(c);
        if (recipe == null) {
          message("Для этого рецепта нет доступных выходов");
          return;
        }
        c.pinned.put(recipe.id(), recipe);
        String root = recipe.outputs().get(0).key();
        if (star) {
          Profiles.choose(root, recipe.id());
          message("Выбран рецепт • " + c.name(root));
        } else {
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
          12,
          12,
          2,
          over ? TreeScreen.TEAL : TreeScreen.EDGE,
          over ? B2.active : TreeScreen.PAPER);
      g.pose().pushPose();
      g.pose().translate(x + 1, y + 1, 1);
      g.pose().scale(.75f, .75f, 1);
      B2.icon(g, star ? 17 : 15, 0, 0, star ? TreeScreen.GOLD : TreeScreen.TEAL);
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

  @SubscribeEvent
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
                a.star ? "CraftGraph • Предпочитать рецепт" : "CraftGraph • Открыть дерево"),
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
