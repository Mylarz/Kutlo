package studio.pulse;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

// Only known logical entries are copied. Never follow paths or content URIs from an archive.
final class Archive {
  final Editor e;

  Archive(Editor editor) {
    e = editor;
  }

  static final String[] MEDIA = {"uri", "music", "pip"};
  static final String[] VALUES = {
    "in",
    "out",
    "musicStart",
    "pipStart",
    "ramp",
    "mask",
    "transition",
    "grade",
    "keyColor",
    "transitionMs",
    "corner",
    "baseGain",
    "songGain",
    "gradeIn",
    "gradeOut"
  };

  void saveProject(String id) {
    new ToolPanel(e)
        .setTitle("Portable project")
        .setMessage(
            "Includes the full original videos and audio, even outside the trim, plus captions,"
                + " effects and timing. Custom font files stay on this device.")
        .setPositiveButton(
            "Save ZIP",
            (p, i) -> {
              e.projects.index.edit().putString("archiveId", id).apply();
              e.startActivityForResult(
                  new Intent(Intent.ACTION_CREATE_DOCUMENT)
                      .setType("application/zip")
                      .addCategory(Intent.CATEGORY_OPENABLE)
                      .putExtra(Intent.EXTRA_TITLE, "Kutlo-project.zip"),
                  20);
            })
        .show();
  }

  void pick() {
    e.startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE),
        21);
  }

  void result(Uri uri, boolean save) {
    e.busy = true;
    ToolPanel panel =
        new ToolPanel(e)
            .setTitle(save ? "Packing project" : "Reading project")
            .setCancelable(false)
            .setMessage("Keep Kutlo open while copying media.")
            .show();
    new Thread(
            () -> {
              String error = null;
              try {
                if (save) write(uri);
                else read(uri);
              } catch (Exception ex) {
                error =
                    save
                        ? "Unable to write the archive. Check storage and source access."
                        : "Invalid or incomplete Kutlo ZIP, or insufficient storage.";
              }
              String failure = error;
              e.runOnUiThread(
                  () -> {
                    if (e.isDestroyed()) return;
                    panel.dismiss();
                    e.busy = false;
                    e.projects.showHome();
                    e.toast(
                        failure != null
                            ? failure
                            : save ? "Project ZIP saved" : "Imported a new project");
                  });
            },
            "Kutlo archive")
        .start();
  }

  static void copy(InputStream in, OutputStream out, long limit) throws IOException {
    byte[] b = new byte[65536];
    int n;
    while ((n = in.read(b)) != -1) {
      if ((limit -= n) < 0) throw new IOException();
      out.write(b, 0, n);
    }
  }

  static JSONArray layers(String raw) throws Exception {
    JSONArray arr = new JSONArray(raw);
    if (arr.length() > 5000) throw new IOException();
    for (int j = 0; j < arr.length(); j++) {
      JSONArray z = arr.getJSONArray(j);
      if (z.length() < 20
          || z.getString(0).length() > 10000
          || z.getInt(1) < 0
          || z.getInt(2) <= z.getInt(1)
          || z.getInt(5) < 1
          || z.getInt(5) > 200) throw new IOException();
      if (!"Anton".equals(z.optString(16))) z.put(16, "");
      for (int k : new int[] {6, 7, 8, 9, 14, 15})
        if (Math.abs(z.getDouble(k)) > 10) throw new IOException();
      for (int k : new int[] {3, 18, 19, 20})
        if (Math.abs((long) z.optInt(k)) > 200) throw new IOException();
      JSONArray keys = z.getJSONArray(17);
      for (int i = 0; i < keys.length(); i++) {
        JSONArray row = keys.getJSONArray(i);
        for (int k = 1; k <= 5; k++)
          if (Math.abs(row.getDouble(k)) > 10000) throw new IOException();
      }
    }
    return arr;
  }

  void write(Uri dest) throws Exception {
    SharedPreferences p = e.projects.store(e.projects.index.getString("archiveId", ""));
    JSONObject doc = new JSONObject();
    doc.put("kutlo", 1);
    boolean detached =
        p.contains("music") && p.getString("uri", "").equals(p.getString("music", null));
    if (detached) doc.put("useVideoSound", true);
    for (String key : VALUES) if (p.contains(key)) doc.put(key, p.getInt(key, 0));
    doc.put("width", p.getFloat("width", .42f));
    doc.put("preset", layers(p.getString("preset", "[]")));
    doc.put("layers", layers(p.getString("layers", "[]")));
    for (String k :
        new String[] {
          "name", "bpm", "beats", "cuts", "clips", "audioCuts", "gradeStack", "fxLayers"
        }) if (p.contains(k)) doc.put(k, p.getString(k, ""));
    try (ZipOutputStream zip =
        new ZipOutputStream(
            new BufferedOutputStream(e.getContentResolver().openOutputStream(dest, "wt")))) {
      zip.setLevel(1);
      zip.putNextEntry(new ZipEntry("edit.json"));
      byte[] manifest = doc.toString().getBytes("UTF-8");
      if (manifest.length > 8 * 1024 * 1024) throw new IOException();
      zip.write(manifest);
      zip.closeEntry();
      for (String k : MEDIA) {
        String value = p.getString(k, null);
        if (value == null || detached && k.equals("music")) continue;
        zip.putNextEntry(new ZipEntry(k + ".media"));
        try (InputStream input = e.getContentResolver().openInputStream(Uri.parse(value))) {
          copy(input, zip, Long.MAX_VALUE);
        }
        zip.closeEntry();
      }
    }
  }

  void read(Uri src) throws Exception {
    String id = UUID.randomUUID().toString();
    SharedPreferences.Editor prefs = e.projects.store(id).edit();
    ArrayList<File> files = new ArrayList<>();
    boolean ok = false;
    try (ZipInputStream zip =
        new ZipInputStream(new BufferedInputStream(e.getContentResolver().openInputStream(src)))) {
      ZipEntry meta = zip.getNextEntry();
      if (meta == null || !meta.getName().equals("edit.json")) throw new IOException();
      ByteArrayOutputStream data = new ByteArrayOutputStream();
      copy(zip, data, 8 * 1024 * 1024);
      JSONObject doc = new JSONObject(data.toString("UTF-8"));
      if (doc.getInt("kutlo") != 1) throw new IOException();
      JSONArray checked = layers(doc.getJSONArray("layers").toString());
      // Font paths were removed above, so validation never opens an external resource.
      e.decode(checked);
      prefs.putString("preset", layers(doc.optString("preset", "[]")).toString());
      prefs.putString("layers", checked.toString());
      for (String key : VALUES)
        if (doc.has(key)) {
          int value = doc.getInt(key);
          int max =
              key.equals("corner")
                      || key.equals("grade")
                      || key.equals("mask")
                      || key.equals("transition")
                  ? 4
                  : key.equals("ramp")
                      ? 4
                      : key.equals("keyColor") ? 2 : key.endsWith("Gain") ? 100 : Integer.MAX_VALUE;
          if (value < 0 || value > max) throw new IOException();
          prefs.putInt(key, value);
        }
      for (String key : new String[] {"beats", "cuts"}) {
        String text = doc.optString(key, "");
        if (text.length() > 500000) throw new IOException();
        for (String part : text.split(","))
          if (!part.isEmpty() && Integer.parseInt(part) < 0) throw new IOException();
        prefs.putString(key, text);
      }
      String videoCuts = doc.optString("clips", "");
      if (!videoCuts.isEmpty())
        Clips.read(Integer.MAX_VALUE, videoCuts, Collections.emptySortedSet());
      prefs.putString("clips", videoCuts);
      String audioCuts = doc.optString("audioCuts", "");
      if (!audioCuts.isEmpty())
        Clips.read(Integer.MAX_VALUE, audioCuts, Collections.emptySortedSet());
      prefs.putString("audioCuts", audioCuts);
      prefs.putFloat("width", Math.max(.05f, Math.min(1, (float) doc.optDouble("width", .42))));
      prefs.putString("fxLayers", doc.optString("fxLayers", "[]"));
      prefs
          .putString("name", doc.optString("name", "Edit") + " (import)")
          .putString("bpm", doc.optString("bpm", "120"))
          .putString("gradeStack", doc.optString("gradeStack", "[]"));
      Set<String> missing = new HashSet<>(Arrays.asList(MEDIA));
      ZipEntry entry;
      while ((entry = zip.getNextEntry()) != null) {
        String key = entry.getName().replaceFirst("[.]media$", "");
        if (!entry.getName().equals(key + ".media") || !missing.remove(key))
          throw new IOException();
        File file =
            new File(e.getFilesDir(), id + "-" + key + ("music".equals(key) ? ".audio" : ".mp4"));
        files.add(file);
        try (OutputStream out = new FileOutputStream(file)) {
          copy(zip, out, Math.min(8L << 30, file.getParentFile().getUsableSpace() - (128L << 20)));
        }
        if (file.length() == 0) throw new IOException();
        android.media.MediaExtractor media = new android.media.MediaExtractor();
        try {
          media.setDataSource(file.getPath());
          boolean found = false;
          for (int track = 0; track < media.getTrackCount(); track++) {
            String mime = media.getTrackFormat(track).getString("mime");
            if ("music".equals(key)
                ? Mix.readable(media.getTrackFormat(track))
                : mime != null && mime.startsWith("video/")) found = true;
          }
          if (!found) throw new IOException();
        } finally {
          media.release();
        }
        prefs.putString(key, Uri.fromFile(file).toString());
        if (key.equals("uri") && doc.optBoolean("useVideoSound"))
          prefs.putString("music", Uri.fromFile(file).toString());
      }
      if (missing.contains("uri") || !prefs.commit()) throw new IOException();
      ArrayList<String> ids = e.projects.ids();
      ids.add(0, id);
      ok = e.projects.index.edit().putString("ids", String.join(",", ids)).commit();
      if (!ok) throw new IOException();
    } finally {
      if (!ok) for (File file : files) file.delete();
    }
  }
}
