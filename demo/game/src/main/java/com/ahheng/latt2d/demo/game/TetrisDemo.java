package com.ahheng.latt2d.demo.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.hdsl.component.layout.RefLinear;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.util.android.ShotSaver;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.canvas.LattView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

// 俄罗斯方块 Demo:落定区用行表存行(ArrayList 行引用 + 复用行对象),表倒着用——下标 0 是场地底行、末尾是顶行,
// 消行摘下清零后追加到末尾当新顶行(零位移);下落件独立于落定区,部件落下/平移/旋转只更新新旧格子;整行消失时全屏刷新
public class TetrisDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int COLS = 10; // 场地宽(格)
    private static final int ROWS = 20; // 场地高(格)
    private static final int SPAWN_X = 4; // 出料口列(件锚点,1 起算)
    private static final int BASE_INTERVAL = 500; // 初始下落间隔(毫秒)
    private static final int MIN_INTERVAL = 100; // 间隔下限
    private static final int LINES_PER_LEVEL = 10; // 每级行数
    private static final int WEIGHT_DEFAULT = 5; // 部件生成权重默认值
    private static final int WEIGHT_MAX = 10; // 部件生成权重上限
    private static final String[] TYPE_NAMES = {"I", "O", "T", "S", "Z", "J", "L"}; // 部件名

    // 部件配色(I O T S Z J L)
    private static final int[] PIECE_COLORS = {
        0xFF00BCD4, 0xFFFDD835, 0xFFAB47BC,
        0xFF66BB6A, 0xFFEF5350, 0xFF5C6BC0, 0xFFFF7043,
    };

    // 部件形状:[类型][旋转态][4 个格子{dx,dy}],锚点是包围盒左上角
    // 静态预计算:基础形状在自身包围盒里顺时针转四圈,每圈归一化到左上角
    private static final int[][][][] SHAPES = new int[7][4][][];

    static {
        int[][] base = {
            {0, 0, 1, 0, 2, 0, 3, 0}, // I
            {0, 0, 1, 0, 0, 1, 1, 1}, // O
            {1, 0, 0, 1, 1, 1, 2, 1}, // T
            {1, 0, 2, 0, 0, 1, 1, 1}, // S
            {0, 0, 1, 0, 1, 1, 2, 1}, // Z
            {0, 0, 0, 1, 1, 1, 2, 1}, // J
            {2, 0, 0, 1, 1, 1, 2, 1}, // L
        };
        for (int t = 0; t < 7; t++) {
            var cells = new int[4][2];
            for (int i = 0; i < 4; i++) {
                cells[i][0] = base[t][i * 2];
                cells[i][1] = base[t][i * 2 + 1];
            }
            for (int r = 0; r < 4; r++) {
                SHAPES[t][r] = cells;
                cells = rotateCells(cells);
            }
        }
    }

    // 顺时针转一圈:(x,y) -> (maxY - y, x),再平移回左上角
    private static int[][] rotateCells(int[][] cells) {
        int maxY = 0;
        for (var c : cells) {
            maxY = Math.max(maxY, c[1]);
        }
        var out = new int[4][2];
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            out[i][0] = maxY - cells[i][1];
            out[i][1] = cells[i][0];
            minX = Math.min(minX, out[i][0]);
            minY = Math.min(minY, out[i][1]);
        }
        for (var c : out) {
            c[0] -= minX;
            c[1] -= minY;
        }
        return out;
    }

    // 对局状态
    // 落定行表(倒着用):下标 0 = 视觉底行,末尾 = 视觉顶行,行对象全程复用
    private final ArrayList<int[]> settled = new ArrayList<>();

    {
        for (int i = 0; i < ROWS; i++) {
            settled.add(new int[COLS]);
        }
    }

    private int pieceType = -1; // 下落件(0..6,-1 无)
    private int nextType = -1; // 预告件(预览小窗画它)
    private int pieceRot;
    private int pieceX; // 件锚点(1 起算)
    private int pieceY;
    private int score;
    private int lines;
    private int level = 1;
    private int interval = BASE_INTERVAL;
    private boolean running;
    private boolean gameOver;
    private final Random rnd = new Random();

    // AI 托管
    private static final int AI_STEP_MS = 120; // AI 走子节奏(一步一转或一挪,对齐后交给自动下落)
    private final BaseMenuItem aiMenuItem = new BaseMenuItem("AI 托管", true, null);
    private boolean aiOn;
    private TetrisAi.Move aiPlan; // 当前件的既定落点(旋转态 + 锚点列)
    private final List<View> keyViews = new ArrayList<>(); // 控件排按钮(托管时统一置灰)

    // 屏幕常亮:AI 托管进行中才亮(挂机看 AI 玩,别半路熄屏)
    private boolean pageVisible; // 页面是否可见(onResume 与 onPause 维护)
    private boolean keepScreenOn; // 当前窗口常亮标志状态

    // 视图
    private View homePage; // 主页(页面本体)
    private LattView lattView; // 场地
    private android.widget.TextView scoreText; // 记分文本
    private PreviewView previewView; // 下一个件预览
    private final Handler timer = new Handler(Looper.getMainLooper()); // 下落计时器
    private int cellSize; // 格子像素
    private int boardPad; // 场地内边距(容纳一圈描边,免得被格子色块压住)
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final ShotSaver shotSaver = new ShotSaver(this); // 截图

    // 控件图标
    private static final int ICON_ARROW = 0; // 三角箭头(朝上,旋转出左右)
    private static final int ICON_ROTATE = 1; // 旋转
    private static final int ICON_DROP = 2; // 直落(双下箭头)
    private Bitmap arrowBitmap;
    private Bitmap rotateBitmap;
    private Bitmap dropBitmap;

    // 长按连发:左右/旋转按住自动持续触发
    private static final int REPEAT_DELAY = 350; // 起振延迟(毫秒)
    private static final int REPEAT_PERIOD = 180; // 连发节奏(不要太快)
    private final Handler repeatTimer = new Handler(Looper.getMainLooper());
    private Runnable keyAction; // 本次按住的动作(DOWN 时记下)
    private Runnable repeating; // 连发中的动作(null = 未进入连发)
    private float keyDownX; // 按下位置(识别移动)
    private float keyDownY;
    private boolean keyMoved; // 手滑出阈值,整次作废
    private int keySlop; // 移动判定阈值(懒取)
    private final Runnable repeatStart = new Runnable() {
        @Override
        public void run() {
            if (keyMoved || keyAction == null) {
                return;
            }
            repeating = keyAction; // 进入连发态:松手不再补单击
            if (running && !gameOver) {
                keyAction.run();
            }
            repeatTimer.postDelayed(repeatTick, REPEAT_PERIOD);
        }
    };
    private final Runnable repeatTick = new Runnable() {
        @Override
        public void run() {
            if (repeating == null) {
                return;
            }
            if (running && !gameOver) {
                repeating.run();
            }
            repeatTimer.postDelayed(this, REPEAT_PERIOD);
        }
    };

    // 设置项(内存态,进页面重置)
    private int settingSpeed = BASE_INTERVAL; // 初始下落间隔(毫秒)
    private final int[] settingWeights = new int[7]; // 各部件生成权重
    {
        Arrays.fill(settingWeights, WEIGHT_DEFAULT);
    }

    // 设置子页:速度与部件权重
    private final UiPage.SubUiPage settingsScreen = new UiPage.SubUiPage() {
        @Override
        protected View onCreateContentView() {
            return buildSettingsPage();
        }

        @Override
        public CharSequence getTitle() {
            return "设置";
        }
    };

    // 自动下落
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            stepDown();
            timer.postDelayed(this, tickInterval());
        }
    };

    // 实际下落间隔:AI 托管时翻倍速(间隔减半),等得快也看得清它要落哪
    private int tickInterval() {
        return aiOn ? Math.max(MIN_INTERVAL, interval / 2) : interval;
    }

    // 对局子页:返回键/Toolbar 关闭,退出停表
    private final UiPage.SubUiPage gameScreen = new UiPage.SubUiPage() {
        @Override
        protected View onCreateContentView() {
            return buildGamePage();
        }

        @Override
        public CharSequence getTitle() {
            return "对局";
        }

        @Override
        protected void onExit() {
            // 退出对局子页:计时、AI 托管、回台倒计时、按住连发全停
            running = false;
            timer.removeCallbacks(tick);
            timer.removeCallbacks(aiDrive);
            hideResumeOverlay();
            repeating = null;
            keyAction = null;
            repeatTimer.removeCallbacks(repeatStart);
            repeatTimer.removeCallbacks(repeatTick);
            syncKeepScreenOn(); // 退出即熄常亮
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("俄罗斯方块");
        boardPad = dp2px(1.5f); // 与边框描边同宽
        loadSettings();
        arrowBitmap = makeIconBitmap(ICON_ARROW);
        shotSaver.register(); // 截图权限回调(挂载后注册)
        rotateBitmap = makeIconBitmap(ICON_ROTATE);
        dropBitmap = makeIconBitmap(ICON_DROP);
        addMenuItem(new BaseMenuItem("重新开始", false, this::startGame));
        addMenuItem(new BaseMenuItem("保存截图", false, this::saveScreenshot));
        addMenuItem(aiMenuItem);
        aiMenuItem.setAction(() -> setAi(aiMenuItem.isChecked()));
        addMenuItem(debugMenuItem);
        debugMenuItem.setAction(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
        homePage = buildHomePage();
        setContentView(homePage); // 主页是本体,对局进子页栈
    }

    // ===== 对局流程 =====

    // 开始一局(主页进入/菜单重开/结束遮罩重来)
    private void startGame() {
        if (!inSubUiPage()) {
            enterSubUiPage(gameScreen);
        }
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(aiDrive);
        hideResumeOverlay(); // 清掉可能挂着的倒计时
        resetGame();
        running = true;
        beginResume(); // 开局也倒 3 秒再走
        syncKeepScreenOn(); // 托管开局即亮屏
    }

    // 清盘:行表逐行清零(行对象继续复用)
    private void resetGame() {
        for (int[] row : settled) {
            Arrays.fill(row, 0);
        }
        pieceType = -1;
        score = 0;
        lines = 0;
        level = 1;
        interval = settingSpeed;
        gameOver = false;
        aiPlan = null;
        nextType = rollNext();
        if (lattView != null && cellSize > 0) { // 场地还没完成首帧测量时不刷(格子尺寸未定)
            lattView.updateAll();
            lattView.seek(1, 1);
        }
        refreshScore();
    }

    // 一次下落:能挪就挪(局部刷新),落不了就锁件
    private void stepDown() {
        if (pieceType < 0) {
            spawn();
            return;
        }
        if (!movePiece(0, 1)) {
            lockPiece();
        }
    }

    // 平移下落件:先挪坐标再刷格子(update 实时读件状态,先刷旧格会照旧状态重建 holder,挪走后变幽灵)
    private boolean movePiece(int dx, int dy) {
        if (pieceType < 0 || !canPlace(pieceType, pieceRot, pieceX + dx, pieceY + dy)) {
            return false;
        }
        int oldX = pieceX;
        int oldY = pieceY;
        pieceX += dx;
        pieceY += dy;
        updatePieceCells(oldX, oldY, pieceRot);
        updatePieceCells(pieceX, pieceY, pieceRot);
        return true;
    }

    // 旋转:先转态(含踢墙挪位)再刷格子,同 movePiece 的顺序道理
    private void rotatePiece() {
        if (pieceType < 0) {
            return;
        }
        int next = (pieceRot + 1) % 4;
        int[] kicks = {0, -1, 1, -2, 2};
        for (int kick : kicks) {
            if (canPlace(pieceType, next, pieceX + kick, pieceY)) {
                int oldX = pieceX;
                int oldRot = pieceRot;
                pieceRot = next;
                pieceX += kick;
                updatePieceCells(oldX, pieceY, oldRot);
                updatePieceCells(pieceX, pieceY, pieceRot);
                return;
            }
        }
    }

    // 直落:一口气沉到底再锁件(先落到位再刷起点与终点两批格子)
    private void hardDrop() {
        if (pieceType < 0) {
            return;
        }
        int oldY = pieceY;
        while (canPlace(pieceType, pieceRot, pieceX, pieceY + 1)) {
            pieceY++;
        }
        updatePieceCells(pieceX, oldY, pieceRot);
        updatePieceCells(pieceX, pieceY, pieceRot);
        lockPiece();
    }

    // 落定:并入落定环 → 消行 → 补新件
    private void lockPiece() {
        for (var cell : SHAPES[pieceType][pieceRot]) {
            int c = pieceX + cell[0];
            int r = pieceY + cell[1];
            if (r >= 1) {
                rowAt(r)[c - 1] = pieceType + 1;
                update(c, r);
            }
        }
        pieceType = -1;
        clearLines();
        if (!gameOver) {
            spawn();
        }
    }

    // 消行:从底向上查满行,摘一行后上方行下挪,当前行号要重查
    private void clearLines() {
        int cleared = 0;
        int v = ROWS;
        while (v >= 1) {
            boolean full = true;
            for (int c = 1; c <= COLS; c++) {
                if (settledColor(v, c) == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                removeRow(v);
                cleared++;
            } else {
                v--;
            }
        }
        if (cleared > 0) {
            lines += cleared;
            score += cleared * 100 * level;
            level = lines / LINES_PER_LEVEL + 1;
            interval = Math.max(MIN_INTERVAL, settingSpeed - (level - 1) * 40);
            refreshScore();
            if (lattView != null) {
                lattView.updateAll(); // 整行消失:行号全变,全屏刷新
            }
        }
    }

    // 摘掉视觉第 v 行:上方的行在表里更靠后,remove 自动前移(落向底部,正是消行语义);
    // 摘下的行清零后追加到末尾当新顶行,零位移
    private void removeRow(int v) {
        var row = settled.remove(ROWS - v);
        Arrays.fill(row, 0);
        settled.add(row);
    }

    // 出新件:预告件顶上,再摇一个进预览;顶部放不下即结束
    private void spawn() {
        pieceType = nextType;
        nextType = rollNext();
        if (previewView != null) {
            previewView.invalidate();
        }
        pieceRot = 0;
        pieceX = SPAWN_X;
        pieceY = 1;
        if (!canPlace(pieceType, pieceRot, pieceX, pieceY)) {
            gameOver();
            return;
        }
        updatePieceCells(pieceX, pieceY, pieceRot);
        if (aiOn) {
            planAi(); // 出件即定落点
        }
    }

    // 按权重摇一个部件类型(权重全 0 时均匀兜底)
    private int rollNext() {
        int total = 0;
        for (int w : settingWeights) {
            total += w;
        }
        if (total <= 0) {
            return rnd.nextInt(7);
        }
        int roll = rnd.nextInt(total);
        for (int t = 0; t < 7; t++) {
            roll -= settingWeights[t];
            if (roll < 0) {
                return t;
            }
        }
        return 6;
    }

    // 结束:停表,锁操作留棋盘,方便观察结局;菜单可重开
    private void gameOver() {
        running = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(aiDrive);
        hideResumeOverlay(); // 倒计时挂着时结束也要收遮罩
        syncKeepScreenOn(); // 结束即熄常亮
        postText("游戏结束，得分 " + score);
    }

    // ===== 棋盘数据访问 =====

    // 视觉第 v 行(1 起算)对应的行对象(表是倒的:末尾是顶行)
    private int[] rowAt(int v) {
        return settled.get(ROWS - v);
    }

    // 落定区颜色(0 空)
    private int settledColor(int v, int c) {
        return rowAt(v)[c - 1];
    }

    // 格子现状:先查下落件,再查落定环
    private int cellContent(int col, int row) {
        if (pieceType >= 0) {
            for (var cell : SHAPES[pieceType][pieceRot]) {
                if (pieceX + cell[0] == col && pieceY + cell[1] == row) {
                    return pieceType + 1;
                }
            }
        }
        if (col < 1 || col > COLS || row < 1 || row > ROWS) {
            return 0;
        }
        return settledColor(row, col);
    }

    // 下落件能否放在该锚点
    private boolean canPlace(int type, int rot, int x, int y) {
        for (var cell : SHAPES[type][rot]) {
            int c = x + cell[0];
            int r = y + cell[1];
            if (c < 1 || c > COLS || r > ROWS) {
                return false;
            }
            if (r >= 1 && settledColor(r, c) != 0) {
                return false;
            }
        }
        return true;
    }

    // 刷新下落件占用的格子
    private void updatePieceCells(int x, int y, int rot) {
        if (lattView == null) {
            return;
        }
        for (var cell : SHAPES[pieceType][rot]) {
            lattView.update(x + cell[0], y + cell[1]);
        }
    }

    // 通知渲染端刷新某格
    private void update(int col, int row) {
        if (lattView != null) {
            lattView.update(col, row);
        }
    }

    private void refreshScore() {
        if (scoreText != null) {
            scoreText.setText("得分 " + score + "  行 " + lines + "  级 " + level);
        }
    }

    // ===== AI 托管 =====

    // AI 托管开关:开着就接管走子并置灰控件,关了立即收手
    private void setAi(boolean on) {
        aiOn = on;
        aiPlan = null;
        timer.removeCallbacks(aiDrive);
        if (on && running && !gameOver) {
            timer.post(aiDrive);
        }
        setKeysEnabled(!on);
        syncKeepScreenOn();
    }

    // 同步屏幕常亮:只有"AI 托管且对局进行中"才亮
    private void syncKeepScreenOn() {
        var activity = getActivity();
        if (activity == null) {
            return;
        }
        var wanted = pageVisible && aiOn && running && !gameOver;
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

    // 盘面快照进 AI,给当前件定落点(带预告件一层 lookahead)
    private void planAi() {
        aiPlan = null;
        if (pieceType < 0) {
            return;
        }
        var grid = new int[ROWS][COLS];
        for (int v = 1; v <= ROWS; v++) {
            for (int c = 1; c <= COLS; c++) {
                grid[v - 1][c - 1] = settledColor(v, c);
            }
        }
        aiPlan = TetrisAi.choose(grid, SHAPES[pieceType], nextType >= 0 ? SHAPES[nextType] : null);
    }

    // 按既定落点驱子:一步转一次或挪一格,对齐后交给自动下落送到位(不用直落,看得清节奏)
    private void aiStep() {
        if (pieceType < 0) {
            return;
        }
        if (aiPlan == null) {
            planAi();
            if (aiPlan == null) {
                return; // 无处可放,随它去
            }
        }
        if (pieceRot != aiPlan.rot) {
            rotatePiece();
            return;
        }
        if (pieceX != aiPlan.x) {
            movePiece(Integer.compare(aiPlan.x - pieceX, 0), 0); // 挪不过去就等下个节拍再说
        }
    }

    // AI 驱动节拍
    private final Runnable aiDrive = new Runnable() {
        @Override
        public void run() {
            if (!aiOn || !running || gameOver) {
                return;
            }
            aiStep();
            timer.postDelayed(this, AI_STEP_MS);
        }
    };

    // 开局/回台缓冲:遮罩倒数 3、2、1 再恢复,免得一开局或一回台就被场上局势打个措手不及
    private View resumeOverlay;
    private android.widget.TextView resumeText;
    private int resumeCount;
    private final Runnable countdown = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            if (resumeCount <= 1) {
                hideResumeOverlay();
                resumePlay();
                return;
            }
            resumeCount--;
            resumeText.setText(String.valueOf(resumeCount));
            timer.postDelayed(this, 1000); // 固定一秒一步,不跟下落间隔(AI 双倍速)走
        }
    };

    // 倒计时走完:下落与 AI 托管一起恢复
    private void resumePlay() {
        timer.postDelayed(tick, tickInterval());
        if (aiOn) {
            timer.post(aiDrive);
        }
    }

    // 起倒计时(开局/回台):遮罩显示 3、2、1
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
        if (resumeOverlay != null) {
            resumeOverlay.setVisibility(View.GONE);
        }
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

    // ===== 生命周期 =====

    @Override
    protected void onPause() {
        // 退到后台自动暂停(按住连发也一并收掉)
        pageVisible = false;
        timer.removeCallbacks(tick);
        timer.removeCallbacks(aiDrive);
        timer.removeCallbacks(countdown);
        repeating = null;
        keyAction = null;
        repeatTimer.removeCallbacks(repeatStart);
        repeatTimer.removeCallbacks(repeatTick);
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
        timer.removeCallbacks(aiDrive);
        timer.removeCallbacks(countdown);
        repeating = null;
        repeatTimer.removeCallbacks(repeatTick);
        syncKeepScreenOn();
        if (lattView != null) {
            lattView.setAdapter(null);
            lattView = null;
        }
        super.onDestroy();
    }

    // ===== 页面 =====

    // 游戏主页
    private View buildHomePage() {
        return Linear(home -> {
            home.size(-1, -1);
            home.vertical();
            home.gravity(Gravity.CENTER);
            home.add(Text(t -> {
                t.text("俄罗斯方块");
                t.textSize(30);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            home.add(Text(t -> {
                t.text("行表场地,消行零搬移");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            home.add(Button(com.google.android.material.button.MaterialButton.class, btn -> {
                btn.text("开始游戏");
                btn.onClick(v -> startGame());
            }), -2, -2);
            home.add(Button(com.google.android.material.button.MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btn.text("设置");
                btn.onClick(v -> enterSubUiPage(settingsScreen));
            }), -2, -2);
        }).get();
    }

    // 游戏页:记分栏 + 场地 + 控件排
    private View buildGamePage() {
        return Frame(page -> {
            page.size(-1, -1);
            page.view(Linear(inner -> {
                inner.size(-1, -1);
                inner.vertical();
                // 记分栏:得分 + 下一个件预览
                inner.add(Linear(top -> {
                    top.size(-1, -2);
                    top.gravity(Gravity.CENTER_VERTICAL);
                    top.add(Text(t -> {
                        scoreText = t.ref();
                        t.text("得分 0  行 0  级 1");
                        t.textSize(16);
                        t.marginDp(8);
                        t.textColor(color(M_COLOR_ON_SURFACE));
                    }), 0, -2);
                    top.weight(scoreText, 1);
                    previewView = new PreviewView(myContext());
                    top.view(previewView, dp2px(48), dp2px(48));
                }), -1, -2);
                // 场地(权重撑满剩余,上下留 4dp 免得边框被邻组件贴住)
                var boardHost = Frame(board -> {
                    board.size(-1, -1);
                    board.marginDp(0, 4, 0, 4);
                    buildBoard(board);
                });
                inner.add(boardHost, -1, 0); // add 直接收 Component
                inner.weight(boardHost.ref(), 1); // 在线性布局代码块里给子组件设权重
                // 控件排:图标按钮(箭头旋转出左右)
                keyViews.clear(); // 子页重进会重建控件,旧视图引用清掉
                inner.add(Linear(keys -> {
                    keys.size(-1, -2);
                    keys.gravity(Gravity.CENTER);
                    keys.marginDp(8, 0, 8, 8);
                    addKey(keys, arrowBitmap, -90, true, () -> movePiece(-1, 0)); // 左
                    addKey(keys, arrowBitmap, 90, true, () -> movePiece(1, 0)); // 右
                    addKey(keys, rotateBitmap, 0, true, this::rotatePiece); // 转
                    addKey(keys, dropBitmap, 0, false, this::hardDrop); // 落(不连发)
                }), -1, -2);
            }).get(), -1, -1);
            // 恢复倒计时遮罩(覆盖全页)
            resumeOverlay = buildCountdownOverlay(page);
            resumeOverlay.setVisibility(View.GONE);
        }).get();
    }

    // 控件按钮:圆底图标位图,箭头类按旋转出方向;repeat = 长按自动连发(起振慢、节奏缓)
    // 连发键自己做点击识别:移动过整次作废,连发后松手不再补单击;托管期间动作闸门一律忽略
    private void addKey(RefLinear<android.widget.LinearLayout, ?> keys, Bitmap icon, int rotation, boolean repeat, Runnable action) {
        var view = new ImageView(myContext());
        view.setImageBitmap(icon);
        view.setRotation(rotation);
        view.setPadding(dp2px(14), dp2px(14), dp2px(14), dp2px(14)); // 触控区大于图形
        keyViews.add(view);
        view.setEnabled(!aiOn); // 托管中途进对局,按钮出生就是灰的
        view.setAlpha(aiOn ? 0.35f : 1f);
        Runnable gated = () -> {
            if (!aiOn) { // 托管期间玩家操作忽略(按住连发中切托管也兜得住)
                action.run();
            }
        };
        if (repeat) {
            view.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> {
                        if (keySlop == 0) {
                            keySlop = ViewConfiguration.get(myContext()).getScaledTouchSlop();
                        }
                        keyAction = gated;
                        keyDownX = event.getRawX();
                        keyDownY = event.getRawY();
                        keyMoved = false;
                        repeating = null;
                        repeatTimer.postDelayed(repeatStart, REPEAT_DELAY);
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        // 手滑出阈值:整次作废(不连发也不单击)
                        if (Math.abs(event.getRawX() - keyDownX) > keySlop
                            || Math.abs(event.getRawY() - keyDownY) > keySlop) {
                            keyMoved = true;
                            repeating = null;
                            repeatTimer.removeCallbacks(repeatStart);
                            repeatTimer.removeCallbacks(repeatTick);
                        }
                    }
                    case MotionEvent.ACTION_UP -> {
                        boolean wasRepeating = repeating != null;
                        repeating = null;
                        repeatTimer.removeCallbacks(repeatStart);
                        repeatTimer.removeCallbacks(repeatTick);
                        // 连发过或移动过都不补单击,只有干净的短按才算点击
                        if (!keyMoved && !wasRepeating && running && !gameOver) {
                            gated.run();
                        }
                    }
                    case MotionEvent.ACTION_CANCEL -> {
                        repeating = null;
                        repeatTimer.removeCallbacks(repeatStart);
                        repeatTimer.removeCallbacks(repeatTick);
                    }
                }
                return true; // 自己消费,不吃 View 的 click 链路
            });
        } else {
            view.setOnClickListener(v -> {
                if (running && !gameOver) {
                    gated.run();
                }
            });
        }
        var pms = new android.widget.LinearLayout.LayoutParams(0, -2, 1);
        pms.leftMargin = dp2px(4);
        pms.rightMargin = dp2px(4);
        keys.view(view, pms);
    }

    // 控件排按钮统一置灰/恢复(AI 托管切换时调)
    private void setKeysEnabled(boolean enabled) {
        for (var v : keyViews) {
            v.setEnabled(enabled);
            v.setAlpha(enabled ? 1f : 0.35f);
        }
    }

    // 圆底图标:主题前景色绘制,亮暗模式都衬得出
    private Bitmap makeIconBitmap(int kind) {
        var size = dp2px(48);
        var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(bitmap);
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int glyph = color(M_COLOR_ON_SURFACE);
        // 正圆底:同色低透明度
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((glyph & 0x00FFFFFF) | 0x22000000);
        canvas.drawCircle(size / 2f, size / 2f, size * 0.46f, paint);
        paint.setColor(glyph);
        switch (kind) {
            case ICON_ARROW -> { // 实心三角,朝上
                var path = new Path();
                path.moveTo(size / 2f, size * 0.28f);
                path.lineTo(size * 0.78f, size * 0.62f);
                path.lineTo(size * 0.22f, size * 0.62f);
                path.close();
                canvas.drawPath(path, paint);
            }
            case ICON_ROTATE -> { // 开口圆弧 + 顺切线方向的箭头
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp2px(3));
                paint.setStrokeCap(Paint.Cap.ROUND);
                var rect = new android.graphics.RectF(size * 0.26f, size * 0.26f, size * 0.74f, size * 0.74f);
                canvas.drawArc(rect, -60, 270, false, paint);
                double theta = Math.toRadians(210); // 弧终点角
                float r = rect.width() / 2f;
                float ex = rect.centerX() + (float) (r * Math.cos(theta));
                float ey = rect.centerY() + (float) (r * Math.sin(theta));
                float dirX = (float) -Math.sin(theta); // 切线(顺时针前进方向)
                float dirY = (float) Math.cos(theta);
                float tip = size * 0.13f; // 尖端伸出
                float half = size * 0.10f; // 底边半宽
                var path = new Path();
                path.moveTo(ex + dirX * tip, ey + dirY * tip);
                path.lineTo(ex - dirX * tip * 0.3f + dirY * half, ey - dirY * tip * 0.3f - dirX * half);
                path.lineTo(ex - dirX * tip * 0.3f - dirY * half, ey - dirY * tip * 0.3f + dirX * half);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
            }
            case ICON_DROP -> { // 双道朝下 V
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp2px(3));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                for (int i = 0; i < 2; i++) {
                    float y = size * (0.34f + i * 0.24f);
                    canvas.drawLine(size * 0.3f, y, size / 2f, y + size * 0.14f, paint);
                    canvas.drawLine(size / 2f, y + size * 0.14f, size * 0.7f, y, paint);
                }
            }
        }
        return bitmap;
    }

    // 保存截图
    private void saveScreenshot() {
        if (lattView == null || lattView.getWidth() == 0 || cellSize <= 0) {
            postText("棋盘还没准备好");
            return;
        }
        var subtitle = "棋盘 " + COLS + "×" + ROWS + " · 得分 " + score + " · 行 " + lines;
        // 截图瞬间临时关掉调试面板,画完恢复
        var wasDebug = lattView.isDebugPanelEnabled();
        var bitmap = shotSaver.compose(lattView, "俄罗斯方块", subtitle,
            () -> lattView.setDebugPanelEnabled(false),
            () -> lattView.setDebugPanelEnabled(wasDebug));
        shotSaver.save(bitmap, "tetris");
    }

    // 场地:先铺满权重区,等布局完成后按实际可视高度均分行,再收缩到棋盘实际尺寸居中
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        // 自己 new:HDSL 反射创建对带状态构造参数的视图不省心
        host.view(new LattView(myContext()), latt -> {
            lattView = latt.ref();
            var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
            params.width = -1;
            params.height = -1;
            params.gravity = Gravity.CENTER;
            lattView.setAdapter(new Adapter());
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattView.setBackground(new BoardBorderDrawable(myContext())); // 边框即场地边界
            lattView.setHorizontalScrollEnabled(false);
            lattView.setVerticalScrollEnabled(false);
            // 布局完成后按真实可视空间定格子,再收缩到棋盘宽高(居中生效)
            lattView.post(() -> {
                // 可用空间先扣掉四边描边带,不然棋盘比可视区宽、框线被格子压住
                int cell = Math.min((lattView.getWidth() - boardPad * 2) / COLS,
                        (lattView.getHeight() - boardPad * 2) / ROWS);
                if (cell <= 0) {
                    return;
                }
                cellSize = cell;
                lattView.setDefaultWidth(cellSize); // 默认尺寸即格子尺寸(测量模式 NONE)
                lattView.setDefaultHeight(cellSize);
                lattView.setPadding(boardPad, boardPad, boardPad, boardPad); // 格子区与描边带隔开
                params.width = (cellSize * COLS) + boardPad * 2;
                params.height = (cellSize * ROWS) + boardPad * 2;
                lattView.setLayoutParams(params);
                lattView.seek(1, 1); // 视窗一次性覆盖整个场景(重建即重画,无需再全屏更新)
            });
        });
    }


    // 预览小窗:画下一个件的 4×4 包围盒
    private class PreviewView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public PreviewView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (nextType < 0) {
                return;
            }
            int minX = 4;
            int maxX = -1;
            int minY = 4;
            int maxY = -1;
            for (var cell : SHAPES[nextType][0]) {
                minX = Math.min(minX, cell[0]);
                maxX = Math.max(maxX, cell[0]);
                minY = Math.min(minY, cell[1]);
                maxY = Math.max(maxY, cell[1]);
            }
            float cell = Math.min(getWidth(), getHeight()) / 4f; // 4×4 包围盒均分
            float ox = (getWidth() - (maxX - minX + 1) * cell) / 2f;
            float oy = (getHeight() - (maxY - minY + 1) * cell) / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PIECE_COLORS[nextType]);
            for (var c : SHAPES[nextType][0]) {
                canvas.drawRect(
                    ox + (c[0] - minX) * cell + 2, oy + (c[1] - minY) * cell + 2,
                    ox + (c[0] - minX + 1) * cell - 2, oy + (c[1] - minY + 1) * cell - 2, paint);
            }
        }

    }

    // ===== 设置 =====

    // 设置回调
    private interface IntCallback {
        void run(int value);
    }

    private interface IntSupplier {
        int get();
    }

    // 设置页:速度 + 各部件权重
    private View buildSettingsPage() {
        var sheet = Linear(s -> {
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
            s.view(buildSlider("初始下落间隔", 100, 800, "毫秒", () -> settingSpeed,
                v -> { settingSpeed = v; saveSettings(); }), -1, -2);
            for (int t = 0; t < 7; t++) {
                final int type = t;
                s.view(buildSlider(TYPE_NAMES[t] + " 件权重", 0, WEIGHT_MAX, "",
                    () -> settingWeights[type],
                    v -> { settingWeights[type] = v; saveSettings(); }), -1, -2);
            }
        }).get();
        return sheet;
    }

    // 恢复默认设置并重建设置页(滑条回显默认)
    private void resetSettings() {
        settingSpeed = BASE_INTERVAL;
        Arrays.fill(settingWeights, WEIGHT_DEFAULT);
        saveSettings();
        settingsScreen.setContentView(buildSettingsPage()); // 换掉子页存的旧视图
        refreshSubUiPage(); // 回显重建后的设置页
    }

    // 设置行:名称 + 当前值 + 滑条(M3)
    private View buildSlider(String label, int min, int max, String unit, IntSupplier getter, IntCallback setter) {
        var slider = new com.google.android.material.slider.Slider(myContext());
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

    // 设置文件(app 私有目录)
    private File settingsFile() {
        return new File(myContext().getFilesDir(), "tetris_settings.json");
    }

    // 保存设置(json)
    private void saveSettings() {
        var root = new JSONObject();
        try {
            root.put("speed", settingSpeed);
            var weights = new JSONArray();
            for (int w : settingWeights) {
                weights.put(w);
            }
            root.put("weights", weights);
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
            var weights = root.optJSONArray("weights");
            if (weights != null) {
                for (int t = 0; t < 7 && t < weights.length(); t++) {
                    settingWeights[t] = weights.optInt(t, settingWeights[t]);
                }
            }
        } catch (Exception e) {
            // 设置读取失败保持默认
        }
    }

    // ===== 单元格与适配器 =====

    // 单元格:按格子现状画色块(空格稀疏不建实例)
    private class CellHolder extends LattView.LattHolder {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void onDraw(Canvas canvas) {
            int color = cellContent(getCol(), getRow());
            if (color == 0) {
                return;
            }
            var inset = dp2px(1);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PIECE_COLORS[color - 1]);
            canvas.drawRect(inset, inset, getWidth() - inset, getHeight() - inset, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp2px(1));
            paint.setColor(0x33000000);
            canvas.drawRect(inset, inset, getWidth() - inset, getHeight() - inset, paint);
        }

    }

    // 适配器
    private class Adapter extends LattView.Adapter {

        @Override
        public int getHolderType(int col, int row) {
            return cellContent(col, row); // 类型=颜色,空格 0 不建实例
        }

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            return type == 0 ? null : new CellHolder(); // 空格不建实例(稀疏)
        }

        @Override
        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
            // 单元格直接读格子现状,无需绑定数据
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
            return COLS;
        }

        @Override
        public int getBottomBound() {
            return ROWS;
        }

    }

}
