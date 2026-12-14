package com.ahheng.latt2d.demo.util.android;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

// 游戏截图基础设施:拼图(标题 + 副标题 + 游戏区域 + 页脚)与落地(相册 Pictures/Latt2D 优先,旧系统代申请权限,拒绝落私有目录)
// 宿主页在 onCreate 构造(内部要注册权限回调),菜单动作里 compose + save 两步走
public class ShotSaver implements UiMod, MResMod {

    private final UiPage page; // 宿主页
    private ActivityResultLauncher<String> permissionLauncher; // 旧系统的存储权限代申请(register 后可用)
    private boolean registered; // 是否已注册(防重复)
    private Bitmap pendingShot; // 等权限回调的截图
    private String pendingName; // 对应的文件名

    public ShotSaver(UiPage page) {
        this.page = page;
        permissionLauncher = null;
    }

    // 注册权限回调(宿主页 onCreate 里调;构造期宿主还没挂上,注册只能在挂载后做)
    public void register() {
        if (registered) {
            return;
        }
        registered = true;
        permissionLauncher = page.getActivity().registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    saveToGallery(pendingShot, pendingName);
                } else {
                    saveToPrivate(pendingShot, pendingName);
                }
                pendingShot = null;
            });
    }

    @Override
    public Context getContext() {
        return page; // UiPage 自己就是 Context
    }

    // 拼图:标题 + 副标题 + 游戏区域 + 页脚
    public Bitmap compose(View board, String title, String subtitle) {
        return compose(board, title, subtitle, null, null);
    }

    // 带钩子版:棋盘绘制前后页面可临时改绘制状态(比如隐藏选择框)
    public Bitmap compose(View board, String title, String subtitle, Runnable beforeBoard, Runnable afterBoard) {
        if (board == null || board.getWidth() == 0) {
            return null;
        }
        var margin = dp2px(8); // 标题、副标题、棋盘、页脚共享的外边距
        var titleSize = dp2px(22);
        var subSize = dp2px(13);
        var footSize = dp2px(11);
        var titleH = dp2px(30);
        var subH = dp2px(22);
        var boardW = board.getWidth();
        var boardH = board.getHeight();
        var width = boardW + margin * 2;
        var titleTop = margin;
        var subTop = titleTop + titleH;
        var boardTop = subTop + subH + margin;
        var footTop = boardTop + boardH + margin; // 页脚上外边距
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(Paint.Align.LEFT);
        // 页脚高度用字体度量算
        paint.setTextSize(footSize);
        var footMetrics = paint.getFontMetrics();
        var footBaseline = footTop - footMetrics.ascent;
        var height = (int) Math.ceil(footBaseline + footMetrics.descent + margin);
        var bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(bitmap);
        canvas.drawColor(color(M_COLOR_SURFACE)); // 底色
        // 主标题
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(titleSize);
        paint.setColor(color(M_COLOR_ON_SURFACE));
        canvas.drawText(title, margin, titleTop - paint.getFontMetrics().ascent, paint);
        // 副标题:对局配置
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(subSize);
        paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
        canvas.drawText(subtitle, margin, subTop - paint.getFontMetrics().ascent, paint);
        // 页脚
        paint.setTextSize(footSize);
        canvas.drawText("《天方》二维网格引擎", margin, footBaseline, paint);
        // 游戏区域(含最外侧边框与外边距)
        canvas.save();
        canvas.translate(margin, boardTop);
        if (beforeBoard != null) {
            beforeBoard.run();
        }
        board.draw(canvas);
        if (afterBoard != null) {
            afterBoard.run();
        }
        canvas.restore();
        return bitmap;
    }

    // 落地:相册优先,权限被拒/写入失败落私有目录
    public void save(Bitmap bitmap, String prefix) {
        if (bitmap == null) {
            return;
        }
        if (!registered) {
            postText("截图还没注册权限回调(宿主忘了调 register)");
            return;
        }
        var name = shotName(prefix);
        pendingShot = bitmap;
        pendingName = name;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            || ContextCompat.checkSelfPermission(myContext(),
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            saveToGallery(bitmap, name);
            pendingShot = null;
        } else {
            permissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
    }

    // 截图文件名:前缀 + 格式化时间
    private static String shotName(String prefix) {
        var time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        return prefix + "-" + time + ".png";
    }

    // 保存到相册 Pictures/Latt2D
    private void saveToGallery(Bitmap bitmap, String name) {
        if (bitmap == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + File.separator + "Latt2D");
                var uri = myContext().getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    saveToPrivate(bitmap, name);
                    return;
                }
                try (var out = myContext().getContentResolver().openOutputStream(uri)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                postText("截图已保存到相册 Pictures/Latt2D/" + name);
            } else {
                var dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "Latt2D");
                if (!dir.exists() && !dir.mkdirs()) {
                    saveToPrivate(bitmap, name);
                    return;
                }
                var file = new File(dir, name);
                try (var out = new FileOutputStream(file)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                MediaScannerConnection.scanFile(myContext(),
                    new String[]{file.getAbsolutePath()}, new String[]{"image/png"}, null);
                postText("截图已保存到相册 Pictures/Latt2D/" + name);
            }
        } catch (Exception e) {
            postText("保存相册失败,改存私有目录:" + e.getMessage());
            saveToPrivate(bitmap, name);
        }
    }

    // 保存到应用私有目录
    private void saveToPrivate(Bitmap bitmap, String name) {
        if (bitmap == null) {
            return;
        }
        var dir = new File(myContext().getExternalFilesDir(null), "screenshots");
        if (!dir.exists() && !dir.mkdirs()) {
            postText("无法创建截图目录");
            return;
        }
        var file = new File(dir, name);
        try (var out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            postText("截图已保存:" + file.getAbsolutePath());
        } catch (Exception e) {
            postText("截图保存失败:" + e.getMessage());
        }
    }

}
