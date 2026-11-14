package com.ahheng.latt2d.demo.util.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;

import java.util.Objects;

// UI 工具类
public class UiUtils {

    private static Toast toast;

    // 单位转换

    // DP 转 PX
    public static float dpToPx(@NonNull Context context, float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
    }

    // PX 转 DP
    public static float pxToDp(@NonNull Context context, float px) {
        return px / context.getResources().getDisplayMetrics().density;
    }

    // SP 转 PX
    public static float spToPx(@NonNull Context context, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.getResources().getDisplayMetrics());
    }

    // PX 转 SP
    public static float pxToSp(@NonNull Context context, float px) {
        return px / context.getResources().getDisplayMetrics().scaledDensity;
    }

    // DP 转 PX，但是无小数
    public static int dp2px(@NonNull Context context, float dp) {
        return (int) (dpToPx(context, dp) + 0.5f);
    }

    // PX 转 DP，但是无小数
    public static int px2dp(@NonNull Context context, float px) {
        return (int) (pxToDp(context, px) + 0.5f);
    }

    // SP 转 PX，但是无小数
    public static int sp2px(@NonNull Context context, float sp) {
        return (int) (spToPx(context, sp) + 0.5f);
    }

    // PX 转 SP，但是无小数
    public static int px2sp(@NonNull Context context, float px) {
        return (int) (pxToSp(context, px) + 0.5f);
    }

    // 屏幕信息

    // 获取屏幕宽度
    public static int getScreenWidth(@NonNull Context context) {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Point point = new Point();
        wm.getDefaultDisplay().getSize(point);
        return point.x;
    }

    // 获取屏幕高度
    public static int getScreenHeight(@NonNull Context context) {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Point point = new Point();
        wm.getDefaultDisplay().getSize(point);
        return point.y;
    }

    // 是否深色模式
    public static boolean isDarkMode(@NonNull Context context) {
        int mode = context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    // 是否横屏
    public static boolean isLandscape(@NonNull Context context) {
        return context.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    // 获取状态栏高度
    public static int getStatusBarHeight(@NonNull Context context) {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    // 获取导航栏高度
    public static int getNavigationBarHeight(@NonNull Context context) {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    // 截图

    // Activity 截图（含状态栏与导航栏）
    public static Bitmap getActivityScreenShot(@NonNull Activity activity) {
        View view = activity.getWindow().getDecorView();
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    // View 截图
    public static Bitmap getViewScreenShot(@NonNull View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    // 提示与线程

    // 弹出提示
    // 必须在有 Looper 的线程（实际就是主线程）调用：Toast.show() 依赖当前线程的 Looper，
    // 后台线程调用直接崩 "Can't toast on a thread that has not called Looper.prepare()"
    // 本类不做任何切线程处理，这是调用方（或 UiService）的责任
    @MainThread
    public static void postText(@NonNull Context context, @NonNull CharSequence text) {
    	Objects.requireNonNull(context, "上下文不能为空");
        Objects.requireNonNull(text, "消息不能为空");
        if (toast != null) {
            toast.cancel();
        }
        toast = Toast.makeText(context, text, Toast.LENGTH_LONG);
        toast.show();
    }

    // 切到主线程执行
    public static void runOnUI(@NonNull Context context, @NonNull Runnable action) {
        new Handler(context.getMainLooper()).post(action);
    }

}