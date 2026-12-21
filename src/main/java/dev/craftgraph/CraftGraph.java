package dev.craftgraph;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("craftgraph")
public final class CraftGraph {
  public CraftGraph(IEventBus events) {
    events.addListener(StockWire::register);
  }
}
