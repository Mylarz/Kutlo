package studio.pulse;

class Cue {
  String line;
  int start, end, style, color = -1, size = 8;
  float x = .5f, y = .68f, x2 = x, y2 = y;
  boolean motion;
  boolean blur, invert;
  String font = "";
  float a = 0, b = 1;
  int opacity = 100, fadeIn, fadeOut, scaleIn = 100, scaleOut = 100, overlap;
  boolean upper, previewStyle;
  int outline, leading = 104, align, shadow = 10;

  float offset(float width, float lineWidth) {
    return align * (width - lineWidth) * .5f;
  }

  float lineStep() {
    return leading / 100f;
  }

  String display(String s) {
    return upper ? s.toUpperCase(java.util.Locale.ROOT) : s;
  }

  void preset(Cue src) {
    styleFrom(src);
    x = x2 = src.x;
    y = y2 = src.y;
  }

  float fit() {
    return .94f * 100 / Math.max(100, Math.max(scaleIn, scaleOut));
  }

  boolean animated() {
    return fadeIn != 0 || fadeOut != 0 || scaleIn != scaleOut;
  }

  Cue duplicateAt(int first, int limit) {
    Cue q = new Cue(line, start, end);
    q.preset(this);
    q.parent = parent;
    q.x2 = x2;
    q.y2 = y2;
    q.motion = motion;
    q.a = a;
    q.b = b;
    q.highlights.addAll(highlights);
    if (timed()) q.taps = taps.clone();
    for (java.util.Map.Entry<Integer, float[]> entry : keys.entrySet())
      q.keys.put(entry.getKey(), entry.getValue().clone());
    q.retime(first, (int) Math.min(limit, (long) first + end - start));
    return q;
  }

  void retime(int first, int last) {
    if (first < 0 || last <= first)
      throw new IllegalArgumentException("Place the end after the start.");
    int len = last - first;
    if (len < Math.max(taps.length, keys.size()))
      throw new IllegalArgumentException("Leave room for timing points.");
    java.util.function.IntUnaryOperator remap =
        t -> first + Math.round((t - start) * (float) len / Math.max(1, end - start));
    int prev = first - 1;
    for (int i = 0; i < taps.length; i++) {
      taps[i] = Math.max(prev + 1, Math.min(last - (taps.length - i), remap.applyAsInt(taps[i])));
      prev = taps[i];
    }
    java.util.TreeMap<Integer, float[]> moved = new java.util.TreeMap<>();
    prev = first - 1;
    for (java.util.Map.Entry<Integer, float[]> k : keys.entrySet()) {
      prev =
          Math.max(
              prev + 1,
              Math.min(last - (keys.size() - moved.size()), remap.applyAsInt(k.getKey())));
      moved.put(prev, k.getValue());
    }
    keys.clear();
    keys.putAll(moved);
    start = first;
    end = last;
  }

  void styleFrom(Cue src) {
    outline = src.outline;
    leading = src.leading;
    align = src.align;
    shadow = src.shadow;
    opacity = src.opacity;
    fadeIn = src.fadeIn;
    fadeOut = src.fadeOut;
    scaleIn = src.scaleIn;
    scaleOut = src.scaleOut;
    upper = src.upper;
    overlap = src.overlap;
    animation = src.animation;
    accent = src.accent;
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
      if (template != null) q.preset(template);
      result.add(q);
    }
    return result;
  }

  int glow = 23, spacing;
  final java.util.TreeMap<Integer, float[]> keys = new java.util.TreeMap<>();

  int animation, accent = 0xffffc38e;
  final java.util.TreeSet<Integer> highlights = new java.util.TreeSet<>();
  Cue parent;
  boolean group;

  boolean follows(Cue root) {
    for (Cue p = parent; p != null; p = p.parent) if (p == root) return true;
    return false;
  }

  static java.util.ArrayList<Cue> lrc(String source, int offset, int begin, int end, Cue template) {
    java.util.TreeMap<Integer, String> sorted = new java.util.TreeMap<>();
    java.util.regex.Pattern stamp =
        java.util.regex.Pattern.compile("\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?\\]");
    for (String row : source.split("[\\r\\n]+")) {
      java.util.regex.Matcher m = stamp.matcher(row);
      String text = m.replaceAll("").trim();
      m.reset();
      while (m.find()) {
        String fraction = m.group(3);
        int ms =
            offset
                + Integer.parseInt(m.group(1)) * 60000
                + Integer.parseInt(m.group(2)) * 1000
                + (fraction == null ? 0 : Integer.parseInt((fraction + "000").substring(0, 3)));
        sorted.put(ms, text);
      }
    }
    java.util.ArrayList<Cue> list = new java.util.ArrayList<>();
    for (java.util.Map.Entry<Integer, String> row : sorted.entrySet()) {
      int start = Math.max(row.getKey(), begin);
      Integer next = sorted.higherKey(row.getKey());
      int stop = next == null ? Math.min(end, row.getKey() + 4000) : Math.min(end, next);
      if (row.getValue().isEmpty() || stop <= start) continue;
      Cue q = new Cue(row.getValue(), start, stop);
      if (template != null) q.preset(template);
      list.add(q);
    }
    if (list.isEmpty())
      throw new IllegalArgumentException(
          "Paste timestamped lines like [00:01.25] Text inside the trim.");
    return list;
  }

  java.util.ArrayList<Cue> wordLayers(float[] bins) {
    Cue analysis = new Cue(line, start, end);
    String[] tokens = words();
    if (timed()) analysis.taps = taps;
    else if (!analysis.alignAudio(bins))
      throw new IllegalArgumentException("Wait for the waveform or use Set start and Set end.");
    java.util.ArrayList<Cue> parts = new java.util.ArrayList<>();
    for (int i = 0; i < tokens.length; i++) {
      int stop =
          i + 1 < tokens.length ? (int) Math.min(end, (long) analysis.taps[i + 1] + overlap) : end;
      Cue part = new Cue(tokens[i], analysis.taps[i], stop);
      part.preset(this);
      part.parent = parent;
      part.style = style == 1 ? 0 : style;
      if (highlights.contains(i)) part.highlights.add(0);
      parts.add(part);
    }
    return parts;
  }

  boolean alignAudio(float[] bins) {
    int n = words().length;
    if (bins == null || end - start < n * 60 || end > bins.length * 10L) return false;
    boolean found = false;
    int[] hits = new int[n];
    double interval = (end - start) / (double) n;
    for (int j = 0; j < n; j++) {
      int target = start + (int) (interval * j), span = (int) (interval * .45);
      int pos = target;
      double best = 0;
      for (int k = Math.max(1, (target - span + 9) / 10);
          k < bins.length && k * 10 <= target + span;
          k++) {
        if (k * 10 < start || k * 10 >= end) continue;
        double score =
            (Math.sqrt(bins[k]) - Math.sqrt(bins[k - 1]))
                * (1 - Math.abs(k * 10 - target) / (double) (span + 1));
        if (score > best) {
          best = score;
          pos = k * 10;
          found = true;
        }
      }
      if (j > 0 && pos <= hits[j - 1]) return false;
      hits[j] = pos;
    }
    if (!found) return false;
    taps = hits;
    style = 1;
    return true;
  }

  boolean canParent(Cue candidate) {
    int depth = 0;
    for (Cue p = candidate; p != null; p = p.parent) if (p == this || ++depth > 16) return false;
    return true;
  }

  boolean align(java.util.NavigableSet<Integer> beats) {
    int[] times = new int[words().length];
    int n = 0;
    for (int b : beats.subSet(start, true, end, false)) {
      times[n++] = b;
      if (n == times.length) {
        taps = times;
        style = 1;
        return true;
      }
    }
    return false;
  }

  int wordStart(int index) {
    if (timed()) return taps[index];
    return start + (int) ((long) (end - start) * index / words().length);
  }

  float[] pose(int t) {
    return pose(t, 1, 1);
  }

  float[] pose(int t, float width, float height) {
    return pose(t, 0, Math.max(1, width) / Math.max(1, height));
  }

  private float[] pose(int t, int depth, float aspect) {
    float[] value = local(t);
    if (!group) {
      float duration = Math.max(1, end - start), age = Math.max(0, Math.min(duration, t - start));
      float speed = Math.max(1, (fadeIn + fadeOut) / duration);
      float alpha = 1;
      if (take == null && !previewStyle) {
        if (fadeIn > 0) alpha = Math.min(alpha, age * speed / fadeIn);
        if (fadeOut > 0) alpha = Math.min(alpha, (duration - age) * speed / fadeOut);
      }
      value[2] *= (scaleIn + (scaleOut - scaleIn) * age / duration) / 100f;
      value[4] *= opacity * alpha / 100f;
    }
    if (parent != null && depth < 16) {
      float[] p = parent.pose(t, depth + 1, aspect);
      double angle = Math.toRadians(p[3]),
          dx = (value[0] - parent.x) * p[2] / 100 * aspect,
          dy = (value[1] - parent.y) * p[2] / 100;
      value[0] = p[0] + (float) (Math.cos(angle) * dx - Math.sin(angle) * dy) / aspect;
      value[1] = p[1] + (float) (Math.sin(angle) * dx + Math.cos(angle) * dy);
      value[2] *= p[2] / 100;
      value[3] += p[3];
      value[4] *= p[4] / 100;
    }
    return value;
  }

  float[] dragDelta(int t, float dx, float dy, float width, float height) {
    if (parent == null) return new float[] {dx, dy};
    float[] p = parent.pose(t, width, height);
    double angle = Math.toRadians(-p[3]), scale = Math.max(.001, p[2] / 100d);
    return new float[] {
      (float) ((Math.cos(angle) * dx - Math.sin(angle) * dy) / scale),
      (float) ((Math.sin(angle) * dx + Math.cos(angle) * dy) / scale)
    };
  }

  float[] local(int t) {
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
    if (group) return "";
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
