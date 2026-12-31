package studio.pulse;

final class TrackTime {
  static java.util.TreeSet<Integer> grid(
      double bpm, int anchor, int begin, int end, double stride) {
    if (!(bpm >= 20 && bpm <= 400) || !(stride >= .5 && stride <= 4) || begin >= end)
      throw new IllegalArgumentException("Enter a BPM from 20 to 400.");
    double period = 60000d * stride / bpm;
    java.util.TreeSet<Integer> points = new java.util.TreeSet<>();
    // Round absolute times once. Adding a rounded period introduces drift.
    for (long n = (long) Math.floor((begin - (double) anchor) / period); ; n++) {
      long t = Math.round(anchor + n * period);
      if (t >= end) break;
      if (t >= begin) points.add((int) t);
      if (points.size() > 20000)
        throw new IllegalArgumentException("Shorten the trim or increase spacing.");
    }
    if (points.isEmpty()) throw new IllegalArgumentException("Move the playhead inside the trim.");
    return points;
  }

  // 10 ms energy bins. Estimate tempo by normalized onset autocorrelation.
  static int[] detect(float[] energy, int begin, int end) {
    if (energy == null) return null;
    int lo = Math.max(0, begin / 10), hi = Math.min(energy.length, Math.min(end / 10, lo + 9000));
    if (hi - lo < 300) return null;
    float[] onset = new float[hi - lo];
    double mean = 0, total = 0;
    for (int i = 0; i < onset.length; i++) {
      double level = Math.sqrt(energy[lo + i]);
      onset[i] = (float) Math.max(0, level - mean * 1.12);
      mean = .65 * mean + .35 * level;
      total += onset[i] * onset[i];
    }
    if (total < .001) return null;
    double best = .12;
    int lag = 0;
    for (int n = 30; n <= 100; n++) {
      double score = 0;
      for (int i = n; i < onset.length - 1; i++)
        score +=
            onset[i] * (onset[i - n] + .5 * (onset[i - n + 1] + (i == n ? 0 : onset[i - n - 1])));
      score /= total;
      if (score > best) {
        best = score;
        lag = n;
      }
    }
    if (lag == 0) return null;
    // Refine the coarse 10 ms lag by folding onsets over fractional periods.
    // This keeps the phase aligned across several minutes at non-integral BPM.
    double bestStrength = -1;
    int tempo = 0, phase = 0;
    double[] bins = new double[120];
    for (int candidate = Math.max(600, (int) (60000d / (lag + 1.3)));
        candidate <= Math.min(2000, (int) (60000d / (lag - 1.3)));
        candidate++) {
      double period = 60000d / candidate;
      int count = (int) Math.round(period);
      java.util.Arrays.fill(bins, 0);
      for (int i = 0; i < onset.length; i++)
        if (onset[i] > 0) bins[(int) Math.round(i / period * count) % count] += onset[i];
      for (int k = 0; k < count; k++) {
        double strength = bins[k] + .6 * (bins[(k + 1) % count] + bins[(k + count - 1) % count]);
        if (strength > bestStrength) {
          bestStrength = strength;
          tempo = candidate;
          phase = k;
        }
      }
    }
    return new int[] {tempo, lo * 10 + phase * 10};
  }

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
    return fade(t, end, begin, 350);
  }

  static float fade(int t, int end, int begin, int duration) {
    int span = Math.min(duration, (end - begin) / 2);
    if (span <= 0) return 1;
    return Math.max(0, Math.min(1, Math.min(t - begin, end - t) / (float) span));
  }

  static float rate(int t, int length, int mode) {
    float u = Math.min(1, Math.max(0, t / (float) Math.max(1, length)));
    if (mode == 3 || mode == 4)
      return (float) (1 + (mode == 3 ? .75 : -.75) * Math.cos(2 * Math.PI * u));
    return mode == 1 ? .5f + u : mode == 2 ? 1.5f - u : 1;
  }

  static int source(int t, int length, int mode) {
    if (length <= 0) return 0;
    double u = Math.max(0, Math.min(1, t / (double) length));
    double mapped = mode == 1 ? .5 * u + .5 * u * u : mode == 2 ? 1.5 * u - .5 * u * u : u;
    if (mode == 3 || mode == 4)
      mapped = u + (mode == 3 ? .75 : -.75) * Math.sin(2 * Math.PI * u) / (2 * Math.PI);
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
