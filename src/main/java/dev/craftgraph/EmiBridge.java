package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.*;
import dev.emi.emi.screen.WidgetGroup;
import dev.emi.emi.widget.*;
import java.util.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

final class EmiBridge {
  // Replace both native buttons in place, without touching EMI's BoM or favourites.
  private static class Marker extends Widget {
    final Bounds bounds;
    final boolean star;

    Marker(Bounds b, boolean star) {
      bounds = b;
      this.star = star;
    }

    public Bounds getBounds() {
      return bounds;
    }

    public void render(net.minecraft.client.gui.GuiGraphics g, int x, int y, float dt) {}
  }

  static Client.Action inventory74() {
    if (dev.emi.emi.screen.EmiScreenManager.isDisabled()) return null;
    var tree = dev.emi.emi.screen.EmiScreenManager.tree;
    if (tree != null && tree.visible && tree.getX() > 0)
      return new Client.Action(tree.getX(), tree.getY(), tree.getWidth(), tree.getHeight());
    var search = dev.emi.emi.screen.EmiScreenManager.search;
    if (search != null && search.visible && search.getX() > 18)
      return new Client.Action(search.getX() - 18, search.getY(), 16, 16);
    return null;
  }

  static void buttons(Screen s, List<Client.Action> actions) {
    for (Object obj : (List<?>) Client.field(s, "currentPage")) {
      WidgetGroup group = (WidgetGroup) obj;
      if (group.recipe == null
          || group.recipe.getCategory() == VanillaEmiRecipeCategories.INFO
          || Catalog.info(group.recipe.getCategory().getId())
          || (group.recipe.getClass().getName().startsWith("com.yanny.ali.")
              && !group.recipe.getClass().getName().endsWith(".EmiBlockLoot"))
          || group.recipe.getOutputs().isEmpty()) continue;
      boolean hasTree = false, hasStar = false;
      for (int i = 0; i < group.widgets.size(); i++) {
        Widget w = group.widgets.get(i);
        if (w instanceof RecipeTreeButtonWidget || w instanceof RecipeDefaultButtonWidget) {
          w = new Marker(w.getBounds(), w instanceof RecipeDefaultButtonWidget);
          group.widgets.set(i, w);
        }
        if (w instanceof Marker m) {
          hasTree |= !m.star;
          hasStar |= m.star;
          actions.add(
              new Client.Action(
                  group.x() + m.bounds.x(),
                  group.y() + m.bounds.y(),
                  m.star,
                  c -> convert(c, group.recipe),
                  group.recipe,
                  12,
                  12));
        }
      }
      if (!hasStar)
        actions.add(
            new Client.Action(
                group.x() - 16,
                group.y() + 14,
                true,
                c -> convert(c, group.recipe),
                group.recipe,
                12,
                12));
      if (!hasTree)
        actions.add(
            new Client.Action(group.x() - 16, group.y(), false, c -> convert(c, group.recipe)));
    }
  }

  static void find(Catalog c, String k, List<Recipe> found) {
    if (c.extra.containsKey(k)) return;
    FluidStack fluid = c.fluids.get(k);
    EmiStack target =
        fluid == null
            ? EmiStack.of(c.items.get(k))
            : EmiStack.of(fluid.getFluid(), fluid.getComponentsPatch(), fluid.getAmount());
    for (EmiRecipe r : EmiApi.getRecipeManager().getRecipesByOutput(target))
      c.safe(() -> found.add(convert(c, r, k)));
  }

  static String key(Catalog c, EmiStack s) {
    if (s.isEmpty()) return "";
    if (s.getKey() instanceof Fluid f)
      return c.fluid(
          new FluidStack(
              f.builtInRegistryHolder(),
              (int) Math.max(1, s.getAmount()),
              s.getComponentChanges()));
    return c.item(s.getItemStack());
  }

  static Recipe convert(Catalog c, EmiRecipe recipe) {
    return convert(c, recipe, null);
  }

  static Recipe convert(Catalog c, EmiRecipe recipe, String want) {
    if (World73.group(recipe.getCategory().getId())
        || recipe.getClass().getName().endsWith(".EmiBlockLoot"))
      return World73.from(
          c,
          (net.minecraft.world.level.block.Block) Client.field(recipe, "block"),
          recipe.getOutputs().stream().map(s -> s.getItemStack()).toList(),
          want);
    if (recipe.getClass().getName().startsWith("com.yanny.ali.")
        || recipe.getCategory() == VanillaEmiRecipeCategories.INFO
        || Catalog.info(recipe.getCategory().getId())) return null;
    Object backing = Diagram.arsBacking(recipe.getBackingRecipe(), recipe);
    Recipe assembly = CreateData.assembly(c, backing);
    if (assembly != null) return assembly;
    Recipe crafting = c.crafting(backing);
    if (crafting != null) return crafting;
    var category = recipe.getCategory();
    String station =
        EmiApi.getRecipeManager().getWorkstations(category).stream()
            .flatMap(i -> i.getEmiStacks().stream())
            .map(s -> key(c, s))
            .filter(s -> !s.isEmpty())
            .findFirst()
            .orElse("");
    Recipe machine = Industry.readMachine(c, backing, station, category.getName().getString());
    if (machine != null) return machine;
    List<Input> ins = new ArrayList<>();
    List<Output> outs = new ArrayList<>();
    int outputIndex = 0;
    for (var s : recipe.getOutputs()) {
      String k = key(c, s);
      if (!k.isEmpty())
        outs.add(
            new Output(
                k,
                Math.max(1, s.getAmount()),
                Catalog.chance(backing, outputIndex++, s.getChance())));
    }
    if (outs.isEmpty()) return null;
    int cell = 0;
    for (boolean tool : new boolean[] {false, true})
      for (var ing : tool ? recipe.getCatalysts() : recipe.getInputs()) {
        int pos = cell++;
        if (ing.isEmpty()) continue;
        var stacks = ing.getEmiStacks();
        String k = c.group(stacks.stream().map(s -> key(c, s)).toList());
        if (k.isEmpty()) {
          c.incomplete = true;
          return null;
        }
        String remainder = c.group(stacks.stream().map(s -> key(c, s.getRemainder())).toList());
        boolean reusable = tool || k.equals(remainder);
        ins.add(new Input(k, Math.max(1, ing.getAmount()), pos, reusable));
        if (!reusable
            && !remainder.isEmpty()
            && stacks.stream().noneMatch(s -> s.getRemainder().isEmpty()))
          outs.add(new Output(remainder, Math.max(1, stacks.get(0).getRemainder().getAmount()), 1));
      }
    Diagram.chamber(c, category.getId().toString(), backing, ins);
    Recipe result =
        c.build(
            recipe.getId(),
            World73.interaction(category.getId().toString())
                ? "Взаимодействие с миром"
                : category.getName().getString(),
            station,
            recipe instanceof EmiCraftingRecipe && cell <= 9,
            ins,
            outs);
    Diagram.registerSource(c, result, category.getId().toString(), backing);
    if (result != null && !result.grid())
      c.layouts.put(
          result.outputs(),
          () -> {
            List<Diagram.Point> ip = new ArrayList<>(Collections.nCopies(ins.size(), null)),
                op = new ArrayList<>(Collections.nCopies(outs.size(), null));
            try {
              var group =
                  new WidgetGroup(
                      recipe, 0, 0, recipe.getDisplayWidth(), recipe.getDisplayHeight());
              recipe.addWidgets(group);
              for (var widget : group.widgets)
                if (widget instanceof SlotWidget slot) {
                  var b = slot.getBounds();
                  var p = new Diagram.Point(b.x() + b.width() / 2, b.y() + b.height() / 2);
                  String k =
                      c.group(slot.getStack().getEmiStacks().stream().map(s -> key(c, s)).toList());
                  boolean used = false;
                  for (int i = 0; i < ins.size(); i++)
                    if (ip.get(i) == null && ins.get(i).key().equals(k)) {
                      ip.set(i, p);
                      used = true;
                      break;
                    }
                  if (!used)
                    for (int i = 0; i < outs.size(); i++)
                      if (op.get(i) == null && outs.get(i).key().equals(k)) {
                        op.set(i, p);
                        break;
                      }
                }
            } catch (RuntimeException | LinkageError ignored) {
            }
            return Diagram.of(c, result, category.getId().toString(), backing, ip, op);
          });
    return result;
  }
}
