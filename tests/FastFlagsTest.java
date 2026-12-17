package com.zertax.rbxgraphics;

final class FastFlagsTest {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) {
        FastFlags.Review r = FastFlags.inspect(
            "{\"FFlagDebugSkyGray\":true,\"DFIntTextureQualityOverride\":3,"
            + "\"FFlagDebugGraphicsPreferD3D11\":true,\"DFIntTaskSchedulerTargetFps\":120,"
            + "\"FIntDebugForceMSAASamples\":\"bad\"}");
        check(r.usable());
        check(r.flags().get("FFlagDebugSkyGray") == FastFlags.Status.ACCEPTED);
        check(r.flags().get("FFlagDebugGraphicsPreferD3D11") == FastFlags.Status.INCOMPATIBLE);
        check(r.flags().get("DFIntTaskSchedulerTargetFps") == FastFlags.Status.NOT_ALLOWED);
        check(r.flags().get("FIntDebugForceMSAASamples") == FastFlags.Status.BAD_VALUE);
        check(r.json().equals("{\n  \"FFlagDebugSkyGray\": \"True\",\n  \"DFIntTextureQualityOverride\": \"3\"\n}"));
        check(FastFlags.inspect(r.json()).json().equals(r.json()));

        r = FastFlags.inspect("{\"FFlagDebugSkyGray\":true,\"token\":\"private-value\","
            + "\"metadata\":{\"file\":\"/data/user/0/private\"},\"DFFlagDisableDPIScale\":\"content://private\"}");
        check(r.usable());
        check(r.json().equals("{\n  \"FFlagDebugSkyGray\": \"True\"\n}"));
        check(r.flags().get("DFFlagDisableDPIScale") == FastFlags.Status.BAD_VALUE);

        r = FastFlags.inspect("{\"FFlagDebugGraphicsPreferVulkan\":true,\"FFlagDebugGraphicsPreferOpenGL\":\"TRUE\","
            + "\"FIntFRMMinGrassDistance\":20,\"FIntFRMMaxGrassDistance\":10,"
            + "\"DFFlagTextureQualityOverrideEnabled\":false,\"DFIntTextureQualityOverride\":1}");
        for (String key : new String[]{"FFlagDebugGraphicsPreferVulkan","FFlagDebugGraphicsPreferOpenGL",
            "FIntFRMMinGrassDistance","FIntFRMMaxGrassDistance","DFIntTextureQualityOverride"}) {
            check(r.flags().get(key) == FastFlags.Status.CONFLICT);
            check(!r.json().contains(key));
        }
        check(r.usable() && r.json().contains("DFFlagTextureQualityOverrideEnabled"));
        r = FastFlags.inspect("{\"DFIntCSGLevelOfDetailSwitchingDistance\":90,"
            + "\"DFIntCSGLevelOfDetailSwitchingDistanceL34\":40}");
        check(r.flags().get("DFIntCSGLevelOfDetailSwitchingDistance") == FastFlags.Status.CONFLICT);
        check(!r.usable());

        r = FastFlags.inspect("{\"FFlagDebugSkyGray\":true,\"FFlagDebugSkyGra\\u0079\":false}");
        check(r.duplicates().contains("FFlagDebugSkyGray") && !r.usable());
        r = FastFlags.inspect("{\"unknown\":{\"a\":[null],\"a\":{}}}");
        check(r.duplicates().contains("a") && !r.usable());
        for (String input : new String[]{"", "[]", "{fail:true}", "{\"a\":false,}", "{}{}",
             "{\"a\":[1,]}", "{\"a\":012}", "{\"a\":\"bad\\q\"}", "{\"a\":\"\u0001\"}",
             "{\"a\":\"unterminated", "{\"a\":/* comment */ true}"}) {
            r = FastFlags.inspect(input);
            check(r.invalidSyntax && !r.usable() && r.line >= 1 && r.column >= 1);
        }
        for (String raw : new String[]{"null", "true", "[]", "{}", "2147483648", "1.5", "7"}) {
            r = FastFlags.inspect("{\"DFIntTextureQualityOverride\":"+raw+"}");
            check(!r.invalidSyntax && r.flags().get("DFIntTextureQualityOverride") == FastFlags.Status.BAD_VALUE);
        }
        check(FastFlags.inspect("\ufeff {\r\n} ").usable());
        check(FastFlags.inspect("{\"a\":1}").json().equals("{}") && !FastFlags.inspect("{\"a\":1}").usable());
        check(FastFlags.inspect(" ".repeat(FastFlags.MAX_BYTES+1)).tooLarge);
        check(FastFlags.inspect("{\"a\":" + "[".repeat(35) + "0" + "]".repeat(35) + "}").invalidSyntax);
        System.out.println("FastFlags: OK");
    }
}
