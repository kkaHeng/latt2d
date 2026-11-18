package com.ahheng.latt2d.demo.grid.adp;

import android.content.Context;

import com.ahheng.latt2d.demo.grid.holder.LayoutTextHolder;
import com.ahheng.latt2d.demo.mod.android.CtxMod;
import com.ahheng.latt2d.render.layout.LattLayout;

// 单元格布局适配器
public class LattLayoutAdapter extends LattLayout.Adapter implements CtxMod {

    private final Context context;

    private final AdapterAction left, top, right, bottom;

    public LattLayoutAdapter(
            Context context,
            AdapterAction left,
            AdapterAction top,
            AdapterAction right,
            AdapterAction bottom) {
        this.context = context;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    @Override
    public LattLayout.LattHolder onCreateLattHolder(int type) {
        return new LayoutTextHolder(myContext());
    }

    @Override
    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
        ((LayoutTextHolder) holder).bind(col, row);
    }

    @Override
    public Context getContext() {
        return context;
    }

    public interface AdapterAction {

        int get();
    }

    @Override
    public int getLeftBound() {
        return left.get();
    }

    @Override
    public int getTopBound() {
        return top.get();
    }

    @Override
    public int getRightBound() {
        return right.get();
    }

    @Override
    public int getBottomBound() {
        return bottom.get();
    }

}