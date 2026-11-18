package com.ahheng.latt2d.demo.grid.adp;

import android.view.View;
import android.view.ViewGroup;

import androidx.viewpager.widget.PagerAdapter;

// UI 页面适配器
public class UiPageAdapter extends PagerAdapter {

    private final View[] pages;

    public UiPageAdapter(View... pages) {
        this.pages = pages;
    }

    @Override
    public int getCount() {
        return pages.length;
    }

    @Override
    public boolean isViewFromObject(View view, Object object) {
        return view == object;
    }

    @Override
    public Object instantiateItem(ViewGroup container, int position) {
        container.addView(pages[position], -1, -1);
        return pages[position];
    }

    @Override
    public void destroyItem(ViewGroup container, int position, Object object) {
        container.removeView((View) object);
    }

}