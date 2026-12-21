package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import dev.craftgraph.Planner.Recipe;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.FluidStack;

// These are optional mods. Read only data attached to the recipe supplied by the viewer.
final class CreateData {
  private static Object read(Object o, String name) throws ReflectiveOperationException {
    return o.getClass().getMethod(name).invoke(o);
  }

  private static String ingredient(Catalog c, Ingredient i) {
    String k = c.group(Arrays.stream(i.getItems()).map(c::item).toList());
    if (k.isEmpty()) throw new IllegalArgumentException("Empty ingredient");
    return k;
  }

  private static List<Input> fluids(Catalog c, Object r, int loops, int start)
      throws ReflectiveOperationException {
    List<Input> fluids = new ArrayList<>();
    for (Object f : (List<?>) read(r, "getFluidIngredients")) {
      var sized = (net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient) f;
      long n = sized.amount();
      String key = c.group(Arrays.stream(sized.getFluids()).map(c::fluid).toList());
      if (key.isEmpty()) throw new IllegalArgumentException("Empty fluid");
      fluids.add(new Input(key, Math.multiplyExact(n, loops), start + fluids.size(), false));
    }
    return fluids;
  }

  private static boolean kept(Object step) throws ReflectiveOperationException {
    try {
      return (boolean) read(step, "shouldKeepHeldItem");
    } catch (NoSuchMethodException e) {
      return false;
    }
  }

  private static boolean wears(Ingredient i) {
    var stacks = i.getItems();
    return stacks.length > 0 && Arrays.stream(stacks).allMatch(ItemStack::isDamageableItem);
  }

  static boolean kubeTool(Object r, int cell, ItemStack[] list) {
    if (!r.getClass().getName().startsWith("dev.latvian.mods.kubejs.recipe.special.")) return false;
    try {
      for (Object action : (List<?>) read(r, "kjs$getIngredientActions")) {
        var test = action.getClass().getMethod("checkFilter", int.class, ItemStack.class);
        boolean matches = true;
        for (var s : list) if (!(boolean) test.invoke(action, cell, s)) matches = false;
        if (matches)
          return Set.of("KeepAction", "DamageAction").contains(action.getClass().getSimpleName());
      }
    } catch (ReflectiveOperationException | RuntimeException ignored) {
    }
    return false;
  }

  static Recipe assembly(Catalog c, Object raw) {
    if (!(raw instanceof net.minecraft.world.item.crafting.RecipeHolder<?> holder)) return null;
    raw = holder.value();
    if (!(raw instanceof net.minecraft.world.item.crafting.Recipe<?> recipe)
        || !raw.getClass().getName().endsWith(".sequenced.SequencedAssemblyRecipe")) return null;
    try {
      int loops = ((Number) read(raw, "getLoops")).intValue();
      List<Input> in = new ArrayList<>();
      List<Output> out = new ArrayList<>();
      in.add(new Input(ingredient(c, (Ingredient) read(raw, "getIngredient")), 1, 0, false));
      var stages = new ArrayList<Diagram.Stage>();
      boolean deploy = false, fill = false;
      for (Object stage : (List<?>) read(raw, "getSequence")) {
        int first = in.size();
        Object step = read(stage, "getRecipe");
        var ingredients = ((net.minecraft.world.item.crafting.Recipe<?>) step).getIngredients();
        // Index zero is the workpiece passed from one operation to the next.
        for (int j = 1; j < ingredients.size(); j++) {
          Ingredient part = ingredients.get(j);
          if (part.isEmpty()) continue;
          deploy = true;
          boolean tool = kept(step) || wears(part);
          in.add(new Input(ingredient(c, part), tool ? 1 : loops, in.size(), tool));
        }
        var liquids = fluids(c, step, loops, in.size());
        fill |= !liquids.isEmpty();
        in.addAll(liquids);
        var type = ((net.minecraft.world.item.crafting.Recipe<?>) step).getType();
        stages.add(
            new Diagram.Stage(
                String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(type)), first, in.size()));
      }
      var pool = (List<?>) raw.getClass().getField("resultPool").get(raw);
      double total = 0;
      for (Object result : pool) total += ((Number) read(result, "getChance")).doubleValue();
      for (Object result : pool) {
        ItemStack stack = (ItemStack) read(result, "getStack");
        if (stack.isEmpty()) continue;
        double weight = ((Number) read(result, "getChance")).doubleValue();
        out.add(new Output(c.item(stack), stack.getCount(), weight / total));
      }
      if (out.isEmpty() || loops < 1) throw new IllegalArgumentException("Invalid assembly");
      var icon =
          BuiltInRegistries.ITEM.get(
              ResourceLocation.fromNamespaceAndPath(
                  "create", deploy ? "deployer" : fill ? "spout" : "mechanical_press"));
      Recipe result =
          c.build(
              holder.id(),
              "Последовательная сборка • циклов за запуск ×" + loops,
              icon == null ? "" : c.item(icon.getDefaultInstance()),
              false,
              in,
              out);
      c.layouts.put(result.outputs(), () -> Diagram.assembly(c, result, stages, loops));
      return result;
    } catch (ReflectiveOperationException | RuntimeException e) {
      c.incomplete = true;
      Client.LOG.warn("CraftGraph: cannot read assembly {}", holder.id(), e);
      return null;
    }
  }

  // JEI can rescale the amount shown in tanks. Use the actual recipe volume.
  static void volumes(Catalog c, Object raw, List<Input> in, List<Output> out) {
    raw = Catalog.unwrap(raw);
    if (raw == null || !raw.getClass().getName().startsWith("com.simibubi.create.")) return;
    try {
      raw.getClass().getMethod("getFluidIngredients");
    } catch (NoSuchMethodException e) {
      return;
    }
    try {
      var fin = fluids(c, raw, 1, 0);
      var fout = (List<?>) read(raw, "getFluidResults");
      if (fin.isEmpty() && fout.isEmpty()) return;
      int x = 0, y = 0;
      for (int i = 0; i < in.size(); i++) {
        Input a = in.get(i);
        if (!c.fluids.containsKey(c.representative(a.key()))) continue;
        Input actual = fin.get(x++);
        in.set(i, new Input(actual.key(), actual.count(), a.cell(), a.tool()));
      }
      for (int i = 0; i < out.size(); i++) {
        Output a = out.get(i);
        if (!c.fluids.containsKey(c.representative(a.key()))) continue;
        FluidStack f = (FluidStack) fout.get(y++);
        out.set(i, new Output(c.fluid(f), f.getAmount(), a.chance()));
      }
      if (x != fin.size() || y != fout.size()) c.incomplete = true;
    } catch (ReflectiveOperationException | RuntimeException e) {
      c.incomplete = true;
    }
  }
}
