package studio.pulse;

import android.graphics.*;
import java.util.*;

class Art {
  static final Map<String, Typeface> fonts = new java.util.concurrent.ConcurrentHashMap<>();
  static final Typeface normal = Typeface.create("sans-serif-condensed", Typeface.BOLD);
  static final ColorMatrixColorFilter negative =
      new ColorMatrixColorFilter(
          new float[] {-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0});

  static boolean inverted(List<Cue> cues, int t) {
    for (Cue q : cues) if (q.invert && (q.take != null || q.start <= t && t < q.end)) return true;
    return false;
  }

  static void draw(Canvas c, List<Cue> cues, int t, Bitmap source) {
    draw(c, cues, t, source, false);
  }

  static void draw(Canvas c, List<Cue> cues, int t, Bitmap source, boolean mask) {
    int w = c.getWidth(), h = c.getHeight();
    Paint p = new Paint(3);
    p.setTextAlign(Paint.Align.CENTER);
    for (Cue q : cues) {
      String s = q.at(t);
      if (s.isEmpty()) continue;
      p.setTypeface(fonts.getOrDefault(q.font, normal));
      p.setLetterSpacing(q.spacing / 100f);
      p.setTextSize(w * q.size / 100f);
      float max = 1;
      for (String l : q.line.split("\n")) max = Math.max(max, p.measureText(l));
      p.setTextSize(p.getTextSize() * Math.min(1, w * .94f / max));
      String[] lines = s.split("\n");
      float step = p.getTextSize() * 1.04f;
      p.setColor(q.color);
      p.clearShadowLayer();
      p.setShader(null);
      p.setColorFilter(null);
      if (mask) {
        p.setColor(Color.WHITE);
      } else if (q.invert && source != null) {
        BitmapShader shader =
            new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(w / (float) source.getWidth(), h / (float) source.getHeight());
        shader.setLocalMatrix(m);
        p.setShader(shader);
        p.setColorFilter(negative);
      } else if (q.style == 2) p.setShadowLayer(step * q.glow / 100f, 0, 0, q.color);
      else p.setShadowLayer(step * .1f, 0, step * .04f, 0xdd000000);
      int samples = q.blur && (q.motion || !q.keys.isEmpty()) ? 9 : 1;
      for (int i = samples - 1; i >= 0; i--) {
        float[] pose = q.pose(t - i * 5);
        float x = w * pose[0], y = h * pose[1];
        c.save();
        c.rotate(pose[3], x, y);
        c.scale(pose[2] / 100f, pose[2] / 100f, x, y);
        if (p.getShader() != null) {
          Matrix inv = new Matrix();
          Matrix transform = new Matrix();
          transform.setRotate(pose[3], x, y);
          transform.preScale(pose[2] / 100f, pose[2] / 100f, x, y);
          transform.invert(inv);
          p.getShader().setLocalMatrix(inv);
        }
        y -= (lines.length - 1) * step / 2 + (p.ascent() + p.descent()) / 2;
        p.setAlpha(Math.round((i == 0 ? 255 : 12 + (samples - i) * 5) * pose[4] / 100));
        for (String l : lines) {
          c.drawText(l, x, y, p);
          if (i == 0 && q.style == 2) c.drawText(l, x, y, p);
          y += step;
        }
        c.restore();
      }
    }
  }
}
