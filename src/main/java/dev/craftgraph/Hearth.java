package dev.craftgraph;

import net.minecraft.client.gui.GuiGraphics;

/** Authored pixel frames. Heat keeps the same colours across interface themes. */
final class Hearth {
  private static final int[] heat = {0, 0xff84251d, 0xffe14219, 0xffff8524, 0xffffd441, 0xfffff6b2};
  private static final String[][] sprites = {
    {
      ".......2.....",
      "......22.....",
      ".....232.....",
      ".....232..2..",
      "..2.23322....",
      "..2223432.2..",
      ".2323343222..",
      ".23344333232.",
      "1233445433321",
      "1234455444321",
      ".12345554431.",
      ".12345554321.",
      "..123444321..",
      "....12221...."
    },
    {
      "......2......",
      "...3..22.....",
      "......232....",
      ".....2332....",
      "..2.22332..2.",
      "..2223432.22.",
      "..2333442232.",
      ".22344333332.",
      ".233445433321",
      "1234455544321",
      "123345554321.",
      ".12345554321.",
      "..123444321..",
      "....12221...."
    },
    {
      ".....2.......",
      ".....22..3...",
      ".....232.....",
      "..2..2332....",
      "..2223332.2..",
      "..232343222..",
      ".23334432332.",
      ".23344433332.",
      "1233454433321",
      "1234555444321",
      ".12345555431.",
      ".12345554321.",
      "..123444321..",
      "....12221...."
    },
    {
      ".............",
      "......2...3..",
      "...2..22.....",
      ".....2232....",
      ".2...2332....",
      ".22.23332.2..",
      ".2323343222..",
      ".23334333232.",
      "1233444433321",
      "1234455444321",
      ".12345555431.",
      ".12345554321.",
      "..123444321..",
      "....12221...."
    }
  };

  static void draw(GuiGraphics g, int cx, int bottom) {
    int frame = (int) ((Options.time() / 115) % 6);
    String[] sprite = sprites[frame <= 3 ? frame : 6 - frame];
    int x = cx - 6, y = bottom - sprite.length;
    for (int j = 0; j < sprite.length; j++) {
      String row = sprite[j];
      for (int i = 0; i < row.length(); ) {
        char pixel = row.charAt(i);
        int start = i++;
        while (i < row.length() && row.charAt(i) == pixel) i++;
        if (pixel != '.') g.fill(x + start, y + j, x + i, y + j + 1, heat[pixel - '0']);
      }
    }
  }
}
