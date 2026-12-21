package dev.craftgraph;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

final class StoreBatch implements Store.Sink {
  final DynamicOps<JsonElement> ops;
  final JsonArray stacks = new JsonArray();
  final Map<JsonElement, JsonArray> entries = new LinkedHashMap<>();
  int source, bytes, visits;
  boolean partial;

  StoreBatch(ServerPlayer player) {
    ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
  }

  public boolean room() {
    if (stacks.size() >= 2200 || bytes > 84000 || ++visits > 8192) {
      partial = true;
      return false;
    }
    return true;
  }

  public void item(ItemStack it, long count) {
    if (it == null || it.isEmpty() || count <= 0) return;
    try {
      var json =
          it.getComponentsPatch().isEmpty()
              ? new JsonPrimitive(BuiltInRegistries.ITEM.getKey(it.getItem()).toString())
              : ItemStack.CODEC.encodeStart(ops, it.copyWithCount(1)).getOrThrow();
      put(json, count, false);
    } catch (RuntimeException ex) {
      partial = true;
    }
  }

  public void fluid(FluidStack f, long count) {
    if (f == null || f.isEmpty() || count <= 0) return;
    try {
      var json =
          f.getComponentsPatch().isEmpty()
              ? new JsonPrimitive(BuiltInRegistries.FLUID.getKey(f.getFluid()).toString())
              : FluidStack.CODEC.encodeStart(ops, f.copyWithAmount(1)).getOrThrow();
      put(json, count, true);
    } catch (RuntimeException ex) {
      partial = true;
    }
  }

  void put(JsonElement key, long count, boolean fluid) {
    var id = new JsonArray();
    id.add(fluid);
    id.add(key);
    var row = entries.get(id);
    if (row != null) {
      row.set(1, new JsonPrimitive(Math.addExact(row.get(1).getAsLong(), count)));
      return;
    }
    int size = key.toString().length() + 34;
    if (size > 4096) {
      partial = true;
      return;
    }
    bytes += size;
    row = new JsonArray();
    row.add(source);
    row.add(count);
    row.add(fluid);
    row.add(key);
    stacks.add(row);
    entries.put(id, row);
  }
}
