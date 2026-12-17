package com.zertax.rbxgraphics;

import android.content.Context;
import android.content.pm.PackageManager;

/** Targeted package queries for known Roblox configuration tools. */
final class ExternalTools {
    static final String READ_ONLY = "externalToolsReadOnly";
    private static final String[] FASTSTRAP = {"com.faststrap.client", "com.faststrap.dev"};

    private ExternalTools() { }

    @SuppressWarnings("deprecation")
    static boolean fastStrapInstalled(Context context) {
        PackageManager packages = context.getPackageManager();
        for (String name : FASTSTRAP) {
            try {
                packages.getPackageInfo(name, 0);
                return true;
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        return false;
    }
}
