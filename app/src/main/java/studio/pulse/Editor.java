package studio.pulse;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

public final class Editor extends Activity {
  final Studio studio = new Studio(this);
  static final int mint = 0xff78e4c0, panel = 0xff222326, bg = 0xff121315;
  LinearLayout root, top, transport;
  FrameLayout shell;
  ToolPanel active;
  FrameLayout stage, frame;
  TextureView texture;
  View overlay;
  Timeline timeline;
  TextView clock, play;
  MediaPlayer player;
  Surface surface;
  Uri uri;
  int duration, pos, in, out, vw, vh;
  Clips clips;
  int playingClip;
  boolean cutting, cutDock, audioMode, audioDock;

  void audioEdit(String op) {
    if (!ready || busy) return;
    pause();
    Tracks.Layer music = tracks.music;
    boolean linked = music.uri == null;
    Clips map = linked ? clips : music.edits;
    if (map == null) {
      toast("Wait for the soundtrack to load.");
      return;
    }
    int offset = linked ? 0 : music.start;
    int t = pos - offset;
    if (t < 0 || t >= map.length) {
      toast("Move the playhead inside the audio.");
      return;
    }
    int i = map.index(t), target = t;
    Clips next;
    try {
      switch (op) {
        case "Cut":
          next = map.split(t);
          break;
        case "Trim L":
          next = map.trim(t, true);
          target = map.start[i];
          break;
        case "Trim R":
          next = map.trim(t, false);
          target = t - 1;
          break;
        case "Delete":
          next = map.remove(i);
          target = Math.min(map.start[i], next.length - 1);
          break;
        case "Copy":
          next = map.copy(i);
          target = map.end(i);
          break;
        case "Left":
          next = map.swap(i, i - 1);
          target = next.start[i - 1];
          break;
        case "Right":
          next = map.swap(i, i + 1);
          target = next.start[i + 1];
          break;
        case "Merge":
          next = map.join(i);
          break;
        case "Beat cut":
          TreeSet<Integer> local = new TreeSet<>();
          for (int beat : beats) if (beat >= offset) local.add(beat - offset);
          next = map.beatCut(i, local);
          break;
        default:
          return;
      }
    } catch (IllegalArgumentException ex) {
      toast(ex.getMessage());
      return;
    }
    if (linked) {
      if (!originalSound) {
        toast("This video has no audio. Use Audio to import a track.");
        return;
      }
      tracks.base = 0;
      tracks.song = 100;
      music.load(uri, 0, next.save());
      if (music.uri == null) return;
      toast("Audio now edits independently of V1.");
    } else {
      music.setEdits(next);
      tracks.remap();
    }
    saveMedia();
    seek((int) Math.min(duration - 1L, (long) offset + target));
    save();
  }

  boolean originalSound;

  void restoreAudio(JSONArray a) throws Exception {
    if (a.length() < 10) return;
    String track = a.getString(5), layout = a.getString(7);
    int start = a.getInt(6);
    Tracks.Layer music = tracks.music;
    if (track.equals(music.uri == null ? "" : music.uri.toString())
        && start == music.start
        && layout.equals(music.saved)
        && tracks.base == a.getInt(8)
        && tracks.song == a.getInt(9)) return;
    tracks.base = a.getInt(8);
    tracks.song = a.getInt(9);
    if (track.isEmpty()) {
      music.clear();
      tracks.wave();
    } else if (music.prepared && track.equals(music.uri.toString())) {
      Clips next = Clips.read(music.edits.sourceLength, layout, Collections.emptySortedSet());
      music.setEdits(next);
      music.saved = layout;
      music.start = start;
      tracks.remap();
      tracks.volume(tracks.base, tracks.song);
      music.sync(false, true);
    } else music.load(Uri.parse(track), start, layout);
    saveMedia();
  }

  boolean seeking;
  long seekAt;

  void seekSource(int ms) {
    seeking = true;
    seekAt = android.os.SystemClock.elapsedRealtime();
    player.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
  }

  int position() {
    if (seeking && android.os.SystemClock.elapsedRealtime() - seekAt < 800) return pos;
    int source = player.getCurrentPosition();
    return Math.max(
        clips.start[playingClip],
        Math.min(clips.end(playingClip), source - clips.shift(playingClip)));
  }

  void setClips(Clips next) {
    clips = next;
    duration = next.length;
    cuts.clear();
    for (int i = 1; i < clips.size(); i++) cuts.add(clips.start[i]);
  }

  void cutMode(boolean on) {
    pause();
    selected = null;
    tail = false;
    cutting = on;
    audioMode = false;
    update();
    timeline.focus();
  }

  void changeClip(String op) {
    if (!ready || busy) return;
    pause();
    int i = clips.index(pos),
        a = clips.start[i],
        b = clips.end(i),
        target = pos,
        first = in,
        finish = out;
    Clips next;
    try {
      switch (op) {
        case "Cut":
          next = clips.split(pos);
          break;
        case "Trim L":
        case "Trim R":
        case "Delete":
          if (op.equals("Trim L")) {
            next = clips.trim(pos, true);
            b = pos;
          } else if (op.equals("Trim R")) {
            next = clips.trim(pos, false);
            a = pos;
          } else next = clips.remove(i);
          target = op.equals("Trim R") ? a - 1 : Math.min(a, next.length - 1);
          first = Clips.ripple(in, a, b);
          finish = Clips.ripple(out, a, b);
          if (finish <= first) {
            first = 0;
            finish = next.length;
          }
          break;
        case "Copy":
          next = clips.copy(i);
          target = b;
          if (in >= b) first += b - a;
          if (out >= b) finish += b - a;
          break;
        case "Left":
          next = clips.swap(i, i - 1);
          target = next.start[i - 1];
          break;
        case "Right":
          next = clips.swap(i, i + 1);
          target = next.start[i + 1];
          break;
        case "Beat cut":
          next = clips.beatCut(i, beats);
          toast((next.size() - clips.size()) + " cuts added");
          break;
        case "Merge":
          next = clips.join(i);
          break;
        default:
          return;
      }
    } catch (IllegalArgumentException ex) {
      toast(ex.getMessage());
      return;
    }
    in = first;
    out = finish;
    setClips(next);
    selected = null;
    cutting = true;
    tail = false;
    if (!op.equals("Beat cut") && !op.equals("Cut") && !op.equals("Merge")) {
      timeline.loadStrip();
      tracks.remap();
    }
    seek(target);
    timeline.focus();
    save();
  }

  void nextSection() {
    int edge = clips.end(playingClip);
    if (edge >= out || edge >= duration) {
      pause();
      seek(in);
      return;
    }
    boolean skip = clips.shift(playingClip) != clips.shift(playingClip + 1);
    playingClip++;
    pos = edge;
    if (skip) seekSource(clips.source[playingClip]);
    if (!player.isPlaying()) player.start();
    tracks.sync(true, skip);
    update();
    root.removeCallbacks(tick);
    root.postOnAnimation(tick);
  }

  boolean ready, busy, tail;
  ArrayList<Cue> cues = new ArrayList<>();
  Cue selected;
  SharedPreferences prefs;

  int d(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  LinearLayout row() {
    LinearLayout r = new LinearLayout(this);
    r.setGravity(17);
    return r;
  }

  TextView button(LinearLayout r, String s, Runnable action) {
    TextView v = new TextView(this);
    v.setText(s);
    v.setTextSize(14);
    v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setTextColor(0xfff5f5f3);
    v.setGravity(17);
    v.setPadding(d(12), 0, d(12), 0);
    v.setMinWidth(d(48));
    v.setBackgroundResource(android.R.drawable.list_selector_background);
    v.setOnClickListener(
        a -> {
          if (!busy) action.run();
        });
    Projects.press(v);
    r.addView(v, -2, d(48));
    return v;
  }

  void icon(TextView v, String name, int color) {
    if (name.equals(v.getTag())) return;
    if (v.isLaidOut()) Projects.enter(v, d(3), 0, 125);
    v.setTag(name);
    v.setText("");
    v.setContentDescription(name);
    v.setPadding(0, 0, 0, 0);
    v.setCompoundDrawables(null, null, null, null);
    v.setBackground(
        new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff),
            new android.graphics.drawable.InsetDrawable(new Glyph(name, color, d(22)), d(12)),
            null));
    v.setLayoutParams(
        new LinearLayout.LayoutParams(
            d(getResources().getConfiguration().screenWidthDp < 354 ? 39 : 46), d(46)));
    if (name.equals("Beat") || name.equals("Collapse") || name.equals("Expand")) {
      v.setBackgroundResource(android.R.drawable.list_selector_background);
      v.setGravity(17);
      v.setCompoundDrawables(null, new Glyph(name, color, d(21)), null, null);
    }
  }

  void accent(TextView v) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(mint);
    g.setCornerRadius(d(14));
    v.setBackground(g);
    v.setTextColor(bg);
  }

  void flex(LinearLayout r, View v) {
    r.addView(v, new LinearLayout.LayoutParams(0, -1, 1));
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    Art.fonts.put("Anton", Typeface.createFromAsset(getAssets(), "Anton-Regular.ttf"));
    prefs = getSharedPreferences("project", 0);
    root =
        new LinearLayout(this) {
          @Override
          protected void onMeasure(int width, int height) {
            if (active != null && active.page.getParent() == this) {
              int available =
                  MeasureSpec.getSize(height)
                      - getPaddingTop()
                      - getPaddingBottom()
                      - (transport.getVisibility() == View.GONE ? 0 : d(52));
              active.page.getLayoutParams().height =
                  Math.min(active.preferredHeight, Math.max(0, available));
            }
            super.onMeasure(width, height);
          }
        };
    root.setOrientation(1);
    root.setBackgroundColor(bg);
    shell = new FrameLayout(this);
    shell.addView(root);
    projects = new Projects(this);
    shell.addView(projects);
    setContentView(shell);
    root.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(
              i.getSystemWindowInsetLeft() + d(6),
              i.getSystemWindowInsetTop() + d(6),
              i.getSystemWindowInsetRight() + d(6),
              (Build.VERSION.SDK_INT >= 30
                      ? Math.max(
                          i.getSystemWindowInsetBottom(),
                          i.getInsets(WindowInsets.Type.ime()).bottom)
                      : i.getSystemWindowInsetBottom())
                  + d(6));
          return i;
        });
    top = row();
    root.addView(top, -1, d(52));
    TextView title =
        heading =
            button(
                top,
                "Kutlo",
                () -> {
                  if (wide) expandPreview();
                  projects.showHome();
                });
    title.setSingleLine();
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    title.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    title.setContentDescription("Back to projects");
    title.setCompoundDrawables(new Glyph("Back", mint, d(21)), null, null, null);
    title.setCompoundDrawablePadding(d(5));
    title.setPadding(d(4), 0, 0, 0);
    title.setLetterSpacing(0);
    title.setTextSize(16);
    title.setTextColor(-1);

    undo = button(top, "↶", () -> history(true));
    redo = button(top, "↷", () -> history(false));
    undo.setContentDescription("Undo");
    redo.setContentDescription("Redo");
    for (TextView v : new TextView[] {undo, redo}) {
      v.setTextSize(23);
      v.setPadding(0, 0, 0, 0);
      v.setAlpha(.35f);
    }

    icon(undo, "Undo", -1);
    icon(redo, "Redo", -1);
    TextView exportAction = button(top, "Export", this::export);
    accent(exportAction);
    exportAction.setSingleLine();
    exportAction.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, 1);
    exportAction.setLayoutParams(new LinearLayout.LayoutParams(d(91), d(42)));
    stage = new FrameLayout(this);
    root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    stage.setBackgroundColor(0xff070708);
    LinearLayout intro = new LinearLayout(this);
    intro.setOrientation(1);
    intro.setGravity(17);
    stage.addView(intro);
    ImageView icon = new ImageView(this);
    icon.setImageResource(getResources().getIdentifier("icon", "drawable", getPackageName()));
    intro.addView(icon, d(80), d(80));
    button(intro, "Start a lyric edit", this::pick).setTextSize(22);
    button(intro, "+   Choose a video", this::pick).setTextColor(mint);
    frame = new FrameLayout(this);
    stage.addView(frame);
    frame.setVisibility(View.INVISIBLE);
    texture = new TextureView(this);
    frame.addView(texture);
    tracks = new Tracks(this);
    overlay =
        new View(this) {
          protected void onDraw(Canvas c) {
            preview(c);
          }
        };
    overlay.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    frame.addView(overlay);
    overlay.setOnTouchListener(new Transform());
    stage.addOnLayoutChangeListener((v, a, b1, c, f, g, h, i, j) -> fit());
    LinearLayout bar = transport = row();
    root.addView(bar, -1, d(52));
    clock =
        button(
            bar,
            "00:00.000",
            () -> {
              pause();
              seek(in);
            });
    clock.setOnLongClickListener(
        v -> {
          jumpTime();
          return true;
        });
    clock.setContentDescription("Return to trim start. Hold to go to a time.");
    clock.setTypeface(Typeface.MONOSPACE);
    clock.setTextSize(12);
    clock.setTextColor(0xffeef0f3);
    clock.setPadding(d(5), 0, 0, 0);
    clock.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    clock.setSingleLine();
    clock.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, 1);
    clock.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    TextView back =
        button(
            bar,
            "",
            () -> {
              pause();
              seek(TrackTime.step(pos, -1, duration, sourceFps));
            });
    icon(back, "Previous", 0xffcdd1d6);
    back.setContentDescription("Previous frame. Hold for previous marker.");
    back.setOnLongClickListener(
        v -> {
          if (ready && !busy && active == null) jump(false);
          return true;
        });
    play = button(bar, "", this::toggle);
    icon(play, "Play", mint);
    TextView forward =
        button(
            bar,
            "",
            () -> {
              pause();
              seek(TrackTime.step(pos, 1, duration, sourceFps));
            });
    icon(forward, "Next", 0xffcdd1d6);
    forward.setContentDescription("Next frame. Hold for next marker.");
    forward.setOnLongClickListener(
        v -> {
          if (ready && !busy && active == null) jump(true);
          return true;
        });
    play.setOnLongClickListener(
        v -> {
          loopPreview();
          return true;
        });
    LinearLayout right = row();
    right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    bar.addView(right, d(getResources().getConfiguration().screenWidthDp < 354 ? 78 : 94), -1);
    TextView beat = button(right, "", this::beat);
    icon(beat, "Beat", 0xffffb58e);
    beat.setContentDescription("Toggle beat. Hold for BPM.");
    beat.setOnLongClickListener(
        v -> {
          if (ready && !busy && active == null) tempo();
          return true;
        });
    expand = button(right, "", this::expandPreview);
    icon(expand, "Expand", -1);
    for (TextView v : new TextView[] {beat, expand})
      v.setLayoutParams(new LinearLayout.LayoutParams(0, d(46), 1));
    right.setWeightSum(2);
    timeline = new Timeline();
    int height = getResources().getConfiguration().screenHeightDp;
    root.addView(timeline, -1, d(Math.max(132, Math.min(268, height * .275f))));
    dock = row();
    dockScroll = new HorizontalScrollView(this);
    dockScroll.setFillViewport(true);
    dockScroll.setHorizontalScrollBarEnabled(false);
    dockScroll.addView(dock, -2, -1);
    root.addView(dockScroll, -1, d(76));
    dock.setBackgroundColor(0xff191a1d);
    rebuildDock();
    projects.launch = b == null;
    projects.showHome();
  }

  TextView expand;
  boolean wide;

  void expandPreview() {
    if (active != null) return;
    wide = !wide;
    if (!wide) {
      Projects.enter(timeline, d(14), 0, 185);
      Projects.enter(dockScroll, d(9), 25, 165);
    }
    Projects.enter(transport, d(6), 0, 155);
    overlay.invalidate();
    timeline.setVisibility(wide ? View.GONE : View.VISIBLE);
    dockScroll.setVisibility(wide ? View.GONE : View.VISIBLE);
    icon(expand, wide ? "Collapse" : "Expand", -1);
    expand.setLayoutParams(new LinearLayout.LayoutParams(0, d(46), 1));
  }

  final Sequence sequence = new Sequence(this);
  final TreeSet<Integer> beats = new TreeSet<>(), cuts = new TreeSet<>();

  static TreeSet<Integer> parseMarkers(String source) {
    TreeSet<Integer> points = new TreeSet<>();
    for (String str : source.split(",")) if (!str.isEmpty()) points.add(Integer.parseInt(str));
    return points;
  }

  void beat() {
    if (!ready || active != null) return;
    int t = player.isPlaying() ? position() : pos;
    Integer nearby = beats.ceiling(t - 45);
    if (nearby != null && nearby <= t + 45) beats.remove(nearby);
    else beats.add(t);
    save();
    timeline.invalidate();
  }

  String beatString() {
    StringJoiner joined = new StringJoiner(",");
    for (int b : beats) joined.add("" + b);
    return joined.toString();
  }

  void tempo() {
    if (!ready) return;
    pause();
    ToolPanel panel = new ToolPanel(this).setTitle("BPM");
    panel.closed = this::pause;
    LinearLayout box = panel.column();
    EditText bpm = new EditText(this);
    bpm.setInputType(
        android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    bpm.setText(prefs.getString("bpm", "120"));
    bpm.setContentDescription("Tempo in beats per minute");
    bpm.setSelectAllOnFocus(true);
    bpm.setHint("BPM");
    LinearLayout row = row();
    box.addView(row);
    flex(row, bpm);
    int[] anchor = {pos}, opts = {0, 1};
    TextView hint =
        panel.label(
            "Align the playhead to a beat. The grid fills the trim in both directions.",
            14,
            0xffc7cacf);
    button(
        row,
        "Tap tempo",
        new Runnable() {
          long first, lastTap;
          int taps;

          public void run() {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastTap > 3000 || taps == 0) {
              first = now;
              taps = 0;
            }
            lastTap = now;
            taps++;
            if (taps > 1 && now > first)
              bpm.setText(
                  String.format(java.util.Locale.US, "%.2f", 60000d * (taps - 1) / (now - first)));
            hint.setText(taps + " taps · tap steadily on each beat");
          }
        });
    button(
        row,
        "Detect",
        () -> {
          int[] estimate = TrackTime.detect(tracks.energy, in, out);
          if (estimate == null) {
            hint.setText(
                tracks.energy == null
                    ? "Audio unavailable or still loading."
                    : "No steady pulse found. Enter BPM or tap the tempo.");
            return;
          }
          bpm.setText(String.format(Locale.US, "%.1f", estimate[0] / 10d));
          anchor[0] = estimate[1];
          hint.setText(
              "Estimated beat "
                  + String.format(Locale.US, "%.3f s", anchor[0] / 1000d)
                  + ". Choose Playhead or detected for this offset.");
        });

    box.addView(
        ToolPanel.choices(
            this, new String[] {"Playhead or detected", "Trim start", "Audio start"}, opts, 0),
        -1,
        d(48));
    box.addView(
        ToolPanel.choices(
            this, new String[] {"½ beat", "Every beat", "2 beats", "4 beats"}, opts, 1),
        -1,
        d(48));
    CheckBox replace = new CheckBox(this);
    replace.setText("Replace markers inside trim");
    replace.setChecked(true);
    box.addView(replace);
    box.addView(hint);
    panel
        .setView(box)
        .setNeutralButton(
            "Clear beats",
            (a, b) -> {
              beats.subSet(in, true, out, false).clear();
              save();
              timeline.invalidate();
            })
        .setPositiveButton("Apply", null)
        .show();
    panel
        .getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                String value = bpm.getText().toString().trim().replace(',', '.');
                int origin =
                    opts[0] == 0
                        ? anchor[0]
                        : opts[0] == 1 ? in : tracks.music.uri == null ? 0 : tracks.music.start;
                TreeSet<Integer> points =
                    TrackTime.grid(
                        Double.parseDouble(value),
                        origin,
                        in,
                        out,
                        new double[] {.5, 1, 2, 4}[opts[1]]);
                if (replace.isChecked()) beats.subSet(in, true, out, false).clear();
                beats.addAll(points);
                prefs.edit().putString("bpm", value).apply();
                save();
                panel.dismiss();
                timeline.invalidate();
                toast(points.size() + " grid markers · " + value + " BPM");
              } catch (NumberFormatException ex) {
                bpm.setError("Enter BPM");
              } catch (IllegalArgumentException ex) {
                bpm.setError(ex.getMessage());
              }
            });
  }

  void jump(boolean next) {
    pause();
    TreeSet<Integer> points = new TreeSet<>(beats);
    points.addAll(cuts);
    if (tracks.music.edits != null)
      for (int edge : tracks.music.edits.start) {
        long marker = (long) tracks.music.start + edge;
        if (marker < duration) points.add((int) marker);
      }
    points.removeIf(marker -> marker < 0 || marker >= duration);
    if (selected != null) points.addAll(selected.keys.keySet());
    Integer t = next ? points.higher(pos) : points.lower(pos);
    if (t == null) toast("No more markers in this direction.");
    else seek(t);
  }

  void keys() {
    pause();
    Cue q = selected;
    if (q == null || pos < q.start || pos >= q.end) {
      toast("Select a caption and scrub inside its duration.");
      return;
    }
    int t = pos;
    float[] values = q.local(t);
    float[] savedKey = q.keys.get(t);
    int oldGlow = q.glow, oldSpacing = q.spacing;
    ToolPanel keyPanel = new ToolPanel(this);
    keyPanel.hideTransport = true;
    keyPanel.closed =
        () -> {
          if (savedKey == null) q.keys.remove(t);
          else q.keys.put(t, savedKey);
          q.glow = oldGlow;
          q.spacing = oldSpacing;
          overlay.invalidate();
        };
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(20), 0, d(20), 0);
    String[] names = {"Scale", "Rotation", "Opacity", "Glow radius", "Letter spacing"};
    int[] low = {10, -180, 0, 0, -5},
        high = {300, 180, 100, 60, 30},
        initial =
            {
              Math.round(values[2]), Math.round(values[3]), Math.round(values[4]), q.glow, q.spacing
            };
    SeekBar[] sliders = new SeekBar[5];
    for (int j = 0; j < 5; j++) {
      int i = j;
      TextView caption = new TextView(this);
      box.addView(caption);
      SeekBar v = sliders[i] = new SeekBar(this);
      v.setMax(high[i] - low[i]);
      v.setContentDescription(names[i]);
      v.setOnSeekBarChangeListener(
          new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean user) {
              caption.setText(names[i] + "    " + (n + low[i]) + (i == 1 ? "°" : "%"));
              if (user) {
                if (i < 3) {
                  values[i + 2] = n + low[i];
                  q.keys.put(t, values);
                } else if (i == 3) q.glow = n + low[i];
                else q.spacing = n + low[i];
                overlay.invalidate();
              }
            }

            public void onStartTrackingTouch(SeekBar s) {}

            public void onStopTrackingTouch(SeekBar s) {}
          });
      v.setProgress(initial[i] - low[i]);
      caption.setText(names[i] + "    " + initial[i] + (i == 1 ? "°" : "%"));
      box.addView(v, -1, d(42));
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(box);
    keyPanel
        .setTitle("Keyframe   " + time(t))
        .setMessage(
            "Save, then drag the caption to set its position. Glow and spacing apply to the entire"
                + " caption.")
        .setView(scroll)
        .setPositiveButton(
            "Save",
            (a, b) -> {
              for (int i = 0; i < 3; i++) values[i + 2] = sliders[i].getProgress() + low[i];
              q.glow = sliders[3].getProgress();
              q.spacing = sliders[4].getProgress() + low[4];
              q.keys.put(t, values);
              update();
              save();
            })
        .setNeutralButton(
            "Remove",
            (a, b) -> {
              q.keys.remove(t);
              update();
              save();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  JSONArray serializeKeys(Cue q) {
    JSONArray arr = new JSONArray();
    for (Map.Entry<Integer, float[]> k : q.keys.entrySet()) {
      JSONArray row = new JSONArray();
      row.put(k.getKey());
      for (float v : k.getValue()) row.put(Float.valueOf(v));
      arr.put(row);
    }
    return arr;
  }

  Projects projects;
  final Archive archive = new Archive(this);

  @Override
  public void onBackPressed() {
    if (active != null) {
      active.cancel();
      return;
    }
    if (busy) return;
    if (wide) {
      expandPreview();
      return;
    }
    if (projects.getVisibility() != View.VISIBLE && cutting) {
      cutMode(false);
      return;
    }
    if (projects.getVisibility() != View.VISIBLE && selected != null) {
      selected = null;
      tail = false;
      update();
      return;
    }
    if (projects.getVisibility() != View.VISIBLE) projects.showHome();
    else super.onBackPressed();
  }

  Tracks tracks;
  final Grade grade = new Grade(this);
  Bitmap snapshot, inset;

  // Geometry is in video coordinates. Selection guides never enter the export canvas.
  RectF boundsFor(Cue q) {
    float w = overlay.getWidth(), h = overlay.getHeight();
    float[] p = q.pose(pos, w, h);
    float x = p[0] * w, y = p[1] * h;
    Paint paint = new Paint(3);
    paint.setTypeface(Art.fonts.getOrDefault(q.font, Art.normal));
    paint.setLetterSpacing(q.spacing / 100f);
    paint.setTextSize(w * q.size / 100f);
    float max = 1;
    for (String line : q.display(q.line).split("\n")) max = Math.max(max, paint.measureText(line));
    paint.setTextSize(paint.getTextSize() * Math.min(1, w * q.fit() / max));
    String[] shown = q.display(q.at(pos)).split("\n");
    float width = 0;
    for (String line : shown) width = Math.max(width, paint.measureText(line));
    float hw = width * p[2] / 200 + d(6),
        hh = shown.length * paint.getTextSize() * q.lineStep() * p[2] / 200 + d(5);
    return new RectF(x - hw, y - hh, x + hw, y + hh);
  }

  boolean hit(Cue q, float x, float y) {
    if (q.at(pos).isEmpty()) return false;
    RectF b = boundsFor(q);
    float[] point = {x, y};
    Matrix m = new Matrix();
    m.setRotate(-q.pose(pos)[3], b.centerX(), b.centerY());
    m.mapPoints(point);
    b.inset(-d(8), -d(8));
    return b.contains(point[0], point[1]);
  }

  boolean manipulating;

  void guides(Canvas c) {
    if (ready && !busy) studio.draw(c);
    if (studio.clean || studio.hide) return;
    if (wide
        || !ready
        || busy
        || draft != null
        || timingWave != null
        || selected == null
        || selected.take != null
        || player.isPlaying()
        || selected.at(pos).isEmpty()) return;
    Paint p = new Paint(3);
    p.setColor(mint);
    p.setStrokeWidth(Math.max(1, d(1)));
    RectF b = boundsFor(selected);
    if (manipulating) {
      if (Math.abs(b.centerX() - c.getWidth() / 2f) < 1)
        c.drawLine(b.centerX(), 0, b.centerX(), c.getHeight(), p);
      if (Math.abs(b.centerY() - c.getHeight() / 2f) < 1)
        c.drawLine(0, b.centerY(), c.getWidth(), b.centerY(), p);
    }
    c.save();
    c.rotate(selected.pose(pos)[3], b.centerX(), b.centerY());
    p.setStyle(Paint.Style.STROKE);
    p.setAlpha(195);
    c.drawRoundRect(b, d(3), d(3), p);
    p.setStyle(Paint.Style.FILL);
    p.setAlpha(255);
    c.drawCircle(b.left, b.centerY(), d(3), p);
    c.drawCircle(b.right, b.centerY(), d(3), p);
    c.restore();
  }

  final class Transform implements View.OnTouchListener {
    Cue q;
    float ax, ay, x, y, dist;
    int size, t;
    boolean pinching, dragging;
    float[] key;

    float snap(float n, int span) {
      return Math.max(0, Math.min(1, Math.abs(n - .5f) * span < d(5) ? .5f : n));
    }

    public boolean onTouch(View v, MotionEvent event) {
      if (!ready || busy || wide || active != null) return false;
      int a = event.getActionMasked();
      if (a == MotionEvent.ACTION_DOWN) {
        pause();
        ax = event.getX();
        ay = event.getY();
        q = null;
        for (int i = cues.size() - 1; i >= 0; i--)
          if (hit(cues.get(i), ax, ay)) {
            q = cues.get(i);
            break;
          }
        if (q != null && q != selected) {
          selected = q;
          tail = false;
          update();
        }
        if (q == null) q = selected;
        if (q == null) return true;
        t = pos;
        key = q.keys.get(t);
        size = q.size;
        pinching = dragging = false;
        dist = 0;
        x = key != null ? key[0] : tail ? q.x2 : q.x;
        y = key != null ? key[1] : tail ? q.y2 : q.y;
        return true;
      }
      if (q == null || q != selected) return true;
      if (event.getPointerCount() == 2) {
        float span =
            (float) Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1));
        if (dist == 0) {
          dist = Math.max(1, span);
          pinching = true;
        }
        q.size = Math.max(3, Math.min(26, Math.round(size * span / dist)));
        manipulating = true;
        overlay.invalidate();
      } else if (a == MotionEvent.ACTION_MOVE && !pinching) {
        float dx = event.getX() - ax, dy = event.getY() - ay;
        if (!dragging && Math.hypot(dx, dy) < d(4)) return true;
        manipulating = dragging = true;
        float[] delta = q.dragDelta(t, dx, dy, v.getWidth(), v.getHeight());
        float nx = snap(x + delta[0] / v.getWidth(), v.getWidth()),
            ny = snap(y + delta[1] / v.getHeight(), v.getHeight());
        if (key != null) {
          key[0] = nx;
          key[1] = ny;
        } else if (tail) {
          q.x2 = nx;
          q.y2 = ny;
          q.motion = true;
        } else {
          q.x = nx;
          q.y = ny;
        }
        overlay.invalidate();
      }
      if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
        if (manipulating) save();
        manipulating = false;
        q = null;
        overlay.invalidate();
      }
      return true;
    }
  }

  void preview(Canvas c) {
    Bitmap source = null;
    ArrayList<Cue> preview = studio.hide ? studio.empty : cues;
    if (timingWave != null && timingPreview != null) {
      preview = new ArrayList<>(cues);
      preview.remove(selected);
      preview.addAll(timingPreview);
    } else if (draft != null) {
      preview = new ArrayList<>(cues);
      if (editing == null) preview.add(draft);
      else preview.set(cues.indexOf(editing), draft);
    }
    boolean composite = grade.active(pos) || tracks.looks.special();
    if ((composite || Art.inverted(preview, pos)) && texture.isAvailable()) {
      int w = c.getWidth(), h = c.getHeight();
      if (snapshot == null || snapshot.getWidth() != w || snapshot.getHeight() != h)
        snapshot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      source = texture.getBitmap(snapshot);
      if (source != null && grade.active(pos)) source = grade.render(source, pos);
      if (source != null && tracks.video.visible(pos) && tracks.pip.isAvailable()) {
        Rect r = tracks.rect(w, h);
        if (inset == null || inset.getWidth() != r.width() || inset.getHeight() != r.height())
          inset = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888);
        if (tracks.pip.getBitmap(inset) != null)
          tracks.looks.draw(new Canvas(source), inset, r, pos);
      }
    }
    if (composite && source != null) c.drawBitmap(source, 0, 0, null);
    Art.draw(c, preview, pos, source);
    guides(c);
  }

  void saveMedia() {
    SharedPreferences.Editor fx = prefs.edit();
    tracks.looks.save(fx);
    fx.putInt("baseGain", tracks.base).putInt("songGain", tracks.song);
    fx.putString("music", tracks.music.uri == null ? null : tracks.music.uri.toString())
        .putString("pip", tracks.video.uri == null ? null : tracks.video.uri.toString())
        .putInt("musicStart", tracks.music.start)
        .putString("audioCuts", tracks.music.saved)
        .putInt("pipStart", tracks.video.start)
        .putFloat("width", tracks.fraction)
        .putInt("corner", tracks.corner)
        .apply();
  }

  void restoreMedia(boolean restore) {
    tracks.clear();
    tracks.base = restore ? prefs.getInt("baseGain", 0) : 0;
    tracks.song = restore ? prefs.getInt("songGain", 100) : 100;
    tracks.looks.load(restore ? prefs : null);
    tracks.fraction = restore ? prefs.getFloat("width", .42f) : .42f;
    tracks.corner = restore ? prefs.getInt("corner", 1) : 1;
    String music = restore ? prefs.getString("music", null) : null,
        pip = restore ? prefs.getString("pip", null) : null;
    if (music != null)
      tracks.music.load(
          Uri.parse(music), prefs.getInt("musicStart", 0), prefs.getString("audioCuts", ""));
    else tracks.wave();
    if (pip != null) tracks.video.load(Uri.parse(pip), prefs.getInt("pipStart", 0));
    saveMedia();
  }

  void choose(int id) {
    pause();
    Intent picker =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(id == 3 ? "video/*" : "*/*");
    if (id == 2)
      picker.putExtra(
          Intent.EXTRA_MIME_TYPES,
          new String[] {
            "audio/*", "application/ogg", "application/x-flac", "application/octet-stream"
          });
    startActivityForResult(picker, id);
  }

  boolean font(String key) {
    if (key.isEmpty() || Art.fonts.containsKey(key)) return true;
    try (android.os.ParcelFileDescriptor fd =
        getContentResolver().openFileDescriptor(Uri.parse(key), "r")) {
      Typeface face = new Typeface.Builder(fd.getFileDescriptor()).build();
      if (face == null) return false;
      Art.fonts.put(key, face);
      return true;
    } catch (Exception ex) {
      return false;
    }
  }

  void importAsset(int id, Uri u) {
    if (id == 4) {
      if (draft != null) {
        if (font(u.toString())) {
          draft.font = u.toString();
          rememberFont(u);
          refreshFont.run();
        } else toast("Choose a readable TTF or OTF file.");
        return;
      }
      if (selected != null && font(u.toString())) {
        rememberFont(u);
        selected.font = u.toString();
        save();
        update();
      } else toast("Choose a readable TTF or OTF file.");
      return;
    }
    if (id == 2) {
      MediaExtractor x = new MediaExtractor();
      boolean ok = false;
      try {
        x.setDataSource(this, u, null);
        int audio = Mix.firstAudio(x);
        ok = audio >= 0 && Mix.readable(x.getTrackFormat(audio));
      } catch (Exception ignored) {
      } finally {
        x.release();
      }
      if (!ok) {
        toast("Unreadable audio. Try MP3, WAV, FLAC, M4A or Ogg.");
        return;
      }
    }
    (id == 2 ? tracks.music : tracks.video).load(u, pos);
    saveMedia();
    if (id == 2) save();
    update();
  }

  void media(boolean video) {
    if (!ready) {
      pick();
      return;
    }
    pause();
    Tracks.Layer layer = video ? tracks.video : tracks.music;
    if (layer.uri == null) {
      choose(video ? 3 : 2);
      return;
    }
    String[] options =
        video
            ? new String[] {
              "Import muted video here",
              "Move start here",
              "Size and position",
              "Speed, masks and transitions",
              "Remove overlay"
            }
            : new String[] {
              "Replace audio here",
              "Move start here",
              "Restore original sound",
              "Mix levels",
              "Cut audio here"
            };
    new ToolPanel(this)
        .setTitle((video ? "Video overlay" : "Soundtrack") + " · " + time(pos))
        .setGrid(
            options,
            (a, i) -> {
              if (i == 0) {
                choose(video ? 3 : 2);
                return;
              }
              if (layer.uri == null) {
                toast("Import a track first.");
                return;
              }
              if (i == 1) {
                layer.start = pos;
                layer.sync(false, true);
              } else if (video && i == 2) {
                placement();
                return;
              } else if (video && i == 3) {
                tracks.looks.edit();
                return;
              } else if (!video && i == 4) {
                selected = null;
                cutting = audioMode = true;
                tail = false;
                update();
                audioEdit("Cut");
                return;
              } else if (!video && i == 3) {
                Mix.controls(this);
                return;
              } else layer.clear();
              if (!video) {
                if (i == 1) tracks.remap();
                else tracks.wave();
                save();
              }
              saveMedia();
              update();
            })
        .show();
  }

  void placement() {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    int[] corner = {tracks.corner};
    box.addView(
        ToolPanel.choices(
            this,
            new String[] {"Top left", "Top right", "Bottom left", "Bottom right", "Center"},
            corner,
            0),
        -1,
        d(54));
    SeekBar size = new SeekBar(this);
    size.setMin(12);
    size.setMax(100);
    size.setProgress(Math.round(tracks.fraction * 100));
    size.setContentDescription("Overlay size");
    box.addView(size, -1, d(56));
    new ToolPanel(this)
        .setTitle("Overlay placement")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              tracks.corner = corner[0];
              tracks.fraction = size.getProgress() / 100f;
              tracks.layout();
              saveMedia();
              update();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void effects() {
    pause();
    if (selected == null) {
      toast("Select a text layer in Layers.");
      return;
    }
    Cue q = selected;
    new ToolPanel(this)
        .setTitle("Text effects")
        .setItems(
            new String[] {
              (q.invert ? "✓  " : "") + "Invert footage inside letters",
              (q.blur ? "✓  " : "") + "Motion blur",
              "Easing graph",
              "Import TTF or OTF",
              "Reset font",
              "Word animation",
              "Highlight words",
              "Sync words to beats",
              "Parent layer",
              "Save text preset",
              "Load text preset"
            },
            (dialog, i) -> {
              if (i == 0) q.invert = !q.invert;
              if (i == 1) q.blur = !q.blur;
              if (i == 2) {
                graph(q);
                return;
              }
              if (i == 3) {
                choose(4);
                return;
              }
              if (i == 4) q.font = "";
              if (i == 5) {
                new ToolPanel(this)
                    .setTitle("Word animation")
                    .setGrid(
                        new String[] {"Off", "Pop", "Rise", "Fade", "Slide", "Spin", "Punch"},
                        (p, n) -> {
                          q.animation = n;
                          if (n != 0) q.style = 1;
                          seek(q.start);
                          save();
                        })
                    .show();
                return;
              }
              if (i == 6) {
                highlight(q);
                return;
              }
              if (i == 7) {
                if (!q.align(beats)) {
                  toast("Place one marker per word inside this caption.");
                  return;
                }
                seek(q.start);
              }
              if (i == 8) {
                ArrayList<Cue> parents = new ArrayList<>();
                ArrayList<String> labels = new ArrayList<>();
                labels.add("Detach from parent");
                for (Cue other : cues)
                  if (q.canParent(other)) {
                    parents.add(other);
                    labels.add(time(other.start) + "   " + other.line);
                  }
                new ToolPanel(this)
                    .setTitle("Inherit motion")
                    .setItems(
                        labels.toArray(new String[0]),
                        (p, k) -> {
                          q.parent = k == 0 ? null : parents.get(k - 1);
                          update();
                          save();
                        })
                    .show();
                return;
              }
              if (i == 9 || i == 10) {
                textPreset(q, i == 9);
                return;
              }
              update();
              save();
            })
        .show();
  }

  void textPreset(Cue q, boolean store) {
    SharedPreferences bank = getSharedPreferences("textPresets", 0);
    new ToolPanel(this)
        .setTitle(store ? "Save style to slot" : "Apply saved style")
        .setItems(
            new String[] {"Preset 1", "Preset 2", "Preset 3", "Preset 4"},
            (p, i) -> {
              String key = "s" + i;
              if (store) {
                bank.edit()
                    .putString(
                        key,
                        new JSONArray(
                                Arrays.asList(
                                    q.size,
                                    q.color,
                                    q.style,
                                    q.glow,
                                    q.spacing,
                                    q.animation,
                                    q.accent,
                                    q.font,
                                    q.blur,
                                    q.invert,
                                    q.opacity,
                                    q.fadeIn,
                                    q.fadeOut,
                                    q.scaleIn,
                                    q.scaleOut,
                                    q.overlap,
                                    q.upper,
                                    q.outline,
                                    q.leading,
                                    q.align,
                                    q.shadow))
                            .toString())
                    .apply();
                toast("Style saved");
                return;
              }
              try {
                JSONArray a = new JSONArray(bank.getString(key, "[]"));
                Cue t = new Cue("", 0, 100);
                t.size = a.getInt(0);
                t.color = a.getInt(1);
                t.style = a.getInt(2);
                t.glow = a.getInt(3);
                t.spacing = a.getInt(4);
                t.animation = a.getInt(5);
                t.accent = a.getInt(6);
                t.font = a.getString(7);
                t.blur = a.getBoolean(8);
                t.invert = a.getBoolean(9);
                t.opacity = a.optInt(10, 100);
                t.fadeIn = a.optInt(11);
                t.fadeOut = a.optInt(12);
                t.scaleIn = a.optInt(13, 100);
                t.scaleOut = a.optInt(14, 100);
                t.overlap = a.optInt(15);
                t.upper = a.optBoolean(16);
                t.outline = bounded(a, 17, 0, 0, 14);
                t.leading = bounded(a, 18, 104, 70, 200);
                t.align = bounded(a, 19, 0, -1, 1);
                t.shadow = bounded(a, 20, 10, 0, 50);
                if (!font(t.font)) t.font = "";
                q.styleFrom(t);
                update();
                save();
              } catch (JSONException ex) {
                toast("Empty slot");
              }
            })
        .show();
  }

  void highlight(Cue q) {
    ToolPanel panel = new ToolPanel(this).setTitle("Highlight words");
    LinearLayout box = panel.column();
    int[] colors = {0xffffc38e, mint, 0xffff6484, 0xff80bbff, 0xffffffff};
    int[] choice = {0};
    for (int i = 0; i < colors.length; i++) if (q.accent == colors[i]) choice[0] = i;
    box.addView(
        ToolPanel.choices(this, new String[] {"Peach", "Mint", "Rose", "Sky", "White"}, choice, 0));
    TreeSet<Integer> set = new TreeSet<>(q.highlights);
    String[] words = q.words();
    for (int i = 0; i < words.length; i++) {
      int j = i;
      CheckBox b = new CheckBox(this);
      b.setText(words[i]);
      b.setChecked(set.contains(i));
      b.setOnCheckedChangeListener(
          (v, on) -> {
            if (on) set.add(j);
            else set.remove(j);
          });
      box.addView(b);
    }
    panel
        .setView(box)
        .setPositiveButton(
            "Apply",
            (p, i) -> {
              q.highlights.clear();
              q.highlights.addAll(set);
              q.accent = colors[choice[0]];
              if (!set.isEmpty()) q.invert = false;
              save();
              update();
            })
        .show();
  }

  void graph(Cue q) {
    Cue curve = new Cue("", 0, 100);
    curve.motion = true;
    curve.a = q.a;
    curve.b = q.b;
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(18), 0, d(18), 0);
    View plot =
        new View(this) {
          Paint p = new Paint(1);

          protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(bg);
            p.setColor(panel);
            p.setStrokeWidth(d(1));
            for (int j = 0; j <= 4; j++) {
              c.drawLine(w * j / 4, 0, w * j / 4, h, p);
              c.drawLine(0, h * j / 4, w, h * j / 4, p);
            }
            p.setColor(mint);
            p.setStrokeWidth(d(3));
            for (int j = 1; j <= 100; j++)
              c.drawLine(
                  w * (j - 1) / 100f,
                  h * (1 - curve.progress(j - 1)),
                  w * j / 100f,
                  h * (1 - curve.progress(j)),
                  p);
            p.setColor(-1);
            c.drawCircle(w / 3f, h * (1 - curve.a), d(6), p);
            c.drawCircle(2 * w / 3f, h * (1 - curve.b), d(6), p);
          }

          public boolean onTouchEvent(MotionEvent e) {
            getParent().requestDisallowInterceptTouchEvent(true);
            float y = Math.max(0, Math.min(1, 1 - e.getY() / getHeight()));
            if (e.getX() < getWidth() / 2) curve.a = y;
            else curve.b = y;
            invalidate();
            return true;
          }
        };
    box.addView(plot, -1, d(185));
    LinearLayout r = row();
    box.addView(r);
    button(
        r,
        "Linear",
        () -> {
          curve.a = 1f / 3;
          curve.b = 2f / 3;
          plot.invalidate();
        });
    button(
        r,
        "Smooth",
        () -> {
          curve.a = 0;
          curve.b = 1;
          plot.invalidate();
        });
    button(
        r,
        "Ease out",
        () -> {
          curve.a = curve.b = 1;
          plot.invalidate();
        });
    LinearLayout extra = row();
    box.addView(extra);
    button(
        extra,
        "Ease in",
        () -> {
          curve.a = curve.b = 0;
          plot.invalidate();
        });
    button(
        extra,
        "Fast S",
        () -> {
          curve.a = 0.1f;
          curve.b = .9f;
          plot.invalidate();
        });
    button(
        extra,
        "Slow middle",
        () -> {
          curve.a = 1;
          curve.b = 0;
          plot.invalidate();
        });
    new ToolPanel(this)
        .setTitle("Position easing")
        .setMessage("Drag either half vertically. Set Start and End positions to see the motion.")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              q.a = curve.a;
              q.b = curve.b;
              update();
              save();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void fit() {
    if (!ready || stage.getWidth() == 0) return;
    float scale = Math.min(stage.getWidth() / (float) vw, stage.getHeight() / (float) vh);
    frame.setLayoutParams(
        new FrameLayout.LayoutParams(Math.round(vw * scale), Math.round(vh * scale), 17));
  }

  void pick() {
    pause();
    startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("video/*"),
        1);
  }

  protected void onActivityResult(int req, int result, Intent data) {
    super.onActivityResult(req, result, data);
    if (result != RESULT_OK || data == null) {
      if (req == 8 && !sequence.items.isEmpty()) sequence.show();
      return;
    }
    if (req >= 60 && req <= 68) {
      studio.fileResult(req, data.getData());
      return;
    }
    if (req == 8) {
      sequence.result(data);
      return;
    }
    Uri u = data.getData();
    if (u == null) return;
    if (req >= 2 && req <= 4 && !ready) {
      toast("Open your draft again before adding media.");
      return;
    }
    if (req == 20 || req == 21) {
      archive.result(u, req == 20);
      return;
    }
    try {
      getContentResolver().takePersistableUriPermission(u, 1);
    } catch (Exception ignored) {
    }
    if (req != 1) {
      importAsset(req, u);
      return;
    }
    open(u, false, UUID.randomUUID().toString());
  }

  void open(Uri u, boolean restore, String id) {
    busy = true;
    MediaPlayer next = new MediaPlayer();
    try {
      next.setDataSource(this, u);
      next.setOnPreparedListener(
          m -> {
            busy = false;
            if (isDestroyed() || m.getDuration() < 1) {
              m.release();
              return;
            }
            SharedPreferences project = projects.store(id);
            ArrayList<Cue> loaded;
            TreeSet<Integer> savedBeats, savedCuts;
            Clips loadedClips;
            try {
              loaded =
                  restore
                      ? decode(new JSONArray(project.getString("layers", "[]")))
                      : new ArrayList<>();
              savedBeats = parseMarkers(project.getString("beats", ""));
              savedCuts = parseMarkers(project.getString("cuts", ""));
              loadedClips = Clips.read(m.getDuration(), project.getString("clips", ""), savedCuts);
            } catch (Exception invalid) {
              m.release();
              toast("Draft could not be read. Use Recover previous edit in Projects.");
              return;
            }
            projects.activate(id);
            studio.reset();
            styleClipboard = null;
            heading.setText(prefs.getString("name", "Kutlo"));
            timeline.zoom = 1;
            timeline.scrollYpx = 0;
            beats.clear();
            beats.addAll(savedBeats);
            cuts.clear();
            cuts.addAll(savedCuts);
            grade.load(prefs);
            if (player != null) player.release();
            player = m;
            seeking = false;
            m.setOnSeekCompleteListener(
                a -> {
                  if (a == player) seeking = false;
                });
            uri = u;
            setClips(loadedClips);
            out = duration;
            cutting = false;
            audioMode = false;
            playingClip = 0;
            timeline.loadStrip();
            in = pos = 0;
            originalSound = false;
            for (MediaPlayer.TrackInfo info : m.getTrackInfo())
              if (info.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)
                originalSound = true;
            sourceFps = 30;
            vw = Math.max(1, m.getVideoWidth());
            vh = Math.max(1, m.getVideoHeight());
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
              r.setDataSource(this, u);
              try {
                int count =
                    Integer.parseInt(
                        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
                int fps = Math.round(count * 1000f / m.getDuration());
                if (fps >= 1 && fps <= 240) sourceFps = fps;
              } catch (NumberFormatException ignored) {
              }
              int rot = Integer.parseInt(r.extractMetadata(24));
              int w = Integer.parseInt(r.extractMetadata(18)),
                  h = Integer.parseInt(r.extractMetadata(19));
              vw = rot % 180 == 0 ? w : h;
              vh = rot % 180 == 0 ? h : w;
            } catch (Exception ignored) {
            }
            selected = null;
            past.clear();
            future.clear();
            last = null;
            cues.clear();
            cues.addAll(loaded);
            if (restore) {
              int start = project.getInt("in", 0), finish = project.getInt("out", duration);
              if (start >= 0 && finish <= duration && start < finish) {
                pos = in = start;
                out = finish;
              }
            }
            ready = true;
            restoreMedia(restore);
            stage.getChildAt(0).setVisibility(View.GONE);
            frame.setVisibility(View.VISIBLE);
            fit();
            texture.setSurfaceTextureListener(
                new TextureView.SurfaceTextureListener() {
                  public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
                    attach(s);
                  }

                  public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
                    if (ready) player.setSurface(null);
                    return true;
                  }

                  public void onSurfaceTextureUpdated(SurfaceTexture s) {
                    if (grade.active(pos)
                        || tracks.looks.special()
                        || draft != null
                        || Art.inverted(cues, pos)) overlay.invalidate();
                  }

                  public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
                });
            if (texture.isAvailable()) attach(texture.getSurfaceTexture());
            m.setOnCompletionListener(
                a -> {
                  if (a != player || !ready) return;
                  if (loopIn >= 0 && clips.end(playingClip) >= loopOut) {
                    replay();
                    return;
                  }
                  if (clips.end(playingClip) < out) nextSection();
                  else {
                    tracks.sync(false, false);
                    icon(play, "Play", mint);
                    seek(in);
                  }
                });
            update();
            save();
          });
      next.setOnErrorListener(
          (m, a, b) -> {
            busy = false;
            if (player == m) {
              ready = false;
              tracks.clear();
              player = null;
            }
            m.release();
            toast("Video unavailable. Choose another clip.");
            return true;
          });
      next.prepareAsync();
    } catch (Exception e) {
      busy = false;
      next.release();
      toast("Open the video again to grant access.");
    }
  }

  void attach(SurfaceTexture s) {
    if (!ready || player == null || isDestroyed()) return;
    if (surface != null) surface.release();
    surface = new Surface(s);
    player.setSurface(surface);
    seek(pos);
  }

  void pause() {
    loopIn = loopOut = -1;
    root.removeCallbacks(tick);
    if (ready && player.isPlaying()) player.pause();
    if (ready) tracks.sync(false, false);
    icon(play, "Play", mint);
    overlay.invalidate();
  }

  void seek(int t) {
    if (ready) {
      pos = Math.max(0, Math.min(duration - 1, t));
      playingClip = clips.index(pos);
      seekSource(clips.map(pos));
      tracks.sync(player.isPlaying(), true);
      update();
    }
  }

  int sourceFps = 30, loopIn = -1, loopOut = -1;

  void loopPreview() {
    if (!ready || busy || active != null) return;
    boolean was = loopIn >= 0;
    pause();
    if (was) {
      toast("Loop off");
      return;
    }
    int first = in, last = out;
    if (selected != null) {
      first = Math.max(first, selected.start);
      last = Math.min(last, selected.end);
    } else if (cutting) {
      Clips range = audioMode && tracks.music.uri != null ? tracks.music.edits : clips;
      int offset = audioMode ? tracks.music.start : 0;
      if (range == null || range.sourceAt(pos, offset) < 0) {
        toast("Select a section first.");
        return;
      }
      int i = range.index(pos - offset);
      first = Math.max(first, offset + range.start[i]);
      last = (int) Math.min(last, (long) offset + range.end(i));
    }
    if (last - first < 50) {
      toast("Choose a longer section inside the trim.");
      return;
    }
    loopIn = first;
    loopOut = last;
    seek(first);
    toggle();
    toast("Looping preview · Tap pause to stop");
  }

  void replay() {
    seek(loopIn);
    if (!player.isPlaying()) player.start();
    tracks.sync(true, true);
    root.removeCallbacks(tick);
    root.postOnAnimation(tick);
  }

  void jumpTime() {
    if (!ready || busy || active != null) return;
    pause();
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setText(clock.getText());
    input.selectAll();
    input.setHint("Minutes:seconds.milliseconds");
    input.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789:."));
    ToolPanel pane =
        new ToolPanel(this)
            .setTitle("Go to time")
            .setMessage("Enter seconds or a timestamp, for example 01:23.450.")
            .setView(input)
            .setPositiveButton("Go", null)
            .show();
    pane.getButton(-1)
        .setOnClickListener(
            v -> {
              int t = TrackTime.parseClock(input.getText().toString(), duration);
              if (t < 0) {
                input.setError("Enter a time inside the video.");
                return;
              }
              pane.dismiss();
              seek(t);
            });
  }

  void toggle() {
    if (!ready) {
      pick();
      return;
    }
    if (player.isPlaying()) {
      pause();
      return;
    }
    if (pos < in || pos >= out) seek(in);
    player.start();
    tracks.sync(true, true);
    icon(play, "Pause", mint);
    overlay.invalidate();
    root.removeCallbacks(tick);
    root.postDelayed(tick, 42);
  }

  Runnable tick =
      new Runnable() {
        public void run() {
          if (!ready || !player.isPlaying()) return;
          pos = position();
          if (loopIn >= 0 && pos >= loopOut) {
            replay();
            return;
          }
          if (pos >= clips.end(playingClip) && pos < out) {
            nextSection();
            return;
          }
          tracks.sync(true, false);
          if (pos >= out) {
            pause();
            seek(in);
            return;
          }
          update();
          root.postOnAnimation(this);
        }
      };

  String time(int t) {
    return String.format(Locale.US, "%02d:%02d.%d", t / 60000, t / 1000 % 60, t / 100 % 10);
  }

  void update() {
    if (timingWave != null) timingWave.invalidate();
    clock.setText(
        String.format(Locale.US, "%02d:%02d.%03d", pos / 60000, pos / 1000 % 60, pos % 1000));
    if (selected != null) {
      cutting = false;
      audioMode = false;
    }
    if (dockFor != selected || cutDock != cutting || audioDock != audioMode) {
      rebuildDock();
      timeline.focus();
    }
    overlay.invalidate();
    timeline.invalidate();
  }

  void mark(boolean first) {
    if (!ready) return;
    pause();
    int a = selected == null ? in : selected.start, b = selected == null ? out : selected.end;
    if (first) a = pos;
    else b = pos;
    if (b - a < 100) {
      toast("Leave at least 0.1 seconds.");
      return;
    }
    if (selected == null) {
      in = a;
      out = b;
    } else {
      selected.start = a;
      selected.end = b;
      selected.keys.keySet().removeIf(t -> t < selected.start || t >= selected.end);
      if (!selected.timed()) selected.taps = new int[0];
    }
    update();
    save();
  }

  void anchor(boolean last) {
    if (selected == null) {
      toast("Select a text layer first.");
      return;
    }
    pause();
    tail = last;
    seek(last ? selected.end - 1 : selected.start);
    toast("Drag the text to set its " + (last ? "end" : "start") + " position.");
  }

  Dialog sheet(String title, LinearLayout content) {
    Dialog dialog = new Dialog(this);
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(1);
    body.setPadding(d(16), d(6), d(16), d(14));
    GradientDrawable bgSheet = new GradientDrawable();
    bgSheet.setColor(0xff202124);
    float r = d(21);
    bgSheet.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
    body.setBackground(bgSheet);
    LinearLayout header = row();
    body.addView(header, -1, d(48));
    TextView h = new TextView(this);
    h.setText(title);
    h.setSingleLine();
    h.setAutoSizeTextTypeUniformWithConfiguration(11, 18, 1, 1);
    h.setTextColor(-1);
    h.setTypeface(Typeface.DEFAULT_BOLD);
    h.setGravity(Gravity.CENTER_VERTICAL);
    flex(header, h);
    icon(button(header, "", dialog::dismiss), "Close", -1);
    ScrollView scrolling = new ScrollView(this);
    scrolling.addView(content);
    body.addView(scrolling, new LinearLayout.LayoutParams(-1, -2, 1));
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    dialog.setContentView(body);
    Window w = dialog.getWindow();
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.setGravity(Gravity.BOTTOM);
    if (Projects.motion())
      w.setWindowAnimations(getResources().getIdentifier("SheetMotion", "style", getPackageName()));
    w.setDimAmount(.1f);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    dialog.setOnShowListener(
        a -> {
          w.setLayout(-1, -2);
        });
    body.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(
              d(16) + i.getSystemWindowInsetLeft(),
              d(6),
              d(16) + i.getSystemWindowInsetRight(),
              d(12) + Math.min(i.getStableInsetBottom(), i.getSystemWindowInsetBottom()));
          return i;
        });
    return dialog;
  }

  void groupLayers() {
    if (cues.isEmpty()) {
      toast("Add a caption first.");
      return;
    }
    ToolPanel panel = new ToolPanel(this).setTitle("Group layers");
    LinearLayout box = panel.column();
    ArrayList<Cue> picked = new ArrayList<>();
    for (Cue q : cues)
      if (q.parent == null) {
        CheckBox b = new CheckBox(this);
        b.setText(q.line);
        box.addView(b);
        b.setOnCheckedChangeListener(
            (v, on) -> {
              if (on) picked.add(q);
              else picked.remove(q);
            });
      }
    panel
        .setView(box)
        .setPositiveButton(
            "Group",
            (p, i) -> {
              if (picked.isEmpty()) {
                toast("Choose layers to group.");
                return;
              }
              group(picked, "Group");
            })
        .show();
  }

  void group(List<Cue> picked, String name) {
    int first = duration, last = 0;
    for (Cue q : picked) {
      first = Math.min(first, q.start);
      last = Math.max(last, q.end);
    }
    Cue g = new Cue(name, first, last);
    g.group = true;
    g.y = g.y2 = .5f;
    for (Cue q : picked) if (q.parent == null) q.parent = g;
    cues.add(g);
    selected = g;
    tail = false;
    seek(first);
    save();
  }

  void compose() {
    ArrayList<SharedPreferences> data = new ArrayList<>();
    ArrayList<String> names = new ArrayList<>();
    for (String id : projects.ids()) {
      SharedPreferences p = projects.store(id);
      if (p.getString("layers", "[]").equals("[]")) continue;
      data.add(p);
      names.add(p.getString("name", "Edit"));
    }
    if (names.isEmpty()) {
      toast("Create captions in a project first.");
      return;
    }
    new ToolPanel(this)
        .setTitle("Insert caption composition")
        .setMessage(
            "Copy editable captions and nested groups at the playhead. The original project stays"
                + " separate.")
        .setItems(
            names.toArray(new String[0]),
            (p, k) -> {
              try {
                ArrayList<Cue> src = decode(new JSONArray(data.get(k).getString("layers", "[]")));
                int first = Integer.MAX_VALUE, last = 0;
                for (Cue q : src) {
                  first = Math.min(first, q.start);
                  last = Math.max(last, q.end);
                }
                if (src.isEmpty() || last - first > out - pos || cues.size() + src.size() > 5000) {
                  toast("Move the playhead earlier or choose a shorter composition.");
                  return;
                }
                for (Cue q : src) q.moveTo(pos + (q.start - first));
                cues.addAll(src);
                group(src, names.get(k));
              } catch (Exception ex) {
                toast("Unable to load composition.");
              }
            })
        .show();
  }

  void layers() {
    pause();
    LinearLayout items = new LinearLayout(this);
    items.setOrientation(1);
    ToolPanel dialog = new ToolPanel(this).setTitle("Layers").setView(items);
    button(
            items,
            "Group layers",
            () -> {
              dialog.dismiss();
              groupLayers();
            })
        .setTextColor(mint);
    button(
            items,
            "Insert caption composition",
            () -> {
              dialog.dismiss();
              compose();
            })
        .setTextColor(mint);
    for (int idx = cues.size() - 1; idx >= 0; idx--) {
      Cue q = cues.get(idx);
      int i = idx;
      LinearLayout item = row();
      items.addView(item, -1, d(54));
      TextView pick =
          button(
              item,
              (q.group ? "▸ " : q.parent != null ? "   ↳ " : "") + q.line,
              () -> {
                selected = q;
                tail = false;
                dialog.dismiss();
                seek(q.start);
              });
      pick.setSingleLine();
      pick.setEllipsize(android.text.TextUtils.TruncateAt.END);
      pick.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      pick.setTextColor(0xffd2c1f5);
      pick.setCompoundDrawables(new Glyph("Text", 0xffd2c1f5, d(17)), null, null, null);
      pick.setCompoundDrawablePadding(d(10));
      pick.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
      if (i < cues.size() - 1)
        icon(
            button(
                item,
                "",
                () -> {
                  Collections.swap(cues, i, i + 1);
                  save();
                  dialog.dismiss();
                  timeline.focus();
                  update();
                  layers();
                }),
            "Raise",
            -1);
      if (i > 0)
        icon(
            button(
                item,
                "",
                () -> {
                  Collections.swap(cues, i, i - 1);
                  save();
                  dialog.dismiss();
                  timeline.focus();
                  update();
                  layers();
                }),
            "Lower",
            -1);
    }
    if (tracks.video.uri != null)
      button(
              items,
              "Video overlay",
              () -> {
                dialog.dismiss();
                media(true);
              })
          .setTextColor(0xff9bc6ef);
    button(
            items,
            "Main video",
            () -> {
              dialog.dismiss();
              selected = null;
              tail = false;
              update();
            })
        .setTextColor(mint);
    button(
        items,
        "Audio",
        () -> {
          dialog.dismiss();
          media(false);
        });
    dialog.show();
  }

  int bounded(JSONArray row, int i, int def, int min, int max) {
    return Math.max(min, Math.min(max, row.optInt(i, def)));
  }

  Cue defaultStyle() {
    try {
      ArrayList<Cue> defaults = decode(new JSONArray(prefs.getString("preset", "[]")));
      return defaults.isEmpty() ? null : defaults.get(0);
    } catch (Exception invalid) {
      return null;
    }
  }

  Runnable refreshFont = () -> {};

  void rememberFont(Uri uri) {
    String name = uri.getLastPathSegment();
    try (android.database.Cursor c =
        getContentResolver().query(uri, new String[] {"_display_name"}, null, null, null)) {
      if (c != null && c.moveToFirst()) name = c.getString(0);
    } catch (Exception ignored) {
    }
    getSharedPreferences("fontList", 0)
        .edit()
        .putString(uri.toString(), name == null ? "Imported font" : name)
        .apply();
  }

  TextView option(LinearLayout row, String name, Runnable action) {
    TextView v = button(row, name, action);
    v.setPadding(d(3), 0, d(3), 0);
    v.setMaxLines(1);
    v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, 1);
    v.setEllipsize(android.text.TextUtils.TruncateAt.END);
    v.setLayoutParams(new LinearLayout.LayoutParams(0, d(44), 1));
    return v;
  }

  void textTools(LinearLayout box, Cue temp, int[] style, Runnable reflect) {
    SharedPreferences bank = getSharedPreferences("fontList", 0);
    LinearLayout controls = row();
    box.addView(controls);
    TextView face =
        option(
            controls,
            "Font",
            () -> {
              List<String> ids = new ArrayList<>(Arrays.asList("", "Anton"));
              ids.addAll(bank.getAll().keySet());
              List<String> names = new ArrayList<>();
              for (String id : ids) names.add(bank.getString(id, id.isEmpty() ? "Default" : id));
              names.add("+ Import TTF or OTF");
              new AlertDialog.Builder(this)
                  .setTitle("Font")
                  .setItems(
                      names.toArray(new String[0]),
                      (dlg, i) -> {
                        if (i == ids.size()) {
                          choose(4);
                          return;
                        }
                        if (!font(ids.get(i))) {
                          toast("Font unavailable. Import it again.");
                          return;
                        }
                        temp.font = ids.get(i);
                        refreshFont.run();
                      })
                  .show();
            });
    TextView caps =
        option(
            controls,
            "ABC",
            () -> {
              temp.upper = !temp.upper;
              refreshFont.run();
            });
    LinearLayout details = new LinearLayout(this);
    details.setOrientation(1);
    details.setVisibility(View.GONE);
    option(controls, "Motion", () -> Projects.toggleSection(details));
    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(1);
    layout.setVisibility(View.GONE);
    option(controls, "Layout", () -> Projects.toggleSection(layout));
    refreshFont =
        () -> {
          face.setText(
              bank.getString(
                  temp.font,
                  temp.font.isEmpty() ? "Font" : temp.font.equals("Anton") ? "Anton" : "Custom"));
          face.setTypeface(Art.fonts.getOrDefault(temp.font, Art.normal));
          caps.setText(temp.upper ? "ABC ✓" : "Aa");
          caps.setTextColor(temp.upper ? mint : -1);
          overlay.invalidate();
        };
    refreshFont.run();
    Runnable sliders =
        () -> {
          layout.removeAllViews();
          int[] alignment = {temp.align + 1};
          LinearLayout alignRow = row();
          layout.addView(alignRow);
          Runnable highlight =
              () -> {
                for (int j = 0; j < 3; j++)
                  ((TextView) alignRow.getChildAt(j)).setTextColor(alignment[0] == j ? mint : -1);
              };
          for (String label : new String[] {"Left", "Center", "Right"}) {
            int i = alignRow.getChildCount();
            option(
                alignRow,
                label,
                () -> {
                  temp.align = i - 1;
                  alignment[0] = i;
                  highlight.run();
                  overlay.invalidate();
                });
          }
          highlight.run();
          slider(layout, "Line height", temp.leading, 70, 200, 1, n -> temp.leading = n);
          slider(layout, "Tracking", temp.spacing, -10, 50, 1, n -> temp.spacing = n);
          slider(layout, "Stroke", temp.outline, 0, 14, 1, n -> temp.outline = n);
          slider(layout, "Shadow", temp.shadow, 0, 50, 1, n -> temp.shadow = n);
          details.removeAllViews();
          slider(details, "Fade in", temp.fadeIn, 0, 200, 10, n -> temp.fadeIn = n);
          slider(details, "Fade out", temp.fadeOut, 0, 200, 10, n -> temp.fadeOut = n);
          slider(details, "Start scale", temp.scaleIn, 10, 200, 1, n -> temp.scaleIn = n);
          slider(details, "End scale", temp.scaleOut, 10, 200, 1, n -> temp.scaleOut = n);
          slider(details, "Overlap", temp.overlap, 0, 100, 10, n -> temp.overlap = n);
        };
    sliders.run();
    LinearLayout opacity = new LinearLayout(this);
    opacity.setOrientation(1);
    box.addView(opacity);
    Runnable alpha =
        () -> {
          opacity.removeAllViews();
          slider(opacity, "Fill opacity", temp.opacity, 0, 100, 1, n -> temp.opacity = n);
        };
    alpha.run();
    box.addView(details);
    box.addView(layout);
    LinearLayout defaults = row();
    box.addView(defaults);
    TextView saveAs =
        option(
            defaults,
            "Save this as preset",
            () -> {
              Cue copy = new Cue("", 0, 1);
              copy.preset(temp);
              copy.style = style[0];
              prefs
                  .edit()
                  .putString("preset", encode(Collections.singletonList(copy)).toString())
                  .apply();
              toast("Saved for new text in this project");
            });
    saveAs.setTextColor(mint);
    option(
        defaults,
        "Presets",
        () -> {
          Cue saved = defaultStyle();
          String[] options =
              saved == null
                  ? new String[] {"Plain text"}
                  : new String[] {"Plain text", "Project preset", "Clear project preset"};
          new AlertDialog.Builder(this)
              .setTitle("Text presets")
              .setItems(
                  options,
                  (dialog, i) -> {
                    if (i == 2) {
                      prefs.edit().remove("preset").apply();
                      toast("Project preset cleared");
                      return;
                    }
                    Cue src = i == 0 ? new Cue("", 0, 1) : saved;
                    if (editing == null) temp.preset(src);
                    else temp.styleFrom(src);
                    style[0] = src.style;
                    sliders.run();
                    alpha.run();
                    refreshFont.run();
                    reflect.run();
                  })
              .show();
        });
  }

  void slider(
      LinearLayout box,
      String title,
      int val,
      int min,
      int max,
      int unit,
      java.util.function.IntConsumer setter) {
    LinearLayout r = row();
    box.addView(r, -1, d(42));
    TextView label = projects.text(title, 13, -1), value = projects.text("", 13, mint);
    for (TextView item : new TextView[] {label, value}) {
      item.setSingleLine();
      item.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, 1);
    }
    r.addView(label, d(88), -1);
    label.setGravity(Gravity.CENTER_VERTICAL);
    SeekBar bar = new SeekBar(this);
    bar.setContentDescription(title);
    bar.setMax(max - min);
    bar.setProgress(val / unit - min);
    flex(r, bar);
    r.addView(value, d(66), -1);
    value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    String suffix = unit == 1 ? "%" : " ms";
    value.setText(val + suffix);
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar s, int n, boolean user) {
            int v = (n + min) * unit;
            setter.accept(v);
            value.setText(v + suffix);
            overlay.invalidate();
          }

          public void onStartTrackingTouch(SeekBar s) {}

          public void onStopTrackingTouch(SeekBar s) {}
        });
  }

  void wordTiming() {
    pause();
    Cue target = selected;
    ToolPanel panel = new ToolPanel(this).setTitle("Word timing");
    LinearLayout box = panel.column();
    String[] words = target.words();
    CheckBox split = new CheckBox(this);
    split.setText("Time each word separately");
    if (words.length > 1) box.addView(split);
    TextView info = panel.label("", 16, mint);
    info.setSingleLine();
    info.setGravity(17);
    box.addView(info, -1, d(36));
    ArrayList<Cue> done = new ArrayList<>();
    int[] anchor = {-1};
    View wave =
        new View(this) {
          Paint p = new Paint(3);
          float down;
          int origin;

          protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight(), step = Math.max(1, d(2)), span = 2400;
            c.drawColor(bg);
            if (anchor[0] >= 0) {
              p.setColor(0x334bf5c4);
              c.drawRect(w * .5f + (anchor[0] - pos) * (float) w / span, 0, w * .5f, h, p);
            }
            p.setColor(0xff9aacc1);
            for (int x = 0; x < w; x += step) {
              int a = pos - span / 2 + span * x / w;
              float amp =
                  Math.max(1, tracks.peak(Math.max(0, a), a + span * step / w + 1) * h * .48f);
              c.drawRect(x, h * .5f - amp, x + step - 1, h * .5f + amp, p);
            }
            p.setColor(mint);
            c.drawRect(w * .5f - d(1), 0, w * .5f + d(1), h, p);
            if (isAttachedToWindow() && (player.isPlaying() || tracks.analyzing))
              postInvalidateDelayed(32);
          }

          public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == 0) {
              pause();
              down = event.getX();
              origin = pos;
              getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (event.getActionMasked() == 2) {
              seek(origin + Math.round((down - event.getX()) * 2400 / Math.max(1, getWidth())));
              invalidate();
            }
            return true;
          }
        };
    wave.setContentDescription("Drag waveform to seek");
    box.addView(wave, -1, d(68));
    LinearLayout adjust = row();
    box.addView(adjust);
    for (int delta : new int[] {-100, -10, 10, 100})
      option(
          adjust,
          (delta > 0 ? "+" : "") + delta + " ms",
          () -> {
            pause();
            seek(pos + delta);
            wave.invalidate();
          });
    LinearLayout actions = row();
    box.addView(actions);
    TextView back = option(actions, "Reset", () -> {}),
        mark = option(actions, "Set start", () -> {});
    accent(mark);
    Runnable refresh =
        () -> {
          int i = done.size();
          info.setText(
              split.isChecked()
                  ? (i + 1) + " / " + words.length + "    " + target.display(words[i])
                  : target.display(target.line));
          mark.setText(anchor[0] < 0 ? "Set start" : "Set end");
          split.setEnabled(anchor[0] < 0 && i == 0);
          back.setText(anchor[0] >= 0 ? "Reset start" : i > 0 ? "Previous" : "Cancel");
          timingPreview = null;
          if (i > 0 || anchor[0] >= 0) {
            timingPreview = new ArrayList<>(done);
            if (anchor[0] >= 0) {
              Cue ghost = new Cue(split.isChecked() ? words[i] : target.line, anchor[0], out);
              ghost.preset(target);
              ghost.parent = target.parent;
              ghost.previewStyle = true;
              ghost.style = 0;
              timingPreview.add(ghost);
            }
          }
          overlay.invalidate();
          wave.invalidate();
        };
    split.setOnCheckedChangeListener((v, on) -> refresh.run());
    back.setOnClickListener(
        v -> {
          pause();
          if (anchor[0] >= 0) anchor[0] = -1;
          else if (!done.isEmpty()) {
            anchor[0] = done.remove(done.size() - 1).start;
            seek(anchor[0]);
          } else {
            panel.dismiss();
            return;
          }
          refresh.run();
        });
    mark.setOnClickListener(
        v -> {
          int now = player.isPlaying() ? position() : pos;
          pause();
          seek(now);
          if (anchor[0] < 0) {
            if (now < in
                || now >= out
                || !done.isEmpty() && now <= done.get(done.size() - 1).start) {
              toast("Choose a later start inside the trim.");
              return;
            }
            anchor[0] = now;
            refresh.run();
            return;
          }
          int stop = now == duration - 1 ? duration : now;
          if (stop <= anchor[0] || stop > out) {
            toast("Move past the start and stay within the trim.");
            return;
          }
          if (split.isChecked()) {
            Cue part = new Cue(words[done.size()], anchor[0], stop);
            part.preset(target);
            part.parent = target.parent;
            part.style = target.style == 1 ? 0 : target.style;
            if (target.highlights.contains(done.size())) part.highlights.add(0);
            done.add(part);
            if (done.size() < words.length) {
              anchor[0] = -1;
              refresh.run();
              return;
            }
            int index = cues.indexOf(target);
            cues.remove(index);
            cues.addAll(index, done);
            selected = done.get(0);
          } else {
            try {
              target.retime(anchor[0], stop);
            } catch (IllegalArgumentException ex) {
              toast(ex.getMessage());
              return;
            }
          }
          panel.dismiss();
          tail = false;
          seek(selected.start);
          save();
        });
    refresh.run();
    if (words.length > 1) {
      TextView auto =
          button(
              box,
              target.timed() ? "Cut using synced words" : "Auto time from audio peaks",
              () -> {
                if (!done.isEmpty() || anchor[0] >= 0) {
                  toast("Reset manual points first.");
                  return;
                }
                try {
                  ArrayList<Cue> parts = target.wordLayers(tracks.energy);
                  int index = cues.indexOf(target);
                  cues.remove(index);
                  cues.addAll(index, parts);
                  selected = parts.get(0);
                  panel.dismiss();
                  tail = false;
                  seek(selected.start);
                  save();
                } catch (IllegalArgumentException ex) {
                  toast(ex.getMessage());
                }
              });
      auto.setTextColor(mint);
    }
    TextView note =
        panel.label(
            "Drag the waveform or play to the next point. Set start, then set end. Each word"
                + " becomes a separate layer with the same style. Word mode replaces keyframes and"
                + " tap timings. Auto uses the selected range and preset overlap. Audio peaks give"
                + " approximate starts.",
            13,
            0xffb1b5bc);
    box.addView(note);
    panel.closed =
        () -> {
          pause();
          timingWave = null;
          timingPreview = null;
          overlay.invalidate();
        };
    timingWave = wave;
    panel.setView(box).show();
  }

  ArrayList<Cue> timingPreview;
  View timingWave;
  Cue draft, editing;

  void edit(Cue old) {
    studio.hide = false;
    if (!ready) {
      pick();
      return;
    }
    pause();
    int previous = pos;
    Cue q =
        old != null
            ? old
            : new Cue(
                "", Math.min(pos, Math.max(0, duration - 500)), Math.min(duration, pos + 3000));
    if (old == null) {
      Cue def = defaultStyle();
      if (def != null) q.preset(def);
    }
    editing = old;
    draft = new Cue(q.line, q.start, q.end);
    Cue temp = draft;
    temp.styleFrom(q);
    temp.previewStyle = true;
    temp.parent = q.parent;
    temp.highlights.addAll(q.highlights);
    temp.accent = q.accent;
    temp.size = q.size;
    temp.color = q.color;
    temp.font = q.font;
    temp.spacing = q.spacing;
    temp.glow = q.glow;
    temp.invert = q.invert;
    temp.style = q.style;
    temp.x = q.x;
    temp.y = q.y;
    temp.x2 = q.x2;
    temp.y2 = q.y2;
    temp.motion = q.motion;
    temp.keys.putAll(q.keys);
    temp.a = q.a;
    temp.b = q.b;
    seek(pos >= q.start && pos < q.end ? pos : q.start);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    Dialog dialog = sheet(old == null ? "Add text" : "Edit text", box);
    boolean[] saved = {false};
    LinearLayout line = row();
    box.addView(line, -1, d(58));
    EditText input = new EditText(this);
    input.setHint("Lyrics or title");
    input.setText(q.line);
    input.setSelection(q.line.length());
    input.setTextSize(16);
    input.setMaxLines(3);
    input.setBackground(projects.card(bg));
    input.setPadding(d(14), 0, d(10), 0);
    input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    flex(line, input);
    int[] style = {q.style};
    TextView apply =
        button(
            line,
            "Save",
            () -> {
              String s = input.getText().toString().trim();
              if (s.isEmpty()) {
                input.setError("Enter text");
                return;
              }
              if (!s.equals(q.line)) {
                q.taps = new int[0];
                q.highlights.clear();
              }
              q.line = s;
              q.styleFrom(temp);
              q.style = style[0];
              if (old == null) {
                q.x = q.x2 = temp.x;
                q.y = q.y2 = temp.y;
              }
              q.size = temp.size;
              q.color = temp.color;
              q.invert = temp.invert;
              if (!temp.motion && temp.keys.isEmpty()) {
                q.motion = false;
                q.keys.clear();
              }
              if (old == null) cues.add(q);
              selected = q;
              tail = false;
              saved[0] = true;
              dialog.dismiss();
              save();
            });
    accent(apply);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, d(44));
    lp.leftMargin = d(9);
    apply.setLayoutParams(lp);
    input.addTextChangedListener(
        new android.text.TextWatcher() {
          public void afterTextChanged(android.text.Editable s) {
            temp.line = s.toString();
            overlay.invalidate();
          }

          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}
        });
    LinearLayout styles = row();
    box.addView(styles, -1, d(52));
    String[] names = {"Solid", "Words", "Glow", "Difference"};
    Runnable reflect =
        () -> {
          for (int i = 0; i < styles.getChildCount(); i++) {
            TextView v = (TextView) styles.getChildAt(i);
            boolean on = i == 3 ? temp.invert : i == style[0];
            v.setBackground(projects.card(on ? 0xff304840 : 0xff2b2d31));
            v.setTextColor(on ? mint : 0xffe6e8eb);
          }
          temp.style = style[0] == 2 ? 2 : 0;
          overlay.invalidate();
        };
    for (int i = 0; i < 4; i++) {
      int j = i;
      TextView control =
          button(
              styles,
              names[i],
              () -> {
                if (j == 3) temp.invert = !temp.invert;
                else style[0] = j;
                reflect.run();
              });
      control.setPadding(0, 0, 0, 0);
      control.setSingleLine();
      control.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, 1);
      control.setMinWidth(0);
      LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, d(44), i == 3 ? 1.55f : 1);
      l.setMargins(d(2), 0, d(2), 0);
      control.setLayoutParams(l);
    }
    reflect.run();
    LinearLayout sizeRow = row();
    box.addView(sizeRow, -1, d(46));
    TextView sizeLabel = projects.text("Size", 13, 0xffd0d2d7);
    sizeRow.addView(sizeLabel);
    SeekBar size = new SeekBar(this);
    size.setMax(23);
    size.setProgress(q.size - 3);
    size.setContentDescription("Text size");
    flex(sizeRow, size);
    TextView amount = projects.text("" + temp.size, 14, -1);
    amount.setSingleLine();
    amount.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, 1);
    amount.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    sizeRow.addView(amount, d(35), -1);
    size.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar s, int n, boolean user) {
            temp.size = n + 3;
            amount.setText("" + temp.size);
            overlay.invalidate();
          }

          public void onStartTrackingTouch(SeekBar s) {}

          public void onStopTrackingTouch(SeekBar s) {}
        });
    int[] colors = {-1, mint, 0xffffb953, 0xffff829d, 0xff9aaaff, 0xff000000};
    String[] desc = {"White", "Mint", "Gold", "Pink", "Periwinkle", "Black"};
    LinearLayout palette = row();
    box.addView(palette, -1, d(48));
    for (int i = 0; i < colors.length; i++) {
      int color = colors[i];
      View swatch =
          new View(this) {
            Paint fill = new Paint(3);

            protected void onDraw(Canvas c) {
              float x = getWidth() / 2f, y = getHeight() / 2f;
              fill.setStyle(Paint.Style.FILL);
              fill.setColor(color);
              c.drawCircle(x, y, d(13), fill);
              if (temp.color == color) {
                fill.setColor(-1);
                fill.setStyle(Paint.Style.STROKE);
                fill.setStrokeWidth(d(2));
                c.drawCircle(x, y, d(17), fill);
              }
            }
          };
      swatch.setContentDescription(desc[i]);
      flex(palette, swatch);
      Projects.press(swatch);
      swatch.setOnClickListener(
          v -> {
            temp.color = color;
            temp.invert = false;
            for (int k = 0; k < palette.getChildCount(); k++) palette.getChildAt(k).invalidate();
            reflect.run();
          });
    }
    textTools(
        box,
        temp,
        style,
        () -> {
          size.setProgress(temp.size - 3);
          amount.setText("" + temp.size);
          palette.invalidate();
          reflect.run();
        });
    if (q.motion || !q.keys.isEmpty()) {
      CheckBox still = new CheckBox(this);
      still.setText("Clear motion and keyframes");
      box.addView(still);
      still.setOnCheckedChangeListener(
          (v, on) -> {
            temp.motion = !on && q.motion;
            temp.keys.clear();
            if (!on) temp.keys.putAll(q.keys);
            overlay.invalidate();
          });
    }
    dialog.setOnDismissListener(
        a -> {
          draft = editing = null;
          refreshFont = () -> {};
          if (ready && !isDestroyed()) {
            seek(saved[0] ? q.start : previous);
          }
        });
    dialog.show();
  }

  TextView heading;
  LinearLayout dock;
  HorizontalScrollView dockScroll;
  Cue dockFor;

  void tool(String title, Runnable run) {
    TextView v = button(dock, title, run);
    Projects.press(v);
    boolean strong = title.equals("Cut") || title.equals("Tap sync") || title.equals("Text");
    int color = strong ? mint : 0xffe6e8eb;
    v.setTextColor(title.equals("Delete") ? 0xffff998b : color);
    v.setTypeface(Typeface.create("sans-serif-medium", 0));
    v.setSingleLine();
    v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, 1);
    v.setPadding(0, d(5), 0, d(5));
    v.setSingleLine();
    v.setCompoundDrawables(null, new Glyph(title, color, d(22)), null, null);
    v.setCompoundDrawablePadding(d(5));
    v.setLayoutParams(
        new LinearLayout.LayoutParams(
            d(Math.min(92, 62 * Math.max(1, getResources().getConfiguration().fontScale))), -1, 1));
  }

  void rebuildDock() {
    dock.removeAllViews();
    if (ready) Projects.enter(dock, d(5), 0, 145);
    dockScroll.scrollTo(0, 0);
    dockFor = selected;
    cutDock = cutting;
    audioDock = audioMode;
    if (cutting) {
      tool("Done", () -> cutMode(false));
      for (String action :
          new String[] {
            "Cut", "Delete", "Copy", "Beat cut", "Trim L", "Trim R", "Left", "Right", "Merge"
          })
        tool(
            action,
            () -> {
              if (audioMode) audioEdit(action);
              else changeClip(action);
            });
      if (audioMode) {
        tool("Audio", () -> media(false));
        return;
      }
      tool("Clip FX", grade::clip);
      tool("Trim", this::more);
      return;
    }
    if (selected == null) {
      tool("Cut", () -> changeClip("Cut"));
      tool("Layers", this::layers);
      tool("Studio", studio::menu);
      tool("Text", () -> edit(null));
      tool("Lyrics", this::lyricLines);
      tool("BPM", this::tempo);
      tool("Audio", () -> media(false));
      tool("Overlay", () -> media(true));
      tool("FX", grade::menu);
      tool("Trim", this::more);
    } else {
      tool(
          "Done",
          () -> {
            selected = null;
            tail = false;
            update();
          });
      if (selected.group) {
        tool("Key", this::keys);
        tool("Curve", () -> graph(selected));
        tool("Shift", this::shiftGroup);
        tool(
            "Ungroup",
            () -> {
              for (Cue q : cues) if (q.parent == selected) q.parent = selected.parent;
              cues.remove(selected);
              selected = null;
              update();
              save();
            });
        return;
      }
      tool("Edit", () -> edit(selected));
      tool("Studio", studio::menu);
      tool("Timing", this::wordTiming);
      tool("Tap sync", this::sync);
      tool("Key", this::keys);
      tool("Effects", this::effects);
      tool("More", this::more);
    }
  }

  void shiftGroup() {
    pause();
    Cue g = selected;
    int delta = pos - g.start;
    for (Cue q : cues)
      if (q == g || q.follows(g))
        if (q.start + delta < 0 || q.end + delta > duration) {
          toast("The group would extend beyond the video.");
          return;
        }
    for (Cue q : cues) if (q == g || q.follows(g)) q.moveTo(q.start + delta);
    update();
    save();
  }

  Cue styleClipboard;

  void copyStyle() {
    styleClipboard = new Cue("", 0, 1);
    styleClipboard.styleFrom(selected);
    toast("Style copied. Select another caption and choose More › Paste style.");
  }

  void pasteStyle(boolean all) {
    if (styleClipboard == null) {
      toast("Copy a caption style first.");
      return;
    }
    if (all) {
      for (Cue q : cues) if (!q.group) q.styleFrom(styleClipboard);
    } else selected.styleFrom(styleClipboard);
    update();
    save();
  }

  void snapToBeat() {
    int start = selected.start;
    int target = TrackTime.nearestBeat(beats, start, selected.end - start, in, out);
    if (target < 0) {
      toast("Add a beat inside the trim with room for this caption.");
      return;
    }
    selected.moveTo(target);
    seek(target);
    save();
  }

  void lyricLines() {
    pause();
    int start = Math.max(in, pos);
    if (start >= out) {
      toast("Move the playhead inside the video trim.");
      return;
    }
    ToolPanel panel = new ToolPanel(this).setTitle("Add lyrics");
    LinearLayout box = panel.column();
    EditText text = new EditText(this);
    text.setGravity(Gravity.TOP | Gravity.START);
    text.setMinLines(3);
    text.setMaxLines(5);
    text.setHint("Paste lyrics here, one caption per line");
    text.setTextSize(15);
    text.setBackground(projects.card(0xff242629));
    text.setPadding(d(14), d(12), d(14), d(12));
    text.setOnTouchListener(
        (v, a) -> {
          if (v.canScrollVertically(-1) || v.canScrollVertically(1))
            v.getParent().requestDisallowInterceptTouchEvent(true);
          return false;
        });
    box.addView(text, -1, -2);
    int[] mode = {0};
    box.addView(
        ToolPanel.choices(
            this,
            new String[] {"Even spacing", "Beat markers", "Timed LRC", "Audio attacks"},
            mode,
            0),
        -1,
        d(52));
    CheckBox style = new CheckBox(this);
    style.setText("Use copied caption style");
    style.setChecked(styleClipboard != null && defaultStyle() == null);
    if (styleClipboard != null) box.addView(style);
    int count = beats.subSet(start, true, out, false).size();
    TextView hint =
        panel.label(
            "Even spacing fills "
                + time(start)
                + " to "
                + time(out)
                + ". Beat timing starts each line on the next marker. "
                + count
                + " markers available. LRC uses song timestamps. Audio attacks estimates word"
                + " starts from sound peaks.",
            13,
            0xffb1b5bc);
    hint.setPadding(d(8), 0, d(8), d(10));
    box.addView(hint);
    panel.setView(box).setPositiveButton("Add lines", null).show();
    panel
        .getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                ArrayList<Cue> lines =
                    mode[0] == 2
                        ? Cue.lrc(
                            text.getText().toString(),
                            tracks.music.uri == null ? 0 : tracks.music.start,
                            in,
                            out,
                            style.isChecked() ? styleClipboard : defaultStyle())
                        : Cue.lines(
                            text.getText().toString(),
                            start,
                            out,
                            mode[0] == 1 ? beats : null,
                            style.isChecked() ? styleClipboard : defaultStyle());
                for (int j = 0; j + 1 < lines.size(); j++) {
                  Cue line = lines.get(j);
                  if (line.end == lines.get(j + 1).start)
                    line.end += Math.min(out - line.end, line.overlap);
                }
                if (mode[0] == 3)
                  for (Cue line : lines)
                    if (!line.alignAudio(tracks.energy))
                      throw new IllegalArgumentException(
                          "Wait for audio analysis or allow more time per word.");
                panel.dismiss();
                cues.addAll(lines);
                selected = lines.get(0);
                tail = false;
                seek(selected.start);
                save();
                toast(lines.size() + " captions added");
              } catch (IllegalArgumentException ex) {
                hint.setTextColor(0xffffb58e);
                hint.setText(ex.getMessage());
                panel.scroller.post(() -> panel.scroller.fullScroll(View.FOCUS_DOWN));
              }
            });
  }

  void more() {
    pause();
    String[] options =
        selected == null
            ? new String[] {
              "Set in here", "Set out here", "Previous marker", "Next marker", "Reset trim"
            }
            : new String[] {
              "Set in here",
              "Set out here",
              "Previous marker",
              "Next marker",
              "Start position",
              "End position",
              "Duplicate caption",
              "Delete caption",
              "Copy style",
              "Paste style",
              "Style all captions",
              "Snap to beat"
            };
    new ToolPanel(this)
        .setTitle(selected == null ? "Video" : "Caption")
        .setGrid(
            options,
            (a, i) -> {
              if (i < 2) mark(i == 0);
              else if (i < 4) jump(i == 3);
              else if (selected == null) {
                in = 0;
                out = duration;
                update();
                save();
              } else if (i < 6) anchor(i == 5);
              else if (i == 6) duplicate();
              else if (i == 8) copyStyle();
              else if (i == 9) pasteStyle(false);
              else if (i == 10) pasteStyle(true);
              else if (i == 11) snapToBeat();
              else if (i == 7) {
                for (Cue child : cues) if (child.parent == selected) child.parent = null;
                cues.remove(selected);
                selected = null;
                update();
                save();
              }
            })
        .show();
  }

  class Timeline extends View {
    Paint p = new Paint(3);
    int gutter = d(40), ruler = d(29), lane = d(42);
    float zoom = 1, scrollYpx, downX, downY, originalY;
    int original;
    boolean vertical, moved, pinched;
    ScaleGestureDetector pinch;

    Timeline() {
      super(Editor.this);
      setContentDescription(
          "Layer timeline. Drag to scrub, scroll vertically for layers, pinch to zoom.");
      pinch =
          new ScaleGestureDetector(
              Editor.this,
              new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                public boolean onScale(ScaleGestureDetector g) {
                  zoom = Math.max(1, Math.min(400, zoom * g.getScaleFactor()));
                  pinched = true;
                  invalidate();
                  return true;
                }
              });
    }

    float center() {
      return getWidth() * .5f;
    }

    float unit() {
      return Math.max(1, getWidth() - gutter) * zoom / Math.max(1, Math.min(7200, duration));
    }

    float x(int t) {
      return center() + (t - (drag == 0 ? pos : original)) * unit();
    }

    int at(float pixel) {
      return Math.max(0, Math.min(duration - 1, pos + Math.round((pixel - center()) / unit())));
    }

    int count() {
      return cues.size() + 2 + grade.layers.size() + (tracks.video.uri == null ? 0 : 1);
    }

    float limit() {
      return Math.max(0, count() * lane + ruler - getHeight());
    }

    void focus() {
      int i =
          selected == null
              ? cues.size()
                  + grade.layers.size()
                  + (tracks.video.uri != null ? 1 : 0)
                  + (audioMode ? 1 : 0)
              : cues.size() - 1 - cues.indexOf(selected);
      scrollYpx =
          Math.max(
              0,
              Math.min(
                  limit(),
                  Math.max((i + 1) * lane + ruler - getHeight(), Math.min(scrollYpx, i * lane))));
    }

    volatile Bitmap[] thumbs = new Bitmap[0];

    void loadStrip() {
      thumbs = new Bitmap[Math.min(48, Math.max(4, duration / 700))];
      Bitmap[] batch = thumbs;
      Uri source = uri;
      int length = duration, gen = projects.generation;
      Clips layout = clips;
      projects.worker.execute(
          () -> {
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
              r.setDataSource(Editor.this, source);
              for (int i = 0; i < batch.length; i++) {
                if (gen != projects.generation
                    || batch != thumbs
                    || isDestroyed()
                    || Thread.currentThread().isInterrupted()) break;
                int slot = i;
                long us = layout.mapUs((long) length * 1000 * i / batch.length);
                Bitmap image =
                    r.getScaledFrameAtTime(
                        us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 142, 142);
                post(
                    () -> {
                      if (gen == projects.generation && batch == thumbs) {
                        thumbs[slot] = image;
                        invalidate();
                      }
                    });
              }
            } catch (Exception ignored) {
            }
          });
    }

    void film(Canvas c, float y, float l, float r) {
      float step = d(45), h = lane - d(8);
      float first = x(0);
      float width = unit() * duration;
      c.save();
      c.clipRect(l, y + d(4), r, y + lane - d(4));
      for (float left = first + step * Math.max(0, (int) ((gutter - first) / step));
          left < Math.min(r, getWidth());
          left += step) {
        if (thumbs.length == 0) break;
        int k =
            Math.min(
                thumbs.length - 1,
                Math.max(0, (int) ((left - first + step / 2) * thumbs.length / width)));
        Bitmap b = thumbs[k];
        if (b == null) continue;
        float scale = Math.max(step / b.getWidth(), h / b.getHeight());
        float insetX = (b.getWidth() * scale - step) * .5f,
            insetY = (b.getHeight() * scale - h) * .5f;
        c.save();
        c.clipRect(left, y + d(4), left + step, y + lane - d(4));
        c.drawBitmap(
            b,
            null,
            new RectF(
                left - insetX, y + d(4) - insetY, left + step + insetX, y + lane - d(4) + insetY),
            null);
        c.restore();
      }
      c.restore();
    }

    int drag, edge;
    int initialStart, initialEnd;
    Cue targetCue;
    Runnable hold =
        () -> {
          if (!moved
              && !pinched
              && targetCue != null
              && edge == 0
              && downX >= gutter
              && at(downX) >= targetCue.start
              && at(downX) < targetCue.end) {
            selected = targetCue;
            tail = false;
            drag = 3;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            invalidate();
          }
        };

    void startDrag(float px, float py) {
      removeCallbacks(hold);
      targetCue = null;
      drag = edge = 0;
      if (py < ruler || px < gutter) return;
      int row = (int) ((py - ruler + scrollYpx) / lane);
      if (row < cues.size()) targetCue = cues.get(cues.size() - 1 - row);
      else if (audioMode || row != count() - 2) return;
      initialStart = targetCue == null ? in : targetCue.start;
      initialEnd = targetCue == null ? out : targetCue.end;
      if (targetCue == selected && (targetCue == null || !targetCue.group)) {
        float a = Math.abs(px - x(initialStart)), b = Math.abs(px - x(initialEnd));
        if (Math.min(a, b) < d(13)) edge = a < b ? 1 : 2;
      }
      if (targetCue != null && edge == 0)
        postDelayed(hold, ViewConfiguration.getLongPressTimeout());
    }

    void changeRange(int delta) {
      int a = initialStart, b = initialEnd;
      if (drag == 3) {
        int move = Math.max(0, Math.min(duration - (b - a), a + delta)) - targetCue.start;
        if (targetCue.group) {
          for (Cue child : cues)
            if (child.follows(targetCue))
              move = Math.max(-child.start, Math.min(duration - child.end, move));
          for (Cue child : cues) if (child.follows(targetCue)) child.moveTo(child.start + move);
        }
        targetCue.moveTo(targetCue.start + move);
        invalidate();
        overlay.invalidate();
        return;
      }
      int minSpan = Math.min(100, b - a);
      if (drag == 1) a = Math.max(0, Math.min(b - minSpan, a + delta));
      if (drag == 2) b = Math.min(duration, Math.max(a + minSpan, b + delta));
      if (targetCue == null) {
        in = a;
        out = b;
      } else {
        targetCue.trimKeepingTiming(a, b);
        a = targetCue.start;
        b = targetCue.end;
      }
      seek(drag == 1 ? a : b - 1);
    }

    void finishDrag(boolean commit) {
      removeCallbacks(hold);
      if (drag == 0) return;
      if (!commit) {
        changeRange(0);
        seek(original);
      } else {
        if (drag == 3) seek(targetCue.start);
        save();
      }
      drag = edge = 0;
      update();
      invalidate();
    }

    void strip(
        Canvas c,
        int row,
        String tag,
        String title,
        int start,
        int end,
        int color,
        boolean chosen) {
      float y = ruler + row * lane - scrollYpx, l = x(start), r = x(end);
      if (y > getHeight() || y + lane < ruler) return;
      p.setTextAlign(Paint.Align.CENTER);
      p.setTextSize(d(11));
      p.setTypeface(Typeface.DEFAULT_BOLD);
      p.setColor(chosen ? mint : 0xffb7bbc1);
      c.drawText(tag, gutter * .5f, y + d(23), p);
      p.setColor(0xff242629);
      c.drawRect(gutter, y + d(2), getWidth(), y + lane - d(2), p);
      c.save();
      c.clipRect(gutter, y, getWidth(), y + lane);
      p.setColor(color);
      c.drawRoundRect(l, y + d(3), r, y + lane - d(3), d(5), d(5), p);
      boolean video = tag.equals("V1");
      if (video) film(c, y, l, r);
      if (!video) {
        c.save();
        c.clipRect(l + d(chosen ? 8 : 2), y, r - d(chosen ? 8 : 2), y + lane);
        p.setColor(tag.equals("A1") ? -1 : bg);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(d(12));
        c.drawText(title.replace('\n', ' '), Math.max(gutter + d(7), l + d(12)), y + d(25), p);
        c.restore();
      }
      if (chosen) {
        p.setColor(video ? mint : 0xffe6daff);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d(2));
        c.drawRoundRect(l, y + d(3), r, y + lane - d(3), d(5), d(5), p);
        p.setStyle(Paint.Style.FILL);
        for (float edge : new float[] {l, r}) {
          p.setColor(video ? mint : 0xffe6daff);
          c.drawRoundRect(edge - d(6), y + d(2), edge + d(6), y + lane - d(2), d(4), d(4), p);
          p.setColor(bg);
          c.drawRoundRect(edge - d(1), y + d(14), edge + d(1), y + lane - d(14), d(1), d(1), p);
        }
      }
      c.restore();
    }

    protected void onDraw(Canvas c) {
      c.drawColor(0xff161719);
      scrollYpx = Math.min(scrollYpx, limit());
      float u = unit();
      int step = 10;
      for (int candidate : new int[] {10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 30000}) {
        step = candidate;
        if (step * u >= d(66)) break;
      }
      p.setTypeface(Typeface.MONOSPACE);
      p.setTextSize(d(10));
      p.setTextAlign(Paint.Align.CENTER);
      c.save();
      c.clipRect(gutter, 0, getWidth(), getHeight());
      for (long t = (at(gutter) / step) * (long) step;
          t <= duration && t <= Integer.MAX_VALUE && x((int) t) < getWidth() + d(55);
          t += step) {
        float px = x((int) t);
        p.setColor(0xffb1b5bc);
        c.drawText(
            step >= 100 ? time((int) t) : String.format(Locale.US, "%.2f", t / 1000f),
            px,
            d(13),
            p);
        for (int k = 0; k < 4; k++)
          c.drawRect(
              px + k * step * u / 4, d(k == 0 ? 18 : 22), px + k * step * u / 4 + d(1), ruler, p);
      }
      c.restore();
      p.setColor(mint);
      c.drawText(
          zoom >= 100
              ? Math.round(zoom) + "×"
              : zoom == 1 ? "1×" : String.format(Locale.US, "%.1f×", zoom),
          gutter * .5f,
          d(17),
          p);
      c.save();
      c.clipRect(0, ruler, getWidth(), getHeight());
      int row = 0;
      for (int i = cues.size() - 1; i >= 0; i--) {
        Cue q = cues.get(i);
        strip(
            c,
            row,
            (q.group ? "G" : "T") + (i + 1),
            q.line,
            q.start,
            q.end,
            q == selected ? 0xffd2c1f5 : 0xffaaa4bd,
            q == selected);
        float y = ruler + row++ * lane - scrollYpx;
        if (q == selected) {
          c.save();
          c.clipRect(gutter, ruler, getWidth(), getHeight());
          p.setColor(bg);
          for (int t : q.taps) c.drawCircle(x(t), y + d(33), d(2), p);
          for (int t : q.keys.keySet()) {
            c.save();
            c.rotate(45, x(t), y + d(8));
            c.drawRect(x(t) - d(3), y + d(5), x(t) + d(3), y + d(11), p);
            c.restore();
          }
          c.restore();
        }
      }
      if (tracks.video.uri != null)
        strip(
            c,
            row++,
            "V2",
            "Overlay",
            tracks.video.start,
            tracks.video.start + tracks.video.length,
            0xff9bc6ef,
            false);
      int index = 0;
      for (Grade g : grade.layers)
        strip(c, row++, "FX" + (++index), "Adjustment", g.from, g.to, 0xffffbf89, false);
      strip(
          c,
          row,
          "V1",
          "Video   " + time(out - in),
          in,
          out,
          selected == null && !audioMode ? mint : 0xff8dbbb0,
          selected == null && !audioMode);
      float y = ruler + row++ * lane - scrollYpx;
      c.save();
      c.clipRect(gutter, y, getWidth(), y + lane);
      for (int t : cuts.subSet(at(Math.min(gutter, getWidth())), true, at(getWidth()), true)) {
        p.setColor(bg);
        c.drawRect(x(t) - d(2), y + d(2), x(t) + d(2), y + lane - d(2), p);
        p.setColor(-1);
        c.drawRect(x(t) - 1, y + d(7), x(t) + 1, y + lane - d(7), p);
      }
      if (cutting && !audioMode && clips != null) {
        int i = clips.index(pos);
        float left = x(clips.start[i]), right = x(clips.end(i));
        p.setColor(0x3578e4c0);
        c.drawRect(left, y + d(3), right, y + lane - d(3), p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d(2));
        p.setColor(mint);
        c.drawRect(left, y + d(3), right, y + lane - d(3), p);
        p.setStyle(Paint.Style.FILL);
        float label = Math.max(gutter + d(4), left + d(4));
        p.setTextSize(d(11));
        float badge = p.measureText((i + 1) + " / " + clips.size()) + d(14);
        if (Math.min(getWidth(), right) - label > badge + d(6)) {
          p.setColor(0xcf121315);
          c.drawRoundRect(label, y + d(8), label + badge, y + d(33), d(6), d(6), p);
          p.setTextAlign(Paint.Align.CENTER);
          p.setColor(-1);
          p.setTextSize(d(11));
          c.drawText((i + 1) + " / " + clips.size(), label + badge / 2, y + d(25), p);
        }
      }
      c.restore();
      strip(
          c,
          row,
          "A1",
          tracks.waveform == null ? (tracks.analyzing ? "Reading audio…" : "Audio") : "",
          0,
          duration,
          0xff293c39,
          false);
      c.clipRect(gutter, ruler, getWidth(), getHeight());
      if (tracks.waveform != null) {
        float mid = y + 1.5f * lane, barWidth = Math.max(2f, d(1.5f));
        p.setColor(mint);
        p.setStrokeWidth(Math.max(1, barWidth - 1));
        for (float px = gutter; px < getWidth(); px += barWidth) {
          if (px < x(0) || px >= x(duration)) continue;
          int a = at(px), b = Math.max(a + 1, at(px + barWidth));
          float level = tracks.peak(a, b);
          if (level > 0) {
            float amp = Math.max(1, d(16) * (float) Math.sqrt(level));
            c.drawLine(px, mid - amp, px, mid + amp, p);
          }
        }
        if (tracks.analyzing) {
          p.setColor(0xee101817);
          c.drawRoundRect(getWidth() - d(40), mid - d(17), getWidth(), mid, d(4), d(4), p);
          p.setColor(0xff9ec6be);
          p.setTextSize(d(10));
          p.setTextAlign(Paint.Align.RIGHT);
          c.drawText(
              (100L * tracks.waveform.ready / tracks.waveform.peaks.length) + "%",
              getWidth() - d(6),
              mid - d(5),
              p);
        }
      }
      Clips sound = tracks.music.uri == null ? clips : tracks.music.edits;
      int offset = tracks.music.uri == null ? 0 : tracks.music.start;
      if (sound != null) {
        float top = y + lane + d(2), bottom = top + lane - d(4);
        int start = sound.index(at(Math.min(gutter, getWidth())) - offset);
        for (int k = start; k <= sound.size(); k++) {
          float edge = x(offset + sound.start[k]);
          if (edge > getWidth()) break;
          p.setColor(bg);
          c.drawRect(edge - d(2), top, edge + d(2), bottom, p);
          p.setColor(0xff9ec6be);
          c.drawRect(edge - 1, top, edge + 1, bottom, p);
        }
        if (audioMode && sound.sourceAt(pos, offset) >= 0) {
          int i = sound.index(pos - offset);
          float a = x(offset + sound.start[i]), b = x(offset + sound.end(i));
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(d(2));
          p.setColor(mint);
          c.drawRect(a, top, b, bottom, p);
          p.setStyle(Paint.Style.FILL);
        }
      }
      p.setColor(0xffffb58e);
      for (int t : beats.subSet(at(Math.min(gutter, getWidth())), true, at(getWidth()), true)) {
        p.setColor(0x66ffb58e);
        c.drawRect(x(t) - 1, ruler, x(t) + 1, getHeight(), p);
        p.setColor(0xffffb58e);
        c.drawCircle(x(t), ruler + d(3), d(3), p);
      }
      c.restore();
      p.setColor(-1);
      c.drawRect(x(pos) - d(1), d(19), x(pos) + d(1), getHeight(), p);
      c.drawRoundRect(x(pos) - d(5), d(17), x(pos) + d(5), d(25), d(3), d(3), p);
    }

    public boolean onTouchEvent(MotionEvent event) {
      if (busy || !ready) return true;
      float px = event.getX(), py = event.getY();
      int action = event.getActionMasked();
      if (action == 0) {
        pause();
        downX = px;
        downY = py;
        original = pos;
        originalY = scrollYpx;
        pinched = moved = vertical = false;
        startDrag(px, py);
      }
      if (action == MotionEvent.ACTION_CANCEL) {
        finishDrag(false);
        return true;
      }
      if (event.getPointerCount() > 1) {
        finishDrag(false);
        pinched = true;
      }
      if (action == 1) removeCallbacks(hold);
      pinch.onTouchEvent(event);
      if (event.getPointerCount() > 1) pinched = true;
      if (pinched) return true;
      float dx = px - downX, dy = py - downY;
      if (action == 2) {
        if (!moved && Math.hypot(dx, dy) > d(5)) {
          moved = true;
          removeCallbacks(hold);
          vertical = Math.abs(dy) > Math.abs(dx) && limit() > 0;
          if (!vertical && edge != 0) drag = edge;
        }
        if (drag != 0) {
          changeRange(Math.round(dx / unit()));
          return true;
        }
        if (moved) {
          if (vertical) {
            scrollYpx = Math.max(0, Math.min(limit(), originalY - dy));
            invalidate();
          } else seek(original - Math.round(dx / unit()));
        }
      }
      if (action == 1 && drag != 0) {
        finishDrag(true);
        return true;
      }
      if (action == 1 && !moved) {
        if (py < ruler) {
          if (px < gutter) {
            zoom = 1;
            invalidate();
          } else seek(at(px));
          return true;
        }
        int row = (int) ((py - ruler + scrollYpx) / lane);
        int target = px < gutter ? pos : at(px);
        if (row < cues.size()) {
          selected = cues.get(cues.size() - 1 - row);
          tail = false;
          seek(target >= selected.start && target < selected.end ? target : selected.start);
        } else if (row == cues.size() && tracks.video.uri != null) media(true);
        else if (row >= count() - 2 - grade.layers.size() && row < count() - 2) {
          Grade g = grade.layers.get(row - (count() - 2 - grade.layers.size()));
          seek(target);
          g.edit();
        } else if (row == count() - 2) {
          selected = null;
          cutting = true;
          audioMode = false;
          tail = false;
          seek(target);
        } else if (row == count() - 1) {
          if (px < gutter || tracks.music.uri == null && !originalSound) {
            media(false);
            return true;
          }
          selected = null;
          cutting = audioMode = true;
          tail = false;
          seek(target);
        }
      }
      return true;
    }
  }

  TextView undo, redo;
  ArrayDeque<String> past = new ArrayDeque<>(), future = new ArrayDeque<>();
  String last;

  void history(boolean back) {
    ArrayDeque<String> from = back ? past : future;
    if (!ready || from.isEmpty()) return;
    pause();
    // Decode the entire snapshot before changing the project or either stack.
    try {
      String state = from.peek();
      JSONArray a = new JSONArray(state);
      ArrayList<Cue> loaded = decode(new JSONArray(a.getString(2)));
      TreeSet<Integer> points = parseMarkers(a.getString(3));
      int first = a.getInt(0), lastFrame = a.getInt(1);
      Clips loadedClips =
          Clips.read(clips.sourceLength, a.getString(4), Collections.emptySortedSet());
      boolean changed = !loadedClips.save().equals(clips.save());
      int index = cues.indexOf(selected);
      prefs.edit().putString("recovery", last).apply();
      (back ? future : past).push(last);
      last = from.pop();
      setClips(loadedClips);
      restoreAudio(a);
      in = first;
      out = lastFrame;
      beats.clear();
      beats.addAll(points);
      cues.clear();
      cues.addAll(loaded);
      tail = false;
      selected = index >= 0 && index < cues.size() ? cues.get(index) : null;
      if (changed) {
        timeline.loadStrip();
        tracks.remap();
        seek(pos);
      } else update();
      save();
    } catch (Exception error) {
      toast("Unable to load edit");
    }
  }

  void duplicate() {
    if (selected == null) {
      toast("Select text in Layers first.");
      return;
    }
    pause();
    Cue src = selected;
    int a = src.end < out - 99 ? src.end : src.start;
    Cue q;
    try {
      q = src.duplicateAt(a, a >= out ? duration : out);
    } catch (IllegalArgumentException ex) {
      toast("Leave more room for this caption.");
      return;
    }
    if (a == src.start) {
      float delta = q.y > .5f ? -.15f : .15f;
      q.y += delta;
      q.y2 += delta;
      for (float[] key : q.keys.values()) key[1] += delta;
    }
    cues.add(q);
    selected = q;
    tail = false;
    seek(a);
    save();
  }

  void sync() {
    if (selected == null) {
      toast("Select a text layer first.");
      return;
    }
    pause();
    Cue q = selected;
    if (q.end <= in || q.start >= out) {
      toast("Move the text into the trimmed video first.");
      return;
    }
    int begin = Math.max(in, q.start - 1200);
    Cue.Take take = q.record(begin, out);
    ToolPanel dialog = new ToolPanel(this).setTitle("Tap sync");
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(14), d(12), d(14), d(12));
    box.setBackgroundColor(panel);
    dialog.setView(box);
    TextView info = button(box, "", () -> {});
    info.setTextSize(13);
    info.setLayoutParams(new LinearLayout.LayoutParams(-1, d(40)));
    TextView tap = button(box, "Start playback", () -> {});
    accent(tap);
    tap.setLayoutParams(new LinearLayout.LayoutParams(-1, d(64)));
    tap.setSingleLine();
    tap.setTextSize(20);
    LinearLayout row = row();
    box.addView(row);
    boolean[] running = {false}, replay = {false};
    Runnable reset =
        () -> {
          running[0] = false;
          pause();
          take.reset();
          seek(begin);
          tap.setText("Start playback");
          info.setText("Tap each word as you hear it");
        };

    button(row, "Retry", reset);
    button(
        row,
        "Auto timing",
        () -> {
          q.take = null;
          q.taps = new int[0];
          q.style = 1;
          save();
          replay[0] = true;
          dialog.dismiss();
        });
    Runnable refresh =
        () -> {
          tap.setText(take.words[take.size]);
          info.setText(
              "Tap word  "
                  + (take.size + 1)
                  + " / "
                  + take.words.length
                  + "     ·     "
                  + time(pos));
        };
    Runnable watch =
        new Runnable() {
          public void run() {
            if (!dialog.isShowing() || !running[0] || !ready) return;
            if (!player.isPlaying()) {
              reset.run();
              info.setText("Playback ended. Start another take.");
              return;
            }
            refresh.run();
            tap.postDelayed(this, 100);
          }
        };
    tap.setOnTouchListener(
        (v, event) -> {
          if (event.getActionMasked() == MotionEvent.ACTION_DOWN) v.performClick();
          return true;
        });
    tap.setOnClickListener(
        v -> {
          if (!running[0]) {
            running[0] = true;
            refresh.run();
            toggle();
            tap.removeCallbacks(watch);
            tap.postDelayed(watch, 250);
            return;
          }
          if (!player.isPlaying()) return;
          int t = position();
          if (!take.hit(t)) return;
          pos = t;
          update();
          if (take.complete()) {
            pause();
            take.commit();
            save();
            replay[0] = true;
            dialog.dismiss();
          } else refresh.run();
        });
    dialog.closed =
        () -> {
          tap.removeCallbacks(watch);
          q.take = null;
          if (ready && !isDestroyed()) {
            pause();
            seek(replay[0] ? Math.max(in, q.start - 350) : Math.max(in, q.start));
            if (replay[0]) {
              toast("Timing saved. Playing preview.");
              toggle();
            }
          }
        };
    reset.run();
    dialog.show();
  }

  void save() {
    if (!ready) return;
    JSONArray arr = encode(cues);
    saveSnapshot(arr);
  }

  JSONArray encode(List<Cue> items) {
    JSONArray arr = new JSONArray();
    for (Cue q : items) {
      JSONArray taps = new JSONArray();
      for (int t : q.taps) taps.put(t);
      arr.put(
          new JSONArray(
              Arrays.asList(
                  q.line,
                  q.start,
                  q.end,
                  q.style,
                  q.color,
                  q.size,
                  q.x,
                  q.y,
                  q.x2,
                  q.y2,
                  q.motion,
                  taps,
                  q.invert,
                  q.blur,
                  q.a,
                  q.b,
                  q.font,
                  serializeKeys(q),
                  q.glow,
                  q.spacing,
                  q.animation,
                  q.accent,
                  new JSONArray(q.highlights),
                  cues.indexOf(q.parent),
                  q.group,
                  q.opacity,
                  q.fadeIn,
                  q.fadeOut,
                  q.scaleIn,
                  q.scaleOut,
                  q.overlap,
                  q.upper,
                  q.outline,
                  q.leading,
                  q.align,
                  q.shadow)));
    }
    return arr;
  }

  void saveSnapshot(JSONArray arr) {
    String state =
        new JSONArray(
                Arrays.asList(
                    in,
                    out,
                    arr.toString(),
                    beatString(),
                    clips.save(),
                    tracks.music.uri == null ? "" : tracks.music.uri.toString(),
                    tracks.music.start,
                    tracks.music.saved,
                    tracks.base,
                    tracks.song))
            .toString();
    if (last != null && !last.equals(state)) {
      prefs.edit().putString("recovery", last).apply();
      past.push(last);
      if (past.size() > 50) past.removeLast();
      future.clear();
    }
    last = state;
    undo.setAlpha(past.isEmpty() ? .35f : 1);
    redo.setAlpha(future.isEmpty() ? .35f : 1);
    prefs
        .edit()
        .putString("uri", uri.toString())
        .putInt("in", in)
        .putInt("out", out)
        .putString("clips", clips.save())
        .putString("beats", beatString())
        .putString("layers", arr.toString())
        .apply();
  }

  ArrayList<Cue> decode(JSONArray arr) throws Exception {
    ArrayList<Cue> cues = new ArrayList<>();
    for (int i = 0; i < arr.length(); i++) {
      JSONArray z = arr.getJSONArray(i);
      Cue q = new Cue(z.getString(0), z.getInt(1), z.getInt(2));
      q.style = z.getInt(3);
      q.color = z.getInt(4);
      q.size = z.getInt(5);
      q.x = (float) z.getDouble(6);
      q.y = (float) z.getDouble(7);
      q.x2 = (float) z.getDouble(8);
      q.y2 = (float) z.getDouble(9);
      q.motion = z.getBoolean(10);
      q.invert = z.optBoolean(12);
      q.blur = z.optBoolean(13);
      q.a = (float) z.optDouble(14, 0);
      q.b = (float) z.optDouble(15, 1);
      q.font = z.optString(16, "");
      JSONArray frames = z.optJSONArray(17);
      if (frames != null)
        for (int j = 0; j < frames.length(); j++) {
          JSONArray row = frames.getJSONArray(j);
          float[] values = new float[5];
          for (int k = 0; k < 5; k++) values[k] = (float) row.getDouble(k + 1);
          q.keys.put(row.getInt(0), values);
        }
      q.glow = z.optInt(18, 23);
      q.spacing = z.optInt(19, 0);
      q.group = z.optBoolean(24);
      q.opacity = bounded(z, 25, 100, 0, 100);
      q.fadeIn = bounded(z, 26, 0, 0, 2000);
      q.fadeOut = bounded(z, 27, 0, 0, 2000);
      q.scaleIn = bounded(z, 28, 100, 10, 200);
      q.scaleOut = bounded(z, 29, 100, 10, 200);
      q.overlap = bounded(z, 30, 0, 0, 1000);
      q.upper = z.optBoolean(31);
      q.outline = bounded(z, 32, 0, 0, 14);
      q.leading = bounded(z, 33, 104, 70, 200);
      q.align = bounded(z, 34, 0, -1, 1);
      q.shadow = bounded(z, 35, 10, 0, 50);
      q.animation = z.optInt(20, 0);
      q.accent = z.optInt(21, 0xffffc38e);
      JSONArray colors = z.optJSONArray(22);
      if (colors != null)
        for (int j = 0; j < colors.length(); j++) q.highlights.add(colors.getInt(j));
      if (!font(q.font)) toast("Reimport the missing font in Effects.");
      JSONArray taps = z.optJSONArray(11);
      if (taps != null) {
        q.taps = new int[taps.length()];
        for (int j = 0; j < taps.length(); j++) q.taps[j] = taps.getInt(j);
      }
      cues.add(q);
    }
    for (int i = 0; i < cues.size(); i++) {
      int parent = arr.getJSONArray(i).optInt(23, -1);
      if (parent >= 0 && parent < cues.size() && cues.get(i).canParent(cues.get(parent)))
        cues.get(i).parent = cues.get(parent);
    }
    return cues;
  }

  void export() {
    if (tracks.music.uri != null && !tracks.music.prepared
        || tracks.video.uri != null && !tracks.video.prepared) {
      toast("Wait for the track to load.");
      return;
    }
    if (!ready) {
      pick();
      return;
    }
    pause();
    new ExportMenu().show();
  }

  final class ExportMenu {
    final ToolPanel panel = new ToolPanel(Editor.this).setTitle("Export");
    final boolean required = tracks.video.uri != null || grade.compatibility();
    final SharedPreferences defaults = getSharedPreferences("exportOptions", 0);
    final String[] labels = {"Resolution", "Frame rate", "Quality", "Audio", "Renderer"};
    final String[][] choices = {
      {"720p", "1080p", "4K UHD"},
      {"24 fps", "25 fps", "30 fps", "60 fps"},
      {"Compact", "Balanced", "High"},
      {"Include", "Mute"},
      {"Automatic", "Compatibility"}
    };
    final int[] values = {
      Math.min(required ? 1 : 2, defaults.getInt("resolution", 1)),
      defaults.getInt("fps", 2),
      defaults.getInt("quality", 1),
      0,
      required ? 1 : 0
    };
    final LinearLayout box = panel.column();
    int expanded = -1;

    TrackTime.Export settings() {
      return new TrackTime.Export(
          vw, vh, values[0], values[1], values[2], values[3] == 1, values[4] == 1);
    }

    void show() {
      panel.hideTransport = true;
      panel
          .setView(box)
          .setPositiveButton(
              "Save MP4",
              (p, id) -> {
                defaults
                    .edit()
                    .putInt("resolution", values[0])
                    .putInt("fps", values[1])
                    .putInt("quality", values[2])
                    .apply();
                render(settings());
              });
      rebuild();
      panel.show();
    }

    void rebuild() {
      Projects.resize(box);
      box.removeAllViews();
      TrackTime.Export config = settings();
      TextView summary =
          panel.label(
              String.format(
                  Locale.US,
                  "%d × %d   ·   %.1f Mbps   ·   ~%.1f MB",
                  config.width,
                  config.height,
                  config.bitrate / 1e6,
                  config.estimateMB(out - in)),
              13,
              mint);
      summary.setGravity(Gravity.CENTER);
      summary.setPadding(0, d(6), 0, d(14));
      box.addView(summary);
      for (int i = 0; i < labels.length; i++) {
        int slot = i;
        boolean locked = i == 4 && (required || config.uhd);
        LinearLayout card = panel.column();
        card.setBackground(projects.card(Editor.panel));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = d(9);
        box.addView(card, lp);
        LinearLayout row = row();
        row.setPadding(d(16), d(14), d(15), d(14));
        row.setMinimumHeight(d(54));
        card.addView(row, -1, -2);
        TextView title = panel.label(labels[i], 14, -1);
        boolean stack =
            getResources().getConfiguration().screenWidthDp
                < 400 * getResources().getConfiguration().fontScale;
        if (stack) {
          row.setOrientation(1);
          row.setGravity(Gravity.START);
          title.setPadding(0, 0, 0, d(6));
        }
        row.addView(
            title,
            stack
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1));
        String selected = choices[i][values[i]];
        TextView value = panel.label(selected, 14, locked ? 0xffafb5bd : mint);
        if (!locked)
          value.setCompoundDrawables(
              null, null, new Glyph(expanded == i ? "Raise" : "Lower", mint, d(18)), null);
        value.setCompoundDrawablePadding(d(8));
        row.addView(
            value,
            stack
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1.3f));
        row.setContentDescription(
            labels[i]
                + ", "
                + selected
                + (locked ? ", fixed" : expanded == i ? ", expanded" : ", collapsed"));
        if (!locked) Projects.press(row);
        if (!locked)
          row.setOnClickListener(
              v -> {
                expanded = expanded == slot ? -1 : slot;
                rebuild();
              });
        if (expanded != i) continue;
        for (int j = 0; j < choices[i].length; j++) {
          if (i == 0 && j == 2 && (required || values[4] == 1) || i == 1 && j == 3 && config.uhd)
            continue;
          int option = j;
          TextView item =
              button(
                  card,
                  choices[i][j],
                  () -> {
                    values[slot] = option;
                    if (values[0] == 2 && values[1] == 3) values[1] = 2;
                    expanded = -1;
                    rebuild();
                  });
          item.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
          item.setMinHeight(d(48));
          item.setPadding(d(18), d(10), d(18), d(10));
          item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
          item.setTextColor(values[i] == j ? mint : 0xffced1d6);
          if (values[i] == j)
            item.setCompoundDrawables(null, null, new Glyph("Done", mint, d(18)), null);
        }
        card.post(
            () -> {
              if (card.getParent() == box) panel.scroller.smoothScrollTo(0, card.getTop());
            });
      }
      String note =
          required
              ? "Overlays or selected effects require compatibility mode."
              : config.uhd
                  ? "4K uses the GPU and supports up to 30 fps."
                  : config.compatibility
                      ? "Select Automatic to enable 4K."
                      : "Automatic uses the GPU when supported.";
      TextView footer =
          panel.label(
              note + " Output is limited to the source dimensions. Size is estimated.",
              13,
              0xffbfc3cc);
      footer.setPadding(d(8), d(6), d(8), d(12));
      box.addView(footer);
    }
  }

  volatile boolean cancel;

  void render(TrackTime.Export settings) {
    pause();
    busy = true;
    cancel = false;
    root.setKeepScreenOn(true);
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(1);
    body.setPadding(d(24), d(14), d(24), d(8));
    TextView status = new TextView(this);
    status.setText("Opening project…");
    status.setTextSize(15);
    body.addView(status);
    ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setMax(1000);
    progress.setIndeterminate(true);
    body.addView(progress, -1, d(32));
    TextView elapsed = new TextView(this);
    body.addView(elapsed);
    ToolPanel dialog =
        new ToolPanel(this)
            .setTitle("Exporting MP4")
            .setView(body)
            .setCancelable(false)
            .setNegativeButton("Stop", null)
            .show();
    long began = SystemClock.elapsedRealtime();
    long[] stageStart = {began};
    String[] engine = {""};
    Runnable timer =
        new Runnable() {
          public void run() {
            if (!dialog.isShowing()) return;
            long s = (SystemClock.elapsedRealtime() - began) / 1000;
            elapsed.setText(String.format(Locale.US, "Elapsed  %02d:%02d", s / 60, s % 60));
            elapsed.postDelayed(this, 500);
          }
        };
    timer.run();
    dialog
        .getButton(-2)
        .setOnClickListener(
            v -> {
              cancel = true;
              v.setEnabled(false);
              status.setText("Stopping…");
            });
    new Thread(
            () -> {
              Uri file = null;
              String error = null;
              boolean[] audio = {false};
              try {
                file =
                    Encoder.write(
                        this,
                        settings,
                        (phase, done, total) ->
                            runOnUiThread(
                                () -> {
                                  if (!dialog.isShowing() || cancel) return;
                                  if (total == 0) {
                                    progress.setIndeterminate(true);
                                    status.setText(phase);
                                    stageStart[0] = SystemClock.elapsedRealtime();
                                  } else {
                                    progress.setIndeterminate(false);
                                    int n = TrackTime.permille(done, total);
                                    progress.setProgress(n);
                                    String label =
                                        n == 0
                                            ? "<0.1%"
                                            : String.format(Locale.US, "%.1f%%", n / 10f);
                                    engine[0] = phase;
                                    long dt = SystemClock.elapsedRealtime() - stageStart[0];
                                    String eta =
                                        dt > 1200 && done > 5
                                            ? "    ·    ~"
                                                + Math.max(
                                                    1,
                                                    Math.round(
                                                        (total - done) * dt / (1000.0 * done)))
                                                + "s left"
                                            : "";
                                    status.setText(phase + "   ·   " + label + eta);
                                  }
                                  if (phase.equals("Saving video…"))
                                    dialog.getButton(-2).setEnabled(false);
                                }),
                        audio);
              } catch (Exception | OutOfMemoryError ex) {
                android.util.Log.e("Kutlo", "Export", ex);
                error =
                    ex.getClass().getSimpleName()
                        + (ex.getMessage() == null ? "" : " · " + ex.getMessage());
              }
              final Uri saved = file;
              final String reason = error;
              runOnUiThread(
                  () -> {
                    busy = false;
                    root.setKeepScreenOn(false);
                    elapsed.removeCallbacks(timer);
                    if (isDestroyed()) return;
                    dialog.dismiss();
                    if (saved != null) {
                      new ToolPanel(this)
                          .setTitle("Export complete")
                          .setMessage(
                              "Saved to Movies/Kutlo"
                                  + (audio[0] ? "" : " without audio")
                                  + "\n"
                                  + engine[0]
                                  + "   ·   "
                                  + String.format(
                                      Locale.US,
                                      "%.1f s",
                                      (SystemClock.elapsedRealtime() - began) / 1000f))
                          .setPositiveButton(
                              "Open video",
                              (a, i) -> {
                                try {
                                  startActivity(
                                      new Intent(Intent.ACTION_VIEW)
                                          .setDataAndType(saved, "video/mp4")
                                          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                                } catch (ActivityNotFoundException ex) {
                                  toast("Open Movies/Kutlo in Files.");
                                }
                              })
                          .setNegativeButton("Done", null)
                          .show();
                    } else if (cancel) toast("Export cancelled");
                    else
                      new ToolPanel(this)
                          .setTitle("Export failed")
                          .setMessage(
                              reason + "\n\nCheck free space and access to the source files.")
                          .setPositiveButton(
                              "Retry at 720p",
                              (a, i) ->
                                  render(
                                      new TrackTime.Export(vw, vh, 0, 2, 1, settings.mute, true)))
                          .setNegativeButton("Close", null)
                          .show();
                  });
            },
            "Kutlo export")
        .start();
  }

  protected void onPause() {
    pause();
    super.onPause();
  }

  protected void onDestroy() {
    projects.shutdown();
    cancel = true;
    root.removeCallbacks(tick);
    tracks.clear();
    if (player != null) player.release();
    ready = false;
    if (surface != null) surface.release();
    super.onDestroy();
  }
}
