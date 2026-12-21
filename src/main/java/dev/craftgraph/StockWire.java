package dev.craftgraph;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// The common registration never loads a client class on a server.
final class StockWire {
  static final int OFF = 0, MANUAL = 1, AUTO = 2, TOGGLE = 3, RESET = 4, REFRESH = 5, PRIORITY = 6;
  static volatile Consumer<String> receiver = x -> {};

  record Request(int action, int menu) implements CustomPacketPayload {
    static final Type<Request> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath("craftgraph", "supplies_request"));
    static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
        StreamCodec.of(
            (b, r) -> {
              b.writeByte(r.action);
              b.writeVarInt(r.menu);
            },
            b -> new Request(b.readUnsignedByte(), b.readVarInt()));

    public Type<Request> type() {
      return TYPE;
    }
  }

  record Report(String json) implements CustomPacketPayload {
    static final Type<Report> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath("craftgraph", "supplies_report"));
    static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC =
        StreamCodec.of((b, r) -> b.writeUtf(r.json, 100000), b -> new Report(b.readUtf(100000)));

    public Type<Report> type() {
      return TYPE;
    }
  }

  static void register(RegisterPayloadHandlersEvent e) {
    var r = e.registrar("2").optional();
    r.playToServer(
        Request.TYPE,
        Request.CODEC,
        (p, ctx) -> {
          if (ctx.player() instanceof ServerPlayer player) StockServer.request(player, p);
        });
    r.playToClient(Report.TYPE, Report.CODEC, (p, ctx) -> receiver.accept(p.json));
  }
}
