package com.ahheng.latt2d.demo.grid.excel;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.component.text.RefText;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.UpdateService;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

// Excel 表格编辑器
public class ExcelGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final static int LATT_TYPE_CORNER = 0; // 左上角
    private final static int LATT_TYPE_NAV = 1; // 导航栏
    private final static int STYLE_TYPE_BASE = 100; // 单元格样式持有者类型起点

    private ExcelWorkbook workbook; // 工作簿
    private ExcelSheet sheet; // 当前工作表
    private ExcelCellStyle navStyle; // 导航栏样式
    private LattLayout lattLayout; // 主渲染控件
    private ExcelSelector selector; // 选择器
    private View bottomBar; // 底部输入栏
    private TextView addressView; // 当前单元格名称
    private TextInputEditText inputEdit; // 单元格输入框
    private MaterialButton confirmButton; // 确认编辑
    private int leftNavWidth = 0; // 左侧导航栏宽度

    private int selectCol = 1; // 当前选中列
    private int selectRow = 1; // 当前选中行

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
        navStyle = new ExcelCellStyle(
            color(M_COLOR_SURFACE_CONTAINER_HIGH),
            color(M_COLOR_ON_SURFACE_VARIANT),
            12f, true, false, false,
            ExcelCellStyle.Horizontal.CENTER,
            ExcelCellStyle.Vertical.MIDDLE,
            false
        );
        setContentView(Linear(root -> {
            root.size(-1, -1)
            .vertical()
            .backgroundColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
            root.add(Linear(card -> {
                root.weight(card, 1);
                card.vertical()
                .marginDp(12, 8, 12, 8)
                .background(panelBackground(color(M_COLOR_SURFACE_CONTAINER_LOWEST), 18, 1, color(M_COLOR_OUTLINE_VARIANT)));
                card.ref().setClipToOutline(true);
                card.ref().setElevation(dp2px(1));
                card.add(Linear(header -> {
                    header.size(-1, -2)
                    .paddingDp(14, 10, 14, 10)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .backgroundColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
                    header.add(Text(title -> {
                        header.weight(title, 1);
                        title.text(sheet.getName())
                        .textSizeDp(16)
                        .textColor(color(M_COLOR_ON_SURFACE))
                        .typeface(Typeface.BOLD);
                    }));
                    header.add(Text(badge -> {
                        badge.text("工作表 " + (workbook.getActiveSheetIndex() + 1))
                        .textSizeDp(11)
                        .textColor(color(M_COLOR_ON_PRIMARY_CONTAINER))
                        .paddingDp(10, 4, 10, 4)
                        .background(panelBackground(color(M_COLOR_PRIMARY_CONTAINER), 12, 0, 0));
                    }));
                }));
                card.add(Frame(content -> {
                    card.weight(content, 1);
                    content.view(LattLayout.class, latt -> {
                        latt.size(-1, -1);
                        lattLayout = latt.ref();
                        lattLayout.setDefaultHeight(dp2px(30));
                        lattLayout.setAdapter(new Adapter());
                        lattLayout.setFreezeCols(1);
                        lattLayout.setFreezeRows(1);
                    });
                    content.view(ExcelSelector.class, s -> {
                        s.size(-1, -1);
                        selector = s.ref();
                        selector.setRenderer(lattLayout);
                        selector.select(1, 1); // 选中单元格文本单元格
                        selector.setCallback(new ExcelSelector.Callback() {
                            @Override
                            public void onStartSelect() {
                                hideKeyboard();
                            }

                            @Override
                            public void onSelect(int colStart, int rowStart, int colEnd, int rowEnd) {
                                selectCol = colStart;
                                selectRow = rowStart;
                                syncInput();
                            }

                            @Override
                            public void onEndSelect() {
                                syncInput();
                            }
                        });
                        var em = lattLayout.getServiceManager().get(EventListenerManager.KEY);
                        if (em != null) {
                            em.subscribe(LayoutScope.LayoutEventListener.KEY, new LayoutScope.LayoutEventListener() {
                                @Override
                                public void onEnterScope(LayoutScope scope) {
                                }
                                @Override
                                public void onExitScope(LayoutScope scope) {
                                    if (scope.isIdle()) {
                                        selector.invalidate();
                                    }
                                }
                            });
                        }
                    });
                }));
            }));
            root.add(Linear(bottom -> {
                bottom.size(-1, -2)
                .marginDp(12, 0, 12, 12)
                .paddingDp(8)
                .background(panelBackground(color(M_COLOR_SURFACE_CONTAINER_HIGH), 20, 1, color(M_COLOR_OUTLINE_VARIANT)))
                .vertical();
                bottom.ref().setClipToOutline(true);
                bottom.ref().setElevation(dp2px(1));
                bottom.add(Linear(input -> {
                    input.size(-1, -2)
                    .gravity(Gravity.CENTER_VERTICAL);
                    input.add(Text(address -> {
                        addressView = address.ref();
                        address.text("A1")
                        .textSizeDp(13)
                        .textColor(color(M_COLOR_ON_PRIMARY_CONTAINER))
                        .gravity(Gravity.CENTER)
                        .typeface(Typeface.BOLD)
                        .singleLine(true)
                        .ellipsize(TextUtils.TruncateAt.END)
                        .widthDp(78)
                        .heightDp(40)
                        .marginStartDp(4)
                        .background(panelBackground(color(M_COLOR_PRIMARY_CONTAINER), 12, 0, 0));
                    }));
                    input.layout(TextInputLayout.class, -1, -2, il -> {
                        il.height(-2)
                        .marginDp(8, 0, 8, 0);
                        input.weight(il, 1);
                        il.add(Text(TextInputEditText.class, iv -> {
                            inputEdit = iv.ref();
                            iv.hint("输入内容")
                            .hintColor(color(M_COLOR_ON_SURFACE_VARIANT))
                            .textSizeDp(17)
                            .textColor(color(M_COLOR_ON_SURFACE))
                            .background(null)
                            .paddingDp(8, 4, 8, 4)
                            .maxHeightDp(200)
                            .minHeightDp(40);
                        }));
                    });
                    input.add(Button(MaterialButton.class, btn -> {
                        confirmButton = btn.ref();
                        btn.text("确定")
                        .marginRightDp(0)
                        .marginVerticalDp(6)
                        .onClick(v -> commitInput());
                    }));
                }));
                bottomBar = bottom.ref();
            }));
        }).get());

        var content = getActivity().findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            var keypadHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            bottomBar.setTranslationY(keypadHeight > 0 ? -keypadHeight : 0);
            return insets;
        });
        syncInput();
    }

    // 同步输入栏到当前选中单元格
    private void syncInput() {
        if (selector == null || inputEdit == null || confirmButton == null || addressView == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        selectCol = col;
        selectRow = row;
        addressView.setText(selectionAddress(col, row));
        var editable = col >= 1 && row >= 1;
        inputEdit.setEnabled(editable);
        confirmButton.setEnabled(editable);
        if (editable) {
            inputEdit.setHint("输入内容");
            inputEdit.setText(cellText(col, row));
        } else {
            inputEdit.setHint("选择单元格编辑");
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
        if (text.isEmpty()) {
            sheet.clearCellValue(row - 1, col - 1);
        } else {
            sheet.setText(row - 1, col - 1, text);
        }
        var us = lattLayout.getServiceManager().get(UpdateService.KEY);
        if (us != null) {
            us.update(col, row);
        }
        hideKeyboard();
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
        if (row == 0 && col != 0) {
            return excelColumnName(col);
        }
        if (col == 0 && row != 0) {
            return String.valueOf(row);
        }
        var cell = sheet.getCell(row - 1, col - 1);
        return cell == null ? "" : cell.getDisplayText();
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

    private Drawable gridBackground(int fill, boolean ripple) {
        var bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setStroke((int) dpToPx(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        if (!ripple) {
            return bg;
        }
        return new LayerDrawable(new Drawable[] {
            bg, drawable(android.R.attr.selectableItemBackground)
        });
    }

    private TextHolder textHolder(ExcelCellStyle style) {
        return new TextHolder(Text(text -> {
            text.size(-2, -2)
            .textSizeDp(style.textSizeSp())
            .textColor(style.textColor())
            .gravity(gravity(style))
            .paddingHorizontalDp(8)
            .background(gridBackground(style.fillColor(), true));
            var typeface = 0;
            if (style.bold()) {
                typeface |= Typeface.BOLD;
            }
            if (style.italic()) {
                typeface |= Typeface.ITALIC;
            }
            if (typeface != 0) {
                text.typeface(typeface);
            }
            if (style.underline()) {
                text.ref().setPaintFlags(text.ref().getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            }
            if (!style.wrapText()) {
                text.singleLine(true).ellipsize(TextUtils.TruncateAt.END);
            }
        }));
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
                    runOnUI(() -> lattLayout.setUserWidth(0, w, LattLayout.DIMEN_GRAVITY_START));
                }
            } else if (type >= STYLE_TYPE_BASE) {
                var t = (TextHolder) holder;
                t.text.text(cellText(col, row));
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
            return STYLE_TYPE_BASE + sheet.getStyleId(row - 1, col - 1);
        }

    }

    private class Holder extends LattLayout.LattHolder {

        public Holder(View view) {
            super(view);
        }

        // 选择自己
        public void select() {
        	var col = getCol();
            var row = getRow();
            if (col != selector.getColStart() || row != selector.getRowStart()) {
                selector.select(col, row);
                syncInput();
            }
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
            contentView.setBackground(gridBackground(navStyle.fillColor(), false));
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
