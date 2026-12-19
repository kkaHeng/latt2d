package com.ahheng.latt2d.demo.grid;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.SubMenu;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.PopupMenu;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefLinear;
import com.ahheng.hdsl.ref.RefLayout;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textview.MaterialTextView;
import com.univocity.parsers.csv.CsvParser;
import com.univocity.parsers.csv.CsvParserSettings;
import com.univocity.parsers.csv.CsvWriter;
import com.univocity.parsers.csv.CsvWriterSettings;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

// 表格编辑器:univocity-parsers 负责 CSV/TSV 读写,底部面板负责单元格编辑
public class GridEditor extends UiPage implements HDSL, UiMod, MResMod {

    // 格式开关的按钮 id
    private static final int ID_CSV = 1;
    private static final int ID_TSV = 2;

    // 文件 MIME 与剪贴板标签
    private static final String MIME_CSV = "text/csv";
    private static final String MIME_TSV = "text/tab-separated-values";
    private static final String CLIP_LABEL = "表格";

    

    // 文件格式
    private enum Format {

        CSV(',', "csv"),
        TSV('\t', "tsv");

        final char delimiter; // 分隔符
        final String extension; // 扩展名

        Format(char delimiter, String extension) {
            this.delimiter = delimiter;
            this.extension = extension;
        }

        // 开关按钮 id
        int toggleId() {
            return this == CSV ? ID_CSV : ID_TSV;
        }

        // 默认文件名
        String fileName() {
            return "grid." + extension;
        }

        // 由开关按钮 id 反推格式
        static Format ofToggle(int id) {
            return id == ID_TSV ? TSV : CSV;
        }

        // 由文件名后缀推断格式(无法判断返回 null)
        static Format ofFileName(String name) {
            if (name == null) {
                return null;
            }
            String lower = name.toLowerCase();
            if (lower.endsWith(".tsv")) {
                return TSV;
            }
            if (lower.endsWith(".csv")) {
                return CSV;
            }
            return null;
        }

    }

    // 数据(row * col,Jagged 容忍)
    private final List<List<String>> datas = new ArrayList<>();
    private int colCount = 2; // 列数

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final BaseMenuItem addColMenuItem = new BaseMenuItem("添加新列", false, () -> {
        int newCol = colCount;
        for (List<String> cells : datas) {
            while (cells.size() < colCount) {
                cells.add("");
            }
            cells.add("");
        }
        colCount++;
        seekToCol(newCol); // 直接跳到新列
    });
    private final BaseMenuItem addRowMenuItem = new BaseMenuItem("添加新行", false, () -> {
        int newRow = datas.size();
        List<String> row = new ArrayList<>();
        while (row.size() < colCount) {
            row.add("");
        }
        datas.add(row);
        seekToRow(newRow); // 直接跳到新行
    });

    // 状态
    private Format format = Format.CSV; // 当前格式

    // 视图
    private LattLayout lattLayout; // 网格布局
    private MaterialButtonToggleGroup formatGroup; // 格式开关
    private BottomSheetDialog editorDialog; // 当前编辑面板
    private PopupMenu popupMenu; // 当前弹出的菜单(页面销毁时兜底关掉)
    private InputMethodManager imm; // 输入法管理器

    // 文件通道
    private ActivityResultLauncher<String[]> openLauncher; // 打开文件
    private ActivityResultLauncher<String> createCsvLauncher; // 创建 CSV 文件
    private ActivityResultLauncher<String> createTsvLauncher; // 创建 TSV 文件

    // ===== 生命周期 =====

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        registerFileLaunchers();
        addSampleData();
        setTitle("表格编辑");
        addMenuItem(debugMenuItem);
        addMenuItem(addColMenuItem);
        addMenuItem(addRowMenuItem);
        setContentView(Linear(root -> {
            root.vertical();
            root.add(Linear(this::buildTopBar), -1, -2);
            root.view(LattLayout.class, -1, 0, ref -> {
                root.weight(ref, 1);
                lattLayout = ref.ref();
                lattLayout.setAdapter(new Adapter());
                lattLayout.setMeasureMode(AndroidViewRenderer.MEASURE_MODE_WIDTH); // 列宽跟随内容
            });
        }).get());
        // 绑定调试面板菜单
        debugMenuItem.setAction(() -> {
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
    }

    // 注册文件通道
    private void registerFileLaunchers() {
        openLauncher = getActivity().registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), this::load);
        createCsvLauncher = getActivity().registerForActivityResult(
                new ActivityResultContracts.CreateDocument(MIME_CSV), this::save);
        createTsvLauncher = getActivity().registerForActivityResult(
                new ActivityResultContracts.CreateDocument(MIME_TSV), this::save);
    }

    // 初始示例数据
    private void addSampleData() {
        datas.add(new ArrayList<>(Arrays.asList("#", "标题")));
        datas.add(new ArrayList<>(Arrays.asList("1", "内容")));
    }

    // ===== 顶栏 =====

    // 构建顶栏
    private void buildTopBar(RefLinear<LinearLayout, ?> top) {
        top.gravity(Gravity.CENTER_VERTICAL);
        // 格式开关
        top.layout(new MaterialButtonToggleGroup(this, null,
                com.google.android.material.R.attr.materialButtonToggleGroupStyle), -2, -2,
                this::buildFormatToggle);
        // 加载 / 保存(弹出菜单:文件与剪贴板两种通道)
        top.add(Button(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            top.weight(btn, 1);
            btn.text("加载").onClick(this::showLoadMenu);
        }));
        top.add(Button(MaterialButton.class, btn -> {
            top.weight(btn, 1);
            btn.text("保存").marginHorizontalDp(8).onClick(this::showSaveMenu);
        }));
    }

    // 构建格式开关
    private void buildFormatToggle(RefLayout<MaterialButtonToggleGroup, ?> ref) {
        var group = ref.ref();
        ref.marginDp(8);
        formatGroup = group;
        group.setSingleSelection(true); // 单选
        group.setSelectionRequired(true); // 不能全不选
        ref.add(Text(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            btn.id(ID_CSV).text("CSV");
            btn.ref().setCheckable(true);
        }));
        ref.add(Text(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            btn.id(ID_TSV).text("TSV");
            btn.ref().setCheckable(true);
        }));
        group.addOnButtonCheckedListener((g, id, checked) -> {
            if (checked) {
                format = Format.ofToggle(id);
            }
        });
        group.check(ID_CSV);
    }

    // 弹出并记住当前菜单,销毁时兜底关掉
    private void showPopup(PopupMenu menu) {
        if (popupMenu != null) {
            popupMenu.dismiss();
        }
        popupMenu = menu;
        menu.setOnDismissListener(m -> {
            if (popupMenu == m) {
                popupMenu = null;
            }
        });
        menu.show();
    }

    // 加载菜单
    private void showLoadMenu(View anchor) {
        var menu = new PopupMenu(this, anchor, 0, X_POPUP_MENU_STYLE, 0);
        menu.getMenu().add(0, 0, 0, "打开文件");
        menu.getMenu().add(0, 1, 1, "读取剪贴板");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 0) {
                openLauncher.launch(new String[]{"text/*"});
            } else {
                loadFromClipboard();
            }
            return true;
        });
        showPopup(menu);
    }

    // 保存菜单
    private void showSaveMenu(View anchor) {
        var menu = new PopupMenu(this, anchor, 0, X_POPUP_MENU_STYLE, 0);
        menu.getMenu().add(0, 0, 0, "保存文件");
        menu.getMenu().add(0, 1, 1, "写入剪贴板");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 0) {
                saveToFile();
            } else {
                saveToClipboard();
            }
            return true;
        });
        showPopup(menu);
    }

    // 长按操作菜单
    private void showOperationMenu(View anchor, int col, int row) {
        var menu = new PopupMenu(this, anchor, 0,
                X_POPUP_MENU_STYLE, 0);
        SubMenu colMenu = menu.getMenu().addSubMenu("列操作");
        MenuItem moveLeft = colMenu.add(0, 1, 1, "←列前移");
        MenuItem moveRight = colMenu.add(0, 2, 2, "列后移→");
        MenuItem deleteCol = colMenu.add(0, 3, 3, "删除列×");
        SubMenu rowMenu = menu.getMenu().addSubMenu("行操作");
        MenuItem moveUp = rowMenu.add(0, 4, 4, "↑行前移");
        MenuItem moveDown = rowMenu.add(0, 5, 5, "行后移↓");
        MenuItem deleteRow = rowMenu.add(0, 6, 6, "删除行✕");
        menu.getMenu().add(0, 7, 7, "复制内容");
        menu.getMenu().add(0, 8, 8, "清除内容");
        // 到达边界时禁用对应操作
        moveLeft.setEnabled(col > 0);
        moveRight.setEnabled(col < colCount - 1);
        deleteCol.setEnabled(colCount > 1);
        moveUp.setEnabled(row > 0);
        moveDown.setEnabled(row < datas.size() - 1);
        deleteRow.setEnabled(datas.size() > 1);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1 -> moveColumn(col, col - 1);
                case 2 -> moveColumn(col, col + 1);
                case 3 -> deleteColumn(col);
                case 4 -> moveRow(row, row - 1);
                case 5 -> moveRow(row, row + 1);
                case 6 -> deleteRow(row);
                case 7 -> copyCell(col, row);
                case 8 -> clearCell(col, row);
                default -> {
                    return false;
                }
            }
            return true;
        });
        showPopup(menu);
    }

    // 移动列(与目标列交换内容)
    private void moveColumn(int from, int to) {
        if (from == to || to < 0 || to >= colCount) {
            return;
        }
        for (List<String> cells : datas) {
            while (cells.size() <= Math.max(from, to)) {
                cells.add("");
            }
            String value = cells.get(from);
            cells.set(from, cells.get(to));
            cells.set(to, value);
        }
        if (lattLayout != null) {
            // 范围更新:一次重建受影响的列区间(失效重测按从左到右进行)
            lattLayout.updateRange(Math.min(from, to), 0,
                    Math.max(from, to), datas.size() - 1);
        }
    }

    // 删除列
    private void deleteColumn(int col) {
        if (colCount <= 1) {
            return;
        }
        var end = colCount - 1;
        for (List<String> cells : datas) {
            if (col < cells.size()) {
                cells.remove(col);
            }
        }
        colCount--;
        if (lattLayout != null) {
            // 从被删列开始,后面的列都左移了
            var c = col;
            while (c <= end) {
                lattLayout.updateCol(c);
                if (c == end) break;
                c++;
            }
        }
    }

    // 移动行(与目标行交换)
    private void moveRow(int from, int to) {
        if (from == to || to < 0 || to >= datas.size()) {
            return;
        }
        Collections.swap(datas, from, to);
        if (lattLayout != null) {
            // 范围更新:一次重建受影响的行区间
            lattLayout.updateRange(0, Math.min(from, to),
                    colCount - 1, Math.max(from, to));
        }
    }

    // 删除行
    private void deleteRow(int row) {
        if (datas.size() <= 1) {
            return;
        }
        var end = datas.size() - 1;
        datas.remove(row);
        if (lattLayout != null) {
            // 从被删行开始,后面的行都上移了
            var r = row;
            while (r <= end) {
                lattLayout.updateRow(r);
                if (r == end) break;
                r++;
            }
        }
    }

    // 复制单元格内容
    private void copyCell(int col, int row) {
        ClipboardManager cm = clipboard();
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("单元格", cell(row, col)));
            postText("已复制单元格");
        }
    }

    // 清除单元格内容
    private void clearCell(int col, int row) {
        setCell(row, col, "");
        lattLayout.update(col, row);
    }

    @Override
    protected void onDestroy() {
        if (editorDialog != null) {
            editorDialog.dismiss();
            editorDialog = null;
        }
        if (popupMenu != null) {
            popupMenu.dismiss();
            popupMenu = null;
        }
        if (lattLayout != null) {
            lattLayout.setAdapter(null);
            lattLayout = null;
        }
        super.onDestroy();
    }

    // ===== 加载 =====

    // 读取文件
    private void load(Uri uri) {
        if (uri == null) {
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                postText("无法打开文件");
                return;
            }
            loadText(new String(readAll(in), StandardCharsets.UTF_8),
                    Format.ofFileName(uri.getLastPathSegment()));
        } catch (Exception e) {
            postText("读取失败：" + e.getMessage());
        }
    }

    // 读取剪贴板
    private void loadFromClipboard() {
        ClipboardManager cm = clipboard();
        ClipData clip = cm != null ? cm.getPrimaryClip() : null;
        if (clip == null || clip.getItemCount() == 0) {
            postText("剪贴板是空的");
            return;
        }
        ClipData.Item item = clip.getItemAt(0);
        CharSequence text = item.getText() != null ? item.getText() : item.coerceToText(this);
        loadText(text.toString());
    }

    // 解析文本(自动识别 CSV/TSV)
    private void loadText(String text) {
        loadText(text, null);
    }

    // 解析文本(hint 为非空的格式提示,例如文件后缀)
    private void loadText(String text, Format hint) {
        try {
            format = hint != null ? hint : detect(text);
            syncFormatToggle();
            applyRows(parse(text));
            postText("已加载 " + datas.size() + " 行、" + colCount + " 列（" + format.name() + "）");
        } catch (Exception e) {
            postText("解析失败：" + e.getMessage());
        }
    }

    // 用当前格式解析
    private List<String[]> parse(String text) {
        var settings = new CsvParserSettings();
        settings.getFormat().setDelimiter(format.delimiter); // CSV/TSV 分隔符
        settings.setNullValue("");
        settings.setSkipEmptyLines(false); // 保留空行
        settings.setIgnoreLeadingWhitespaces(false); // 保留单元格内的空白
        settings.setIgnoreTrailingWhitespaces(false);
        return new CsvParser(settings).parseAll(new StringReader(text));
    }

    // 替换全部数据并重建
    private void applyRows(List<String[]> rows) {
        datas.clear();
        for (String[] row : rows) {
            datas.add(new ArrayList<>(Arrays.asList(row)));
        }
        if (datas.isEmpty()) {
            datas.add(new ArrayList<>());
        }
        trimEmptyEdges(); // 去掉首尾的全空行/全空列
        refreshGrid();
    }

    // 去掉首尾的全空行/全空列
    private void trimEmptyEdges() {
        // 尾部空行
        while (datas.size() > 1 && isRowEmpty(datas.size() - 1)) {
            datas.remove(datas.size() - 1);
        }
        // 头部空行
        while (datas.size() > 1 && isRowEmpty(0)) {
            datas.remove(0);
        }
        // 列数
        int columns = 1;
        for (List<String> row : datas) {
            columns = Math.max(columns, row.size());
        }
        // 尾部空列
        while (columns > 1 && isColEmpty(columns - 1)) {
            columns--;
        }
        // 头部空列
        int start = 0;
        while (start < columns - 1 && isColEmpty(start)) {
            start++;
        }
        if (start > 0) {
            for (List<String> row : datas) {
                if (row.size() > start) {
                    row.subList(0, start).clear();
                }
            }
            columns -= start;
        }
        colCount = Math.max(1, columns);
    }

    // 整行为空
    private boolean isRowEmpty(int row) {
        List<String> cells = datas.get(row);
        for (String cell : cells) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // 整列为空
    private boolean isColEmpty(int col) {
        for (List<String> row : datas) {
            String cell = col < row.size() ? row.get(col) : "";
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // 识别格式:分别按两种分隔符解析,取"多列且列数一致"得分更高的
    private Format detect(String text) {
        double csv = consistency(text, Format.CSV);
        double tsv = consistency(text, Format.TSV);
        return tsv > csv ? Format.TSV : Format.CSV;
    }

    // 列数一致性得分:多列行的众数列数占比
    private double consistency(String text, Format format) {
        var settings = new CsvParserSettings();
        settings.getFormat().setDelimiter(format.delimiter);
        settings.setSkipEmptyLines(true);
        List<String[]> rows = new CsvParser(settings).parseAll(new StringReader(text));
        if (rows.isEmpty()) {
            return 0;
        }
        HashMap<Integer, Integer> counts = new HashMap<>();
        int multi = 0;
        for (String[] row : rows) {
            if (row.length > 1) {
                multi++;
            }
            counts.put(row.length, counts.getOrDefault(row.length, 0) + 1);
        }
        if (multi == 0) {
            return 0;
        }
        int mode = 0;
        for (int count : counts.values()) {
            mode = Math.max(mode, count);
        }
        return (double) mode / rows.size();
    }

    // 同步格式开关
    private void syncFormatToggle() {
        if (formatGroup != null) {
            formatGroup.check(format.toggleId());
        }
    }

    // ===== 保存 =====

    // 按当前格式创建文件
    private void saveToFile() {
        if (format == Format.CSV) {
            createCsvLauncher.launch(Format.CSV.fileName());
        } else {
            createTsvLauncher.launch(Format.TSV.fileName());
        }
    }

    // 写出到文件
    private void save(Uri uri) {
        if (uri == null) {
            return;
        }
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                postText("无法写入文件");
                return;
            }
            out.write(toText().getBytes(StandardCharsets.UTF_8));
            out.flush();
            postText("已保存 " + datas.size() + " 行");
        } catch (Exception e) {
            postText("保存失败：" + e.getMessage());
        }
    }

    // 写入剪贴板
    private void saveToClipboard() {
        ClipboardManager cm = clipboard();
        if (cm == null) {
            postText("剪贴板不可用");
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, toText()));
        postText("已写入剪贴板");
    }

    // 序列化为当前格式的文本
    private String toText() {
        var settings = new CsvWriterSettings();
        settings.getFormat().setDelimiter(format.delimiter); // CSV/TSV 分隔符
        var out = new StringWriter();
        var writer = new CsvWriter(out, settings);
        try {
            for (List<String> row : datas) {
                writer.writeRow(row.toArray(new String[0]));
            }
        } finally {
            writer.close();
        }
        return out.toString();
    }

    // ===== 网格 =====

    // 跳到指定列(保持当前行)
    private void seekToCol(int col) {
        if (lattLayout == null) {
            return;
        }
        LayoutModel model = lattLayout.getLayoutModel();
        lattLayout.seek(col, model != null ? model.rowStart : 0);
    }

    // 跳到指定行(保持当前列)
    private void seekToRow(int row) {
        if (lattLayout == null) {
            return;
        }
        LayoutModel model = lattLayout.getLayoutModel();
        lattLayout.seek(model != null ? model.colStart : 0, row);
    }

    // 数据更换后重建网格
    private void refreshGrid() {
        if (lattLayout == null) {
            return;
        }
        lattLayout.updateAll(); // 清空全部测量结果并重建
        lattLayout.seek(0, 0); // 回到原点
    }

    // 读取单元格(容忍参差不齐的行)
    private String cell(int row, int col) {
        if (row < 0 || row >= datas.size()) {
            return "";
        }
        List<String> cells = datas.get(row);
        return col >= 0 && col < cells.size() ? cells.get(col) : "";
    }

    // 写入单元格(按需补行/补列)
    private void setCell(int row, int col, String value) {
        while (datas.size() <= row) {
            datas.add(new ArrayList<>());
        }
        List<String> cells = datas.get(row);
        while (cells.size() <= col) {
            cells.add("");
        }
        cells.set(col, value);
        colCount = Math.max(colCount, col + 1);
    }

    // ===== 单元格编辑 =====

    // 打开编辑面板
    private void openEditor(int col, int row) {
        TextInputEditText editor = createEditor(cell(row, col));
        editorDialog = createSheet(editor, col, row);
        editorDialog.show();
    }

    // 创建多行输入框
    private TextInputEditText createEditor(String text) {
        return Text(TextInputEditText.class, editor -> {
            editor.background(null); // 去掉自带背景,不然 TextInputLayout 的 M3 描边显示不出来
            editor.minHeightDp(54)
            .paddingDp(12)
            .text(text);
            TextInputEditText edit = editor.ref();
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            edit.setMinLines(1);
            edit.setMaxLines(5);
            edit.setSelection(text.length());
            // 跟随主题的表面内容色,暗色模式下自动变亮
            edit.setTextColor(color(M_COLOR_ON_SURFACE));
            // 常规字形,不跟随粗体
            edit.setTypeface(Typeface.create(edit.getTypeface(), Typeface.NORMAL));
            // 行间距:接近专业文本编辑器的阅读质感
            edit.setLineSpacing(dp2px(6), 1.0f);
        }).get();
    }

    // 创建底部面板(输入框 + 保存按钮)
    private BottomSheetDialog createSheet(TextInputEditText editor, int col, int row) {
        var dialog = new BottomSheetDialog(this,
                com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setContentView(Linear(rowLayout -> {
            rowLayout.horizontal();
            rowLayout.gravity(Gravity.BOTTOM);
            rowLayout.paddingDp(16);
            rowLayout.layout(TextInputLayout.class, 0, -2, input -> {
                rowLayout.weight(input, 1);
                input.ref().setHint(col + "," + row);
                input.view(editor, -1, -1);
            });
            var saveParams = new LinearLayout.LayoutParams(-2, -2);
            saveParams.leftMargin = dp2px(12);
            rowLayout.add(Button(MaterialButton.class, btn -> {
                btn.text("保存");
                btn.onClick(v -> {
                    setCell(row, col, editor.getText().toString());
                    dialog.dismiss();
                    lattLayout.update(col, row); // 只更新被编辑的单元格
                });
            }), saveParams);
        }).get());
        dialog.setOnShowListener(d -> {
            stripTopInset(dialog);
            if (dialog.getWindow() != null) {
                // 输入法弹出时把面板顶起来，窗口一显示就拉起输入法
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            // 面板完成显示后再抢焦点拉输入法，窗口没就绪时 IMM 会静默忽略
            editor.requestFocus();
            editor.post(() -> imm.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT));
        });
        return dialog;
    }

    // 去掉面板顶部的系统栏内边距(空白标题条)
    private void stripTopInset(BottomSheetDialog dialog) {
        View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet != null) {
            sheet.setPadding(sheet.getPaddingLeft(), 0,
                    sheet.getPaddingRight(), sheet.getPaddingBottom());
        }
    }

    // ===== 工具 =====

    // 剪贴板服务
    private ClipboardManager clipboard() {
        return (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    }

    // 读取全部字节
    private static byte[] readAll(InputStream in) throws Exception {
        var buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int length;
        while ((length = in.read(chunk)) != -1) {
            buffer.write(chunk, 0, length);
        }
        return buffer.toByteArray();
    }

    // ===== 单元格 =====

    // 展示单元格
    private class Holder extends LattLayout.LattHolder {

        final MaterialTextView textView;
        final GradientDrawable gd = new GradientDrawable();
        int col; // 当前列
        int row; // 当前行

        Holder() {
            super(Text(MaterialTextView.class, tv -> {
                tv.textSizeDp(18)
                .gravity(Gravity.CENTER)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .textColor(color(M_COLOR_ON_SURFACE));
            }).get());
            textView = (MaterialTextView) contentView;
            gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            textView.setBackground(gd);
            textView.setOnClickListener(v -> openEditor(col, row));
            textView.setOnLongClickListener(v -> {
                showOperationMenu(v, getCol(), getRow());
                return true;
            });
        }

        // 绑定数据
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            gd.setColor(row == 0 ? color(M_COLOR_TERTIARY_CONTAINER) : Color.TRANSPARENT);
            textView.setTypeface((Typeface) null, row == 0 ? Typeface.BOLD : Typeface.NORMAL);
            textView.setText(cell(row, col));
        }

    }

    // 适配器
    private class Adapter extends LattLayout.Adapter {

        @Override
        public LattLayout.LattHolder onCreateLattHolder(int type) {
            return new Holder();
        }

        @Override
        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
            ((Holder) holder).bind(col, row);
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
            return colCount - 1;
        }

        @Override
        public int getBottomBound() {
            return datas.size() - 1;
        }

    }

}
