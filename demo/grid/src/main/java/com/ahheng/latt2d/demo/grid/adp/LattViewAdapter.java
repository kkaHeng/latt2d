package com.ahheng.latt2d.demo.grid.adp;

import android.content.Context;

import com.ahheng.latt2d.demo.grid.holder.CanvasTextHolder;
import com.ahheng.latt2d.demo.mod.android.CtxMod;
import com.ahheng.latt2d.render.canvas.LattView;

// 单元格画布适配器
public class LattViewAdapter extends LattView.Adapter implements CtxMod {

    private final Context context;

    private final AdapterAction left, top, right, bottom;

    public LattViewAdapter(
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
    public LattView.LattHolder onCreateLattHolder(int type) {
        return new CanvasTextHolder(myContext());
    }

    @Override
    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
        ((CanvasTextHolder) holder).bind(col, row);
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
