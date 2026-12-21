package com.ahheng.latt2d.demo.util.android;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.File;

// 应用数据目录:外置存储的 Android/data/<包名>/files,拿不到时退回内部 files
public final class AppFiles {

    private AppFiles() {
    }

    @NonNull
    public static File dir(@NonNull Context context) {
        var external = context.getExternalFilesDir(null);
        return external != null ? external : context.getFilesDir();
    }

}
