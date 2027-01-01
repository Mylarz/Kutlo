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
  float[] energy;
  Wave waveform;
  Uri waveUri;
  boolean analyzing;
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
    android.widget.FrameLayout.LayoutParams old =
        (android.widget.FrameLayout.LayoutParams) pip.getLayoutParams();
    if (old.width != lp.width
        || old.height != lp.height
        || old.leftMargin != lp.leftMargin
        || old.topMargin != lp.topMargin) pip.setLayoutParams(lp);
  }

  class Layer {
    final boolean picture;
    MediaPlayer mp;
    Uri uri;
    int start, length;
    Clips edits;
    String saved = "";
    int lastShift;
    long seekingUntil;

    void setEdits(Clips layout) {
      edits = layout;
      length = layout.length;
      saved = layout.save();
      active = false;
    }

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
      edits = null;
      saved = "";
      seekingUntil = 0;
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
      load(u, offset, "");
    }

    void load(Uri u, int offset, String layout) {
      clear();
      saved = layout;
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
        mp.setOnSeekCompleteListener(
            m -> {
              if (m == mp) seekingUntil = 0;
            });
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
              if (!picture) {
                try {
                  edits = Clips.read(length, saved, Collections.emptySortedSet());
                } catch (IllegalArgumentException ex) {
                  e.toast("Invalid audio cuts. Restored the uncut track.");
                  saved = "";
                  edits = Clips.read(length, "", Collections.emptySortedSet());
                }
                length = edits.length;
                remap();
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
        int local = picture ? TrackTime.source(elapsed, length, looks.speed) : edits.map(elapsed);
        int shift = picture ? 0 : local - elapsed;
        long clock = android.os.SystemClock.elapsedRealtime();
        if (force
            || !active
            || shift != lastShift
            || play && clock >= seekingUntil && Math.abs(mp.getCurrentPosition() - local) > 100) {
          seekingUntil = clock + 500;
          mp.seekTo(local, MediaPlayer.SEEK_CLOSEST);
        }
        lastShift = shift;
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
    waveform = null;
    energy = null;
    analyzing = false;
  }

  static final class Wave {
    final int duration;
    final float[] peaks, levels;
    // The worker publishes completed bins only. UI reads up to this watermark.
    volatile int ready;

    Wave(int ms) {
      duration = ms;
      peaks = new float[Math.min(1800000, (ms - 1) / 2 + 1)];
      levels = new float[Math.min(360000, ms / 10 + 1)];
    }

    float peak(int a, int b) {
      return TrackTime.peak(peaks, ready, duration, a, b);
    }
  }

  static final android.util.LruCache<String, Wave> cache =
      new android.util.LruCache<String, Wave>(16 * 1024 * 1024) {
        protected int sizeOf(String key, Wave wave) {
          return 4 * (wave.peaks.length + wave.levels.length);
        }
      };

  float peak(int begin, int end) {
    Wave wave = waveform;
    if (wave == null) return 0;
    Clips layout = music.uri == null ? e.clips : music.edits;
    if (music.uri != null) {
      begin -= music.start;
      end -= music.start;
    }
    if (layout == null) return wave.peak(begin, end);
    begin = Math.max(0, begin);
    float max = 0;
    while (begin < end && begin < layout.length) {
      int i = layout.index(begin), delta = layout.shift(i), next = Math.min(end, layout.end(i));
      max = Math.max(max, wave.peak(begin + delta, next + delta));
      begin = next;
    }
    return max;
  }

  void remap() {
    energy = null;
    Wave wave = waveform;
    if (wave == null || analyzing) return;
    Clips layout = music.uri == null ? e.clips : music.edits;
    if (layout == null) return;
    energy = new float[Math.min(360000, e.duration / 10 + 1)];
    for (int i = 0; i < energy.length && i * 10 < e.duration; i++) {
      int ms = layout.sourceAt(i * 10, music.uri == null ? 0 : music.start);
      if (ms >= 0 && ms / 10 < wave.levels.length) energy[i] = wave.levels[ms / 10];
    }
    e.timeline.invalidate();
  }

  void wave() {
    int id = ++generation;
    Uri uri = music.uri == null ? e.uri : music.uri;
    if (waveform != null
        && uri.equals(waveUri)
        && !analyzing
        && waveform.ready == waveform.peaks.length) {
      remap();
      e.timeline.invalidate();
      return;
    }
    waveUri = uri;
    waveform = null;
    energy = null;
    analyzing = true;
    e.timeline.invalidate();

    int fallback = music.uri == null ? e.clips.sourceLength : e.duration;
    new Thread(
            () -> {
              try (Mix.Source reader = new Mix.Source()) {
                reader.open(e, uri, 0);
                if (reader.done || id != generation) return;
                int ms = reader.durationMs > 0 ? reader.durationMs : fallback;
                String key = uri.toString() + "#" + ms;
                Wave existing = cache.get(key);
                if (existing != null) {
                  e.runOnUiThread(
                      () -> {
                        if (id == generation) {
                          waveform = existing;
                          analyzing = false;
                          remap();
                        }
                      });
                  return;
                }
                Wave data = new Wave(ms);
                long last = 0;
                while (id == generation && !reader.done) {
                  reader.next(null);
                  if (reader.done || reader.origin >= ms * 1000L) break;
                  TrackTime.analyze(
                      reader.data,
                      reader.info.offset,
                      reader.info.size,
                      reader.channels,
                      reader.rate,
                      false,
                      reader.origin,
                      ms,
                      data.peaks,
                      data.levels);
                  long now = android.os.SystemClock.elapsedRealtime();
                  if (now - last >= 75) {
                    last = now;
                    data.ready =
                        Math.max(data.ready, TrackTime.bin(reader.origin, ms, data.peaks.length));
                    e.runOnUiThread(
                        () -> {
                          if (id == generation) {
                            waveform = data;
                            e.timeline.invalidate();
                          }
                        });
                  }
                }
                if (id != generation) return;
                data.ready = data.peaks.length;
                cache.put(key, data);
                e.runOnUiThread(
                    () -> {
                      if (id == generation) {
                        waveform = data;
                        analyzing = false;
                        remap();
                      }
                    });
              } catch (Exception ex) {
                android.util.Log.w("Kutlo", "Waveform unavailable", ex);
              } finally {
                e.runOnUiThread(
                    () -> {
                      if (id == generation && analyzing) {
                        analyzing = false;
                        e.timeline.invalidate();
                      }
                    });
              }
            },
            "Waveform")
        .start();
  }
}
