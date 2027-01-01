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
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class Projects extends ScrollView {
  final Editor e;
  final SharedPreferences index;
  final LinearLayout list;
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  volatile int generation;

  // Keep the timeline decoder independent from home screen work.
  final ThreadPoolExecutor covers =
      new ThreadPoolExecutor(
          2,
          2,
          12,
          TimeUnit.SECONDS,
          new LinkedBlockingQueue<>(),
          task ->
              new Thread(
                  () -> {
                    android.os.Process.setThreadPriority(
                        android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    task.run();
                  },
                  "Kutlo cover"));
  final android.util.LruCache<String, Bitmap> memory =
      new android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        protected int sizeOf(String key, Bitmap image) {
          return image.getAllocationByteCount();
        }
      };
  final ArrayList<Cover> pending = new ArrayList<>();
  final Rect visible = new Rect();
  final Runnable scan =
      () -> {
        if (getVisibility() != VISIBLE || !isAttachedToWindow()) return;
        for (Cover cover : pending) {
          if (cover.view.getLocalVisibleRect(visible)) {
            if (cover.queued || cover.view.getDrawable() != null) continue;
            Bitmap hit = memory.get(cover.key);
            if (hit != null) {
              cover.view.setScaleType(ImageView.ScaleType.CENTER_CROP);
              cover.view.setImageBitmap(hit);
            } else {
              cover.queued = true;
              covers.execute(cover);
            }
          } else {
            if (cover.queued && covers.remove(cover)) cover.queued = false;
            if (cover.view.getDrawable() != null) {
              cover.view.animate().cancel();
              cover.view.setAlpha(1f);
              cover.view.setImageDrawable(null);
            }
          }
        }
      };

  @Override
  protected void onLayout(boolean changed, int l, int t, int r, int b) {
    super.onLayout(changed, l, t, r, b);
    if (!pending.isEmpty()) visibleCovers();
  }

  void visibleCovers() {
    removeCallbacks(scan);
    postOnAnimation(scan);
  }

  protected void onScrollChanged(int x, int y, int oldX, int oldY) {
    super.onScrollChanged(x, y, oldX, oldY);
    if (!pending.isEmpty()) visibleCovers();
  }

  void cancelCovers() {
    finishIntro();
    generation++;
    removeCallbacks(scan);
    pending.clear();
    covers.getQueue().clear();
  }

  void shutdown() {
    cancelCovers();
    worker.shutdownNow();
    covers.shutdownNow();
    memory.evictAll();
  }

  static int coverTime(int start, String ranges) {
    if (ranges.isEmpty()) return start;
    try {
      return Clips.read(Integer.MAX_VALUE, ranges, Collections.emptySortedSet()).map(start);
    } catch (IllegalArgumentException ex) {
      return start;
    }
  }

  static String coverKey(String path, int start) {
    return UUID.nameUUIDFromBytes(
            (path + "#" + start).getBytes(java.nio.charset.StandardCharsets.UTF_8))
        .toString();
  }

  static boolean transfer(
      java.util.List<String> live, java.util.List<String> deleted, String id, boolean restore) {
    java.util.List<String> from = restore ? deleted : live, to = restore ? live : deleted;
    if (!from.remove(id)) return false;
    to.remove(id);
    to.add(0, id);
    return true;
  }

  static final Object diskLock = new Object();

  static void storeCover(File file, Bitmap image) throws IOException {
    synchronized (diskLock) {
      File folder = file.getParentFile();
      if (!folder.isDirectory() && !folder.mkdirs()) return;
      File tmp = File.createTempFile("cover", ".tmp", folder);
      try {
        try (FileOutputStream stream = new FileOutputStream(tmp)) {
          if (!image.compress(Bitmap.CompressFormat.JPEG, 86, stream)) return;
        }
        if (!tmp.renameTo(file)) return;
      } finally {
        tmp.delete();
      }
      File[] files = folder.listFiles();
      if (files == null || files.length <= 120) return;
      Arrays.sort(files, Comparator.comparingLong(File::lastModified));
      for (int i = 0; i < files.length - 100; i++) files[i].delete();
    }
  }

  final class Cover implements Runnable {
    final ImageView view;
    boolean queued;
    final String path, key;
    final int start, version;

    Cover(ImageView view, String path, int start) {
      this.view = view;
      this.path = path;
      this.start = start;
      version = generation;
      key = coverKey(path, start);
      pending.add(this);
    }

    boolean stale() {
      return generation != version || Thread.currentThread().isInterrupted();
    }

    public void run() {
      if (stale()) return;
      File file = new File(new File(e.getCacheDir(), "covers16"), key + ".jpg");
      Bitmap b = memory.get(key);
      boolean fresh = false;
      if (b == null && file.isFile()) {
        b = BitmapFactory.decodeFile(file.getPath());
        if (b != null) file.setLastModified(System.currentTimeMillis());
      }
      if (b == null && !stale()) {
        try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
          r.setDataSource(e, Uri.parse(path));
          if (stale()) return;
          b =
              r.getScaledFrameAtTime(
                  start * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 384);
          fresh = b != null;
        } catch (Exception ignored) {
        }
      }
      if (stale()) return;
      Bitmap result = b;
      if (result != null) memory.put(key, result);
      e.runOnUiThread(
          () -> {
            if (generation != version || e.isDestroyed()) return;
            queued = false;
            if (!view.getLocalVisibleRect(visible)) return;
            if (result == null) {
              view.setImageDrawable(new Glyph("Video", 0xffa0a9ad, e.d(28)));
              view.setScaleType(ImageView.ScaleType.CENTER);
              return;
            }
            view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.setImageBitmap(result);
            enter(view, 0, 0, 135);
          });
      if (fresh)
        try {
          storeCover(file, result);
        } catch (IOException ignored) {
        }
    }
  }

  static boolean motion() {
    return android.animation.ValueAnimator.areAnimatorsEnabled();
  }

  static final android.view.animation.Interpolator ease =
      new android.view.animation.PathInterpolator(.2f, 0f, 0f, 1f);

  static void enter(View v, float rise, long delay, long duration) {
    if (!motion()) return;
    v.animate().cancel();
    v.setAlpha(0f);
    v.setTranslationY(rise);
    v.animate()
        .alpha(1)
        .translationY(0)
        .setStartDelay(delay)
        .setDuration(duration)
        .setInterpolator(ease)
        .start();
  }

  static void press(View v) {
    if (!motion()) return;
    android.animation.StateListAnimator states = new android.animation.StateListAnimator();
    for (boolean down : new boolean[] {true, false}) {
      float scale = down ? .966f : 1f;
      android.animation.ObjectAnimator a =
          android.animation.ObjectAnimator.ofPropertyValuesHolder(
              v,
              android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
              android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, scale));
      a.setDuration(down ? 85 : 165);
      a.setInterpolator(ease);
      states.addState(down ? new int[] {android.R.attr.state_pressed} : new int[] {}, a);
    }
    v.setStateListAnimator(states);
  }

  boolean launch = true;
  Bitmap mark;

  FrameLayout intro;
  ImageView destination;

  void finishIntro() {
    if (intro == null) return;
    e.shell.removeView(intro);
    if (destination != null) destination.setAlpha(1f);
    destination = null;
    intro = null;
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) finishIntro();
    return super.dispatchTouchEvent(event);
  }

  void animateLogo(ImageView icon, TextView title) {
    if (!launch || !motion() || mark == null) return;
    destination = icon;
    icon.setAlpha(0f);
    FrameLayout layer = new FrameLayout(e);
    intro = layer;
    layer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    View backdrop = new View(e);
    backdrop.setBackgroundColor(bg);
    layer.addView(backdrop, -1, -1);
    ImageView badge = new ImageView(e);
    badge.setImageBitmap(mark);
    GradientDrawable shape = card(bg);
    shape.setCornerRadius(e.d(40));
    badge.setBackground(shape);
    badge.setClipToOutline(true);
    int size = e.d(96);
    layer.addView(badge, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
    e.shell.addView(layer, -1, -1);
    layer.addOnLayoutChangeListener(
        new OnLayoutChangeListener() {
          public void onLayoutChange(
              View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
            layer.removeOnLayoutChangeListener(this);
            if (intro != layer) return;
            if (!icon.isAttachedToWindow() || icon.getWidth() == 0) {
              finishIntro();
              return;
            }
            int[] from = new int[2], to = new int[2];
            badge.getLocationInWindow(from);
            icon.getLocationInWindow(to);
            float dx = to[0] - from[0] + (icon.getWidth() - size) * .5f,
                dy = to[1] - from[1] + (icon.getHeight() - size) * .5f;
            float end = icon.getWidth() / (float) size;
            badge.setRotation(-10);
            badge
                .animate()
                .translationX(dx)
                .translationY(dy)
                .rotation(0)
                .scaleX(end)
                .scaleY(end)
                .setInterpolator(new android.view.animation.PathInterpolator(.55f, 0f, .15f, 1f))
                .setDuration(465)
                .withEndAction(
                    () -> {
                      if (intro == layer) finishIntro();
                    })
                .start();
            backdrop
                .animate()
                .alpha(0)
                .setStartDelay(90)
                .setDuration(260)
                .setInterpolator(ease)
                .start();
            title.setAlpha(0f);
            title.setTranslationX(-e.d(10));
            title
                .animate()
                .translationX(0)
                .alpha(1)
                .setStartDelay(255)
                .setDuration(215)
                .setInterpolator(ease)
                .start();
          }
        });
  }

  ArrayList<String> trash() {
    ArrayList<String> result =
        new ArrayList<>(Arrays.asList(index.getString("trash", "").split(",")));
    result.remove("");
    return result;
  }

  void move(String id, boolean restore) {
    ArrayList<String> live = ids(), deleted = trash();
    if (!transfer(live, deleted, id, restore)) return;
    index
        .edit()
        .putString("ids", String.join(",", live))
        .putString("trash", String.join(",", deleted))
        .apply();
    showHome();
    e.toast(restore ? "Project restored" : "Moved to Trash");
  }

  void showTrash() {
    ArrayList<String> deleted = trash();
    if (deleted.isEmpty()) {
      e.toast("Trash is empty");
      return;
    }
    String[] names = new String[deleted.size()];
    for (int i = 0; i < names.length; i++)
      names[i] = store(deleted.get(i)).getString("name", "Untitled");
    new ToolPanel(e)
        .setTitle("Trash")
        .setItems(
            names,
            (p, i) -> {
              String id = deleted.get(i);
              new ToolPanel(e)
                  .setTitle(names[i])
                  .setItems(
                      new String[] {"Restore project", "Delete permanently"},
                      (d, j) -> {
                        if (j == 0) {
                          move(id, true);
                          return;
                        }
                        confirmDelete(id, true);
                      })
                  .show();
            })
        .show();
  }

  void confirmDelete(String id, boolean forever) {
    String name = store(id).getString("name", "Untitled");
    new ToolPanel(e)
        .setTitle(forever ? "Delete permanently?" : "Delete project?")
        .setMessage(
            "“"
                + name
                + "” "
                + (forever
                    ? "will be permanently removed. This cannot be undone."
                    : "will move to Trash. Restore it from Projects at any time.")
                + " Original files and exported videos stay on your device.")
        .setItems(
            new String[] {forever ? "Delete permanently" : "Delete project", "Cancel"},
            (p, i) -> {
              if (i != 0) return;
              if (!forever) {
                move(id, false);
                return;
              }
              ArrayList<String> deleted = trash();
              if (!deleted.remove(id)) return;
              index.edit().putString("trash", String.join(",", deleted)).apply();
              SharedPreferences removed = store(id);
              if (removed == e.prefs) {
                e.ready = false;
                e.root.removeCallbacks(e.tick);
                e.tracks.clear();
                if (e.player != null) {
                  e.player.release();
                  e.player = null;
                }
                e.past.clear();
                e.future.clear();
                e.cues.clear();
                e.last = null;
                e.selected = null;
              }
              // Only app-created media is eligible. Copies and recovery snapshots may share it.
              Set<String> paths = privateSources(removed);
              String key =
                  coverKey(
                      removed.getString("uri", ""),
                      coverTime(removed.getInt("in", 0), removed.getString("clips", "")));
              memory.remove(key);
              worker.execute(
                  () -> {
                    synchronized (diskLock) {
                      new File(new File(e.getCacheDir(), "covers16"), key + ".jpg").delete();
                    }
                  });
              e.deleteSharedPreferences(id);
              ArrayList<String> keep = ids();
              keep.addAll(deleted);
              for (String other : keep) paths.removeAll(privateSources(store(other)));
              for (String path : paths) {
                Uri uri = Uri.parse(path);
                if (!"file".equals(uri.getScheme()) || uri.getPath() == null) continue;
                File f = new File(uri.getPath());
                if (e.getFilesDir().equals(f.getParentFile())
                    && f.getName().matches("[a-f0-9-]{36}(-uri|-music|-pip)?[.](mp4|audio)"))
                  f.delete();
              }
              showHome();
              e.toast("Project deleted");
            })
        .show();
  }

  Set<String> privateSources(SharedPreferences p) {
    Set<String> sources = new HashSet<>();
    for (String k : Archive.MEDIA) if (p.contains(k)) sources.add(p.getString(k, ""));
    try {
      sources.add(new org.json.JSONArray(p.getString("recovery", "[]")).optString(5, ""));
    } catch (Exception ignored) {
    }
    return sources;
  }

  Projects(Editor owner) {
    super(owner);
    e = owner;
    covers.allowCoreThreadTimeOut(true);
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
    cancelCovers();
    setVisibility(GONE);
    e.root.setVisibility(VISIBLE);
    e.root.requestApplyInsets();
    enter(e.root, e.d(8), 0, 175);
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
    cancelCovers();
    boolean opening = launch;
    list.removeAllViews();
    LinearLayout brand = e.row();
    list.addView(brand, -1, e.d(46));
    ImageView icon = new ImageView(e);
    if (mark == null) {
      BitmapFactory.Options opts = new BitmapFactory.Options();
      opts.inSampleSize = 4;
      mark =
          BitmapFactory.decodeResource(
              getResources(),
              getResources().getIdentifier("icon", "drawable", e.getPackageName()),
              opts);
    }
    icon.setImageBitmap(mark);
    icon.setBackground(card(bg));
    icon.setClipToOutline(true);
    brand.addView(icon, e.d(40), e.d(40));
    TextView wordmark = text(" Kutlo", 24, -1);
    wordmark.setLetterSpacing(-.04f);
    brand.addView(wordmark);
    animateLogo(icon, wordmark);
    launch = false;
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
    space(18);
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
      press(v);
      v.setSingleLine();
      v.setCompoundDrawablePadding(e.d(5));
      v.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, 2);
    }
    if (opening) enter(actions, e.d(9), 140, 210);
    LinearLayout utility = e.row();
    list.addView(utility, -1, e.d(52));
    TextView load = e.button(utility, "Import ZIP", e.archive::pick);
    load.setContentDescription("Import project ZIP");
    load.setTextColor(mint);
    load.setPadding(0, 0, 0, 0);
    load.setCompoundDrawables(new Glyph("Import", mint, e.d(18)), null, null, null);
    load.setCompoundDrawablePadding(e.d(6));
    e.flex(utility, new View(e));
    int count = trash().size();
    TextView trash = e.button(utility, count == 0 ? "Trash" : "Trash · " + count, this::showTrash);
    trash.setTextColor(0xffc7cbd0);
    trash.setPadding(0, 0, 0, 0);
    trash.setCompoundDrawables(new Glyph("Delete", 0xffc7cbd0, e.d(18)), null, null, null);
    trash.setCompoundDrawablePadding(e.d(5));
    for (TextView v : new TextView[] {load, trash}) {
      v.setTextSize(13);
      v.setSingleLine();
      press(v);
    }
    space(4);
    ArrayList<String> items = ids();
    LinearLayout header = e.row();
    list.addView(header, -1, e.d(48));
    TextView heading = text("Projects", 22, -1);
    header.addView(heading);
    TextView counter = text("  " + items.size(), 15, 0xffa4acb5);
    header.addView(counter);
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
    press(mode);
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
      press(empty);
      enter(empty, e.d(8), opening ? 115 : 0, 230);
      return;
    }
    int width = getResources().getConfiguration().screenWidthDp;
    float fontScale = getResources().getConfiguration().fontScale;
    int columns =
        grid ? Math.max(1, Math.min(3, (int) ((width - 24) / (164 * Math.max(1f, fontScale))))) : 1;
    int height = grid ? Math.min(212, (width - 40) * 4 / (columns * 5)) : 86;
    LinearLayout line = null;
    int col = 0;
    int order = 0;
    for (String id : items) {
      SharedPreferences p = store(id);
      String path = p.getString("uri", null);

      if (col == 0) {
        line = e.row();
        list.addView(line, -1, e.d(height + (grid ? Math.max(64, (int) (54 * fontScale)) : 14)));
        space(grid ? 14 : 8);
      }
      LinearLayout tile = new LinearLayout(e);
      tile.setOrientation(grid ? 1 : 0);
      tile.setGravity(Gravity.CENTER_VERTICAL);
      press(tile);
      tile.setOnLongClickListener(
          v -> {
            if (!e.busy) menu(id);
            return true;
          });
      if (opening && order < 6) enter(tile, e.d(10), 155 + order * 25, 230);
      order++;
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
            if (e.busy) return;
            if (path == null) {
              menu(id);
              return;
            }
            e.open(Uri.parse(path), true, id);
          });
      int start = coverTime(p.getInt("in", 0), p.getString("clips", ""));
      if (path != null) new Cover(thumb, path, start);
    }
    visibleCovers();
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
              "Rename",
              "Duplicate",
              "Save project ZIP",
              "Recover previous edit as copy",
              "Delete project"
            },
            (d, i) -> {
              if (i == 4) {
                confirmDelete(id, false);
                return;
              }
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
