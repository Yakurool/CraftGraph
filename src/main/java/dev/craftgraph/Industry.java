package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.math.BigDecimal;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

// Isolate optional MI/MIEI classes. RecipeHolder is shared across JEI and EMI.
final class Industry {
  static final class Data {
    long ticks, eu;
    final List<String> stages = new ArrayList<>(), conditions = new ArrayList<>();
    final List<Costs.Cost> costs = new ArrayList<>();
    final Map<Integer, Double> wear = new HashMap<>();

    void cost(String type, String label, Number n, boolean out, String icon) {
      costs.add(new Costs.Cost(type, label, new BigDecimal(n.toString()), out, icon));
    }
  }

  static Object read(Object o, String name) throws ReflectiveOperationException {
    try {
      return o.getClass().getMethod(name).invoke(o);
    } catch (NoSuchMethodException e) {
      return o.getClass().getField(name).get(o);
    }
  }

  static long amount(Object o, String name) throws ReflectiveOperationException {
    return ((Number) read(o, name)).longValue();
  }

  static double probability(Object o) throws ReflectiveOperationException {
    return ((Number) read(o, "probability")).doubleValue();
  }

  static String lock(String stage) {
    String text =
        switch (stage) {
          case "ftb_team_dyson_started" -> "Начните проект Дайсона";
          case "ftb_team_dyson_50" -> "Проект Дайсона • 50 %";
          case "ftb_team_dyson_75" -> "Проект Дайсона • 75 %";
          case "ftb_team_dyson_100" -> "Проект Дайсона • 100 %";
          default -> "Нужен этап • " + stage;
        };
    try {
      Object stages = read(Minecraft.getInstance().player, "kjs$getStages");
      boolean access =
          (boolean)
              Class.forName("dev.latvian.mods.kubejs.stages.Stages")
                  .getMethod("has", String.class)
                  .invoke(stages, stage);
      return access ? null : text;
    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
      return "Нет данных о доступе • " + text;
    }
  }

  static Recipe readMachine(Catalog c, Object source, String station, String title) {
    if (!(source instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h)) return null;
    Object raw = h.value();
    if (!raw.getClass()
        .getName()
        .equals("aztech.modern_industrialization.machines.recipe.MachineRecipe")) return null;
    var in = new ArrayList<Input>();
    var out = new ArrayList<Output>();
    Data d = new Data();
    try {
      d.eu = amount(raw, "eu");
      d.ticks = amount(raw, "duration");
      for (Object condition : (List<?>) read(raw, "conditions")) {
        String kind = condition.getClass().getSimpleName();
        String icon = "";
        try {
          icon = c.item((ItemStack) read(condition, "icon"));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        switch (kind) {
          case "StageCondition" -> d.stages.add((String) read(condition, "stage"));
          case "NoEnergyCondition" -> d.eu = 0;
          case "ChrononCondition" ->
              d.cost("Хрононы", "Хрононы", amount(condition, "amount"), false, icon);
          case "SourceCondition" ->
              d.cost("Исток", "Исток", amount(condition, "amount"), false, icon);
          case "MatterCondition" ->
              d.cost(
                  "Материя",
                  "Материя • " + matter(read(condition, "matter").toString()),
                  (Number) read(condition, "amount"),
                  (boolean) read(condition, "output"),
                  icon);
          case "ChemicalCondition" ->
              d.cost(
                  "Химикаты",
                  "Химикат • " + read(condition, "chemical"),
                  amount(condition, "amount"),
                  (boolean) read(condition, "output"),
                  icon);
          case "PressureCondition" -> {
            d.cost("Воздух", "Воздух", amount(condition, "air"), false, icon);
            d.conditions.add("Давление " + read(condition, "pressure") + " бар");
          }
          case "StressCondition" ->
              d.conditions.add(
                  read(condition, "su") + " ед. нагрузки • " + read(condition, "rpm") + " об/мин");
          case "EfabUpgradeCondition" ->
              d.conditions.add("Улучшение EFAB • " + read(condition, "block"));
          default -> {
            List<Component> details = new ArrayList<>();
            try {
              condition
                  .getClass()
                  .getMethod("appendDescription", List.class)
                  .invoke(condition, details);
            } catch (ReflectiveOperationException ignored) {
            }
            if (details.isEmpty()) d.conditions.add(kind);
            else details.forEach(x -> d.conditions.add(x.getString()));
          }
        }
      }
      if (d.eu > 0) d.cost("Энергия", "Энергия EU", Math.multiplyExact(d.eu, d.ticks), false, "");
      for (boolean fluid : new boolean[] {false, true}) {
        for (Object part : (List<?>) read(raw, fluid ? "fluidInputs" : "itemInputs")) {
          long n = amount(part, "amount");
          String key =
              fluid
                  ? c.group(
                      ((List<?>) read(part, "getInputFluids"))
                          .stream().map(f -> c.fluid(new FluidStack((Fluid) f, 1))).toList())
                  : c.group(
                      Arrays.stream(((Ingredient) read(part, "ingredient")).getItems())
                          .map(c::item)
                          .toList());
          if (key.isEmpty()) throw new IllegalArgumentException("Empty MI input");
          double chance = probability(part);
          if (chance > 0 && chance < 1) d.wear.put(in.size(), chance);
          in.add(new Input(key, n, in.size(), chance == 0));
        }
        for (Object part : (List<?>) read(raw, fluid ? "fluidOutputs" : "itemOutputs")) {
          String key =
              fluid
                  ? c.fluid(new FluidStack((Fluid) read(part, "fluid"), 1))
                  : c.item((ItemStack) read(part, "getStack"));
          if (!key.isEmpty()) out.add(new Output(key, amount(part, "amount"), probability(part)));
        }
      }
      var r = c.build(h.id(), title, station, false, in, out);
      if (r == null) return null;
      c.industry.put(r.id(), d);
      c.costs.put(r.id(), d.costs);
      c.layouts.put(r.outputs(), () -> Diagram.industry(c, r, d));
      return r;
    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
      c.incomplete = true;
      Client.LOG.warn("CraftGraph MI {}", h.id(), e);
      // Do not fall back to a visible ingredient list if an access condition failed to decode.
      throw new IllegalStateException("Данные MI недоступны", e);
    }
  }

  static String matter(String k) {
    return switch (k) {
      case "metallic" -> "металлы";
      case "quantum" -> "квантовая";
      case "paradox" -> "парадокс";
      case "precious" -> "драгоценная";
      case "earth" -> "земля";
      case "ender" -> "Край";
      case "organic" -> "органика";
      case "living" -> "живая";
      case "refractory" -> "огнеупорная";
      case "nether" -> "Незер";
      default -> k;
    };
  }
}
