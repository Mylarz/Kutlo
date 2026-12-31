package studio.pulse;

final class TrackTime {
  static int nearest(long[] times, long t) {
    int i = java.util.Arrays.binarySearch(times, t);
    if (i >= 0) return i;
    i = -i - 1;
    if (i == 0) return 0;
    if (i == times.length) return i - 1;
    return t - times[i - 1] <= times[i] - t ? i - 1 : i;
  }

  static int permille(long done, long total) {
    return total <= 0 ? 0 : (int) Math.min(999, done * 1000L / total);
  }

  static long frameCount(long us, int fps) {
    return (us * fps + 999999) / 1000000;
  }

  static float fade(int t, int end, int begin) {
    int span = Math.min(350, (end - begin) / 2);
    if (span <= 0) return 1;
    return Math.max(0, Math.min(1, Math.min(t - begin, end - t) / (float) span));
  }

  static float rate(int t, int length, int mode) {
    float u = Math.min(1, Math.max(0, t / (float) Math.max(1, length)));
    return mode == 1 ? .5f + u : mode == 2 ? 1.5f - u : 1;
  }

  static int source(int t, int length, int mode) {
    if (length <= 0) return 0;
    double u = Math.max(0, Math.min(1, t / (double) length));
    double mapped = mode == 1 ? .5 * u + .5 * u * u : mode == 2 ? 1.5 * u - .5 * u * u : u;
    return Math.min(length - 1, (int) Math.round(mapped * length));
  }

  static boolean contains(int t, int start, int length) {
    return t >= start && t - start < length;
  }

  static long outputUs(long sample, long offset, long trimStart) {
    return sample + offset - trimStart;
  }

  static int bin(long timeUs, int duration, int count) {
    if (timeUs < 0 || timeUs >= duration * 1000L) return -1;
    return (int) (timeUs * count / (duration * 1000L));
  }
}
