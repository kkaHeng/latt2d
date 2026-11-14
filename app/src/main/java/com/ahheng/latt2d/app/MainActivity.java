package com.ahheng.latt2d.app;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.ahheng.latt2d.demo.ProxyActivity;
import com.ahheng.latt2d.demo.grid.GridDemo;

// 入口：打开即进入表格 Demo
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(ProxyActivity.createIntent(this, GridDemo.class));
        finish();
    }

}