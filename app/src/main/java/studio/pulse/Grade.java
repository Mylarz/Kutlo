package studio.pulse;

import android.content.*;
import android.graphics.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class Grade {
  final Editor e;
  static final String[] NAMES = {
    "Exposure",
    "Contrast",
    "Saturation",
    "Warmth",
    "Shake",
    "RGB split",
    "Chromatic aberration",
    "Directional blur",
    "Wave displacement",
    "VHS",
    "Film grain",
    "Camera push",
    "3D tilt",
    "Hue shift",
    "Sepia",
    "Negative",
    "Tint",
    "Zoom",
    "Frame X",
    "Frame Y",
    "Mirror",
    "Flip",
    "Vignette"
  };
  int[] v = new int[NAMES.length];
  int from = 0, to = Integer.MAX_VALUE;
  Bitmap preview;

  Grade(Editor editor) {
    e = editor;
  }

  final ArrayList<Grade> layers = new ArrayList<>();

  int[] at(int ms) {
    if (layers.isEmpty()) return v;
    int[] combined = new int[NAMES.length];
    if (ms >= from && ms < to) System.arraycopy(v, 0, combined, 0, v.length);
    for (Grade g : layers)
      if (ms >= g.from && ms < g.to) for (int j = 0; j < v.length; j++) combined[j] += g.v[j];
    for (int i = 0; i < v.length; i++) combined[i] = Math.max(-100, Math.min(100, combined[i]));
    return combined;
  }

  boolean compatibility() {
    for (Grade g : layers) if (g.compatibility()) return true;
    return v[7] + v[8] + v[9] + v[10] + v[12] != 0;
  }

  boolean enabled() {
    for (int value : v) if (value != 0) return true;
    return false;
  }

  boolean active(int ms) {
    for (Grade g : layers) if (g.active(ms)) return true;
    return ms >= from && ms < to && enabled();
  }

  String pack() {
    JSONArray a = new JSONArray();
    for (int x : v) a.put(x);
    return a.toString();
  }

  void unpack(String s) {
    try {
      JSONArray a = new JSONArray(s);
      for (int i = 0; i < v.length; i++) v[i] = Math.max(-offset(i), Math.min(100, a.optInt(i)));
    } catch (Exception ignored) {
      Arrays.fill(v, 0);
    }
  }

  void persist() {
    JSONArray entries = new JSONArray();
    for (Grade g : layers) entries.put(new JSONArray(Arrays.asList(g.from, g.to, g.pack())));
    e.prefs
        .edit()
        .putString("fxLayers", entries.toString())
        .putString("gradeStack", pack())
        .putInt("gradeIn", from)
        .putInt("gradeOut", to)
        .apply();
    e.update();
  }

  void clip() {
    int i = e.clips.index(e.pos);
    for (Grade g : layers)
      if (g.from == e.clips.start[i] && g.to == e.clips.end(i)) {
        g.edit();
        return;
      }
    if (layers.size() >= 24) {
      e.toast("Use up to 24 adjustments.");
      return;
    }
    Grade g = new Grade(e);
    g.from = e.clips.start[i];
    g.to = e.clips.end(i);
    g.fresh = true;
    layers.add(g);
    g.edit();
  }

  static int offset(int i) {
    return i < 4 || i == 13 || i == 16 || i == 18 || i == 19 ? 100 : 0;
  }

  static String label(int i, int n) {
    return NAMES[i] + "   " + (i == 13 ? Math.round(n * 1.8f) + "°" : n + "%");
  }

  void menu() {
    e.pause();
    ArrayList<String> entries = new ArrayList<>();
    entries.add("Base video");
    entries.add("+ Adjustment at playhead");
    for (Grade g : layers)
      entries.add("FX " + (entries.size() - 1) + "    " + e.time(g.from) + " to " + e.time(g.to));
    new ToolPanel(e)
        .setTitle("Video FX")
        .setItems(
            entries.toArray(new String[0]),
            (p, i) -> {
              if (i == 0) {
                edit();
                return;
              }
              if (i == 1) {
                if (layers.size() >= 24 || e.pos >= e.out) {
                  e.toast("Use up to 24 adjustments inside the trim.");
                  return;
                }
                Grade g = new Grade(e);
                g.from = Math.max(e.in, e.pos);
                g.to = (int) Math.min(e.out, g.from + 3000L);
                g.fresh = true;
                layers.add(g);
                g.edit();
                return;
              }
              Grade g = layers.get(i - 2);
              if (e.pos < g.from || e.pos >= g.to) e.seek(g.from);
              g.edit();
            })
        .show();
  }

  boolean fresh;

  void load(SharedPreferences p) {
    layers.clear();
    try {
      JSONArray a = new JSONArray(p.getString("fxLayers", "[]"));
      for (int i = 0; i < Math.min(24, a.length()); i++) {
        JSONArray row = a.getJSONArray(i);
        Grade g = new Grade(e);
        g.from = row.getInt(0);
        g.to = row.getInt(1);
        g.unpack(row.getString(2));
        if (g.from >= 0 && g.from < g.to) layers.add(g);
      }
    } catch (JSONException ignored) {
    }
    unpack(p.getString("gradeStack", "[]"));
    from = p.getInt("gradeIn", 0);
    to = p.getInt("gradeOut", Integer.MAX_VALUE);
  }

  void edit() {
    e.pause();
    ToolPanel panel = new ToolPanel(e).setTitle("Video FX");
    LinearLayout box = panel.column();
    int[] old = v.clone();
    int begin = from, finish = to;
    SharedPreferences bank = e.getSharedPreferences("videoPresets", 0);
    LinearLayout actions = e.row();
    box.addView(actions);
    CheckBox[] checks = new CheckBox[v.length];
    SeekBar[] sliders = new SeekBar[v.length];
    Runnable refresh =
        () -> {
          for (int j = 0; j < v.length; j++)
            if (checks[j] != null) checks[j].setChecked(v[j] != 0);
            else sliders[j].setProgress(v[j] + offset(j));
          e.overlay.invalidate();
        };
    e.button(
        actions,
        "Reset",
        () -> {
          Arrays.fill(v, 0);
          refresh.run();
        });
    e.button(
        actions,
        "Save preset",
        () -> {
          bank.edit().putString("fx", pack()).apply();
          e.toast("Saved video preset");
        });
    e.button(
        actions,
        "Load",
        () -> {
          if (!bank.contains("fx")) {
            e.toast("Save a preset first.");
            return;
          }
          unpack(bank.getString("fx", "[]"));
          refresh.run();
        });
    if (this != e.grade) {
      TextView rangeLabel = panel.label(e.time(from) + " to " + e.time(to), 14, Editor.mint);
      box.addView(rangeLabel);
      LinearLayout timing = e.row();
      box.addView(timing);
      e.button(
          timing,
          "Start here",
          () -> {
            if (e.pos >= to) {
              e.toast("Choose a time before the end.");
              return;
            }
            from = e.pos;
            rangeLabel.setText(e.time(from) + " to " + e.time(to));
            e.overlay.invalidate();
          });
      e.button(
          timing,
          "End here",
          () -> {
            if (e.pos <= from) {
              e.toast("Choose a time after the start.");
              return;
            }
            to = e.pos;
            rangeLabel.setText(e.time(from) + " to " + e.time(to));
            e.overlay.invalidate();
          });
      e.button(
              timing,
              "Delete",
              () -> {
                panel.dismiss();
                e.grade.layers.remove(this);
                e.grade.persist();
              })
          .setTextColor(0xffff998b);
    } else {
      CheckBox range = new CheckBox(e);
      range.setText("Limit to current trim");
      range.setChecked(from != 0 || to != Integer.MAX_VALUE);
      box.addView(range);
      range.setOnCheckedChangeListener(
          (b, on) -> {
            from = on ? e.in : 0;
            to = on ? e.out : Integer.MAX_VALUE;
            e.overlay.invalidate();
          });
    }
    LinearLayout tabs = e.row();
    box.addView(tabs);
    LinearLayout[] pages = {panel.column(), panel.column(), panel.column()};
    String[] labels = {"Color", "Frame", "Effects"};
    for (LinearLayout page : pages) box.addView(page);
    java.util.function.IntConsumer select =
        n -> {
          if (tabs.isLaidOut()) Projects.enter(pages[n], e.d(10), 0, 175);
          for (int k = 0; k < pages.length; k++) {
            pages[k].setVisibility(n == k ? android.view.View.VISIBLE : android.view.View.GONE);
            ((TextView) tabs.getChildAt(k)).setTextColor(n == k ? Editor.mint : -1);
          }
        };
    for (int k = 0; k < pages.length; k++) {
      int index = k;
      e.option(tabs, labels[k], () -> select.accept(index));
    }
    select.accept(this == e.grade ? 0 : 1);
    for (int j = 0; j < v.length; j++) {
      int i = j, offset = offset(i);
      LinearLayout page =
          pages[i < 4 || i >= 13 && i <= 16 ? 0 : i >= 17 && i <= 21 || i == 11 || i == 12 ? 1 : 2];
      if (i == 20 || i == 21) {
        CheckBox check = new CheckBox(e);
        check.setText(NAMES[i]);
        check.setChecked(v[i] != 0);
        page.addView(check);
        checks[i] = check;
        check.setOnCheckedChangeListener(
            (b, on) -> {
              v[i] = on ? 100 : 0;
              e.overlay.invalidate();
            });
        continue;
      }
      TextView name = panel.label(label(i, v[i]), 14, -1);
      page.addView(name);
      SeekBar slider = sliders[i] = new SeekBar(e);
      slider.setMax(100 + offset);
      slider.setProgress(v[i] + offset);
      page.addView(slider, -1, e.d(44));
      slider.setOnSeekBarChangeListener(
          new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean user) {
              v[i] = n - offset;
              name.setText(label(i, v[i]));
              e.overlay.invalidate();
            }

            public void onStartTrackingTouch(SeekBar s) {}

            public void onStopTrackingTouch(SeekBar s) {}
          });
    }
    panel.cancelled =
        () -> {
          if (fresh) e.grade.layers.remove(this);
          v = old;
          from = begin;
          to = finish;
          e.update();
        };
    panel
        .setView(box)
        .setPositiveButton(
            "Apply",
            (p, i) -> {
              fresh = false;
              e.grade.persist();
            })
        .show();
  }

  Bitmap render(Bitmap src, int ms) {
    if (preview == null
        || preview.getWidth() != src.getWidth()
        || preview.getHeight() != src.getHeight())
      preview = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
    draw(new Canvas(preview), src, ms);
    return preview;
  }

  // Same affine RGB transform feeds Canvas and the GPU.
  static ColorMatrix color(int[] v) {
    double angle = v[13] * Math.PI / 100;
    float a = (float) Math.cos(angle), b = (float) Math.sin(angle) / 1.7320508f, k = (1 - a) / 3;
    ColorMatrix m =
        new ColorMatrix(
            new float[] {
              k + a, k - b, k + b, 0, 0, k + b, k + a, k - b, 0, 0, k - b, k + b, k + a, 0, 0, 0, 0,
              0, 1, 0
            });
    float s = v[14] * .01f, u = 1 - s;
    m.postConcat(
        new ColorMatrix(
            new float[] {
              u + .393f * s,
              .769f * s,
              .189f * s,
              0,
              0,
              .349f * s,
              u + .686f * s,
              .168f * s,
              0,
              0,
              .272f * s,
              .534f * s,
              u + .131f * s,
              0,
              0,
              0,
              0,
              0,
              1,
              0
            }));
    float neg = v[15] * .01f, g = 1 - 2 * neg, t = v[16] * .48f, o = 255 * neg;
    m.postConcat(
        new ColorMatrix(
            new float[] {g, 0, 0, 0, o + t, 0, g, 0, 0, o - t, 0, 0, g, 0, o + t, 0, 0, 0, 1, 0}));
    return m;
  }

  void draw(Canvas c, Bitmap image, int t) {
    int[] v = at(t);
    int w = c.getWidth(), h = c.getHeight();
    float u = Math.max(0, Math.min(1, (t - e.in) / (float) Math.max(1, e.out - e.in)));
    Paint p = new Paint(3);
    ColorMatrix grade = new ColorMatrix();
    grade.setSaturation(1 + v[2] / 100f);
    float contrast = 1 + v[1] / 110f,
        bias = 128 * (1 - contrast) + v[0] * 1.35f,
        temp = v[3] * .55f;
    grade.postConcat(
        new ColorMatrix(
            new float[] {
              contrast,
              0,
              0,
              0,
              bias + temp,
              0,
              contrast,
              0,
              0,
              bias,
              0,
              0,
              contrast,
              0,
              bias - temp,
              0,
              0,
              0,
              1,
              0
            }));
    grade.postConcat(color(v));
    p.setColorFilter(new ColorMatrixColorFilter(grade));
    c.drawColor(Color.BLACK);
    c.save();
    float crop = v[17] * .01f;
    c.translate(-v[18] * .005f * crop * w, -v[19] * .005f * crop * h);
    c.scale((1 + crop) * (v[20] > 0 ? -1 : 1), (1 + crop) * (v[21] > 0 ? -1 : 1), w * .5f, h * .5f);
    float shake = v[4] / 1800f;
    float zoom = 1 + 2 * shake + v[11] * u * .008f + v[8] * .00065f;
    c.translate((float) Math.sin(t * .053) * shake * w, (float) Math.cos(t * .074) * shake * h);
    c.scale(zoom, zoom, w * .5f, h * .5f);
    if (v[12] != 0) {
      Camera camera = new Camera();
      camera.setLocation(0, 0, -Math.max(w, h) / 36f);
      camera.rotateY((2 * u - 1) * v[12] * .38f);
      Matrix m = new Matrix();
      camera.getMatrix(m);
      m.preTranslate(-w / 2f, -h / 2f);
      m.postTranslate(w / 2f, h / 2f);
      c.concat(m);
    }
    RectF r = new RectF(0, 0, w, h);
    int split = v[5], fringe = v[6];
    for (int j = 0; j < (split + fringe == 0 ? 1 : 3); j++) {
      c.save();
      if (split + fringe > 0) {
        ColorMatrix channel = new ColorMatrix();
        channel.setScale(j == 0 ? 1 : 0, j == 1 ? 1 : 0, j == 2 ? 1 : 0, 1);
        ColorMatrix filter = new ColorMatrix(grade);
        filter.postConcat(channel);
        p.setColorFilter(new ColorMatrixColorFilter(filter));
        p.setBlendMode(j == 0 ? BlendMode.SRC_OVER : BlendMode.PLUS);
        c.translate((j - 1) * split * w * .00035f, 0);
        float factor = 1 + j * fringe * .0002f;
        c.scale(factor, factor, w / 2f, h / 2f);
      }
      if (v[8] + v[9] == 0) c.drawBitmap(image, null, r, p);
      else {
        int rows = 96;
        float[] mesh = new float[(rows + 1) * 4];
        for (int y = 0; y <= rows; y++) {
          float dx =
              w
                  * .0003f
                  * (float)
                      (v[8] * Math.sin(y * .2 + t * .008)
                          + v[9] * .28 * Math.sin(y * 972 + t / 45));
          int k = y * 4;
          mesh[k] = dx;
          mesh[k + 2] = dx + w;
          mesh[k + 1] = mesh[k + 3] = h * y / (float) rows;
        }
        c.drawBitmapMesh(image, 1, rows, mesh, 0, null, 0, p);
      }
      c.restore();
    }
    if (v[7] > 0) {
      p.setBlendMode(BlendMode.SRC_OVER);
      p.setColorFilter(new ColorMatrixColorFilter(grade));
      p.setAlpha(44);
      for (int j = 1; j <= 6; j++) {
        float x = (j % 2 == 0 ? 1 : -1) * w * j * v[7] * .000055f;
        c.drawBitmap(image, null, new RectF(x, 0, w + x, h), p);
      }
    }
    c.restore();
    if (v[22] > 0) {
      p.reset();
      p.setShader(
          new RadialGradient(
              .5f,
              .5f,
              .7071068f,
              new int[] {0, 0, Color.argb(Math.round(2.55f * v[22]), 0, 0, 0)},
              new float[] {0, .35f, 1},
              Shader.TileMode.CLAMP));
      c.save();
      c.scale(w, h);
      c.drawRect(0, 0, 1, 1, p);
      c.restore();
    }
    if (v[9] > 0) {
      p.reset();
      p.setColor(Color.argb(v[9], 0, 0, 0));
      for (int y = 0; y < h; y += Math.max(3, h / 300)) c.drawLine(0, y, w, y, p);
    }
    if (v[10] > 0) {
      p.reset();
      p.setStrokeWidth(Math.max(1, w / 500f));
      Random rng = new Random(t / 33);
      float[] points = new float[18000];
      for (int j = 0; j < points.length; j += 2) {
        points[j] = rng.nextFloat() * w;
        points[j + 1] = rng.nextFloat() * h;
      }
      p.setColor(Color.argb(v[10], 255, 255, 255));
      c.drawPoints(points, 0, 9000, p);
      p.setColor(Color.argb(v[10], 0, 0, 0));
      c.drawPoints(points, 9000, 9000, p);
    }
  }
}
