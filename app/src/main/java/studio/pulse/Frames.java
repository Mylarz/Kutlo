package studio.pulse;

import android.graphics.Bitmap;
import android.media.*;
import java.util.*;

// Limit full-resolution batching to short, unrotated sources. Timestamps, not nominal fps,
// select frames so variable-rate footage keeps its original timing.
final class Frames implements AutoCloseable {
  final MediaMetadataRetriever source;
  final int w, h;
  long[] times;
  List<Bitmap> batch;
  int base, batchSize;

  Frames(Editor e, MediaMetadataRetriever r, int width, int height) {
    source = r;
    w = width;
    h = height;
    MediaExtractor x = new MediaExtractor();
    try {
      int count =
          Integer.parseInt(
              r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
      if (count < 2
          || count > 12000
          || Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
              != 0) return;
      batchSize = (int) Math.min(12, 24L * 1024 * 1024 / (4L * e.vw * e.vh));
      if (batchSize < 2 || Math.abs(e.vw / (float) e.vh - w / (float) h) > .02) return;
      x.setDataSource(e, e.uri, null);
      for (int i = 0; i < x.getTrackCount(); i++) {
        if (!x.getTrackFormat(i).getString("mime").startsWith("video/")) continue;
        x.selectTrack(i);
        long[] stamps = new long[count];
        for (int j = 0; j < count; j++) {
          if (e.cancel || x.getSampleTrackIndex() != i) return;
          stamps[j] = x.getSampleTime();
          x.advance();
        }
        if (x.getSampleTrackIndex() != -1) return;
        Arrays.sort(stamps);
        times = stamps;
        break;
      }
    } catch (Exception ignored) {
      times = null;
    } finally {
      x.release();
    }
  }

  Bitmap get(long t) {
    if (times != null) {
      int index = TrackTime.nearest(times, t);
      try {
        if (batch == null || index < base || index >= base + batch.size()) {
          close();
          base = index;
          int count = Math.min(batchSize, times.length - base);
          batch = source.getFramesAtIndex(base, count);
          if (batch == null || batch.size() != count) throw new IllegalStateException();
        }
        Bitmap frame = batch.get(index - base);
        if (frame != null) return frame;
      } catch (RuntimeException ignored) {
      }
      close();
      times = null;
    }
    return source.getScaledFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST, w, h);
  }

  void release(Bitmap b) {
    if (batch == null) b.recycle();
  }

  public void close() {
    if (batch != null) for (Bitmap b : batch) if (b != null) b.recycle();
    batch = null;
  }
}
