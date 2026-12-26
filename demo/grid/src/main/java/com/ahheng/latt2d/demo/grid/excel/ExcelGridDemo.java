package com.ahheng.latt2d.demo.grid.excel;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.component.text.RefText;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.UpdateService;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// Excel 表格编辑器
public class ExcelGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final static int LATT_TYPE_CORNER = 0; // 左上角
    private final static int LATT_TYPE_NAV = 1; // 导航栏
    private final static int STYLE_TYPE_BASE = 100; // 单元格样式持有者类型起点
    private final static long DOUBLE_TAP_TIMEOUT = 200; // 双击判定时长(毫秒)
    private final static int HISTORY_LIMIT = 50; // 历史快照上限
    private final static float[] STYLE_TEXT_SIZES = {12f, 14f, 18f, 24f}; // 可选字号
    private final static String[] STYLE_FONT_FAMILIES = {"sans-serif", "serif", "monospace"}; // 可选字体
    private final static String[] STYLE_FONT_LABELS = {"无衬线", "衬线", "等宽"};
    private final static String[] STYLE_NUMBER_FORMATS = {"General", "0", "0.00", "0%"}; // 可选数字格式
    private final static String[] STYLE_NUMBER_LABELS = {"常规", "整数", "两位小数", "百分比"};

    private ExcelWorkbook workbook; // 工作簿
    private ExcelSheet sheet; // 当前工作表
    private ExcelCellStyle navStyle; // 导航栏样式
    private LattLayout lattLayout; // 主渲染控件
    private ExcelSelector selector; // 选择器
    private TextHolder measureHolder; // 长期持有的唯一测量 Holder
    private View editorLayer; // 输入层
    private View bottomBar; // 底部输入栏
    private TextInputLayout inputLayout; // 输入框外框
    private TextInputEditText inputEdit; // 单元格输入框
    private TextView confirmButton; // 确认编辑
    private PopupWindow editMenu; // 单元格菜单
    private BottomSheetDialog styleDialog; // 样式面板
    private BottomSheetDialog selectionDialog; // 选区操作面板
    private BottomSheetDialog rowColumnDialog; // 行列操作面板
    private PopupMenu sheetMenu; // 工作表标签菜单
    private NoSwipeViewPager sheetPager; // 工作表分页
    private SheetPagerAdapter sheetPagerAdapter; // 工作表分页适配器
    private final List<SheetPage> sheetPages = new ArrayList<>(); // 工作表页面
    private SheetPage activePage; // 当前工作表页面
    private LinearLayout sheetTabs; // 工作表标签
    private HorizontalScrollView sheetTabsScroll; // 工作表标签滚动
    private SheetClipboard clipboard; // 内部剪贴板
    private final ArrayDeque<ExcelWorkbook> undoHistory = new ArrayDeque<>(); // 撤销历史
    private final ArrayDeque<ExcelWorkbook> redoHistory = new ArrayDeque<>(); // 重做历史
    private MenuItem undoMenuItem; // 撤销菜单项
    private MenuItem redoMenuItem; // 重做菜单项
    private boolean resizeHistoryPending; // 尺寸拖动是否已准备历史
    private Runnable pendingEditMenu; // 等待双击判定的菜单
    private boolean editorShowing; // 输入层是否显示
    private boolean batchEditing; // 是否批量编辑选区
    private boolean imeVisible; // 输入法是否已展开
    private long lastTapTime; // 上次点击时间
    private int lastTapCol = -1; // 上次点击列
    private int lastTapRow = -1; // 上次点击行
    private int leftNavWidth = 0; // 左侧导航栏宽度

    private int selectCol = 1; // 当前选中列
    private int selectRow = 1; // 当前选中行

    private record ClipboardCell(int row, int col, ExcelCell.Type type, String text,
                                 double number, boolean bool, int styleId) {
    }

    private record ClipboardMerge(int rowStart, int colStart, int rowEnd, int colEnd) {
    }

    private record SheetClipboard(int rows, int cols, List<ClipboardCell> cells,
                                  List<ClipboardMerge> merges) {
    }

    private class SheetPage {
        ExcelSheet sheet;
        View root;
        LattLayout lattLayout;
        ExcelSelector selector;
        LayoutScope.LayoutEventListener layoutListener;
    }

    private class SheetPagerAdapter extends PagerAdapter {

        @Override
        public int getCount() {
            return sheetPages.size();
        }

        @Override
        public boolean isViewFromObject(View view, Object object) {
            return view == object;
        }

        @Override
        public Object instantiateItem(ViewGroup container, int position) {
            var root = sheetPages.get(position).root;
            container.addView(root, -1, -1);
            return root;
        }

        @Override
        public void destroyItem(ViewGroup container, int position, Object object) {
            container.removeView((View) object);
        }

        @Override
        public int getItemPosition(Object object) {
            return POSITION_NONE;
        }
    }

    private SheetPage createSheetPage(ExcelSheet target) {
        var page = new SheetPage();
        page.sheet = target;
        page.root = Frame(frame -> {
            frame.size(-1, -1);
            frame.view(LattLayout.class, latt -> {
                latt.size(-1, -1);
                var layout = latt.ref();
                page.lattLayout = layout;
                configureSheetLayout(layout, target);
            });
            frame.view(ExcelSelector.class, s -> {
                s.size(-1, -1);
                var sel = s.ref();
                page.selector = sel;
                sel.setRenderer(page.lattLayout);
                var initialSelection = normalizeSelectionForMerges(target, 1, 1, 1, 1);
                sel.selectRange(initialSelection[0], initialSelection[1],
                    initialSelection[2], initialSelection[3]);
                sel.setCallback(new ExcelSelector.Callback() {
                    @Override
                    public void onStartSelect() {
                        if (page != activePage) {
                            return;
                        }
                        hideKeyboard();
                        cancelPendingEditMenu();
                        dismissEditMenu();
                    }

                    @Override
                    public void onSelect(int colStart, int rowStart, int colEnd, int rowEnd) {
                        if (page != activePage) {
                            return;
                        }
                        var normalized = normalizeSelectionForMerges(target, colStart, rowStart, colEnd, rowEnd);
                        if (normalized[0] != colStart || normalized[1] != rowStart
                                || normalized[2] != colEnd || normalized[3] != rowEnd) {
                            sel.setSelection(normalized[0], normalized[1], normalized[2], normalized[3]);
                            colStart = normalized[0];
                            rowStart = normalized[1];
                        }
                        cancelPendingEditMenu();
                        dismissEditMenu();
                        selectCol = colStart;
                        selectRow = rowStart;
                        syncInput();
                    }

                    @Override
                    public void onEndSelect() {
                        if (page == activePage) {
                            syncInput();
                        }
                    }

                    @Override
                    public void onColumnWidthChanged(int col, int width) {
                        if (page == activePage && resizeHistoryPending) {
                            saveHistory();
                            resizeHistoryPending = false;
                        }
                        if (col >= 1) {
                            target.setColumnWidthDp(col - 1, pxToDp(width));
                        }
                    }

                    @Override
                    public void onRowHeightChanged(int row, int height) {
                        if (page == activePage && resizeHistoryPending) {
                            saveHistory();
                            resizeHistoryPending = false;
                        }
                        if (row >= 1) {
                            target.setRowHeightDp(row - 1, pxToDp(height));
                        }
                    }

                    @Override
                    public void onResizeStart() {
                        if (page == activePage) {
                            resizeHistoryPending = true;
                        }
                    }

                    @Override
                    public void onResizeEnd() {
                        if (page == activePage) {
                            resizeHistoryPending = false;
                        }
                    }
                });
                var em = page.lattLayout.getServiceManager().get(EventListenerManager.KEY);
                if (em != null) {
                    var listener = new LayoutScope.LayoutEventListener() {
                        @Override
                        public void onEnterScope(LayoutScope scope) {
                        }

                        @Override
                        public void onExitScope(LayoutScope scope) {
                            if (scope.isIdle()) {
                                if (page == activePage) {
                                    cancelPendingEditMenu();
                                }
                                sel.invalidate();
                            }
                        }
                    };
                    page.layoutListener = listener;
                    em.subscribe(LayoutScope.LayoutEventListener.KEY, listener);
                }
            });
        }).get();
        return page;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getActivity().getWindow().setSoftInputMode(
            (getActivity().getWindow().getAttributes().softInputMode & ~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        setTitle("Excel 表格");
        var defaultStyle = new ExcelCellStyle(
            color(M_COLOR_SURFACE_CONTAINER_LOWEST),
            color(M_COLOR_ON_SURFACE),
            14f, false, false, false,
            ExcelCellStyle.Horizontal.LEFT,
            ExcelCellStyle.Vertical.MIDDLE,
            false
        );
        var headerStyle = new ExcelCellStyle(
            color(M_COLOR_SECONDARY_CONTAINER),
            color(M_COLOR_ON_SECONDARY_CONTAINER),
            14f, true, false, false,
            ExcelCellStyle.Horizontal.LEFT,
            ExcelCellStyle.Vertical.MIDDLE,
            false
        );
        workbook = ExcelDefaultData.create(defaultStyle, headerStyle);
        sheet = workbook.getActiveSheet();
        measureHolder = textHolder(workbook.getStyle(sheet.getDefaultStyleId()));
        navStyle = new ExcelCellStyle(
            color(M_COLOR_SURFACE_CONTAINER_HIGH),
            color(M_COLOR_ON_SURFACE_VARIANT),
            12f, true, false, false,
            ExcelCellStyle.Horizontal.CENTER,
            ExcelCellStyle.Vertical.MIDDLE,
            false
        );
        setContentView(Frame(layer -> {
            layer.size(-1, -1);
            layer.add(Linear(root -> {
                root.size(-1, -1)
                .vertical()
                .backgroundColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
            root.add(Frame(HorizontalScrollView.class, tabs -> {
                tabs.size(-1, -2)
                .marginDp(12, 8, 12, 0);
                sheetTabsScroll = tabs.ref();
                sheetTabsScroll.setHorizontalScrollBarEnabled(false);
                tabs.add(Linear(row -> {
                    row.size(-2, -2)
                    .paddingDp(0, 4, 0, 4)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    sheetTabs = row.ref();
                }));
            }));
            root.add(Linear(card -> {
                root.weight(card, 1);
                card.vertical()
                .marginDp(12, 8, 12, 8)
                .background(panelBackground(color(M_COLOR_SURFACE_CONTAINER_LOWEST), 18, 1, color(M_COLOR_OUTLINE_VARIANT)));
                card.ref().setClipToOutline(true);
                card.ref().setElevation(dp2px(1));
                card.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), vp -> {
                    sheetPager = vp.ref();
                    sheetPagerAdapter = new SheetPagerAdapter();
                    sheetPager.setAdapter(sheetPagerAdapter);
                    sheetPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                        @Override
                        public void onPageSelected(int position) {
                            switchToPage(position);
                        }
                    });
                });
            }));
            root.add(Linear(tools -> {
                tools.size(-1, -2)
                .paddingDp(16, 0, 16, 12)
                .gravity(Gravity.CENTER_VERTICAL)
                .horizontal();
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.ref().setChipText("合并");
                    chip.onClick(v -> mergeSelection());
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    chip.ref().setChipText("样式");
                    chip.onClick(v -> showStylePanel());
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    chip.ref().setChipText("选区");
                    chip.onClick(v -> showSelectionPanel());
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    chip.ref().setChipText("行列");
                    chip.onClick(v -> showRowColumnPanel());
                }));
            }));
            }));
            layer.add(Frame(overlay -> {
                editorLayer = overlay.ref();
                overlay.size(-1, -1)
                .visibility(false)
                .onClick(v -> hideEditor(true));
                overlay.add(Linear(bottom -> {
                    overlay.gravity(bottom, Gravity.BOTTOM);
                bottom.size(-1, -2)
                .marginDp(12, 0, 12, 12)
                .paddingDp(8)
                .background(panelBackground(color(M_COLOR_SURFACE_CONTAINER_HIGH), 20, 1, color(M_COLOR_OUTLINE_VARIANT)))
                .vertical();
                bottom.onClick(true);
                bottom.ref().setClipToOutline(true);
                bottom.ref().setElevation(dp2px(1));
                bottom.add(Linear(input -> {
                    input.size(-1, -2)
                    .gravity(Gravity.CENTER_VERTICAL);
                    input.layout(TextInputLayout.class, -1, -2, il -> {
                        inputLayout = il.ref();
                        inputLayout.setHintEnabled(true);
                        il.height(-2)
                        .marginDp(8, 0, 8, 0);
                        input.weight(il, 1);
                        il.add(Text(TextInputEditText.class, iv -> {
                            inputEdit = iv.ref();
                            iv.textSizeDp(17)
                            .textColor(color(M_COLOR_ON_SURFACE))
                            .background(null)
                            .paddingDp(8, 4, 8, 4)
                            .maxHeightDp(200)
                            .minHeightDp(40);
                        }));
                    });
                    input.add(Text(btn -> {
                        confirmButton = btn.ref();
                        btn.heightDp(40)
                        .text("确定")
                        .textSizeDp(15)
                        .textColor(color(M_COLOR_ON_PRIMARY))
                        .typeface(Typeface.BOLD)
                        .gravity(Gravity.CENTER)
                        .paddingHorizontalDp(12)
                        .background(buttonBackground())
                        .marginRightDp(0)
                        .marginVerticalDp(6)
                        .onClick(v -> {
                            commitInput();
                            hideEditor(true);
                        });
                    }));
                }));
                bottomBar = bottom.ref();
            }));
            }));
        }).get());
        sheetPages.add(createSheetPage(sheet));
        sheetPagerAdapter.notifyDataSetChanged();
        sheetPager.setCurrentItem(0, false);
        if (activePage == null) {
            activatePage(0);
        }
        refreshSheetTabs();

        var content = getActivity().findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            var keypadHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            bottomBar.setTranslationY(keypadHeight > 0 ? -keypadHeight : 0);
            if (keypadHeight > 0) {
                imeVisible = true;
            } else {
                var wasVisible = imeVisible;
                imeVisible = false;
                if (wasVisible && editorShowing) {
                    hideEditor(false);
                }
            }
            return insets;
        });
        syncInput();
    }

    private void activatePage(int position) {
        if (position < 0 || position >= sheetPages.size()) {
            return;
        }
        var page = sheetPages.get(position);
        activePage = page;
        sheet = page.sheet;
        lattLayout = page.lattLayout;
        selector = page.selector;
        workbook.setActiveSheet(position);
        lastTapTime = 0;
        lastTapCol = -1;
        lastTapRow = -1;
        if (selector != null) {
            selector.invalidate();
        }
        syncInput();
        refreshSheetTabs();
    }

    private void switchToPage(int position) {
        closeOverlaysForSheetSwitch();
        activatePage(position);
    }

    private void closeOverlaysForSheetSwitch() {
        cancelPendingEditMenu();
        dismissEditMenu();
        if (editorShowing) {
            hideEditor(true);
        }
        if (styleDialog != null) {
            styleDialog.dismiss();
            styleDialog = null;
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
            selectionDialog = null;
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
            rowColumnDialog = null;
        }
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
        }
    }

    private void selectSheet(int index) {
        if (sheetPager == null || index < 0 || index >= sheetPages.size()) {
            return;
        }
        if (sheetPager.getCurrentItem() == index) {
            refreshSheetTabs();
            return;
        }
        sheetPager.setCurrentItem(index, false);
    }

    private void refreshSheetTabs() {
        if (sheetTabs == null) {
            return;
        }
        sheetTabs.removeAllViews();
        var activeIndex = workbook.getActiveSheetIndex();
        for (var i = 0; i < workbook.getSheets().size(); i++) {
            var item = workbook.getSheets().get(i);
            var selected = i == activeIndex;
            var chip = new Chip(getActivity());
            chip.setChipText(item.getName());
            chip.setSingleLine(true);
            chip.setCheckable(false);
            chip.setChipBackgroundColor(ColorStateList.valueOf(
                color(selected ? M_COLOR_PRIMARY_CONTAINER : M_COLOR_SURFACE_CONTAINER_HIGH)));
            chip.setChipStrokeColor(ColorStateList.valueOf(
                color(selected ? X_COLOR_PRIMARY : M_COLOR_OUTLINE_VARIANT)));
            chip.setChipStrokeWidth(dp2px(1));
            chip.setTextColor(color(selected ? M_COLOR_ON_PRIMARY_CONTAINER : M_COLOR_ON_SURFACE_VARIANT));
            chip.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            chip.setContentDescription("工作表 " + item.getName());
            var index = i;
            chip.setOnClickListener(v -> selectSheet(index));
            chip.setOnLongClickListener(v -> {
                showSheetTabMenu(v, index);
                return true;
            });
            var params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginEnd(dp2px(8));
            sheetTabs.addView(chip, params);
        }
        var add = new Chip(getActivity());
        add.setChipText("＋");
        add.setContentDescription("新增工作表");
        add.setCheckable(false);
        add.setChipBackgroundColor(ColorStateList.valueOf(color(M_COLOR_SURFACE_CONTAINER_HIGH)));
        add.setChipStrokeColor(ColorStateList.valueOf(color(M_COLOR_OUTLINE_VARIANT)));
        add.setChipStrokeWidth(dp2px(1));
        add.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        add.setOnClickListener(v -> addSheetWithDialog());
        var addParams = new LinearLayout.LayoutParams(-2, -2);
        addParams.setMarginEnd(dp2px(8));
        sheetTabs.addView(add, addParams);
        if (sheetTabsScroll != null && activeIndex >= 0 && activeIndex < sheetTabs.getChildCount()) {
            var selectedChip = sheetTabs.getChildAt(activeIndex);
            sheetTabsScroll.post(() -> {
                var x = selectedChip.getLeft() - (sheetTabsScroll.getWidth() - selectedChip.getWidth()) / 2;
                sheetTabsScroll.smoothScrollTo(Math.max(0, x), 0);
            });
        }
    }

    private void showSheetTabMenu(View anchor, int index) {
        if (index < 0 || index >= workbook.getSheets().size()) {
            return;
        }
        if (sheetMenu != null) {
            sheetMenu.dismiss();
        }
        var menu = new PopupMenu(getActivity(), anchor, 0, X_POPUP_MENU_STYLE, 0);
        menu.getMenu().add(0, 1, 0, "重命名工作表");
        var delete = menu.getMenu().add(0, 2, 1, "删除工作表");
        delete.setEnabled(workbook.getSheets().size() > 1);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                renameSheet(index);
            } else if (item.getItemId() == 2) {
                deleteSheet(index);
            }
            return true;
        });
        sheetMenu = menu;
        menu.setOnDismissListener(m -> {
            if (sheetMenu == m) {
                sheetMenu = null;
            }
        });
        menu.show();
    }

    private void addSheetWithDialog() {
        promptSheetName("新增工作表", nextSheetName(), name -> {
            try {
                var before = workbook.copy();
                var defaultStyleId = sheet.getDefaultStyleId();
                var newSheet = workbook.addSheet(name, defaultStyleId);
                pushHistory(before);
                var page = createSheetPage(newSheet);
                sheetPages.add(page);
                sheetPagerAdapter.notifyDataSetChanged();
                var index = sheetPages.size() - 1;
                workbook.setActiveSheet(index);
                sheetPager.setCurrentItem(index, false);
                if (activePage == null || activePage != page) {
                    activatePage(index);
                }
                refreshSheetTabs();
                postText("已新增工作表");
                return true;
            } catch (IllegalArgumentException e) {
                postText(e.getMessage());
                return false;
            }
        });
    }

    private void renameSheet(int index) {
        if (index < 0 || index >= workbook.getSheets().size()) {
            return;
        }
        var target = workbook.getSheets().get(index);
        promptSheetName("重命名工作表", target.getName(), name -> {
            try {
                var before = workbook.copy();
                workbook.renameSheet(index, name);
                pushHistory(before);
                refreshSheetTabs();
                postText("已重命名");
                return true;
            } catch (IllegalArgumentException e) {
                postText(e.getMessage());
                return false;
            }
        });
    }

    private void deleteSheet(int index) {
        if (index < 0 || index >= workbook.getSheets().size()) {
            return;
        }
        if (sheetPages.size() <= 1) {
            postText("至少保留一个工作表");
            return;
        }
        var name = workbook.getSheets().get(index).getName();
        new MaterialAlertDialogBuilder(getActivity())
            .setTitle("删除工作表")
            .setMessage("确定删除“" + name + "”吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除", (d, which) -> {
                saveHistory();
                var removedPage = sheetPages.get(index);
                if (removedPage.layoutListener != null) {
                    var em = removedPage.lattLayout.getServiceManager().get(EventListenerManager.KEY);
                    if (em != null) {
                        em.unsubscribe(LayoutScope.LayoutEventListener.KEY, removedPage.layoutListener);
                    }
                }
                closeOverlaysForSheetSwitch();
                sheetPages.remove(index);
                workbook.removeSheet(index);
                sheetPagerAdapter.notifyDataSetChanged();
                var next = workbook.getActiveSheetIndex();
                sheetPager.setCurrentItem(next, false);
                activatePage(next);
                refreshSheetTabs();
                postText("已删除工作表");
            })
            .show();
    }

    private String nextSheetName() {
        var number = workbook.getSheets().size() + 1;
        while (true) {
            var candidate = "工作表 " + number;
            var exists = false;
            for (var item : workbook.getSheets()) {
                if (item.getName().equalsIgnoreCase(candidate)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                return candidate;
            }
            number++;
        }
    }

    private void promptSheetName(String title, String initial, SheetNameAction action) {
        var input = new TextInputEditText(getActivity());
        input.setSingleLine(true);
        input.setText(initial);
        if (input.getText() != null) {
            input.setSelection(input.getText().length());
        }
        var box = new TextInputLayout(getActivity(), null,
            com.google.android.material.R.attr.textInputOutlinedStyle);
        box.setHint("工作表名称");
        box.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        var wrapper = new android.widget.FrameLayout(getActivity());
        var pad = dp2px(24);
        wrapper.setPadding(pad, dp2px(8), pad, 0);
        wrapper.addView(box, new android.widget.FrameLayout.LayoutParams(-1, -2));
        var dialog = new MaterialAlertDialogBuilder(getActivity())
            .setTitle(title)
            .setView(wrapper)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    var name = input.getText() == null ? "" : input.getText().toString();
                    if (action.apply(name)) {
                        dialog.dismiss();
                    }
                });
        });
        dialog.show();
    }

    private interface SheetNameAction {
        boolean apply(String name);
    }

    @Override
    protected void onCreateMenuItems() {
        undoMenuItem = addMenuItem("撤销");
        undoMenuItem.setOnMenuItemClickListener(item -> {
            undo();
            return true;
        });
        redoMenuItem = addMenuItem("重做");
        redoMenuItem.setOnMenuItemClickListener(item -> {
            redo();
            return true;
        });
        updateHistoryMenu();
    }

    private void saveHistory() {
        pushHistory(workbook.copy());
    }

    private void pushHistory(ExcelWorkbook snapshot) {
        undoHistory.push(snapshot);
        while (undoHistory.size() > HISTORY_LIMIT) {
            undoHistory.removeLast();
        }
        redoHistory.clear();
        updateHistoryMenu();
    }

    private void updateHistoryMenu() {
        if (undoMenuItem != null) {
            undoMenuItem.setEnabled(!undoHistory.isEmpty());
        }
        if (redoMenuItem != null) {
            redoMenuItem.setEnabled(!redoHistory.isEmpty());
        }
    }

    private void undo() {
        if (undoHistory.isEmpty()) {
            return;
        }
        redoHistory.push(workbook.copy());
        restoreWorkbook(undoHistory.pop());
        updateHistoryMenu();
        postText("已撤销");
    }

    private void redo() {
        if (redoHistory.isEmpty()) {
            return;
        }
        undoHistory.push(workbook.copy());
        restoreWorkbook(redoHistory.pop());
        updateHistoryMenu();
        postText("已重做");
    }

    // 用历史快照替换工作簿，并重建各工作表页面
    private void restoreWorkbook(ExcelWorkbook snapshot) {
        closeOverlaysForSheetSwitch();
        if (sheetPager == null) {
            return;
        }
        if (sheetPagerAdapter != null) {
            sheetPager.setAdapter(null);
        }
        for (var page : sheetPages) {
            if (page.layoutListener != null) {
                var em = page.lattLayout.getServiceManager().get(EventListenerManager.KEY);
                if (em != null) {
                    em.unsubscribe(LayoutScope.LayoutEventListener.KEY, page.layoutListener);
                }
            }
        }
        sheetPages.clear();
        activePage = null;
        resizeHistoryPending = false;
        snapshot.mergeStylesFrom(workbook);
        workbook = snapshot;
        for (var target : workbook.getSheets()) {
            sheetPages.add(createSheetPage(target));
        }
        sheetPagerAdapter = new SheetPagerAdapter();
        sheetPager.setAdapter(sheetPagerAdapter);
        var active = workbook.getActiveSheetIndex();
        sheetPager.setCurrentItem(active, false);
        if (activePage == null) {
            activatePage(active);
        }
        refreshSheetTabs();
    }

    // 同步输入栏到当前选中单元格
    private void syncInput() {
        if (selector == null || inputLayout == null || inputEdit == null || confirmButton == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        selectCol = col;
        selectRow = row;
        inputLayout.setHint(batchEditing ? "批量编辑" : selectionAddress(col, row));
        var editable = col >= 1 && row >= 1;
        inputEdit.setEnabled(editable);
        confirmButton.setEnabled(editable);
        if (editable) {
            inputEdit.setText(cellText(col, row));
        } else {
            inputEdit.setText("");
            if (inputEdit.isFocused()) {
                hideKeyboard();
            }
        }
    }

    // 把输入栏内容写回选中单元格
    private void commitInput() {
        if (inputEdit == null) {
            return;
        }
        var col = selectCol;
        var row = selectRow;
        if (col < 1 || row < 1) {
            return;
        }
        var text = inputEdit.getText() == null ? "" : inputEdit.getText().toString();
        saveHistory();
        if (batchEditing && selector != null) {
            commitBatchInput(text);
            return;
        }
        if (text.isEmpty()) {
            sheet.clearCellValue(row - 1, col - 1);
        } else {
            sheet.setText(row - 1, col - 1, text);
        }
        var us = lattLayout.getServiceManager().get(UpdateService.KEY);
        if (us != null) {
            us.update(col, row);
        }
    }

    private void commitBatchInput(String text) {
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1) {
            return;
        }
        for (var row = rowStart - 1; row <= rowEnd - 1; row++) {
            for (var col = colStart - 1; col <= colEnd - 1; col++) {
                if (isMergeVirtual(row, col)) {
                    continue;
                }
                if (text.isEmpty()) {
                    sheet.clearCellValue(row, col);
                } else {
                    sheet.setText(row, col, text);
                }
            }
        }
        lattLayout.updateRange(colStart, rowStart, colEnd, rowEnd);
    }

    private boolean isMergeVirtual(int row, int col) {
        var merge = sheet.getMergeAt(row, col);
        return merge != null && (merge.rowStart() != row || merge.colStart() != col);
    }

    private void hideKeyboard() {
        if (inputEdit == null) {
            return;
        }
        inputEdit.clearFocus();
        var imm = (InputMethodManager) getActivity().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(inputEdit.getWindowToken(), 0);
        }
    }

    @Override
    protected void onPause() {
        cancelPendingEditMenu();
        dismissEditMenu();
        if (editorShowing) {
            hideEditor(true);
        }
        if (styleDialog != null) {
            styleDialog.dismiss();
            styleDialog = null;
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
            selectionDialog = null;
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
            rowColumnDialog = null;
        }
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        cancelPendingEditMenu();
        dismissEditMenu();
        if (styleDialog != null) {
            styleDialog.dismiss();
            styleDialog = null;
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
            selectionDialog = null;
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
            rowColumnDialog = null;
        }
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
        }
        super.onDestroy();
    }

    @Override
    protected boolean onBack() {
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
            return true;
        }
        if (rowColumnDialog != null && rowColumnDialog.isShowing()) {
            rowColumnDialog.dismiss();
            return true;
        }
        if (selectionDialog != null && selectionDialog.isShowing()) {
            selectionDialog.dismiss();
            return true;
        }
        if (styleDialog != null && styleDialog.isShowing()) {
            styleDialog.dismiss();
            return true;
        }
        if (editMenu != null && editMenu.isShowing()) {
            dismissEditMenu();
            return true;
        }
        if (editorShowing) {
            hideEditor(true);
            return true;
        }
        return super.onBack();
    }

    // 点击单元格:首次只选中，再点打开菜单，双击直接编辑
    private int[] normalizeSelectionForMerges(int colStart, int rowStart, int colEnd, int rowEnd) {
        return normalizeSelectionForMerges(sheet, colStart, rowStart, colEnd, rowEnd);
    }

    private int[] normalizeSelectionForMerges(ExcelSheet target, int colStart, int rowStart, int colEnd, int rowEnd) {
        var changed = true;
        while (changed) {
            changed = false;
            for (var merge : target.getMerges()) {
                var mergeColStart = merge.colStart() + 1;
                var mergeColEnd = merge.colEnd() + 1;
                var mergeRowStart = merge.rowStart() + 1;
                var mergeRowEnd = merge.rowEnd() + 1;
                if (mergeColStart > colEnd || mergeColEnd < colStart
                        || mergeRowStart > rowEnd || mergeRowEnd < rowStart) {
                    continue;
                }
                if (mergeColStart < colStart) {
                    colStart = mergeColStart;
                    changed = true;
                }
                if (mergeColEnd > colEnd) {
                    colEnd = mergeColEnd;
                    changed = true;
                }
                if (mergeRowStart < rowStart) {
                    rowStart = mergeRowStart;
                    changed = true;
                }
                if (mergeRowEnd > rowEnd) {
                    rowEnd = mergeRowEnd;
                    changed = true;
                }
            }
        }
        return new int[]{colStart, rowStart, colEnd, rowEnd};
    }

    private void onCellTap(int col, int row) {
        var now = SystemClock.uptimeMillis();
        var target = normalizeSelectionForMerges(col, row, col, row);
        var sameSelection = selector.getColStart() == target[0] && selector.getRowStart() == target[1]
            && selector.getColEnd() == target[2] && selector.getRowEnd() == target[3];
        var quick = sameSelection && lastTapCol == col && lastTapRow == row
            && now - lastTapTime <= DOUBLE_TAP_TIMEOUT;
        lastTapCol = col;
        lastTapRow = row;
        lastTapTime = now;
        cancelPendingEditMenu();
        dismissEditMenu();
        if (!sameSelection) {
            selector.selectRange(target[0], target[1], target[2], target[3]);
            syncInput();
            return;
        }
        if (quick) {
            if (row == 0 && col >= 1) {
                autoFitColumn(col - 1);
            } else if (col == 0 && row >= 1) {
                autoFitRow(row - 1);
            } else if (col >= 1 && row >= 1) {
                showEditor();
            }
            return;
        }
        if (col < 1 || row < 1) {
            return;
        }
        scheduleEditMenu();
    }

    private void scrollToOrigin() {
        if (lattLayout == null) {
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        lastTapTime = 0;
        lastTapCol = -1;
        lastTapRow = -1;
        var freezePanes = lattLayout.getFreezePanes();
        var col = freezePanes != null && freezePanes.hasScrollCols() ? freezePanes.getFirstScrollCol() : 0;
        var row = freezePanes != null && freezePanes.hasScrollRows() ? freezePanes.getFirstScrollRow() : 0;
        lattLayout.seek(col, row);
        if (selector != null) {
            selector.invalidate();
        }
    }

    private void showRowColumnPanel() {
        if (selector == null || lattLayout == null) {
            return;
        }
        var kind = selector.getSelectionKind();
        var showRows = kind != ExcelSelector.SELECTION_COLUMN && selector.getRowStart() >= 1;
        var showCols = kind != ExcelSelector.SELECTION_ROW && selector.getColStart() >= 1;
        if (!showRows && !showCols) {
            postText("请选择数据行列");
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        if (styleDialog != null) {
            styleDialog.dismiss();
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
        }
        var dialog = new BottomSheetDialog(getActivity(),
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (rowColumnDialog == dialog) {
                rowColumnDialog = null;
            }
        });
        rowColumnDialog = dialog;
        var titleText = showRows && showCols ? "行列操作" : showRows ? "行操作" : "列操作";
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                panel.add(Text(title -> {
                    title.text(titleText)
                    .textSizeDp(18)
                    .textColor(color(M_COLOR_ON_SURFACE))
                    .typeface(Typeface.BOLD);
                }));
                if (showRows) {
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("上方插入行", () -> {
                            dialog.dismiss();
                            insertSelectedRows(true);
                        }));
                        line.add(actionChip("下方插入行", () -> {
                            dialog.dismiss();
                            insertSelectedRows(false);
                        }));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("删除行", () -> {
                            dialog.dismiss();
                            deleteSelectedRows();
                        }));
                        line.add(actionChip("隐藏行", () -> {
                            dialog.dismiss();
                            hideSelectedRows();
                        }));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("取消隐藏行", () -> {
                            dialog.dismiss();
                            unhideRows();
                        }));
                    }));
                }
                if (showCols) {
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("左侧插入列", () -> {
                            dialog.dismiss();
                            insertSelectedColumns(true);
                        }));
                        line.add(actionChip("右侧插入列", () -> {
                            dialog.dismiss();
                            insertSelectedColumns(false);
                        }));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("删除列", () -> {
                            dialog.dismiss();
                            deleteSelectedColumns();
                        }));
                        line.add(actionChip("隐藏列", () -> {
                            dialog.dismiss();
                            hideSelectedColumns();
                        }));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(actionChip("取消隐藏列", () -> {
                            dialog.dismiss();
                            unhideColumns();
                        }));
                    }));
                }
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    private int[] rowOperationRange() {
        if (selector == null) {
            return null;
        }
        var rowStart = selector.getRowStart();
        var rowEnd = selector.getRowEnd();
        if (rowStart < 1) {
            postText("请选择数据行");
            return null;
        }
        return new int[]{rowStart, rowEnd};
    }

    private int[] columnOperationRange() {
        if (selector == null) {
            return null;
        }
        var colStart = selector.getColStart();
        var colEnd = selector.getColEnd();
        if (colStart < 1) {
            postText("请选择数据列");
            return null;
        }
        return new int[]{colStart, colEnd};
    }

    private void insertSelectedRows(boolean above) {
        var range = rowOperationRange();
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        var at = above ? range[0] - 1 : range[1];
        saveHistory();
        try {
            sheet.insertRows(at, count);
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        var displayStart = above ? range[0] : range[1] + 1;
        selectWholeRowsAfterLayout(displayStart, displayStart + count - 1);
        postText("已插入行");
    }

    private void deleteSelectedRows() {
        var range = rowOperationRange();
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        saveHistory();
        try {
            sheet.deleteRows(range[0] - 1, count);
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        selectWholeRowsAfterLayout(range[0], range[0]);
        postText("已删除行");
    }

    private void hideSelectedRows() {
        var range = rowOperationRange();
        if (range == null) {
            return;
        }
        var rowStart = range[0] - 1;
        var rowEnd = range[1] - 1;
        if (hasMergesInRows(rowStart, rowEnd)) {
            postText("含合并单元格的行暂不支持隐藏");
            return;
        }
        saveHistory();
        for (var row = rowStart; row <= rowEnd; row++) {
            sheet.setRowHidden(row, true);
            lattLayout.setUserHeight(row + 1, 0, LattLayout.DIMEN_GRAVITY_START);
        }
        var next = range[1] + 1;
        while (next <= ExcelSheet.MAX_ROWS && sheet.isRowHidden(next - 1)) {
            next++;
        }
        if (next > ExcelSheet.MAX_ROWS) {
            next = range[0] - 1;
            while (next >= 1 && sheet.isRowHidden(next - 1)) {
                next--;
            }
        }
        if (next >= 1) {
            selector.selectWholeRows(next, next);
            afterSelectionChange();
        } else {
            selector.invalidate();
        }
        postText("已隐藏行");
    }

    private void unhideRows() {
        var hidden = new ArrayList<Integer>(sheet.getHiddenRows());
        if (hidden.isEmpty()) {
            postText("没有隐藏的行");
            return;
        }
        saveHistory();
        for (var row : hidden) {
            sheet.setRowHidden(row, false);
            lattLayout.setUserHeight(row + 1, dp2px(sheet.getRowHeightDp(row)),
                LattLayout.DIMEN_GRAVITY_START);
        }
        selector.invalidate();
        postText("已取消隐藏行");
    }

    private void insertSelectedColumns(boolean left) {
        var range = columnOperationRange();
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        var at = left ? range[0] - 1 : range[1];
        saveHistory();
        try {
            sheet.insertColumns(at, count);
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        var displayStart = left ? range[0] : range[1] + 1;
        selectWholeColumnsAfterLayout(displayStart, displayStart + count - 1);
        postText("已插入列");
    }

    private void deleteSelectedColumns() {
        var range = columnOperationRange();
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        saveHistory();
        try {
            sheet.deleteColumns(range[0] - 1, count);
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        selectWholeColumnsAfterLayout(range[0], range[0]);
        postText("已删除列");
    }

    private void hideSelectedColumns() {
        var range = columnOperationRange();
        if (range == null) {
            return;
        }
        var colStart = range[0] - 1;
        var colEnd = range[1] - 1;
        if (hasMergesInColumns(colStart, colEnd)) {
            postText("含合并单元格的列暂不支持隐藏");
            return;
        }
        saveHistory();
        for (var col = colStart; col <= colEnd; col++) {
            sheet.setColumnHidden(col, true);
            lattLayout.setUserWidth(col + 1, 0, LattLayout.DIMEN_GRAVITY_START);
        }
        var next = range[1] + 1;
        while (next <= ExcelSheet.MAX_COLUMNS && sheet.isColumnHidden(next - 1)) {
            next++;
        }
        if (next > ExcelSheet.MAX_COLUMNS) {
            next = range[0] - 1;
            while (next >= 1 && sheet.isColumnHidden(next - 1)) {
                next--;
            }
        }
        if (next >= 1) {
            selector.selectWholeColumns(next, next);
            afterSelectionChange();
        } else {
            selector.invalidate();
        }
        postText("已隐藏列");
    }

    private void unhideColumns() {
        var hidden = new ArrayList<Integer>(sheet.getHiddenColumns());
        if (hidden.isEmpty()) {
            postText("没有隐藏的列");
            return;
        }
        saveHistory();
        for (var col : hidden) {
            sheet.setColumnHidden(col, false);
            lattLayout.setUserWidth(col + 1, dp2px(sheet.getColumnWidthDp(col)),
                LattLayout.DIMEN_GRAVITY_START);
        }
        selector.invalidate();
        postText("已取消隐藏列");
    }

    private boolean hasMergesInRows(int rowStart, int rowEnd) {
        for (var merge : sheet.getMerges()) {
            if (merge.rowStart() <= rowEnd && merge.rowEnd() >= rowStart) {
                return true;
            }
        }
        return false;
    }

    private boolean hasMergesInColumns(int colStart, int colEnd) {
        for (var merge : sheet.getMerges()) {
            if (merge.colStart() <= colEnd && merge.colEnd() >= colStart) {
                return true;
            }
        }
        return false;
    }

    private void afterSelectionChange() {
        if (selector != null) {
            selector.invalidate();
        }
        syncInput();
        lastTapTime = 0;
        lastTapCol = -1;
        lastTapRow = -1;
    }

    private void selectWholeRowsAfterLayout(int rowStart, int rowEnd) {
        if (lattLayout == null || selector == null) {
            return;
        }
        lattLayout.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                v.removeOnLayoutChangeListener(this);
                selector.selectWholeRows(rowStart, rowEnd);
                afterSelectionChange();
            }
        });
    }

    private void selectWholeColumnsAfterLayout(int colStart, int colEnd) {
        if (lattLayout == null || selector == null) {
            return;
        }
        lattLayout.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                v.removeOnLayoutChangeListener(this);
                selector.selectWholeColumns(colStart, colEnd);
                afterSelectionChange();
            }
        });
    }

    private void reloadGrid() {
        if (lattLayout == null) {
            return;
        }
        configureSheetLayout(lattLayout, sheet);
    }

    private void configureSheetLayout(LattLayout layout, ExcelSheet target) {
        layout.setAdapter(new Adapter(target, layout));
        layout.setDefaultWidth(dp2px(target.getDefaultColumnWidthDp()));
        layout.setDefaultHeight(dp2px(target.getDefaultRowHeightDp()));
        for (var entry : target.getColumnWidthsDp().entrySet()) {
            layout.setUserWidth(entry.getKey() + 1,
                target.isColumnHidden(entry.getKey()) ? 0 : dp2px(entry.getValue()),
                LattLayout.DIMEN_GRAVITY_START);
        }
        for (var col : target.getHiddenColumns()) {
            if (!target.getColumnWidthsDp().containsKey(col)) {
                layout.setUserWidth(col + 1, 0, LattLayout.DIMEN_GRAVITY_START);
            }
        }
        for (var entry : target.getRowHeightsDp().entrySet()) {
            layout.setUserHeight(entry.getKey() + 1,
                target.isRowHidden(entry.getKey()) ? 0 : dp2px(entry.getValue()),
                LattLayout.DIMEN_GRAVITY_START);
        }
        for (var row : target.getHiddenRows()) {
            if (!target.getRowHeightsDp().containsKey(row)) {
                layout.setUserHeight(row + 1, 0, LattLayout.DIMEN_GRAVITY_START);
            }
        }
        layout.setFreezeCols(1 + target.getFrozenColumns());
        layout.setFreezeRows(1 + target.getFrozenRows());
        for (var merge : target.getMerges()) {
            layout.mergeRect(merge.colStart() + 1, merge.rowStart() + 1,
                merge.colEnd() + 1, merge.rowEnd() + 1);
        }
        layout.updateAll();
    }

    private void showSelectionPanel() {
        if (selector == null || lattLayout == null) {
            return;
        }
        if (selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
        if (selector.getColStart() < 1 || selector.getRowStart() < 1) {
            postText("请选择数据区域");
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        if (styleDialog != null) {
            styleDialog.dismiss();
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
        }
        var dialog = new BottomSheetDialog(getActivity(),
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (selectionDialog == dialog) {
                selectionDialog = null;
            }
        });
        selectionDialog = dialog;
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                panel.add(Text(title -> {
                    title.text("选区操作")
                    .textSizeDp(18)
                    .textColor(color(M_COLOR_ON_SURFACE))
                    .typeface(Typeface.BOLD);
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(actionChip("复制", () -> {
                        dialog.dismiss();
                        copySelection();
                    }));
                    line.add(actionChip("剪切", () -> {
                        dialog.dismiss();
                        cutSelection();
                    }));
                    line.add(actionChip("粘贴", () -> {
                        dialog.dismiss();
                        pasteClipboard();
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(actionChip("清除内容", () -> {
                        dialog.dismiss();
                        clearSelectionContents();
                    }));
                    line.add(actionChip("向下填充", () -> {
                        dialog.dismiss();
                        fillDown();
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(actionChip("向右填充", () -> {
                        dialog.dismiss();
                        fillRight();
                    }));
                    line.add(actionChip("批量编辑", () -> {
                        dialog.dismiss();
                        showEditor(true);
                    }));
                }));
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    private Component<Chip, RefText<Chip, ?>> actionChip(String label, Runnable action) {
        return styleCycleChip(label, chip -> action.run());
    }

    private int[] selectedDataRange() {
        if (selector == null || lattLayout == null) {
            return null;
        }
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1) {
            postText("请选择数据区域");
            return null;
        }
        return new int[]{colStart, rowStart, colEnd, rowEnd};
    }

    private void showStylePanel() {
        if (selector == null || lattLayout == null) {
            return;
        }
        if (selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        if (col < 1 || row < 1) {
            postText("请选择数据区域");
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        if (styleDialog != null) {
            styleDialog.dismiss();
        }
        if (selectionDialog != null) {
            selectionDialog.dismiss();
        }
        if (rowColumnDialog != null) {
            rowColumnDialog.dismiss();
        }
        var current = new ExcelCellStyle[]{sheet.getStyle(row - 1, col - 1)};
        var fillColors = new int[]{
            color(M_COLOR_SURFACE_CONTAINER_LOWEST),
            color(M_COLOR_PRIMARY_CONTAINER),
            color(M_COLOR_SECONDARY_CONTAINER),
            color(M_COLOR_TERTIARY_CONTAINER)
        };
        var fillLabels = new String[]{"默认", "主色", "次色", "三级"};
        var textColors = new int[]{
            color(M_COLOR_ON_SURFACE),
            color(X_COLOR_PRIMARY),
            color(X_COLOR_ERROR),
            color(M_COLOR_ON_TERTIARY_CONTAINER)
        };
        var textLabels = new String[]{"默认", "主色", "错误", "三级"};
        var dialog = new BottomSheetDialog(getActivity(),
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (styleDialog == dialog) {
                styleDialog = null;
            }
        });
        styleDialog = dialog;
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                panel.add(Text(title -> {
                    title.text("单元格样式")
                    .textSizeDp(18)
                    .textColor(color(M_COLOR_ON_SURFACE))
                    .typeface(Typeface.BOLD);
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleToggleChip("粗体", current[0].bold(), checked -> {
                        current[0] = current[0].withBold(checked);
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("斜体", current[0].italic(), checked -> {
                        current[0] = current[0].withItalic(checked);
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("下划线", current[0].underline(), checked -> {
                        current[0] = current[0].withUnderline(checked);
                        applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleToggleChip("换行", current[0].wrapText(), checked -> {
                        current[0] = current[0].withWrapText(checked);
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("边框", current[0].border(), checked -> {
                        current[0] = current[0].withBorder(checked);
                        applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("字号 " + styleSizeLabel(current[0].textSizeSp()), chip -> {
                        current[0] = current[0].withTextSizeSp(nextStyleTextSize(current[0].textSizeSp()));
                        chip.setChipText("字号 " + styleSizeLabel(current[0].textSizeSp()));
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("字体 " + styleFontLabel(current[0].fontFamily()), chip -> {
                        current[0] = current[0].withFontFamily(nextStyleFont(current[0].fontFamily()));
                        chip.setChipText("字体 " + styleFontLabel(current[0].fontFamily()));
                        applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("水平 " + styleHorizontalLabel(current[0].horizontal()), chip -> {
                        current[0] = current[0].withHorizontal(nextStyleHorizontal(current[0].horizontal()));
                        chip.setChipText("水平 " + styleHorizontalLabel(current[0].horizontal()));
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("垂直 " + styleVerticalLabel(current[0].vertical()), chip -> {
                        current[0] = current[0].withVertical(nextStyleVertical(current[0].vertical()));
                        chip.setChipText("垂直 " + styleVerticalLabel(current[0].vertical()));
                        applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("填充 " + styleColorLabel(fillColors, fillLabels, current[0].fillColor()), chip -> {
                        var index = nextStyleColorIndex(fillColors, current[0].fillColor());
                        current[0] = current[0].withFillColor(fillColors[index]);
                        chip.setChipText("填充 " + fillLabels[index]);
                        applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("文字 " + styleColorLabel(textColors, textLabels, current[0].textColor()), chip -> {
                        var index = nextStyleColorIndex(textColors, current[0].textColor());
                        current[0] = current[0].withTextColor(textColors[index]);
                        chip.setChipText("文字 " + textLabels[index]);
                        applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("数字 " + styleNumberLabel(current[0].numberFormat()), chip -> {
                        var index = nextStyleStringIndex(STYLE_NUMBER_FORMATS, current[0].numberFormat());
                        current[0] = current[0].withNumberFormat(STYLE_NUMBER_FORMATS[index]);
                        chip.setChipText("数字 " + STYLE_NUMBER_LABELS[index]);
                        applyStyleToSelection(current[0]);
                    }));
                }));
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    private Component<Chip, RefText<Chip, ?>> styleToggleChip(String label, boolean checked,
                                                               Consumer<Boolean> listener) {
        return Text(Chip.class, chip -> {
            chip.width(-2).marginEndDp(8);
            updateToggleChipLabel(chip.ref(), label, checked);
            chip.ref().setCheckable(true);
            chip.ref().setChecked(checked);
            chip.ref().setOnCheckedChangeListener((v, isChecked) -> {
                updateToggleChipLabel(chip.ref(), label, isChecked);
                listener.accept(isChecked);
            });
        });
    }

    private Component<Chip, RefText<Chip, ?>> styleCycleChip(String label, Consumer<Chip> listener) {
        return Text(Chip.class, chip -> {
            chip.width(-2).marginEndDp(8);
            chip.ref().setChipText(label);
            chip.onClick(v -> listener.accept(chip.ref()));
        });
    }

    private void updateToggleChipLabel(Chip chip, String label, boolean checked) {
        chip.setChipText(checked ? "✓ " + label : label);
    }

    private void applyStyleToSelection(ExcelCellStyle style) {
        if (selector == null || lattLayout == null) {
            return;
        }
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1) {
            return;
        }
        saveHistory();
        var styleId = workbook.addStyle(style);
        for (var row = rowStart - 1; row <= rowEnd - 1; row++) {
            for (var col = colStart - 1; col <= colEnd - 1; col++) {
                sheet.setCellStyle(row, col, styleId);
            }
        }
        lattLayout.updateRange(colStart, rowStart, colEnd, rowEnd);
    }

    private String styleSizeLabel(float size) {
        return String.valueOf(Math.round(size));
    }

    private float nextStyleTextSize(float current) {
        for (var size : STYLE_TEXT_SIZES) {
            if (size > current + 0.01f) {
                return size;
            }
        }
        return STYLE_TEXT_SIZES[0];
    }

    private String styleFontLabel(String family) {
        return styleStringLabel(STYLE_FONT_FAMILIES, STYLE_FONT_LABELS, family);
    }

    private String nextStyleFont(String family) {
        return STYLE_FONT_FAMILIES[nextStyleStringIndex(STYLE_FONT_FAMILIES, family)];
    }

    private String styleNumberLabel(String format) {
        return styleStringLabel(STYLE_NUMBER_FORMATS, STYLE_NUMBER_LABELS, format);
    }

    private String styleStringLabel(String[] values, String[] labels, String value) {
        for (var i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return labels[i];
            }
        }
        return "自定义";
    }

    private int nextStyleStringIndex(String[] values, String value) {
        for (var i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return (i + 1) % values.length;
            }
        }
        return 0;
    }

    private String styleHorizontalLabel(ExcelCellStyle.Horizontal horizontal) {
        return switch (horizontal) {
            case LEFT -> "左";
            case CENTER -> "中";
            case RIGHT -> "右";
        };
    }

    private ExcelCellStyle.Horizontal nextStyleHorizontal(ExcelCellStyle.Horizontal horizontal) {
        return switch (horizontal) {
            case LEFT -> ExcelCellStyle.Horizontal.CENTER;
            case CENTER -> ExcelCellStyle.Horizontal.RIGHT;
            case RIGHT -> ExcelCellStyle.Horizontal.LEFT;
        };
    }

    private String styleVerticalLabel(ExcelCellStyle.Vertical vertical) {
        return switch (vertical) {
            case TOP -> "上";
            case MIDDLE -> "中";
            case BOTTOM -> "下";
        };
    }

    private ExcelCellStyle.Vertical nextStyleVertical(ExcelCellStyle.Vertical vertical) {
        return switch (vertical) {
            case TOP -> ExcelCellStyle.Vertical.MIDDLE;
            case MIDDLE -> ExcelCellStyle.Vertical.BOTTOM;
            case BOTTOM -> ExcelCellStyle.Vertical.TOP;
        };
    }

    private String styleColorLabel(int[] colors, String[] labels, int color) {
        for (var i = 0; i < colors.length; i++) {
            if (colors[i] == color) {
                return labels[i];
            }
        }
        return "自定义";
    }

    private int nextStyleColorIndex(int[] colors, int color) {
        for (var i = 0; i < colors.length; i++) {
            if (colors[i] == color) {
                return (i + 1) % colors.length;
            }
        }
        return 0;
    }

    private void copySelection() {
        var range = selectedDataRange();
        if (range == null || !captureClipboard(range)) {
            return;
        }
        postText("已复制");
    }

    private void cutSelection() {
        var range = selectedDataRange();
        if (range == null || !captureClipboard(range)) {
            return;
        }
        saveHistory();
        var sheetRowStart = range[1] - 1;
        var sheetColStart = range[0] - 1;
        var sheetRowEnd = range[3] - 1;
        var sheetColEnd = range[2] - 1;
        for (var merge : sheet.getContainedMerges(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd)) {
            if (!lattLayout.unmergeMaster(merge.colStart() + 1, merge.rowStart() + 1)) {
                postText("剪切失败");
                return;
            }
            sheet.unmerge(merge.rowStart(), merge.colStart());
        }
        sheet.clearRange(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd);
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已剪切");
    }

    private void clearSelectionContents() {
        var range = selectedDataRange();
        if (range == null) {
            return;
        }
        var sheetRowStart = range[1] - 1;
        var sheetColStart = range[0] - 1;
        var sheetRowEnd = range[3] - 1;
        var sheetColEnd = range[2] - 1;
        saveHistory();
        sheet.clearContents(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd);
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已清除内容");
    }

    private void fillDown() {
        var range = selectedDataRange();
        if (range == null) {
            return;
        }
        var sheetRowStart = range[1] - 1;
        var sheetColStart = range[0] - 1;
        var sheetRowEnd = range[3] - 1;
        var sheetColEnd = range[2] - 1;
        if (sheetRowEnd <= sheetRowStart) {
            postText("至少需要选择两行");
            return;
        }
        if (!sheet.getContainedMerges(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd).isEmpty()) {
            postText("选区包含合并单元格，暂不支持填充");
            return;
        }
        saveHistory();
        var sources = snapshotCells(sheetRowStart, sheetColStart, sheetRowStart, sheetColEnd,
            sheetRowStart, sheetColStart);
        sheet.clearRange(sheetRowStart + 1, sheetColStart, sheetRowEnd, sheetColEnd);
        for (var row = sheetRowStart + 1; row <= sheetRowEnd; row++) {
            for (var source : sources) {
                applyClipboardCell(row, sheetColStart + source.col(), source);
            }
        }
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已向下填充");
    }

    private void fillRight() {
        var range = selectedDataRange();
        if (range == null) {
            return;
        }
        var sheetRowStart = range[1] - 1;
        var sheetColStart = range[0] - 1;
        var sheetRowEnd = range[3] - 1;
        var sheetColEnd = range[2] - 1;
        if (sheetColEnd <= sheetColStart) {
            postText("至少需要选择两列");
            return;
        }
        if (!sheet.getContainedMerges(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd).isEmpty()) {
            postText("选区包含合并单元格，暂不支持填充");
            return;
        }
        saveHistory();
        var sources = snapshotCells(sheetRowStart, sheetColStart, sheetRowEnd, sheetColStart,
            sheetRowStart, sheetColStart);
        sheet.clearRange(sheetRowStart, sheetColStart + 1, sheetRowEnd, sheetColEnd);
        for (var col = sheetColStart + 1; col <= sheetColEnd; col++) {
            for (var source : sources) {
                applyClipboardCell(sheetRowStart + source.row(), col, source);
            }
        }
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已向右填充");
    }

    private void pasteClipboard() {
        var range = selectedDataRange();
        if (range == null) {
            return;
        }
        if (clipboard == null) {
            postText("剪贴板为空");
            return;
        }
        var targetRowStart = range[1] - 1;
        var targetColStart = range[0] - 1;
        if (targetRowStart + clipboard.rows() > ExcelSheet.MAX_ROWS
                || targetColStart + clipboard.cols() > ExcelSheet.MAX_COLUMNS) {
            postText("粘贴范围超出工作表");
            return;
        }
        var targetRowEnd = targetRowStart + clipboard.rows() - 1;
        var targetColEnd = targetColStart + clipboard.cols() - 1;
        var targetMerges = new ArrayList<ExcelMerge>();
        for (var merge : sheet.getMerges()) {
            if (!merge.intersects(targetRowStart, targetColStart, targetRowEnd, targetColEnd)) {
                continue;
            }
            if (!merge.isInside(targetRowStart, targetColStart, targetRowEnd, targetColEnd)) {
                postText("粘贴区域与合并单元格部分重叠");
                return;
            }
            targetMerges.add(merge);
        }
        for (var merge : clipboard.merges()) {
            var rowStart = targetRowStart + merge.rowStart();
            var colStart = targetColStart + merge.colStart();
            var rowEnd = targetRowStart + merge.rowEnd();
            var colEnd = targetColStart + merge.colEnd();
            if (rowStart < 0 || colStart < 0 || rowEnd >= ExcelSheet.MAX_ROWS
                    || colEnd >= ExcelSheet.MAX_COLUMNS) {
                postText("粘贴范围超出工作表");
                return;
            }
            if (sheet.getFrozenRows() > 0 && rowStart < sheet.getFrozenRows()
                    && rowEnd >= sheet.getFrozenRows()) {
                postText("粘贴的合并区域不能跨越冻结窗格");
                return;
            }
            if (sheet.getFrozenColumns() > 0 && colStart < sheet.getFrozenColumns()
                    && colEnd >= sheet.getFrozenColumns()) {
                postText("粘贴的合并区域不能跨越冻结窗格");
                return;
            }
        }
        saveHistory();
        for (var merge : targetMerges) {
            if (!lattLayout.unmergeMaster(merge.colStart() + 1, merge.rowStart() + 1)) {
                postText("粘贴失败");
                return;
            }
            sheet.unmerge(merge.rowStart(), merge.colStart());
        }
        sheet.clearRange(targetRowStart, targetColStart, targetRowEnd, targetColEnd);
        for (var cell : clipboard.cells()) {
            applyClipboardCell(targetRowStart + cell.row(), targetColStart + cell.col(), cell);
        }
        for (var merge : clipboard.merges()) {
            var rowStart = targetRowStart + merge.rowStart();
            var colStart = targetColStart + merge.colStart();
            var rowEnd = targetRowStart + merge.rowEnd();
            var colEnd = targetColStart + merge.colEnd();
            try {
                if (lattLayout.mergeRect(colStart + 1, rowStart + 1, colEnd + 1, rowEnd + 1) == null) {
                    postText("粘贴失败");
                    return;
                }
            } catch (RuntimeException e) {
                postText(e.getMessage() != null ? e.getMessage() : "粘贴失败");
                return;
            }
            sheet.merge(rowStart, colStart, rowEnd, colEnd);
        }
        lattLayout.updateRange(targetColStart + 1, targetRowStart + 1, targetColEnd + 1, targetRowEnd + 1);
        selector.invalidate();
        postText("已粘贴");
    }

    private boolean captureClipboard(int[] range) {
        var rowStart = range[1] - 1;
        var colStart = range[0] - 1;
        var rowEnd = range[3] - 1;
        var colEnd = range[2] - 1;
        var cells = snapshotCells(rowStart, colStart, rowEnd, colEnd, rowStart, colStart);
        var merges = new ArrayList<ClipboardMerge>();
        for (var merge : sheet.getContainedMerges(rowStart, colStart, rowEnd, colEnd)) {
            merges.add(new ClipboardMerge(
                merge.rowStart() - rowStart, merge.colStart() - colStart,
                merge.rowEnd() - rowStart, merge.colEnd() - colStart
            ));
        }
        clipboard = new SheetClipboard(rowEnd - rowStart + 1, colEnd - colStart + 1, cells, merges);
        return true;
    }

    private List<ClipboardCell> snapshotCells(int rowStart, int colStart, int rowEnd, int colEnd,
                                             int originRow, int originCol) {
        var cells = new ArrayList<ClipboardCell>();
        for (var row = rowStart; row <= rowEnd; row++) {
            for (var col = colStart; col <= colEnd; col++) {
                var cell = sheet.getCell(row, col);
                if (cell == null) {
                    continue;
                }
                cells.add(new ClipboardCell(
                    row - originRow, col - originCol, cell.getType(), cell.getText(),
                    cell.getNumber(), cell.getBoolean(), cell.getStyleId()
                ));
            }
        }
        return cells;
    }

    private void applyClipboardCell(int row, int col, ClipboardCell source) {
        var styleId = source.styleId();
        switch (source.type()) {
            case BLANK -> {
                if (styleId >= 0) {
                    sheet.setCellStyle(row, col, styleId);
                }
            }
            case TEXT -> sheet.setText(row, col, source.text()).setStyleId(styleId);
            case NUMBER -> sheet.setNumber(row, col, source.number()).setStyleId(styleId);
            case BOOLEAN -> sheet.setBoolean(row, col, source.bool()).setStyleId(styleId);
            case FORMULA -> sheet.setFormula(row, col, source.text()).setStyleId(styleId);
            case ERROR -> sheet.setError(row, col, source.text()).setStyleId(styleId);
        }
    }

    private void mergeSelection() {
        if (selector == null || lattLayout == null) {
            return;
        }
        if (selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1) {
            postText("请选择数据区域");
            return;
        }
        if (colStart == colEnd && rowStart == rowEnd) {
            postText("至少需要两个单元格");
            return;
        }
        var sheetRowStart = rowStart - 1;
        var sheetColStart = colStart - 1;
        var sheetRowEnd = rowEnd - 1;
        var sheetColEnd = colEnd - 1;
        try {
            sheet.validateMerge(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd);
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        saveHistory();
        var oldMerges = sheet.getContainedMerges(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd);
        for (var oldMerge : oldMerges) {
            if (!lattLayout.unmergeMaster(oldMerge.colStart() + 1, oldMerge.rowStart() + 1)) {
                restoreMergeLayouts(oldMerges);
                postText("合并失败");
                return;
            }
        }
        try {
            var merged = lattLayout.mergeRect(colStart, rowStart, colEnd, rowEnd);
            if (merged == null) {
                restoreMergeLayouts(oldMerges);
                postText("合并失败");
                return;
            }
        } catch (RuntimeException e) {
            restoreMergeLayouts(oldMerges);
            postText(e.getMessage() != null ? e.getMessage() : "合并失败");
            return;
        }
        try {
            sheet.merge(sheetRowStart, sheetColStart, sheetRowEnd, sheetColEnd);
        } catch (IllegalArgumentException e) {
            lattLayout.unmergeMaster(colStart, rowStart);
            restoreMergeLayouts(oldMerges);
            postText(e.getMessage());
            return;
        }
        selector.invalidate();
        postText("已合并");
    }

    private void unmergeSelection() {
        if (selector == null || lattLayout == null) {
            return;
        }
        var row = selector.getRowStart();
        var col = selector.getColStart();
        if (col < 1 || row < 1) {
            postText("请选择数据区域");
            return;
        }
        var merge = sheet.getMergeAt(row - 1, col - 1);
        if (merge == null) {
            postText("当前单元格未合并");
            return;
        }
        if (!lattLayout.unmergeMaster(merge.colStart() + 1, merge.rowStart() + 1)) {
            postText("取消合并失败");
            return;
        }
        saveHistory();
        try {
            sheet.unmerge(merge.rowStart(), merge.colStart());
        } catch (IllegalArgumentException e) {
            restoreMergeLayouts(java.util.Collections.singletonList(merge));
            postText(e.getMessage());
            return;
        }
        selector.invalidate();
        postText("已取消合并");
    }

    private void restoreMergeLayouts(List<ExcelMerge> merges) {
        if (lattLayout == null) {
            return;
        }
        for (var merge : merges) {
            try {
                lattLayout.mergeRect(merge.colStart() + 1, merge.rowStart() + 1,
                    merge.colEnd() + 1, merge.rowEnd() + 1);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private boolean onCellLongPress(int col, int row) {
        if (col == 0 && row == 0) {
            return false;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        if (col == 0) {
            selector.selectWholeRows(row, row);
            syncInput();
            lastTapTime = 0;
            lastTapCol = -1;
            lastTapRow = -1;
            showRowColumnPanel();
            return true;
        }
        if (row == 0) {
            selector.selectWholeColumns(col, col);
            syncInput();
            lastTapTime = 0;
            lastTapCol = -1;
            lastTapRow = -1;
            showRowColumnPanel();
            return true;
        }
        if (col < 1 || row < 1) {
            return false;
        }
        var target = normalizeSelectionForMerges(col, row, col, row);
        selector.selectRangeImmediate(target[0], target[1], target[2], target[3]);
        syncInput();
        lastTapTime = 0;
        lastTapCol = -1;
        lastTapRow = -1;
        showEditMenu();
        return true;
    }

    // 双击列头:测完整列，取最大宽度
    private void autoFitColumn(int col) {
        if (measureHolder == null) {
            return;
        }
        var maxWidth = new int[1];
        sheet.visitColumn(col, (row, cellCol, cell) -> {
            var style = sheet.getStyle(row, cellCol);
            var text = cell.getDisplayText(style.numberFormat());
            if (text.isEmpty()) {
                return;
            }
            bindMeasureHolder(style, text);
            measureHolder.measure(false, true, 0, lattLayout.getRowHeight(row + 1));
            maxWidth[0] = Math.max(maxWidth[0], measureHolder.getMeasuredWidth());
        });
        if (maxWidth[0] > 0) {
            saveHistory();
            sheet.setColumnWidthDp(col, pxToDp(maxWidth[0]));
            lattLayout.setUserWidth(col + 1, maxWidth[0], LattLayout.DIMEN_GRAVITY_START);
            selector.invalidate();
        }
    }

    // 双击行头:按各列当前宽度测完整行，取最大高度
    private void autoFitRow(int row) {
        if (measureHolder == null) {
            return;
        }
        var maxHeight = new int[1];
        sheet.visitRow(row, (cellRow, col, cell) -> {
            var style = sheet.getStyle(cellRow, col);
            var text = cell.getDisplayText(style.numberFormat());
            if (text.isEmpty()) {
                return;
            }
            bindMeasureHolder(style, text);
            measureHolder.measure(true, false, lattLayout.getColWidth(col + 1), 0);
            maxHeight[0] = Math.max(maxHeight[0], measureHolder.getMeasuredHeight());
        });
        if (maxHeight[0] > 0) {
            saveHistory();
            sheet.setRowHeightDp(row, pxToDp(maxHeight[0]));
            lattLayout.setUserHeight(row + 1, maxHeight[0], LattLayout.DIMEN_GRAVITY_START);
            selector.invalidate();
        }
    }

    private void freezeAtSelectedCell() {
        if (selector == null || lattLayout == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        if (col < 1 || row < 1) {
            return;
        }
        var frozenColumns = col - 1;
        var frozenRows = row - 1;
        if (sheet.hasMergeCrossingFreeze(frozenColumns, frozenRows)) {
            postText("冻结窗格不能切开合并单元格");
            return;
        }
        saveHistory();
        sheet.setFrozenColumns(frozenColumns);
        sheet.setFrozenRows(frozenRows);
        lattLayout.setFreezeCols(1 + frozenColumns);
        lattLayout.setFreezeRows(1 + frozenRows);
        selector.invalidate();
    }

    private void scheduleEditMenu() {
        cancelPendingEditMenu();
        pendingEditMenu = () -> {
            pendingEditMenu = null;
            showEditMenu();
        };
        selector.postDelayed(pendingEditMenu, DOUBLE_TAP_TIMEOUT);
    }

    private void cancelPendingEditMenu() {
        if (pendingEditMenu != null && selector != null) {
            selector.removeCallbacks(pendingEditMenu);
        }
        pendingEditMenu = null;
    }

    private void dismissEditMenu() {
        if (editMenu != null && editMenu.isShowing()) {
            editMenu.dismiss();
        }
    }

    // 单元格操作菜单
    private PopupWindow createEditMenu(boolean merged) {
        var menu = Linear(panel -> {
            panel.widthDp(120)
            .paddingDp(4)
            .vertical();
            panel.background(panelBackground(color(M_COLOR_SURFACE_CONTAINER_HIGH), 12, 1, color(M_COLOR_OUTLINE_VARIANT)));
            panel.add(Text(item -> {
                item.size(-1, -2)
                .text("编辑")
                .textSizeDp(15)
                .textColor(color(M_COLOR_ON_SURFACE))
                .paddingDp(16, 10, 16, 10)
                .background(drawable(android.R.attr.selectableItemBackground))
                .onClick(v -> {
                    dismissEditMenu();
                    showEditor();
                });
            }));
            panel.add(Text(item -> {
                item.size(-1, -2)
                .text("冻结窗格")
                .textSizeDp(15)
                .textColor(color(M_COLOR_ON_SURFACE))
                .paddingDp(16, 10, 16, 10)
                .background(drawable(android.R.attr.selectableItemBackground))
                .onClick(v -> {
                    dismissEditMenu();
                    freezeAtSelectedCell();
                });
            }));
            if (merged) {
                panel.add(Text(item -> {
                    item.size(-1, -2)
                    .text("取消合并")
                    .textSizeDp(15)
                    .textColor(color(M_COLOR_ON_SURFACE))
                    .paddingDp(16, 10, 16, 10)
                    .background(drawable(android.R.attr.selectableItemBackground))
                    .onClick(v -> {
                        dismissEditMenu();
                        unmergeSelection();
                    });
                }));
            }
        }).get();
        var width = dp2px(120);
        menu.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        var popup = new PopupWindow(menu, width, menu.getMeasuredHeight(), true);
        popup.setOutsideTouchable(true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        return popup;
    }

    private void showEditMenu() {
        if (selector == null || lattLayout == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        if (col < 1 || row < 1) {
            return;
        }
        if (editMenu != null && editMenu.isShowing()) {
            editMenu.dismiss();
        }
        editMenu = createEditMenu(sheet.getMergeAt(row - 1, col - 1) != null);
        var display = new Rect();
        selector.getWindowVisibleDisplayFrame(display);
        var menuWidth = editMenu.getWidth();
        var menuHeight = editMenu.getHeight();
        if (display.width() <= 0 || display.height() <= 0) {
            return;
        }
        try {
            var location = new int[2];
            lattLayout.getLocationOnScreen(location);
            var cellLeft = location[0] + (int) lattLayout.getColX(col);
            var cellTop = location[1] + (int) lattLayout.getRowY(row);
            var cellBottom = cellTop + lattLayout.getRowHeight(row);
            var gap = dp2px(4);
            var x = Math.max(display.left, Math.min(cellLeft, display.right - menuWidth));
            var y = cellBottom + gap;
            if (y + menuHeight > display.bottom) {
                y = cellTop - menuHeight - gap;
            }
            y = Math.max(display.top, Math.min(y, display.bottom - menuHeight));
            editMenu.showAtLocation(selector, Gravity.TOP | Gravity.START, x, y);
        } catch (RuntimeException ignored) {
        }
    }

    private void showEditor() {
        showEditor(false);
    }

    private void showEditor(boolean batch) {
        if (selector == null || editorLayer == null || inputEdit == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        if (col < 1 || row < 1) {
            return;
        }
        cancelPendingEditMenu();
        dismissEditMenu();
        batchEditing = batch;
        syncInput();
        editorShowing = true;
        imeVisible = false;
        editorLayer.setVisibility(View.VISIBLE);
        inputEdit.requestFocus();
        inputEdit.setSelection(inputEdit.getText() == null ? 0 : inputEdit.getText().length());
        inputEdit.post(() -> {
            if (!editorShowing) {
                return;
            }
            var imm = (InputMethodManager) getActivity().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(inputEdit, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    // 输入层隐藏;IME 已自行关闭时不重复收键盘
    private void hideEditor(boolean hideIme) {
        if (editorLayer == null) {
            return;
        }
        editorLayer.setVisibility(View.GONE);
        editorShowing = false;
        batchEditing = false;
        imeVisible = false;
        lastTapTime = 0;
        lastTapCol = -1;
        lastTapRow = -1;
        if (hideIme) {
            hideKeyboard();
        } else if (inputEdit != null) {
            inputEdit.clearFocus();
        }
    }

    private String selectionAddress(int col, int row) {
        if (col == 0 && row == 0) {
            return "—";
        }
        if (row == 0) {
            return excelColumnName(col) + " 列";
        }
        if (col == 0) {
            return row + " 行";
        }
        return excelColumnName(col) + row;
    }

    private String cellText(int col, int row) {
        return cellText(sheet, col, row);
    }

    private String cellText(ExcelSheet target, int col, int row) {
        if (row == 0 && col != 0) {
            return excelColumnName(col);
        }
        if (col == 0 && row != 0) {
            return String.valueOf(row);
        }
        var cell = target.getCell(row - 1, col - 1);
        return cell == null ? "" : cell.getDisplayText(target.getStyle(row - 1, col - 1).numberFormat());
    }

    private Drawable panelBackground(int fill, float radiusDp, float strokeDp, int strokeColor) {
        var bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp2px(radiusDp));
        if (strokeDp > 0) {
            bg.setStroke(dp2px(strokeDp), strokeColor);
        }
        return bg;
    }

    private Drawable buttonBackground() {
        var bg = panelBackground(color(X_COLOR_PRIMARY), 20, 0, 0);
        return new LayerDrawable(new Drawable[] {
            bg, drawable(android.R.attr.selectableItemBackground)
        });
    }

    private Drawable gridBackground(ExcelCellStyle style, boolean ripple) {
        var bg = new GradientDrawable();
        bg.setColor(style.fillColor());
        if (style.border()) {
            bg.setStroke(dp2px(1), color(X_COLOR_PRIMARY));
        } else {
            bg.setStroke((int) dpToPx(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        }
        if (!ripple) {
            return bg;
        }
        return new LayerDrawable(new Drawable[] {
            bg, drawable(android.R.attr.selectableItemBackground)
        });
    }

    private TextHolder textHolder(ExcelCellStyle style) {
        return new TextHolder(Text(text -> applyTextStyle(text, style)));
    }

    private void bindMeasureHolder(ExcelCellStyle style, String text) {
        applyTextStyle(measureHolder.text, style);
        measureHolder.text.text(text);
    }

    private void applyTextStyle(RefText<TextView, ?> text, ExcelCellStyle style) {
        var view = text.ref();
        text.size(-2, -2)
        .textSizeDp(style.textSizeSp())
        .textColor(style.textColor())
        .gravity(gravity(style))
        .paddingHorizontalDp(8)
        .paddingVerticalDp(6)
        .background(gridBackground(style, true));
        var typeface = 0;
        if (style.bold()) {
            typeface |= Typeface.BOLD;
        }
        if (style.italic()) {
            typeface |= Typeface.ITALIC;
        }
        view.setTypeface(Typeface.create(style.fontFamily(), typeface));
        if (style.underline()) {
            view.setPaintFlags(view.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        } else {
            view.setPaintFlags(view.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        }
        view.setSingleLine(!style.wrapText());
        view.setEllipsize(style.wrapText() ? null : TextUtils.TruncateAt.END);
    }

    private int gravity(ExcelCellStyle style) {
        var h = switch (style.horizontal()) {
            case LEFT -> Gravity.START;
            case CENTER -> Gravity.CENTER_HORIZONTAL;
            case RIGHT -> Gravity.END;
        };
        var v = switch (style.vertical()) {
            case TOP -> Gravity.TOP;
            case MIDDLE -> Gravity.CENTER_VERTICAL;
            case BOTTOM -> Gravity.BOTTOM;
        };
        return h | v;
    }

    private class Adapter extends LattLayout.Adapter {

        private final ExcelSheet targetSheet;
        private final LattLayout targetLayout;

        public Adapter(ExcelSheet targetSheet, LattLayout targetLayout) {
            this.targetSheet = targetSheet;
            this.targetLayout = targetLayout;
        }

        @Override
        public int getLeftBound() {
        	return 0;
        }

        @Override
        public int getTopBound() {
        	return 0;
        }

        @Override
        public int getRightBound() {
            return ExcelSheet.MAX_COLUMNS;
        }

        @Override
        public int getBottomBound() {
            return ExcelSheet.MAX_ROWS;
        }

        @Override
        public LattLayout.LattHolder onCreateLattHolder(int type) {
            if (type >= STYLE_TYPE_BASE) {
                return textHolder(workbook.getStyle(type - STYLE_TYPE_BASE));
            }
            if (type == LATT_TYPE_CORNER) {
                return new CornerHolder();
            }
            return textHolder(navStyle);
        }

        @Override
        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
            var type = getHolderType(col, row);
            if (type == LATT_TYPE_NAV) {
                var t = (TextHolder) holder;
                t.text.text(
                    row == 0
                    ? excelColumnName(col)
                    : String.valueOf(row)
                );
                t.text.ref().measure(-2, -2);
                var w = t.text.ref().getMeasuredWidth();
                if (w > leftNavWidth) {
                    leftNavWidth = w;
                    runOnUI(() -> targetLayout.setUserWidth(0, w, LattLayout.DIMEN_GRAVITY_START));
                }
            } else if (type >= STYLE_TYPE_BASE) {
                var t = (TextHolder) holder;
                t.text.text(cellText(targetSheet, col, row));
            }
        }

        @Override
        public int getHolderType(int col, int row) {
            if (col == 0 && row == 0) {
                return LATT_TYPE_CORNER;
            }
            if ((col == 0 && row != 0) || (col != 0 && row == 0)) {
                return LATT_TYPE_NAV;
            }
            return STYLE_TYPE_BASE + targetSheet.getStyleId(row - 1, col - 1);
        }

    }

    private class Holder extends LattLayout.LattHolder {

        public Holder(View view) {
            super(view);
        }

        // 选择自己
        public void select() {
            onCellTap(getCol(), getRow());
        }

    }

    private class TextHolder extends Holder {

        public final RefText<TextView,?> text;

        public TextHolder(Component<TextView,RefText<TextView,?>> ref) {
            super(ref.get());
            text = ref.with();
            text.onClick(v -> {
                select();
            });
            text.onLongClick(v -> onCellLongPress(getCol(), getRow()));
            text.onLongClick(true);
        }

    }

    private class CornerView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public CornerView() {
            super(myContext());
            paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            var size = Math.min(getWidth(), getHeight()) * 0.38f;
            var path = new Path();
            path.moveTo(getWidth() - size, getHeight());
            path.lineTo(getWidth(), getHeight() - size);
            path.lineTo(getWidth(), getHeight());
            path.close();
            canvas.drawPath(path, paint);
        }

    }

    private class CornerHolder extends Holder {

        public CornerHolder() {
            super(new CornerView());
            contentView.setBackground(gridBackground(navStyle, true));
            contentView.setOnClickListener(v -> scrollToOrigin());
        }

    }

    public static String excelColumnName(int columnIndex) {
        if (columnIndex < 1 || columnIndex > ExcelSheet.MAX_COLUMNS) {
            throw new IllegalArgumentException("columnIndex must be in [1, " + ExcelSheet.MAX_COLUMNS + "]");
        }

        var sb = new StringBuilder(8);
        var n = columnIndex;

        while (n > 0) {
            n--;
            sb.append((char) ('A' + n % 26));
            n /= 26;
        }

        return sb.reverse().toString();
    }


}
