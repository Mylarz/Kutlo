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

public class Editor extends Activity {
  static final int mint = 0xff78e4c0, panel = 0xff222326, bg = 0xff121315;
  LinearLayout root;
  FrameLayout stage, frame;
  TextureView texture;
  View overlay;
  Timeline timeline;
  TextView clock, play, label;
  MediaPlayer player;
  Surface surface;
  Uri uri;
  int duration, pos, in, out, vw, vh;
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
    r.addView(v, -2, d(48));
    return v;
  }

  void icon(TextView v, String name, int color) {
    if (name.equals(v.getTag())) return;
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
    v.setLayoutParams(new LinearLayout.LayoutParams(d(46), d(46)));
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
    prefs = getSharedPreferences("project", 0);
    root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(bg);
    FrameLayout shell = new FrameLayout(this);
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
              i.getSystemWindowInsetBottom() + d(6));
          return i;
        });
    LinearLayout top = row();
    root.addView(top, -1, d(52));
    TextView title = heading = button(top, "‹  Kutlo", projects::showHome);
    title.setSingleLine();
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    title.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    title.setContentDescription("Back to projects");
    title.setCompoundDrawables(new Glyph("Back", mint, d(21)), null, null, null);
    title.setCompoundDrawablePadding(d(5));
    title.setPadding(0, 0, 0, 0);
    title.setLetterSpacing(.01f);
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
    exportAction.setLayoutParams(new LinearLayout.LayoutParams(-2, d(38)));
    stage = new FrameLayout(this);
    root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
    stage.setBackgroundColor(0xff0a0a0b);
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
    overlay.setOnTouchListener(
        (v, e) -> {
          if (busy || selected == null) return false;
          pause();
          float x = Math.max(0, Math.min(1, e.getX() / v.getWidth())),
              y = Math.max(0, Math.min(1, e.getY() / v.getHeight()));
          if (selected.keys.containsKey(pos)) {
            float[] key = selected.keys.get(pos);
            key[0] = x;
            key[1] = y;
          } else if (tail) {
            selected.x2 = x;
            selected.y2 = y;
            selected.motion = true;
          } else {
            selected.x = x;
            selected.y = y;
          }
          overlay.invalidate();
          if (e.getAction() == 1) save();
          return true;
        });
    stage.addOnLayoutChangeListener((v, a, b1, c, f, g, h, i, j) -> fit());
    LinearLayout bar = row();
    root.addView(bar, -1, d(48));
    TextView back =
        button(
            bar,
            "◀",
            () -> {
              pause();
              seek(pos - 33);
            });
    icon(back, "Previous", -1);
    back.setContentDescription("Back 33 milliseconds");
    play = button(bar, "Play", this::toggle);
    icon(play, "Play", mint);
    TextView forward =
        button(
            bar,
            "▶",
            () -> {
              pause();
              seek(pos + 33);
            });
    icon(forward, "Next", -1);
    forward.setContentDescription("Forward 33 milliseconds");
    clock =
        button(
            bar,
            "00:00.0",
            () -> {
              pause();
              seek(in);
            });
    clock.setTypeface(Typeface.MONOSPACE);
    clock.setPadding(0, 0, 0, 0);
    clock.setSingleLine();
    clock.setAutoSizeTextTypeUniformWithConfiguration(
        9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    clock.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    TextView beat = button(bar, "Beat", this::beat);
    beat.setTextColor(0xffffb58e);
    beat.setCompoundDrawables(new Glyph("Beat", 0xffffb58e, d(19)), null, null, null);
    beat.setCompoundDrawablePadding(d(5));
    timeline = new Timeline();
    root.addView(
        timeline, -1, d(getResources().getConfiguration().screenHeightDp < 670 ? 132 : 182));
    LinearLayout info = row();
    root.addView(info, -1, d(48));
    label = button(info, "Video", this::layers);
    label.setSingleLine();
    label.setEllipsize(android.text.TextUtils.TruncateAt.END);
    label.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    icon(button(info, "Layers", this::layers), "Layers", -1);
    TextView add = button(info, "+", this::addLayer);
    add.setContentDescription("Add layer");
    add.setTextSize(25);
    accent(add);
    add.setLayoutParams(new LinearLayout.LayoutParams(d(38), d(38)));
    add.setPadding(0, 0, 0, 0);
    dock = row();
    root.addView(dock, -1, d(67));
    dock.setBackgroundColor(panel);
    rebuildDock();
    projects.showHome();
  }

  final Sequence sequence = new Sequence(this);
  final TreeSet<Integer> beats = new TreeSet<>(), cuts = new TreeSet<>();

  void markers() {
    beats.clear();
    cuts.clear();
    for (String str : prefs.getString("beats", "").split(","))
      if (!str.isEmpty()) beats.add(Integer.parseInt(str));
    for (String str : prefs.getString("cuts", "").split(","))
      if (!str.isEmpty()) cuts.add(Integer.parseInt(str));
  }

  void beat() {
    if (!ready) return;
    int t = player.isPlaying() ? player.getCurrentPosition() : pos;
    Integer nearby = beats.ceiling(t - 45);
    if (nearby != null && nearby <= t + 45) beats.remove(nearby);
    else beats.add(t);
    StringJoiner joined = new StringJoiner(",");
    for (int b : beats) joined.add("" + b);
    prefs.edit().putString("beats", joined.toString()).apply();
    timeline.invalidate();
  }

  void jump(boolean next) {
    pause();
    TreeSet<Integer> points = new TreeSet<>(beats);
    points.addAll(cuts);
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
    float[] values = q.pose(t);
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
    new AlertDialog.Builder(this)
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

  @Override
  public void onBackPressed() {
    if (busy) return;
    if (projects.getVisibility() != View.VISIBLE) projects.showHome();
    else super.onBackPressed();
  }

  Tracks tracks;
  Bitmap snapshot, inset;

  void preview(Canvas c) {
    Bitmap source = null;
    if (Art.inverted(cues, pos) && texture.isAvailable()) {
      int w = c.getWidth(), h = c.getHeight();
      if (snapshot == null || snapshot.getWidth() != w || snapshot.getHeight() != h)
        snapshot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      source = texture.getBitmap(snapshot);
      if (source != null && tracks.video.visible(pos) && tracks.pip.isAvailable()) {
        Rect r = tracks.rect(w, h);
        if (inset == null || inset.getWidth() != r.width() || inset.getHeight() != r.height())
          inset = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888);
        if (tracks.pip.getBitmap(inset) != null)
          tracks.looks.draw(new Canvas(source), inset, r, pos);
      }
    }
    Art.draw(c, cues, pos, source);
  }

  void saveMedia() {
    SharedPreferences.Editor fx = prefs.edit();
    tracks.looks.save(fx);
    fx.apply();
    prefs
        .edit()
        .putString("music", tracks.music.uri == null ? null : tracks.music.uri.toString())
        .putString("pip", tracks.video.uri == null ? null : tracks.video.uri.toString())
        .putInt("musicStart", tracks.music.start)
        .putInt("pipStart", tracks.video.start)
        .putFloat("width", tracks.fraction)
        .putInt("corner", tracks.corner)
        .apply();
  }

  void restoreMedia(boolean restore) {
    tracks.clear();
    tracks.looks.load(restore ? prefs : null);
    tracks.fraction = restore ? prefs.getFloat("width", .42f) : .42f;
    tracks.corner = restore ? prefs.getInt("corner", 1) : 1;
    String music = restore ? prefs.getString("music", null) : null,
        pip = restore ? prefs.getString("pip", null) : null;
    if (music != null) tracks.music.load(Uri.parse(music), prefs.getInt("musicStart", 0));
    else tracks.wave();
    if (pip != null) tracks.video.load(Uri.parse(pip), prefs.getInt("pipStart", 0));
    saveMedia();
  }

  void choose(int id) {
    pause();
    startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(id == 2 ? "audio/*" : id == 3 ? "video/*" : "*/*"),
        id);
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
      if (selected != null && font(u.toString())) {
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
        for (int i = 0; i < x.getTrackCount(); i++)
          if ("audio/mp4a-latm".equals(x.getTrackFormat(i).getString("mime"))) ok = true;
      } catch (Exception ignored) {
      } finally {
        x.release();
      }
      if (!ok) {
        toast("Choose an M4A file with AAC audio.");
        return;
      }
    }
    (id == 2 ? tracks.music : tracks.video).load(u, pos);
    saveMedia();
    update();
  }

  void media(boolean video) {
    if (!ready) {
      pick();
      return;
    }
    pause();
    Tracks.Layer layer = video ? tracks.video : tracks.music;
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
              "Replace sound with AAC / M4A here", "Move start here", "Restore original sound"
            };
    new AlertDialog.Builder(this)
        .setTitle((video ? "Video overlay" : "Soundtrack") + " · " + time(pos))
        .setItems(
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
              } else layer.clear();
              if (!video) tracks.wave();
              saveMedia();
              update();
            })
        .show();
  }

  void placement() {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    Spinner corner = new Spinner(this);
    corner.setAdapter(
        new ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Top left", "Top right", "Bottom left", "Bottom right", "Center"}));
    corner.setSelection(tracks.corner);
    box.addView(corner, -1, d(52));
    SeekBar size = new SeekBar(this);
    size.setMin(12);
    size.setMax(100);
    size.setProgress(Math.round(tracks.fraction * 100));
    size.setContentDescription("Overlay size");
    box.addView(size, -1, d(56));
    new AlertDialog.Builder(this)
        .setTitle("Overlay placement")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              tracks.corner = corner.getSelectedItemPosition();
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
    new AlertDialog.Builder(this)
        .setTitle("Text effects")
        .setItems(
            new String[] {
              (q.invert ? "✓  " : "") + "Invert footage inside letters",
              (q.blur ? "✓  " : "") + "Motion blur",
              "Easing graph",
              "Import TTF or OTF",
              "Reset font"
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
              update();
              save();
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
    new AlertDialog.Builder(this)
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
    if (req == 8) {
      sequence.result(data);
      return;
    }
    Uri u = data.getData();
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
            projects.activate(id);
            heading.setText(prefs.getString("name", "Kutlo"));
            timeline.zoom = 1;
            timeline.scrollYpx = 0;
            markers();
            if (player != null) player.release();
            player = m;
            uri = u;
            duration = out = m.getDuration();
            in = pos = 0;
            vw = Math.max(1, m.getVideoWidth());
            vh = Math.max(1, m.getVideoHeight());
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
              r.setDataSource(this, u);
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
            if (restore) restore();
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
                    if (Art.inverted(cues, pos)) overlay.invalidate();
                  }

                  public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
                });
            if (texture.isAvailable()) attach(texture.getSurfaceTexture());
            m.setOnCompletionListener(
                a -> {
                  icon(play, "Play", mint);
                  seek(in);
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
    if (surface != null) surface.release();
    surface = new Surface(s);
    player.setSurface(surface);
    seek(in);
  }

  void pause() {
    if (ready && player.isPlaying()) player.pause();
    if (ready) tracks.sync(false, false);
    icon(play, "Play", mint);
  }

  void seek(int t) {
    if (ready) {
      pos = Math.max(0, Math.min(duration - 1, t));
      player.seekTo(pos, MediaPlayer.SEEK_CLOSEST);
      tracks.sync(player.isPlaying(), true);
      update();
    }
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
    root.removeCallbacks(tick);
    root.postDelayed(tick, 42);
  }

  Runnable tick =
      new Runnable() {
        public void run() {
          if (!ready || !player.isPlaying()) return;
          pos = player.getCurrentPosition();
          tracks.sync(true, false);
          if (pos >= out) {
            pause();
            seek(in);
            return;
          }
          update();
          root.postDelayed(this, 25);
        }
      };

  String time(int t) {
    return String.format(Locale.US, "%02d:%02d.%d", t / 60000, t / 1000 % 60, t / 100 % 10);
  }

  void update() {
    clock.setText(
        String.format(Locale.US, "%02d:%02d.%03d", pos / 60000, pos / 1000 % 60, pos % 1000));
    if (dockFor != selected) {
      rebuildDock();
      timeline.focus();
    }
    label.setTextColor(selected == null ? mint : 0xffd2c1f5);
    label.setText(
        selected == null
            ? "Video  ·  " + time(out - in)
            : (tail ? "◆ End  " : "◆ Start  ") + selected.line);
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

  void layers() {
    pause();
    String[] names = new String[cues.size() + 1];
    names[0] = "Video trim";
    for (int i = 1; i < names.length; i++)
      names[i] = time(cues.get(i - 1).start) + "   " + cues.get(i - 1).line;
    new AlertDialog.Builder(this)
        .setTitle("Layers")
        .setItems(
            names,
            (a, i) -> {
              selected = i == 0 ? null : cues.get(i - 1);
              tail = false;
              if (selected != null) seek(selected.start);
              update();
            })
        .show();
  }

  void edit(Cue old) {
    if (!ready) {
      pick();
      return;
    }
    pause();
    Cue q =
        old != null
            ? old
            : new Cue(
                "", Math.min(pos, Math.max(0, duration - 500)), Math.min(duration, pos + 3000));
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(20), 0, d(20), 0);
    EditText input = new EditText(this);
    input.setHint("Enter lyrics or a title");
    input.setText(q.line);
    input.setMaxLines(5);
    box.addView(input);
    Spinner style = new Spinner(this);
    style.setAdapter(
        new ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Solid", "Word by word", "Glow"}));
    style.setSelection(q.style);
    box.addView(style, -1, d(48));
    SeekBar size = new SeekBar(this);
    size.setMax(23);
    size.setProgress(q.size - 3);
    size.setContentDescription("Text size");
    box.addView(size, -1, d(48));
    int[] colors = {-1, mint, 0xffffb953, 0xffff829d, 0xff9aaaff, 0xff000000};
    int[] chosen = {q.color};
    LinearLayout palette = row();
    box.addView(palette);
    for (int color : colors) {
      TextView v = button(palette, "●", () -> {});
      v.setTextColor(color);
      v.setTextSize(23);
      v.setMinWidth(0);
      v.setPadding(0, 0, 0, 0);
      v.setLayoutParams(new LinearLayout.LayoutParams(0, d(48), 1));
      v.setOnClickListener(
          z -> {
            chosen[0] = color;
            input.setTextColor(color);
            input.setBackgroundColor(color == 0xff000000 ? -1 : panel);
          });
    }
    CheckBox still = new CheckBox(this);
    still.setText("Clear motion and keyframes");
    if (q.motion || !q.keys.isEmpty()) box.addView(still);
    new AlertDialog.Builder(this)
        .setTitle("Text layer")
        .setView(box)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Apply",
            (a, b) -> {
              String s = input.getText().toString().trim();
              if (s.isEmpty()) return;
              if (!s.equals(q.line)) q.taps = new int[0];
              q.line = s;
              q.style = style.getSelectedItemPosition();
              q.size = size.getProgress() + 3;
              q.color = chosen[0];
              if (still.isChecked()) {
                q.motion = false;
                q.keys.clear();
              }
              if (old == null) cues.add(q);
              selected = q;
              tail = false;
              seek(q.start);
              save();
            })
        .show();
  }

  TextView heading;
  LinearLayout dock;
  Cue dockFor;

  void addLayer() {
    pause();
    new AlertDialog.Builder(this)
        .setTitle("Add layer")
        .setItems(
            new String[] {"Text", "Video overlay", "Soundtrack"},
            (d, i) -> {
              if (i == 0) edit(null);
              else choose(i == 1 ? 3 : 2);
            })
        .show();
  }

  void tool(String title, Runnable run) {
    TextView v = button(dock, title, run);
    boolean strong = title.equals("Tap sync") || title.equals("Text");
    int color = strong ? mint : 0xffe6e8eb;
    v.setTextColor(color);
    v.setTypeface(Typeface.create("sans-serif-medium", 0));
    v.setTextSize(12);
    v.setPadding(0, d(4), 0, d(4));
    v.setSingleLine();
    v.setCompoundDrawables(null, new Glyph(title, color, d(22)), null, null);
    v.setCompoundDrawablePadding(d(5));
    v.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
  }

  void rebuildDock() {
    dock.removeAllViews();
    dockFor = selected;
    if (selected == null) {
      tool("Text", () -> edit(null));
      tool("Audio", () -> media(false));
      tool("Overlay", () -> media(true));
      tool("Trim", this::more);
    } else {
      tool("Edit", () -> edit(selected));
      tool("Tap sync", this::sync);
      tool("Key", this::keys);
      tool("Effects", this::effects);
      tool("More", this::more);
    }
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
              "Delete caption"
            };
    new AlertDialog.Builder(this)
        .setTitle(selected == null ? "Video" : "Caption")
        .setItems(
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
              else {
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
    int gutter = d(43), ruler = d(28), lane = d(37);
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
      return (getWidth() + gutter) * .5f;
    }

    float unit() {
      return Math.max(1, getWidth() - gutter) * zoom / Math.max(1, Math.min(10000, duration));
    }

    float x(int t) {
      return center() + (t - pos) * unit();
    }

    int at(float pixel) {
      return Math.max(0, Math.min(duration - 1, pos + Math.round((pixel - center()) / unit())));
    }

    int count() {
      return cues.size() + 2 + (tracks.video.uri == null ? 0 : 1);
    }

    float limit() {
      return Math.max(0, count() * lane + ruler - getHeight());
    }

    void focus() {
      int i =
          selected == null
              ? cues.size() + (tracks.video.uri != null ? 1 : 0)
              : cues.size() - 1 - cues.indexOf(selected);
      scrollYpx =
          Math.max(
              0,
              Math.min(
                  limit(),
                  Math.max((i + 1) * lane + ruler - getHeight(), Math.min(scrollYpx, i * lane))));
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
      if (chosen) {
        p.setColor(-1);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d(1.5f));
        c.drawRoundRect(l, y + d(3), r, y + lane - d(3), d(5), d(5), p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        for (float edge : new float[] {l + d(4), r - d(6)})
          c.drawRect(edge, y + d(11), edge + d(2), y + d(26), p);
      }
      c.clipRect(l, y, r, y + lane);
      p.setColor(bg);
      p.setTextAlign(Paint.Align.LEFT);
      p.setTextSize(d(12));
      c.drawText(title.replace('\n', ' '), Math.max(gutter + d(7), l + d(10)), y + d(23), p);
      c.restore();
    }

    protected void onDraw(Canvas c) {
      c.drawColor(0xff191b1d);
      scrollYpx = Math.min(scrollYpx, limit());
      float u = unit();
      int step = 50;
      while (step * u < d(72) && step < 100000000) step *= 2;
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
          zoom == 1 ? "1×" : String.format(Locale.US, "%.1f×", zoom), gutter * .5f, d(17), p);
      c.save();
      c.clipRect(0, ruler, getWidth(), getHeight());
      int row = 0;
      for (int i = cues.size() - 1; i >= 0; i--) {
        Cue q = cues.get(i);
        strip(
            c,
            row,
            "T" + (i + 1),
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
          for (int t : q.taps) c.drawCircle(x(t), y + d(29), d(2), p);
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
      strip(
          c,
          row,
          "V1",
          "Video   " + time(out - in),
          in,
          out,
          selected == null ? mint : 0xff8dbbb0,
          selected == null);
      float y = ruler + row++ * lane - scrollYpx;
      p.setColor(bg);
      for (int t : cuts)
        if (x(t) > gutter) c.drawRect(x(t) - d(1), y + d(3), x(t) + d(1), y + lane - d(3), p);
      strip(c, row, "A1", tracks.peaks == null ? "Audio" : "", 0, duration, 0xff374c48, false);
      c.clipRect(gutter, ruler, getWidth(), getHeight());
      if (tracks.peaks != null) {
        float[] peaks = tracks.peaks;
        float mid = y + 1.5f * lane;
        p.setColor(mint);
        p.setStrokeWidth(Math.max(1, Math.min(d(3), u * duration / peaks.length)));
        for (int j = 0; j < peaks.length; j++) {
          float px = x((int) ((long) j * duration / peaks.length)),
              amp = Math.max(1, d(14) * peaks[j]);
          c.drawLine(px, mid - amp, px, mid + amp, p);
        }
      }
      p.setColor(0xffffb58e);
      for (int t : beats) {
        c.drawRect(x(t) - 1, ruler, x(t) + 1, getHeight(), p);
        c.drawCircle(x(t), ruler + d(3), d(3), p);
      }
      c.restore();
      p.setColor(-1);
      c.drawRect(center() - d(1), d(19), center() + d(1), getHeight(), p);
      c.drawRoundRect(center() - d(5), d(17), center() + d(5), d(25), d(3), d(3), p);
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
      }
      pinch.onTouchEvent(event);
      if (event.getPointerCount() > 1) pinched = true;
      if (pinched) return true;
      float dx = px - downX, dy = py - downY;
      if (action == 2) {
        if (!moved && Math.hypot(dx, dy) > d(5)) {
          moved = true;
          vertical = Math.abs(dy) > Math.abs(dx) && limit() > 0;
        }
        if (moved) {
          if (vertical) {
            scrollYpx = Math.max(0, Math.min(limit(), originalY - dy));
            invalidate();
          } else seek(original - Math.round(dx / unit()));
        }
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
        else if (row == count() - 2) {
          selected = null;
          tail = false;
          seek(target);
        } else if (row == count() - 1) media(false);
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
    (back ? future : past).push(last);
    String state = from.pop();
    int index = cues.indexOf(selected);
    try {
      JSONArray a = new JSONArray(state);
      prefs
          .edit()
          .putInt("in", a.getInt(0))
          .putInt("out", a.getInt(1))
          .putString("layers", a.getString(2))
          .apply();
      last = state;
      cues.clear();
      restore();
      tail = false;
      selected = index >= 0 && index < cues.size() ? cues.get(index) : null;
      update();
      save();
    } catch (JSONException error) {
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
    Cue q =
        new Cue(
            src.line, a, (int) Math.min(a >= out ? duration : out, (long) a + src.end - src.start));
    q.x = src.x;
    q.y = src.y;
    q.x2 = src.x2;
    q.y2 = src.y2;
    q.motion = src.motion;
    q.invert = src.invert;
    q.blur = src.blur;
    q.a = src.a;
    q.b = src.b;
    q.font = src.font;
    q.glow = src.glow;
    q.spacing = src.spacing;
    for (Map.Entry<Integer, float[]> entry : src.keys.entrySet()) {
      int shifted = entry.getKey() + a - src.start;
      if (shifted < q.end) q.keys.put(shifted, entry.getValue().clone());
    }
    q.size = src.size;
    q.style = src.style;
    q.color = src.color;
    if (a == src.start) {
      q.y = q.y > .5f ? q.y - .15f : q.y + .15f;
      q.y2 = q.y;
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
    Dialog dialog = new Dialog(this);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(14), d(12), d(14), d(12));
    box.setBackgroundColor(panel);
    dialog.setContentView(box);
    Window window = dialog.getWindow();
    window.setGravity(Gravity.BOTTOM);
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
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
    button(row, "Cancel", dialog::dismiss);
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
          int t = player.getCurrentPosition();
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
    dialog.setOnDismissListener(
        a -> {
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
        });
    reset.run();
    dialog.show();
    window.setLayout(-1, -2);
  }

  void save() {
    if (!ready) return;
    JSONArray arr = new JSONArray();
    for (Cue q : cues) {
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
                  q.spacing)));
    }
    String state = new JSONArray(Arrays.asList(in, out, arr.toString())).toString();
    if (last != null && !last.equals(state)) {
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
        .putString("layers", arr.toString())
        .apply();
  }

  void restore() {
    try {
      int a = prefs.getInt("in", 0), b = prefs.getInt("out", duration);
      if (a >= 0 && b <= duration && a < b) {
        in = a;
        out = b;
      }
      JSONArray arr = new JSONArray(prefs.getString("layers", "[]"));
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
        if (!font(q.font)) toast("Reimport the missing font in Effects.");
        JSONArray taps = z.optJSONArray(11);
        if (taps != null) {
          q.taps = new int[taps.length()];
          for (int j = 0; j < taps.length(); j++) q.taps[j] = taps.getInt(j);
        }
        cues.add(q);
      }
    } catch (Exception ignored) {
    }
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
    String[] options = {"720p    ·    30 fps", "1080p    ·    30 fps", "1080p    ·    60 fps"};
    int[] choice = {0};
    boolean overlayPresent = tracks.video.uri != null;
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(18), 0, d(18), d(8));
    CheckBox legacy = new CheckBox(this);
    legacy.setChecked(overlayPresent);
    legacy.setEnabled(!overlayPresent);
    legacy.setText(overlayPresent ? "Compatibility mode for overlays" : "Use compatibility mode");
    box.addView(legacy);
    TextView note = new TextView(this);
    note.setTextSize(13);
    note.setPadding(d(6), 0, d(6), 0);
    note.setText(
        (overlayPresent ? "" : "GPU acceleration is automatic. ")
            + "Keep Kutlo open. AAC audio only. Other formats export silently.");
    box.addView(note);
    new AlertDialog.Builder(this)
        .setTitle("Export video")
        .setSingleChoiceItems(options, 0, (a, i) -> choice[0] = i)
        .setView(box)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Save MP4", (a, b) -> render(choice[0], legacy.isChecked()))
        .show();
  }

  volatile boolean cancel;

  void render(int preset, boolean compatibility) {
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
    AlertDialog dialog =
        new AlertDialog.Builder(this)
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
                        preset,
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
                        audio,
                        compatibility);
              } catch (Exception ex) {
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
                      new AlertDialog.Builder(this)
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
                      new AlertDialog.Builder(this)
                          .setTitle("Export failed")
                          .setMessage(
                              reason + "\n\nCheck free space and access to the source files.")
                          .setPositiveButton("Retry at 720p", (a, i) -> render(0, true))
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
    projects.worker.shutdownNow();
    cancel = true;
    root.removeCallbacks(tick);
    tracks.clear();
    if (player != null) player.release();
    ready = false;
    if (surface != null) surface.release();
    super.onDestroy();
  }
}
