package studio.pulse;
class Timing {
 public static void main(String[] args) {
  Cue q=new Cue("one two three",100,3100);
  assert q.at(99).isEmpty();
  assert q.at(100).equals(q.line);
  assert q.at(3100).isEmpty();
  q.style=1;
  assert q.at(100).equals("one");
  assert q.at(1099).equals("one");
  assert q.at(1100).equals("one two");
  assert q.at(2100).equals(q.line);
  assert q.at(3099).equals(q.line);
  assert q.progress(1600)==0;
  q.motion=true;
  assert q.progress(1600)==.5f;
  assert q.progress(100)==0;
  assert q.progress(3100)==1;
  for(int i=101;i<3100;i++)assert q.progress(i)>=q.progress(i-1);
  System.out.println("Timing checks passed");
 }
}
