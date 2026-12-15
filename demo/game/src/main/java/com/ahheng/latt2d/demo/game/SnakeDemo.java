package com.ahheng.latt2d.demo.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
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
    private static final int BODY_TRIANGLE = 0x99FFFFFF; // 身体指向三角(浅色,指上一节)
    private static final int FOOD_COLOR = 0xFFFFC107; // 苹果(金色,绿方块堆里一眼可辨)
    private static final int FOOD_SHINE = 0xB3FFFFFF; // 苹果高光
    private static final int FOOD_STEM = 0xFF795548; // 苹果果柄
    private static final int FOOD_LEAF = 0xFF66BB6A; // 苹果叶片

    private View homePage; // 主页(页面本体)
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final ShotSaver shotSaver = new ShotSaver(this); // 截图

    // AI 托管
    private final BaseMenuItem aiMenuItem = new BaseMenuItem("AI 托管", true, null);
    private boolean aiOn;
    private FrameLayout keysBar; // 操控区(托管时置灰禁用)
    private boolean pageVisible; // 页面是否可见(onResume 与 onPause 维护)
    private boolean keepScreenOn; // 当前窗口常亮标志状态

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
            hideBubble();
            syncKeepScreenOn(); // 退出即熄常亮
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

    private int grid = 20; // 游戏区边长(格,由开始的档位决定)
    private int[][] board; // [row-1][col-1] 类型+蛇头角度(resetBoard 按边长分配)
    private int[] freePool; // 空位池:前 freeCount 个是没被蛇/果占的格子 id
    private int[] poolPos; // 格子 id -> 池内下标(-1 = 不在池中)
    private int freeCount; // 池内有效格数
    private android.widget.TextView bubbleText; // AI 气泡(棋盘顶部悬浮一句心声)
    private int lastMood = Integer.MIN_VALUE; // 上次的决策种类(变了才冒泡,免得每步刷屏)
    private int eatStreak; // 连吃数(5 秒内连着吃算连击)
    private long lastEatAt; // 上次吃果时刻
    private long lastBubbleAt; // 上次冒泡时刻(心情气泡的最小间隔基准)
    private static final int BUBBLE_MIN_INTERVAL = 8000; // 心情气泡最小间隔(毫秒),跟棋盘/速度脱钩
    private static final float BUBBLE_PROBABILITY = 0.5f; // 心情气泡概率(过了间隔还要掷中才冒)
    private final Choreographer choreographer = Choreographer.getInstance(); // 气泡平滑跟随的帧源
    private float bubbleX; // 气泡当前左上角(棋盘容器坐标)
    private float bubbleY;
    private long bubbleLastFrame; // 上一帧时刻(算恒速步长;0 = 刚起帧)
    private boolean bubbleFrameScheduled; // 帧回调是否已排
    private final Runnable bubbleHide = () -> {
        if (bubbleText != null) {
            bubbleText.setVisibility(View.GONE);
        }
    };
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
                timer.postDelayed(tick, tickInterval());
                return;
            }
            resumeCount--;
            resumeText.setText(String.valueOf(resumeCount));
            timer.postDelayed(this, 1000);
        }
    };

    private final Picture[] pictures = new Picture[4]; // 每种素材一张

    // 实际前进间隔:AI 托管时翻倍速(间隔减半),吃果提速照常叠加
    private int tickInterval() {
        return aiOn ? Math.max(SPEED_FLOOR, interval / 2) : interval;
    }

    // 自动前进
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            step();
            timer.postDelayed(this, tickInterval());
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
        addMenuItem(aiMenuItem);
        aiMenuItem.setAction(() -> setAi(aiMenuItem.isChecked()));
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
        pageVisible = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        syncKeepScreenOn(); // 离开页面立刻关掉常亮
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        pageVisible = true;
        // 进行中的对局回到前台:3 秒倒计时再继续
        if (running) {
            beginResume();
        }
        syncKeepScreenOn();
    }

    @Override
    protected void onDestroy() {
        // 页面销毁一定解除常亮,避免把标志留在被复用的窗口上
        pageVisible = false;
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        hideBubble();
        syncKeepScreenOn();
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
        syncKeepScreenOn(); // 托管开局即亮屏
        lastMood = Integer.MIN_VALUE; // 心情重置,开局第一条决策会冒泡
        eatStreak = 0;
        lastEatAt = 0;
        lastBubbleAt = 0;
        hideBubble();
    }

    // 收气泡(自动到期/开局重置/退出用):顺手停帧
    private void hideBubble() {
        timer.removeCallbacks(bubbleHide);
        choreographer.removeFrameCallback(bubbleFrame);
        bubbleFrameScheduled = false;
        bubbleLastFrame = 0;
        if (bubbleText != null) {
            bubbleText.setVisibility(View.GONE);
        }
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
        poolInit();
        snake.clear();
        dirQueue.clear();
        score = 0;
        interval = settingSpeed;
        refreshScore();
        // 初始只带个头(长度 1)，出生点=场地中心，身体靠吃苹果长出来
        int center = grid / 2 + 1;
        snake.add(LayoutEngine.toId(center, center));
        setCell(center, center, TYPE_HEAD | (DIR_R << ANGLE_SHIFT));
        poolRemove(center, center); // 蛇头出生格出池
        dir = DIR_R;
        for (int i = 0; i < settingFood; i++) {
            placeFood(); // 按设置的常驻数量撒苹果
        }
        if (lattView != null && cellSize > 0) { // 场地未完成首帧测量时不刷(格子尺寸未定)
            lattView.updateAll(); // 全屏重刷，清掉上一局的残留渲染
            lattView.seek(1, 1);
        }
    }

    // 一次前进:托管则先算一步 → 消费预输入 → 尾巴先让位(数据层结算) → 判头进 → 更新受影响的格
    private void step() {
        if (aiOn) {
            aiThink();
        }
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
        boolean grow = contentOf(nx, ny) == TYPE_FOOD;
        // 数据层一次结算完:不吃果先弹尾,头变身体,再前方加头;全落定后统一刷受影响的格
        long oldTail = 0;
        if (!grow) {
            oldTail = snake.pollLast();
            setCell(LayoutEngine.col(oldTail), LayoutEngine.row(oldTail), TYPE_BLANK);
            poolAdd(LayoutEngine.col(oldTail), LayoutEngine.row(oldTail)); // 尾格让位,入池
        }
        if ((contentOf(nx, ny) & ANGLE_MASK) == TYPE_BODY) {
            gameOver(); // 撞到自己(尾格已让出,不算);角度位掩掉,身体格带朝向
            return;
        }
        snake.addFirst(newHead);
        poolRemove(nx, ny); // 头进格出池(刚吃的苹果格本就不在池中,空转)
        boolean headIsTail = !grow && hx == LayoutEngine.col(oldTail) && hy == LayoutEngine.row(oldTail); // 只有头时旧头就是旧尾,已清空、不能再变身体
        if (!headIsTail) {
            setCell(hx, hy, TYPE_BODY | (dir << ANGLE_SHIFT)); // 头变身体;角度位记"指向上一节"= 头进的方向
        }
        setCell(nx, ny, TYPE_HEAD | (dir << ANGLE_SHIFT)); // 前方加头(吃果时就是苹果的位置)
        // 更新受影响的区域
        if (!grow) {
            update(LayoutEngine.col(oldTail), LayoutEngine.row(oldTail));
        }
        if (!headIsTail) {
            update(hx, hy);
        }
        update(nx, ny);
        if (grow) {
            score++;
            refreshScore();
            interval = Math.max(SPEED_FLOOR, interval - settingStep); // 难度:每果常驻提速
            if (aiOn) {
                bubbleEat(); // 吃果冒泡(连吃上头)
            }
            if (snake.size() >= grid * grid) {
                winGame(); // 占满全盘:没有空格刷果,游戏收官
                return;
            }
            placeFood(); // 补一个苹果，保持场上数量
        }
    }

    // 结束:撞墙撞身,停表留盘;菜单可重开
    private void gameOver() {
        endGame("游戏结束，得分 " + score);
    }

    // 满盘通关:格子全占满,无空格刷果,棋盘就是终点(AI 托管磨到这里的收官)
    private void winGame() {
        showBubble("完！全！胜！利！");
        endGame("满盘通关！得分 " + score);
    }

    private void endGame(String message) {
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(countdown);
        hideResumeOverlay(); // 倒计时挂着时结束也要收遮罩
        syncKeepScreenOn(); // 结束即熄常亮
        postText(message); // 不遮棋盘，方便观察结局;菜单可重开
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

    // 刷一个苹果:池里随机取一格,严格 O(1) 零失败
    private void placeFood() {
        if (freeCount == 0) {
            return; // 没空位(满盘先通关,到不了这里;多苹果极限挤压时静默等蛇身腾格)
        }
        int id = freePool[rnd.nextInt(freeCount)];
        int col = id / grid + 1;
        int row = id % grid + 1;
        poolRemove(col, row);
        setCell(col, row, TYPE_FOOD);
        update(col, row);
    }

    // ===== 空位池 =====

    // 格子 id 压缩:(列,行) 1 基 → 0 基一维;解压反向即可
    private int poolIdx(int col, int row) {
        return (col - 1) * grid + (row - 1);
    }

    // 池初始化:全部格子都在池中
    private void poolInit() {
        int cells = grid * grid;
        freePool = new int[cells];
        poolPos = new int[cells];
        freeCount = cells;
        for (int id = 0; id < cells; id++) {
            freePool[id] = id;
            poolPos[id] = id;
        }
    }

    // 出池:末尾元素填洞,O(1);不在池里(pos -1)就跳过——刚被吃的苹果格,头上身即可,池不动
    private void poolRemove(int col, int row) {
        int id = poolIdx(col, row);
        int i = poolPos[id];
        if (i < 0) {
            return;
        }
        int lastIndex = --freeCount;
        if (i != lastIndex) {
            int lastId = freePool[lastIndex];
            freePool[i] = lastId;
            poolPos[lastId] = i;
        }
        poolPos[id] = -1;
    }

    // 入池:追加到有效区末尾,O(1);已在池里就跳过(头进尾格时,尾格刚入池又马上被头占,靠这挡重复)
    private void poolAdd(int col, int row) {
        int id = poolIdx(col, row);
        if (poolPos[id] >= 0) {
            return;
        }
        poolPos[id] = freeCount;
        freePool[freeCount++] = id;
    }

    private void refreshScore() {
        if (scoreText != null) {
            scoreText.setText("得分 " + score);
        }
    }

    // 预输入:与最近一次方向相同则忽略;有身体时禁掉头,只有头时四向皆可
    private void enqueueDir(int d) {
        if (!running) {
            return;
        }
        int last = dirQueue.isEmpty() ? dir : dirQueue.peekLast();
        if (d == last) {
            return;
        }
        if (d == (last + 2) % 4 && snake.size() > 1) {
            return;
        }
        if (dirQueue.size() >= MAX_QUEUE) {
            dirQueue.pollFirst();
        }
        dirQueue.addLast(d);
    }

    // ===== AI 托管 =====

    // AI 托管开关:接管方向决策并置灰操控区,关了立即收手
    private void setAi(boolean on) {
        aiOn = on;
        dirQueue.clear(); // 玩家的预输入作废,别串进 AI 的局
        setKeysEnabled(!on);
        syncKeepScreenOn();
    }

    // 操控区置灰/恢复(AI 托管切换时调)
    private void setKeysEnabled(boolean enabled) {
        if (keysBar != null) {
            keysBar.setEnabled(enabled);
            keysBar.setAlpha(enabled ? 1f : 0.35f);
        }
        for (var b : dirButtons) {
            b.setEnabled(enabled);
        }
    }

    // ===== AI 气泡 =====

    // 气泡控件:圆角黑底白字,位置全程用 translation 跟着蛇头走
    private void buildBubble(RefFrame<FrameLayout, ?> host) {
        var bubble = Text(t -> {
            t.text("");
            t.textSize(13);
            t.textColor(0xFFFFFFFF);
        }).get();
        var bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0x99323232); // 半透明底:压得住字又不挡住下面的关键格子
        bg.setCornerRadius(dp2px(14));
        bubble.setBackground(bg);
        bubble.setPadding(dp2px(10), dp2px(5), dp2px(10), dp2px(5));
        host.view(bubble, -2, -2); // 位置全靠 translation,布局参数给个自量
        bubble.setVisibility(View.GONE);
        bubbleText = bubble;
    }

    // 冒泡:显示一句心声,单条最多 3 秒,新消息顶掉旧消息并刷新计时;首显直接落位,后续恒速滑行跟随
    private void showBubble(String text) {
        if (bubbleText == null) {
            return;
        }
        bubbleText.setText(text);
        int[] target = bubbleTarget();
        if (target == null) {
            return; // 场地没就绪,没地方贴
        }
        if (bubbleText.getVisibility() != View.VISIBLE) {
            bubbleX = target[0]; // 从收起状态冒出来:直接落位,不从老远飞过来
            bubbleY = target[1];
            bubbleText.setTranslationX(bubbleX);
            bubbleText.setTranslationY(bubbleY);
            bubbleLastFrame = 0;
        }
        bubbleText.setVisibility(View.VISIBLE);
        if (!bubbleFrameScheduled) {
            bubbleFrameScheduled = true;
            choreographer.postFrameCallback(bubbleFrame);
        }
        lastBubbleAt = System.currentTimeMillis(); // 任何气泡都压一压心情气泡的节奏
        timer.removeCallbacks(bubbleHide);
        timer.postDelayed(bubbleHide, 3000);
    }

    // 气泡目标位:蛇头格中心往上挪挪,按气泡宽度收进棋盘;场地没就绪时返回 null(调用方跳过)
    private int[] bubbleTarget() {
        if (lattView == null || cellSize <= 0 || snake.isEmpty()) {
            return null;
        }
        long head = snake.peekFirst();
        int centerX = lattView.getLeft() + boardPad + (LayoutEngine.col(head) - 1) * cellSize + cellSize / 2;
        int centerY = lattView.getTop() + boardPad + (LayoutEngine.row(head) - 1) * cellSize + cellSize / 2;
        bubbleText.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = bubbleText.getMeasuredWidth();
        int h = bubbleText.getMeasuredHeight();
        var host = (android.view.ViewGroup) bubbleText.getParent();
        int x = centerX - w / 2;
        if (x < dp2px(4)) {
            x = dp2px(4);
        }
        if (x + w > host.getWidth() - dp2px(4)) {
            x = host.getWidth() - w - dp2px(4);
        }
        int y = centerY - cellSize / 2 - h - dp2px(6); // 悬在蛇头正上方
        if (y < dp2px(4)) {
            y = centerY + cellSize / 2 + dp2px(6); // 顶着上边了,改到下面
        }
        return new int[]{x, y};
    }

    // 恒速滑向蛇头目标点:瞬移太快看不清,比例跟随又拖泥带水,固定速度刚刚好
    private void stepBubble(float dtMs) {
        int[] target = bubbleTarget();
        if (target == null) {
            return;
        }
        float step = dp2px(600) / 1000f * Math.min(dtMs, 64f);
        float dx = target[0] - bubbleX;
        float dy = target[1] - bubbleY;
        float dist = (float) Math.hypot(dx, dy);
        if (dist <= step) {
            bubbleX = target[0];
            bubbleY = target[1];
        } else {
            bubbleX += dx / dist * step;
            bubbleY += dy / dist * step;
        }
        bubbleText.setTranslationX(bubbleX);
        bubbleText.setTranslationY(bubbleY);
    }

    // 帧回调:气泡显示期间逐帧滑向蛇头;收泡即停帧
    private final Choreographer.FrameCallback bubbleFrame = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            bubbleFrameScheduled = false;
            if (bubbleText == null || bubbleText.getVisibility() != View.VISIBLE) {
                bubbleLastFrame = 0;
                return;
            }
            if (bubbleLastFrame > 0) {
                stepBubble((frameTimeNanos - bubbleLastFrame) / 1000000f);
            }
            bubbleLastFrame = frameTimeNanos;
            bubbleFrameScheduled = true;
            choreographer.postFrameCallback(this);
        }
    };

    // 连吃文案:越吃越上头,一口对一句(数组给的就是按口数排的)
    private static final String[] STREAK_PHRASES = {
        "第一口，蛇尾一抖",
        "再一口，身子变长",
        "越吃越香停不下",
        "蛇头爽得直晃",
        "一口接一口上头",
        "拐弯都带着风",
        "好吃到想加速冲",
        "幸福到盘成圈",
    };

    // 吃果冒泡:第一口就无视冷却直接弹,连着吃按口数对号入座文案
    private void bubbleEat() {
        long now = System.currentTimeMillis();
        eatStreak = now - lastEatAt < 5000 ? eatStreak + 1 : 1;
        lastEatAt = now;
        showBubble(STREAK_PHRASES[Math.min(eatStreak - 1, STREAK_PHRASES.length - 1)]);
    }

    // 心情冒泡:变了 + 距上次冒泡过了最小间隔 + 掷硬币通过,三者齐才冒——频率恒定,不跟棋盘/速度走
    private void bubbleMood(int mood) {
        long now = System.currentTimeMillis();
        if (mood == lastMood || now - lastBubbleAt < BUBBLE_MIN_INTERVAL
            || rnd.nextFloat() >= BUBBLE_PROBABILITY) {
            return; // 没变/太密/没掷中:憋回去(心情不记,等下次变化再说)
        }
        lastMood = mood;
        switch (mood) {
            case SnakeAi.MOOD_CHASE -> showBubble("直接梭哈！冲鸭！");
            case SnakeAi.MOOD_FAR -> showBubble("不敢吃，怕鼠掉，先绕一下。");
            case SnakeAi.MOOD_PATROL -> showBubble("要忍住……不能鼠。");
            case SnakeAi.MOOD_LAST -> showBubble("见上文");
            case SnakeAi.MOOD_SQUEEZE -> showBubble("差点没路了。");
            case SnakeAi.MOOD_STUCK -> showBubble("完了，我要鼠了……");
        }
    }

    // AI 决策:盘面快照进 AI,把选好的方向塞进预输入队列(直行会被 enqueueDir 拦下,正好不动)
    private void aiThink() {
        var boxed = snake.toArray(new Long[0]);
        var body = new long[boxed.length];
        for (int i = 0; i < body.length; i++) {
            body[i] = boxed[i];
        }
        var foods = new long[settingFood];
        int n = 0;
        for (int r = 1; r <= grid; r++) {
            for (int c = 1; c <= grid; c++) {
                if (contentOf(c, r) == TYPE_FOOD) {
                    foods[n++] = LayoutEngine.toId(c, r);
                }
            }
        }
        var decision = SnakeAi.choose(grid, settingWallDeath, dir, body, Arrays.copyOf(foods, n));
        if (decision.dir >= 0) {
            enqueueDir(decision.dir);
        }
        bubbleMood(decision.mood);
    }

    // 同步屏幕常亮:只有"AI 托管且对局进行中"才亮
    private void syncKeepScreenOn() {
        var activity = getActivity();
        if (activity == null) {
            return;
        }
        var wanted = pageVisible && aiOn && running;
        if (wanted == keepScreenOn) {
            return; // 没变化,不动窗口标志
        }
        if (wanted) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        keepScreenOn = wanted;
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
            // 开始按钮:每个按钮一种场地档位(边长取偶,全格哈密顿环才存在,AI 托管要靠它收官)
            for (var config : new GameConfig[]{
                new GameConfig("8x").put("grid", 8),
                new GameConfig("12x").put("grid", 12),
                new GameConfig("20x").put("grid", 20),
                new GameConfig("30x").put("grid", 30),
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
                    buildBubble(board);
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
        keysBar = bar;
        keysBar.setEnabled(!aiOn); // 托管中途进对局,操控区出生就是灰的
        keysBar.setAlpha(aiOn ? 0.35f : 1f);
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

    // 带边距的块:格内按百分比缩边距,圆角一点;全程抗锯齿
    private Paint blockPaint(int color) {
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        return paint;
    }

    // 蛇身:圆角方块 + 中心浅色小三角(基准朝右,指向上一节身体);边距圆角按格子百分比算
    private void drawBody(Canvas canvas) {
        float inset = cellSize * 0.07f;
        float radius = cellSize * 0.12f;
        canvas.drawRoundRect(inset, inset, cellSize - inset, cellSize - inset, radius, radius, blockPaint(BODY_COLOR));
        var paint = blockPaint(BODY_TRIANGLE);
        float c = cellSize / 2f;
        float s = cellSize * 0.16f;
        var path = new Path();
        path.moveTo(c + s, c);
        path.lineTo(c - s * 0.6f, c - s * 0.8f);
        path.lineTo(c - s * 0.6f, c + s * 0.8f);
        path.close();
        canvas.drawPath(path, paint);
    }

    // 蛇头(基准朝右):圆角方块 + 两只眼(垂直分开、靠前)
    private void drawHead(Canvas canvas) {
        float inset = cellSize * 0.07f;
        float radius = cellSize * 0.12f;
        canvas.drawRoundRect(inset, inset, cellSize - inset, cellSize - inset, radius, radius, blockPaint(HEAD_COLOR));
        float box = cellSize - inset * 2;
        var eye = box * 0.2f;
        float cx = inset + box * 0.68f; // 靠前
        var paint = blockPaint(EYE_COLOR);
        canvas.drawRoundRect(cx - eye / 2, inset + box * 0.28f - eye / 2,
            cx + eye / 2, inset + box * 0.28f + eye / 2, eye / 3, eye / 3, paint);
        canvas.drawRoundRect(cx - eye / 2, inset + box * 0.72f - eye / 2,
            cx + eye / 2, inset + box * 0.72f + eye / 2, eye / 3, eye / 3, paint);
    }

    // 苹果:圆果 + 左上高光 + 顶上果柄叶片;圆形在一堆圆角方块里一眼可辨
    private void drawFood(Canvas canvas) {
        float c = cellSize / 2f;
        float r = cellSize * 0.33f;
        canvas.drawCircle(c, c, r, blockPaint(FOOD_COLOR));
        canvas.drawCircle(c - r * 0.38f, c - r * 0.38f, r * 0.24f, blockPaint(FOOD_SHINE));
        canvas.drawRoundRect(c - r * 0.14f, c - r * 1.38f, c + r * 0.14f, c - r * 0.8f,
            r * 0.14f, r * 0.14f, blockPaint(FOOD_STEM));
        canvas.drawCircle(c + r * 0.55f, c - r * 1.2f, r * 0.3f, blockPaint(FOOD_LEAF));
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

    // 蛇身:角度位存"指向上一节"的方向,随角度转素材
    private class BodyHolder extends CellHolder {
        @Override
        protected void drawPiece(Canvas canvas) {
            var picture = pictures[TYPE_BODY];
            if (picture != null) {
                drawRotated(canvas, picture);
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
