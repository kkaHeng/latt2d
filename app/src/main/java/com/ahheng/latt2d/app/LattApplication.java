package com.ahheng.latt2d.app;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Process;

import androidx.annotation.NonNull;

import com.ahheng.latt2d.app.capture.Cockroach;
import com.ahheng.latt2d.demo.util.android.AppFiles;
import com.ahheng.latt2d.demo.util.android.MemoryOverlay;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

// 应用入口：安装全局崩溃捕获
public class LattApplication extends Application {

    // 崩溃堆栈文件（主进程与 :crash 进程共享）
    public static final String CRASH_FILE = "last_crash.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        // :crash 进程不安装捕获，避免自己崩溃时递归拉起
        if (getProcessName().contains(":crash")) {
            return;
        }
        MemoryOverlay.install(this);
        Cockroach.getInstance().install((thread, throwable) -> {
            // 堆栈先落盘
            var sw = new StringWriter();
            throwable.printStackTrace(new PrintWriter(sw));
            try (FileWriter writer = new FileWriter(new File(AppFiles.dir(this), CRASH_FILE))) {
                writer.write(sw.toString());
            } catch (Exception ignored) {
            }
            // 新进程展示页先就位，再杀主进程
            try {
                startActivity(new Intent(this, CrashActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            } catch (Exception ignored) {
            }
            Process.killProcess(Process.myPid());
            System.exit(10);
        });
    }

    // 读取崩溃堆栈文件（供 CrashActivity 使用）
    @NonNull
    public static String readCrashStack(Context context) {
        var file = new File(AppFiles.dir(context), CRASH_FILE);
        try (java.util.Scanner scanner = new java.util.Scanner(file)) {
            return scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
        } catch (Exception e) {
            return "堆栈文件读取失败: " + e;
        }
    }

}