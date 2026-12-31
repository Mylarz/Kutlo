package studio.pulse;

import android.media.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.*;

// Stream both sources through bounded PCM buffers. Keep the existing AAC copy path at default gain.
final class Mix {
  static final int RATE = 48000;

  static void controls(Editor e) {
    ToolPanel p = new ToolPanel(e).setTitle("Audio mixer");
    LinearLayout box = p.column();
    int[] gains = {e.tracks.base, e.tracks.song};
    for (int j = 0; j < 2; j++) {
      int i = j;
      String title = i == 0 ? "Original" : "Soundtrack";
      TextView label = p.label(title + "   " + gains[i] + "%", 15, -1);
      box.addView(label);
      SeekBar slider = new SeekBar(e);
      slider.setProgress(gains[i]);
      box.addView(slider, -1, e.d(50));
      slider.setOnSeekBarChangeListener(
          new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean u) {
              gains[i] = n;
              label.setText(title + "   " + n + "%");
              e.tracks.volume(gains[0], gains[1]);
            }

            public void onStartTrackingTouch(SeekBar s) {}

            public void onStopTrackingTouch(SeekBar s) {}
          });
    }
    p.cancelled = () -> e.tracks.volume(e.tracks.base, e.tracks.song);
    p.setMessage("Mix original audio and the added track. Lower both levels if the result clips.")
        .setView(box)
        .setPositiveButton(
            "Apply",
            (a, i) -> {
              e.tracks.base = gains[0];
              e.tracks.song = gains[1];
              e.saveMedia();
            })
        .show();
  }

  static final class Source implements AutoCloseable {
    final MediaExtractor x = new MediaExtractor();
    final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    MediaCodec decoder;
    boolean sent, done;
    int rate, channels;
    long origin;
    ByteBuffer data;
    int buffer = -1;

    void open(Editor e, Uri uri, int start) throws Exception {
      x.setDataSource(e, uri, null);
      for (int i = 0; i < x.getTrackCount(); i++) {
        MediaFormat f = x.getTrackFormat(i);
        String type = f.getString("mime");
        if (!type.startsWith("audio/")) continue;
        x.selectTrack(i);
        x.seekTo(Math.max(0, start * 1000L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        decoder = MediaCodec.createDecoderByType(type);
        decoder.configure(f, null, null, 0);
        decoder.start();
        return;
      }
      done = true;
    }

    void next(Editor e) throws Exception {
      if (buffer >= 0) {
        decoder.releaseOutputBuffer(buffer, false);
        buffer = -1;
        data = null;
        if ((info.flags & 4) != 0) done = true;
      }
      for (int tries = 0; !done; tries++) {
        if (e.cancel || tries > 1000) throw new IOException("Audio decode interrupted");
        int k = sent ? -1 : decoder.dequeueInputBuffer(2000);
        if (k >= 0) {
          int size = x.readSampleData(decoder.getInputBuffer(k), 0);
          if (size < 0) {
            decoder.queueInputBuffer(k, 0, 0, 0, 4);
            sent = true;
          } else {
            decoder.queueInputBuffer(k, 0, size, x.getSampleTime(), 0);
            x.advance();
          }
        }
        buffer = decoder.dequeueOutputBuffer(info, 3000);
        if (buffer == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          MediaFormat f = decoder.getOutputFormat();
          channels = f.getInteger("channel-count");
          rate = f.getInteger("sample-rate");
          if (f.getInteger("pcm-encoding", 2) != 2 || channels < 1 || rate < 1)
            throw new IOException("Unsupported PCM format");
        } else if (buffer >= 0) {
          if (info.size > 0) {
            origin = info.presentationTimeUs;
            data = decoder.getOutputBuffer(buffer).order(ByteOrder.LITTLE_ENDIAN);
            return;
          }
          decoder.releaseOutputBuffer(buffer, false);
          buffer = -1;
          if ((info.flags & 4) != 0) done = true;
        }
      }
    }

    void add(Editor e, int[] sum, long first, int count, int gain) throws Exception {
      if (gain == 0 || done) return;
      for (int i = 0; i < count; i++) {
        long frame = first + i;
        if (frame < 0) continue;
        if (data == null) next(e);
        while (!done) {
          long sample = TrackTime.pcmIndex(frame, origin, rate);
          if (sample < 0) break;
          if (sample >= info.size / (channels * 2)) {
            next(e);
            continue;
          }
          int offset = info.offset + (int) sample * channels * 2;
          sum[2 * i] += gain * data.getShort(offset);
          sum[2 * i + 1] += gain * data.getShort(offset + (channels == 1 ? 0 : 2));
          break;
        }
      }
    }

    public void close() {
      if (decoder != null) decoder.release();
      x.release();
    }
  }

  static void render(Editor e, File file) throws Exception {
    MediaCodec encoder = null;
    MediaMuxer mux = null;
    try (Source a = new Source();
        Source b = new Source()) {
      if (e.tracks.base != 0) a.open(e, e.uri, e.in);
      if (e.tracks.song != 0) b.open(e, e.tracks.music.uri, e.in - e.tracks.music.start);
      MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 2);
      f.setInteger("aac-profile", MediaCodecInfo.CodecProfileLevel.AACObjectLC);
      f.setInteger("bitrate", 192000);
      encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
      encoder.configure(f, null, null, 1);
      encoder.start();
      mux = new MediaMuxer(file.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      long first = 0, total = (e.out - e.in) * 48L;
      boolean sent = false;
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int track = -1;
      int[] sum = new int[2048];
      for (int stalls = 0; !e.cancel; stalls++) {
        if (stalls > 1000) throw new IOException("Audio mixer stalled");
        int k = sent ? -1 : encoder.dequeueInputBuffer(2000);
        if (k >= 0) {
          ByteBuffer bytes = encoder.getInputBuffer(k).order(ByteOrder.LITTLE_ENDIAN);
          bytes.clear();
          int count = (int) Math.min(total - first, Math.min(1024, bytes.remaining() / 4));
          java.util.Arrays.fill(sum, 0);
          a.add(e, sum, first + e.in * 48L, count, e.tracks.base);
          b.add(e, sum, first + (e.in - e.tracks.music.start) * 48L, count, e.tracks.song);
          for (int j = 0; j < count * 2; j++)
            bytes.putShort((short) Math.max(-32768, Math.min(32767, sum[j] / 100)));
          sent = count == 0;
          encoder.queueInputBuffer(k, 0, count * 4, first * 1000000 / RATE, sent ? 4 : 0);
          first += count;
          stalls = 0;
        }
        k = encoder.dequeueOutputBuffer(info, 3000);
        if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          track = mux.addTrack(encoder.getOutputFormat());
          mux.start();
        } else if (k >= 0) {
          if (info.size > 0 && (info.flags & 2) == 0 && info.presentationTimeUs >= 0)
            mux.writeSampleData(track, encoder.getOutputBuffer(k), info);
          encoder.releaseOutputBuffer(k, false);
          stalls = 0;
          if ((info.flags & 4) != 0) {
            mux.stop();
            return;
          }
        }
      }
      throw new IOException("Cancelled");
    } finally {
      if (encoder != null) encoder.release();
      if (mux != null) mux.release();
    }
  }
}
