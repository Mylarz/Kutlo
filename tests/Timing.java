package studio.pulse;

class Timing {
  public static void main(String[] args) {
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
    System.out.println("Timing checks passed");
  }
}
