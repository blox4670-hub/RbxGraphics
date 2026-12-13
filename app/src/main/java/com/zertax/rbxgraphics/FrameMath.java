package com.zertax.rbxgraphics;
import java.util.TreeSet;
public final class FrameMath {
 public static final class Sample {
  public final double fps, ms; public final long latest; public final int frames;
  Sample(double fps,double ms,long latest,int frames){this.fps=fps;this.ms=ms;this.latest=latest;this.frames=frames;}
 }
 // SurfaceFlinger presentation timestamps and System.nanoTime use CLOCK_MONOTONIC.
 static boolean fresh(Sample sample,long previous,long now){
  return sample!=null && sample.latest>previous && sample.latest<=now && now-sample.latest<3000000000L;
 }
 static TreeSet<Long> timestamps(String raw) {
  TreeSet<Long> stamps=new TreeSet<>();
  if(raw==null)return stamps;
  for(String row:raw.split("\\R")){
   String[] p=row.trim().split("\\s+"); if(p.length!=3)continue;
   try{long t=Long.parseLong(p[1]); if(t>0 && t<9_000_000_000_000_000_000L)stamps.add(t);}catch(NumberFormatException ignored){}
  }
  return stamps;
 }
 public static Sample parse(String raw){
  TreeSet<Long> stamps=timestamps(raw);
  while(stamps.size()>25)stamps.pollFirst();
  if(stamps.size()<2)return null;
  double ms=(stamps.last()-stamps.first())/1e6/(stamps.size()-1);
  return ms>0?new Sample(1000/ms,ms,stamps.last(),stamps.size()):null;
 }
}
