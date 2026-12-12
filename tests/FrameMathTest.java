package com.zertax.rbxgraphics;
public class FrameMathTest {
 public static void main(String[] args) {
 String data="16666666\n1 1000000000 3\n1 1033333333 3\n1 1066666666 3\n0 0 0\n1 9223372036854775807 3\n1 1033333333 3";
 FrameMath.Sample s=FrameMath.parse(data);
 if(s==null || Math.abs(s.fps-30)>.01||s.frames!=3)throw new AssertionError();
 if(FrameMath.parse("0 0 0")!=null)throw new AssertionError();
 System.out.println("FrameMath: OK");
 }
}
