package dev.craftgraph;

import com.mojang.math.Axis;
import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.fluids.FluidStack;

final class Machines {
  private record Animation(Object model, Method draw) {}

  private final Map<String, Optional<Animation>> cache = new HashMap<>();

  private Optional<Animation> create(String name, FluidStack fluid) {
    try {
      var cls = Class.forName("com.simibubi.create.compat.jei.category.animations.Animated" + name);
      Object model =
          name.startsWith("Press")
              ? cls.getConstructor(boolean.class).newInstance(false)
              : cls.getConstructor().newInstance();
      if (name.equals("Spout") && fluid != null)
        cls.getMethod("withFluids", List.class).invoke(model, List.of(fluid.copy()));
      if (name.equals("ItemDrain") && fluid != null)
        cls.getMethod("withFluid", FluidStack.class).invoke(model, fluid.copy());
      return Optional.of(
          new Animation(model, cls.getMethod("draw", GuiGraphics.class, int.class, int.class)));
    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
      return Optional.empty();
    }
  }

  void draw(
      TreeScreen t,
      GuiGraphics g,
      String key,
      String model,
      String liquid,
      int x,
      int y,
      String tip) {
    t.worldHit(x - 18, y - 18, 36, 36, null, tip, null, null);
    if (t.zoom < 1 || !Options.on("animate") || !Options.on("create") && !model.isEmpty()) {
      t.icons.draw(g, key, x - 8, y - 8);
      return;
    }
    if (!model.isEmpty()) {
      String id = model + "/" + liquid;
      var a = cache.computeIfAbsent(id, k -> create(model, t.c.fluids.get(liquid)));
      if (a.isPresent()) {
        var pose = g.pose();
        pose.pushPose();
        try {
          pose.translate(x - 8, y - 5, 0);
          float scale = model.equals("CrushingWheels") ? .45f : .61f;
          pose.scale(scale, scale, scale);
          a.get().draw.invoke(a.get().model, g, 0, 0);
          return;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
          cache.put(id, Optional.empty());
          Client.LOG.debug("CraftGraph machine {}", model, e);
        } finally {
          pose.popPose();
        }
      }
    }
    // Rotate the baked GUI model about its own centre; the vanilla item pass supplies Z=150.
    var pose = g.pose();
    pose.pushPose();
    try {
      pose.translate(x, y, 150);
      pose.scale(1.7f, 1.7f, 1.7f);
      pose.mulPose(Axis.YP.rotationDegrees((float) (23 * Math.sin(Options.time() * .0016))));
      pose.translate(0, 0, -150);
      t.icons.draw(g, key, -8, -8);
    } finally {
      pose.popPose();
    }
  }
}
