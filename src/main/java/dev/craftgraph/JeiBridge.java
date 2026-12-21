package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

@JeiPlugin
public final class JeiBridge implements IModPlugin {
  static IJeiRuntime runtime;

  @Override
  public ResourceLocation getPluginUid() {
    return ResourceLocation.fromNamespaceAndPath("craftgraph", "jei");
  }

  @Override
  public void onRuntimeAvailable(IJeiRuntime r) {
    runtime = r;
  }

  @Override
  public void onRuntimeUnavailable() {
    runtime = null;
  }

  static Client.Action inventory74() {
    if (runtime == null) return null;
    var overlay = runtime.getIngredientListOverlay();
    if (!overlay.isListDisplayed()) return null;
    if (Client.field(overlay, "searchField") instanceof mezz.jei.gui.input.GuiTextFieldFilter box
        && box.visible
        && box.getWidth() > 1
        && box.getX() > 18)
      return new Client.Action(box.getX() - 18, box.getY() + (box.getHeight() - 16) / 2, 16, 16);
    return null;
  }

  static void buttons(Screen s, List<Client.Action> buttons) {
    for (var layout : ((mezz.jei.gui.recipes.RecipesGui) s).getVisibleRecipeLayouts()) {
      if (!World73.blockCat(layout.getRecipeCategory())
          && (layout.getRecipeCategory().getClass().getName().startsWith("com.yanny.ali.")
              || Catalog.info(layout.getRecipeCategory().getRecipeType().getUid()))) continue;
      if (!World73.blockCat(layout.getRecipeCategory())
          && layout.getRecipeSlotsView().getSlotViews(RecipeIngredientRole.OUTPUT).isEmpty())
        continue;
      var rect = layout.getRectWithBorder();
      buttons.add(
          new Client.Action(
              Math.max(0, rect.getX() - 13), rect.getY() + 1, false, c -> convert(c, layout)));
      buttons.add(
          new Client.Action(
              Math.max(0, rect.getX() - 13),
              rect.getY() + 14,
              true,
              c -> convert(c, layout),
              layout,
              12,
              12));
    }
  }

  private static <T> String custom(Catalog c, mezz.jei.api.ingredients.ITypedIngredient<T> typed) {
    var mgr = runtime.getIngredientManager();
    var helper = mgr.getIngredientHelper(typed.getType());
    T o = typed.getIngredient();
    if (!helper.isValidIngredient(o)) return "";
    Object uid = helper.getUid(o, mezz.jei.api.ingredients.subtypes.UidContext.Recipe);
    String key = "custom/" + o.getClass().getName() + "/" + uid;
    var renderer = mgr.getIngredientRenderer(typed.getType());
    c.extra.putIfAbsent(
        key,
        new Catalog.Extra(
            helper.getDisplayName(o), typed, (g, x, y) -> renderer.render(g, o, x, y)));
    return key;
  }

  static void find(Catalog c, String key, List<Recipe> found) {
    if (runtime == null) return;
    var mgr = runtime.getRecipeManager();
    var factory = runtime.getJeiHelpers().getFocusFactory();
    IFocus<?> focus =
        c.extra.containsKey(key)
            ? factory.createFocus(
                RecipeIngredientRole.OUTPUT,
                (mezz.jei.api.ingredients.ITypedIngredient<?>) c.extra.get(key).ingredient())
            : c.items.containsKey(key)
                ? factory.createFocus(
                    RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, c.items.get(key))
                : factory.createFocus(
                    RecipeIngredientRole.OUTPUT, NeoForgeTypes.FLUID_STACK, c.fluids.get(key));
    mgr.createRecipeCategoryLookup()
        .limitFocus(List.of(focus))
        .get()
        .forEach(cat -> c.safe(() -> lookup(c, cat, focus, found, key)));
  }

  private static <T> void lookup(
      Catalog c, IRecipeCategory<T> cat, IFocus<?> focus, List<Recipe> found, String key) {
    var mgr = runtime.getRecipeManager();
    if (!World73.blockCat(cat)
        && (cat.getClass().getName().startsWith("com.yanny.ali.")
            || Catalog.info(cat.getRecipeType().getUid()))) return;
    var empty = runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
    mgr.createRecipeLookup(cat.getRecipeType())
        .limitFocus(List.of(focus))
        .get()
        .forEach(
            raw ->
                c.safe(
                    () -> {
                      if (World73.blockCat(cat) || World73.group(cat.getRecipeType().getUid())) {
                        found.add(World73.jei(c, raw, key));
                        return;
                      }
                      Recipe normal = c.crafting(raw);
                      if (normal != null) found.add(normal);
                      else
                        mgr.createRecipeLayoutDrawable(cat, raw, empty)
                            .ifPresent(l -> found.add(convert(c, l)));
                    }));
  }

  static <T> Recipe convert(Catalog c, IRecipeLayoutDrawable<T> layout) {
    T raw = layout.getRecipe();
    if (World73.blockCat(layout.getRecipeCategory())
        || World73.group(layout.getRecipeCategory().getRecipeType().getUid()))
      return World73.jei(c, raw, null);
    Recipe assembly = CreateData.assembly(c, raw);
    if (assembly != null) return assembly;
    Recipe normal = c.crafting(raw);
    if (normal != null) return normal;
    IRecipeCategory<T> cat = layout.getRecipeCategory();
    String station =
        runtime
            .getRecipeManager()
            .createRecipeCatalystLookup(cat.getRecipeType())
            .getItemStack()
            .findFirst()
            .map(c::item)
            .orElse("");
    Recipe machine = Industry.readMachine(c, raw, station, cat.getTitle().getString());
    if (machine != null) return machine;
    List<Input> ins = new ArrayList<>();
    List<Output> outs = new ArrayList<>();
    List<Diagram.Point> ip = new ArrayList<>(), op = new ArrayList<>();
    int cell = 0, itemOut = 0;
    for (var slot : layout.getRecipeSlotsView().getSlotViews()) {
      var role = slot.getRole();
      if (role == RecipeIngredientRole.RENDER_ONLY) continue;
      List<String> keys = new ArrayList<>();
      long n = 1;
      for (var ingredient : slot.getAllIngredients().toList()) {
        Object o = ingredient.getIngredient();
        if (o instanceof ItemStack stack && !stack.isEmpty()) {
          keys.add(c.item(stack));
          n = stack.getCount();
        } else if (o instanceof FluidStack fluid && !fluid.isEmpty()) {
          keys.add(c.fluid(fluid));
          n = fluid.getAmount();
        } else if (o != null) {
          var k = custom(c, ingredient);
          if (!k.isEmpty()) {
            keys.add(k);
            try {
              n = Math.max(1, Industry.amount(o, "getAmount"));
            } catch (ReflectiveOperationException ignored) {
            }
          }
        }
      }
      if (keys.isEmpty() && !slot.isEmpty()) {
        c.failures++;
        c.incomplete = true;
        return null;
      }
      if (!keys.isEmpty()) {
        Diagram.Point point = null;
        if (slot instanceof mezz.jei.api.gui.ingredient.IRecipeSlotDrawable drawable) {
          var rect = drawable.getRect();
          point = new Diagram.Point(rect.getX(), rect.getY());
        }
        (role == RecipeIngredientRole.OUTPUT ? op : ip).add(point);
      }
      if (role == RecipeIngredientRole.OUTPUT) {
        if (keys.isEmpty()) continue;
        String k = c.group(keys);
        double chance = c.fluids.containsKey(k) ? 1 : Catalog.chance(raw, itemOut++, 1);
        outs.add(new Output(k, n, chance));
      } else {
        if (!keys.isEmpty())
          ins.add(new Input(c.group(keys), n, cell, role == RecipeIngredientRole.CATALYST));
        cell++;
      }
    }
    CreateData.volumes(c, raw, ins, outs);
    boolean grid = cat.getRecipeType().getUid().getPath().equals("crafting") && cell <= 9;
    Diagram.chamber(c, cat.getRecipeType().getUid().toString(), raw, ins);
    Recipe result =
        c.build(
            cat.getRegistryName(raw),
            World73.interaction(cat.getRecipeType().getUid().toString())
                ? "Взаимодействие с миром"
                : cat.getTitle().getString(),
            station,
            grid,
            ins,
            outs);
    Diagram.registerSource(c, result, cat.getRecipeType().getUid().toString(), raw);
    if (result != null && !grid)
      c.layouts.put(
          result.outputs(),
          () -> Diagram.of(c, result, cat.getRecipeType().getUid().toString(), raw, ip, op));
    return result;
  }
}
