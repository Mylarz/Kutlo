package studio.pulse;
class Cue {
 String line; int start,end,style,color=-1,size=8;
 float x=.5f,y=.68f,x2=x,y2=y;
 boolean motion;
 Cue(String s,int a,int b){line=s;start=a;end=b;}
 float progress(int t){float u=Math.max(0,Math.min(1,(t-start)/(float)(end-start)));return motion?u*u*(3-2*u):0;}
 String at(int t){
  if(t<start||t>=end)return "";
  if(style!=1)return line;
  String[] words=line.split("\\s+");
  int count=1+(int)((long)(t-start)*words.length/(end-start));
  return String.join(" ",java.util.Arrays.copyOf(words,count));
 }
}
