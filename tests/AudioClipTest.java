package com.zertax.rbxgraphics;

public class AudioClipTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        AudioClip c=new AudioClip(60000,2000,10000,1000,5000);
        check(c.entry(6000,true)==2000 && c.entry(6000,false)==6000);
        check(c.entry(10000,false)==2000);
        check(c.gain(0,2000)==0 && c.gain(500,2500)==0.5f);
        check(c.gain(1000,3000)==1 && c.gain(5500,7500)==0.5f);
        check(c.gain(8000,10000)==0);
        AudioClip plain=new AudioClip(30000,0,0,0,0);
        check(plain.end==30000 && plain.gain(0,0)==1 && plain.gain(29999,29999)==1);
        AudioClip shortClip=new AudioClip(1000,0,0,5000,5000);
        check(shortClip.gain(500,500)==0.1f);
        for (int end : new int[]{1000,2000,7000}) {
            try { new AudioClip(6000,2000,end,0,0); throw new AssertionError(); }
            catch (IllegalArgumentException expected) {}
        }
        EqualPower start=new EqualPower(0,1,1);
        EqualPower end=new EqualPower(1,1,1);
        check(start.outgoing==1 && start.incoming==0);
        check(end.outgoing<1e-6f && end.incoming==1);
        for(int step=0;step<=100;step++){
            float progress=step/100f;
            EqualPower normal=new EqualPower(progress,.4f,.4f);
            check(Math.abs(normal.outgoing*normal.outgoing+normal.incoming*normal.incoming-1)<1e-6);
            EqualPower maxVolume=new EqualPower(progress,1,1);
            check(maxVolume.outgoing+maxVolume.incoming<=1.000001f);
        }
        System.out.println("AudioClip y fundido cruzado: OK");
    }
}
