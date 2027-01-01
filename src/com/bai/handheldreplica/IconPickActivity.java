package com.bai.handheldreplica;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 透明中转页：从图库挑一张图，存成桌面上某个应用的自定义图标。
 */
public class IconPickActivity extends Activity {

    static final String PREFS = "handheld_replica_prefs";
    private static final int REQ_PICK = 0x2A01;
    private String pkg;
    private boolean forProfile;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent it = getIntent();
        pkg = it == null ? null : it.getStringExtra("pkg");
        forProfile = it != null && "profile".equals(it.getStringExtra("target"));
        try {
            SystemBarsV2.apply(getWindow());
        } catch (Throwable ignore) {
        }
        if (!forProfile && (pkg == null || pkg.length() == 0)) {
            toast("没带应用包名");
            finish();
            return;
        }
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(Intent.createChooser(i, forProfile ? "选一张图当头像" : "选一张图当图标"), REQ_PICK);
        } catch (Throwable t) {
            toast("这台机器没有图库可选");
            finish();
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK) {
            finish();
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) {
            finish();
            return;
        }
        Uri uri = data.getData();
        try {
            File dir = new File(getFilesDir(), "custom_icons");
            if (!dir.exists()) dir.mkdirs();
            File out = forProfile ? new File(getFilesDir(), "profile_avatar.png")
                    : new File(dir, safe(pkg) + ".png");

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream in0 = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in0, null, bounds);
            if (in0 != null) in0.close();
            int sample = 1;
            int max = Math.max(bounds.outWidth, bounds.outHeight);
            while (max / (sample * 2) >= 256) sample *= 2;

            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            InputStream in = getContentResolver().openInputStream(uri);
            Bitmap src = BitmapFactory.decodeStream(in, null, opt);
            if (in != null) in.close();
            if (src == null) {
                toast("这张图读不出来");
                finish();
                return;
            }
            Bitmap scaled;
            if (forProfile) {
                // 头像：居中裁成正方形，避免绘制时拉伸
                int side = Math.min(src.getWidth(), src.getHeight());
                int l = (src.getWidth() - side) / 2, tp = (src.getHeight() - side) / 2;
                Bitmap sq = Bitmap.createBitmap(src, l, tp, side, side);
                scaled = Bitmap.createScaledBitmap(sq, 320, 320, true);
            } else {
                scaled = Bitmap.createScaledBitmap(src, 256, 256, true);
            }
            FileOutputStream fos = new FileOutputStream(out);
            scaled.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();

            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (forProfile) sp.edit().putString("profile_avatar", out.getAbsolutePath()).apply();
            else sp.edit().putString("icon_ov_" + pkg, out.getAbsolutePath()).apply();
            toast(forProfile ? "头像已换" : "图标已换");
        } catch (Throwable t) {
            toast((forProfile ? "换头像失败：" : "换图标失败：") + t.getClass().getSimpleName());
        }
        finish();
    }

    private static String safe(String s) {
        return s.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
