package studio.pulse;

class Cue {
  String line;
  int start, end, style, color = -1, size = 8;
  float x = .5f, y = .68f, x2 = x, y2 = y;
  boolean motion;
  boolean blur, invert;
  String font = "";
  float a = 0, b = 1;

  void styleFrom(Cue src) {
    size = src.size;
    color = src.color;
    glow = src.glow;
    spacing = src.spacing;
    font = src.font;
    blur = src.blur;
    invert = src.invert;
    // A synchronized caption must still reveal words at its recorded times.
    style = timed() ? 1 : src.style;
  }

  static java.util.ArrayList<Cue> lines(
      String source, int from, int to, java.util.NavigableSet<Integer> markers, Cue template) {
    java.util.ArrayList<String> words = new java.util.ArrayList<>();
    for (String line : source.split("\r\n|\r|\n")) {
      String clean = line.trim();
      if (!clean.isEmpty()) words.add(clean);
    }
    int count = words.size();
    if (count == 0) throw new IllegalArgumentException("Enter at least one line.");
    if (from >= to || count * 100L > to - from)
      throw new IllegalArgumentException("Move the playhead earlier or use fewer lines.");
    int[] boundaries = new int[count + 1];
    if (markers == null) {
      for (int i = 0; i <= count; i++)
        boundaries[i] = from + (int) ((long) (to - from) * i / count);
    } else {
      java.util.Iterator<Integer> it = markers.subSet(from, true, to, false).iterator();
      for (int i = 0; i < count; i++) {
        if (!it.hasNext())
          throw new IllegalArgumentException(
              "Add one beat marker per line or choose Even spacing.");
        boundaries[i] = it.next();
      }
      boundaries[count] = it.hasNext() ? it.next() : to;
    }
    java.util.ArrayList<Cue> result = new java.util.ArrayList<>();
    for (int i = 0; i < count; i++) {
      if (boundaries[i + 1] - boundaries[i] < 100)
        throw new IllegalArgumentException("Keep at least 0.1 seconds between caption boundaries.");
      Cue q = new Cue(words.get(i), boundaries[i], boundaries[i + 1]);
      if (template != null) q.styleFrom(template);
      result.add(q);
    }
    return result;
  }

  int glow = 23, spacing;
  final java.util.TreeMap<Integer, float[]> keys = new java.util.TreeMap<>();

  float[] pose(int t) {
    float u = progress(t);
    float[] base = {x + (x2 - x) * u, y + (y2 - y) * u, 100, 0, 100};
    if (keys.isEmpty()) return base;
    Integer l = keys.floorKey(t), r = keys.ceilingKey(t);
    if (l != null && l.equals(r)) return keys.get(l).clone();
    float[] from = l == null ? new float[] {x, y, 100, 0, 100} : keys.get(l);
    float[] to =
        r == null ? new float[] {motion ? x2 : x, motion ? y2 : y, 100, 0, 100} : keys.get(r);
    int left = l == null ? start : l, right = r == null ? end : r;
    float f = Math.max(0, Math.min(1, (t - left) / (float) Math.max(1, right - left)));
    float eased = 3 * (1 - f) * (1 - f) * f * a + 3 * (1 - f) * f * f * b + f * f * f;
    for (int i = 0; i < 5; i++) base[i] = from[i] + (to[i] - from[i]) * eased;
    return base;
  }

  int[] taps = new int[0];

  void trimKeepingTiming(int a, int b) {
    if (taps.length > 0) {
      a = Math.min(a, taps[0]);
      b = Math.max(b, taps[taps.length - 1] + 1);
    }
    if (!keys.isEmpty()) {
      a = Math.min(a, keys.firstKey());
      b = Math.max(b, keys.lastKey() + 1);
    }
    start = a;
    end = b;
  }

  void moveTo(int next) {
    int delta = next - start;
    if (delta == 0) return;
    start = next;
    end += delta;
    for (int i = 0; i < taps.length; i++) taps[i] += delta;
    java.util.TreeMap<Integer, float[]> shifted = new java.util.TreeMap<>();
    for (java.util.Map.Entry<Integer, float[]> entry : keys.entrySet())
      shifted.put(entry.getKey() + delta, entry.getValue());
    keys.clear();
    keys.putAll(shifted);
  }

  String[] words() {
    return line.trim().split("\\s+");
  }

  boolean timed() {
    if (taps.length == 0 || taps.length != words().length) return false;
    int prev = start - 1;
    for (int t : taps) {
      if (t <= prev || t >= end) return false;
      prev = t;
    }
    return true;
  }

  Cue(String s, int a, int b) {
    line = s;
    start = a;
    end = b;
  }

  float progress(int t) {
    float u = Math.max(0, Math.min(1, (t - start) / (float) (end - start)));
    return motion ? 3 * (1 - u) * (1 - u) * u * a + 3 * (1 - u) * u * u * b + u * u * u : 0;
  }

  Take take;

  Take record(int begin, int limit) {
    return take = new Take(begin, limit);
  }

  final class Take {
    final String[] words = Cue.this.words();
    final int[] hits = new int[words.length];
    final int begin, limit;
    int size;

    Take(int begin, int limit) {
      this.begin = begin;
      this.limit = limit;
    }

    void reset() {
      size = 0;
    }

    boolean complete() {
      return size == hits.length;
    }

    boolean hit(int t) {
      if (complete() || t < begin || t >= limit || size > 0 && t <= hits[size - 1]) return false;
      hits[size++] = t;
      return true;
    }

    void commit() {
      if (!complete()) throw new IllegalStateException("Incomplete take");
      start = Math.min(start, hits[0]);
      end = Math.max(end, (int) Math.min((long) limit, hits[size - 1] + 550L));
      style = 1;
      taps = hits.clone();
      take = null;
    }
  }

  String at(int t) {
    if (take != null) return prefix(take.size);
    if (t < start || t >= end) return "";
    if (style != 1) return line;
    int count;
    if (timed()) {
      count = 0;
      while (count < taps.length && taps[count] <= t) count++;
    } else count = 1 + (int) ((long) (t - start) * words().length / (end - start));
    return prefix(count);
  }

  String prefix(int count) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\S+").matcher(line);
    int endIndex = 0;
    while (count-- > 0 && m.find()) endIndex = m.end();
    return line.substring(0, endIndex);
  }
}
