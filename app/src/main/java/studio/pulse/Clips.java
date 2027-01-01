package studio.pulse;

import java.util.*;

// Immutable edit list. Output and source intervals are half-open in milliseconds.
final class Clips {
  final int sourceLength, length;
  final int[] start, source;
  final boolean changed;

  Clips(int total, List<Integer> ranges) {
    if (total < 1 || ranges.isEmpty() || ranges.size() % 2 != 0 || ranges.size() > 8192)
      throw new IllegalArgumentException("Invalid clip count");
    sourceLength = total;
    source = new int[ranges.size() / 2];
    start = new int[source.length + 1];
    boolean different = false;
    for (int i = 0; i < source.length; i++) {
      int a = ranges.get(2 * i), b = ranges.get(2 * i + 1);
      if (a < 0 || b <= a || b > total || (long) start[i] + (b - a) > Integer.MAX_VALUE)
        throw new IllegalArgumentException("Invalid clip range");
      source[i] = a;
      start[i + 1] = start[i] + (b - a);
      different |= a != start[i];
    }
    length = start[source.length];
    changed = different || length != total;
  }

  static Clips read(int total, String saved, SortedSet<Integer> cuts) {
    List<Integer> list = new ArrayList<>();
    if (saved.isEmpty()) {
      list.add(0);
      for (int c : cuts)
        if (c > 0 && c < total) {
          list.add(c);
          list.add(c);
        }
      list.add(total);
    } else {
      if (saved.length() > 100000) throw new IllegalArgumentException("Clip data too large");
      for (String n : saved.split(",", -1)) list.add(Integer.parseInt(n));
    }
    return new Clips(total, list);
  }

  // At 48 kHz every millisecond boundary is exactly 48 stereo frames.
  int framesUntilCut(long frame, int wanted) {
    if (frame < 0 || frame >= length * 48L) return 0;
    return (int) Math.min(wanted, end(index((int) (frame / 48))) * 48L - frame);
  }

  int sourceAt(int timeline, int offset) {
    int local = timeline - offset;
    return local < 0 || local >= length ? -1 : map(local);
  }

  int size() {
    return source.length;
  }

  int end(int i) {
    return start[i + 1];
  }

  int span(int i) {
    return end(i) - start[i];
  }

  int index(int t) {
    int i = Arrays.binarySearch(start, Math.max(0, Math.min(length - 1, t)));
    return i >= 0 ? i : -i - 2;
  }

  int shift(int i) {
    return source[i] - start[i];
  }

  int map(int t) {
    return t + shift(index(t));
  }

  long mapUs(long us) {
    return us + shift(index((int) (us / 1000))) * 1000L;
  }

  List<Integer> ranges() {
    List<Integer> result = new ArrayList<>();
    for (int i = 0; i < size(); i++) {
      result.add(source[i]);
      result.add(source[i] + span(i));
    }
    return result;
  }

  private String encoded;

  String save() {
    if (encoded == null) {
      StringBuilder out = new StringBuilder();
      for (int i = 0; i < size(); i++) {
        if (i > 0) out.append(',');
        out.append(source[i]).append(',').append(source[i] + span(i));
      }
      encoded = out.toString();
    }
    return encoded;
  }

  Clips trim(int t, boolean left) {
    int i = index(t);
    if (t <= start[i] || t >= end(i) || (left ? end(i) - t : t - start[i]) < 50)
      throw new IllegalArgumentException("Leave at least 50 ms of this clip.");
    List<Integer> list = ranges();
    list.set(2 * i + (left ? 0 : 1), map(t));
    return new Clips(sourceLength, list);
  }

  Clips split(int t) {
    int i = index(t);
    if (t - start[i] < 50 || end(i) - t < 50)
      throw new IllegalArgumentException("Leave at least 50 ms on each side.");
    List<Integer> list = ranges();
    list.add(2 * i + 1, map(t));
    list.add(2 * i + 1, map(t));
    return new Clips(sourceLength, list);
  }

  Clips beatCut(int i, SortedSet<Integer> beats) {
    List<Integer> list = ranges(), extra = new ArrayList<>();
    int prev = start[i];
    for (int t : beats.subSet(start[i], end(i))) {
      if (t - prev < 50 || end(i) - t < 50) continue;
      if (size() + extra.size() / 2 >= 4096)
        throw new IllegalArgumentException("Too many cuts. Choose a shorter section.");
      prev = t;
      extra.add(t + shift(i));
      extra.add(t + shift(i));
    }
    if (extra.isEmpty())
      throw new IllegalArgumentException("Add beats inside this clip with BPM or Beat.");
    list.addAll(i * 2 + 1, extra);
    return new Clips(sourceLength, list);
  }

  Clips remove(int i) {
    if (size() == 1) throw new IllegalArgumentException("Cut the track first.");
    List<Integer> list = ranges();
    list.subList(2 * i, 2 * i + 2).clear();
    return new Clips(sourceLength, list);
  }

  Clips copy(int i) {
    List<Integer> list = ranges();
    list.add(2 * i, source[i]);
    list.add(2 * i + 1, source[i] + span(i));
    return new Clips(sourceLength, list);
  }

  Clips swap(int i, int j) {
    if (j < 0 || j >= size()) throw new IllegalArgumentException("Already at the edge.");
    List<Integer> list = ranges();
    for (int k = 0; k < 2; k++) Collections.swap(list, i * 2 + k, j * 2 + k);
    return new Clips(sourceLength, list);
  }

  Clips join(int i) {
    if (i < 1 || shift(i) != shift(i - 1))
      throw new IllegalArgumentException(
          "Only adjacent source sections merge. Undo restores removed footage.");
    List<Integer> list = ranges();
    list.subList(2 * i - 1, 2 * i + 1).clear();
    return new Clips(sourceLength, list);
  }

  static int ripple(int t, int a, int b) {
    return t <= a ? t : t >= b ? t - (b - a) : a;
  }
}
