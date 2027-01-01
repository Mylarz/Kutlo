package studio.pulse;

class Timing {
  static void studio() {
    Cue first = new Cue("One & two\nNext", 1200, 2350);
    first.taps = new int[] {1200, 1400, 1600, 2000};
    Cue last = new Cue("Last", 3100, 3500);
    java.util.List<Cue> lines = java.util.Arrays.asList(last, first);
    for (int type : new int[] {1, 2}) {
      String text = Captions.render(lines, 1000, 3300, type);
      java.util.List<Cue> copy =
          Captions.parse("\ufeff" + text.replace("\n", "\r\n"), 1000, 4000, null);
      assert copy.size() == 2
          && copy.get(0).start == 1200
          && copy.get(1).end == 3300
          && copy.get(0).line.equals(first.line);
    }
    assert Captions.parse(Captions.render(lines, 1000, 4000, 3), 1000, 4000, null).get(1).start
        == 3100;
    assert Captions.render(lines, 1000, 4000, 4).startsWith("One");
    assert Captions.parse(Captions.render(lines, 1500, 4000, 5), 1500, 4000, null).size() == 4;
    try {
      Captions.parse("bad --> input", 0, 2000, null);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
    }
    String[] input = {
      "one",
      "one   two",
      "one!",
      "one two",
      "one\ntwo",
      "[time] one",
      "one one",
      "one",
      "oNE",
      "“one”"
    };
    String[] output = {
      "two", "one two", "one", "one\ntwo", "one two", "one", "one", "oneonetwoone", "One", "\"one\""
    };
    for (int i = 0; i < 10; i++) {
      Cue q = new Cue(input[i], 0, 500);
      Captions.rewrite(q, i, "one", i == 7 ? "twoone" : "two");
      assert q.line.equals(output[i]) : q.line;
    }
    Captions.rewrite(first, 3, "", "");
    assert first.timed();
    Captions.rewrite(first, 0, "two", "two more");
    assert first.taps.length == 0;
    java.util.TreeSet<Integer> beats =
        new java.util.TreeSet<>(java.util.Arrays.asList(10, 110, 310, 900));
    int[][] expected = {
      {450, 800},
      {250, 688},
      {310, 650},
      {300, 850},
      {300, 850},
      {300, 450},
      {300, 800},
      {450, 650},
      {300, 1000},
      {250, 750},
      {350, 650}
    };
    for (int i = 0; i < 11; i++) {
      Cue q = new Cue("one two", 300, i == 4 ? 950 : 650);
      q.taps = new int[] {310, 600};
      Captions.timing(
          java.util.Arrays.asList(q, new Cue("three", 850, 1100)),
          i,
          150,
          i == 10 ? 350 : 250,
          1250,
          1800,
          beats);
      assert q.start == expected[i][0] && q.end == expected[i][1] && q.timed()
          : i + " " + q.start + " " + q.end;
    }
    Cue q = new Cue("ONE!", 100, 850);
    q.taps = new int[] {250};
    for (int i = 0; i < 7; i++) {
      java.util.TreeSet<Integer> set =
          Captions.markers(
              beats,
              java.util.Arrays.asList(q),
              new int[] {0, 555, 1000},
              i,
              i == 6 ? 250 : 10,
              100,
              800);
      assert set.contains(10)
          && set.contains(900)
          && set.size() == new int[] {5, 3, 4, 5, 5, 5, 3}[i];
      assert set.contains(new int[] {210, 110, 120, 100, 250, 555, 110}[i]);
    }
    Cue template = new Cue("x", 0, 100);
    template.size = 22;
    for (int i = 0; i < 12; i++) {
      Captions.style(
          q,
          i,
          new String[] {"", "one", "", "70", "12", "0", "", "", "120", "3", "150", "40"}[i],
          template);
      if (i == 0) assert q.size == 22;
      if (i == 1) assert q.highlights.contains(0);
    }
    assert q.highlights.isEmpty()
        && q.opacity == 70
        && q.size == 12
        && q.invert
        && !q.timed()
        && q.leading == 120
        && q.outline == 3
        && q.fadeOut == 150
        && q.y == .4f;
    java.util.List<Cue> review =
        java.util.Arrays.asList(
            new Cue("test words", 0, 120),
            new Cue("test words", 110, 300),
            new Cue("this is a line with well over forty two characters", 2400, 9000));
    for (int i = 0; i < 10; i++)
      assert Captions.review(review, i, "TEST", 50, 10000).size()
              == new int[] {2, 1, 2, 2, 1, 1, 3, 1, 1, 1}[i]
          : i;
    System.out.println("Studio conversions, text, timing, style, markers and review checks passed");
  }

  public static void main(String[] args) {
    studio();
    float maxButton = 0, maxPanel = 0;
    for (int j = 0; j <= 1000; j++) {
      float t = j / 1000f;
      maxButton = Math.max(maxButton, Motion.release(t));
      maxPanel = Math.max(maxPanel, Motion.sheet(t));
    }
    assert Motion.release(0) == 0 && Motion.release(1) == 1;
    assert Motion.sheet(0) == 0 && Motion.sheet(1) == 1;
    assert maxButton > 1.12 && maxButton < 1.2 && maxPanel > 1.02 && maxPanel < 1.06;
    assert !Motion.dismiss(10, 360, 1000) && Motion.dismiss(40, 360, 980);
    assert Motion.dismiss(110, 360, 0) && !Motion.dismiss(110, 360, -910);
    System.out.println("Spring and drag thresholds passed");
    navigationChecks();
    Cue q = new Cue("one two three", 100, 3100);
    assert q.at(99).isEmpty();
    assert q.at(100).equals(q.line);
    assert q.at(3100).isEmpty();
    q.style = 1;
    assert q.at(100).equals("one");
    assert q.at(1099).equals("one");
    assert q.at(1100).equals("one two");
    assert q.at(2100).equals(q.line);
    assert q.at(3099).equals(q.line);
    assert q.progress(1600) == 0;
    q.motion = true;
    assert q.progress(1600) == .5f;
    assert q.progress(100) == 0;
    assert q.progress(3100) == 1;
    for (int i = 101; i < 3100; i++) assert q.progress(i) >= q.progress(i - 1);
    q.taps = new int[] {250, 470, 2200};
    assert q.timed();
    assert q.at(249).equals("");
    assert q.at(250).equals("one");
    assert q.at(469).equals("one");
    assert q.at(470).equals("one two");
    assert q.at(2199).equals("one two");
    assert q.at(2200).equals(q.line);
    assert q.at(3100).equals("");
    q.line = "one\ntwo three";
    assert q.at(470).equals("one\ntwo");
    q.start = 260;
    assert !q.timed();
    assert q.at(260).equals("one");
    q.start = 100;
    q.end = 2200;
    assert !q.timed();
    q.taps = new int[] {250, 250, 1000};
    assert !q.timed();
    q.taps = new int[] {250, 470};
    assert !q.timed();
    q.a = 1f / 3;
    q.b = 2f / 3;
    for (int i = 0; i < 100; i++) {
      int t = q.start + (q.end - q.start) * i / 100;
      assert Math.abs(q.progress(t) - i / 100f) < .001f;
    }
    q.a = q.b = 1;
    assert q.progress((q.start + q.end) / 2) == .875f;
    assert !TrackTime.contains(19, 20, 5);
    assert TrackTime.contains(20, 20, 5);
    assert TrackTime.contains(24, 20, 5);
    assert !TrackTime.contains(25, 20, 5);
    assert TrackTime.outputUs(0, 2000000, 500000) == 1500000;
    assert TrackTime.outputUs(500000, 2000000, 2500000) == 0;
    assert TrackTime.bin(500000, 1000, 720) == 360;
    assert TrackTime.bin(1000000, 1000, 720) == -1;
    assert TrackTime.bin(-1, 1000, 720) == -1;
    for (int mode = 0; mode <= 2; mode++) {
      int last = -1;
      for (int t = 0; t < 4000; t++) {
        int frame = TrackTime.source(t, 4000, mode);
        assert frame >= last && frame < 4000;
        if (mode == 0) assert frame == t;
        last = frame;
      }
      assert TrackTime.source(0, 4000, mode) == 0;
      assert TrackTime.source(4000, 4000, mode) == 3999;
    }
    assert TrackTime.source(2000, 4000, 1) == 1500;
    assert TrackTime.source(2000, 4000, 2) == 2500;
    assert TrackTime.rate(0, 4000, 1) == .5f;
    assert TrackTime.rate(4000, 4000, 1) == 1.5f;
    assert TrackTime.fade(200, 1000, 200) == 0;
    assert TrackTime.fade(550, 1000, 200) == 1;
    assert TrackTime.fade(825, 1000, 200) == .5f;
    assert TrackTime.fade(1000, 1000, 200) == 0;
    assert TrackTime.fade(50, 100, 0) == 1;
    Cue key = new Cue("Test", 100, 1100);
    key.keys.put(300, new float[] {.2f, .3f, 50, 10, 20});
    key.keys.put(900, new float[] {.8f, .7f, 150, 90, 100});
    float[] half = key.pose(600);
    assert Math.abs(half[0] - .5) < .0001 && half[2] == 100 && half[3] == 50 && half[4] == 60;
    assert key.pose(300)[2] == 50;
    assert key.pose(100)[2] == 100 && key.pose(1100)[2] == 100;
    float[] temp = key.pose(900);
    temp[2] = 0;
    assert key.pose(900)[2] == 150;
    key.keys.put(100, new float[] {0, 0, 10, 0, 0});
    assert key.pose(100)[4] == 0;
    Cue line = new Cue("one two\nthree", 1300, 4300);
    line.invert = true;
    Cue.Take take = line.record(100, 6500);
    assert line.at(1500).isEmpty();
    assert !take.hit(99);
    assert take.hit(1220);
    assert line.at(1220).equals("one");
    assert !take.hit(1220);
    assert take.hit(3320);
    assert line.at(3400).equals("one two");
    assert !take.complete();
    take.reset();
    assert line.at(3400).isEmpty();
    assert take.hit(1250);
    assert take.hit(3400);
    assert take.hit(4810);
    assert take.complete();
    assert !take.hit(4900);
    take.commit();
    assert line.invert && line.timed() && line.style == 1;
    assert line.at(1249).equals("");
    assert line.at(1250).equals("one");
    assert line.at(3399).equals("one");
    assert line.at(3400).equals("one two");
    assert line.at(4809).equals("one two");
    assert line.at(4810).equals(line.line);
    assert line.at(5360).isEmpty();
    Cue.Take cancel = line.record(100, 6500);
    assert cancel.hit(2600);
    line.take = null;
    assert line.at(1250).equals("one");
    assert TrackTime.frameCount(1000000, 30) == 30;
    assert TrackTime.frameCount(1000001, 30) == 31;
    assert TrackTime.frameCount(1000, 60) == 1;
    assert TrackTime.permille(1, 300) == 3;
    assert TrackTime.permille(300, 300) == 999;
    long[] frames = {0, 33000, 66000, 127000};
    assert TrackTime.nearest(frames, -100) == 0;
    assert TrackTime.nearest(frames, 33000) == 1;
    assert TrackTime.nearest(frames, 51750) == 2;
    assert TrackTime.nearest(frames, 120000) == 3;
    assert TrackTime.nearest(frames, 140000) == 3;
    Cue moved = new Cue("one two", 1000, 3000);
    moved.style = 1;
    moved.taps = new int[] {1170, 2380};
    moved.keys.put(1100, new float[] {.2f, .3f, 100, 0, 100});
    moved.keys.put(2400, new float[] {.4f, .1f, 130, 45, 65});
    moved.moveTo(4200);
    assert moved.start == 4200 && moved.end == 6200;
    assert moved.timed() && moved.at(4369).isEmpty() && moved.at(4370).equals("one");
    assert moved.keys.firstKey() == 4300 && moved.keys.lastKey() == 5600;
    moved.moveTo(0);
    assert moved.taps[1] == 1380 && moved.keys.lastKey() == 1400;
    moved.trimKeepingTiming(500, 900);
    assert moved.start == 100 && moved.end == 1401 && moved.timed();
    moved.keys.clear();
    moved.trimKeepingTiming(300, 1200);
    assert moved.start == 170 && moved.end == 1381 && moved.timed();
    java.util.List<Cue> even = Cue.lines(" first \r\n \nlast ", 100, 1101, null, null);
    assert even.size() == 2 && even.get(0).line.equals("first");
    assert even.get(0).start == 100 && even.get(0).end == 600;
    assert even.get(1).start == 600 && even.get(1).end == 1101;
    java.util.TreeSet<Integer> beats =
        new java.util.TreeSet<>(java.util.Arrays.asList(10, 200, 600, 850, 1500));
    Cue look = even.get(0);
    look.size = 17;
    look.style = 2;
    look.invert = true;
    java.util.List<Cue> synced = Cue.lines("a\nb", 100, 1100, beats, look);
    assert synced.get(0).start == 200 && synced.get(0).end == 600;
    assert synced.get(1).start == 600 && synced.get(1).end == 850;
    assert synced.get(1).size == 17 && synced.get(1).invert;
    assert Cue.lines("a\nb", 100, 800, beats, null).get(1).end == 800;
    for (String invalid : new String[] {" ", "a\nb\nc", "a\nb"}) {
      try {
        Cue.lines(invalid, 100, invalid.equals("a\nb") ? 650 : 800, beats, null);
        throw new AssertionError();
      } catch (IllegalArgumentException expected) {
      }
    }
    moved.keys.put(500, new float[] {.2f, .3f, 100, 0, 100});
    moved.styleFrom(look);
    assert moved.size == 17 && moved.invert && moved.style == 1 && moved.timed();
    assert moved.taps[1] == 1380
        && moved.start == 170
        && moved.end == 1381
        && moved.keys.containsKey(500);
    java.util.TreeSet<Integer> grid = TrackTime.grid(120, 1250, 0, 1800, 1);
    assert grid.toString().equals("[250, 750, 1250, 1750]");
    assert TrackTime.grid(120, 0, 0, 1000, .5).size() == 4;
    assert TrackTime.grid(120, 0, 0, 1000, 2).size() == 1;
    assert TrackTime.grid(128.5, 0, 0, 600001, 1).last() == 600000;
    for (double invalid : new double[] {0, Double.NaN, Double.POSITIVE_INFINITY, -3, 401}) {
      try {
        TrackTime.grid(invalid, 0, 0, 1000, 1);
        throw new AssertionError();
      } catch (IllegalArgumentException expected) {
      }
    }
    float[] pulse = new float[1500];
    assert TrackTime.detect(pulse, 0, 15000) == null;
    for (int i = 17; i < pulse.length; i += 50) pulse[i] = 1;
    int[] detected = TrackTime.detect(pulse, 0, 15000);
    assert detected[0] == 1200 && detected[1] == 170;
    float[] fractional = new float[9000];
    for (int j = 0; j < 190; j++) fractional[11 + (int) Math.round(j * 6000d / 128.5)] = 1;
    int[] refined = TrackTime.detect(fractional, 0, 90000);
    assert Math.abs(refined[0] - 1285) <= 1 && Math.abs(refined[1] - 110) <= 10
        : java.util.Arrays.toString(refined);
    Cue lyric = new Cue("one two three", 200, 1400);
    assert lyric.align(grid) && lyric.at(750).equals("one two") && lyric.wordStart(2) == 1250;
    assert !lyric.align(new java.util.TreeSet<>()) && lyric.taps[2] == 1250;
    Cue leader = new Cue("anchor", 0, 2000);
    leader.keys.put(500, new float[] {.75f, .6f, 150, 0, 80});
    lyric.parent = leader;
    assert !leader.canParent(lyric) && !leader.canParent(leader);
    assert lyric.pose(500)[2] == 150 && lyric.pose(500)[4] == 80;
    for (int mode = 3; mode <= 4; mode++) {
      int prev = -1;
      for (int t = 0; t <= 1000; t++) {
        int sample = TrackTime.source(t, 1000, mode);
        assert sample >= prev && sample < 1000;
        prev = sample;
      }
      assert prev == 999;
    }
    assert TrackTime.rate(500, 1000, 3) == .25f;
    assert TrackTime.rate(500, 1000, 4) == 1.75f;
    java.util.List<Cue> stamped =
        Cue.lrc("[ar:test]\n[00:02.30]second\n[00:00.5]first\n[00:03.050]", 250, 0, 10000, null);
    assert stamped.size() == 2
        && stamped.get(0).start == 750
        && stamped.get(0).end == 2550
        && stamped.get(1).end == 3300;
    Cue attack = new Cue("one two", 0, 1000);
    assert !attack.alignAudio(new float[101]);
    assert attack.alignAudio(pulse) && attack.taps[0] == 170 && attack.taps[1] == 670;
    assert lyric.follows(leader) && !leader.follows(lyric);
    for (int frame = 0; frame < 48000; frame++) {
      assert TrackTime.pcmIndex(frame, 0, 48000) == frame;
      assert TrackTime.pcmIndex(frame + 1024, 21333, 48000) == frame;
      assert TrackTime.pcmIndex(frame, 0, 44100) == Math.round(frame * 44100d / 48000);
    }
    java.nio.ByteBuffer pcm =
        java.nio.ByteBuffer.allocate(4 + 48000 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    pcm.putShort(4 + 480 * 4 + 2, Short.MIN_VALUE);
    float[] peaks = new float[100], power = new float[100];
    TrackTime.analyze(pcm, 4, 48000 * 4, 2, 48000, false, 10000, 1000, peaks, power);
    assert power[2] == .5f && peaks[2] == 1 && power[1] == 0;
    pcm.putFloat(0, -.75f);
    TrackTime.analyze(pcm, 0, 4, 1, 44100, true, 0, 1000, peaks, power);
    assert peaks[0] == .75f && power[0] == .5625f;
    assert TrackTime.nearestBeat(grid, 1300, 500, 0, 1500) == 750;
    assert TrackTime.nearestBeat(grid, 200, 500, 300, 1500) == 750;
    assert TrackTime.nearestBeat(grid, 200, 500, 800, 1200) == -1;
    Cue child = new Cue("child", 0, 2000);
    child.parent = leader;
    child.x = leader.x + .2f;
    child.y = leader.y;
    leader.keys.put(500, new float[] {.5f, .5f, 150, 90, 100});
    for (int width : new int[] {1080, 1920}) {
      int height = 3000 - width;
      float[] pose = child.pose(500, width, height);
      assert Math.abs(pose[0] - .5) < .00001;
      assert Math.abs((pose[1] - .5) * height - .3 * width) < .001;
      float[] drag = child.dragDelta(500, 0, 150, width, height);
      assert Math.abs(drag[0] - 100) < .001 && Math.abs(drag[1]) < .001;
    }
    for (int bpm = 60; bpm <= 200; bpm++) {
      for (double offset : new double[] {0, 17.33}) {
        float[] pattern = new float[3000];
        for (double beat = offset; beat < 2999; beat += 6000d / bpm)
          pattern[(int) Math.round(beat)] = 1;
        int[] estimate = TrackTime.detect(pattern, 0, 30000);
        assert estimate != null && Math.abs(estimate[0] - 10 * bpm) <= 2
            : bpm + " BPM at " + offset;
      }
    }
    for (String type :
        new String[] {"audio/mpeg", "audio/raw", "audio/flac", "audio/opus", "audio/vorbis"}) {
      assert !TrackTime.copyAudio(type, false, true, 0, 100);
      assert !TrackTime.copyAudio(type, false, false, 0, 100);
    }
    assert TrackTime.copyAudio("audio/mp4a-latm", false, true, 0, 100);
    assert !TrackTime.copyAudio("audio/mp4a-latm", true, true, 0, 100);
    assert !TrackTime.copyAudio("audio/mp4a-latm", false, true, 45, 75);
    java.nio.ByteBuffer sample =
        java.nio.ByteBuffer.allocate(6).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    assert TrackTime.sample16(sample, 0, 1, false) == -32768;
    sample.put(0, (byte) 128);
    assert TrackTime.sample16(sample, 0, 1, false) == 0;
    for (int bytes = 2; bytes <= 4; bytes++) {
      sample.putShort(bytes - 1, (short) -16384);
      assert TrackTime.sample16(sample, 1, bytes, false) == -16384;
    }
    sample.putFloat(0, 1f);
    assert TrackTime.sample16(sample, 0, 4, true) == 32767;
    sample.putFloat(0, -.5f);
    assert TrackTime.sample16(sample, 0, 4, true) == -16384;
    for (int resolution = 0; resolution < 3; resolution++)
      for (int rate = 0; rate < 4; rate++) {
        int previous = 0;
        for (int quality = 0; quality < 3; quality++) {
          TrackTime.Export cfg =
              new TrackTime.Export(2160, 3840, resolution, rate, quality, true, false);
          assert cfg.width == new int[] {720, 1080, 2160}[resolution];
          assert cfg.height == new int[] {1280, 1920, 3840}[resolution];
          assert cfg.fps == (resolution == 2 && rate == 3 ? 30 : TrackTime.Export.FPS[rate]);
          assert cfg.bitrate > previous && cfg.estimateMB(180000) > 0;
          previous = cfg.bitrate;
        }
      }
    TrackTime.Export fallback = new TrackTime.Export(1280, 720, 0, 2, 1, true, true);
    assert fallback.compatibility && fallback.mute && fallback.estimateMB(8000) == 5;
    try {
      new TrackTime.Export(3840, 2160, 2, 2, 1, false, true);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
    }
    Cue anton = new Cue("", 0, 1);
    assert anton.font.isEmpty() && !anton.upper && !anton.invert && anton.opacity == 100;
    anton.font = "Anton";
    anton.upper = anton.invert = true;
    anton.opacity = 70;
    anton.fadeIn = 150;
    anton.fadeOut = 180;
    anton.scaleIn = 90;
    anton.scaleOut = 110;
    anton.overlap = 100;
    anton.outline = 4;
    anton.leading = 120;
    anton.align = -1;
    anton.shadow = 22;
    Cue lyricSample = new Cue("one two three", 100, 1100);
    lyricSample.preset(anton);
    assert lyricSample.offset(200, 100) == -50 && lyricSample.lineStep() == 1.2f;
    assert lyricSample.outline == 4 && lyricSample.shadow == 22;
    assert lyricSample.display(lyricSample.line).equals("ONE TWO THREE")
        && lyricSample.font.equals("Anton")
        && lyricSample.invert;
    assert lyricSample.pose(100)[4] == 0 && lyricSample.pose(100)[2] == 90;
    assert Math.abs(lyricSample.pose(175)[4] - 35) < .01;
    assert lyricSample.pose(600)[4] == 70 && lyricSample.pose(600)[2] == 100;
    assert Math.abs(lyricSample.pose(1010)[4] - 35) < .01 && lyricSample.pose(1010)[2] > 108;
    assert lyricSample.pose(1100)[4] == 0 && lyricSample.pose(1100)[2] == 110;
    lyricSample.taps = new int[] {100, 400, 850};
    lyricSample.keys.put(600, new float[] {.5f, .5f, 120, 0, 50});
    assert lyricSample.pose(600)[4] == 35;
    java.util.ArrayList<Cue> parts = lyricSample.wordLayers(null);
    assert parts.size() == 3
        && parts.get(0).end == 500
        && parts.get(1).start == 400
        && parts.get(2).end == 1100;
    assert parts.get(0).opacity == 70 && parts.get(0).upper;
    lyricSample.retime(2000, 4000);
    assert lyricSample.start == 2000
        && lyricSample.end == 4000
        && lyricSample.taps[1] == 2600
        && lyricSample.keys.containsKey(3000);
    lyricSample.retime(0, 80);
    assert lyricSample.timed() && Math.abs(lyricSample.pose(36)[4] - 35) < 6;
    Cue peaksTest = new Cue("a b", 0, 1000);
    peaksTest.preset(anton);
    float[] synthetic = new float[101];
    synthetic[2] = 1;
    synthetic[51] = 1;
    java.util.List<Cue> timedParts = peaksTest.wordLayers(synthetic);
    assert timedParts.get(0).start == 20
        && timedParts.get(0).end == 610
        && timedParts.get(1).start == 510;
    assert peaksTest.taps.length == 0;
    System.out.println("Preset, fade, growth, word split and retiming tests passed");
    checkAudio();
    Clips original = Clips.read(10000, "", new java.util.TreeSet<>());
    Clips split = original.split(2000).split(5000);
    assert !split.changed && split.size() == 3 && split.index(1999) == 0 && split.index(2000) == 1;
    Clips deleted = split.remove(1);
    assert deleted.length == 7000 && deleted.map(1999) == 1999 && deleted.map(2000) == 5000;
    assert deleted.mapUs(2000333) == 5000333 && deleted.map(6999) == 9999;
    assert original.length == 10000 && original.size() == 1;
    Clips beatSections =
        deleted.beatCut(
            1,
            new java.util.TreeSet<>(
                java.util.Arrays.asList(0, 1000, 2010, 2200, 2220, 6000, 6999)));
    assert beatSections.size() == 4
        && beatSections.start[2] == 2200
        && beatSections.start[3] == 6000;
    for (int t = 0; t < deleted.length; t++) assert beatSections.map(t) == deleted.map(t);
    Clips trimStart = deleted.trim(2100, true), trimEnd = deleted.trim(2100, false);
    assert trimStart.map(1999) == 1999 && trimStart.map(2000) == 5100 && trimStart.length == 6900;
    assert trimEnd.map(2099) == 5099 && trimEnd.length == 2100;
    try {
      deleted.trim(2010, false);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
    }
    Clips duplicate = deleted.copy(0);
    assert duplicate.map(2000) == 0 && duplicate.map(4000) == 5000 && duplicate.length == 9000;
    Clips rearranged = deleted.swap(0, 1);
    assert rearranged.map(0) == 5000 && rearranged.map(4999) == 9999 && rearranged.map(5000) == 0;
    assert split.join(1).join(1).save().equals(original.save());
    assert Clips.read(10000, "", new java.util.TreeSet<>(java.util.Arrays.asList(2000, 5000)))
        .save()
        .equals(split.save());
    assert Clips.ripple(8000, 2000, 5000) == 5000 && Clips.ripple(3500, 2000, 5000) == 2000;
    try {
      deleted.join(1);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
    }
    try {
      original.remove(0);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
    }
    for (String invalid : new String[] {"0,0", "0,10001", "0,35,100", "-1,2"}) {
      try {
        Clips.read(10000, invalid, java.util.Collections.emptySortedSet());
        throw new AssertionError();
      } catch (IllegalArgumentException expected) {
      }
    }
    for (Clips layout : new Clips[] {original, split, deleted, duplicate, rearranged}) {
      Clips roundTrip = Clips.read(10000, layout.save(), java.util.Collections.emptySortedSet());
      for (int t = 0; t < layout.length; t++) {
        assert roundTrip.map(t) == layout.map(t) && layout.map(t) >= 0 && layout.map(t) < 10000;
        assert layout.mapUs(t * 1000L + 999) == layout.map(t) * 1000L + 999;
      }
    }
    float[] fine = new float[90000];
    fine[71001] = .9f;
    assert TrackTime.peak(fine, 70000, 180000, 142000, 142100) == 0;
    assert TrackTime.peak(fine, 90000, 180000, 142000, 142100) == .9f;
    assert TrackTime.peak(fine, 90000, 180000, 142002, 142004) == .9f;
    assert TrackTime.peak(fine, 90000, 180000, 142004, 142006) == 0;
    System.out.println("Clip mapping, project round-trip and waveform tests passed");
    System.out.println("Timing checks passed including 282 tempo cases");
  }

  static void checkAudio() {
    // Synthetic 48 kHz stereo frame IDs. No codec or real audio required.
    Clips audio =
        Clips.read(1900, "", java.util.Collections.emptySortedSet()).split(373).split(891);
    assert !audio.changed;
    Clips tailCut = audio.remove(2);
    assert tailCut.changed && tailCut.length == 891;
    Clips song = audio.remove(1);
    assert song.sourceAt(102, 103) == -1 && song.sourceAt(103, 103) == 0;
    assert song.sourceAt(475, 103) == 372 && song.sourceAt(476, 103) == 891;
    assert song.sourceAt(103 + song.length, 103) == -1;
    assert song.framesUntilCut(373 * 48 - 3, 1024) == 3;
    assert song.framesUntilCut(song.length * 48, 1024) == 0;
    java.util.Random rand = new java.util.Random(158);
    for (int pass = 0; pass < 150; pass++) {
      int outLen = 500 + rand.nextInt(2400),
          cut1 = 50 + rand.nextInt(outLen - 250),
          cut2 = cut1 + 50 + rand.nextInt(outLen - cut1 - 100);
      Clips chunks =
          Clips.read(outLen, "", java.util.Collections.emptySortedSet()).split(cut1).split(cut2);
      int[] ids;
      switch (pass % 3) {
        case 0:
          chunks = chunks.remove(1);
          ids = new int[] {0, 2};
          break;
        case 1:
          chunks = chunks.swap(0, 2);
          ids = new int[] {2, 1, 0};
          break;
        default:
          chunks = chunks.copy(1);
          ids = new int[] {0, 1, 1, 2};
      }
      int[] boundaries = {0, cut1, cut2, outLen};
      int cursor = 0;
      int[] expected = new int[chunks.length * 48];
      for (int part : ids)
        for (int j = boundaries[part] * 48; j < boundaries[part + 1] * 48; j++)
          expected[cursor++] = j;
      assert cursor == expected.length;
      chunks = Clips.read(outLen, chunks.save(), java.util.Collections.emptySortedSet());
      for (int block = 0; block < cursor; block += 1024) {
        int frame = block, end = Math.min(cursor, block + 1024);
        while (frame < end) {
          int take = chunks.framesUntilCut(frame, end - frame);
          assert take > 0;
          int source = frame + chunks.shift(chunks.index(frame / 48)) * 48;
          for (int k = 0; k < take; k++) assert expected[frame + k] == source + k;
          frame += take;
        }
      }
    }
    System.out.println("150 audio layouts passed including unaligned cuts at 48 kHz");
  }

  static void navigationChecks() {
    for (int fps : new int[] {24, 25, 30, 50, 60, 120}) {
      int t = 0;
      for (int i = 1; i <= fps * 60; i++) {
        int next = TrackTime.step(t, 1, 100000, fps);
        assert next > t && TrackTime.step(next, -1, 100000, fps) == t;
        t = next;
      }
      assert t == 60000;
      assert TrackTime.step(0, -1, 1000, fps) == 0 && TrackTime.step(999, 1, 1000, fps) == 999;
    }
    assert TrackTime.parseClock("01:23.450", 90000) == 83450;
    assert TrackTime.parseClock("83.45", 90000) == 83450;
    assert TrackTime.parseClock("00:00.001", 10) == 1;
    for (String invalid :
        new String[] {
          "00:60", "01:", ":", "-1", "1.0001", "2:0:1", "NaN", "90", "1:30", "99999999"
        }) assert TrackTime.parseClock(invalid, 90000) == -1;
    Cue sourceCue = new Cue("a b", 100, 1100);
    sourceCue.style = 1;
    sourceCue.taps = new int[] {150, 600};
    sourceCue.keys.put(600, new float[] {.42f, .5f, 120, 0, 85});
    Cue shortened = sourceCue.duplicateAt(2000, 2500);
    assert shortened.timed() && shortened.taps[0] == 2025 && shortened.taps[1] == 2250;
    assert shortened.at(2249).equals("a") && shortened.at(2250).equals("a b");
    shortened.keys.get(2250)[0] = 0;
    assert sourceCue.keys.get(600)[0] == .42f && sourceCue.taps[0] == 150;
    System.out.println("Frame steps, exact timestamps and independent caption timing passed");
  }
}
