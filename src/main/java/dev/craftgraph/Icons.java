package dev.craftgraph;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

final class Icons {
  private final Minecraft mc = Minecraft.getInstance();
  private final Catalog c;
  private final Map<String, Integer> colors = new HashMap<>();

  Icons(Catalog c) {
    this.c = c;
  }

  private TextureAtlasSprite sprite(String key) {
    var f = c.fluids.get(key);
    if (f != null)
      return mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
          .apply(IClientFluidTypeExtensions.of(f.getFluid()).getStillTexture(f));
    return mc.getItemRenderer()
        .getModel(c.items.get(key), mc.level, mc.player, 0)
        .getParticleIcon();
  }

  private int tint(String key) {
    var f = c.fluids.get(key);
    return f == null
        ? mc.getItemColors().getColor(c.items.get(key), 0)
        : IClientFluidTypeExtensions.of(f.getFluid()).getTintColor(f);
  }

  int color(String key) {
    if (c.extra.containsKey(c.representative(key))) return 0xff89aabd;
    return colors.computeIfAbsent(
        c.representative(key),
        k -> {
          try {
            var s = sprite(k);
            int t = tint(k);
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < s.contents().height(); y++)
              for (int x = 0; x < s.contents().width(); x++) {
                int p = s.getPixelRGBA(0, x, y);
                if ((p >>> 24) < 64) continue;
                r += p & 255;
                g += (p >> 8) & 255;
                b += (p >> 16) & 255;
                n++;
              }
            if (n > 0)
              return 0xff000000
                  | (int) (r * ((t >> 16) & 255) / 255 / n) << 16
                  | (int) (g * ((t >> 8) & 255) / 255 / n) << 8
                  | (int) (b * (t & 255) / 255 / n);
          } catch (RuntimeException ignored) {
          }
          return 0xff89aabd;
        });
  }

  void draw(GuiGraphics g, String key, int x, int y) {
    List<String> options = c.options(key);
    if (!options.isEmpty())
      key = options.get((int) ((System.currentTimeMillis() / 1400) % options.size()));
    if (c.extra.containsKey(key)) {
      try {
        c.extra.get(key).draw().at(g, x, y);
      } catch (RuntimeException | LinkageError e) {
        g.drawString(mc.font, "?", x + 5, y + 4, 0xffedc571);
      }
    } else if (c.items.containsKey(key)) g.renderItem(c.items.get(key), x, y);
    else if (c.fluids.containsKey(key)) {
      int t = tint(key);
      g.blit(
          x,
          y,
          0,
          16,
          16,
          sprite(key),
          ((t >> 16) & 255) / 255f,
          ((t >> 8) & 255) / 255f,
          (t & 255) / 255f,
          1);
    } else g.drawString(mc.font, "?", x + 5, y + 4, 0xffedc571);
  }
}
