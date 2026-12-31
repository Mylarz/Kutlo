package studio.pulse;

import android.graphics.*;
import java.util.*;

class Art {
  static final Paint p = new Paint(3);

  static {
    p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    p.setTextAlign(Paint.Align.CENTER);
  }

  static synchronized void draw(Canvas c, List<Cue> cues, int t) {
    int w = c.getWidth(), h = c.getHeight();
    for (Cue q : cues) {
      String s = q.at(t);
      if (s.isEmpty()) continue;
      float u = q.progress(t), x = w * (q.x + (q.x2 - q.x) * u), y = h * (q.y + (q.y2 - q.y) * u);
      p.setTextSize(w * q.size / 100f);
      float max = 1;
      for (String l : q.line.split("\n")) max = Math.max(max, p.measureText(l));
      p.setTextSize(p.getTextSize() * Math.min(1, w * .94f / max));
      String[] lines = s.split("\n");
      float step = p.getTextSize() * 1.04f;
      y -= (lines.length - 1) * step / 2 + (p.ascent() + p.descent()) / 2;
      p.setColor(q.color);
      p.setShadowLayer(step * .1f, 0, step * .04f, 0xdd000000);
      for (String l : lines) {
        if (q.style == 2) {
          p.setShadowLayer(step * .23f, 0, 0, q.color);
          c.drawText(l, x, y, p);
        }
        c.drawText(l, x, y, p);
        y += step;
      }
    }
  }
}
