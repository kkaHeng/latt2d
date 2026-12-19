package com.ahheng.latt2d.demo.ai;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// AI 控制中枢:模式切换 + 游戏自定配置 + 开始/停止
public final class AiControlPanel implements HDSL, UiMod, MResMod {

    private static final int ID_MODE_HUMAN = 1; // 人机
    private static final int ID_MODE_AI = 2; // 机机

    private final Context context; // 上下文
    private final AiConfigProvider provider; // 游戏回调
    private AiMatchMode selected = AiMatchMode.HUMAN_VS_AI; // 当前选中的模式
    private LinearLayout optionHost; // 配置项容器
    private Map<String, String> values = new LinkedHashMap<>(); // 选择结果
    private boolean running; // 是否正在对战
    private BottomSheetDialog dialog; // 当前面板(页面销毁时关掉)

    public AiControlPanel(Context context, AiConfigProvider provider) {
        this.context = context;
        this.provider = provider;
    }

    @Override
    public Context getContext() {
        return context;
    }

    @Override
    public Context ctx() {
        return context;
    }

    // 设置对战状态(面板打开时显示当前状态)
    public void setRunning(boolean running) {
        this.running = running;
    }

    // 构建配置项(按当前模式的可见性过滤)
    private void buildOptions(LinearLayout host, Map<String, String> values) {
        host.removeAllViews();
        for (var option : provider.options()) {
            if (!option.visibleIn(selected)) continue; // 当前模式不显示该配置
            var label = new android.widget.TextView(context);
            label.setText(option.label());
            label.setTextSize(14);
            label.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
            var labelLp = new LinearLayout.LayoutParams(-1, -2);
            labelLp.bottomMargin = dp2px(6);
            host.addView(label, labelLp);

            var group = new MaterialButtonToggleGroup(context);
            group.setSingleSelection(true);
            group.setSelectionRequired(true);
            var choices = option.choices() == null ? new String[0] : option.choices();
            for (var i = 0; i < choices.length; i++) {
                var button = new MaterialButton(context, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
                button.setId(i + 1);
                button.setText(choices[i]);
                button.setCheckable(true);
                button.setPadding(0, button.getPaddingTop(), 0, button.getPaddingBottom());
                button.setMinWidth(0);
                group.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
            }
            // 保留已选值,否则用默认值
            var current = values.get(option.key());
            var index = 0;
            if (current != null) {
                for (var i = 0; i < choices.length; i++) {
                    if (choices[i].equals(current)) { index = i; break; }
                }
            } else {
                index = Math.max(0, Math.min(choices.length - 1, option.defaultIndex()));
                if (choices.length > 0) values.put(option.key(), choices[index]);
            }
            if (choices.length > 0) group.check(index + 1);
            group.addOnButtonCheckedListener((g, id, checked) -> {
                var i = id - 1;
                if (checked && i >= 0 && i < choices.length) {
                    values.put(option.key(), choices[i]);
                }
            });
            var groupLp = new LinearLayout.LayoutParams(-1, -2);
            groupLp.bottomMargin = dp2px(14);
            host.addView(group, groupLp);
        }
    }

    // 模式切换后重建配置项
    private void rebuildOptions() {
        if (optionHost != null) buildOptions(optionHost, values);
    }

    // 关掉挂着的面板(页面销毁时调用,避免窗口泄漏)
    public void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    // 弹出面板
    public void show() {
        var dialog = new BottomSheetDialog(context,
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        this.dialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (this.dialog == d) {
                this.dialog = null;
            }
        });
        values.clear();
        var options = provider.options();

        var content = Linear(root -> {
            root.vertical();
            root.paddingDp(20);

            // 标题
            root.add(Text(tv -> {
                tv.text("AI 控制");
                tv.textSizeDp(18);
                tv.textColor(color(M_COLOR_ON_SURFACE));
                tv.marginBottomDp(4);
            }));
            root.add(Text(tv -> {
                tv.text(running ? "当前状态:对战中" : "当前状态:未开始");
                tv.textSizeDp(13);
                tv.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                tv.marginBottomDp(14);
            }));

            // 模式切换
            root.add(Text(tv -> {
                tv.text("模式");
                tv.textSizeDp(14);
                tv.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                tv.marginBottomDp(6);
            }));
            var modeGroup = new MaterialButtonToggleGroup(context);
            modeGroup.setSingleSelection(true);
            modeGroup.setSelectionRequired(true);
            modeGroup.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            var humanBtn = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
            humanBtn.setId(ID_MODE_HUMAN);
            humanBtn.setText(AiMatchMode.HUMAN_VS_AI.getLabel());
            humanBtn.setCheckable(true);
            // 去掉左右内边距与最小宽度,避免等分宽度下长文本被截断
            humanBtn.setPadding(0, humanBtn.getPaddingTop(), 0, humanBtn.getPaddingBottom());
            humanBtn.setMinWidth(0);
            modeGroup.addView(humanBtn, new LinearLayout.LayoutParams(0, -2, 1));
            var aiBtn = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
            aiBtn.setId(ID_MODE_AI);
            aiBtn.setText(AiMatchMode.AI_VS_AI.getLabel());
            aiBtn.setCheckable(true);
            aiBtn.setPadding(0, aiBtn.getPaddingTop(), 0, aiBtn.getPaddingBottom());
            aiBtn.setMinWidth(0);
            modeGroup.addView(aiBtn, new LinearLayout.LayoutParams(0, -2, 1));
            modeGroup.addOnButtonCheckedListener((g, id, checked) -> {
                if (!checked) return;
                selected = id == ID_MODE_HUMAN ? AiMatchMode.HUMAN_VS_AI : AiMatchMode.AI_VS_AI;
                rebuildOptions();
            });
            modeGroup.check(selected == AiMatchMode.HUMAN_VS_AI ? ID_MODE_HUMAN : ID_MODE_AI);
            var modeLp = new LinearLayout.LayoutParams(-1, -2);
            modeLp.bottomMargin = dp2px(14);
            root.view(modeGroup, modeLp);

            // 游戏自定配置(模式切换时重建)
            optionHost = new LinearLayout(context);
            optionHost.setOrientation(LinearLayout.VERTICAL);
            root.view(optionHost, new LinearLayout.LayoutParams(-1, -2));
            buildOptions(optionHost, values);

            // 操作按钮
            root.add(Linear(buttons -> {
                buttons.horizontal();
                buttons.gravity(Gravity.END);
                buttons.add(Text(MaterialButton.class, null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                    btn.text("关闭");
                    btn.marginEndDp(8);
                    btn.onClick(v -> dialog.dismiss());
                }));
                buttons.add(Text(MaterialButton.class, btn -> {
                    btn.text(running ? "停止" : "开始");
                    btn.onClick(v -> {
                        dialog.dismiss();
                        if (running) {
                            running = false;
                            provider.onStop();
                        } else {
                            running = true;
                            provider.onStart(selected, new LinkedHashMap<>(values));
                        }
                    });
                }));
            }), -1, -2);
        }).get();

        dialog.setContentView(content);
        dialog.show();
    }

}
