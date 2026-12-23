package com.ahheng.latt2d.demo.grid;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;

// Excel 风格电子表格编辑器(预留空壳)
public class ExcelGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Excel 表格");

        TextView tip = new TextView(myContext());
        tip.setText("Excel 表格编辑器(待实现)");
        tip.setTextSize(16);
        tip.setGravity(Gravity.CENTER);
        tip.setTextColor(color(M_COLOR_ON_SURFACE));
        setContentView(tip);
    }

}
