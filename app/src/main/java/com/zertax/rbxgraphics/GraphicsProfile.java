package com.zertax.rbxgraphics;

import org.json.JSONException;
import org.json.JSONObject;

/** Shared representation for the graphics controls, the shell bridge and profile export. */
record GraphicsProfile(String api, int minGrass, int maxGrass, boolean gray, int msaa, int texture, int lod) {
    String json() throws JSONException {
        if (!api.equals("auto") && !api.equals("vulkan") && !api.equals("opengl"))
            throw new IllegalArgumentException("API inválida");
        if ((!(minGrass == -1 && maxGrass == -1) && (minGrass < 0 || maxGrass < minGrass || maxGrass > 1000))
                || !(msaa == 0 || msaa == 1 || msaa == 2 || msaa == 4 || msaa == 8) || texture < -1 || texture > 3)
            throw new IllegalArgumentException("Valores inválidos");
        if (lod < 0 || lod > 2) throw new IllegalArgumentException("LOD inválido");

        JSONObject flags = new JSONObject();
        if (!api.equals("auto")) {
            flags.put("FFlagDebugGraphicsPreferVulkan", api.equals("vulkan") ? "True" : "False");
            flags.put("FFlagDebugGraphicsPreferOpenGL", api.equals("opengl") ? "True" : "False");
        }
        if (maxGrass != -1) {
            flags.put("FIntFRMMinGrassDistance", String.valueOf(minGrass));
            flags.put("FIntFRMMaxGrassDistance", String.valueOf(maxGrass));
        }
        if (gray) flags.put("FFlagDebugSkyGray", "True");
        if (msaa > 0) flags.put("FIntDebugForceMSAASamples", String.valueOf(msaa));
        if (texture >= 0) {
            flags.put("DFFlagTextureQualityOverrideEnabled", "True");
            flags.put("DFIntTextureQualityOverride", String.valueOf(texture));
        }
        if (lod != 0) {
            int[] distances = lod == 1 ? new int[]{125,250,375,500} : new int[]{50,100,150,200};
            String[] suffixes = {"", "L12", "L23", "L34"};
            for (int i = 0; i < suffixes.length; i++)
                flags.put("DFIntCSGLevelOfDetailSwitchingDistance" + suffixes[i], distances[i]);
        }
        return flags.toString();
    }
}
