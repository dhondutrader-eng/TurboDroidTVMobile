package com.turbodroid.tv;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class BloatwareCatalog {

    private static final Set<String> KNOWN_BLOATWARE = new HashSet<String>(Arrays.asList(
            // Android TV / Google TV Bloatware
            "com.google.android.tvrecommendations",
            "com.google.android.videos",
            "com.google.android.music",
            "com.google.android.play.games",
            "com.google.android.tvtutorials",
            "com.google.android.feedback",
            "com.google.android.partnersetup",
            "com.sony.dtv.demomode",
            "com.sony.dtv.promos",
            "com.sony.dtv.discovery",
            "com.sony.dtv.sonyselect",
            "com.tcl.partnercustomizer",
            "com.tcl.appmarket2",
            "com.xiaomi.mitv.tvmanager",
            "com.xiaomi.mitv.shop",
            "com.xiaomi.mitv.updateservice",
            "com.mitv.gallery",
            "com.hisense.tv.customer",
            "com.amazon.avod.thirdpartyclient",
            // Mobile OEM Bloatware & Ads
            "com.facebook.services",
            "com.facebook.system",
            "com.facebook.appmanager",
            "com.miui.msa.global",
            "com.miui.analytics",
            "com.miui.yellowpage",
            "com.miui.bugreport",
            "com.xiaomi.mipicks",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.bixby.wakeup",
            "com.samsung.android.arzone",
            "com.samsung.android.game.gamehome",
            "com.samsung.android.kidsinstaller",
            "com.heytap.market",
            "com.oppo.market",
            "com.coloros.gamespace",
            "com.vivo.appstore",
            "com.vivo.browser",
            "com.huawei.appmarket",
            "com.microsoft.appmanager",
            "com.microsoft.skydrive"
    ));

    private static final Set<String> PROTECTED_CORE = new HashSet<String>(Arrays.asList(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.bluetooth",
            "com.android.keychain",
            "com.android.providers.settings",
            "com.android.providers.tv",
            "com.android.providers.media",
            "com.android.providers.downloads",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.google.android.tv.remote.service",
            "com.google.android.inputmethod.latin",
            "com.android.inputmethod.latin",
            "com.google.android.inputmethod.pinyin"
    ));

    private BloatwareCatalog() {}

    public static boolean isKnownBloatware(String pkg) {
        if (pkg == null) return false;
        if (KNOWN_BLOATWARE.contains(pkg)) return true;
        return pkg.contains(".demomode")
                || pkg.contains(".promos")
                || pkg.contains(".analytics")
                || pkg.contains(".bugreport")
                || pkg.endsWith(".msa.global");
    }

    public static boolean isProtectedCore(String pkg) {
        if (pkg == null) return true;
        return PROTECTED_CORE.contains(pkg)
                || pkg.startsWith("com.android.providers.")
                || pkg.startsWith("com.android.inputmethod.");
    }
}
