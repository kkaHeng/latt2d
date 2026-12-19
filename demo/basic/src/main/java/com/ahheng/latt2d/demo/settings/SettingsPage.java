package com.ahheng.latt2d.demo.settings;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

// 设置页基础设施:滑条/开关/单选三类设置项,RecyclerView 承载列表
// 每项只给取值与写值回调,恢复默认由调用方改完数据后页面统一刷新回显
public final class SettingsPage implements UiMod, MResMod {

    private final Context context; // 宿主上下文
    private final List<Item> items = new ArrayList<>(); // 设置项
    private String title = "设置"; // 页面标题
    private Runnable resetAction; // 恢复默认:只改数据,页面负责刷新回显
    private Adapter adapter; // 列表适配器
    private View root; // 已构建的页面视图(复用)

    public SettingsPage(Context context) {
        this.context = context;
    }

    @Override
    public Context getContext() {
        return context;
    }

    public SettingsPage title(String title) {
        this.title = title;
        return this;
    }

    public SettingsPage reset(Runnable action) {
        this.resetAction = action;
        return this;
    }

    public SettingsPage slider(String label, int min, int max, String unit,
                              IntSupplier getter, IntConsumer setter) {
        items.add(new SliderItem(label, min, max, unit, getter, setter));
        return this;
    }

    public SettingsPage toggle(String label, BooleanSupplier getter, Consumer<Boolean> setter) {
        items.add(new SwitchItem(label, getter, setter));
        return this;
    }

    public SettingsPage choice(String label, String[] choices, IntSupplier getter, IntConsumer setter) {
        items.add(new ChoiceItem(label, choices, getter, setter));
        return this;
    }

    // 构建页面(标题与恢复默认固定,设置项由 RecyclerView 滚动承载)
    public View build() {
        if (root != null) {
            return root;
        }
        adapter = new Adapter();
        var list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(adapter);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, dp2px(20));
        var listLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listLp.topMargin = dp2px(8);

        var layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp2px(20), dp2px(20), dp2px(20), dp2px(20));
        layout.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        var titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(26);
        titleView.setTextColor(color(M_COLOR_ON_SURFACE));
        layout.addView(titleView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        var reset = new MaterialButton(context, null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle);
        reset.setText("恢复默认");
        reset.setOnClickListener(v -> {
            if (resetAction != null) {
                resetAction.run();
            }
            refresh(); // 改完数据后统一回显(滑条/开关/芯片都从 getter 重读)
        });
        var resetLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.topMargin = dp2px(8);
        layout.addView(reset, resetLp);

        layout.addView(list, listLp);
        root = layout;
        return root;
    }

    // 数据被外部改动后回显一遍
    public void refresh() {
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    // 设置项基类
    private static abstract class Item {
        final String label;

        Item(String label) {
            this.label = label;
        }

        abstract int viewType();
    }

    private static final class SliderItem extends Item {
        final int min;
        final int max;
        final String unit;
        final IntSupplier getter;
        final IntConsumer setter;

        SliderItem(String label, int min, int max, String unit, IntSupplier getter, IntConsumer setter) {
            super(label);
            this.min = min;
            this.max = max;
            this.unit = unit;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        int viewType() {
            return 0;
        }
    }

    private static final class SwitchItem extends Item {
        final BooleanSupplier getter;
        final Consumer<Boolean> setter;

        SwitchItem(String label, BooleanSupplier getter, Consumer<Boolean> setter) {
            super(label);
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        int viewType() {
            return 1;
        }
    }

    private static final class ChoiceItem extends Item {
        final String[] choices;
        final IntSupplier getter;
        final IntConsumer setter;

        ChoiceItem(String label, String[] choices, IntSupplier getter, IntConsumer setter) {
            super(label);
            this.choices = choices;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        int viewType() {
            return 2;
        }
    }

    // 列表适配器:每种设置项一个 ViewHolder
    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public int getItemViewType(int position) {
            // 每个位置独立类型:滑条区间各不相同,跨位置复用可能把旧值带进新范围
            return position * 3 + items.get(position).viewType();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return switch (viewType % 3) {
                case 0 -> new SliderHolder();
                case 1 -> new SwitchHolder();
                default -> new ChoiceHolder();
            };
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            var item = items.get(position);
            if (holder instanceof SliderHolder h) {
                h.bind((SliderItem) item);
            } else if (holder instanceof SwitchHolder h) {
                h.bind((SwitchItem) item);
            } else if (holder instanceof ChoiceHolder h) {
                h.bind((ChoiceItem) item);
            }
        }
    }

    // 滑条行:名称 + 当前值在上一行,滑条在下一行
    private final class SliderHolder extends RecyclerView.ViewHolder {
        private final TextView label;
        private final Slider slider;
        private SliderItem item;
        private boolean binding;

        SliderHolder() {
            super(new LinearLayout(context));
            var row = (LinearLayout) itemView;
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp2px(4), dp2px(10), dp2px(4), dp2px(2));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            label = new TextView(context);
            label.setTextSize(15);
            label.setTextColor(color(M_COLOR_ON_SURFACE));
            row.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            slider = new Slider(context);
            row.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            slider.addOnChangeListener((s, value, fromUser) -> {
                if (binding || item == null) {
                    return;
                }
                int v = Math.round(value);
                item.setter.accept(v);
                label.setText(sliderLabel(item, v));
            });
        }

        void bind(SliderItem item) {
            binding = true;
            this.item = item;
            int value = Math.max(item.min, Math.min(item.max, item.getter.getAsInt()));
            label.setText(sliderLabel(item, value));
            slider.setValueTo(item.max);
            slider.setValueFrom(item.min);
            slider.setStepSize(1f);
            slider.setValue(value);
            binding = false;
        }
    }

    // 开关行:名称居左,开关居右
    private final class SwitchHolder extends RecyclerView.ViewHolder {
        private final TextView label;
        private final MaterialSwitch sw;
        private SwitchItem item;
        private boolean binding;

        SwitchHolder() {
            super(new LinearLayout(context));
            var row = (LinearLayout) itemView;
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp2px(4), dp2px(10), dp2px(4), dp2px(10));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            label = new TextView(context);
            label.setTextSize(15);
            label.setTextColor(color(M_COLOR_ON_SURFACE));
            row.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sw = new MaterialSwitch(context);
            row.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sw.setOnCheckedChangeListener((b, checked) -> {
                if (binding || item == null) {
                    return;
                }
                item.setter.accept(checked);
            });
        }

        void bind(SwitchItem item) {
            binding = true;
            this.item = item;
            label.setText(item.label);
            sw.setChecked(item.getter.getAsBoolean());
            binding = false;
        }
    }

    // 单选行:名称在上一行,芯片组在下一行
    private final class ChoiceHolder extends RecyclerView.ViewHolder {
        private final TextView label;
        private final ChipGroup group;
        private ChoiceItem item;
        private boolean binding;

        ChoiceHolder() {
            super(new LinearLayout(context));
            var row = (LinearLayout) itemView;
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp2px(4), dp2px(10), dp2px(4), dp2px(2));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            label = new TextView(context);
            label.setTextSize(15);
            label.setTextColor(color(M_COLOR_ON_SURFACE));
            row.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            group = new ChipGroup(context);
            group.setSingleSelection(true);
            group.setSelectionRequired(true);
            row.addView(group, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        void bind(ChoiceItem item) {
            binding = true;
            this.item = item;
            label.setText(item.label);
            group.removeAllViews();
            for (int i = 0; i < item.choices.length; i++) {
                var chip = new Chip(context);
                chip.setText(item.choices[i]);
                chip.setCheckable(true);
                chip.setCheckedIconVisible(true);
                final int index = i;
                chip.setOnCheckedChangeListener((c, checked) -> {
                    if (checked && !binding && this.item != null) {
                        this.item.setter.accept(index);
                    }
                });
                group.addView(chip);
            }
            int selected = Math.max(0, Math.min(item.choices.length - 1, item.getter.getAsInt()));
            if (selected >= 0 && group.getChildCount() > 0) {
                ((Chip) group.getChildAt(selected)).setChecked(true);
            }
            binding = false;
        }
    }

    private static String sliderLabel(SliderItem item, int value) {
        return item.unit.isEmpty() ? item.label + ": " + value
            : item.label + ": " + value + " " + item.unit;
    }

}
