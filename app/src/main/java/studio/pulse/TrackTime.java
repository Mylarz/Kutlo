package studio.pulse;

final class TrackTime {
  static int step(int t, int direction, int length, int fps) {
    if (fps < 1 || fps > 240) fps = 30;
    long frame = Math.round(t * fps / 1000d);
    long center = Math.round(frame * 1000d / fps);
    if (direction > 0 && center <= t) frame++;
    if (direction < 0 && center >= t) frame--;
    return (int) Math.max(0, Math.min(length - 1L, Math.round(frame * 1000d / fps)));
  }

  static int parseClock(String value, int length) {
    String[] parts = value.trim().split(":", -1);
    if (parts.length > 2
        || !parts[parts.length - 1].matches("[0-9]{1,7}([.][0-9]{1,3})?")
        || (parts.length == 2 && !parts[0].matches("[0-9]{1,5}"))) return -1;
    double seconds = Double.parseDouble(parts[parts.length - 1]);
    if (parts.length == 2) {
      if (seconds >= 60) return -1;
      seconds += 60 * Integer.parseInt(parts[0]);
    }
    long t = Math.round(seconds * 1000);
    return t < length ? (int) t : -1;
  }

  static int sample16(java.nio.ByteBuffer data, int at, int bytes, boolean floating) {
    if (floating) return Math.max(-32768, Math.min(32767, Math.round(data.getFloat(at) * 32768f)));
    if (bytes == 1) return ((data.get(at) & 255) - 128) << 8;
    return data.getShort(at + bytes - 2);
  }

  static boolean copyAudio(String mime, boolean adts, boolean external, int base, int song) {
    return "audio/mp4a-latm".equals(mime) && !adts && (!external || (base == 0 && song == 100));
  }

  static final class Export {
    static final int[] FPS = {24, 25, 30, 60};
    final int width, height, fps, bitrate;
    final boolean uhd, mute, compatibility;

    Export(
        int vw, int vh, int resolution, int frameRate, int quality, boolean muted, boolean legacy) {
      uhd = resolution == 2;
      mute = muted;
      compatibility = legacy;
      fps = uhd && frameRate == 3 ? 30 : FPS[frameRate];
      if (uhd && legacy) throw new IllegalArgumentException("4K requires GPU export");
      int longEdge = new int[] {1280, 1920, 3840}[resolution],
          shortEdge = new int[] {720, 1080, 2160}[resolution];
      double scale =
          Math.min(
              1,
              Math.min(
                  longEdge / (double) Math.max(vw, vh), shortEdge / (double) Math.min(vw, vh)));
      width = Math.max(16, (int) Math.floor(vw * scale / 8 + 1e-8) * 8);
      height = Math.max(16, (int) Math.floor(vh * scale / 8 + 1e-8) * 8);
      int mbps = uhd ? 40 : resolution == 1 ? (fps == 60 ? 16 : 10) : (fps == 60 ? 8 : 5);
      bitrate = mbps * new int[] {600000, 1000000, 1500000}[quality];
    }

    double estimateMB(int duration) {
      return (bitrate + (mute ? 0 : 192000)) * (double) duration / 8000000000d;
    }
  }

  // Keep the output sample clock exact. Rounding via integer microseconds loses
  // a frame on two out of every three samples at 48 kHz.
  static long pcmIndex(long outputFrame, long originUs, int rate) {
    return Math.round(outputFrame * (rate / 48000d) - originUs * (rate / 1000000d));
  }

  static void analyze(
      java.nio.ByteBuffer pcm,
      int offset,
      int size,
      int channels,
      int rate,
      boolean floating,
      long originUs,
      int duration,
      float[] peaks,
      float[] energy) {
    int bytes = floating ? 4 : 2;
    if (channels <= 0 || channels > 64 || rate <= 0)
      throw new IllegalArgumentException("Invalid PCM format");
    int stride = bytes * channels;
    for (int j = 0; j <= size - stride; j += stride) {
      long us = originUs + (j / stride) * 1000000L / rate;
      if (us < 0 || us >= duration * 1000L) continue;
      int tick = (int) (us / 10000L), index = bin(us, duration, peaks.length);
      float peak = 0, power = 0;
      for (int channel = 0; channel < channels; channel++) {
        int at = offset + j + channel * bytes;
        float sample = floating ? pcm.getFloat(at) : pcm.getShort(at) / 32768f;
        peak = Math.max(peak, Math.abs(sample));
        power += sample * sample;
      }
      if (tick < energy.length) energy[tick] += power / channels;
      peaks[index] = Math.max(peaks[index], Math.min(1, peak));
    }
  }

  static int nearestBeat(
      java.util.NavigableSet<Integer> beats, int start, int length, int in, int out) {
    if (length <= 0 || length > out - in) return -1;
    java.util.NavigableSet<Integer> eligible = beats.subSet(in, true, out - length, true);
    Integer before = eligible.floor(start), after = eligible.ceiling(start);
    if (before == null) return after == null ? -1 : after;
    return after == null || start - before <= after - start ? before : after;
  }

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
    double[] scores = new double[101];
    int lag = 0;
    for (int n = 30; n <= 100; n++) {
      double score = 0;
      for (int i = n; i < onset.length - 1; i++)
        score +=
            onset[i] * (onset[i - n] + .5 * (onset[i - n + 1] + (i == n ? 0 : onset[i - n - 1])));
      score /= total;
      scores[n] = score;
      if (score > best) {
        best = score;
        lag = n;
      }
    }
    if (lag == 0) return null;
    // Fractional beats straddle adjacent bins. A multiple of the period can
    // have a sharper peak even when every individual beat is present.
    for (int divisor = 3; divisor >= 2; divisor--) {
      int shorter = (int) Math.round(lag / (double) divisor);
      if (shorter >= 30 && scores[shorter] >= Math.max(.12, .70 * best)) {
        lag = shorter;
        break;
      }
    }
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

  static float peak(float[] bins, int ready, int duration, int begin, int end) {
    if (begin >= duration || end <= 0 || end <= begin) return 0;
    int lo = (int) ((long) Math.max(0, begin) * bins.length / duration);
    int hi = (int) (((long) Math.min(duration, end) * bins.length + duration - 1) / duration);
    float max = 0;
    for (int i = lo; i < Math.min(ready, hi); i++) max = Math.max(max, bins[i]);
    return max;
  }

  static int bin(long timeUs, int duration, int count) {
    if (timeUs < 0 || timeUs >= duration * 1000L) return -1;
    return (int) (timeUs * count / (duration * 1000L));
  }
}
