package studio.pulse;

import static studio.pulse.Captions.*;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;

final class Studio {
  final Editor e;

  Studio(Editor editor) {
    e = editor;
  }

  final ArrayList<Cue> empty = new ArrayList<>();
  boolean hide, clean;
  final boolean[] guides = new boolean[5];
  final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

  void reset() {
    hide = clean = false;
    Arrays.fill(guides, false);
  }

  void draw(Canvas c) {
    float w = c.getWidth(), h = c.getHeight();
    pen.setColor(0xaaffffff);
    pen.setStyle(Paint.Style.STROKE);
    pen.setStrokeWidth(Math.max(1, e.d(1)));
    if (guides[0])
      for (int j = 1; j <= 2; j++) {
        c.drawLine(w * j / 3, 0, w * j / 3, h, pen);
        c.drawLine(0, h * j / 3, w, h * j / 3, pen);
      }
    if (guides[1]) c.drawRect(.1f * w, .1f * h, .9f * w, .9f * h, pen);
    if (guides[2]) {
      pen.setColor(Editor.mint);
      c.drawLine(w / 2, 0, w / 2, h, pen);
      c.drawLine(0, h / 2, w, h / 2, pen);
    }
    if (guides[3] || guides[4]) {
      float ratio = guides[3] ? 9f / 16 : 1,
          dx = Math.max(0, (w - h * ratio) / 2),
          dy = Math.max(0, (h - w / ratio) / 2);
      pen.setStyle(Paint.Style.FILL);
      pen.setColor(0xb0000000);
      c.drawRect(0, 0, dx, h, pen);
      c.drawRect(w - dx, 0, w, h, pen);
      c.drawRect(0, 0, w, dy, pen);
      c.drawRect(0, h - dy, w, h, pen);
    }
  }

  void choices(String title, String[] names, IntConsumer run) {
    new ToolPanel(e).setTitle(title).setGrid(names, (p, i) -> run.accept(i)).show();
  }

  void menu() {
    if (!e.ready || e.busy) return;
    e.pause();
    choices(
        "Studio",
        new String[] {
          "Subtitles",
          "Rewrite text",
          "Timing",
          "Style",
          "Beat tools",
          "Review",
          "View options",
          "Project report"
        },
        i -> {
          switch (i) {
            case 0:
              files();
              break;
            case 1:
            case 2:
            case 3:
            case 4:
              batch(i);
              break;
            case 5:
              review();
              break;
            case 6:
              view();
              break;
            case 7:
              report();
              break;
          }
        });
  }

  void view() {
    String[] names = {
      "Thirds grid",
      "Title safe area",
      "Center axes",
      "9:16 crop preview",
      "Square crop preview",
      "Hide captions",
      "Hide handles",
      "Frame selected text",
      "Frame current clip",
      "Clear view options"
    };
    for (int i = 0; i < 7; i++)
      if (i < 5 ? guides[i] : i == 5 ? hide : clean) names[i] = "✓ " + names[i];
    choices(
        "Preview only",
        names,
        i -> {
          if (i < 5) {
            guides[i] = !guides[i];
            if (i >= 3) guides[7 - i] = false;
          } else if (i == 5) hide = !hide;
          else if (i == 6) clean = !clean;
          else if (i == 9) reset();
          else {
            int k = e.clips.index(e.pos), a = e.clips.start[k], b = e.clips.end(k);
            if (i == 7) {
              if (e.selected == null) {
                e.toast("Select a text layer first.");
                return;
              }
              a = e.selected.start;
              b = e.selected.end;
            }
            e.timeline.zoom =
                Math.max(1, Math.min(400, .86f * Math.min(7200, e.duration) / (b - a)));
            e.seek(a + (b - a) / 2);
            e.timeline.focus();
          }
          e.update();
        });
  }

  void report() {
    int words = 0, synced = 0, keys = 0;
    ArrayList<Cue> all = sorted(e.cues);
    for (Cue q : all) {
      words += q.words().length;
      if (q.timed()) synced++;
      keys += q.keys.size();
    }
    new ToolPanel(e)
        .setTitle("Project report")
        .setMessage(
            e.time(e.duration)
                + " total   ·   "
                + e.time(e.out - e.in)
                + " trim\n\n"
                + e.clips.size()
                + " video clips   ·   "
                + e.beats.size()
                + " beats\n"
                + all.size()
                + " captions   ·   "
                + words
                + " words\n"
                + synced
                + " word-synced lines   ·   "
                + keys
                + " text keyframes")
        .show();
  }

  void attempt(Runnable action) {
    try {
      action.run();
    } catch (IllegalArgumentException ex) {
      e.toast(ex.getMessage());
    }
  }

  void prompt(
      String title, String label, String second, boolean numeric, BiConsumer<String, String> run) {
    ToolPanel panel = new ToolPanel(e);
    LinearLayout box = panel.column();
    EditText first = new EditText(e), next = new EditText(e);
    first.setFilters(
        new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(256)});
    next.setFilters(first.getFilters());
    first.setHint(label);
    first.setSingleLine();
    box.addView(first, -1, -2);
    if (numeric) first.setInputType(4098);
    if (second != null) {
      next.setHint(second);
      next.setSingleLine();
      box.addView(next, -1, -2);
    }
    panel
        .setTitle(title)
        .setView(box)
        .setPositiveButton(
            "Apply",
            (p, i) ->
                attempt(() -> run.accept(first.getText().toString(), next.getText().toString())))
        .show();
  }

  static final String[][] commands = {
    {},
    {
      "Find and replace",
      "Clean spacing",
      "Remove punctuation",
      "Balance two lines",
      "Flatten line breaks",
      "Strip bracket notes",
      "Collapse repeated words",
      "Add prefix or suffix",
      "Sentence case",
      "Normalize smart quotes"
    },
    {
      "Shift captions",
      "Stretch to trim",
      "Snap starts to beats",
      "Close gaps",
      "Trim overlaps",
      "Fixed duration",
      "Adjust ends",
      "Adjust starts",
      "Overlap into next",
      "Space evenly in trim",
      "Clip edges to trim"
    },
    {
      "Apply project style",
      "Highlight keyword",
      "Clear highlights",
      "Text opacity",
      "Font size",
      "Difference blend",
      "Remove motion",
      "Clear word sync",
      "Line spacing",
      "Outline width",
      "Fade in and out",
      "Position vertically"
    },
    {
      "Insert half beats",
      "Keep alternate beats",
      "Shift beat grid",
      "Mark caption starts",
      "Mark word taps",
      "Mark video cuts",
      "Thin close beats"
    }
  };

  void batch(int group) {
    String scope = group == 4 ? "Beats inside trim" : "All text layers";
    choices(
        scope,
        commands[group],
        op -> {
          String name = commands[group][op];
          BiConsumer<String, String> run = (a, b) -> apply(group, op, a, b);
          if (group == 1 && op == 0)
            prompt(name, "Find, case sensitive", "Replace with", false, run);
          else if (group == 1 && op == 7) prompt(name, "Prefix", "Suffix", false, run);
          else if (group == 3 && op == 1) prompt(name, "Whole word", null, false, run);
          else if (group == 3 && op == 5)
            choices(
                name,
                new String[] {"Enable", "Disable"},
                i -> attempt(() -> run.accept("" + i, "")));
          else if (group == 3 && (op == 3 || op == 4 || op >= 8))
            prompt(
                name,
                new String[] {
                      "Opacity 0–100%",
                      "Size 3–26%",
                      "",
                      "",
                      "",
                      "Line height 80–180%",
                      "Width 0–10",
                      "Each fade in ms",
                      "Height from top 0–100%"
                    }
                    [op - 3],
                null,
                true,
                run);
          else if (group == 2 && (op == 0 || op == 2 || op >= 5 && op <= 8)
              || group == 4 && (op == 2 || op == 6))
            prompt(
                name,
                op == 2 && group == 2
                    ? "Maximum distance in ms"
                    : op == 6 && group == 4 ? "Minimum gap in ms" : "Milliseconds",
                null,
                true,
                run);
          else
            new ToolPanel(e)
                .setTitle(name)
                .setMessage(
                    scope
                        + ". Undo restores the previous edit."
                        + (group == 1
                            ? "\n"
                                + "Changing word counts clears timings and highlights on affected"
                                + " lines."
                            : ""))
                .setPositiveButton("Apply", (p, j) -> attempt(() -> run.accept("", "")))
                .show();
        });
  }

  void apply(int group, int op, String a, String b) {
    if (group == 4) {
      TreeSet<Integer> result =
          markers(
              e.beats,
              sorted(e.cues),
              e.clips.start,
              op,
              a.isEmpty() && op != 2 && op != 6 ? 0 : number(a, op == 2 ? -3600000 : 1, 3600000),
              e.in,
              e.out);
      require(!result.equals(e.beats), "No matching beat changes.");
      e.beats.clear();
      e.beats.addAll(result);
    } else {
      ArrayList<Cue> copy;
      try {
        copy = e.decode(e.encode(e.cues));
      } catch (Exception ex) {
        throw new IllegalArgumentException("Unable to copy layers.");
      }
      ArrayList<Cue> list = sorted(copy);
      require(!list.isEmpty(), "Add text first.");
      if (group == 2) {
        boolean signed = op == 0 || op == 6 || op == 7;
        int value =
            signed || op == 2 || op == 5 || op == 8 ? number(a, signed ? -3600000 : 0, 3600000) : 0;
        timing(list, op, value, e.in, e.out, e.duration, e.beats);
      } else {
        Cue preset = e.defaultStyle();
        int total = 0;
        for (Cue q : list) {
          if (group == 1) rewrite(q, op, a, b);
          else style(q, op, a, preset);
          total += q.line.length();
          require(total <= 500000, "Too much text for one project.");
        }
      }
      require(
          !e.encode(copy).toString().equals(e.encode(e.cues).toString()), "No matching changes.");
      int idx = e.cues.indexOf(e.selected);
      e.cues = copy;
      e.selected = idx < 0 ? null : copy.get(idx);
      e.tail = false;
      hide = false;
    }
    e.save();
    e.update();
    e.toast("Applied · Undo available");
  }

  void review() {
    String[] names = {
      "Search captions",
      "Overlapping lines",
      "Under 250 ms",
      "Over 4 words/sec",
      "Lines over 42 characters",
      "Outside trim edges",
      "Missing word sync",
      "Consecutive duplicates",
      "Gaps over 2 seconds",
      "Long holds over 6 seconds"
    };
    choices(
        "Review",
        names,
        i -> {
          if (i == 0)
            prompt(names[i], "Search text", null, false, (a, b) -> results(i, a, names[i]));
          else results(i, "", names[i]);
        });
  }

  void results(int op, String query, String title) {
    ArrayList<Cue> hits = Captions.review(e.cues, op, query, e.in, e.out);
    if (hits.isEmpty()) {
      e.toast("No matches.");
      return;
    }
    page(title, hits, 0);
  }

  void page(String title, List<Cue> hits, int start) {
    int n = Math.min(40, hits.size() - start);
    String[] rows = new String[n];
    for (int j = 0; j < n; j++) {
      Cue q = hits.get(start + j);
      rows[j] =
          e.time(q.start)
              + "   "
              + q.line.substring(0, Math.min(q.line.length(), 70)).replace('\n', ' ');
    }
    ToolPanel panel =
        new ToolPanel(e)
            .setTitle(title + " · " + hits.size())
            .setItems(
                rows,
                (p, j) -> {
                  Cue q = hits.get(start + j);
                  e.selected = q;
                  e.tail = false;
                  hide = false;
                  e.seek(q.start);
                  e.timeline.focus();
                });
    if (start + n < hits.size())
      panel.setPositiveButton("Next", (p, i) -> page(title, hits, start + n));
    if (start > 0) panel.setNeutralButton("Previous", (p, i) -> page(title, hits, start - 40));
    panel.show();
  }

  void files() {
    new ToolPanel(e)
        .setTitle("Subtitles")
        .setMessage("UTF-8 files. Times start at the trim in-point. Imports add layers.")
        .setGrid(
            new String[] {
              "Import SRT, VTT or LRC",
              "Save SRT",
              "Save WebVTT",
              "Save LRC",
              "Save transcript",
              "Word-by-word SRT",
              "Save beats CSV",
              "Import beats CSV",
              "Copy transcript"
            },
            (p, i) ->
                attempt(
                    () -> {
                      if (i == 8) {
                        String s = render(e.cues, e.in, e.out, 4);
                        require(s.length() < 100000, "Save a file for this transcript.");
                        ((ClipboardManager) e.getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("Transcript", s));
                        return;
                      }
                      boolean read = i == 0 || i == 7;
                      if (!read && i != 6) render(e.cues, e.in, e.out, i);
                      Intent intent =
                          new Intent(
                                  read
                                      ? Intent.ACTION_OPEN_DOCUMENT
                                      : Intent.ACTION_CREATE_DOCUMENT)
                              .addCategory(Intent.CATEGORY_OPENABLE)
                              .setType(
                                  read
                                      ? "*/*"
                                      : new String[] {
                                            "",
                                            "application/x-subrip",
                                            "text/vtt",
                                            "application/octet-stream",
                                            "text/plain",
                                            "application/x-subrip",
                                            "text/csv"
                                          }
                                          [i]);
                      if (!read)
                        intent.putExtra(
                            Intent.EXTRA_TITLE,
                            "Kutlo-"
                                + new String[] {
                                      "",
                                      "captions.srt",
                                      "captions.vtt",
                                      "lyrics.lrc",
                                      "transcript.txt",
                                      "words.srt",
                                      "beats.csv"
                                    }
                                    [i]);
                      try {
                        e.startActivityForResult(intent, 60 + i);
                      } catch (ActivityNotFoundException ex) {
                        e.toast("No file picker installed.");
                      }
                    }))
        .show();
  }

  void fileResult(int req, Uri uri) {
    if (uri == null || !e.ready || e.busy) return;
    int type = req - 60, in = e.in, out = e.out;
    Cue preset = e.defaultStyle();
    SharedPreferences project = e.prefs;
    boolean read = type == 0 || type == 7;
    TreeSet<Integer> beats = new TreeSet<>(e.beats);
    e.busy = true;
    new Thread(
            () -> {
              try {
                ArrayList<Cue> added = new ArrayList<>();
                if (read) {
                  ByteArrayOutputStream data = new ByteArrayOutputStream();
                  try (InputStream stream = e.getContentResolver().openInputStream(uri)) {
                    Archive.copy(stream, data, 2000000);
                  }
                  String source =
                      StandardCharsets.UTF_8
                          .newDecoder()
                          .decode(java.nio.ByteBuffer.wrap(data.toByteArray()))
                          .toString();
                  if (type == 0) {
                    added.addAll(parse(source, in, out, preset));
                    int total = 0;
                    for (Cue q : added) {
                      total += q.line.length();
                      require(q.line.length() <= 10000 && total <= 500000, "Too much text.");
                    }
                  } else {
                    int old = beats.size();
                    for (String row : source.replace("\ufeff", "").split("[\\r\\n]+")) {
                      if (row.trim().equalsIgnoreCase("milliseconds") || row.trim().isEmpty())
                        continue;
                      beats.add(in + number(row, 0, out - in - 1));
                      require(beats.size() <= 50000, "Too many markers.");
                    }
                    require(old != beats.size(), "No new beats found.");
                  }
                } else {
                  String text;
                  if (type == 6) {
                    StringBuilder s = new StringBuilder("milliseconds\n");
                    for (int t : beats.subSet(in, true, out, false)) s.append(t - in).append('\n');
                    text = s.toString();
                  } else text = render(e.cues, in, out, type);
                  try (OutputStream stream = e.getContentResolver().openOutputStream(uri, "wt")) {
                    stream.write(text.getBytes(StandardCharsets.UTF_8));
                  }
                }
                e.runOnUiThread(
                    () -> {
                      e.busy = false;
                      if (e.isDestroyed() || project != e.prefs) return;
                      if (!read) {
                        e.toast("File saved.");
                        return;
                      }
                      if (e.cues.size() + added.size() > 5000) {
                        e.toast("Too many layers.");
                        return;
                      }
                      if (type == 7) e.beats.addAll(beats);
                      else {
                        e.cues.addAll(added);
                        e.selected = added.get(0);
                        e.tail = false;
                        hide = false;
                        e.seek(e.selected.start);
                      }
                      e.save();
                      e.update();
                      e.toast(type == 7 ? "Beats imported." : added.size() + " captions added.");
                    });
              } catch (Exception ex) {
                e.runOnUiThread(
                    () -> {
                      e.busy = false;
                      if (!e.isDestroyed())
                        e.toast(
                            ex instanceof IllegalArgumentException
                                ? ex.getMessage()
                                : "File error. Check format and access.");
                    });
              }
            })
        .start();
  }
}
