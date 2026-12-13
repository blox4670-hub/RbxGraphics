package com.zertax.rbxgraphics;
interface IGraphicsService {
 void destroy() = 16777114;
 String readConfig() = 0;
 String applyConfig(String api, int grassMin, int grassMax, boolean gray, int msaa, int texture, int targetFps, int lod) = 1;
 String restoreConfig(String original) = 2;
 String readFrameData() = 3;
 String readRenderer() = 4;
 String readGraphicsLog() = 5;
 String readPlaybackState() = 6;
}
