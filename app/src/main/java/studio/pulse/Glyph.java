package studio.pulse;

import android.graphics.*;
import android.graphics.drawable.Drawable;

// Shared 24 dp coordinate system for the editor controls.
final class Glyph extends Drawable {
  final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path;
  final String name;

  Glyph(String n, int color, int size) {
    name = n;
    String s;
    switch (n) {
      case "Studio":
        s = "M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z";
        break;
      case "Cut":
        s = "M12 2V22M8 6H3V18H8M16 6H21V18H16";
        break;
      case "Delete":
        s = "M3 6H21M9 6V3H15V6M6 6L7 21H17L18 6M10 10V17M14 10V17";
        break;
      case "Copy":
        s = "M8 8H21V21H8ZM15 5V3H3V15H5";
        break;
      case "Left":
        s = "M3 12H21M10 5L3 12L10 19";
        break;
      case "Right":
        s = "M3 12H21M14 5L21 12L14 19";
        break;
      case "Merge":
        s = "M2 12H9M5 8L9 12L5 16M22 12H15M19 8L15 12L19 16M12 4V20";
        break;
      case "Join":
        s = "M2 5H10V19H2ZM14 5H22V19H14Z";
        break;
      case "Video":
        s = "M3 5H21V19H3ZM10 9L15 12L10 15Z";
        break;
      case "Expand":
        s = "M3 9V4H9M15 4H21V9M21 15V20H15M9 20H3V15";
        break;
      case "Collapse":
        s = "M9 4V9H3M21 9H15V4M15 20V15H21M3 15H9V20";
        break;
      case "Grid":
        s = "M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z";
        break;
      case "List":
        s = "M4 5H20M4 12H20M4 19H20";
        break;
      case "Done":
        s = "M4 12L10 18L21 6";
        break;
      case "Close":
        s = "M6 6L18 18M6 18L18 6";
        break;
      case "Raise":
        s = "M6 14L12 8L18 14";
        break;
      case "Lower":
        s = "M6 10L12 16L18 10";
        break;
      case "Forward":
        s = "M9 5L16 12L9 19";
        break;
      case "Back":
        s = "M15 5 L8 12 L15 19";
        break;
      case "Undo":
      case "Redo":
        s = "M8 5L3 10L8 15M4 10H14Q21 10 21 17V19";
        break;
      case "Previous":
      case "Next":
        s = "M5 5V19M19 5L9 12L19 19Z";
        break;
      case "Play":
        s = "M6 3.5L20 12L6 20.5Z";
        break;
      case "Pause":
        s = "M5 4H10V20H5ZM14 4H19V20H14Z";
        break;
      case "Shift":
        s = "M2 12H22M7 7L2 12L7 17M17 7L22 12L17 17";
        break;
      case "Ungroup":
        s = "M9 3H3V9M15 3H21V9M9 21H3V15M15 21H21V15";
        break;
      case "Curve":
        s = "M3 21C16 21 8 3 21 3";
        break;
      case "Clip FX":
      case "FX":
        s = "M4 5H20M4 12H20M4 19H20M8 3V7M16 10V14M10 17V21";
        break;
      case "Beat cut":
      case "BPM":
        s = "M2 12H6L9 4L14 20L17 12H22";
        break;
      case "Beat":
        s = "M2 12H7L10 4L14 20L17 12H22";
        break;
      case "Lyrics":
        s =
            "M4 5H20M4 10H15M4 15H11M4 20H9M19 11V18M19 11L22 12M19 18Q19 22 15 21Q12 19 15 17Q18"
                + " 16 19 18";
        break;
      case "Text":
        s = "M4 8V5H20V8M12 5V20M8 20H16";
        break;
      case "Audio":
        s = "M3 10V14M7.5 6V18M12 3V21M16.5 8V16M21 10V14";
        break;
      case "Overlay":
        s = "M7 16H3V4H17V7M8 9H21V20H8Z";
        break;
      case "Trim L":
      case "Trim R":
      case "Trim":
        s = "M7 3V21M17 3V21M4 6H20M4 18H20";
        break;
      case "Edit":
        s = "M4 16L16 4Q17.5 2.5 19 4L20 5Q21.5 6.5 20 8L8 20L3 21ZM14 6L18 10";
        break;
      case "Timing":
      case "Tap sync":
        s = "M3 7V17M7.5 3V21M12 8V16M16.5 6V18M21 10V14";
        break;
      case "Key":
        s = "M12 2L22 12L12 22L2 12ZM9 12H15M12 9V15";
        break;
      case "Effects":
        s = "M10 4Q11 12 18 13Q11 14 10 22Q9 14 2 13Q9 12 10 4ZM19 2V8M16 5H22";
        break;
      case "Layers":
        s = "M2 8L12 3L22 8L12 13ZM3 13L12 17L21 13M3 17L12 21L21 17";
        break;
      case "Import":
        s = "M12 2V15M7 10L12 15L17 10M4 15V21H20V15";
        break;
      case "Add":
        s = "M5 12H19M12 5V19";
        break;
      default:
        s = "M4 12H4.4M12 12H12.4M20 12H20.4";
    }
    path = cache.computeIfAbsent(s, Glyph::read);
    ink.setColor(color);
    ink.setStrokeWidth(n.equals("More") ? 3.5f : 1.9f);
    ink.setStrokeCap(Paint.Cap.ROUND);
    ink.setStrokeJoin(Paint.Join.ROUND);
    ink.setStyle(n.equals("Play") || n.equals("Pause") ? Paint.Style.FILL : Paint.Style.STROKE);
    setBounds(0, 0, size, size);
  }

  static final java.util.Map<String, Path> cache = new java.util.HashMap<>();

  static Path read(String spec) {
    Path p = new Path();
    float x = 0, y = 0;
    try (java.util.Scanner sc =
        new java.util.Scanner(spec.replaceAll("([A-Z])", " $1 ")).useLocale(java.util.Locale.US)) {
      while (sc.hasNext()) {
        String cmd = sc.next();
        switch (cmd) {
          case "M":
            p.moveTo(x = sc.nextFloat(), y = sc.nextFloat());
            break;
          case "L":
            p.lineTo(x = sc.nextFloat(), y = sc.nextFloat());
            break;
          case "H":
            p.lineTo(x = sc.nextFloat(), y);
            break;
          case "V":
            p.lineTo(x, y = sc.nextFloat());
            break;
          case "C":
            p.cubicTo(
                sc.nextFloat(),
                sc.nextFloat(),
                sc.nextFloat(),
                sc.nextFloat(),
                x = sc.nextFloat(),
                y = sc.nextFloat());
            break;
          case "Q":
            p.quadTo(sc.nextFloat(), sc.nextFloat(), x = sc.nextFloat(), y = sc.nextFloat());
            break;
          case "Z":
            p.close();
            break;
        }
      }
    }
    return p;
  }

  public void draw(Canvas c) {
    Rect r = getBounds();
    c.save();
    c.translate(r.left, r.top);
    c.scale(r.width() / 24f, r.height() / 24f);
    if (name.equals("Redo") || name.equals("Next")) c.scale(-1, 1, 12, 12);
    c.drawPath(path, ink);
    c.restore();
  }

  public void setAlpha(int a) {
    ink.setAlpha(a);
    invalidateSelf();
  }

  public void setColorFilter(ColorFilter f) {
    ink.setColorFilter(f);
    invalidateSelf();
  }

  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }
}
