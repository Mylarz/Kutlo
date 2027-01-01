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
    list.addView(brand, -1, e.d(46));
    ImageView icon = new ImageView(e);
    icon.setImageResource(getResources().getIdentifier("icon", "drawable", e.getPackageName()));
    icon.setBackground(card(bg));
    icon.setClipToOutline(true);
    brand.addView(icon, e.d(40), e.d(40));
    TextView wordmark = text(" Kutlo", 24, -1);
    wordmark.setLetterSpacing(-.04f);
    brand.addView(wordmark);
    e.flex(brand, new View(e));
    String appVersion = "";
    try {
      appVersion =
          getContext()
              .getPackageManager()
              .getPackageInfo(getContext().getPackageName(), 0)
              .versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
    }
    TextView beta = text("BETA  " + appVersion, 11, 0xffb1b5bc);
    beta.setLetterSpacing(.08f);
    brand.addView(beta);
    space(22);
    LinearLayout actions = e.row();
    list.addView(actions, -1, e.d(62));
    TextView create = e.button(actions, "New project", e::pick);
    create.setBackground(card(mint));
    create.setTextColor(bg);
    create.setTextSize(16);
    create.setCompoundDrawables(new Glyph("Add", bg, e.d(22)), null, null, null);
    create.setPadding(e.d(14), 0, e.d(14), 0);
    create.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1.3f));
    actions.addView(new View(e), e.d(10), 1);
    TextView combine = e.button(actions, "Join clips", e.sequence::pick);
    combine.setBackground(card(panel));
    combine.setCompoundDrawables(new Glyph("Join", -1, e.d(20)), null, null, null);
    combine.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
    for (TextView v : new TextView[] {combine, create}) {
      v.setSingleLine();
      v.setCompoundDrawablePadding(e.d(5));
      v.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, 2);
    }
    TextView load = e.button(list, "Import project ZIP", e.archive::pick);
    load.setTextColor(mint);
    space(10);
    ArrayList<String> items = ids();
    LinearLayout header = e.row();
    list.addView(header, -1, e.d(48));
    TextView heading = text("Projects", 22, -1);
    header.addView(heading);
    e.flex(header, new View(e));
    boolean grid = index.getBoolean("grid", true);
    TextView mode =
        e.button(
            header,
            "",
            () -> {
              index.edit().putBoolean("grid", !grid).apply();
              showHome();
            });
    e.icon(mode, grid ? "List" : "Grid", 0xffc7cbd0);
    mode.setContentDescription(grid ? "List view" : "Grid view");
    space(8);
    if (items.isEmpty()) {
      LinearLayout empty = new LinearLayout(e);
      empty.setOrientation(1);
      empty.setGravity(17);
      empty.setBackground(card(0xff191b1d));
      empty.setOnClickListener(
          v -> {
            if (!e.busy) e.pick();
          });
      TextView start = text("Choose your first video", 16, -1);
      start.setCompoundDrawables(null, new Glyph("Video", mint, e.d(32)), null, null);
      start.setCompoundDrawablePadding(e.d(14));
      start.setGravity(17);
      empty.addView(start);
      list.addView(empty, -1, e.d(172));
      return;
    }
    int width = getResources().getConfiguration().screenWidthDp;
    float fontScale = getResources().getConfiguration().fontScale;
    int columns =
        grid ? Math.max(1, Math.min(3, (int) ((width - 24) / (164 * Math.max(1f, fontScale))))) : 1;
    int height = grid ? Math.min(220, (width - 40) / columns) : 86;
    LinearLayout line = null;
    int col = 0;
    for (String id : items) {
      SharedPreferences p = store(id);
      String path = p.getString("uri", null);
      if (path == null) continue;
      if (col == 0) {
        line = e.row();
        list.addView(line, -1, e.d(height + (grid ? Math.max(64, (int) (54 * fontScale)) : 14)));
        space(grid ? 14 : 8);
      }
      LinearLayout tile = new LinearLayout(e);
      tile.setOrientation(grid ? 1 : 0);
      tile.setGravity(Gravity.CENTER_VERTICAL);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
      lp.setMargins(col == 0 ? 0 : e.d(6), 0, col == columns - 1 ? 0 : e.d(6), 0);
      line.addView(tile, lp);
      col = (col + 1) % columns;
      FrameLayout cover = new FrameLayout(e);
      cover.setBackground(card(panel));
      cover.setClipToOutline(true);
      tile.addView(cover, grid ? -1 : e.d(90), e.d(height));
      ImageView thumb = new ImageView(e);
      thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
      cover.addView(thumb);
      int seconds = Math.max(0, p.getInt("out", 0) - p.getInt("in", 0)) / 1000;
      TextView length =
          text(String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60), 11, -1);
      length.setBackground(card(0xc0101012));
      length.setPadding(e.d(7), e.d(3), e.d(7), e.d(3));
      FrameLayout.LayoutParams tag =
          new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
      tag.setMargins(0, 0, e.d(8), e.d(8));
      cover.addView(length, tag);
      LinearLayout detail = e.row();
      if (grid) tile.addView(detail, -1, new LinearLayout.LayoutParams(-1, 0, 1));
      else {
        detail.setPadding(e.d(12), 0, 0, 0);
        e.flex(tile, detail);
      }
      TextView name = text(p.getString("name", "Untitled"), 15, -1);
      name.setGravity(Gravity.CENTER_VERTICAL);
      name.setMaxLines(2);
      name.setEllipsize(android.text.TextUtils.TruncateAt.END);
      e.flex(detail, name);
      TextView menu = e.button(detail, "", () -> menu(id));
      e.icon(menu, "More", 0xffc3c6cd);
      menu.setContentDescription("Options for " + name.getText());
      tile.setOnClickListener(
          v -> {
            if (!e.busy) e.open(Uri.parse(path), true, id);
          });
      worker.execute(
          () -> {
            if (version != generation) return;
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
              r.setDataSource(e, Uri.parse(path));
              int start = p.getInt("in", 0);
              String cuts = p.getString("clips", "");
              if (!cuts.isEmpty())
                start =
                    Clips.read(Integer.MAX_VALUE, cuts, Collections.emptySortedSet()).map(start);
              Bitmap b =
                  r.getScaledFrameAtTime(
                      start * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, 480, 480);
              e.runOnUiThread(
                  () -> {
                    if (version == generation) thumb.setImageBitmap(b);
                  });
            } catch (Exception ignored) {
            }
          });
    }
    while (col > 0 && col < columns) {
      line.addView(new View(e), new LinearLayout.LayoutParams(0, -1, 1));
      col++;
    }
  }

  void menu(String id) {
    SharedPreferences p = store(id);
    String name = p.getString("name", "Untitled");
    new ToolPanel(e)
        .setTitle(name)
        .setItems(
            new String[] {
              "Rename", "Duplicate", "Save project ZIP", "Recover previous edit as copy"
            },
            (d, i) -> {
              if (i == 2) {
                e.archive.saveProject(id);
                return;
              }
              if (i == 3 && !p.contains("recovery")) {
                e.toast("No earlier edit saved.");
                return;
              }
              if (i == 0) {
                EditText input = new EditText(e);
                input.setSingleLine();
                input.setText(name);
                input.selectAll();
                new ToolPanel(e)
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
                if (i == 3)
                  try {
                    org.json.JSONArray state = new org.json.JSONArray(p.getString("recovery", ""));
                    copy.putInt("in", state.getInt(0))
                        .putInt("out", state.getInt(1))
                        .putString("layers", state.getString(2))
                        .putString("beats", state.getString(3))
                        .putString("clips", state.optString(4, ""));
                    if (state.length() > 5)
                      copy.putString(
                              "music", state.getString(5).isEmpty() ? null : state.getString(5))
                          .putInt("musicStart", state.getInt(6))
                          .putString("audioCuts", state.getString(7))
                          .putInt("baseGain", state.getInt(8))
                          .putInt("songGain", state.getInt(9));
                    copy.remove("recovery");
                  } catch (Exception ex) {
                    e.toast("Recovery unavailable.");
                    return;
                  }
                copy.putString("name", name + (i == 3 ? " recovered" : " copy")).apply();
                ArrayList<String> items = ids();
                items.add(0, key);
                index.edit().putString("ids", String.join(",", items)).apply();
                showHome();
              }
            })
        .show();
  }
}
