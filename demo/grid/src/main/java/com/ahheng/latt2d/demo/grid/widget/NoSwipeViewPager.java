package com.ahheng.latt2d.demo.grid.widget;

import android.content.Context;
import android.view.MotionEvent;

import androidx.viewpager.widget.ViewPager;

// 不支持滚动的分页布局
public class NoSwipeViewPager extends ViewPager {

    public NoSwipeViewPager(Context context) {
        super(context);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        return false;
    }

}
