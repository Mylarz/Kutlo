package studio.pulse;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.*;

final class Sequence {
  final Editor e;
  final ArrayList<Uri> items = new ArrayList<>();
  volatile boolean stop;

  Sequence(Editor editor) {
    e = editor;
  }

  void pick() {
    e.pause();
    e.startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("video/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
        8);
  }

  void result(Intent data) {
    ClipData clips = data.getClipData();
    if (clips != null)
      for (int i = 0; i < clips.getItemCount(); i++) items.add(clips.getItemAt(i).getUri());
    else if (data.getData() != null) items.add(data.getData());
    show();
  }

  void show() {
    LinearLayout list = new LinearLayout(e);
    list.setOrientation(1);
    ScrollView scroll = new ScrollView(e);
    scroll.addView(list);
    AlertDialog dialog =
        new AlertDialog.Builder(e)
            .setTitle("Arrange clips")
            .setMessage(
                "Use clips with matching resolution, rotation and codec settings. All clips need"
                    + " matching AAC sound or all must be silent. The result is a new, joined"
                    + " video.")
            .setView(scroll)
            .setNeutralButton("+ Add", (d, i) -> pick())
            .setNegativeButton("Cancel", (d, i) -> items.clear())
            .setPositiveButton("Join", null)
            .create();
    for (int j = 0; j < items.size(); j++) {
      int i = j;
      LinearLayout row = e.row();
      list.addView(row);
      TextView name = new TextView(e);
      String s = items.get(i).getLastPathSegment();
      name.setText(
          "   " + (i + 1) + "   " + (s == null ? "Clip" : s.substring(s.lastIndexOf('/') + 1)));
      name.setSingleLine();
      name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
      name.setGravity(16);
      e.flex(row, name);
      e.button(
              row,
              "↑",
              () -> {
                if (i > 0) {
                  Collections.swap(items, i, i - 1);
                  dialog.dismiss();
                  show();
                }
              })
          .setContentDescription("Move up");
      e.button(
              row,
              "↓",
              () -> {
                if (i + 1 < items.size()) {
                  Collections.swap(items, i, i + 1);
                  dialog.dismiss();
                  show();
                }
              })
          .setContentDescription("Move down");
      e.button(
              row,
              "×",
              () -> {
                items.remove(i);
                dialog.dismiss();
                show();
              })
          .setContentDescription("Remove clip");
    }
    dialog.setOnCancelListener(d -> items.clear());
    dialog.show();
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              if (items.size() < 2) {
                e.toast("Add at least two clips.");
                return;
              }
              dialog.dismiss();
              run();
            });
  }

  void run() {
    e.busy = true;
    stop = false;
    AlertDialog progress =
        new AlertDialog.Builder(e)
            .setTitle("Joining clips")
            .setMessage("Preparing…")
            .setCancelable(false)
            .setNegativeButton("Stop", (a, b) -> stop = true)
            .show();
    new Thread(
            () -> {
              String key = UUID.randomUUID().toString();
              File out = new File(e.getFilesDir(), key + ".mp4");
              try {
                String cuts = join(out, progress);
                e.runOnUiThread(
                    () -> {
                      if (e.isDestroyed()) {
                        out.delete();
                        return;
                      }
                      progress.dismiss();
                      items.clear();
                      e.projects.store(key).edit().putString("cuts", cuts).apply();
                      e.open(Uri.fromFile(out), false, key);
                    });
              } catch (Exception err) {
                out.delete();
                e.runOnUiThread(
                    () -> {
                      e.busy = false;
                      if (!e.isDestroyed()) {
                        progress.dismiss();
                        if (!stop) {
                          e.toast("Join failed. " + err.getMessage());
                          show();
                        }
                      }
                    });
              }
            },
            "Join clips")
        .start();
  }

  static boolean same(MediaFormat a, MediaFormat b) {
    if (a == null || b == null) return a == b;
    if (!a.getString("mime").equals(b.getString("mime"))) return false;
    for (String key :
        new String[] {"width", "height", "rotation-degrees", "sample-rate", "channel-count"})
      if (a.getInteger(key, 0) != b.getInteger(key, 0)) return false;
    for (String key : new String[] {"csd-0", "csd-1", "csd-2"})
      if (!Objects.equals(a.getByteBuffer(key), b.getByteBuffer(key))) return false;
    return true;
  }

  String join(File file, AlertDialog progress) throws Exception {
    MediaMuxer mux = new MediaMuxer(file.toString(), 0);
    MediaFormat[] first = new MediaFormat[2];
    int[] target = {-1, -1};
    long offset = 0;
    StringJoiner cuts = new StringJoiner(",");
    ByteBuffer buffer = ByteBuffer.allocateDirect(2 * 1024 * 1024);
    MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    try {
      for (int index = 0; index < items.size(); index++) {
        String label = "Clip " + (index + 1) + " of " + items.size();
        e.runOnUiThread(() -> progress.setMessage(label));
        MediaExtractor x = new MediaExtractor();
        try {
          x.setDataSource(e, items.get(index), null);
          MediaFormat[] fmt = new MediaFormat[2];
          int[] tracks = {-1, -1};
          for (int j = 0; j < x.getTrackCount(); j++) {
            MediaFormat f = x.getTrackFormat(j);
            String mime = f.getString("mime");
            int k = mime.startsWith("video/") ? 0 : mime.startsWith("audio/") ? 1 : -1;
            if (k < 0 || tracks[k] >= 0) continue;
            if (k == 1 && !mime.equals("audio/mp4a-latm")) throw new IOException("Use AAC audio.");
            fmt[k] = f;
            tracks[k] = j;
            x.selectTrack(j);
          }
          if (fmt[0] == null) throw new IOException("Video missing.");
          if (index == 0) {
            first = fmt;
            mux.setOrientationHint(fmt[0].getInteger("rotation-degrees", 0));
            for (int k = 0; k < 2; k++) if (fmt[k] != null) target[k] = mux.addTrack(fmt[k]);
            mux.start();
          } else {
            if (!same(first[0], fmt[0]) || !same(first[1], fmt[1]))
              throw new IOException("Clip settings differ. Try clips from the same camera.");
            cuts.add(Long.toString(offset / 1000));
          }
          long base = x.getSampleTime(), span = 0;
          boolean started = false;
          while (x.getSampleTrackIndex() >= 0) {
            if (stop || e.isDestroyed()) throw new IOException("Cancelled");
            int k = x.getSampleTrackIndex() == tracks[0] ? 0 : 1;
            long t = Math.max(0, x.getSampleTime() - base);
            int flags = x.getSampleFlags() & 1;
            if (k == 0 && !started) {
              if (flags == 0) throw new IOException("Clip must begin with a keyframe.");
              started = true;
            }
            long size = x.getSampleSize();
            if (size > 32 * 1024 * 1024) throw new IOException("Frame too large.");
            if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((int) size);
            buffer.clear();
            int read = x.readSampleData(buffer, 0);
            if (read < 0) break;
            info.set(0, read, offset + t, flags);
            mux.writeSampleData(target[k], buffer, info);
            long step =
                k == 0
                    ? 1000000 / Math.max(1, fmt[0].getInteger("frame-rate", 30))
                    : 1024000000L / fmt[1].getInteger("sample-rate");
            span = Math.max(span, t + step);
            x.advance();
          }
          if (!started) throw new IOException("Empty clip.");
          offset += span;
        } finally {
          x.release();
        }
      }
      mux.stop();
      return cuts.toString();
    } finally {
      mux.release();
    }
  }
}
