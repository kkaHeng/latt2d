package com.ahheng.latt2d.app;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.ahheng.latt2d.demo.ProxyActivity;
import com.ahheng.latt2d.demo.grid.BaseGridDemo;

// 入口：测试页面待 Demo 重建后接入
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(ProxyActivity.createIntent(this, BaseGridDemo.class));
        finish();
    }

}
