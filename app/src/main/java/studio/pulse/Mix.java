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
              e.save();
            })
        .show();
  }

  static int firstAudio(MediaExtractor x) {
    for (int i = 0; i < x.getTrackCount(); i++) {
      String mime = x.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
      if (mime != null && mime.startsWith("audio/")) return i;
    }
    return -1;
  }

  static boolean readable(MediaFormat format) {
    String mime = format.getString(MediaFormat.KEY_MIME);
    if (mime == null || !mime.startsWith("audio/")) return false;
    return mime.equals("audio/raw")
        || new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) != null;
  }

  static final class Source implements AutoCloseable {
    final MediaExtractor x = new MediaExtractor();
    final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    MediaCodec decoder;
    boolean sent, done;
    int rate, channels, bytes, durationMs;
    boolean raw, floating;
    ByteBuffer scratch, pcm;

    void format(MediaFormat f) throws IOException {
      channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
      rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
      int encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
      floating = encoding == AudioFormat.ENCODING_PCM_FLOAT;
      switch (encoding) {
        case AudioFormat.ENCODING_PCM_8BIT:
          bytes = 1;
          break;
        case AudioFormat.ENCODING_PCM_16BIT:
          bytes = 2;
          break;
        case AudioFormat.ENCODING_PCM_24BIT_PACKED:
          bytes = 3;
          break;
        case AudioFormat.ENCODING_PCM_32BIT:
        case AudioFormat.ENCODING_PCM_FLOAT:
          bytes = 4;
          break;
        default:
          throw new IOException("Unsupported PCM encoding");
      }
      if (channels < 1 || channels > 64 || rate < 1) throw new IOException("Invalid PCM format");
    }

    void normalize(ByteBuffer input) throws IOException {
      input.order(ByteOrder.LITTLE_ENDIAN);
      if (bytes == 0 || info.size % (bytes * channels) != 0)
        throw new IOException("Incomplete audio frame");
      if (bytes == 2) {
        data = input;
        return;
      }
      int samples = info.size / bytes;
      if (pcm == null || pcm.capacity() < samples * 2)
        pcm = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN);
      pcm.clear();
      for (int i = 0; i < samples; i++)
        pcm.putShort((short) TrackTime.sample16(input, info.offset + i * bytes, bytes, floating));
      pcm.flip();
      data = pcm;
      info.offset = 0;
      info.size = samples * 2;
    }

    long origin;
    ByteBuffer data;
    int buffer = -1;

    void open(Editor e, Uri uri, int start) throws Exception {
      x.setDataSource(e, uri, null);
      for (int i = 0; i < x.getTrackCount(); i++) {
        MediaFormat f = x.getTrackFormat(i);
        String type = f.getString("mime");
        if (!type.startsWith("audio/")) continue;
        durationMs =
            (int)
                Math.min(Integer.MAX_VALUE, (f.getLong(MediaFormat.KEY_DURATION, 0) + 999) / 1000);
        x.selectTrack(i);
        if (start > 0) x.seekTo(start * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        if ("audio/raw".equals(type)) {
          raw = true;
          format(f);
          return;
        }
        decoder = MediaCodec.createDecoderByType(type);
        decoder.configure(f, null, null, 0);
        decoder.start();
        return;
      }
      done = true;
    }

    void next(Editor e) throws Exception {
      if (raw) {
        long size = x.getSampleSize();
        if (size < 0) {
          done = true;
          data = null;
          return;
        }
        if (size == 0 || size > 16 * 1024 * 1024) throw new IOException("Invalid WAV packet");
        if (scratch == null || scratch.capacity() < size)
          scratch = ByteBuffer.allocateDirect((int) size);
        scratch.clear();
        origin = x.getSampleTime();
        int n = x.readSampleData(scratch, 0);
        if (n != size) throw new IOException("Incomplete WAV data");
        info.set(0, n, origin, 0);
        normalize(scratch);
        x.advance();
        return;
      }
      if (buffer >= 0) {
        decoder.releaseOutputBuffer(buffer, false);
        buffer = -1;
        data = null;
        if ((info.flags & 4) != 0) done = true;
      }
      for (int tries = 0; !done; tries++) {
        if ((e != null && e.cancel) || tries > 1000)
          throw new IOException("Audio decode interrupted");
        int k = sent ? -1 : decoder.dequeueInputBuffer(0);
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
        buffer = decoder.dequeueOutputBuffer(info, k >= 0 ? 0 : 1500);
        if (buffer == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          MediaFormat f = decoder.getOutputFormat();
          format(f);
        } else if (buffer >= 0) {
          if (info.size > 0) {
            origin = info.presentationTimeUs;
            normalize(decoder.getOutputBuffer(buffer));
            return;
          }
          decoder.releaseOutputBuffer(buffer, false);
          buffer = -1;
          if ((info.flags & 4) != 0) done = true;
        }
      }
    }

    void add(Editor e, int[] sum, long first, int count, int gain, int dest) throws Exception {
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
          sum[2 * (dest + i)] += gain * data.getShort(offset);
          sum[2 * (dest + i) + 1] += gain * data.getShort(offset + (channels == 1 ? 0 : 2));
          break;
        }
      }
    }

    public void close() {
      if (decoder != null) decoder.release();
      x.release();
    }
  }

  // Feed exactly one edit interval at a time, even when a cut bisects an AAC packet.
  static final class Edited implements AutoCloseable {
    Source reader;
    int shift;

    void add(
        Editor e,
        Uri uri,
        Clips layout,
        int[] sum,
        long frame,
        int count,
        int gain,
        boolean required)
        throws Exception {
      if (gain == 0) return;
      int done = (int) Math.min(count, Math.max(0, -frame));
      while (done < count) {
        long current = frame + done;
        int n = layout.framesUntilCut(current, count - done);
        if (n == 0) return;
        int delta = layout.shift(layout.index((int) (current / 48)));
        if (reader == null || delta != shift) {
          close();
          reader = new Source();
          shift = delta;
          reader.open(e, uri, (int) (current / 48) + delta);
          if (reader.done && required) throw new IOException("Missing audio track");
        }
        reader.add(e, sum, current + delta * 48L, n, gain, done);
        done += n;
      }
    }

    public void close() {
      if (reader != null) {
        reader.close();
        reader = null;
      }
    }
  }

  static void render(Editor e, File file) throws Exception {
    MediaCodec encoder = null;
    MediaMuxer mux = null;
    try (Edited a = new Edited();
        Edited b = new Edited()) {
      boolean external = e.tracks.music.uri != null;
      int base = external ? e.tracks.base : 100, song = external ? e.tracks.song : 0;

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
          a.add(e, e.uri, e.clips, sum, first + e.in * 48L, count, base, !external);
          if (external)
            b.add(
                e,
                e.tracks.music.uri,
                e.tracks.music.edits,
                sum,
                first + (e.in - e.tracks.music.start) * 48L,
                count,
                song,
                true);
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
