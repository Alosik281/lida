package com.iconforge;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class MainActivity extends Activity {
    private static class App {
        String label, pkg, cls;
        Bitmap original, fromPack;
    }

    private final List<App> apps = new ArrayList<>();
    private Style style = new Style();
    private TextView status;
    private GridView grid;
    private SeekBar corner, glyph, glass, red, green, blue;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(24, 24, 24, 24);

        button(root, "Загрузить APK с иконками", v -> {
            if (busy) return;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, 1);
        });
        status = new TextView(this);
        status.setText("Выберите APK набора иконок");
        root.addView(status);

        corner = slider(root, "Скругление", 50, 25);
        glyph = slider(root, "Размер значка (новые)", 100, 62);
        glass = slider(root, "Liquid glass", 100, 0);
        red = slider(root, "Фон: красный", 255, 68);
        green = slider(root, "Фон: зелёный", 255, 74);
        blue = slider(root, "Фон: синий", 255, 102);

        button(root, "Сохранить все PNG в галерею", v -> saveAll());

        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(24);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, pos, id) -> pin(apps.get(pos)));
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void button(LinearLayout root, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(l);
        root.addView(b);
    }

    private SeekBar slider(LinearLayout root, String name, int max, int value) {
        LinearLayout row = new LinearLayout(this);
        TextView t = new TextView(this);
        t.setText(name);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 2));
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int p, boolean user) {
                if (user) applySliders();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        row.addView(s, new LinearLayout.LayoutParams(0, -2, 3));
        root.addView(row);
        return s;
    }

    private void applySliders() {
        style.corner = corner.getProgress() / 100f;
        style.glyph = Math.max(10, glyph.getProgress()) / 100f;
        style.glass = glass.getProgress() / 100f;
        style.background = Color.rgb(red.getProgress(), green.getProgress(), blue.getProgress());
        adapter.notifyDataSetChanged();
    }

    private Bitmap result(App a) {
        return style.finish(a.fromPack != null ? a.fromPack : style.generate(a.original));
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        if (request != 1 || code != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        busy = true;
        status.setText("Читаю набор…");
        new Thread(() -> {
            try {
                File apk = new File(getCacheDir(), "pack.apk");
                apk.delete();
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    Files.copy(in, apk.toPath());
                }
                apk.setReadOnly();
                IconPack pack = IconPack.load(this, apk);

                PackageManager pm = getPackageManager();
                Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<App> found = new ArrayList<>();
                List<Bitmap> samples = new ArrayList<>();
                for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
                    App a = new App();
                    a.pkg = r.activityInfo.packageName;
                    a.cls = r.activityInfo.name;
                    a.label = r.loadLabel(pm).toString();
                    a.original = IconPack.toBitmap(r.loadIcon(pm));
                    a.fromPack = pack.icon(a.pkg, a.cls);
                    if (a.fromPack != null) samples.add(a.fromPack);
                    found.add(a);
                }
                found.sort(Comparator.comparing(a -> a.label.toLowerCase()));
                Style s = Style.analyze(samples);
                runOnUiThread(() -> {
                    busy = false;
                    style = s;
                    corner.setProgress(Math.round(s.corner * 100));
                    red.setProgress(Color.red(s.background));
                    green.setProgress(Color.green(s.background));
                    blue.setProgress(Color.blue(s.background));
                    apps.clear();
                    apps.addAll(found);
                    applySliders();
                    status.setText("Из набора: " + samples.size() + ", нарисовано: "
                            + (found.size() - samples.size()) + ". Нажмите на иконку, чтобы добавить на экран.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    busy = false;
                    status.setText("Ошибка: " + e.getMessage());
                });
            }
        }).start();
    }

    private void pin(App a) {
        ShortcutManager m = getSystemService(ShortcutManager.class);
        if (!m.isRequestPinShortcutSupported()) {
            status.setText("Ваш лаунчер не поддерживает ярлыки");
            return;
        }
        Intent open = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(a.pkg, a.cls);
        ShortcutInfo info = new ShortcutInfo.Builder(this, a.pkg + "/" + a.cls + System.currentTimeMillis())
                .setShortLabel(a.label)
                .setIcon(Icon.createWithBitmap(result(a)))
                .setIntent(open)
                .build();
        m.requestPinShortcut(info, null);
    }

    private void saveAll() {
        if (apps.isEmpty() || busy) return;
        busy = true;
        List<App> copy = new ArrayList<>(apps);
        status.setText("Сохраняю…");
        new Thread(() -> {
            int saved = 0;
            for (App a : copy) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, a.pkg + ".png");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/IconForge");
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) continue;
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (result(a).compress(Bitmap.CompressFormat.PNG, 100, out)) saved++;
                } catch (IOException e) {
                    getContentResolver().delete(uri, null, null);
                }
            }
            int total = saved;
            runOnUiThread(() -> {
                busy = false;
                status.setText("Сохранено в Pictures/IconForge: " + total);
            });
        }).start();
    }

    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return apps.size(); }
        public Object getItem(int i) { return apps.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            TextView t = old != null ? (TextView) old : new TextView(MainActivity.this);
            App a = apps.get(i);
            android.graphics.drawable.BitmapDrawable d =
                    new android.graphics.drawable.BitmapDrawable(getResources(), result(a));
            d.setBounds(0, 0, 144, 144);
            t.setCompoundDrawables(null, d, null, null);
            t.setText(a.label);
            t.setMaxLines(1);
            t.setGravity(Gravity.CENTER_HORIZONTAL);
            return t;
        }
    };
}
