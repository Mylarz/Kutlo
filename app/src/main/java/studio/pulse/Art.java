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
    for (Cue q : cues) if (q.invert && q.start <= t && t < q.end) return true;
    return false;
  }

  static void draw(Canvas c, List<Cue> cues, int t, Bitmap source) {
    int w = c.getWidth(), h = c.getHeight();
    Paint p = new Paint(3);
    p.setTextAlign(Paint.Align.CENTER);
    for (Cue q : cues) {
      String s = q.at(t);
      if (s.isEmpty()) continue;
      p.setTypeface(fonts.getOrDefault(q.font, normal));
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
      if (q.invert && source != null) {
        BitmapShader shader =
            new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(w / (float) source.getWidth(), h / (float) source.getHeight());
        shader.setLocalMatrix(m);
        p.setShader(shader);
        p.setColorFilter(negative);
      } else if (q.style == 2) p.setShadowLayer(step * .23f, 0, 0, q.color);
      else p.setShadowLayer(step * .1f, 0, step * .04f, 0xdd000000);
      int samples = q.blur && q.motion ? 9 : 1;
      for (int i = samples - 1; i >= 0; i--) {
        float u = q.progress(t - i * 5),
            x = w * (q.x + (q.x2 - q.x) * u),
            y = h * (q.y + (q.y2 - q.y) * u);
        y -= (lines.length - 1) * step / 2 + (p.ascent() + p.descent()) / 2;
        p.setAlpha(i == 0 ? 255 : 12 + (samples - i) * 5);
        for (String l : lines) {
          c.drawText(l, x, y, p);
          if (i == 0 && q.style == 2) c.drawText(l, x, y, p);
          y += step;
        }
      }
    }
  }
}
