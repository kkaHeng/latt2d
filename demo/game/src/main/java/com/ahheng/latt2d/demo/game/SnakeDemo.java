package com.ahheng.latt2d.demo.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.util.android.ShotSaver;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.service.LayoutEngine;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

// 贪吃蛇 Demo(标准版:吃果增长、撞身结束、穿墙、计分与提速)
public class SnakeDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int DEFAULT_SPEED = 220; // 默认初始间隔(毫秒)
    private static final int DEFAULT_STEP = 5; // 默认每果提速
    private static final int DEFAULT_FOOD = 1; // 默认场上苹果数
    private static final int SPEED_FLOOR = 80; // 提速下限
    private static final int MAX_QUEUE = 2; // 预输入缓冲上限

    // 操控方式
    private static final int TOUCH_HOLD = 0; // 按住:手落在哪个按钮区方向就是哪
    private static final int TOUCH_SWIPE = 1; // 划动:手势滑向哪方向就是哪

    // 素材类型
    private static final int TYPE_BLANK = 0;
    private static final int TYPE_HEAD = 1;
    private static final int TYPE_BODY = 2;
    private static final int TYPE_FOOD = 3;
    private static final int ANGLE_SHIFT = 4; // 角度位(蛇头内部状态:0右 1下 2左 3上)
    private static final int ANGLE_MASK = 3;

    // 方向(与角度一致)
    private static final int DIR_R = 0;
    private static final int DIR_D = 1;
    private static final int DIR_L = 2;
    private static final int DIR_U = 3;
    private static final int[] DX = {1, 0, -1, 0};
    private static final int[] DY = {0, 1, 0, -1};

    // 像素配色
    private static final int BODY_COLOR = 0xFF4CAF50; // 蛇身
    private static final int HEAD_COLOR = 0xFF7BC96A; // 蛇头
    private static final int EYE_COLOR = 0xFF10180E; // 眼睛
    private static final int FOOD_COLOR = 0xFFE53935; // 苹果
    private static final int FOOD_SHINE = 0x66FFFFFF; // 苹果高光

    private View homePage; // 主页(页面本体)
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final ShotSaver shotSaver = new ShotSaver(this); // 截图

    // 子页:实例复用，内容首次进入时创建；游戏子页出栈时收尾对局
    private final UiPage.SubUiPage settingsScreen = new UiPage.SubUiPage() {
        @Override protected View onCreateContentView() { return buildSettingsPage(); }
        @Override public CharSequence getTitle() { return "设置"; }
    };
    private final UiPage.SubUiPage gameScreen = new UiPage.SubUiPage() {
        @Override protected View onCreateContentView() { return buildGamePage(); }
        @Override public CharSequence getTitle() { return "游戏"; }
        @Override protected void onExit() {
            running = false;
            timer.removeCallbacks(tick);
            timer.removeCallbacks(countdown);
            if (resumeOverlay != null) resumeOverlay.setVisibility(View.GONE);
        }
    };

    // 设置项(内存态，进页面重置)
    private int settingSpeed = DEFAULT_SPEED; // 初始间隔(毫秒/格)
    private int settingStep = DEFAULT_STEP; // 难度:每吃一个的常驻提速(毫秒)
    private int settingFood = DEFAULT_FOOD; // 场上常驻苹果数
    private boolean settingWallDeath = true; // 撞墙是否死亡(关闭则穿墙)
    private int settingTouch = TOUCH_HOLD; // 操控方式

    private float swipeX; // 划动起点
    private float swipeY;
    private final List<ImageView> dirButtons = new ArrayList<>(); // 方向按钮(划动模式下隐藏)
    private LattView lattView; // 游戏区
    private android.widget.TextView scoreText; // 分数

    private int grid = 21; // 游戏区边长(格,由开始的档位决定)
    private int[][] board; // [row-1][col-1] 类型+蛇头角度(resetBoard 按边长分配)
    private final ArrayDeque<Long> snake = new ArrayDeque<>(); // 蛇身(头前尾后，引擎同款格子 id)
    private final ArrayDeque<Integer> dirQueue = new ArrayDeque<>(); // 预输入方向
    private final Random rnd = new Random();
    private int dir; // 当前前进方向
    private int score; // 分数
    private boolean running; // 是否进行中
    private int interval = DEFAULT_SPEED; // 当前前进间隔
    private int cellSize; // 格子像素
    private int boardPad; // 棋盘内边距(容纳一圈描边,免得被格子色块压住)
    private Bitmap arrowBitmap; // 方向按钮素材(基准朝上，半透明)
    private final Handler timer = new Handler(Looper.getMainLooper()); // 自动前进计时器

    private View resumeOverlay; // 恢复倒计时遮罩(后台回来给 3 秒缓冲)
    private android.widget.TextView resumeText;
    private int resumeCount; // 剩余秒数
    private final Runnable countdown = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            if (resumeCount <= 1) {
                hideResumeOverlay();
                timer.postDelayed(tick, interval);
                return;
            }
            resumeCount--;
            resumeText.setText(String.valueOf(resumeCount));
            timer.postDelayed(this, 1000);
        }
    };

    private final Picture[] pictures = new Picture[4]; // 每种素材一张

    // 自动前进
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            step();
            timer.postDelayed(this, interval);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("贪吃蛇");
        boardPad = dp2px(1.5f); // 与边框描边同宽
        loadSettings();
        arrowBitmap = makeArrowBitmap();
        shotSaver.register(); // 截图权限回调(挂载后注册)
        homePage = buildHomePage();
        setContentView(homePage); // 主页是本体，设置/游戏进子页栈
        addMenuItem(new BaseMenuItem("重新开始", false, () -> startGame(grid)));
        addMenuItem(new BaseMenuItem("保存截图", false, this::saveScreenshot));
        addMenuItem(debugMenuItem);
        debugMenuItem.setAction(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
    }

    @Override
    protected void onPause() {
        // 退到后台自动暂停
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 进行中的对局回到前台:3 秒倒计时再继续
        if (running) {
            beginResume();
        }
    }

    @Override
    protected void onDestroy() {
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        if (lattView != null) { // 子页未进过时游戏内容还没建
            lattView.setAdapter(null);
            lattView = null;
        }
        super.onDestroy();
    }

    // ===== 游戏流程 =====

    // 进入游戏子界面并开一局
    private void enterGame(int size) {
        enterSubscreen(gameScreen);
        startGame(size);
    }

    // 开始一局(带场地档位)
    private void startGame(int size) {
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        grid = size;
        resetBoard();
        hideResumeOverlay(); // 收掉挂着的倒计时遮罩
        remeasureBoard(); // 档位变了,重新定格子
        running = true;
        beginResume(); // 开局也倒 3 秒再走
    }

    // 恢复默认设置并重建设置页(滑条/开关回显默认)
    private void resetSettings() {
        settingSpeed = DEFAULT_SPEED;
        settingStep = DEFAULT_STEP;
        settingFood = DEFAULT_FOOD;
        settingWallDeath = true;
        settingTouch = TOUCH_HOLD;
        saveSettings();
        settingsScreen.setContentView(buildSettingsPage()); // 换掉子页存的旧视图
        refreshSubscreen(); // 回显重建后的设置页
    }

    // 设置页:速度 / 难度 / 苹果数 / 撞墙开关(返回走 Toolbar/系统返回键)
    private View buildSettingsPage() {
        return Linear(s -> {
            s.size(-1, -1);
            s.vertical();
            s.paddingDp(20);
            s.add(Text(t -> {
                t.text("设置");
                t.textSize(26);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            s.add(Button(com.google.android.material.button.MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btn.text("恢复默认");
                btn.onClick(v -> resetSettings());
            }), -1, -2);
            s.view(buildSlider("初始速度间隔", 100, 500, "毫秒", () -> settingSpeed, v -> { settingSpeed = v; saveSettings(); }), -1, -2);
            s.view(buildSlider("难度(每果提速)", 0, 30, "毫秒", () -> settingStep, v -> { settingStep = v; saveSettings(); }), -1, -2);
            s.view(buildSlider("场上苹果数", 1, 10, "个", () -> settingFood, v -> { settingFood = v; saveSettings(); }), -1, -2);
            s.view(buildSwitch("撞墙死亡(关闭则穿墙)", () -> settingWallDeath, v -> { settingWallDeath = v; saveSettings(); }), -1, -2);
            s.view(buildChoice("操控方式", new String[]{"按住", "划动"}, settingTouch, v -> { settingTouch = v; saveSettings(); applyTouchMode(); }), -1, -2);
        }).get();
    }

    // 设置文件(app 私有目录)
    private File settingsFile() {
        return new File(myContext().getFilesDir(), "snake_settings.json");
    }

    // 保存设置(json)
    private void saveSettings() {
        var root = new JSONObject();
        try {
            root.put("speed", settingSpeed);
            root.put("step", settingStep);
            root.put("food", settingFood);
            root.put("wallDeath", settingWallDeath);
            root.put("touch", settingTouch);
            try (var out = new FileWriter(settingsFile())) {
                out.write(root.toString());
            }
        } catch (Exception e) {
            // 设置保存失败不影响游戏
        }
    }

    // 读取设置(文件不存在或损坏时保持当前值)
    private void loadSettings() {
        var file = settingsFile();
        if (!file.exists()) {
            return;
        }
        try (var reader = new FileReader(file)) {
            var buffer = new StringBuilder();
            char[] buf = new char[512];
            int n;
            while ((n = reader.read(buf)) > 0) {
                buffer.append(buf, 0, n);
            }
            var root = new JSONObject(buffer.toString());
            settingSpeed = root.optInt("speed", settingSpeed);
            settingStep = root.optInt("step", settingStep);
            settingFood = root.optInt("food", settingFood);
            settingWallDeath = root.optBoolean("wallDeath", settingWallDeath);
            settingTouch = root.optInt("touch", settingTouch);
        } catch (Exception e) {
            // 设置读取失败保持默认
        }
    }

    // 设置回调
    private interface IntCallback {
        void run(int value);
    }

    private interface BoolCallback {
        void run(boolean value);
    }

    private interface IntSupplier {
        int get();
    }

    private interface BoolSupplier {
        boolean get();
    }

    // 设置行:名称 + 当前值 + 滑条(M3)
    private View buildSlider(String label, int min, int max, String unit, IntSupplier getter, IntCallback setter) {
        var slider = new Slider(myContext());
        slider.setValueFrom(min);
        slider.setValueTo(max);
        slider.setStepSize(1);
        slider.setValue(getter.get());
        var labelView = Text(t -> {
            t.text(label + ": " + getter.get() + " " + unit);
            t.textSize(15);
            t.textColor(color(M_COLOR_ON_SURFACE));
        }).get();
        return Linear(r -> {
            r.size(-1, -2);
            r.vertical();
            r.paddingDp(4, 10, 4, 2);
            r.view(labelView, -1, -2);
            r.view(slider, -1, -2);
            slider.addOnChangeListener((s, value, fromUser) -> {
                int v = (int) value;
                setter.run(v);
                ((android.widget.TextView) labelView).setText(label + ": " + v + " " + unit);
            });
        }).get();
    }

    // 设置行:名称 + 开关
    private View buildSwitch(String label, BoolSupplier getter, BoolCallback setter) {
        var sw = new com.google.android.material.materialswitch.MaterialSwitch(myContext());
        sw.setChecked(getter.get());
        sw.setOnCheckedChangeListener((b, checked) -> setter.run(checked));
        return Linear(r -> {
            r.size(-1, -2);
            r.gravity(Gravity.CENTER_VERTICAL);
            r.paddingDp(4, 10, 4, 10);
            r.add(Text(t -> {
                t.text(label);
                t.textSize(15);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), new android.widget.LinearLayout.LayoutParams(0, -2, 1));
            r.view(sw, -2, -2);
        }).get();
    }

    // 设置行:名称 + 单选 Chip 组
    private View buildChoice(String label, String[] names, int selected, IntCallback setter) {
        var group = new ChipGroup(myContext());
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        for (int i = 0; i < names.length; i++) {
            var chip = new Chip(myContext());
            chip.setText(names[i]);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(true);
            final int index = i;
            chip.setOnCheckedChangeListener((c, checked) -> {
                if (checked) {
                    setter.run(index);
                }
            });
            group.addView(chip);
        }
        ((Chip) group.getChildAt(selected)).setChecked(true); // 回显当前值
        return Linear(r -> {
            r.size(-1, -2);
            r.vertical();
            r.paddingDp(4, 10, 4, 2);
            r.add(Text(t -> {
                t.text(label);
                t.textSize(15);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            r.view(group, -2, -2);
        }).get();
    }

    // 清盘重置
    private void resetBoard() {
        board = new int[grid][grid];
        for (int[] row : board) {
            Arrays.fill(row, TYPE_BLANK);
        }
        snake.clear();
        dirQueue.clear();
        score = 0;
        interval = settingSpeed;
        refreshScore();
        // 初始只带个头(长度 1)，出生点=场地中心，身体靠吃苹果长出来
        int center = grid / 2 + 1;
        snake.add(LayoutEngine.toId(center, center));
        setCell(center, center, TYPE_HEAD | (DIR_R << ANGLE_SHIFT));
        dir = DIR_R;
        for (int i = 0; i < settingFood; i++) {
            placeFood(); // 按设置的常驻数量撒苹果
        }
        if (lattView != null && cellSize > 0) { // 场地未完成首帧测量时不刷(格子尺寸未定)
            lattView.updateAll(); // 全屏重刷，清掉上一局的残留渲染
            lattView.seek(1, 1);
        }
    }

    // 一次前进:消费预输入 → 撞身判定 → 移动(穿墙) → 差异格刷新 → 吃果增长
    private void step() {
        Integer d = dirQueue.pollFirst();
        if (d != null) {
            dir = d;
        }
        long head = snake.peekFirst();
        int hx = LayoutEngine.col(head);
        int hy = LayoutEngine.row(head);
        int nx;
        int ny;
        if (settingWallDeath) {
            nx = hx + DX[dir];
            ny = hy + DY[dir];
            if (nx < 1 || nx > grid || ny < 1 || ny > grid) {
                gameOver(); // 撞墙
                return;
            }
        } else {
            nx = (hx - 1 + DX[dir] + grid) % grid + 1; // 穿墙
            ny = (hy - 1 + DY[dir] + grid) % grid + 1;
        }
        long newHead = LayoutEngine.toId(nx, ny);
        int cell = contentOf(nx, ny);
        if (cell == TYPE_BODY) {
            gameOver(); // 撞到自己
            return;
        }
        boolean grow = cell == TYPE_FOOD;
        long oldTail = 0;
        if (!grow) {
            oldTail = snake.pollLast(); // 不增长:尾先出列
        }
        snake.addFirst(newHead);

        if (!grow) {
            // 旧尾格清空
            setCell(LayoutEngine.col(oldTail), LayoutEngine.row(oldTail), TYPE_BLANK);
            update(LayoutEngine.col(oldTail), LayoutEngine.row(oldTail));
        }
        // 旧头格变身体(长度 1 时旧头就是旧尾，已被清空、不再画身体)
        if (hx != LayoutEngine.col(oldTail) || hy != LayoutEngine.row(oldTail)) {
            setCell(hx, hy, TYPE_BODY);
            update(hx, hy);
        }
        // 新头格
        setCell(nx, ny, TYPE_HEAD | (dir << ANGLE_SHIFT));
        update(nx, ny);
        if (grow) {
            score++;
            refreshScore();
            interval = Math.max(SPEED_FLOOR, interval - settingStep); // 难度:每果常驻提速
            placeFood(); // 补一个苹果，保持场上数量
        }
    }

    // 结束:停表 + 遮罩
    private void gameOver() {
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        hideResumeOverlay(); // 倒计时挂着时结束也要收遮罩
        postText("游戏结束，得分 " + score); // 不遮棋盘，方便观察结局;菜单可重开
    }

    // 保存截图
    private void saveScreenshot() {
        if (lattView == null || lattView.getWidth() == 0 || cellSize <= 0) {
            postText("棋盘还没准备好");
            return;
        }
        var subtitle = "棋盘 " + grid + "×" + grid + " · 得分 " + score;
        // 截图瞬间临时关掉调试面板,画完恢复
        var wasDebug = lattView.isDebugPanelEnabled();
        var bitmap = shotSaver.compose(lattView, "贪吃蛇", subtitle,
            () -> lattView.setDebugPanelEnabled(false),
            () -> lattView.setDebugPanelEnabled(wasDebug));
        shotSaver.save(bitmap, "snake");
    }

    // 随机补一个苹果(避开蛇身与已有苹果)
    private void placeFood() {
        for (int tries = 0; tries < 200; tries++) {
            int x = 1 + rnd.nextInt(grid);
            int y = 1 + rnd.nextInt(grid);
            if (contentOf(x, y) == TYPE_BLANK) {
                setCell(x, y, TYPE_FOOD);
                update(x, y);
                return;
            }
        }
    }

    private void refreshScore() {
        if (scoreText != null) {
            scoreText.setText("得分 " + score);
        }
    }

    // 预输入:与最近一次方向相反或相同则忽略，队列只保留最新两步
    private void enqueueDir(int d) {
        if (!running) {
            return;
        }
        int last = dirQueue.isEmpty() ? dir : dirQueue.peekLast();
        if (d == last || d == (last + 2) % 4) {
            return;
        }
        if (dirQueue.size() >= MAX_QUEUE) {
            dirQueue.pollFirst();
        }
        dirQueue.addLast(d);
    }

    // ===== 棋盘数据访问 =====

    private void setCell(int col, int row, int content) {
        board[row - 1][col - 1] = content;
    }

    private int contentOf(int col, int row) {
        return board[row - 1][col - 1];
    }

    // 通知渲染端刷新某格
    private void update(int col, int row) {
        if (lattView != null && cellSize > 0) {
            lattView.update(col, row);
        }
    }

    // ===== 页面 =====

    // 游戏主页
    private View buildHomePage() {
        return Linear(home -> {
            home.size(-1, -1);
            home.vertical();
            home.gravity(Gravity.CENTER);
            home.add(Text(t -> {
                t.text("贪吃蛇");
                t.textSize(30);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            home.add(Text(t -> {
                t.text("方向键控制移动，吃到苹果加分并提速");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            // 开始按钮:每个按钮一种场地档位
            for (var config : new GameConfig[]{
                new GameConfig("9x").put("grid", 9),
                new GameConfig("13x").put("grid", 13),
                new GameConfig("21x").put("grid", 21),
                new GameConfig("31x").put("grid", 31),
            }) {
                final var preset = config;
                home.add(Button(com.google.android.material.button.MaterialButton.class, btn -> {
                    btn.text("开始 - " + preset.label());
                    btn.onClick(v -> enterGame(preset.getInt("grid", 21)));
                }), -2, -2);
            }
            home.add(Button(com.google.android.material.button.MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btn.text("设置");
                btn.onClick(v -> enterSubscreen(settingsScreen));
            }), -2, -2);
        }).get();
    }

    // 游戏页:棋盘 + 分数 + 方向键，外层叠加结束遮罩
    private View buildGamePage() {
        return Frame(page -> {
            page.size(-1, -1);
            // 内容列:顶栏 + 棋盘(权重撑满) + 方向键
            page.view(Linear(inner -> {
                inner.size(-1, -1);
                inner.vertical();
                // 顶部:分数(返回走 Toolbar/系统返回键)
                inner.add(Linear(bar -> {
                    bar.size(-1, -2);
                    bar.gravity(Gravity.CENTER_VERTICAL);
                    bar.add(Text(t -> {
                        scoreText = t.ref();
                        t.text("得分 0");
                        t.textSize(16);
                        t.marginDp(12);
                        t.textColor(color(M_COLOR_ON_SURFACE));
                    }), -2, -2);
                }), -1, -2);
                // 棋盘(权重撑满剩余)
                var boardHost = Frame(board -> {
                    board.size(-1, -1);
                    buildBoard(board);
                });
                inner.add(boardHost, -1, 0); // add 直接收 Component
                inner.weight(boardHost.ref(), 1); // 在线性布局代码块里给子组件设权重
                // 方向键区(下边距让按钮离屏幕底远一点)
                inner.add(Frame(keys -> {
                    keys.size(-1, -2);
                    keys.marginBottomDp(50);
                    buildKeys(keys);
                }), -1, -2);
            }).get(), -1, -1);
            // 恢复倒计时遮罩(覆盖全页)
            resumeOverlay = buildCountdownOverlay(page);
            resumeOverlay.setVisibility(View.GONE);
        }).get();
    }

    // 场地:先铺满权重区,post 拿真实可视空间定格子、录素材、收缩尺寸(居中生效)
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        host.view(LattView.class, latt -> {
            latt.margin(dp2px(8));
            lattView = latt.ref();
            lattView.setBackground(new BoardBorderDrawable(myContext())); // 边框即棋盘边界，无背景色
            lattView.setAdapter(new Adapter());
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattView.setHorizontalScrollEnabled(false);
            lattView.setVerticalScrollEnabled(false);
            remeasureBoard();
        });
    }

    // 档位变化/重进场地:重走测量流程(铺满 → post 定格 → 收缩)
    private void remeasureBoard() {
        if (lattView == null) {
            return;
        }
        var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
        params.width = -1;
        params.height = -1;
        params.gravity = Gravity.CENTER;
        lattView.setLayoutParams(params);
        lattView.post(() -> {
            // 可用空间先扣掉四边描边带,不然棋盘比可视区宽、框线被格子压住
            int cell = Math.min((lattView.getWidth() - boardPad * 2) / grid,
                    (lattView.getHeight() - boardPad * 2) / grid);
            if (cell <= 0) {
                return;
            }
            cellSize = cell;
            initPictures(); // 素材按格子尺寸录制
            lattView.setDefaultWidth(cellSize); // 默认尺寸即格子尺寸(测量模式 NONE)
            lattView.setDefaultHeight(cellSize);
            lattView.setPadding(boardPad, boardPad, boardPad, boardPad); // 格子区与描边带隔开
            params.width = (cellSize * grid) + boardPad * 2;
            params.height = (cellSize * grid) + boardPad * 2;
            lattView.setLayoutParams(params);
            lattView.seek(1, 1); // 视窗一次性覆盖整个场景
        });
    }

    // 四个方向按钮:十字布局(尺寸=按钮×3+间隔×2，Gravity 贴边天然留出中心空隙)
    private void buildKeys(RefFrame<FrameLayout, ?> host) {
        var bar = new FrameLayout(myContext());
        int btn = dp2px(62);
        int gap = dp2px(11);
        bar.setBackground(new BoardBorderDrawable(myContext())); // 按钮区边框，与棋盘同款
        addDirButton(bar, arrowBitmap, 0, Gravity.TOP | Gravity.CENTER_HORIZONTAL, gap, btn); // 上
        addDirButton(bar, arrowBitmap, 180, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, gap, btn); // 下
        addDirButton(bar, arrowBitmap, 270, Gravity.START | Gravity.CENTER_VERTICAL, gap, btn); // 左
        addDirButton(bar, arrowBitmap, 90, Gravity.END | Gravity.CENTER_VERTICAL, gap, btn); // 右
        // 按住:手在哪个按钮区域方向就是哪里，按住拖动也能改向;划动:滑向哪改向哪
        bar.setOnTouchListener((v, event) -> {
            if (!running) {
                return false;
            }
            if (settingTouch == TOUCH_SWIPE) {
                swipeDir(event);
            } else {
                float dx = event.getX() - v.getWidth() / 2f;
                float dy = event.getY() - v.getHeight() / 2f;
                if (Math.abs(dx) > Math.abs(dy)) {
                    enqueueDir(dx > 0 ? DIR_R : DIR_L);
                } else {
                    enqueueDir(dy > 0 ? DIR_D : DIR_U);
                }
            }
            return true;
        });
        host.view(bar, btn * 3 + gap * 2, btn * 3 + gap * 2);
        var lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        lp.gravity = Gravity.CENTER;
        applyTouchMode(); // 初始按钮显隐
    }

    // 操控模式应用到方向键区:按住显示按钮，划动隐藏(区域与边框保留)
    private void applyTouchMode() {
        boolean show = settingTouch == TOUCH_HOLD;
        for (ImageView b : dirButtons) {
            b.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    // 方向按钮:图片框 + 旋转出方向，Gravity 贴边(触摸由整个按钮区接管，按钮本身不消费)
    private void addDirButton(FrameLayout bar, Bitmap arrow, int rotation, int gravity, int margin, int size) {
        var view = new ImageView(myContext());
        view.setImageBitmap(arrow);
        view.setRotation(rotation);
        var lp = new FrameLayout.LayoutParams(size, size);
        lp.gravity = gravity;
        if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL) {
            lp.topMargin = margin;
            lp.bottomMargin = margin;
        } else {
            lp.leftMargin = margin;
            lp.rightMargin = margin;
        }
        view.setLayoutParams(lp);
        bar.addView(view);
        dirButtons.add(view);
    }

    // 划动改向:越过触摸阈值判定方向，起点复位后同一次触摸可连续划
    private void swipeDir(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            swipeX = event.getX();
            swipeY = event.getY();
            return;
        }
        if (event.getAction() != MotionEvent.ACTION_MOVE) {
            return;
        }
        float dx = event.getX() - swipeX;
        float dy = event.getY() - swipeY;
        int slop = ViewConfiguration.get(myContext()).getScaledTouchSlop();
        if (Math.abs(dx) < slop && Math.abs(dy) < slop) {
            return;
        }
        if (Math.abs(dx) > Math.abs(dy)) {
            enqueueDir(dx > 0 ? DIR_R : DIR_L);
        } else {
            enqueueDir(dy > 0 ? DIR_D : DIR_U);
        }
        swipeX = event.getX();
        swipeY = event.getY();
    }



    // 倒计时(开局/回台):遮罩显示 3、2、1，走完恢复走格
    private void beginResume() {
        if (!running) {
            return;
        }
        resumeCount = 3;
        resumeText.setText(String.valueOf(resumeCount));
        resumeOverlay.setVisibility(View.VISIBLE);
        timer.postDelayed(countdown, 1000);
    }

    private void hideResumeOverlay() {
        timer.removeCallbacks(countdown);
        if (resumeOverlay != null) resumeOverlay.setVisibility(View.GONE);
    }

    // 恢复倒计时遮罩:半透明底 + 大字秒数
    private View buildCountdownOverlay(RefFrame<FrameLayout, ?> host) {
        var mask = Linear(m -> {
            m.size(-1, -1);
            m.gravity(Gravity.CENTER);
            m.background(new android.graphics.drawable.ColorDrawable(0xB3000000));
            m.add(Text(t -> {
                resumeText = t.ref();
                t.text("3");
                t.textSize(56);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
        }).get();
        host.view(mask, -1, -1);
        return mask;
    }

    // ===== 素材 =====

    // 素材预录制:每种素材一张基准图，蛇头的角度是 holder 内部状态
    private void initPictures() {
        pictures[TYPE_HEAD] = record(canvas -> drawHead(canvas));
        pictures[TYPE_BODY] = record(canvas -> drawBody(canvas));
        pictures[TYPE_FOOD] = record(canvas -> drawFood(canvas));
    }

    // 录制一张格子图片
    private Picture record(CellContent content) {
        var picture = new Picture();
        var canvas = picture.beginRecording(cellSize, cellSize);
        content.draw(canvas);
        picture.endRecording();
        return picture;
    }

    // 绘制回调
    private interface CellContent {
        void draw(Canvas canvas);
    }

    // 像素方块填充(不抗锯齿，满格无缝)
    private Paint fillPaint(int color) {
        var paint = new Paint();
        paint.setAntiAlias(false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        return paint;
    }

    // 蛇身:满格方块
    private void drawBody(Canvas canvas) {
        canvas.drawRect(0, 0, cellSize, cellSize, fillPaint(BODY_COLOR));
    }

    // 蛇头(基准朝右):亮绿方块 + 两只眼(垂直分开、靠前)
    private void drawHead(Canvas canvas) {
        canvas.drawRect(0, 0, cellSize, cellSize, fillPaint(HEAD_COLOR));
        var eye = cellSize * 0.2f;
        var cx = cellSize * 0.68f; // 靠前
        var paint = fillPaint(EYE_COLOR);
        canvas.drawRect(cx - eye / 2, cellSize * 0.28f - eye / 2,
            cx + eye / 2, cellSize * 0.28f + eye / 2, paint);
        canvas.drawRect(cx - eye / 2, cellSize * 0.72f - eye / 2,
            cx + eye / 2, cellSize * 0.72f + eye / 2, paint);
    }

    // 苹果:整格红方块 + 左上角白色方块高光
    private void drawFood(Canvas canvas) {
        canvas.drawRect(0, 0, cellSize, cellSize, fillPaint(FOOD_COLOR));
        var shine = cellSize * 0.18f;
        var paint = fillPaint(FOOD_SHINE);
        canvas.drawRect(shine * 0.7f, shine * 0.7f, shine * 2.2f, shine * 2.2f, paint);
    }

    // 预录制方向按钮:半透明圆底 + 白色三角箭头(朝上基准)
    private Bitmap makeArrowBitmap() {
        var size = dp2px(48);
        var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(bitmap);
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int glyph = color(M_COLOR_ON_SURFACE); // 主题前景色:亮色模式深、暗色模式浅,都衬得出
        // 正圆底:同色低透明度
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((glyph & 0x00FFFFFF) | 0x22000000);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        // 箭头(实心三角，朝上)
        paint.setColor(glyph);
        var cx = size / 2f;
        var tip = size * 0.28f;
        var base = size * 0.62f;
        var halfW = size * 0.2f;
        var path = new android.graphics.Path();
        path.moveTo(cx, tip);
        path.lineTo(cx + halfW, base);
        path.lineTo(cx - halfW, base);
        path.close();
        canvas.drawPath(path, paint);
        return bitmap;
    }

    // ===== 适配器与单元格 =====

    // 适配器(类型=素材种类，框架按类型分实例池)
    private class Adapter extends LattView.Adapter {

        @Override
        public int getHolderType(int col, int row) {
            return contentOf(col, row) & 3; // 类型=素材种类
        }

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            switch (type) {
                case TYPE_HEAD: return new HeadHolder();
                case TYPE_BODY: return new BodyHolder();
                case TYPE_FOOD: return new FoodHolder();
                default: return null; // 空格不建实例(稀疏)
            }
        }

        @Override
        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
            ((CellHolder) holder).bind(col, row);
        }

        @Override
        public int getLeftBound() {
            return 1;
        }

        @Override
        public int getTopBound() {
            return 1;
        }

        @Override
        public int getRightBound() {
            return grid;
        }

        @Override
        public int getBottomBound() {
            return grid;
        }

    }

    // 单元格基类:类型由实例决定，蛇头的角度是内部状态
    private abstract class CellHolder extends LattView.LattHolder {

        protected int angle; // 内部状态:0右 1下 2左 3上(仅蛇头使用)

        void bind(int col, int row) {
            angle = (contentOf(col, row) >> ANGLE_SHIFT) & ANGLE_MASK;
        }

        @Override
        public void onDraw(Canvas canvas) {
            drawPiece(canvas);
        }

        // 按内部角度旋转摆放基准素材
        protected final void drawRotated(Canvas canvas, Picture picture) {
            var saved = canvas.save();
            var c = cellSize / 2f;
            canvas.rotate(angle * 90f, c, c);
            canvas.drawPicture(picture);
            canvas.restoreToCount(saved);
        }

        protected abstract void drawPiece(Canvas canvas);
    }

    // 蛇头
    private class HeadHolder extends CellHolder {
        @Override
        protected void drawPiece(Canvas canvas) {
            var picture = pictures[TYPE_HEAD];
            if (picture != null) {
                drawRotated(canvas, picture);
            }
        }
    }

    // 蛇身
    private class BodyHolder extends CellHolder {
        @Override
        protected void drawPiece(Canvas canvas) {
            var picture = pictures[TYPE_BODY];
            if (picture != null) {
                canvas.drawPicture(picture);
            }
        }
    }

    // 苹果
    private class FoodHolder extends CellHolder {
        @Override
        protected void drawPiece(Canvas canvas) {
            var picture = pictures[TYPE_FOOD];
            if (picture != null) {
                canvas.drawPicture(picture);
            }
        }
    }

}
