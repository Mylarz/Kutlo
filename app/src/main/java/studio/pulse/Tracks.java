package studio.pulse;

import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.view.*;
import java.nio.*;
import java.util.*;

class Tracks {
  final Editor e;
  final TextureView pip;
  final Looks looks;
  final Layer music = new Layer(false), video = new Layer(true);
  volatile int generation;
  float[] peaks, energy;
  float fraction = .42f, aspect = 1;
  int corner = 1, base = 0, song = 100;

  void volume(int original, int added) {
    if (e.ready) e.player.setVolume(original / 100f, original / 100f);
    if (music.mp != null) music.mp.setVolume(added / 100f, added / 100f);
  }

  Tracks(Editor owner) {
    e = owner;
    pip = new TextureView(e);
    pip.setOpaque(false);
    looks = new Looks(this);
    e.frame.addView(pip, 1, 1);
    pip.setSurfaceTextureListener(
        new TextureView.SurfaceTextureListener() {
          public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
            video.bind();
          }

          public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
            if (video.mp != null) video.mp.setSurface(null);
            return true;
          }

          public void onSurfaceTextureUpdated(SurfaceTexture s) {
            if (looks.special() || e.grade.active(e.pos) || Art.inverted(e.cues, e.pos))
              e.overlay.invalidate();
          }

          public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
        });
    e.frame.addOnLayoutChangeListener((v, a, b, c, d, i, j, k, l) -> layout());
  }

  Rect rect(int w, int h) {
    int width = Math.max(1, Math.round(Math.min(w, h * aspect) * fraction)),
        height = Math.max(1, Math.round(width / aspect));
    int x = corner == 4 ? (w - width) / 2 : (corner % 2) * (w - width),
        y = corner == 4 ? (h - height) / 2 : (corner / 2) * (h - height);
    return new Rect(x, y, x + width, y + height);
  }

  void layout() {
    Rect r = rect(e.frame.getWidth(), e.frame.getHeight());
    android.widget.FrameLayout.LayoutParams lp =
        new android.widget.FrameLayout.LayoutParams(r.width(), r.height());
    lp.leftMargin = r.left;
    lp.topMargin = r.top;
    pip.setLayoutParams(lp);
  }

  class Layer {
    final boolean picture;
    MediaPlayer mp;
    Uri uri;
    int start, length;
    boolean active, prepared;
    float lastRate = 1;

    Layer(boolean b) {
      picture = b;
    }

    void clear() {
      if (mp != null) mp.release();
      mp = null;
      uri = null;
      prepared = active = false;
      length = start = 0;
      if (picture) pip.setAlpha(0f);
      else if (e.ready) e.player.setVolume(1, 1);
    }

    void bind() {
      if (mp != null && pip.isAvailable()) {
        Surface s = new Surface(pip.getSurfaceTexture());
        mp.setSurface(s);
        s.release();
        if (prepared) sync(false, true);
      }
    }

    void load(Uri u, int offset) {
      clear();
      uri = u;
      start = offset;
      if (!picture) {
        e.player.setVolume(base / 100f, base / 100f);
        wave();
      }
      try {
        mp = new MediaPlayer();
        lastRate = 1;
        mp.setDataSource(e, u);
        if (!picture) mp.setVolume(song / 100f, song / 100f);
        if (picture) {
          mp.setVolume(0, 0);
          bind();
        }
        mp.setOnErrorListener(
            (m, a, b) -> {
              if (mp == m) fail();
              return true;
            });
        mp.setOnPreparedListener(
            m -> {
              if (m != mp || !e.ready) return;
              length = m.getDuration();
              if (length <= 0 || picture && m.getVideoHeight() == 0) {
                fail();
                return;
              }
              if (picture) {
                aspect = m.getVideoWidth() / (float) m.getVideoHeight();
                layout();
              }
              prepared = true;
              sync(e.player.isPlaying(), true);
              e.timeline.invalidate();
            });
        mp.prepareAsync();
      } catch (Exception ex) {
        fail();
      }
    }

    void fail() {
      clear();
      e.toast("Track unavailable. Choose another file.");
      if (!picture) wave();
      save();
    }

    void save() {
      e.saveMedia();
      e.timeline.invalidate();
    }

    boolean visible(int t) {
      return TrackTime.contains(t, start, length);
    }

    void sync(boolean play, boolean force) {
      if (!prepared) return;
      boolean now = visible(e.pos);
      if (picture) looks.preview(e.pos, now);
      if (!now || !play) {
        if (mp.isPlaying()) mp.pause();
      }
      if (now) {
        int elapsed = e.pos - start;
        int local = picture ? TrackTime.source(elapsed, length, looks.speed) : elapsed;
        if (force || !active || play && Math.abs(mp.getCurrentPosition() - local) > 180)
          mp.seekTo(local, MediaPlayer.SEEK_CLOSEST);
        if (play && !mp.isPlaying()) mp.start();
        if (play && picture) {
          float rate = TrackTime.rate(elapsed, length, looks.speed);
          if (Math.abs(lastRate - rate) > .04f || looks.speed == 0 && lastRate != 1) {
            try {
              mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(rate));
              lastRate = rate;
            } catch (IllegalArgumentException | IllegalStateException ignored) {
            }
          }
        }
      }
      active = now;
    }
  }

  void sync(boolean play, boolean force) {
    music.sync(play, force);
    video.sync(play, force);
  }

  void clear() {
    generation++;
    music.clear();
    video.clear();
    peaks = energy = null;
  }

  void wave() {
    int id = ++generation;
    peaks = energy = null;
    e.timeline.invalidate();
    Uri source = music.uri == null ? e.uri : music.uri;
    int ms = e.duration, offset = music.uri == null ? 0 : music.start;
    new Thread(
            () -> {
              MediaExtractor x = new MediaExtractor();
              MediaCodec decoder = null;
              try {
                x.setDataSource(e, source, null);
                for (int i = 0; i < x.getTrackCount(); i++) {
                  MediaFormat f = x.getTrackFormat(i);
                  String type = f.getString("mime");
                  if (!type.startsWith("audio/")) continue;
                  x.selectTrack(i);
                  decoder = MediaCodec.createDecoderByType(type);
                  decoder.configure(f, null, null, 0);
                  decoder.start();
                  break;
                }
                if (decoder == null) return;
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean sent = false;
                float[] bins = new float[720], levels = new float[Math.min(360000, ms / 10 + 1)];
                int stalls = 0, rate = 44100, channels = 2;
                while (id == generation && ++stalls < 500) {
                  int k = sent ? -1 : decoder.dequeueInputBuffer(3000);
                  if (k >= 0) {
                    int size = x.readSampleData(decoder.getInputBuffer(k), 0);
                    long time = x.getSampleTime();
                    if (size < 0 || time >= (ms - offset) * 1000L) {
                      decoder.queueInputBuffer(k, 0, 0, 0, 4);
                      sent = true;
                    } else {
                      decoder.queueInputBuffer(k, 0, size, time, 0);
                      x.advance();
                    }
                  }
                  int n = decoder.dequeueOutputBuffer(info, 3000);
                  if (n == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat fmt = decoder.getOutputFormat();
                    rate = fmt.getInteger("sample-rate");
                    channels = fmt.getInteger("channel-count");
                  }
                  if (n >= 0) {
                    stalls = 0;
                    ByteBuffer b = decoder.getOutputBuffer(n).order(ByteOrder.LITTLE_ENDIAN);
                    for (int j = 0; j + 1 < info.size; j += 8) {
                      long us =
                          offset * 1000L
                              + info.presentationTimeUs
                              + j * 500000L / (channels * rate);
                      int tick = (int) (us / 10000);
                      if (tick >= 0 && tick < levels.length) {
                        float sample = b.getShort(info.offset + j) / 32768f;
                        levels[tick] += sample * sample;
                      }
                      int index = TrackTime.bin(us, ms, bins.length);
                      if (index >= 0 && index < bins.length)
                        bins[index] =
                            Math.max(
                                bins[index], Math.abs((int) b.getShort(info.offset + j)) / 32768f);
                    }
                    decoder.releaseOutputBuffer(n, false);
                    if ((info.flags & 4) != 0) break;
                  }
                }
                e.runOnUiThread(
                    () -> {
                      if (id == generation) {
                        energy = levels;
                        peaks = bins;
                        e.timeline.invalidate();
                      }
                    });
              } catch (Exception ignored) {
              } finally {
                if (decoder != null) decoder.release();
                x.release();
              }
            },
            "Waveform")
        .start();
  }
}
