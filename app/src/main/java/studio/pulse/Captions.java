package studio.pulse;

import java.util.*;
import java.util.regex.*;

final class Captions {
  static ArrayList<Cue> sorted(List<Cue> source) {
    ArrayList<Cue> list = new ArrayList<>();
    for (Cue q : source) if (!q.group) list.add(q);
    list.sort(Comparator.comparingInt(q -> q.start));
    return list;
  }

  static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  static final String CLOCK = "(?:(\\d{1,3}):)?([0-5]\\d):([0-5]\\d)[.,](\\d{3})";
  static final Pattern RANGE =
      Pattern.compile("(?m)^" + CLOCK + "[ \\t]+-->[ \\t]+" + CLOCK + "(?:[ \\t].*)?$");

  static long ms(Matcher m, int k) {
    return (m.group(k) == null ? 0 : Long.parseLong(m.group(k)) * 3600000)
        + Integer.parseInt(m.group(k + 1)) * 60000
        + Integer.parseInt(m.group(k + 2)) * 1000
        + Integer.parseInt(m.group(k + 3));
  }

  static ArrayList<Cue> parse(String text, int in, int out, Cue preset) {
    text = text.replace("\ufeff", "").replace("\r\n", "\n").replace('\r', '\n').trim();
    if (!text.contains("-->")) return Cue.lrc(text, in, in, out, preset);
    ArrayList<Cue> list = new ArrayList<>();
    for (String part : text.split("\n(?:[ \\t]*\n)+")) {
      Matcher m = RANGE.matcher(part);
      if (!m.find()) continue;
      long a = in + ms(m, 1), b = Math.min(out, in + ms(m, 5));
      String line =
          part.substring(m.end())
              .trim()
              .replaceAll("</?(?:i|b|u)>", "")
              .replace("&lt;", "<")
              .replace("&gt;", ">")
              .replace("&amp;", "&");
      if (a >= b || line.isEmpty()) continue;
      require(list.size() < 5000 && line.length() <= 10000, "Too many or oversized captions.");
      Cue q = new Cue(line, (int) a, (int) b);
      if (preset != null) q.preset(preset);
      list.add(q);
    }
    require(!list.isEmpty(), "No valid subtitles inside the trim.");
    return sorted(list);
  }

  static String stamp(int t, boolean web) {
    return String.format(
        Locale.US,
        "%02d:%02d:%02d%s%03d",
        t / 3600000,
        t / 60000 % 60,
        t / 1000 % 60,
        web ? "." : ",",
        t % 1000);
  }

  static String render(List<Cue> cues, int in, int out, int type) {
    StringBuilder s = new StringBuilder(type == 2 ? "WEBVTT\n\n" : "");
    int n = 0;
    for (Cue q : sorted(cues)) {
      boolean words = type == 5;
      if (q.end <= in || q.start >= out) continue;
      require(
          !words || q.timed() || q.words().length == 1,
          "Sync every multi-word line before word export.");
      String[] lines = words ? q.words() : new String[] {q.line};
      for (int j = 0; j < lines.length; j++) {
        int a = Math.max(in, words && q.taps.length > 0 ? q.taps[j] : q.start) - in,
            b = Math.min(out, j + 1 < lines.length ? q.taps[j + 1] : q.end) - in;
        if (b <= a) continue;
        String line = q.display(lines[j]);
        n++;
        if (type == 4) s.append(line).append('\n');
        else if (type == 3)
          s.append(String.format(Locale.US, "[%02d:%02d.%03d]", a / 60000, a / 1000 % 60, a % 1000))
              .append(line.replace('\n', ' '))
              .append('\n');
        else {
          boolean web = type == 2;
          if (!web) s.append(n).append('\n');
          if (web) line = line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
          s.append(stamp(a, web))
              .append(" --> ")
              .append(stamp(b, web))
              .append('\n')
              .append(line.replaceAll("\n(?:[ \\t]*\n)+", "\n"))
              .append("\n\n");
        }
        require(s.length() < 4000000, "Export a shorter trim.");
      }
    }
    require(n > 0, "No text in this trim.");
    return s.toString();
  }

  static String balance(String[] words) {
    int total = String.join(" ", words).length(), best = 0, diff = Integer.MAX_VALUE, len = 0;
    for (int i = 1; i < words.length; i++) {
      len += words[i - 1].length() + 1;
      int d = Math.abs(2 * len - 1 - total);
      if (d < diff) {
        diff = d;
        best = i;
      }
    }
    StringBuilder s = new StringBuilder(words[0]);
    for (int i = 1; i < words.length; i++) s.append(i == best ? '\n' : ' ').append(words[i]);
    return s.toString();
  }

  static void rewrite(Cue q, int op, String a, String b) {
    String s = q.line;
    String[] w = q.words();
    switch (op) {
      case 0:
        require(!a.isEmpty(), "Enter a search phrase.");
        s = s.replace(a, b);
        break;
      case 1:
        s = s.trim().replaceAll("[ \\t]+", " ").replaceAll(" *\\n+ *", "\n");
        break;
      case 2:
        s = s.replaceAll("[\\p{P}&&[^'’]]", "");
        break;
      case 3:
        s = balance(w);
        break;
      case 4:
        s = String.join(" ", w);
        break;
      case 5:
        s = s.replaceAll("\\[[^\\]\\n]*\\]", "");
        break;
      case 6:
        s = s.replaceAll("(?iu)(?<!\\S)(\\S+)(?:\\s+\\1)+(?=\\s|$)", "$1");
        break;
      case 7:
        s = a + s + b;
        break;
      case 8:
        s = s.toLowerCase(Locale.ROOT);
        require(!s.isEmpty(), "Empty caption.");
        s = s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
        q.upper = false;
        break;
      case 9:
        s = s.replace('’', '\'').replace('“', '"').replace('”', '"').replace("…", "...");
        break;
    }
    s = s.trim();
    require(!s.isEmpty() && s.length() <= 10000, "An edit creates a blank or oversized caption.");
    q.line = s;
    if (q.words().length != w.length) {
      q.taps = new int[0];
      q.highlights.clear();
    }
  }

  static int nearest(TreeSet<Integer> set, int t, int tolerance) {
    Integer l = set.floor(t), r = set.ceiling(t);
    if (l != null && t - l <= tolerance && (r == null || t - l <= r - t)) return l;
    return r != null && r - t <= tolerance ? r : t;
  }

  static void timing(
      List<Cue> list, int op, int value, int in, int out, int duration, TreeSet<Integer> beats) {
    int first = list.get(0).start, last = first;
    for (Cue q : list) last = Math.max(last, q.end);
    double ratio = (out - in) / (double) (last - first);
    if (op == 2) require(!beats.isEmpty(), "Add beats first.");
    for (int i = 0; i < list.size(); i++) {
      Cue q = list.get(i);
      int a = q.start, b = q.end, next = i + 1 < list.size() ? list.get(i + 1).start : -1;
      switch (op) {
        case 0:
          a += value;
          b += value;
          break;
        case 1:
          a = in + (int) Math.round((a - first) * ratio);
          b = in + (int) Math.round((b - first) * ratio);
          break;
        case 2:
          a = nearest(beats, a, value);
          break;
        case 3:
          if (next > b) b = next;
          break;
        case 4:
          if (next > a && next < b) b = next;
          break;
        case 5:
          b = a + value;
          break;
        case 6:
          b += value;
          break;
        case 7:
          a += value;
          break;
        case 8:
          if (next > a) b = next + value;
          break;
        case 9:
          a = in + (int) ((long) i * (out - in) / list.size());
          b = in + (int) ((long) (i + 1) * (out - in) / list.size());
          break;
        case 10:
          if (b > in && a < out) {
            a = Math.max(in, a);
            b = Math.min(out, b);
          }
          break;
      }
      require(
          a >= 0 && b <= duration && a < b, "A caption would exceed the video or become empty.");
      if (a != q.start || b != q.end) q.retime(a, b);
    }
  }

  static TreeSet<Integer> markers(
      TreeSet<Integer> all, List<Cue> list, int[] cuts, int op, int value, int in, int out) {
    TreeSet<Integer> result = new TreeSet<>(all);
    NavigableSet<Integer> range = result.subSet(in, true, out, false);
    ArrayList<Integer> old = new ArrayList<>(range);
    if (op == 0 || op == 1) require(old.size() > 1, "Add two beats inside the trim.");
    if (op == 2 || op == 6) range.clear();
    for (int i = 0; i < old.size(); i++) {
      int t = old.get(i);
      if (op == 0 && i > 0) range.add(t - (t - old.get(i - 1)) / 2);
      if (op == 1 && i % 2 == 1) range.remove(t);
      if (op == 2) {
        require(t + value >= in && t + value < out, "Shift would leave the trim.");
        range.add(t + value);
      }
      if (op == 6 && (range.isEmpty() || t - range.last() >= value)) range.add(t);
    }
    for (Cue q : list) {
      if (op == 3 && q.start >= in && q.start < out) range.add(q.start);
      if (op == 4) for (int t : q.taps) if (t >= in && t < out) range.add(t);
    }
    if (op == 5) for (int t : cuts) if (t > in && t < out) range.add(t);
    require(result.size() <= 50000, "Too many markers.");
    return result;
  }

  static int number(String s, int min, int max) {
    int n = 0;
    try {
      n = Integer.parseInt(s.trim());
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Enter a whole number.");
    }
    require(n >= min && n <= max, "Enter " + min + " to " + max + ".");
    return n;
  }

  static void style(Cue q, int op, String a, Cue preset) {
    switch (op) {
      case 0:
        require(preset != null, "Save a project preset first.");
        q.styleFrom(preset);
        break;
      case 1:
        require(!a.trim().isEmpty(), "Enter a keyword.");
        String[] w = q.words();
        for (int i = 0; i < w.length; i++)
          if (w[i].replaceAll("^\\p{P}+|\\p{P}+$", "").equalsIgnoreCase(a.trim()))
            q.highlights.add(i);
        break;
      case 2:
        q.highlights.clear();
        break;
      case 3:
        q.opacity = number(a, 0, 100);
        break;
      case 4:
        q.size = number(a, 3, 26);
        break;
      case 5:
        q.invert = a.equals("0");
        break;
      case 6:
        q.keys.clear();
        q.motion = false;
        q.x2 = q.x;
        q.y2 = q.y;
        q.animation = 0;
        q.scaleIn = q.scaleOut = 100;
        q.fadeIn = q.fadeOut = 0;
        break;
      case 7:
        q.taps = new int[0];
        if (q.style == 1) q.style = 0;
        break;
      case 8:
        q.leading = number(a, 80, 180);
        break;
      case 9:
        q.outline = number(a, 0, 10);
        break;
      case 10:
        q.fadeIn = q.fadeOut = number(a, 0, 2000);
        break;
      case 11:
        float y = number(a, 0, 100) / 100f, dy = y - q.y;
        q.y = y;
        q.y2 += dy;
        for (float[] k : q.keys.values()) k[1] += dy;
        break;
    }
  }

  static ArrayList<Cue> review(List<Cue> source, int op, String query, int in, int out) {
    ArrayList<Cue> hits = new ArrayList<>();
    int end = -1;
    Cue prev = null;
    for (Cue q : sorted(source)) {
      int length = q.end - q.start;
      boolean hit = false;
      switch (op) {
        case 0:
          hit = q.line.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
          break;
        case 1:
          hit = q.start < end;
          break;
        case 2:
          hit = length < 250;
          break;
        case 3:
          hit = q.words().length * 1000L > 4L * length;
          break;
        case 4:
          for (String line : q.line.split("\n")) if (line.length() > 42) hit = true;
          break;
        case 5:
          hit = q.start < in || q.end > out;
          break;
        case 6:
          hit = q.words().length > 1 && !q.timed();
          break;
        case 7:
          hit = prev != null && q.line.trim().equalsIgnoreCase(prev.line.trim());
          break;
        case 8:
          hit = end >= 0 && q.start - end > 2000;
          break;
        case 9:
          hit = length > 6000;
          break;
      }
      if (hit) hits.add(q);
      prev = q;
      end = Math.max(end, q.end);
    }
    return hits;
  }
}
