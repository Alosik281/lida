package com.iconforge;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Читает APK набора иконок без его установки. */
class IconPack {
    private Resources res;
    private String pkg;
    private final Map<String, String> byComponent = new HashMap<>();
    private final Map<String, String> byPackage = new HashMap<>();

    static IconPack load(Context c, File apk) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getPath(), 0);
        if (info == null) throw new Exception("Это не APK или он повреждён");
        ApplicationInfo ai = info.applicationInfo;
        ai.sourceDir = ai.publicSourceDir = apk.getPath();
        IconPack p = new IconPack();
        p.pkg = info.packageName;
        p.res = pm.getResourcesForApplication(ai);
        p.readFilter();
        if (p.byComponent.isEmpty()) throw new Exception("В APK нет appfilter.xml: это не набор иконок");
        return p;
    }

    private void readFilter() throws Exception {
        int id = res.getIdentifier("appfilter", "xml", pkg);
        if (id != 0) {
            parse(res.getXml(id));
            return;
        }
        try (InputStream in = res.getAssets().open("appfilter.xml")) {
            XmlPullParser x = XmlPullParserFactory.newInstance().newPullParser();
            x.setInput(in, null);
            parse(x);
        }
    }

    private void parse(XmlPullParser x) throws Exception {
        for (int e = x.next(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
            if (e != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
            String comp = x.getAttributeValue(null, "component");
            String name = x.getAttributeValue(null, "drawable");
            if (comp == null || name == null || !comp.startsWith("ComponentInfo{") || !comp.endsWith("}")) continue;
            String key = comp.substring(14, comp.length() - 1);
            int slash = key.indexOf('/');
            if (slash < 0) continue;
            String appPkg = key.substring(0, slash);
            String cls = key.substring(slash + 1);
            if (cls.startsWith(".")) cls = appPkg + cls;
            byComponent.put(appPkg + "/" + cls, name);
            byPackage.put(appPkg, name);
        }
    }

    Bitmap icon(String appPkg, String cls) {
        String name = byComponent.get(appPkg + "/" + cls);
        if (name == null) name = byPackage.get(appPkg);
        return name == null ? null : render(name);
    }

    private Bitmap render(String name) {
        int id = res.getIdentifier(name, "drawable", pkg);
        if (id == 0) id = res.getIdentifier(name, "mipmap", pkg);
        if (id == 0) return null;
        try {
            return toBitmap(res.getDrawable(id, null));
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    static Bitmap toBitmap(Drawable d) {
        Bitmap b = Bitmap.createBitmap(Style.SIZE, Style.SIZE, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, Style.SIZE, Style.SIZE);
        d.draw(new Canvas(b));
        return b;
    }
}
