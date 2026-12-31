package studio.pulse;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class Looks {
  int speed, mask, transition, grade, key, fadeMs = 350;

  boolean special() {
    return tr.video.uri != null && (key != 0 || mask >= 3 || transition >= 3);
  }

  Bitmap keyed(Bitmap src) {
    int w = src.getWidth(), h = src.getHeight();
    int[] row = new int[w];
    Bitmap dst = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    for (int y = 0; y < h; y++) {
      src.getPixels(row, 0, w, 0, y, w, 1);
      for (int x = 0; x < w; x++) {
        int val = row[x], g = Color.green(val), b = Color.blue(val);
        int diff = (key == 1 ? g : b) - Math.max(Color.red(val), key == 1 ? b : g);
        int alpha = Math.max(0, Math.min(255, (65 - diff) * 6));
        row[x] = (val & 0xffffff) | (alpha << 24);
      }
      dst.setPixels(row, 0, w, 0, y, w, 1);
    }
    return dst;
  }

  final Tracks tr;
  final Paint paint = new Paint(3);

  Looks(Tracks tracks) {
    tr = tracks;
    tr.pip.setOutlineProvider(
        new ViewOutlineProvider() {
          public void getOutline(View v, Outline outline) {
            outline.setRoundRect(
                0, 0, v.getWidth(), v.getHeight(), radius(v.getWidth(), v.getHeight()));
          }
        });
  }

  float radius(int w, int h) {
    return Math.min(w, h) * (mask == 1 ? .14f : mask == 2 ? .5f : 0);
  }

  void save(SharedPreferences.Editor p) {
    p.putInt("keyColor", key)
        .putInt("transitionMs", fadeMs)
        .putInt("ramp", speed)
        .putInt("mask", mask)
        .putInt("transition", transition)
        .putInt("grade", grade);
  }

  void load(SharedPreferences p) {
    key = p == null ? 0 : p.getInt("keyColor", 0);
    fadeMs = p == null ? 350 : p.getInt("transitionMs", 350);
    speed = p == null ? 0 : p.getInt("ramp", 0);
    mask = p == null ? 0 : p.getInt("mask", 0);
    transition = p == null ? 0 : p.getInt("transition", 0);
    grade = p == null ? 0 : p.getInt("grade", 0);
    apply();
  }

  void apply() {
    ColorMatrix matrix = new ColorMatrix();
    if (grade == 1) matrix.setSaturation(0);
    if (grade == 2) matrix.setScale(1.13f, 1f, .81f, 1f);
    if (grade == 3) matrix.setScale(.83f, .99f, 1.15f, 1f);
    if (grade == 4) matrix.setSaturation(1.55f);
    paint.setColorFilter(grade == 0 ? null : new ColorMatrixColorFilter(matrix));
    tr.pip.setLayerPaint(paint);
    tr.pip.setClipToOutline(mask != 0);
    tr.pip.invalidateOutline();
  }

  float amount(int t) {
    return TrackTime.fade(
        t - tr.video.start,
        Math.min(tr.video.length, tr.e.out - tr.video.start),
        Math.max(0, tr.e.in - tr.video.start),
        fadeMs);
  }

  void preview(int t, boolean active) {
    float f = amount(t);
    tr.pip.setAlpha(!active ? 0 : transition == 1 ? f : 1);
    tr.pip.setClipBounds(
        transition == 2
            ? new Rect(0, 0, Math.round(tr.pip.getWidth() * f), tr.pip.getHeight())
            : null);
  }

  void draw(Canvas c, Bitmap image, Rect box, int t) {
    c.save();
    float f = amount(t);
    int w = box.width(), h = box.height();
    if (mask != 0) {
      float r = radius(w, h);
      Path shape = new Path();
      if (mask == 3) shape.addOval(new RectF(box), Path.Direction.CW);
      else if (mask == 4) {
        shape.moveTo(box.centerX(), box.top);
        shape.lineTo(box.right, box.centerY());
        shape.lineTo(box.centerX(), box.bottom);
        shape.lineTo(box.left, box.centerY());
        shape.close();
      } else shape.addRoundRect(new RectF(box), r, r, Path.Direction.CW);
      c.clipPath(shape);
    }
    if (transition == 2) c.clipRect(box.left, box.top, box.left + Math.round(w * f), box.bottom);
    Paint output = new Paint(paint);
    if (transition == 1) output.setAlpha(Math.round(255 * f));
    if (transition == 3) c.scale(f, f, box.centerX(), box.centerY());
    if (transition == 4) c.translate((f - 1) * w, 0);
    Bitmap picture = key == 0 ? image : keyed(image);
    c.drawBitmap(picture, null, box, output);
    if (key != 0) picture.recycle();
    c.restore();
  }

  void edit() {
    Editor e = tr.e;
    LinearLayout box = new LinearLayout(e);
    box.setOrientation(1);
    box.setPadding(e.d(16), 0, e.d(16), 0);
    String[][] options = {
      {
        "Speed · Normal", "Ramp · 0.5× to 1.5×", "Ramp · 1.5× to 0.5×", "Slow center", "Fast center"
      },
      {"Mask · Rectangle", "Mask · Rounded", "Mask · Capsule", "Oval", "Diamond"},
      {"Transition · Cut", "Transition · Fade", "Transition · Wipe", "Zoom", "Slide"},
      {"Color · Original", "Black and white", "Amber", "Cool blue", "Vivid"},
      {"Key off", "Green screen", "Blue screen"},
      {"150 ms", "350 ms", "700 ms", "1.2 s"}
    };
    int[] selected = {
      speed,
      mask,
      transition,
      grade,
      key,
      fadeMs == 150 ? 0 : fadeMs == 350 ? 1 : fadeMs == 700 ? 2 : 3
    };
    for (int j = 0; j < options.length; j++)
      box.addView(ToolPanel.choices(e, options[j], selected, j), -1, e.d(52));
    new ToolPanel(e)
        .setTitle("Overlay effects")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              speed = selected[0];
              mask = selected[1];
              transition = selected[2];
              grade = selected[3];
              key = selected[4];
              fadeMs = new int[] {150, 350, 700, 1200}[selected[5]];
              apply();
              e.saveMedia();
              e.seek(Math.min(e.duration - 1, tr.video.start + Math.min(400, tr.video.length / 2)));
            })
        .setNegativeButton("Cancel", null)
        .show();
  }
}
