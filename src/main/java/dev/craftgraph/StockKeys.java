package dev.craftgraph;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

@EventBusSubscriber(modid = "craftgraph", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StockKeys {
  static final KeyMapping options = new KeyMapping("key.craftgraph.stock", -1, "CraftGraph");

  static final KeyMapping interact = new KeyMapping("key.craftgraph.interact", 342, "CraftGraph"),
      toggle = new KeyMapping("key.craftgraph.toggle", -1, "CraftGraph");

  @SubscribeEvent
  public static void register(RegisterKeyMappingsEvent e) {
    e.register(options);
    e.register(interact);
    e.register(toggle);
  }
}
