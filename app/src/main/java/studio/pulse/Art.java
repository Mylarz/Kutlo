package studio.pulse;

import android.graphics.*;
import java.util.*;

class Art {
  static final java.util.regex.Pattern WORD = java.util.regex.Pattern.compile("\\S+");
  static final Map<String, Typeface> fonts = new java.util.concurrent.ConcurrentHashMap<>();
  static final Typeface normal = Typeface.create("sans-serif-condensed", Typeface.BOLD);
  static final ColorMatrixColorFilter negative =
      new ColorMatrixColorFilter(
          new float[] {-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0});

  static boolean inverted(List<Cue> cues, int t) {
    for (Cue q : cues) if (q.invert && (q.take != null || q.start <= t && t < q.end)) return true;
    return false;
  }

  static void letters(Canvas c, String line, float x, float y, Paint p, Cue q) {
    if (q.outline > 0) {
      p.setStrokeJoin(Paint.Join.ROUND);
      p.setStrokeWidth(p.getTextSize() * q.outline / 100f);
      if (q.invert) p.setStyle(Paint.Style.FILL_AND_STROKE);
      else {
        int color = p.getColor();
        p.setColor(color & 0xff000000);
        p.setStyle(Paint.Style.STROKE);
        c.drawText(line, x, y, p);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
      }
    }
    c.drawText(line, x, y, p);
    p.setStyle(Paint.Style.FILL);
  }

  static void draw(Canvas c, List<Cue> cues, int t, Bitmap source) {
    draw(c, cues, t, source, false);
  }

  static void draw(Canvas c, List<Cue> cues, int t, Bitmap source, boolean mask) {
    int w = c.getWidth(), h = c.getHeight();
    Paint p = new Paint(3);
    p.setTextAlign(Paint.Align.CENTER);
    for (Cue q : cues) {
      String s = q.display(q.at(t));
      if (s.isEmpty()) continue;
      p.setTypeface(fonts.getOrDefault(q.font, normal));
      p.setLetterSpacing(q.spacing / 100f);
      p.setTextSize(w * q.size / 100f);
      float max = 1;
      for (String l : q.display(q.line).split("\n")) max = Math.max(max, p.measureText(l));
      p.setTextSize(p.getTextSize() * Math.min(1, w * q.fit() / max));
      String[] lines = s.split("\n");
      float step = p.getTextSize() * q.lineStep();
      float width = 0;
      if (q.align != 0) for (String line : lines) width = Math.max(width, p.measureText(line));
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
      else if (q.shadow > 0)
        p.setShadowLayer(
            p.getTextSize() * q.shadow * .01f, 0, p.getTextSize() * q.shadow * .004f, 0xdd000000);
      int samples =
          q.blur && (q.parent != null || q.motion || q.scaleIn != q.scaleOut || !q.keys.isEmpty())
              ? 9
              : 1;
      for (int i = samples - 1; i >= 0; i--) {
        float[] pose = q.pose(t - i * 5, w, h);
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
        int word = 0;
        for (String l : lines) {
          float centerX = q.align == 0 ? x : x + q.offset(width, p.measureText(l));
          if ((q.animation == 0 && q.highlights.isEmpty()) || q.take != null) {
            letters(c, l, centerX, y, p, q);
            if (i == 0 && q.style == 2 && !q.invert && q.opacity == 100 && !q.animated())
              letters(c, l, centerX, y, p, q);
          } else {
            float left = centerX - p.measureText(l) / 2;
            java.util.regex.Matcher m = WORD.matcher(l);
            int color = p.getColor(), alpha = p.getAlpha();
            while (m.find()) {
              float center = left + p.measureText(l, 0, m.start()) + p.measureText(m.group()) / 2;
              float f =
                  q.animation == 0
                      ? 0
                      : Math.max(0, Math.min(1, 1 - (t - q.wordStart(word)) / 210f));
              c.save();
              if (q.animation == 1) c.scale(1 + .36f * f, 1 + .36f * f, center, y - step * .35f);
              if (q.animation == 2) c.translate(0, step * f * .65f);
              if (q.animation == 4) c.translate(-step * f, 0);
              if (q.animation == 5) c.rotate(-35 * f, center, y - step * .35f);
              if (q.animation == 6) c.scale(1 - .8f * f, 1 - .8f * f, center, y - step * .35f);
              if (!mask && !q.invert && q.highlights.contains(word)) p.setColor(q.accent);
              p.setAlpha(Math.round(alpha * (q.animation >= 2 && q.animation <= 5 ? 1 - f : 1)));
              letters(c, m.group(), center, y, p, q);
              p.setColor(color);
              p.setAlpha(alpha);
              c.restore();
              word++;
            }
          }
          y += step;
        }
        c.restore();
      }
    }
  }
}
