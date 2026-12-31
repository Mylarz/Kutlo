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
    TextView title = button(top, "‹  Kutlo", projects::showHome);
    title.setContentDescription("Back to projects");
    title.setLetterSpacing(.02f);
    title.setTextColor(mint);
    flex(top, new View(this));
    undo = button(top, "↶", () -> history(true));
    redo = button(top, "↷", () -> history(false));
    undo.setContentDescription("Undo");
    redo.setContentDescription("Redo");
    for (TextView v : new TextView[] {undo, redo}) {
      v.setTextSize(23);
      v.setPadding(0, 0, 0, 0);
      v.setAlpha(.35f);
    }
    button(top, "+", this::pick).setContentDescription("New project");
    accent(button(top, "Export", this::export));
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
    root.addView(bar, -1, d(50));
    play = button(bar, "Play", this::toggle);
    play.setTextColor(mint);
    clock = button(bar, "00:00.0", () -> seek(in));
    clock.setTypeface(Typeface.MONOSPACE);
    clock.setTextSize(12);
    clock.setPadding(d(3), 0, d(3), 0);
    clock.setSingleLine();
    clock.setAutoSizeTextTypeUniformWithConfiguration(
        9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    clock.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    button(bar, "Beat", this::beat).setTextColor(0xffffb58e);
    button(bar, "+ Text", () -> edit(null)).setTextColor(mint);
    timeline = new Timeline();
    root.addView(timeline, -1, d(126));
    LinearLayout info = row();
    root.addView(info, -1, d(46));
    label = button(info, "Video", this::layers);
    label.setSingleLine();
    label.setEllipsize(android.text.TextUtils.TruncateAt.END);
    label.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    button(info, "Layers", this::layers);
    button(
        info,
        "Edit",
        () -> {
          if (selected != null) edit(selected);
          else edit(null);
        });
    HorizontalScrollView scroll = new HorizontalScrollView(this);
    root.addView(scroll, -1, d(50));
    LinearLayout tools = row();
    scroll.addView(tools);
    tools.setBackgroundColor(panel);
    button(tools, "◆ Key", this::keys).setTextColor(mint);
    button(tools, "Audio", () -> media(false));
    button(tools, "Overlay", () -> media(true));
    button(tools, "Effects", this::effects);
    button(tools, "Tap sync", this::sync);
    button(tools, "‹ Mark", () -> jump(false));
    button(tools, "Mark ›", () -> jump(true));
    button(tools, "Set in", () -> mark(true));
    button(tools, "Set out", () -> mark(false));
    button(tools, "Start ◆", () -> anchor(false));
    button(tools, "End ◆", () -> anchor(true));
    button(tools, "Duplicate", this::duplicate);
    button(
        tools,
        "Reset trim",
        () -> {
          in = 0;
          out = duration;
          update();
          save();
        });
    button(
        tools,
        "Delete text",
        () -> {
          if (selected != null) {
            cues.remove(selected);
            selected = null;
            update();
            save();
          }
        });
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
                  play.setText("Play");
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
    play.setText("Play");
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
    play.setText("Pause");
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
    clock.setText(time(pos) + " / " + time(duration));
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

  class Timeline extends View {
    Paint p = new Paint(1);

    Timeline() {
      super(Editor.this);
      setContentDescription("Scrub video");
    }

    protected void onDraw(Canvas c) {
      float unit = getWidth() / (float) Math.max(duration, 1);
      c.drawColor(panel);
      p.setTextSize(d(10));
      for (int i = 0; i < 5; i++) {
        p.setColor(0xffb1b5bc);
        c.drawText(time((int) (duration * (i / 5f))), getWidth() * i / 5f + 3, d(14), p);
      }
      p.setColor(0xff17181a);
      c.drawRoundRect(0, d(22), getWidth(), d(48), d(4), d(4), p);
      c.drawRoundRect(0, d(54), getWidth(), d(79), d(4), d(4), p);
      p.setColor(selected == null ? mint : 0xff8dbbb0);
      c.drawRoundRect(in * unit, d(22), out * unit, d(48), d(4), d(4), p);
      caption(c, "V1    " + time(out - in), in * unit, out * unit, 39);
      if (cues.isEmpty()) {
        p.setColor(0xffb1b5bc);
        c.drawText("T     Add a caption with + Text", d(8), d(70), p);
      }
      for (Cue q : cues) {
        p.setColor(q == selected ? 0xffd2c1f5 : 0xffaaa4bd);
        c.drawRoundRect(q.start * unit, d(54), q.end * unit, d(79), d(4), d(4), p);
        caption(c, q.line, q.start * unit, q.end * unit, 69);
      }
      if (selected != null) {
        p.setColor(0xffd2c1f5);
        c.drawRect(selected.start * unit, d(54), selected.end * unit, d(79), p);
        caption(c, selected.line, selected.start * unit, selected.end * unit, 69);
      }
      p.setColor(0xff9bc6ef);
      if (tracks.video.uri != null)
        c.drawRoundRect(
            unit * tracks.video.start,
            d(84),
            unit * (tracks.video.start + tracks.video.length),
            d(98),
            d(3),
            d(3),
            p);
      p.setColor(mint);
      p.setStrokeWidth(1);
      if (tracks.video.uri != null)
        caption(
            c,
            "V2   Overlay",
            unit * tracks.video.start,
            unit * (tracks.video.start + tracks.video.length),
            95);
      else {
        p.setColor(0xffb1b5bc);
        c.drawText("+    Video overlay", d(8), d(95), p);
      }
      p.setColor(mint);
      if (tracks.peaks != null) {
        float[] peaks = tracks.peaks;
        for (int i = 0; i < peaks.length; i++) {
          float x = getWidth() * i / (float) peaks.length, amp = d(11) * peaks[i];
          c.drawLine(x, d(112) - amp, x, d(112) + amp, p);
        }
      }
      if (selected != null && selected.timed()) {
        p.setColor(bg);
        for (int t : selected.taps) c.drawCircle(t * unit, d(75), d(2), p);
      }
      p.setColor(bg);
      for (int t : cuts) c.drawRect(t * unit - d(1), d(22), t * unit + d(1), d(48), p);
      if (selected != null)
        for (int t : selected.keys.keySet()) {
          c.save();
          c.rotate(45, t * unit, d(59));
          c.drawRect(t * unit - d(3), d(56), t * unit + d(3), d(62), p);
          c.restore();
        }
      p.setColor(0xffffb58e);
      for (int t : beats) {
        c.drawRect(t * unit - 1, d(85), t * unit + 1, d(123), p);
        c.drawCircle(t * unit, d(85), d(3), p);
      }
      p.setColor(-1);
      c.drawRect(pos * unit - d(1), 0, pos * unit + d(1), getHeight(), p);
      c.drawCircle(pos * unit, d(4), d(4), p);
    }

    void caption(Canvas c, String name, float l, float r, int y) {
      if (r - l < d(12)) return;
      c.save();
      c.clipRect(l, 0, r - d(3), getHeight());
      p.setColor(bg);
      p.setTypeface(Typeface.DEFAULT_BOLD);
      c.drawText(name.replace('\n', ' '), l + d(6), d(y), p);
      p.setTypeface(Typeface.DEFAULT);
      c.restore();
    }

    float downX, downY;

    public boolean onTouchEvent(MotionEvent e) {
      if (!busy && ready) {
        pause();
        if (e.getAction() == 0) {
          downX = e.getX();
          downY = e.getY();
        }
        if (e.getAction() == 1
            && Math.abs(e.getX() - downX) < d(5)
            && Math.abs(e.getY() - downY) < d(5)) {
          int t = (int) (duration * (e.getX() / getWidth()));
          if (downY >= d(22) && downY <= d(48)) {
            selected = null;
            tail = false;
          }
          if (downY >= d(54) && downY <= d(79)) {
            for (int i = cues.size() - 1; i >= 0; i--) {
              Cue q = cues.get(i);
              if (t >= q.start && t < q.end) {
                selected = q;
                tail = false;
                break;
              }
            }
          }
          if (downY >= d(84) && downY <= d(98)) {
            media(true);
            return true;
          }
        }
        seek((int) (duration * (e.getX() / getWidth())));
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
      toast("Add or select a text layer first.");
      return;
    }
    pause();
    Cue q = selected;
    if (q.end <= in || q.start >= out) {
      toast("Move the layer inside the video trim.");
      return;
    }
    String[] words = q.words();
    int[] hits = new int[words.length];
    int[] index = {0};
    int begin = Math.max(in, q.start - 1200), finish = Math.min(out, q.end);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(d(16), d(12), d(16), d(12));
    Dialog dialog = new Dialog(this);
    dialog.setContentView(box);
    Window window = dialog.getWindow();
    window.setGravity(Gravity.BOTTOM);
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    window.setLayout(-1, -2);
    TextView info = button(box, "Tap each word as you hear it", () -> {});
    info.setTextSize(13);
    TextView tap = button(box, "Start playback", () -> {});
    accent(tap);
    tap.setLayoutParams(new LinearLayout.LayoutParams(-1, d(64)));
    tap.setSingleLine();
    tap.setTextSize(19);
    LinearLayout row = row();
    box.addView(row);
    button(row, "Cancel", dialog::dismiss);
    button(
        row,
        "Auto timing",
        () -> {
          q.taps = new int[0];
          q.style = 1;
          dialog.dismiss();
          save();
        });
    Runnable reset =
        () -> {
          pause();
          seek(begin);
          index[0] = 0;
          tap.setText("Start playback");
          info.setText("Tap each word as you hear it");
        };
    boolean[] running = {false};
    button(
        row,
        "Retry",
        () -> {
          running[0] = false;
          reset.run();
        });
    Runnable refresh =
        () -> {
          tap.setText(words[index[0]]);
          info.setText(
              (index[0] + 1)
                  + " / "
                  + words.length
                  + "    ·    "
                  + time(q.start)
                  + " – "
                  + time(finish));
        };
    tap.setOnTouchListener(
        (v, event) -> {
          if (event.getAction() == MotionEvent.ACTION_DOWN) v.performClick();
          return true;
        });
    tap.setOnClickListener(
        v -> {
          if (!running[0]) {
            running[0] = true;
            refresh.run();
            toggle();
            return;
          }
          int t = player.getCurrentPosition();
          if (!player.isPlaying() || t >= finish) {
            running[0] = false;
            reset.run();
            info.setText("Layer ended. Retry or extend Set out.");
            return;
          }
          if (t < q.start) {
            info.setText("Wait for " + time(q.start));
            return;
          }
          if (index[0] > 0 && t <= hits[index[0] - 1]) return;
          hits[index[0]++] = t;
          if (index[0] == words.length) {
            q.taps = hits;
            q.style = 1;
            dialog.dismiss();
            save();
            toast("Word timing saved");
            return;
          }
          refresh.run();
        });
    dialog.setOnDismissListener(
        a -> {
          if (ready && !isDestroyed()) {
            pause();
            seek(q.start);
          }
        });
    reset.run();
    dialog.show();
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
    String[] options = {"720p  •  30 fps", "1080p  •  30 fps", "1080p  •  60 fps"};
    int[] choice = {0};
    new AlertDialog.Builder(this)
        .setTitle("MP4  /  Maximum quality")
        .setSingleChoiceItems(options, 0, (a, i) -> choice[0] = i)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Next",
            (a, b) ->
                new AlertDialog.Builder(this)
                    .setTitle(options[choice[0]])
                    .setMessage(
                        "Original aspect ratio. AAC audio only. Other tracks export silently. Keep"
                            + " Kutlo open. If your encoder fails, try 720p.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Save to Movies", (z, k) -> render(choice[0]))
                    .show())
        .show();
  }

  volatile boolean cancel;

  void render(int preset) {
    busy = true;
    cancel = false;
    root.setKeepScreenOn(true);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle("Exporting")
            .setMessage("Preparing…")
            .setCancelable(false)
            .setNegativeButton("Stop", (a, b) -> cancel = true)
            .show();
    new Thread(
            () -> {
              String result;
              try {
                result =
                    Encoder.write(
                        this, preset, n -> runOnUiThread(() -> dialog.setMessage(n + "%")));
              } catch (Exception e) {
                android.util.Log.e("Kutlo", "Render", e);
                result = cancel ? "Export cancelled" : "Export failed. " + e.getMessage();
              }
              String message = result;
              runOnUiThread(
                  () -> {
                    busy = false;
                    root.setKeepScreenOn(false);
                    if (!isDestroyed()) {
                      dialog.dismiss();
                      toast(message);
                    }
                  });
            })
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
