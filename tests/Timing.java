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
    System.out.println("Timing checks passed");
  }
}
