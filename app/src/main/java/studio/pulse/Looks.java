package studio.pulse;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class Looks {
  int speed, mask, transition, grade;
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
    p.putInt("ramp", speed)
        .putInt("mask", mask)
        .putInt("transition", transition)
        .putInt("grade", grade);
  }

  void load(SharedPreferences p) {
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
        Math.max(0, tr.e.in - tr.video.start));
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
      shape.addRoundRect(new RectF(box), r, r, Path.Direction.CW);
      c.clipPath(shape);
    }
    if (transition == 2) c.clipRect(box.left, box.top, box.left + Math.round(w * f), box.bottom);
    Paint output = new Paint(paint);
    if (transition == 1) output.setAlpha(Math.round(255 * f));
    c.drawBitmap(image, null, box, output);
    c.restore();
  }

  void edit() {
    Editor e = tr.e;
    LinearLayout box = new LinearLayout(e);
    box.setOrientation(1);
    box.setPadding(e.d(16), 0, e.d(16), 0);
    String[][] options = {
      {"Speed · Normal", "Ramp · 0.5× to 1.5×", "Ramp · 1.5× to 0.5×"},
      {"Mask · Rectangle", "Mask · Rounded", "Mask · Capsule"},
      {"Transition · Cut", "Transition · Fade", "Transition · Wipe"},
      {"Color · Original", "Black and white", "Amber", "Cool blue", "Vivid"}
    };
    int[] selected = {speed, mask, transition, grade};
    Spinner[] menus = new Spinner[4];
    for (int i = 0; i < 4; i++) {
      Spinner v = menus[i] = new Spinner(e);
      v.setAdapter(
          new ArrayAdapter<String>(e, android.R.layout.simple_spinner_dropdown_item, options[i]));
      v.setSelection(selected[i]);
      box.addView(v, -1, e.d(55));
    }
    new AlertDialog.Builder(e)
        .setTitle("Overlay effects")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              speed = menus[0].getSelectedItemPosition();
              mask = menus[1].getSelectedItemPosition();
              transition = menus[2].getSelectedItemPosition();
              grade = menus[3].getSelectedItemPosition();
              apply();
              e.saveMedia();
              e.seek(Math.min(e.duration - 1, tr.video.start + Math.min(400, tr.video.length / 2)));
            })
        .setNegativeButton("Cancel", null)
        .show();
  }
}
