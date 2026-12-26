package com.ahheng.latt2d.demo.grid.excel;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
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
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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

import java.util.ArrayList;
import java.util.List;

// Excel 表格编辑器
public class ExcelGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final static int LATT_TYPE_CORNER = 0; // 左上角
    private final static int LATT_TYPE_NAV = 1; // 导航栏
    private final static int STYLE_TYPE_BASE = 100; // 单元格样式持有者类型起点
    private final static long DOUBLE_TAP_TIMEOUT = 200; // 双击判定时长(毫秒)

    private ExcelWorkbook workbook; // 工作簿
    ExcelSheet sheet; // 当前工作表
    private ExcelCellStyle defaultStyle; // 默认单元格样式
    private ExcelCellStyle headerStyle; // 表头样式
    private ExcelCellStyle navStyle; // 导航栏样式
    LattLayout lattLayout; // 主渲染控件
    ExcelSelector selector; // 选择器
    private TextHolder measureHolder; // 长期持有的唯一测量 Holder
    private View editorLayer; // 输入层
    private View bottomBar; // 底部输入栏
    private TextInputLayout inputLayout; // 输入框外框
    private TextInputEditText inputEdit; // 单元格输入框
    private Chip confirmButton; // 确认编辑
    private Chip editButton; // 底部编辑
    private Chip mergeButton; // 底部合并/取消合并
    private Chip styleButton; // 底部样式
    private Chip selectionButton; // 底部选区
    private Chip rowColumnButton; // 底部行列
    BottomSheetDialog styleDialog; // 样式面板
    BottomSheetDialog selectionDialog; // 选区操作面板
    BottomSheetDialog rowColumnDialog; // 行列操作面板
    private ExcelGridPanels panels; // 底部操作面板
    private PopupMenu sheetMenu; // 工作表标签菜单
    private NoSwipeViewPager sheetPager; // 工作表分页
    private SheetPagerAdapter sheetPagerAdapter; // 工作表分页适配器
    private final List<SheetPage> sheetPages = new ArrayList<>(); // 工作表页面
    private SheetPage activePage; // 当前工作表页面
    private LinearLayout sheetTabs; // 工作表标签
    private HorizontalScrollView sheetTabsScroll; // 工作表标签滚动
    private final ExcelGridClipboard clipboard = new ExcelGridClipboard(); // 内部剪贴板
    private final ExcelGridHistory history = new ExcelGridHistory(); // 撤销/重做历史
    private MenuItem undoMenuItem; // 撤销菜单项
    private MenuItem redoMenuItem; // 重做菜单项
    private ActivityResultLauncher<String[]> openXlsxLauncher; // 打开 xlsx
    private ActivityResultLauncher<String> createXlsxLauncher; // 保存 xlsx
    private boolean resizeHistoryPending; // 尺寸拖动是否已准备历史
    private boolean editorShowing; // 输入层是否显示
    private boolean batchEditing; // 是否批量编辑选区
    private boolean imeVisible; // 输入法是否已展开
    private long lastTapTime; // 上次点击时间
    private int lastTapCol = -1; // 上次点击列
    private int lastTapRow = -1; // 上次点击行
    private int selectCol = 1; // 当前选中列
    private int selectRow = 1; // 当前选中行

    private class SheetPage {
        ExcelSheet sheet;
        View root;
        LattLayout lattLayout;
        ExcelSelector selector;
        LayoutScope.LayoutEventListener layoutListener;
        int leftNavWidth; // 左侧导航栏宽度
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
                configureSheetLayout(page, layout, target);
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
        panels = new ExcelGridPanels(getActivity(), this);
        registerXlsxLaunchers();
        getActivity().getWindow().setSoftInputMode(
            (getActivity().getWindow().getAttributes().softInputMode & ~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        setTitle("Excel 表格");
        defaultStyle = new ExcelCellStyle(
            color(M_COLOR_SURFACE_CONTAINER_LOWEST),
            color(M_COLOR_ON_SURFACE),
            14f, false, false, false,
            ExcelCellStyle.Horizontal.LEFT,
            ExcelCellStyle.Vertical.MIDDLE,
            false
        );
        headerStyle = new ExcelCellStyle(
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
        ).withBorder(true);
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
                    editButton = chip.ref();
                    editButton.setChipText("编辑");
                    chip.onClick(v -> {
                        if (selectionIsSingleCell()) {
                            showEditor();
                        } else {
                            showEditor(true);
                        }
                    });
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    mergeButton = chip.ref();
                    mergeButton.setChipText("合并");
                    chip.onClick(v -> {
                        if (isSelectionExactMerge()) {
                            unmergeSelection();
                        } else {
                            mergeSelection();
                        }
                    });
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    styleButton = chip.ref();
                    styleButton.setChipText("样式");
                    chip.onClick(v -> showStylePanel());
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    selectionButton = chip.ref();
                    selectionButton.setChipText("选区");
                    chip.onClick(v -> showSelectionPanel());
                }));
                tools.add(Text(Chip.class, chip -> {
                    chip.width(-2);
                    chip.marginStartDp(8);
                    rowColumnButton = chip.ref();
                    rowColumnButton.setChipText("行列");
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
                    input.add(Text(Chip.class, btn -> {
                        confirmButton = btn.ref();
                        btn.heightDp(40)
                        .marginRightDp(0)
                        .marginVerticalDp(6)
                        .onClick(v -> {
                            commitInput();
                            hideEditor(true);
                        });
                        var chip = btn.ref();
                        chip.setChipText("确定");
                        chip.setTextSize(15);
                        chip.setTextColor(color(M_COLOR_ON_PRIMARY));
                        chip.setTypeface(Typeface.DEFAULT_BOLD);
                        chip.setGravity(Gravity.CENTER);
                        chip.setChipBackgroundColor(ColorStateList.valueOf(color(X_COLOR_PRIMARY)));
                        chip.setChipStrokeWidth(0f);
                        chip.setChipIconVisible(false);
                        chip.setCloseIconVisible(false);
                        chip.setCheckable(false);
                        chip.setEnsureMinTouchTargetSize(false);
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
        if (editorShowing) {
            hideEditor(true);
        }
        dismissPanels();
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
        }
    }

    void dismissPanels() {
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
        input.setBackground(null);
        input.setPadding(dp2px(12), dp2px(8), dp2px(12), dp2px(8));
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
        addMenuItem("打开 xlsx").setOnMenuItemClickListener(item -> {
            openXlsxLauncher.launch(new String[]{ExcelXlsx.MIME});
            return true;
        });
        addMenuItem("保存 xlsx").setOnMenuItemClickListener(item -> {
            createXlsxLauncher.launch("Excel表格.xlsx");
            return true;
        });
        updateHistoryMenu();
    }

    private void registerXlsxLaunchers() {
        openXlsxLauncher = getActivity().registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::loadXlsx);
        createXlsxLauncher = getActivity().registerForActivityResult(
            new ActivityResultContracts.CreateDocument(ExcelXlsx.MIME), this::saveXlsx);
    }

    // 读取 xlsx 文件后替换当前工作簿
    private void loadXlsx(Uri uri) {
        if (uri == null) {
            return;
        }
        postText("正在打开 xlsx...");
        var fallback = defaultStyle;
        new Thread(() -> {
            try (var in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    runOnUI(() -> postText("无法打开文件"));
                    return;
                }
                var loaded = ExcelXlsx.read(in, fallback);
                runOnUI(() -> applyLoadedWorkbook(loaded));
            } catch (Exception e) {
                runOnUI(() -> postText("打开失败：" + e.getMessage()));
            }
        }).start();
    }

    private void applyLoadedWorkbook(ExcelWorkbook loaded) {
        if (loaded == null || sheetPager == null) {
            return;
        }
        history.clear();
        clipboard.clear();
        resizeHistoryPending = false;
        restoreWorkbook(loaded, false);
        updateHistoryMenu();
        postText("已打开 " + loaded.getSheets().size() + " 个工作表");
    }

    // 把当前工作区写入 xlsx，包括初始自动创建的默认数据
    private void saveXlsx(Uri uri) {
        if (uri == null) {
            return;
        }
        var target = workbook.copy();
        postText("正在保存 xlsx...");
        new Thread(() -> {
            try (var out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    runOnUI(() -> postText("无法写入文件"));
                    return;
                }
                ExcelXlsx.write(target, out);
                runOnUI(() -> postText("已保存 xlsx"));
            } catch (Exception e) {
                runOnUI(() -> postText("保存失败：" + e.getMessage()));
            }
        }).start();
    }

    private void saveHistory() {
        history.save(workbook);
        updateHistoryMenu();
    }

    private void pushHistory(ExcelWorkbook snapshot) {
        history.push(snapshot);
        updateHistoryMenu();
    }

    private void updateHistoryMenu() {
        if (undoMenuItem != null) {
            undoMenuItem.setEnabled(history.canUndo());
        }
        if (redoMenuItem != null) {
            redoMenuItem.setEnabled(history.canRedo());
        }
    }

    private void undo() {
        var previous = history.undo(workbook);
        if (previous == null) {
            return;
        }
        restoreWorkbook(previous);
        updateHistoryMenu();
        postText("已撤销");
    }

    private void redo() {
        var next = history.redo(workbook);
        if (next == null) {
            return;
        }
        restoreWorkbook(next);
        updateHistoryMenu();
        postText("已重做");
    }

    // 用历史快照替换工作簿，并重建各工作表页面
    private void restoreWorkbook(ExcelWorkbook snapshot) {
        restoreWorkbook(snapshot, true);
    }

    private void restoreWorkbook(ExcelWorkbook snapshot, boolean keepStyles) {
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
        if (keepStyles) {
            snapshot.mergeStylesFrom(workbook);
        }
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
        updateBottomButtons();
        if (selector == null || inputLayout == null || inputEdit == null || confirmButton == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        selectCol = col;
        selectRow = row;
        inputLayout.setHint(batchEditing ? "批量编辑" : selectionAddress(col, row));
        var editable = selector.getSelectionKind() == ExcelSelector.SELECTION_NORMAL
            && col >= 1 && row >= 1;
        inputEdit.setEnabled(editable);
        confirmButton.setEnabled(editable);
        confirmButton.setAlpha(editable ? 1f : 0.38f);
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
        if (editorShowing) {
            hideEditor(true);
        }
        dismissPanels();
        if (sheetMenu != null) {
            sheetMenu.dismiss();
            sheetMenu = null;
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dismissPanels();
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
        if (editorShowing) {
            hideEditor(true);
            return true;
        }
        return super.onBack();
    }

    // 点击单元格:首次选中,双击直接编辑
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
        }
    }

    private void scrollToOrigin() {
        if (lattLayout == null) {
            return;
        }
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
        panels.showRowColumnPanel();
    }

    private int[] operationRange(boolean columns) {
        if (selector == null) {
            return null;
        }
        var start = columns ? selector.getColStart() : selector.getRowStart();
        var end = columns ? selector.getColEnd() : selector.getRowEnd();
        if (start < 1) {
            postText(columns ? "请选择数据列" : "请选择数据行");
            return null;
        }
        return new int[]{start, end};
    }

    void insertSelectedLines(boolean columns, boolean before) {
        var range = operationRange(columns);
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        var at = before ? range[0] - 1 : range[1];
        saveHistory();
        try {
            if (columns) {
                sheet.insertColumns(at, count);
            } else {
                sheet.insertRows(at, count);
            }
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        var displayStart = before ? range[0] : range[1] + 1;
        selectWholeLinesAfterLayout(columns, displayStart, displayStart + count - 1);
        postText(columns ? "已插入列" : "已插入行");
    }

    void deleteSelectedLines(boolean columns) {
        var range = operationRange(columns);
        if (range == null) {
            return;
        }
        var count = range[1] - range[0] + 1;
        saveHistory();
        try {
            if (columns) {
                sheet.deleteColumns(range[0] - 1, count);
            } else {
                sheet.deleteRows(range[0] - 1, count);
            }
        } catch (IllegalArgumentException e) {
            postText(e.getMessage());
            return;
        }
        reloadGrid();
        selectWholeLinesAfterLayout(columns, range[0], range[0]);
        postText(columns ? "已删除列" : "已删除行");
    }

    void hideSelectedLines(boolean columns) {
        var range = operationRange(columns);
        if (range == null) {
            return;
        }
        var start = range[0] - 1;
        var end = range[1] - 1;
        if (hasMergesInLines(columns, start, end)) {
            postText(columns ? "含合并单元格的列暂不支持隐藏" : "含合并单元格的行暂不支持隐藏");
            return;
        }
        saveHistory();
        for (var index = start; index <= end; index++) {
            if (columns) {
                sheet.setColumnHidden(index, true);
                lattLayout.setUserWidth(index + 1, 0, LattLayout.DIMEN_GRAVITY_START);
            } else {
                sheet.setRowHidden(index, true);
                lattLayout.setUserHeight(index + 1, 0, LattLayout.DIMEN_GRAVITY_START);
            }
        }
        var limit = columns ? ExcelSheet.MAX_COLUMNS : ExcelSheet.MAX_ROWS;
        var next = range[1] + 1;
        while (next <= limit && isHidden(columns, next - 1)) {
            next++;
        }
        if (next > limit) {
            next = range[0] - 1;
            while (next >= 1 && isHidden(columns, next - 1)) {
                next--;
            }
        }
        if (next >= 1) {
            if (columns) {
                selector.selectWholeColumns(next, next);
            } else {
                selector.selectWholeRows(next, next);
            }
            afterSelectionChange();
        } else {
            selector.invalidate();
        }
        postText(columns ? "已隐藏列" : "已隐藏行");
    }

    void unhideLines(boolean columns) {
        var hidden = new ArrayList<Integer>(columns ? sheet.getHiddenColumns() : sheet.getHiddenRows());
        if (hidden.isEmpty()) {
            postText(columns ? "没有隐藏的列" : "没有隐藏的行");
            return;
        }
        saveHistory();
        for (var index : hidden) {
            if (columns) {
                sheet.setColumnHidden(index, false);
                lattLayout.setUserWidth(index + 1, dp2px(sheet.getColumnWidthDp(index)),
                    LattLayout.DIMEN_GRAVITY_START);
            } else {
                sheet.setRowHidden(index, false);
                lattLayout.setUserHeight(index + 1, dp2px(sheet.getRowHeightDp(index)),
                    LattLayout.DIMEN_GRAVITY_START);
            }
        }
        selector.invalidate();
        postText(columns ? "已取消隐藏列" : "已取消隐藏行");
    }

    private boolean isHidden(boolean columns, int index) {
        return columns ? sheet.isColumnHidden(index) : sheet.isRowHidden(index);
    }

    private boolean hasMergesInLines(boolean columns, int start, int end) {
        for (var merge : sheet.getMerges()) {
            if (columns) {
                if (merge.colStart() <= end && merge.colEnd() >= start) {
                    return true;
                }
            } else if (merge.rowStart() <= end && merge.rowEnd() >= start) {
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

    private void selectWholeLinesAfterLayout(boolean columns, int start, int end) {
        if (lattLayout == null || selector == null) {
            return;
        }
        lattLayout.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                v.removeOnLayoutChangeListener(this);
                if (columns) {
                    selector.selectWholeColumns(start, end);
                } else {
                    selector.selectWholeRows(start, end);
                }
                afterSelectionChange();
            }
        });
    }

    private void reloadGrid() {
        if (lattLayout == null || activePage == null) {
            return;
        }
        configureSheetLayout(activePage, lattLayout, sheet);
    }

    private void configureSheetLayout(SheetPage page, LattLayout layout, ExcelSheet target) {
        layout.setAdapter(new Adapter(page, target, layout));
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
        panels.showSelectionPanel();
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
        panels.showStylePanel();
    }

    private void updateBottomButtons() {
        if (selector == null || editButton == null || mergeButton == null
                || styleButton == null || selectionButton == null || rowColumnButton == null) {
            return;
        }
        var kind = selector.getSelectionKind();
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var dataSelection = kind == ExcelSelector.SELECTION_NORMAL && colStart >= 1 && rowStart >= 1;
        var singleCell = dataSelection && selectionIsSingleCell();
        setToolChip(editButton, dataSelection,
            dataSelection && !singleCell, dataSelection && !singleCell ? "批量编辑" : "编辑");
        var exactMerge = isSelectionExactMerge();
        setToolChip(mergeButton, dataSelection && (exactMerge || canMergeSelection()),
            exactMerge, exactMerge ? "取消合并" : "合并");
        setToolChip(styleButton, dataSelection, false, "样式");
        setToolChip(selectionButton, dataSelection, false, "选区");
        var showRows = kind != ExcelSelector.SELECTION_COLUMN && rowStart >= 1;
        var showCols = kind != ExcelSelector.SELECTION_ROW && colStart >= 1;
        var rowColumnLabel = showRows && showCols ? "行列" : showRows ? "行" : showCols ? "列" : "行列";
        setToolChip(rowColumnButton, showRows || showCols, false, rowColumnLabel);
    }

    private void setToolChip(Chip chip, boolean enabled, boolean alternate, String label) {
        if (chip == null) {
            return;
        }
        chip.setChipText(label);
        chip.setEnabled(enabled);
        chip.setAlpha(enabled ? 1f : 0.38f);
        if (!enabled) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(color(M_COLOR_SURFACE_CONTAINER_LOWEST)));
            chip.setChipStrokeColor(ColorStateList.valueOf(color(M_COLOR_OUTLINE_VARIANT)));
            chip.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        } else if (alternate) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(color(M_COLOR_PRIMARY_CONTAINER)));
            chip.setChipStrokeColor(ColorStateList.valueOf(color(X_COLOR_PRIMARY)));
            chip.setTextColor(color(M_COLOR_ON_PRIMARY_CONTAINER));
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(color(M_COLOR_SURFACE_CONTAINER_LOWEST)));
            chip.setChipStrokeColor(ColorStateList.valueOf(color(M_COLOR_OUTLINE_VARIANT)));
            chip.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        }
    }

    private boolean selectionIsSingleCell() {
        if (selector == null || selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            return false;
        }
        if (isSelectionExactMerge()) {
            return true;
        }
        return selector.getColStart() == selector.getColEnd()
            && selector.getRowStart() == selector.getRowEnd();
    }

    private boolean isSelectionExactMerge() {
        if (selector == null || sheet == null
                || selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            return false;
        }
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1) {
            return false;
        }
        var merge = sheet.getMergeAt(rowStart - 1, colStart - 1);
        return merge != null
            && merge.colStart() + 1 == colStart && merge.colEnd() + 1 == colEnd
            && merge.rowStart() + 1 == rowStart && merge.rowEnd() + 1 == rowEnd;
    }

    private boolean canMergeSelection() {
        if (selector == null || sheet == null
                || selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            return false;
        }
        var colStart = selector.getColStart();
        var rowStart = selector.getRowStart();
        var colEnd = selector.getColEnd();
        var rowEnd = selector.getRowEnd();
        if (colStart < 1 || rowStart < 1 || (colStart == colEnd && rowStart == rowEnd)) {
            return false;
        }
        try {
            sheet.validateMerge(rowStart - 1, colStart - 1, rowEnd - 1, colEnd - 1);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    void applyStyleToSelection(ExcelCellStyle style) {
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

    void copySelection() {
        var range = selectedDataRange();
        if (range == null || !clipboard.capture(sheet, range)) {
            return;
        }
        postText("已复制");
    }

    void cutSelection() {
        var range = selectedDataRange();
        if (range == null || !clipboard.capture(sheet, range)) {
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
        selector.selectRangeImmediate(range[0], range[1], range[2], range[3]);
        syncInput();
        var cutPage = activePage;
        selector.post(() -> {
            if (selector != null && activePage == cutPage) {
                selector.selectRangeImmediate(range[0], range[1], range[2], range[3]);
                syncInput();
            }
        });
        postText("已剪切");
    }

    void clearSelectionContents() {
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

    void fillDown() {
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
        var sources = clipboard.snapshotCells(sheet, sheetRowStart, sheetColStart, sheetRowStart, sheetColEnd,
            sheetRowStart, sheetColStart);
        sheet.clearRange(sheetRowStart + 1, sheetColStart, sheetRowEnd, sheetColEnd);
        for (var row = sheetRowStart + 1; row <= sheetRowEnd; row++) {
            for (var source : sources) {
                clipboard.applyCell(sheet, row, sheetColStart + source.col(), source);
            }
        }
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已向下填充");
    }

    void fillRight() {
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
        var sources = clipboard.snapshotCells(sheet, sheetRowStart, sheetColStart, sheetRowEnd, sheetColStart,
            sheetRowStart, sheetColStart);
        sheet.clearRange(sheetRowStart, sheetColStart + 1, sheetRowEnd, sheetColEnd);
        for (var col = sheetColStart + 1; col <= sheetColEnd; col++) {
            for (var source : sources) {
                clipboard.applyCell(sheet, sheetRowStart + source.row(), col, source);
            }
        }
        lattLayout.updateRange(range[0], range[1], range[2], range[3]);
        selector.invalidate();
        postText("已向右填充");
    }

    void pasteClipboard() {
        var range = selectedDataRange();
        if (range == null) {
            return;
        }
        var content = clipboard.data();
        if (content == null) {
            postText("剪贴板为空");
            return;
        }
        var targetRowStart = range[1] - 1;
        var targetColStart = range[0] - 1;
        if (targetRowStart + content.rows() > ExcelSheet.MAX_ROWS
                || targetColStart + content.cols() > ExcelSheet.MAX_COLUMNS) {
            postText("粘贴范围超出工作表");
            return;
        }
        var targetRowEnd = targetRowStart + content.rows() - 1;
        var targetColEnd = targetColStart + content.cols() - 1;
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
        for (var merge : content.merges()) {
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
        for (var cell : content.cells()) {
            clipboard.applyCell(sheet, targetRowStart + cell.row(), targetColStart + cell.col(), cell);
        }
        lattLayout.updateRange(targetColStart + 1, targetRowStart + 1, targetColEnd + 1, targetRowEnd + 1);
        for (var merge : content.merges()) {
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
        syncInput();
        var pastePage = activePage;
        var pasteColStart = targetColStart;
        var pasteRowStart = targetRowStart;
        var pasteColEnd = targetColEnd;
        var pasteRowEnd = targetRowEnd;
        selector.post(() -> {
            if (selector != null && activePage == pastePage) {
                selector.selectRangeImmediate(pasteColStart + 1, pasteRowStart + 1,
                    pasteColEnd + 1, pasteRowEnd + 1);
                syncInput();
            }
        });
        postText("已粘贴");
    }

    private void mergeSelection() {
        if (selector == null || lattLayout == null) {
            return;
        }
        if (selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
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
        updateBottomButtons();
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
        updateBottomButtons();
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

    void freezeAtSelectedCell() {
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
        updateBottomButtons();
    }

    private void showEditor() {
        showEditor(false);
    }

    void showEditor(boolean batch) {
        if (selector == null || editorLayer == null || inputEdit == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        if (col < 1 || row < 1) {
            return;
        }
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

    private Drawable gridBackground(ExcelCellStyle style, boolean ripple) {
        var bg = new GradientDrawable();
        bg.setColor(style.fillColor());
        if (style.border()) {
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
        return new TextHolder(Text(text -> applyTextStyle(text, style, 0, 0)));
    }

    private TextHolder navTextHolder() {
        return new TextHolder(Text(text -> applyTextStyle(text, navStyle, 8, 6)));
    }

    private void bindMeasureHolder(ExcelCellStyle style, String text) {
        applyTextStyle(measureHolder.text, style);
        measureHolder.text.text(text);
    }

    private void applyTextStyle(RefText<TextView, ?> text, ExcelCellStyle style) {
        applyTextStyle(text, style, 0, 0);
    }

    private void applyTextStyle(RefText<TextView, ?> text, ExcelCellStyle style,
                                float horizontalPaddingDp, float verticalPaddingDp) {
        var view = text.ref();
        text.size(-2, -2)
        .textSizeDp(style.textSizeSp())
        .textColor(style.textColor())
        .gravity(gravity(style))
        .paddingHorizontalDp(horizontalPaddingDp)
        .paddingVerticalDp(verticalPaddingDp)
        .background(gridBackground(style, false));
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

        private final SheetPage page;
        private final ExcelSheet targetSheet;
        private final LattLayout targetLayout;

        public Adapter(SheetPage page, ExcelSheet targetSheet, LattLayout targetLayout) {
            this.page = page;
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
            return navTextHolder();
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
                if (w > page.leftNavWidth) {
                    page.leftNavWidth = w;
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
            contentView.setBackground(gridBackground(navStyle, false));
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
