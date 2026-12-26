package com.ahheng.latt2d.demo.grid.excel;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.component.layout.RefLinear;
import com.ahheng.hdsl.component.text.RefText;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;

import java.util.function.Consumer;

// 底部操作面板
final class ExcelGridPanels implements HDSL, UiMod, MResMod {

    private final Context context;
    private final ExcelGridDemo page;

    ExcelGridPanels(Context context, ExcelGridDemo page) {
        this.context = context;
        this.page = page;
    }

    @Override
    public Context ctx() {
        return context;
    }

    @Override
    public Context getContext() {
        return context;
    }

    void showRowColumnPanel() {
        if (page.selector == null || page.lattLayout == null) {
            return;
        }
        var kind = page.selector.getSelectionKind();
        var showRows = kind != ExcelSelector.SELECTION_COLUMN && page.selector.getRowStart() >= 1;
        var showCols = kind != ExcelSelector.SELECTION_ROW && page.selector.getColStart() >= 1;
        if (!showRows && !showCols) {
            postText("请选择数据行列");
            return;
        }
        page.dismissPanels();
        var dialog = new BottomSheetDialog(context,
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (page.rowColumnDialog == dialog) {
                page.rowColumnDialog = null;
            }
        });
        page.rowColumnDialog = dialog;
        var titleText = showRows && showCols ? "行列操作" : showRows ? "行操作" : "列操作";
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                addPanelTitle(panel, titleText);
                if (kind == ExcelSelector.SELECTION_NORMAL
                        && page.selector.getRowStart() >= 1 && page.selector.getColStart() >= 1) {
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "冻结窗格", () -> page.freezeAtSelectedCell()));
                    }));
                }
                if (showRows) {
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "上方插入行", () -> page.insertSelectedLines(false, true)));
                        line.add(panelActionChip(dialog, "下方插入行", () -> page.insertSelectedLines(false, false)));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "删除行", () -> page.deleteSelectedLines(false)));
                        line.add(panelActionChip(dialog, "隐藏行", () -> page.hideSelectedLines(false)));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "取消隐藏行", () -> page.unhideLines(false)));
                    }));
                }
                if (showCols) {
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "左侧插入列", () -> page.insertSelectedLines(true, true)));
                        line.add(panelActionChip(dialog, "右侧插入列", () -> page.insertSelectedLines(true, false)));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "删除列", () -> page.deleteSelectedLines(true)));
                        line.add(panelActionChip(dialog, "隐藏列", () -> page.hideSelectedLines(true)));
                    }));
                    panel.add(Linear(line -> {
                        line.size(-1, -2)
                        .marginTopDp(8)
                        .gravity(Gravity.CENTER_VERTICAL)
                        .horizontal();
                        line.add(panelActionChip(dialog, "取消隐藏列", () -> page.unhideLines(true)));
                    }));
                }
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    Component<Chip, RefText<Chip, ?>> actionChip(String label, Runnable action) {
        return styleCycleChip(label, chip -> action.run());
    }

    Component<Chip, RefText<Chip, ?>> panelActionChip(BottomSheetDialog dialog, String label,
                                                              Runnable action) {
        return actionChip(label, () -> {
            dialog.dismiss();
            action.run();
        });
    }

    void addPanelTitle(RefLinear<LinearLayout, ?> panel, String title) {
        panel.add(Text(text -> {
            text.text(title)
            .textSizeDp(18)
            .textColor(color(M_COLOR_ON_SURFACE))
            .typeface(Typeface.BOLD);
        }));
    }

    void showSelectionPanel() {
        if (page.selector == null || page.lattLayout == null) {
            return;
        }
        if (page.selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
        if (page.selector.getColStart() < 1 || page.selector.getRowStart() < 1) {
            postText("请选择数据区域");
            return;
        }
        page.dismissPanels();
        var dialog = new BottomSheetDialog(context,
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (page.selectionDialog == dialog) {
                page.selectionDialog = null;
            }
        });
        page.selectionDialog = dialog;
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                addPanelTitle(panel, "选区操作");
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(panelActionChip(dialog, "复制", () -> page.copySelection()));
                    line.add(panelActionChip(dialog, "剪切", () -> page.cutSelection()));
                    line.add(panelActionChip(dialog, "粘贴", () -> page.pasteClipboard()));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(panelActionChip(dialog, "清除内容", () -> page.clearSelectionContents()));
                    line.add(panelActionChip(dialog, "向下填充", () -> page.fillDown()));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(panelActionChip(dialog, "向右填充", () -> page.fillRight()));
                    line.add(panelActionChip(dialog, "批量编辑", () -> page.showEditor(true)));
                }));
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    void showStylePanel() {
        if (page.selector == null || page.lattLayout == null) {
            return;
        }
        if (page.selector.getSelectionKind() != ExcelSelector.SELECTION_NORMAL) {
            postText("整行/整列选区请使用行列操作");
            return;
        }
        var col = page.selector.getColStart();
        var row = page.selector.getRowStart();
        if (col < 1 || row < 1) {
            postText("请选择数据区域");
            return;
        }
        page.dismissPanels();
        var current = new ExcelCellStyle[]{page.sheet.getStyle(row - 1, col - 1)};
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
        var dialog = new BottomSheetDialog(context,
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setOnDismissListener(d -> {
            if (page.styleDialog == dialog) {
                page.styleDialog = null;
            }
        });
        page.styleDialog = dialog;
        var content = Scroll(scroll -> {
            scroll.size(-1, -2);
            scroll.add(Linear(panel -> {
                panel.size(-1, -2)
                .paddingDp(16)
                .vertical();
                addPanelTitle(panel, "单元格样式");
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleToggleChip("粗体", current[0].bold(), checked -> {
                        current[0] = current[0].withBold(checked);
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("斜体", current[0].italic(), checked -> {
                        current[0] = current[0].withItalic(checked);
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("下划线", current[0].underline(), checked -> {
                        current[0] = current[0].withUnderline(checked);
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleToggleChip("换行", current[0].wrapText(), checked -> {
                        current[0] = current[0].withWrapText(checked);
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleToggleChip("边框", current[0].border(), checked -> {
                        current[0] = current[0].withBorder(checked);
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("字号 " + ExcelStyleOptions.sizeLabel(current[0].textSizeSp()), chip -> {
                        current[0] = current[0].withTextSizeSp(ExcelStyleOptions.nextTextSize(current[0].textSizeSp()));
                        chip.setChipText("字号 " + ExcelStyleOptions.sizeLabel(current[0].textSizeSp()));
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("字体 " + ExcelStyleOptions.fontLabel(current[0].fontFamily()), chip -> {
                        current[0] = current[0].withFontFamily(ExcelStyleOptions.nextFont(current[0].fontFamily()));
                        chip.setChipText("字体 " + ExcelStyleOptions.fontLabel(current[0].fontFamily()));
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("水平 " + ExcelStyleOptions.horizontalLabel(current[0].horizontal()), chip -> {
                        current[0] = current[0].withHorizontal(ExcelStyleOptions.nextHorizontal(current[0].horizontal()));
                        chip.setChipText("水平 " + ExcelStyleOptions.horizontalLabel(current[0].horizontal()));
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("垂直 " + ExcelStyleOptions.verticalLabel(current[0].vertical()), chip -> {
                        current[0] = current[0].withVertical(ExcelStyleOptions.nextVertical(current[0].vertical()));
                        chip.setChipText("垂直 " + ExcelStyleOptions.verticalLabel(current[0].vertical()));
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("填充 " + ExcelStyleOptions.colorLabel(fillColors, fillLabels, current[0].fillColor()), chip -> {
                        var index = ExcelStyleOptions.nextColorIndex(fillColors, current[0].fillColor());
                        current[0] = current[0].withFillColor(fillColors[index]);
                        chip.setChipText("填充 " + fillLabels[index]);
                        page.applyStyleToSelection(current[0]);
                    }));
                    line.add(styleCycleChip("文字 " + ExcelStyleOptions.colorLabel(textColors, textLabels, current[0].textColor()), chip -> {
                        var index = ExcelStyleOptions.nextColorIndex(textColors, current[0].textColor());
                        current[0] = current[0].withTextColor(textColors[index]);
                        chip.setChipText("文字 " + textLabels[index]);
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
                panel.add(Linear(line -> {
                    line.size(-1, -2)
                    .marginTopDp(8)
                    .gravity(Gravity.CENTER_VERTICAL)
                    .horizontal();
                    line.add(styleCycleChip("数字 " + ExcelStyleOptions.numberLabel(current[0].numberFormat()), chip -> {
                        var index = ExcelStyleOptions.nextNumberFormatIndex(current[0].numberFormat());
                        current[0] = current[0].withNumberFormat(ExcelStyleOptions.NUMBER_FORMATS[index]);
                        chip.setChipText("数字 " + ExcelStyleOptions.NUMBER_LABELS[index]);
                        page.applyStyleToSelection(current[0]);
                    }));
                }));
            }));
        }).get();
        dialog.setContentView(content);
        dialog.show();
    }

    Component<Chip, RefText<Chip, ?>> styleToggleChip(String label, boolean checked,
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

    Component<Chip, RefText<Chip, ?>> styleCycleChip(String label, Consumer<Chip> listener) {
        return Text(Chip.class, chip -> {
            chip.width(-2).marginEndDp(8);
            chip.ref().setChipText(label);
            chip.onClick(v -> listener.accept(chip.ref()));
        });
    }

    void updateToggleChipLabel(Chip chip, String label, boolean checked) {
        chip.setChipText(checked ? "✓ " + label : label);
    }

}
