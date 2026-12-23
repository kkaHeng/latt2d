package com.ahheng.latt2d.demo.grid;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.viewpager.widget.ViewPager;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.grid.adp.LattLayoutAdapter;
import com.ahheng.latt2d.demo.grid.adp.LattViewAdapter;
import com.ahheng.latt2d.demo.grid.adp.UiPageAdapter;
import com.ahheng.latt2d.demo.grid.holder.CanvasTextHolder;
import com.ahheng.latt2d.demo.grid.holder.LayoutTextHolder;
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.MeasureModeMenu;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.MergeRect;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.Random;

// 合并单元格 Demo(双端对比：主格唯一实例 + 虚格指向主格)
public class MergeGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(-30, -50, 30, 50); // int32 扩展菜单
    private final MeasureModeMenu measureModeMenu = new MeasureModeMenu(); // 测量模式菜单

    // 快速旅行
    private final TravellerMenuItem travellerMenuItem = new TravellerMenuItem(new TravellerMenuItem.Target() {
        @Override
        public int getLeftBound() {
            return int32MenuItem.getLeftBound();
        }
        @Override
        public int getTopBound() {
            return int32MenuItem.getTopBound();
        }
        @Override
        public int getRightBound() {
            return int32MenuItem.getRightBound();
        }
        @Override
        public int getBottomBound() {
            return int32MenuItem.getBottomBound();
        }
        @Override
        public AndroidViewRenderer getRenderer() {
            if (viewPager == null) {
                return null;
            }
            return viewPager.getCurrentItem() == 0 ? lattView : lattLayout;
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("合并单元格");

        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        addMenuItem(new BaseMenuItem("随机合并", false, this::randomMerges));
        addMenuItem(new BaseMenuItem("预置示例合并", false, () -> {
            clearAllMerges();
            applyPresetMerges(lattView);
            applyPresetMerges(lattLayout);
        }));
        addMenuItem(new BaseMenuItem("清空合并", false, this::clearAllMerges));
        addMenuItem(measureModeMenu);
        measureModeMenu.addTarget(() -> lattView);
        measureModeMenu.addTarget(() -> lattLayout);
        addMenuItem(travellerMenuItem);

        setContentView(Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), vp -> {
                viewPager = vp.ref();
                viewPager.setAdapter(new UiPageAdapter(
                    canvasPage(), layoutPage()
                ));
                viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                    @Override
                    public void onPageSelected(int position) {
                        navigation.setSelectedItemId(position);
                    }
                });
            });
            pageLayout.view(BottomNavigationView.class, -1, -2, bnm -> {
                navigation = bnm.ref();
                navigation.getMenu().add(0, 0, 0, "画布").setIcon(R.drawable.ic_canvas);
                navigation.getMenu().add(0, 1, 1, "布局").setIcon(R.drawable.ic_layout);
                navigation.setOnItemSelectedListener(item -> {
                    viewPager.setCurrentItem(item.getItemId());
                    return true;
                });
            });
        }).get());
        debugMenuItem.setAction(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        int32MenuItem.setAction(() -> {
            lattView.snap();
            lattLayout.snap();
        });
    }

    @Override
    protected void onDestroy() {
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        viewPager.setAdapter(null);
        viewPager = null;
        super.onDestroy();
    }

    private View canvasPage() {
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.view(LattView.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattView = latt.ref();
                lattView.setAdapter(new LattViewAdapter(myContext(),
                    () -> int32MenuItem.getLeftBound(),
                    () -> int32MenuItem.getTopBound(),
                    () -> int32MenuItem.getRightBound(),
                    () -> int32MenuItem.getBottomBound()
                ) {
                    @Override
                    public LattView.LattHolder onCreateLattHolder(int type) {
                        return new MergeCanvasHolder(myContext(), color(M_COLOR_PRIMARY_CONTAINER), color(M_COLOR_ON_PRIMARY_CONTAINER));
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        MergeRect rect = lattView.getMergeAt(col, row);
                        ((MergeCanvasHolder) holder).applyMergeStyle(rect != null ? rect : lattView.getMergeAt(holder.getCol(), holder.getRow()));
                    }
                });
                applyPresetMerges(lattView);
                lattView.seek(0, 0);
            });
        }).get();
    }

    private View layoutPage() {
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.layout(LattLayout.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattLayout = latt.ref();
                lattLayout.setAdapter(new LattLayoutAdapter(myContext(),
                    () -> int32MenuItem.getLeftBound(),
                    () -> int32MenuItem.getTopBound(),
                    () -> int32MenuItem.getRightBound(),
                    () -> int32MenuItem.getBottomBound()
                ) {
                    @Override
                    public LattLayout.LattHolder onCreateLattHolder(int type) {
                        return new MergeLayoutHolder(myContext(), color(M_COLOR_PRIMARY_CONTAINER), color(M_COLOR_ON_PRIMARY_CONTAINER));
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        MergeRect rect = lattLayout.getMergeAt(col, row);
                        ((MergeLayoutHolder) holder).applyMergeStyle(rect != null ? rect : lattLayout.getMergeAt(holder.getCol(), holder.getRow()));
                    }
                });
                applyPresetMerges(lattLayout);
                lattLayout.seek(0, 0);
            });
        }).get();
    }

    private void applyPresetMerges(AndroidViewRenderer renderer) {
        int[][] presets = {
            {0, 0, 3, 2}, {3, 0, 2, 4}, {0, 2, 3, 3},
            {-4, -3, 3, 2}, {-6, 0, 3, 4}, {5, 0, 3, 2},
            {6, 3, 3, 3}, {-3, 4, 3, 2}, {0, -4, 4, 2}
        };
        for (int[] p : presets) {
            try {
                renderer.merge(p[0], p[1], p[2], p[3]);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void randomMerges() {
        clearAllMerges();
        Random random = new Random();
        applyRandomMerges(lattView, random);
        // 布局端复刻完全相同的随机结果
        clearAllMerges();
        applyPresetSameRandom();
    }

    private int[][] lastRandom;

    private void applyRandomMerges(AndroidViewRenderer renderer, Random random) {
        java.util.List<int[]> placed = new java.util.ArrayList<>();
        for (int i = 0; i < 40 && placed.size() < 14; i++) {
            int c = random.nextInt(30) - 12;
            int r = random.nextInt(30) - 12;
            int sc = random.nextInt(5) + 2;
            int sr = random.nextInt(4) + 2;
            int[] rect = {c, r, c + sc - 1, r + sr - 1};
            boolean overlap = false;
            for (int[] other : placed) {
                if (rect[0] <= other[2] && rect[2] >= other[0] && rect[1] <= other[3] && rect[3] >= other[1]) {
                    overlap = true;
                    break;
                }
            }
            if (!overlap) {
                placed.add(rect);
                renderer.merge(c, r, sc, sr);
            }
        }
        lastRandom = placed.toArray(new int[0][]);
    }

    private void applyPresetSameRandom() {
        if (lastRandom == null) return;
        for (int[] r : lastRandom) {
            lattLayout.mergeRect(r[0], r[1], r[2], r[3]);
        }
    }

    private void clearAllMerges() {
        if (lattView != null) lattView.clearMerges();
        if (lattLayout != null) lattLayout.clearMerges();
    }

    // 画布端合并单元格(合并块显示跨度并染色)
    private static class MergeCanvasHolder extends CanvasTextHolder {

        private final GradientDrawable normalBg;
        private final GradientDrawable mergeBg;

        MergeCanvasHolder(Context context, int fillColor, int strokeColor) {
            super(context);
            normalBg = new GradientDrawable();
            normalBg.setStroke(dp2px(0.5f), strokeColor);
            mergeBg = new GradientDrawable();
            mergeBg.setColor(fillColor);
            mergeBg.setStroke(dp2px(1), strokeColor);
        }

        void applyMergeStyle(MergeRect rect) {
            if (rect != null) {
                tv.setText("主格(" + rect.colStart + ", " + rect.rowStart + ")\n" + rect.getSpanCols() + " × " + rect.getSpanRows() + " 合并");
                tv.setBackground(mergeBg);
            } else {
                tv.setBackground(normalBg);
                bind(getCol(), getRow());
            }
        }
    }

    // 布局端合并单元格
    private static class MergeLayoutHolder extends LayoutTextHolder {

        private final GradientDrawable normalBg;
        private final GradientDrawable mergeBg;

        MergeLayoutHolder(Context context, int fillColor, int strokeColor) {
            super(context);
            normalBg = (GradientDrawable) contentView.getBackground();
            mergeBg = new GradientDrawable();
            mergeBg.setColor(fillColor);
            mergeBg.setStroke(dp2px(1), strokeColor);
        }

        void applyMergeStyle(MergeRect rect) {
            if (rect != null) {
                tv().setText("主格(" + rect.colStart + ", " + rect.rowStart + ")\n" + rect.getSpanCols() + " × " + rect.getSpanRows() + " 合并");
                contentView.setBackground(mergeBg);
            } else {
                contentView.setBackground(normalBg);
                bind(getCol(), getRow());
            }
        }
    }

}
