package com.ahheng.latt2d.demo.grid.excel;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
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

import java.util.HashMap;
import java.util.Map;

// Excel 表格编辑器
public class ExcelGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final static int LATT_TYPE_BLANK = 0; // 空格
    private final static int LATT_TYPE_NAV = 1; // 导航栏
    private final static int LATT_TYPE_TEXT = 2; // 标准单元格

    private LattLayout lattLayout; // 主渲染控件
    private ExcelSelector selector; // 选择器
    private View bottomBar; // 底部输入栏
    private TextInputEditText inputEdit; // 单元格输入框
    private MaterialButton confirmButton; // 确认编辑
    private final Map<Long, String> editedValues = new HashMap<>(); // 编辑后的单元格内容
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
        setContentView(Linear(root -> {
            root.size(-1, -1)
            .vertical();
            root.add(Frame(content -> {
                content.marginTopDp(8);
                root.weight(content, 1);
                content.view(LattLayout.class, latt -> {
                    latt.size(-1, -1);
                    lattLayout = latt.ref();
                    lattLayout.setDefaultHeight(dp2px(22));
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
            root.add(Linear(bottom -> {
                bottom.size(-1, -2)
                .paddingVerticalDp(8)
                .backgroundColor(color(M_COLOR_SURFACE_CONTAINER))
                .vertical();
                bottom.add(Linear(input -> {
                    input.size(-1, -2)
                    .gravity(Gravity.CENTER_VERTICAL);
                    input.layout(TextInputLayout.class, -1, -2, il -> {
                        il.height(-2)
                        .marginDp(12, 12, 8, 12);
                        input.weight(il, 1);
                        il.add(Text(TextInputEditText.class, iv -> {
                            inputEdit = iv.ref();
                            iv.hint("输入内容")
                            .hintColor(color(M_COLOR_ON_SURFACE_VARIANT))
                            .textSizeDp(18)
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
                        .marginRightDp(12)
                        .marginVerticalDp(12)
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
        if (selector == null || inputEdit == null || confirmButton == null) {
            return;
        }
        var col = selector.getColStart();
        var row = selector.getRowStart();
        selectCol = col;
        selectRow = row;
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
        var key = cellKey(col, row);
        if (text.isEmpty() && !isDefaultCell(col, row)) {
            editedValues.remove(key);
        } else {
            editedValues.put(key, text);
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

    private String cellText(int col, int row) {
        var edited = editedValues.get(cellKey(col, row));
        if (edited != null) {
            return edited;
        }
        if (isDefaultCell(col, row)) {
            return defaults[row - 1][col - 1];
        }
        if (row == 0 && col != 0) {
            return excelColumnName(col);
        }
        if (col == 0 && row != 0) {
            return String.valueOf(row);
        }
        return "";
    }

    private static boolean isDefaultCell(int col, int row) {
        return col >= 1 && row >= 1 && col < defaults[0].length && row < defaults.length;
    }

    private static long cellKey(int col, int row) {
        return ((long) col << 32) | (row & 0xFFFFFFFFL);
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
        	return 16384;
        }

        @Override
        public int getBottomBound() {
        	return 1048576;
        }

        @Override
        public LattLayout.LattHolder onCreateLattHolder(int type) {
            switch(type) {
                case LATT_TYPE_NAV -> {
                    return new TextHolder(Text(text -> {
                        text.size(-2, -2)
                        .textSizeDp(14)
                        .textColor(color(M_COLOR_ON_SURFACE_VARIANT))
                        .gravity(Gravity.CENTER)
                        .paddingHorizontalDp(12);

                        var gd = new GradientDrawable();
                        gd.setColor(isDarkMode() ? 0x1affffff : 0x1a000000);
                        gd.setStroke((int) dpToPx(0.5f), color(M_COLOR_OUTLINE));
                        text.background(new LayerDrawable(new Drawable[] {
                            gd, drawable(android.R.attr.selectableItemBackground)
                        }));
                    }));
                }
                case LATT_TYPE_TEXT -> {
                    return new TextHolder(Text(text -> {
                        text.size(-2, -2)
                        .textSizeDp(16)
                        .textColor(color(M_COLOR_ON_SURFACE));

                        var gd = new GradientDrawable();
                        gd.setStroke((int) dpToPx(0.5f), color(M_COLOR_OUTLINE));
                        text.background(new LayerDrawable(new Drawable[] {
                            gd, drawable(android.R.attr.selectableItemBackground)
                        }));
                    }));
                }
            }
            return new BlankHolder();
        }

        @Override
        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
            var latt = (Holder) holder;
            switch (getHolderType(col, row)) {
                case LATT_TYPE_NAV -> {
                    var t = (TextHolder) latt;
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
                }
                case LATT_TYPE_TEXT -> {
                    var t = (TextHolder) latt;
                    t.text.text(cellText(col, row));
                }
            }
        }

        @Override
        public int getHolderType(int col, int row) {
            if ((col == 0 && row != 0) || (col != 0 && row == 0)) {
                return LATT_TYPE_NAV;
            }
            if (isDefaultCell(col, row) || editedValues.containsKey(cellKey(col, row))) {
                return LATT_TYPE_TEXT;
            }
            return LATT_TYPE_BLANK;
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

    private class BlankHolder extends Holder {

        public BlankHolder() {
            super(new View(myContext()));
            contentView.setOnClickListener(v -> {
                if (col == 0 && row == 0) {
                    return; // 是左上角空白
                }
                select();
            });
        }

    }

    public static String excelColumnName(int columnIndex) {
        if (columnIndex < 1 || columnIndex > 16384) {
            throw new IllegalArgumentException("columnIndex must be in [1, 16384]");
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

    private final static String[][] defaults = {
        // 表头
        {"附魔ID", "中文名", "英文名", "适用物品", "最大等级", "权重", "是否宝藏", "冲突附魔", "备注"},

        {"minecraft:protection", "保护", "Protection", "盔甲", "4", "10", "否", "火焰保护/爆炸保护/弹射物保护",
         "适用于头盔、胸甲、护腿、靴子\n不可用于盾牌"},

        {"minecraft:fire_protection", "火焰保护", "Fire Protection", "盔甲", "4", "5", "否", "保护/爆炸保护/弹射物保护",
         "减少火焰伤害"},

        {"minecraft:feather_falling", "摔落保护", "Feather Falling", "靴子", "4", "5", "否", "",
         "减少摔落伤害"},

        {"minecraft:blast_protection", "爆炸保护", "Blast Protection", "盔甲", "4", "2", "否", "保护/火焰保护/弹射物保护",
         "减少爆炸伤害"},

        {"minecraft:projectile_protection", "弹射物保护", "Projectile Protection", "盔甲", "4", "5", "否", "保护/火焰保护/爆炸保护",
         "减少弹射物伤害"},

        {"minecraft:respiration", "水下呼吸", "Respiration", "头盔", "3", "2", "否", "",
         "延长水下呼吸时间"},

        {"minecraft:thorns", "荆棘", "Thorns", "盔甲", "3", "1", "否", "",
         "受击时概率反伤"},

        {"minecraft:sharpness", "锋利", "Sharpness", "剑/斧", "5", "10", "否", "亡灵杀手/节肢杀手",
         "提高近战伤害"},

        {"minecraft:smite", "亡灵杀手", "Smite", "剑/斧", "5", "5", "否", "锋利/节肢杀手",
         "对亡灵额外伤害"},

        {"minecraft:bane_of_arthropods", "节肢杀手", "Bane of Arthropods", "剑/斧", "5", "5", "否", "锋利/亡灵杀手",
         "对节肢生物额外伤害"},

        {"minecraft:knockback", "击退", "Knockback", "剑", "2", "5", "否", "",
         "增加击退距离"},

        {"minecraft:looting", "抢夺", "Looting", "剑", "3", "2", "否", "",
         "增加生物掉落"},

        {"minecraft:efficiency", "效率", "Efficiency", "工具", "5", "10", "否", "",
         "提高挖掘速度"},

        {"minecraft:silk_touch", "精准采集", "Silk Touch", "工具", "1", "1", "否", "时运",
         "掉落原方块"},

        {"minecraft:fortune", "时运", "Fortune", "工具", "3", "2", "否", "精准采集",
         "增加方块掉落"},

        {"minecraft:unbreaking", "耐久", "Unbreaking", "可损坏物品", "3", "5", "否", "",
         "概率不消耗耐久"},

        {"minecraft:mending", "经验修补", "Mending", "可损坏物品", "1", "2", "是", "无限",
         "用经验修复耐久；与“无限”冲突。这是一段用于测试自动换行和列宽自适应的较长备注（符号 < > & 仅作渲染测试）"},

        {"minecraft:infinity", "无限", "Infinity", "弓", "1", "1", "否", "经验修补",
         "弓不消耗箭矢；与“经验修补”冲突"},

        {"minecraft:loyalty", "忠诚", "Loyalty", "三叉戟", "3", "5", "否", "激流",
         "投掷后返回"},

        {"minecraft:riptide", "激流", "Riptide", "三叉戟", "3", "2", "否", "忠诚/引雷",
         "水中或雨中发射自身"},

        {"minecraft:multishot", "多重射击", "Multishot", "弩", "1", "2", "否", "穿透",
         "一次发射三支箭"},

        {"minecraft:piercing", "穿透", "Piercing", "弩", "4", "10", "否", "多重射击",
         "箭矢可穿透多个目标"},

        {"minecraft:soul_speed", "灵魂疾行", "Soul Speed", "靴子", "3", "1", "是", "",
         "在灵魂沙/灵魂土上加速"},

        {"minecraft:swift_sneak", "迅捷潜行", "Swift Sneak", "护腿", "3", "1", "是", "",
         "提高潜行速度"},

        {"minecraft:frost_walker", "冰霜行者", "Frost Walker", "靴子", "2", "2", "是", "深海探索者",
         "水面结冰；与“深海探索者”冲突"},

        {"minecraft:depth_strider", "深海探索者", "Depth Strider", "靴子", "3", "2", "否", "冰霜行者",
         "提高水中移动速度"},

        {"minecraft:binding_curse", "绑定诅咒", "Binding Curse", "盔甲", "1", "1", "是", "",
         "无法卸下"},

        {"minecraft:vanishing_curse", "消失诅咒", "Vanishing Curse", "可损坏物品", "1", "1", "是", "",
         "死亡后物品消失"}
    };

}
