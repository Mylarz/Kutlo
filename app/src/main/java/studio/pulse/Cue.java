package studio.pulse;

class Cue {
  String line;
  int start, end, style, color = -1, size = 8;
  float x = .5f, y = .68f, x2 = x, y2 = y;
  boolean motion;
  int[] taps = new int[0];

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
    return motion ? u * u * (3 - 2 * u) : 0;
  }

  String at(int t) {
    if (t < start || t >= end) return "";
    if (style != 1) return line;
    int count;
    if (timed()) {
      count = 0;
      while (count < taps.length && taps[count] <= t) count++;
    } else count = 1 + (int) ((long) (t - start) * words().length / (end - start));
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\S+").matcher(line);
    int endIndex = 0;
    while (count-- > 0 && m.find()) endIndex = m.end();
    return line.substring(0, endIndex);
  }
}
