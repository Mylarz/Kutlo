package studio.pulse;

final class TrackTime {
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
