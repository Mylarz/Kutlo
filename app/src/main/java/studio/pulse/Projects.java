package studio.pulse;

import static studio.pulse.Editor.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

final class Projects extends ScrollView {
  final Editor e;
  final SharedPreferences index;
  final LinearLayout list;
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  volatile int generation;

  Projects(Editor owner) {
    super(owner);
    e = owner;
    index = e.getSharedPreferences("kutlo_index", 0);
    setBackgroundColor(bg);
    setFillViewport(true);
    list = new LinearLayout(e);
    list.setOrientation(1);
    addView(list);
    setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(
              e.d(20) + i.getSystemWindowInsetLeft(),
              i.getSystemWindowInsetTop() + e.d(24),
              e.d(20) + i.getSystemWindowInsetRight(),
              i.getSystemWindowInsetBottom() + e.d(24));
          return i;
        });
    if (!index.contains("ids") && store("project").contains("uri")) {
      index.edit().putString("ids", "project").apply();
      store("project").edit().putString("name", "First edit").apply();
    }
  }

  SharedPreferences store(String id) {
    return e.getSharedPreferences(id, 0);
  }

  ArrayList<String> ids() {
    ArrayList<String> names = new ArrayList<>(Arrays.asList(index.getString("ids", "").split(",")));
    names.remove("");
    return names;
  }

  void activate(String id) {
    ArrayList<String> items = ids();
    items.remove(id);
    items.add(0, id);
    index.edit().putString("ids", String.join(",", items)).apply();
    e.prefs = store(id);
    if (!e.prefs.contains("name")) e.prefs.edit().putString("name", "Edit " + items.size()).apply();
    generation++;
    setVisibility(GONE);
    e.root.setVisibility(VISIBLE);
    e.root.requestApplyInsets();
  }

  TextView text(String s, int size, int color) {
    TextView v = new TextView(e);
    v.setText(s);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setTypeface(Typeface.create("sans-serif-medium", 0));
    return v;
  }

  void space(int h) {
    list.addView(new View(e), -1, e.d(h));
  }

  GradientDrawable card(int color) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(e.d(18));
    return g;
  }

  void showHome() {
    e.pause();
    e.root.setVisibility(INVISIBLE);
    setVisibility(VISIBLE);
    requestApplyInsets();
    int version = ++generation;
    list.removeAllViews();
    LinearLayout brand = e.row();
    list.addView(brand);
    ImageView icon = new ImageView(e);
    icon.setImageResource(getResources().getIdentifier("icon", "drawable", e.getPackageName()));
    brand.addView(icon, e.d(46), e.d(46));
    brand.addView(text("  Kutlo", 26, -1));
    e.flex(brand, new View(e));

    brand.addView(text("BETA   0.7", 12, mint));
    space(22);
    LinearLayout create = e.row();
    create.setBackground(card(mint));
    create.setPadding(e.d(20), 0, e.d(20), 0);
    create.addView(text("New project", 18, bg));
    e.flex(create, new View(e));
    create.addView(text("+", 30, bg));
    create.setOnClickListener(
        v -> {
          if (!e.busy) e.pick();
        });
    list.addView(create, -1, e.d(68));
    space(10);
    LinearLayout combine = e.row();
    combine.setBackground(card(panel));
    combine.setPadding(e.d(20), 0, e.d(20), 0);
    combine.addView(text("Join clips", 16, -1));
    e.flex(combine, new View(e));
    combine.addView(text("›", 30, mint));
    combine.setOnClickListener(
        v -> {
          if (!e.busy) e.sequence.pick();
        });
    list.addView(combine, -1, e.d(60));
    space(24);
    ArrayList<String> items = ids();
    list.addView(text("Your projects", 21, -1));
    space(15);
    if (items.isEmpty()) {
      list.addView(text("Choose a video to start your first edit.", 15, 0xffb1b5bc));
      return;
    }
    for (String id : items) {
      SharedPreferences p = store(id);
      String path = p.getString("uri", null);
      if (path == null) continue;
      LinearLayout tile = e.row();
      tile.setBackground(card(panel));
      tile.setPadding(e.d(10), e.d(10), 0, e.d(10));
      list.addView(tile, -1, e.d(96));
      ImageView thumb = new ImageView(e);
      thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
      thumb.setBackground(card(0xff121315));
      thumb.setClipToOutline(true);
      tile.addView(thumb, e.d(68), e.d(76));
      LinearLayout detail = new LinearLayout(e);
      detail.setOrientation(1);
      detail.setGravity(Gravity.CENTER_VERTICAL);
      detail.setPadding(e.d(14), 0, 0, 0);
      e.flex(tile, detail);
      TextView name = text(p.getString("name", "Untitled"), 17, -1);
      name.setSingleLine();
      name.setEllipsize(android.text.TextUtils.TruncateAt.END);
      detail.addView(name);
      detail.addView(
          text(
              e.time(p.getInt("out", 0) - p.getInt("in", 0))
                  + "    ·    "
                  + (p.contains("pip") ? "2 videos" : "1 video"),
              13,
              0xffb1b5bc));
      tile.setOnClickListener(
          v -> {
            if (!e.busy) e.open(Uri.parse(path), true, id);
          });
      e.button(tile, "•••", () -> menu(id)).setContentDescription("Project options");
      space(10);
      worker.execute(
          () -> {
            if (version != generation) return;
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
              r.setDataSource(e, Uri.parse(path));
              Bitmap b =
                  r.getScaledFrameAtTime(
                      p.getInt("in", 0) * 1000L,
                      MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                      240,
                      240);
              thumb.post(
                  () -> {
                    if (version == generation) thumb.setImageBitmap(b);
                  });
            } catch (Exception ignored) {
            }
          });
    }
  }

  void menu(String id) {
    SharedPreferences p = store(id);
    String name = p.getString("name", "Untitled");
    new AlertDialog.Builder(e)
        .setTitle(name)
        .setItems(
            new String[] {"Rename", "Duplicate"},
            (d, i) -> {
              if (i == 0) {
                EditText input = new EditText(e);
                input.setSingleLine();
                input.setText(name);
                input.selectAll();
                new AlertDialog.Builder(e)
                    .setTitle("Project name")
                    .setView(input)
                    .setPositiveButton(
                        "Save",
                        (a, b) -> {
                          String s = input.getText().toString().trim();
                          if (!s.isEmpty()) p.edit().putString("name", s).apply();
                          showHome();
                        })
                    .setNegativeButton("Cancel", null)
                    .show();
              } else {
                String key = UUID.randomUUID().toString();
                SharedPreferences.Editor copy = store(key).edit();
                for (Map.Entry<String, ?> entry : p.getAll().entrySet()) {
                  String k = entry.getKey();
                  Object value = entry.getValue();
                  if (value instanceof String) copy.putString(k, (String) value);
                  if (value instanceof Integer) copy.putInt(k, (Integer) value);
                  if (value instanceof Float) copy.putFloat(k, (Float) value);
                }
                copy.putString("name", name + " copy").apply();
                ArrayList<String> items = ids();
                items.add(0, key);
                index.edit().putString("ids", String.join(",", items)).apply();
                showHome();
              }
            })
        .show();
  }
}
