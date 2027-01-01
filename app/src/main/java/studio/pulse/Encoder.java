package studio.pulse;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.*;

class Encoder {
  static void fill(Image im, int[] pixels, int w, int h, byte[] line) {
    Image.Plane[] planes = im.getPlanes();
    for (int i = 0; i < 3; i++) {
      Image.Plane plane = planes[i];
      ByteBuffer data = plane.getBuffer();
      int stride = plane.getRowStride(), step = plane.getPixelStride(), skip = i == 0 ? 1 : 2;
      for (int y = 0; y < h; y += skip) {
        int dst = data.position() + y / skip * stride;
        int idx = 0;
        for (int x = 0; x < w; x += skip) {
          int c = pixels[y * w + x], r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
          int v =
              i == 0
                  ? 16 + ((66 * r + 129 * g + 25 * b + 128) >> 8)
                  : i == 1
                      ? 128 + ((-38 * r - 74 * g + 112 * b + 128) >> 8)
                      : 128 + ((112 * r - 94 * g - 18 * b + 128) >> 8);
          if (step == 1) line[idx++] = (byte) v;
          else data.put(dst, (byte) v);
          dst += step;
        }
        if (step == 1) {
          int original = data.position();
          data.position(original + y / skip * stride);
          data.put(line, 0, idx);
          data.position(original);
        }
      }
    }
  }

  interface Progress {
    void report(String phase, long done, long total);
  }

  static Uri write(Editor e, TrackTime.Export settings, Progress progress, boolean[] hasAudio)
      throws Exception {
    if (!settings.compatibility && e.tracks.video.uri == null && !e.grade.compatibility()) {
      try {
        return render(e, settings, progress, hasAudio, true);
      } catch (Exception failure) {
        if (e.cancel || settings.uhd) throw failure;
        android.util.Log.w("Kutlo", "GPU export failed, switching to compatibility", failure);
        progress.report("Retrying in compatibility mode…", 0, 0);
      }
    }
    return render(e, settings, progress, hasAudio, false);
  }

  static Uri render(
      Editor e, TrackTime.Export settings, Progress progress, boolean[] hasAudio, boolean fast)
      throws Exception {
    progress.report("Opening source video…", 0, 0);
    ContentResolver cr = e.getContentResolver();
    ContentValues cv = new ContentValues();
    cv.put("_display_name", "Kutlo-" + System.currentTimeMillis() + ".mp4");
    cv.put("mime_type", "video/mp4");
    cv.put("relative_path", "Movies/Kutlo");
    cv.put("is_pending", 1);
    Uri dest = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
    if (dest == null) throw new IOException("Storage unavailable");
    boolean ok = false;
    MediaCodec codec = null;
    MediaMuxer mux = null;
    MediaExtractor audio = new MediaExtractor();
    java.io.File mixed = null;
    try (ParcelFileDescriptor fd = cr.openFileDescriptor(dest, "rw");
        MediaMetadataRetriever src = new MediaMetadataRetriever();
        MediaMetadataRetriever pip = new MediaMetadataRetriever();
        SurfaceExport gpu = fast ? new SurfaceExport(e) : null) {
      if (!fast) src.setDataSource(e, e.uri);
      Tracks.Layer video = e.tracks.video, music = e.tracks.music;
      if (video.uri != null) pip.setDataSource(e, video.uri);
      long offset = music.uri == null ? 0 : music.start * 1000L;
      if (!settings.mute) {
        audio.setDataSource(e, music.uri == null ? e.uri : music.uri, null);
        int sourceTrack = Mix.firstAudio(audio);
        if (music.uri != null && sourceTrack < 0) throw new IOException("Soundtrack unavailable");
        MediaFormat sourceFormat = sourceTrack < 0 ? null : audio.getTrackFormat(sourceTrack);
        if (sourceFormat != null
            && ((music.uri == null ? e.clips.changed : music.edits.changed)
                || !TrackTime.copyAudio(
                    sourceFormat.getString("mime"),
                    sourceFormat.getInteger(MediaFormat.KEY_IS_ADTS, 0) != 0,
                    music.uri != null,
                    e.tracks.base,
                    e.tracks.song))) {
          audio.release();
          audio = new MediaExtractor();
          progress.report("Preparing AAC audio…", 0, 0);
          mixed = File.createTempFile("mix", ".m4a", e.getCacheDir());
          Mix.render(e, mixed);
          audio.setDataSource(mixed.getPath());
          offset = e.in * 1000L;
        }
      }
      int fps = settings.fps, w = settings.width, h = settings.height;
      MediaFormat fmt = MediaFormat.createVideoFormat("video/avc", w, h);
      fmt.setInteger(
          "color-format",
          fast
              ? MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
              : MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
      fmt.setInteger("bitrate", settings.bitrate);
      fmt.setInteger("frame-rate", fps);
      fmt.setInteger("i-frame-interval", 1);
      progress.report("Starting H.264 encoder…", 0, 0);
      codec = MediaCodec.createEncoderByType("video/avc");
      codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      if (fast) gpu.start(codec, w, h);
      codec.start();
      mux = new MediaMuxer(fd.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      int at = -1, vt = -1;
      long start = e.in * 1000L, end = e.out * 1000L;
      for (int i = 0; !settings.mute && i < audio.getTrackCount(); i++) {
        MediaFormat f = audio.getTrackFormat(i);
        if ("audio/mp4a-latm".equals(f.getString("mime"))) {
          audio.selectTrack(i);
          audio.seekTo(Math.max(0, start - offset), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
          while (audio.getSampleTime() >= 0 && audio.getSampleTime() + offset < start)
            audio.advance();
          if (audio.getSampleTime() >= 0 && audio.getSampleTime() + offset < end)
            at = mux.addTrack(f);
          break;
        }
      }
      if (mixed != null && at < 0) throw new IOException("Audio conversion produced no samples");
      ByteBuffer sound = ByteBuffer.allocateDirect(262144);
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo(), ai = new MediaCodec.BufferInfo();
      Bitmap frame = fast ? null : Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas c = fast ? null : new Canvas(frame);
      Paint paint = new Paint(3);
      Rect rect = new Rect(0, 0, w, h);
      int[] pixels = fast ? null : new int[w * h];
      byte[] line = new byte[w];
      boolean sent = false;
      long n = 0;
      int stalls = 0;
      long frameCount = TrackTime.frameCount(end - start, fps), lastUpdate = 0;
      progress.report("Reading frame 1 of " + frameCount + "…", 0, 0);
      Bitmap inverted = null;
      boolean draining = false;
      try (Frames frames = fast ? null : new Frames(e, src, w, h)) {
        while (!e.cancel) {
          if (++stalls > 1500) throw new IOException("Encoder stalled");
          int id = sent || draining ? -1 : fast ? 0 : codec.dequeueInputBuffer(5000);
          if (id >= 0) {
            stalls = 0;
            long pts = n * 1000000 / fps, t = start + pts;
            if (t >= end) {
              if (fast) codec.signalEndOfInputStream();
              else codec.queueInputBuffer(id, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
              sent = true;
            } else {
              if (fast) gpu.draw(t, pts);
              else {
                Bitmap b = frames.get(e.clips.mapUs(t));
                if (b == null) throw new IOException("Missing frame at " + t / 1000 + " ms");
                if (e.grade.active((int) (t / 1000))) e.grade.draw(c, b, (int) (t / 1000));
                else c.drawBitmap(b, null, rect, paint);
                frames.release(b);
                int ms = (int) (t / 1000);
                if (video.uri != null && video.visible(ms)) {
                  Rect box = e.tracks.rect(w, h);
                  Bitmap extra =
                      pip.getScaledFrameAtTime(
                          TrackTime.source(ms - video.start, video.length, e.tracks.looks.speed)
                              * 1000L,
                          MediaMetadataRetriever.OPTION_CLOSEST,
                          box.width(),
                          box.height());
                  if (extra == null) throw new IOException("Overlay frame unavailable");
                  e.tracks.looks.draw(c, extra, box, ms);
                  extra.recycle();
                }
                Bitmap source = null;
                if (Art.inverted(e.cues, ms)) {
                  if (inverted == null)
                    inverted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                  new Canvas(inverted).drawBitmap(frame, 0, 0, null);
                  source = inverted;
                }
                Art.draw(c, e.cues, ms, source);
                frame.getPixels(pixels, 0, w, 0, 0, w, h);
                Image im = codec.getInputImage(id);
                if (im == null) throw new IOException("Unsupported encoder");
                fill(im, pixels, w, h, line);
                codec.queueInputBuffer(id, 0, w * h * 3 / 2, pts, 0);
              }
              n++;
              long now = SystemClock.elapsedRealtime();
              if (n == 1 || n == frameCount || now - lastUpdate >= 120) {
                progress.report(fast ? "GPU" : "Compatibility", n, frameCount);
                lastUpdate = now;
              }
            }
          }
          int k = codec.dequeueOutputBuffer(info, sent || (!fast && id < 0) ? 5000 : 0);
          draining = fast && k != MediaCodec.INFO_TRY_AGAIN_LATER;
          if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            vt = mux.addTrack(codec.getOutputFormat());
            mux.start();
          }
          if (k >= 0) {
            stalls = 0;
            boolean last = (info.flags & 4) != 0;
            if (info.size > 0 && (info.flags & 2) == 0)
              mux.writeSampleData(vt, codec.getOutputBuffer(k), info);
            codec.releaseOutputBuffer(k, false);
            while (at >= 0
                && audio.getSampleTime() >= 0
                && audio.getSampleTime() + offset >= start
                && audio.getSampleTime() + offset < end
                && (last
                    || TrackTime.outputUs(audio.getSampleTime(), offset, start)
                        <= info.presentationTimeUs)) {
              sound.clear();
              int size = audio.readSampleData(sound, 0);
              if (size < 0) break;
              ai.set(0, size, TrackTime.outputUs(audio.getSampleTime(), offset, start), 1);
              mux.writeSampleData(at, sound, ai);
              audio.advance();
            }
            if (last) break;
          }
        }
      }
      if (e.cancel) throw new IOException("Cancelled");
      progress.report("Saving video…", 0, 0);
      if (vt < 0 || n == 0) throw new IOException("No video frames encoded");
      if (e.cancel) throw new IOException("Cancelled");
      mux.stop();
      mux.release();
      mux = null;
      progress.report("Checking saved MP4…", 0, 0);
      MediaExtractor check = new MediaExtractor();
      try {
        check.setDataSource(fd.getFileDescriptor());
        boolean found = false, foundAudio = at < 0;
        for (int track = 0; track < check.getTrackCount(); track++) {
          MediaFormat f = check.getTrackFormat(track);
          if ("audio/mp4a-latm".equals(f.getString("mime"))) {
            check.selectTrack(track);
            if (check.getSampleSize() > 0) foundAudio = true;
            check.unselectTrack(track);
          }
          if ("video/avc".equals(f.getString("mime"))) {
            check.selectTrack(track);
            if (check.getSampleSize() > 0
                && f.getLong("durationUs", end - start) >= end - start - 150000L) found = true;
            check.unselectTrack(track);
          }
        }
        if (!foundAudio) throw new IOException("Incomplete audio track");
        if (!found) throw new IOException("Incomplete video track");
      } finally {
        check.release();
      }
      if (e.cancel) throw new IOException("Cancelled");
      cv.clear();
      cv.put("is_pending", 0);
      if (cr.update(dest, cv, null, null) < 1) throw new IOException("Save failed");
      ok = true;
      hasAudio[0] = at >= 0;
      return dest;
    } finally {
      if (codec != null) codec.release();
      audio.release();
      if (mixed != null) mixed.delete();
      if (mux != null)
        try {
          mux.release();
        } catch (Exception ignored) {
        }
      if (!ok) cr.delete(dest, null, null);
    }
  }
}
