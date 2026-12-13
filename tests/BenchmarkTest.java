package com.zertax.rbxgraphics;

import java.util.*;

public final class BenchmarkTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    static String row(long ns) { return "1 "+ns+" 3\n"; }

    public static void main(String[] args) {
        List<Double> values = new ArrayList<>(Collections.nCopies(999,10.0));
        values.add(110.0);
        check(Benchmark.low(values,100)==50);
        check(Math.abs(Benchmark.low(values,1000)-1000.0/110)<0.0001);
        for (int duration : new int[]{30,60,120}) {
            Benchmark b = new Benchmark(duration);
            long t=1_000_000_000L;
            for (String ignored : new String[]{"AWAY","UNKNOWN","3 OPEN","3 LOADING","3 TRANSFER","3 MENU","3 RETURN"}) {
                check(!b.sample("3 GAME",row(t),t,null,-1));
                check(!b.sample(ignored,row(t)+row(t+10),t+10,44f,10));
                t+=1_000_000_000L;
            }
            check(!b.sample("3 GAME",row(t),t,null,-1));
            t+=500_000_000L;
            check(!b.sample("3 GAME",row(t),t,null,-1)); // no overlap
            for(int i=0;i<duration;i++) {
                StringBuilder raw=new StringBuilder(row(t));
                for(int f=0;f<50;f++)raw.append(row(t+=20_000_000L));
                raw.append(row(t)).append(row(t+10));
                check(b.sample("3 GAME",raw.toString(),t,35f,1024));
                check(!b.sample("3 GAME",raw.toString(),t,40f,100));
            }
            check(b.done() && b.graph.size()==duration && b.frames.size()==50*duration);
            check(b.result(1).endsWith(",50.00,50.00,50.00,50.00,50.00,20.000,0,35.0,1024"));
        }
        // 1,980 intervals in exactly 30 s. The slowest 20 total 600 ms,
        // the slowest two total 150 ms. Check exported precision in a comma locale.
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        Benchmark mixed=new Benchmark(30);
        long stamp=1_000_000_000L;
        mixed.sample("8 GAME",row(stamp),stamp,34f,1024);
        for(int i=0;i<1980;i++){
            String prior=row(stamp);
            stamp+=(i<2?75L:i<20?25L:15L)*1_000_000L;
            mixed.sample("8 GAME",prior+row(stamp),stamp,34f,1024);
        }
        String[] valuesCsv=mixed.result(5).split(",",-1);
        check(valuesCsv.length==12 && valuesCsv[3].equals("66.00"));
        check(valuesCsv[6].equals("33.33") && valuesCsv[7].equals("13.33"));
        check(valuesCsv[8].equals("15.152") && valuesCsv[9].equals("2"));
        Benchmark jitter=new Benchmark(30);
        long vsync=1_000_000_000L;
        jitter.sample("7 MANUAL",row(vsync),vsync,null,-1);
        for(int i=0;!jitter.done();i++){
            String prev=row(vsync);
            vsync+=(i%2==0?8_000_000:8_666_667);
            jitter.sample("7 MANUAL",prev+row(vsync),vsync,null,-1);
        }
        check(jitter.manual && jitter.result(1).contains(",120.00,120.00,120.00,"));
        Benchmark uneven=new Benchmark(30);
        long t=1_000_000_000L;
        uneven.sample("1 GAME",row(t),t,null,-1);
        while(!uneven.done()){
            String raw=row(t);
            t+=uneven.frames.isEmpty()?100_000_000L:20_000_000L;
            uneven.sample("1 GAME",raw+row(t),t,null,-1);
        }
        check(uneven.result(1).endsWith(",1,,"));
        check(uneven.result(1).contains(",46.00,50.00,"));
    }
}
