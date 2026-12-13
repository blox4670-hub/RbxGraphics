package com.zertax.rbxgraphics;

import java.util.*;

final class Benchmark {
    private final long goal;
    private long previous, elapsed;
    private String pid;
    final List<Double> frames = new ArrayList<>();
    final List<Double> graph = new ArrayList<>();
    boolean standard, manual;
    int skipped;
    private long nextBoundary=1_000_000_000L;
    private int bucketFrames;
    private long bucketTime;
    private float peak = Float.NaN;
    private long minRam = Long.MAX_VALUE;

    Benchmark(int seconds) {
        if (seconds != 30 && seconds != 60 && seconds != 120) throw new IllegalArgumentException();
        goal = seconds * 1_000_000_000L;
    }
    int seconds() { return (int)(elapsed / 1_000_000_000L); }
    boolean done() { return elapsed >= goal; }

    // Require overlap between successive SurfaceFlinger snapshots. Missing frames
    // or an excluded interval must never become one very long frame.
    boolean sample(String state, String raw, long now, Float temp, long ramMiB) {
        if (!state.matches("[0-9]+ (GAME|MANUAL)")) {
            previous = 0;
            return false;
        }
        String current = state.split(" ")[0];
        if (pid != null && !pid.equals(current)) throw new IllegalStateException("PID");
        pid = current;
        TreeSet<Long> stamps = FrameMath.timestamps(raw);
        stamps.tailSet(now, false).clear();
        if (stamps.isEmpty() || now-stamps.last() >= 3_000_000_000L) {
            previous = 0;
            return false;
        }
        if (!stamps.contains(previous)) {
            if(previous!=0)skipped++;
            previous = stamps.last();
            return false;
        }
        int before = frames.size();
        for (long stamp : stamps.tailSet(previous,false)) {
            long delta = stamp - previous;
            previous = stamp;
            frames.add(delta / 1e6);
            elapsed += delta;
            bucketFrames++;
            bucketTime += delta;
            if (elapsed >= nextBoundary) {
                nextBoundary=(elapsed/1_000_000_000L+1)*1_000_000_000L;
                graph.add(bucketFrames * 1e9 / bucketTime);
                bucketFrames = 0;
                bucketTime = 0;
            }
            if (done()) break;
        }
        if (before == frames.size()) return false;
        if(state.endsWith(" MANUAL"))manual=true;
        if (temp != null) peak = Float.isNaN(peak) ? temp : Math.max(peak,temp);
        if (ramMiB >= 0) minRam = Math.min(minRam,ramMiB);
        return true;
    }

    static double low(List<Double> sorted,int divisor) {
        int n = (sorted.size()+divisor-1)/divisor;
        double sum = 0;
        for (int i=sorted.size()-n; i<sorted.size(); i++) sum += sorted.get(i);
        return 1000*n/sum;
    }

    static final String HEADER = "unix_ms,duration_s,frames,avg_fps,min_fps,max_fps,low_1,low_0_1,mean_ms,stutters,battery_peak_C,min_available_MiB";
    String result(long date) {
        if (!done()) throw new IllegalStateException();
        List<Double> sorted = new ArrayList<>(frames);
        Collections.sort(sorted);
        double threshold = Math.max(33.333333,2*sorted.get(sorted.size()/2));
        int stalls = 0;
        for (double ms : sorted) if (ms > threshold) stalls++;
        return String.format(Locale.ROOT,"%d,%.3f,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.3f,%d,%s,%s",
            date,elapsed/1e9,frames.size(),frames.size()*1e9/elapsed,Collections.min(graph),
            Collections.max(graph),low(sorted,100),low(sorted,1000),elapsed/1e6/frames.size(),stalls,
            Float.isNaN(peak)?"":Float.toString(peak),minRam==Long.MAX_VALUE?"":Long.toString(minRam));
    }
}
