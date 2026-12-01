package com.ahheng.latt2d.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

// 崩溃展示页：独立 :crash 进程运行，展示并复制上次崩溃堆栈
public class CrashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String stack = LattApplication.readCrashStack(this);

        var messageView = new TextView(this);
        messageView.setText(stack);
        messageView.setTextIsSelectable(true);
        messageView.setTextSize(12);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        messageView.setPadding(pad, pad, pad, pad);

        var scroll = new ScrollView(this);
        scroll.addView(messageView);

        var copyButton = new Button(this);
        copyButton.setText("复制堆栈");
        copyButton.setOnClickListener(v -> {
            var cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("crash", stack));
        });

        var root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(copyButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        var title = new TextView(this);
        title.setText("上次崩溃堆栈");
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        title.setPadding(pad, pad, pad, pad >> 1);

        var page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(root, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        // 系统栏内边距由 insets 回调填充，避免标题顶进状态栏
        ViewCompat.setOnApplyWindowInsetsListener(page, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(page);
    }

}