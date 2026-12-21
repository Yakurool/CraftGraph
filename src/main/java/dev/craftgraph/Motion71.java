package dev.craftgraph;

final class Motion71 {
  private final long[] last = new long[10];
  private final float[] phase = new float[10];

  int hover(int index, boolean over) {
    long now = Options.clock();
    float dt = Math.clamp((now - last[index]) / 135f, 0f, 1f);
    last[index] = now;
    float v =
        phase[index] =
            now == 0 || !Options.on("motion")
                ? (over ? 1 : 0)
                : Math.clamp(phase[index] + (over ? dt : -dt), 0f, 1f);
    return Math.round(100 * v * v * (3 - 2 * v));
  }
}
