package com.ahheng.latt2d.demo.game.minesweeper;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.game.GameConfig;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.util.android.ShotSaver;
import com.ahheng.latt2d.demo.settings.SettingsPage;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.google.android.material.chip.Chip;

import org.json.JSONObject;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayDeque;
import java.util.Random;

// 扫雷 Demo:有限盘(初级/中级/高级)+ 展开盘(Int32,哈希密度布雷)
// 点开安全格,长按插旗,点已翻开的数字格和弦(周围旗数=数字时展开周围);零格连片泛洪
// 有限盘首点后布雷(首点仅避开雷),开完安全格即胜;展开盘只能死不能赢,探索格数当积分
// 展开盘对局随存档持久:中途退出重开可续可观察(结束局只读);新局只在开始(无档)与菜单重新开始(删档)产生
// 终局亮雷走全局结束态判定:gameOver 时盖格里的雷直接画出来,不逐格写状态
// AI 托管(仅有限盘):MineAi 求解后一步翻一格或批量插旗/拔旗,托管时置灰底部开关并忽略点击
// 求解器只看已翻数字与总雷数,不偷看雷区;旗也不当真,可能被求解器拔掉或补插
public class MinesweeperDemo extends UiPage implements HDSL, UiMod, MResMod {


    // 配色
    private static final int COVERED_COLOR = 0xFFB0BEC5; // 盖住底色
    private static final int COVERED_LIGHT = 0xFFCFD8DC; // 凸起亮边
    private static final int COVERED_DARK = 0xFF78909C; // 凸起暗边
    private static final int OPEN_COLOR = 0xFFECEFF1; // 翻开底色
    private static final int OPEN_LINE = 0xFFB0BEC5; // 翻开格描边
    private static final int FLAG_COLOR = 0xFFE53935;
    private static final int POLE_COLOR = 0xFF37474F;
    private static final int MINE_COLOR = 0xFF212121;
    private static final int BOOM_COLOR = 0xFFE53935; // 踩雷格底色
    private static final int[] NUM_COLORS = { // 经典数字配色 1..8
        0xFF1E88E5, 0xFF43A047, 0xFFE53935, 0xFF8E24AA,
        0xFF6D4C41, 0xFF00897B, 0xFF212121, 0xFF757575
    };

    // 素材类型
    private static final int P_COVERED = 0;
    private static final int P_BLANK = 1;
    private static final int P_NUM = 2; // 数字 1..8 → P_NUM + n - 1
    private static final int P_FLAG = 10;
    private static final int P_MINE = 11;
    private static final int P_BOOM = 12;
    private static final int P_FLAG_WRONG = 13; // 终局插错的旗

    private static final int DENSITY_PERMILLE = 156; // 展开盘雷密度:156‰

    private static final int[][] DIRS8 = {
        {-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {0, 1}, {1, 1}
    };

    // 局面(有限盘走数组,展开盘走 MineStore;雷的判定统一走 mineAt)
    private boolean int32Mode; // 是否展开 Int32
    private int cols = 9;
    private int rows = 9;
    private int mineTotal = 10;
    private long seed; // 局种子(有限盘布雷/展开盘哈希定雷共用)
    private byte[][] cells; // 有限盘逐格状态(位布局同 MineStore)
    private boolean[][] mines; // 有限盘雷区(首点后布雷)
    private boolean minesPlaced;
    private MineStore store; // 展开盘探索状态(区块落盘),有限盘为 null
    private boolean hasFirst; // 是否已落首点(展开盘首点保护格)
    private int firstX;
    private int firstY;
    private boolean gameOver;
    private int flagCount; // 有限盘旗数(展开盘看 store 计数)
    private int openCount; // 有限盘已开格数(展开盘看 store 计数)
    private GameConfig pendingConfig; // 待施加的开始档位(进对局页 onEnter 时生效)

    // 计时(首点起表,终局定格)
    private boolean timerRunning;
    private long startAt;
    private long elapsedMs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!timerRunning) {
                return;
            }
            updateTimeText();
            ui.postDelayed(this, 500);
        }
    };

    // 视图
    private View homePage; // 主页(页面本体)
    private GameBoard lattView; // 棋盘
    private TextView mineText; // 雷数/探索数
    private TextView timeText; // 计时
    private Chip flagChip; // 底部插旗模式开关
    private boolean flagMode; // 插旗模式:点击即插旗/拔旗
    private int cellSize; // 格子像素
    private int boardPad; // 棋盘内边距(容纳一圈描边)

    // AI 托管(仅有限盘)
    private final BaseMenuItem aiMenuItem = new BaseMenuItem("AI 托管", true, null);
    private static final long AI_STEP_MS = 180; // 基础节拍(未选额外最小思考时间时)
    private static final String[] AI_THINK_NAMES = {"禁用", "0.5 秒", "1 秒", "2 秒", "3 秒"};
    private static final long[] AI_THINK_MILLIS = {0L, 500L, 1000L, 2000L, 3000L};
    private static final int AI_THINK_DEFAULT = 0; // 默认禁用(保持基础节拍)
    private int aiThinkIndex = AI_THINK_DEFAULT; // AI 最小思考时间档位
    private MineAi.Move pendingAiMove; // 求解已完成、等最小思考计时到点的动作
    private SettingsPage settingsPage; // 设置页(RecyclerView 基础设施)
    private boolean aiOn;
    private boolean pageVisible; // 页面是否可见(onResume/onPause 维护)
    private boolean keepScreenOn; // 窗口当前是否已加常亮标志

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板
    private final ShotSaver shotSaver = new ShotSaver(this); // 截图
    // 快速旅行:只认 Int32 大盘,有限模式 getRenderer 返回 null 整体不生效
    private final TravellerMenuItem travellerMenuItem = new TravellerMenuItem(new TravellerMenuItem.Target() {
        @Override
        public int getLeftBound() {
            return int32Mode ? Integer.MIN_VALUE : 1;
        }

        @Override
        public int getTopBound() {
            return int32Mode ? Integer.MIN_VALUE : 1;
        }

        @Override
        public int getRightBound() {
            return int32Mode ? Integer.MAX_VALUE : cols;
        }

        @Override
        public int getBottomBound() {
            return int32Mode ? Integer.MAX_VALUE : rows;
        }

        @Override
        public AndroidViewRenderer getRenderer() {
            return int32Mode ? lattView : null;
        }
    });

    // 素材:每种外观一张
    private final Picture[] pictures = new Picture[14];

    // 设置子页(AI 最小思考时间等)
    private final UiPage.SubUiPage settingsScreen = new UiPage.SubUiPage() {
        @Override
        protected View onCreateContentView() {
            return settingsPage.build();
        }

        @Override
        public CharSequence getTitle() {
            return "设置";
        }
    };

    // 对局子页:返回键/Toolbar 关闭;进出状态在 onEnter/onExit 处理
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
        protected void onEnter() {
            applyPendingConfig(); // 进对局页:施加档位,续档或开新局
            kickAi(); // 托管状态跨进对局页延续
            syncKeepScreenOn();
        }

        @Override
        protected void onExit() {
            stopAiTimers(); // 退对局页停托管
            suspendSave(); // 退对局页:计时定格进档,脏数据落盘
            syncKeepScreenOn();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("扫雷");
        registerMenus();
        boardPad = dp2px(1.5f); // 与边框描边同宽
        loadSettings();
        settingsPage = new SettingsPage(this)
            .title("设置")
            .reset(this::resetSettings)
            .choice("AI 最小思考时间", AI_THINK_NAMES, () -> aiThinkIndex,
                v -> { aiThinkIndex = v; saveSettings(); });
        homePage = buildHomePage();
        shotSaver.register(); // 截图权限回调(挂载后注册)
        setContentView(homePage); // 主页是本体,对局进子页栈
    }

    // 注册菜单
    private void registerMenus() {
        addMenuItem(new BaseMenuItem("重新开始", false, this::restartMatch));
        addMenuItem(aiMenuItem);
        aiMenuItem.setAction(() -> setAi(aiMenuItem.isChecked()));
        addMenuItem(travellerMenuItem);
        addMenuItem(new BaseMenuItem("保存截图", false, this::saveScreenshot));
        addMenuItem(debugMenuItem);
        debugMenuItem.setAction(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
    }

    // 保存截图(展开 Int32 不支持)
    private void saveScreenshot() {
        if (int32Mode) {
            postText("展开 Int32 模式不支持截图");
            return;
        }
        if (lattView == null || lattView.getWidth() == 0 || cellSize <= 0) {
            postText("棋盘还没准备好");
            return;
        }
        var subtitle = "棋盘 " + cols + "×" + rows + " · 雷 " + mineTotal;
        // 截图瞬间临时关掉调试面板,画完恢复
        var wasDebug = lattView.isDebugPanelEnabled();
        var bitmap = shotSaver.compose(lattView, "扫雷", subtitle,
            () -> lattView.setDebugPanelEnabled(false),
            () -> lattView.setDebugPanelEnabled(wasDebug));
        shotSaver.save(bitmap, "minesweeper");
    }

    // ===== 对局流程 =====

    // 开始一局(带档位:有限盘尺寸雷数或 Int32 大盘);进对局页后 onEnter 施加
    private void startGame(GameConfig config) {
        pendingConfig = config;
        if (!inSubUiPage()) {
            enterSubUiPage(gameScreen); // 先进对局子页,棋盘就位后档位才有得施加
        } else {
            applyPendingConfig(); // 已在对局页,直接施加
        }
    }

    // onEnter 施加开始档位:展开盘有存档续档,否则(含全部有限盘)删档开新局
    private void applyPendingConfig() {
        var config = pendingConfig;
        if (config == null) {
            return;
        }
        pendingConfig = null;
        stopAiTimers(); // 换档/重开先停旧节拍
        flagMode = false;
        if (flagChip != null) {
            flagChip.setChecked(false); // 进对局默认翻格,不沿用上次的插旗状态
        }
        cols = config.getInt("cols", 9);
        rows = config.getInt("rows", 9);
        mineTotal = config.getInt("mines", 10);
        applyPreset(config.has("int32"));
        if (int32Mode && aiOn) {
            aiOn = false; // 展开盘不支持 AI,进档静默收掉托管
            aiMenuItem.setChecked(false, false);
        }
        applyFlagChipEnabled();
        if (int32Mode && store != null && store.hasSave()) {
            resumeGame(); // 有存档:续上,重开可观察
        } else {
            resetMatch(); // 新局:直接删档
        }
        if (lattView != null) {
            lattView.seek(int32Mode ? 0 : 1, int32Mode ? 0 : 1); // 窗口归位
        }
        kickAi();
        syncKeepScreenOn();
    }

    // 应用档位(展开盘/有限盘):模式变化即换存储;存档留在盘上,回到本模式还能续
    private void applyPreset(boolean int32) {
        if (int32 != int32Mode) {
            int32Mode = int32;
            if (int32) {
                store = new MineStore(new File(myContext().getFilesDir(), "minesweeper_int32"));
            } else if (store != null) {
                store.flush(); // 不删档,落盘后搁下
                store = null;
            }
            if (lattView != null) {
                lattView.store = store; // 视窗同步的目标跟着换
            }
        }
        if (lattView != null) {
            applyBoardLayout();
            lattView.setHorizontalScrollEnabled(int32); // 展开盘要能拖动视窗
            lattView.setVerticalScrollEnabled(int32);
            remeasureBoard();
        }
    }

    // 菜单重开:删档开新局(能存档的对局只从这里重开)
    private void restartMatch() {
        resetMatch();
        kickAi(); // 托管中重开,接着由 AI 走
        syncKeepScreenOn();
        postText("新的一局");
    }

    // ===== AI 托管 =====

    // AI 托管开关:开着就接管翻格与批量改旗并置灰插旗开关,关了立即收手(只支持有限盘)
    private void setAi(boolean on) {
        if (on && int32Mode) {
            postText("展开 Int32 模式不支持 AI");
            aiMenuItem.setChecked(false, false);
            return;
        }
        aiOn = on;
        stopAiTimers();
        if (on) {
            flagMode = false;
            if (flagChip != null) {
                flagChip.setChecked(false); // 托管接管,插旗模式退出
            }
        }
        applyFlagChipEnabled();
        if (on) {
            kickAi();
        }
        syncKeepScreenOn();
    }

    // 插旗开关随托管置灰/恢复
    private void applyFlagChipEnabled() {
        if (flagChip != null) {
            flagChip.setEnabled(!aiOn);
            flagChip.setAlpha(aiOn ? 0.35f : 1f);
        }
    }

    // 启动/续上 AI 思考:条件不满足就停
    private void kickAi() {
        stopAiTimers();
        if (aiOn && pageVisible && inSubUiPage() && !int32Mode && !gameOver && lattView != null) {
            ui.post(aiTick); // 立即开始下一次思考(计时同步开始)
        }
    }

    // 停掉思考/待生效动作(退页/切后台/关闭托管/终局共用)
    private void stopAiTimers() {
        ui.removeCallbacks(aiTick);
        ui.removeCallbacks(aiApply);
        pendingAiMove = null;
    }

    // 思考:求解与最小思考计时并行;提前算完要等计时结束,算得慢则顺延到算完即生效
    private final Runnable aiTick = new Runnable() {
        @Override
        public void run() {
            if (!aiOn || !pageVisible || int32Mode || gameOver || !inSubUiPage()
                || lattView == null || cells == null) {
                return;
            }
            long thinkStart = System.nanoTime();
            var move = MineAi.choose(cols, rows, mineTotal, cells);
            if (move == null) {
                return;
            }
            long elapsed = (System.nanoTime() - thinkStart) / 1_000_000L;
            long remaining = aiThinkMillis() - elapsed;
            if (remaining > 0) {
                pendingAiMove = move;
                ui.postDelayed(aiApply, remaining); // 思考提前完成,也等到计时结束
                return;
            }
            applyAiMove(move); // 思考超时:结算后立即开始下一次思考
            if (!gameOver) {
                ui.post(this);
            }
        }
    };

    // 最小思考时间到点:落子;结算后立即开始下一次思考(计时同步开始)
    private final Runnable aiApply = new Runnable() {
        @Override
        public void run() {
            if (!aiOn || !pageVisible || int32Mode || gameOver || !inSubUiPage() || lattView == null) {
                pendingAiMove = null;
                return;
            }
            var move = pendingAiMove;
            pendingAiMove = null;
            if (move == null) {
                return;
            }
            applyAiMove(move);
            if (!gameOver) {
                ui.post(aiTick);
            }
        }
    };

    // 最小思考时间:与求解并行计;禁用时用基础节拍兜底
    private long aiThinkMillis() {
        int index = Math.max(0, Math.min(AI_THINK_MILLIS.length - 1, aiThinkIndex));
        long think = AI_THINK_MILLIS[index];
        return think > 0 ? think : AI_STEP_MS;
    }

    // 执行一步 AI 动作:翻一格或批量改旗
    private void applyAiMove(MineAi.Move move) {
        if (move.action == MineAi.FLAG) {
            if (move.flagCells == null) {
                return;
            }
            for (int cell : move.flagCells) {
                int x = cell % cols + 1;
                int y = cell / cols + 1;
                int st = stateAt(x, y);
                if (MineStore.revealed(st)) {
                    continue;
                }
                stateSet(x, y, MineStore.flagged(st)
                    ? st & ~MineStore.BIT_FLAGGED : st | MineStore.BIT_FLAGGED);
            }
            updateAll();
            updateHud();
            return;
        }
        int x = move.col;
        int y = move.row;
        if (MineStore.flagged(stateAt(x, y))) {
            flagAt(x, y); // 目标插着旗(可能是玩家插的),先拔再翻
        }
        revealAt(x, y);
    }

    // 同步屏幕常亮:只有"AI 托管且对局进行中"才亮
    private void syncKeepScreenOn() {
        var activity = getActivity();
        if (activity == null) {
            return;
        }
        var wanted = pageVisible && aiOn && !gameOver && inSubUiPage() && !int32Mode;
        if (wanted == keepScreenOn) {
            return;
        }
        if (wanted) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        keepScreenOn = wanted;
    }

    // 新局:直接删档,数据与 UI 全部归零
    private void resetMatch() {
        gameOver = false;
        hasFirst = false;
        firstX = 0;
        firstY = 0;
        minesPlaced = false;
        mines = null;
        cells = int32Mode ? null : new byte[rows][cols];
        flagCount = 0;
        openCount = 0;
        seed = new Random().nextLong();
        elapsedMs = 0;
        flagMode = false;
        if (flagChip != null) {
            flagChip.setChecked(false);
        }
        stopTimer();
        if (store != null) { // 删档:区块文件与存档一并清,新局状态重写
            store.clear();
            store.setSeed(seed);
            store.setGameOver(false);
            store.setFirstCell(-1, -1);
        }
        updateHud();
        updateAll();
    }

    // 续档:局面与状态全从存档来(seed/保护格不在,雷就换了一盘),活局接着计时,结束局只读
    private void resumeGame() {
        seed = store.seed();
        gameOver = store.gameOver();
        firstX = store.firstCol();
        firstY = store.firstRow();
        hasFirst = firstX != -1
            || store.revealedCount().signum() > 0 || store.flagCount().signum() > 0;
        mines = null;
        minesPlaced = false;
        stopTimer();
        elapsedMs = store.elapsedMs();
        if (!gameOver && hasFirst) {
            wakeTimer(); // 活局接着走表
        }
        updateHud();
        updateAll();
        postText(gameOver ? "上局已结束,仅供观察,菜单可重新开始" : "已续上上次的对局");
    }

    // ===== 动作入口(玩家操作与 AI 托管共用) =====

    // 点一格:已翻开的数字格尝试和弦,未翻开的开格
    private void revealAt(int x, int y) {
        if (gameOver) {
            return;
        }
        int st = stateAt(x, y);
        if (MineStore.revealed(st)) {
            chordAt(x, y);
            return;
        }
        if (MineStore.flagged(st)) {
            return; // 旗子格不直接开
        }
        if (openCell(x, y)) {
            return; // 踩雷,openCell 已收尾
        }
        afterAction();
    }

    // 长按插旗/拔旗
    private void flagAt(int x, int y) {
        if (gameOver) {
            return;
        }
        int st = stateAt(x, y);
        if (MineStore.revealed(st)) {
            return;
        }
        stateSet(x, y, MineStore.flagged(st) ? 0 : MineStore.BIT_FLAGGED);
        updateAll();
        updateHud();
    }

    // 和弦:数字格周围旗数=数字时,展开周围未插旗的盖格(旗插错就踩雷)
    private void chordAt(int x, int y) {
        if (gameOver) {
            return;
        }
        int st = stateAt(x, y);
        int n = MineStore.number(st);
        if (!MineStore.revealed(st) || n == 0) {
            return;
        }
        int flags = 0;
        for (int[] d : DIRS8) {
            if (MineStore.flagged(stateAt(x + d[0], y + d[1]))) {
                flags++;
            }
        }
        if (flags != n) {
            return;
        }
        for (int[] d : DIRS8) {
            int nx = x + d[0];
            int ny = y + d[1];
            int ns = stateAt(nx, ny);
            if (!MineStore.revealed(ns) && !MineStore.flagged(ns)) {
                if (openCell(nx, ny)) {
                    return; // 踩雷收场
                }
            }
        }
        afterAction();
    }

    // 开一格:首点在此定保护格(有限盘此刻布雷),踩雷返回 true
    private boolean openCell(int x, int y) {
        int st = stateAt(x, y);
        if (MineStore.revealed(st) || MineStore.flagged(st)) {
            return false;
        }
        if (!hasFirst) {
            hasFirst = true;
            firstX = x;
            firstY = y;
            if (int32Mode) {
                store.setFirstCell(x, y); // 保护格进档,续档才复原同一盘雷
            } else {
                placeMines(x, y);
            }
            startTimer();
        }
        if (mineAt(x, y)) {
            die(x, y);
            return true;
        }
        // 泛洪:零格连片展开,旗子格不自动开
        var queue = new ArrayDeque<Long>();
        queue.add(pack(x, y));
        while (!queue.isEmpty()) {
            long p = queue.poll();
            int cx = (int) (p >> 32);
            int cy = (int) p;
            if (!int32Mode && (cx < 1 || cx > cols || cy < 1 || cy > rows)) {
                continue; // 出界的排水
            }
            int cs = stateAt(cx, cy);
            if (MineStore.revealed(cs) || MineStore.flagged(cs)) {
                continue; // 已开/被旗挡住
            }
            int num = numberAt(cx, cy);
            stateSet(cx, cy, MineStore.pack(true, false, num));
            if (num == 0) {
                for (int[] d : DIRS8) {
                    queue.add(pack(cx + d[0], cy + d[1]));
                }
            }
        }
        return false;
    }

    // 踩雷:只标踩中的爆雷格;其余雷的亮出交给绘制按 gameOver 全局判定,不逐格写状态
    private void die(int x, int y) {
        gameOver = true;
        stopTimer();
        stopAiTimers(); // 终局停托管
        syncKeepScreenOn();
        if (int32Mode) {
            store.set(x, y, MineStore.pack(true, false, 0) | MineStore.BIT_BOOM);
            store.setGameOver(true); // 结束标记进档,重开只读观察
            postText("踩雷了 · 共探索 " + store.revealedCount() + " 格");
        } else {
            stateSet(x, y, MineStore.pack(true, false, 0) | MineStore.BIT_BOOM);
            postText("踩雷了,游戏结束");
        }
        updateAll();
    }

    // 开完安全格后的收尾:刷新 + 胜利判定
    private void afterAction() {
        updateAll();
        updateHud();
        checkWin();
    }

    // 有限盘:开完所有安全格即胜(旗不用都对),剩雷自动插旗
    private void checkWin() {
        if (int32Mode || gameOver) {
            return;
        }
        if (openCount < (long) cols * rows - mineTotal) {
            return;
        }
        gameOver = true;
        stopTimer();
        stopAiTimers(); // 终局停托管
        syncKeepScreenOn();
        for (int r = 1; r <= rows; r++) {
            for (int c = 1; c <= cols; c++) {
                if (mines[r - 1][c - 1] && !MineStore.flagged(stateAt(c, r))) {
                    stateSet(c, r, MineStore.BIT_FLAGGED);
                }
            }
        }
        updateAll();
        postText("扫雷成功 · 用时 " + formatStamp(elapsedMillis()));
    }

    // ===== 棋盘数据 =====

    // 读格子状态(有限盘出界当未动;展开盘坐标全域)
    private int stateAt(int x, int y) {
        if (int32Mode) {
            return store.get(x, y);
        }
        if (x < 1 || x > cols || y < 1 || y > rows) {
            return 0;
        }
        return cells[y - 1][x - 1] & 0xFF;
    }

    // 写格子状态(有限盘计数器随手维护)
    private void stateSet(int x, int y, int state) {
        if (int32Mode) {
            store.set(x, y, state);
            return;
        }
        if (x < 1 || x > cols || y < 1 || y > rows) {
            return;
        }
        int old = cells[y - 1][x - 1] & 0xFF;
        cells[y - 1][x - 1] = (byte) state;
        if (!MineStore.revealed(old) && MineStore.revealed(state)) {
            openCount++;
        }
        if (!MineStore.flagged(old) && MineStore.flagged(state)) {
            flagCount++;
        }
        if (MineStore.flagged(old) && !MineStore.flagged(state)) {
            flagCount--;
        }
    }

    // 是否为雷(展开盘哈希定雷,首点格受保护;有限盘首点后才布雷)
    private boolean mineAt(int x, int y) {
        if (int32Mode) {
            return hasFirst && !(x == firstX && y == firstY) && hashMine(x, y);
        }
        return minesPlaced && x >= 1 && x <= cols && y >= 1 && y <= rows && mines[y - 1][x - 1];
    }

    // 哈希定雷:同一坐标恒定,不探索不占存储,任意坐标随时可算;高 16 位当 0..65535 抽签
    private boolean hashMine(int x, int y) {
        long h = seed;
        h ^= (x & 0xFFFFFFFFL) * 0x9E3779B97F4A7C15L;
        h ^= (y & 0xFFFFFFFFL) * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 48) < 65536 * DENSITY_PERMILLE / 1000;
    }

    // 周围雷数
    private int numberAt(int x, int y) {
        int n = 0;
        for (int[] d : DIRS8) {
            if (mineAt(x + d[0], y + d[1])) {
                n++;
            }
        }
        return n;
    }

    // 有限盘布雷:洗牌取前 mineTotal 格(首点格除外)
    private void placeMines(int safeX, int safeY) {
        mines = new boolean[rows][cols];
        int total = cols * rows;
        int[] pool = new int[total - 1];
        int at = 0;
        for (int i = 0; i < total; i++) {
            if (i % cols + 1 == safeX && i / cols + 1 == safeY) {
                continue;
            }
            pool[at++] = i;
        }
        var rng = new Random(seed);
        for (int i = pool.length - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = pool[i];
            pool[i] = pool[j];
            pool[j] = t;
        }
        for (int i = 0; i < mineTotal && i < pool.length; i++) {
            mines[pool[i] / cols][pool[i] % cols] = true;
        }
        minesPlaced = true;
    }

    private static long pack(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    // 通知渲染端全量重刷(一次操作改一片格子,整屏重画最省心)
    private void updateAll() {
        if (lattView != null) {
            lattView.updateAll();
        }
    }

    // ===== 计时与顶栏 =====

    private void startTimer() {
        elapsedMs = 0;
        wakeTimer();
    }

    // 起表/续表:按已计时间回拨起点(首点起表,后台/退页回来续表)
    private void wakeTimer() {
        if (gameOver || !hasFirst || timerRunning) {
            return;
        }
        timerRunning = true;
        startAt = System.currentTimeMillis() - elapsedMs;
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 500);
    }

    // 停表(终局/新局):定格已计时间
    private void stopTimer() {
        if (timerRunning) {
            elapsedMs = System.currentTimeMillis() - startAt;
        }
        timerRunning = false;
        ui.removeCallbacks(tick);
        updateTimeText();
    }

    // 挂起:计时定格进档,脏数据落盘(退对局页/切后台共用)
    private void suspendSave() {
        if (timerRunning) {
            elapsedMs = System.currentTimeMillis() - startAt;
            timerRunning = false;
            ui.removeCallbacks(tick);
            updateTimeText();
        }
        if (store != null) {
            store.setElapsedMs(elapsedMs);
            store.flush();
        }
    }

    private long elapsedMillis() {
        return timerRunning ? System.currentTimeMillis() - startAt : elapsedMs;
    }

    // 时间戳:满 1 分钟才带“分”,满 1 小时才带“时”,满 1 天才带“天”
    private static String formatStamp(long ms) {
        long total = Math.max(0, ms / 1000);
        var sb = new StringBuilder();
        if (total >= 86400) {
            sb.append(total / 86400).append('天');
        }
        if (total >= 3600) {
            sb.append(total / 3600 % 24).append('时');
        }
        if (total >= 60) {
            sb.append(total / 60 % 60).append('分');
        }
        sb.append(total % 60).append('秒');
        return sb.toString();
    }

    private void updateTimeText() {
        if (timeText != null) {
            timeText.setText("时间 " + formatStamp(elapsedMillis()));
        }
    }

    private void updateHud() {
        if (mineText == null) {
            return;
        }
        if (int32Mode) {
            mineText.setText("探索 " + (store != null ? store.revealedCount() : 0)
                + " · 旗 " + (store != null ? store.flagCount() : 0));
        } else {
            mineText.setText("雷 " + mineTotal + " · 旗 " + flagCount);
        }
        updateTimeText();
    }

    // 设置文件(app 私有目录)
    private File settingsFile() {
        return new File(myContext().getFilesDir(), "minesweeper_settings.json");
    }

    // 保存设置(json)
    private void saveSettings() {
        var root = new JSONObject();
        try {
            root.put("aiThink", aiThinkIndex);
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
            aiThinkIndex = Math.max(0, Math.min(AI_THINK_MILLIS.length - 1,
                root.optInt("aiThink", aiThinkIndex)));
        } catch (Exception e) {
            // 设置读取失败保持默认
        }
    }

    // 恢复默认设置(页面刷新回显由设置页负责)
    private void resetSettings() {
        aiThinkIndex = AI_THINK_DEFAULT;
        saveSettings();
    }

    // ===== 生命周期 =====

    @Override
    protected void onResume() {
        super.onResume();
        pageVisible = true;
        wakeTimer(); // 回前台,活局续表
        kickAi(); // 回前台续上托管
        syncKeepScreenOn();
    }

    @Override
    protected void onPause() {
        pageVisible = false;
        stopAiTimers(); // 后台停托管
        suspendSave(); // 后台:计时定格进档,落盘
        syncKeepScreenOn(); // 离开页面立刻熄常亮
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        pageVisible = false;
        ui.removeCallbacks(tick);
        stopAiTimers();
        syncKeepScreenOn(); // 销毁解除常亮
        if (store != null) {
            store.flush(); // 存档保留,重开可续可观察(结束局只读)
            store = null;
        }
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
                t.text("扫雷");
                t.textSize(30);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            home.add(Text(t -> {
                t.text("避开所有雷,长按插旗,点数字可快速展开");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            // 开始按钮:每个按钮一种档位
            for (var config : new GameConfig[]{
                new GameConfig("初级 9×9").put("cols", 9).put("rows", 9).put("mines", 10),
                new GameConfig("中级 16×16").put("cols", 16).put("rows", 16).put("mines", 40),
                new GameConfig("高级 30×30").put("cols", 30).put("rows", 30).put("mines", 180),
                new GameConfig("Int32").put("int32", 1),
            }) {
                final var preset = config;
                home.add(Button(com.google.android.material.button.MaterialButton.class, btn -> {
                    btn.text("开始 - " + preset.label());
                    btn.onClick(v -> startGame(preset));
                }), -2, -2);
            }
            home.add(Button(com.google.android.material.button.MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btn.text("设置");
                btn.onClick(v -> enterSubUiPage(settingsScreen));
            }), -2, -2);
        }).get();
    }

    // 游戏页:顶栏 + 棋盘
    private View buildGamePage() {
        return Frame(page -> {
            page.size(-1, -1);
            page.view(Linear(inner -> {
                inner.size(-1, -1);
                inner.vertical();
                // 顶栏:雷数/探索数 + 计时(返回走 Toolbar/系统返回键)
                inner.add(Linear(bar -> {
                    bar.size(-1, -2);
                    bar.gravity(Gravity.CENTER_VERTICAL);
                    bar.add(Text(t -> {
                        mineText = t.ref();
                        t.text("雷 10");
                        t.textSize(16);
                        t.marginDp(12);
                        t.textColor(color(M_COLOR_ON_SURFACE));
                    }), -2, -2);
                    bar.add(Text(t -> {
                        timeText = t.ref();
                        t.text("时间 0");
                        t.textSize(16);
                        t.marginDp(12);
                        t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                    }), -2, -2);
                }), -1, -2);
                // 棋盘(权重撑满)
                var boardHost = Frame(board -> {
                    board.size(-1, -1);
                    buildBoard(board);
                });
                inner.add(boardHost, -1, 0); // add 直接收 Component
                inner.weight(boardHost.ref(), 1); // 在线性布局代码块里给子组件设权重
                // 底部:插旗模式开关(点击切换,长按插旗始终保留)
                inner.add(Linear(foot -> {
                    foot.size(-1, -2);
                    foot.gravity(Gravity.CENTER);
                    foot.marginBottomDp(24);
                    var chip = new Chip(myContext());
                    chip.setText("插旗");
                    chip.setCheckable(true);
                    chip.setCheckedIconVisible(true);
                    chip.setChecked(flagMode);
                    chip.setOnCheckedChangeListener((c, checked) -> flagMode = checked);
                    flagChip = chip;
                    applyFlagChipEnabled(); // 托管中进对局,开关出生就是灰的
                    foot.view(chip, -2, -2);
                }), -1, -2);
            }).get(), -1, -1);
        }).get();
    }

    // 棋盘视图:每帧把当前视窗同步给区块存储(视窗块必驻,外扩一圈装载,离远的卸载)
    // 静态内嵌类:HDSL 按 (Context) 反射找构造方法,非静态内嵌类会多出外层实例参数
    private static class GameBoard extends LattView {

        MineStore store; // 随页面同步

        public GameBoard(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            var model = getLayoutModel();
            if (model != null && store != null) {
                store.setViewport(model.colStart, model.rowStart, model.colEnd, model.rowEnd);
            }
        }

    }

    // 棋盘(有限模式完全显示在屏幕内、距边缘 8dp、整体居中;展开盘铺满)
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        // 自己 new:HDSL 反射创建够不着私有内嵌类
        host.view(new GameBoard(myContext()), latt -> {
            lattView = latt.ref();
            lattView.store = store;
            lattView.setAdapter(new Adapter());
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattView.setHorizontalScrollEnabled(int32Mode);
            lattView.setVerticalScrollEnabled(int32Mode);
            remeasureBoard();
        });
    }

    // 档位变化/重进棋盘:重走测量流程(铺满 → post 定格 → 模式几何)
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
            if (lattView == null) {
                return; // 页面已销毁,回调作废
            }
            if (int32Mode) {
                cellSize = dp2px(40); // 展开盘格子定宽,靠拖动看世界
            } else {
                // 可用空间要扣掉外边距(16dp)与描边带,不然棋盘会比父容器宽、边距被挤出屏幕
                int inset = boardPad * 2 + dp2px(16);
                int cell = Math.min((lattView.getWidth() - inset) / cols,
                    (lattView.getHeight() - inset) / rows);
                if (cell <= 0) {
                    return;
                }
                cellSize = cell;
            }
            initPictures(); // 素材按格子尺寸录制
            lattView.setDefaultWidth(cellSize);
            lattView.setDefaultHeight(cellSize);
            applyBoardLayout(); // 有限模式收缩到棋盘尺寸(居中生效),展开盘保持铺满
            lattView.seek(int32Mode ? 0 : 1, int32Mode ? 0 : 1); // 展开盘以原点为中心
            updateAll(); // 几何落定后按当前局面全量重刷,清掉旧局残留
        });
    }

    // 棋盘占位:有限模式固定尺寸居中留边,展开盘铺满全屏
    private void applyBoardLayout() {
        if (lattView == null) {
            return;
        }
        var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
        if (int32Mode) {
            params.width = -1;
            params.height = -1;
            params.gravity = Gravity.NO_GRAVITY;
            params.setMargins(dp2px(8), dp2px(8), dp2px(8), dp2px(8)); // 大盘也留外边距
            lattView.setPadding(0, 0, 0, 0);
            lattView.setBackground(null); // 无边框
        } else {
            // 内边距让格子区与描边带隔开,不然格子底色会把贴边的描边盖掉
            params.width = (cellSize * cols) + boardPad * 2;
            params.height = (cellSize * rows) + boardPad * 2;
            params.gravity = Gravity.CENTER;
            params.setMargins(dp2px(8), dp2px(8), dp2px(8), dp2px(8));
            lattView.setPadding(boardPad, boardPad, boardPad, boardPad);
            lattView.setBackground(new BoardBorderDrawable(myContext())); // 边框即棋盘边界
        }
        lattView.setLayoutParams(params);
    }

    // ===== 素材 =====

    // 素材预录制:每种外观一张,单元格只摆放
    private void initPictures() {
        pictures[P_COVERED] = record(this::drawCovered);
        pictures[P_BLANK] = record(canvas -> drawOpen(canvas, 0));
        for (int n = 1; n <= 8; n++) {
            final int num = n;
            pictures[P_NUM + n - 1] = record(canvas -> drawOpen(canvas, num));
        }
        pictures[P_FLAG] = record(this::drawFlag);
        pictures[P_FLAG_WRONG] = record(this::drawWrongFlag);
        pictures[P_MINE] = record(canvas -> drawMine(canvas, false));
        pictures[P_BOOM] = record(canvas -> drawMine(canvas, true));
    }

    private Picture record(CellContent content) {
        var picture = new Picture();
        Canvas canvas = picture.beginRecording(cellSize, cellSize);
        content.draw(canvas);
        picture.endRecording();
        return picture;
    }

    interface CellContent {
        void draw(Canvas canvas);
    }

    // 盖住的格子:底色 + 上左亮边/下右暗边(凸起感)
    private void drawCovered(Canvas canvas) {
        var paint = new Paint();
        paint.setColor(COVERED_COLOR);
        canvas.drawRect(0, 0, cellSize, cellSize, paint);
        float bevel = Math.max(1f, cellSize * 0.04f);
        paint.setColor(COVERED_LIGHT);
        canvas.drawRect(0, 0, cellSize, bevel, paint);
        canvas.drawRect(0, 0, bevel, cellSize, paint);
        paint.setColor(COVERED_DARK);
        canvas.drawRect(0, cellSize - bevel, cellSize, cellSize, paint);
        canvas.drawRect(cellSize - bevel, 0, cellSize, cellSize, paint);
    }

    // 翻开的格子:平底 + 细描边,数字居中
    private void drawOpen(Canvas canvas, int number) {
        var paint = new Paint();
        paint.setColor(OPEN_COLOR);
        canvas.drawRect(0, 0, cellSize, cellSize, paint);
        paint.setColor(OPEN_LINE);
        float line = Math.max(1f, cellSize * 0.02f);
        paint.setStrokeWidth(line);
        canvas.drawLine(0, cellSize - line / 2f, cellSize, cellSize - line / 2f, paint);
        canvas.drawLine(cellSize - line / 2f, 0, cellSize - line / 2f, cellSize, paint);
        if (number > 0) {
            paint.setAntiAlias(true);
            paint.setColor(NUM_COLORS[number - 1]);
            paint.setTextSize(cellSize * 0.62f);
            paint.setTextAlign(Paint.Align.CENTER);
            var fm = paint.getFontMetrics();
            canvas.drawText(String.valueOf(number), cellSize / 2f,
                cellSize / 2f - (fm.ascent + fm.descent) / 2f, paint);
        }
    }

    // 旗:盖住的底 + 旗杆三角旗
    private void drawFlag(Canvas canvas) {
        drawCovered(canvas);
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(POLE_COLOR);
        paint.setStrokeWidth(Math.max(1f, cellSize * 0.035f));
        float px = cellSize * 0.38f;
        canvas.drawLine(px, cellSize * 0.22f, px, cellSize * 0.78f, paint);
        paint.setColor(FLAG_COLOR);
        var path = new android.graphics.Path();
        path.moveTo(px, cellSize * 0.22f);
        path.lineTo(cellSize * 0.72f, cellSize * 0.34f);
        path.lineTo(px, cellSize * 0.46f);
        path.close();
        canvas.drawPath(path, paint);
    }

    // 插错的旗:旗上打大红叉(终局提示)
    private void drawWrongFlag(Canvas canvas) {
        drawFlag(canvas);
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(BOOM_COLOR);
        paint.setStrokeWidth(Math.max(1f, cellSize * 0.06f));
        float a = cellSize * 0.18f;
        float b = cellSize * 0.82f;
        canvas.drawLine(a, a, b, b, paint);
        canvas.drawLine(b, a, a, b, paint);
    }

    // 雷:圆球 + 八向刺;踩中的红底
    private void drawMine(Canvas canvas, boolean boom) {
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(boom ? BOOM_COLOR : OPEN_COLOR);
        canvas.drawRect(0, 0, cellSize, cellSize, paint);
        float cx = cellSize / 2f;
        float cy = cellSize / 2f;
        paint.setColor(MINE_COLOR);
        paint.setStrokeWidth(Math.max(1f, cellSize * 0.035f));
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI / 4 * i;
            canvas.drawLine(cx, cy,
                cx + (float) Math.cos(ang) * cellSize * 0.36f,
                cy + (float) Math.sin(ang) * cellSize * 0.36f, paint);
        }
        canvas.drawCircle(cx, cy, cellSize * 0.24f, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx - cellSize * 0.08f, cy - cellSize * 0.08f, cellSize * 0.06f, paint);
    }

    // ===== 单元格与适配器 =====

    // 单元格:只按棋盘现状摆放素材
    private class CellHolder extends LattView.LattHolder {

        @Override
        public void onDraw(Canvas canvas) {
            int x = getCol();
            int y = getRow();
            int st = stateAt(x, y);
            Picture pic;
            if (MineStore.revealed(st)) {
                if (MineStore.boom(st)) {
                    pic = pictures[P_BOOM];
                } else {
                    int n = MineStore.number(st);
                    pic = pictures[n > 0 ? P_NUM + n - 1 : P_BLANK];
                }
            } else if (MineStore.flagged(st)) {
                pic = gameOver && !mineAt(x, y) ? pictures[P_FLAG_WRONG] : pictures[P_FLAG];
            } else if (gameOver && mineAt(x, y)) {
                pic = pictures[P_MINE]; // 终局亮雷:按全局结束态判定,不逐格写状态
            } else {
                pic = pictures[P_COVERED];
            }
            if (pic != null) {
                canvas.drawPicture(pic);
            }
        }

        @Override
        public void onClick() {
            if (aiOn) {
                return; // 托管中忽略玩家操作
            }
            if (flagMode) {
                flagAt(getCol(), getRow());
                return;
            }
            revealAt(getCol(), getRow());
        }

        @Override
        public void onLongClick() {
            if (aiOn) {
                return; // 托管中忽略玩家操作
            }
            flagAt(getCol(), getRow());
        }

    }

    // 适配器
    private class Adapter extends LattView.Adapter {

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            return new CellHolder();
        }

        @Override
        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
            // 单元格直接读棋盘现状,无需绑定数据
        }

        @Override
        public int getLeftBound() {
            return int32Mode ? Integer.MIN_VALUE : 1;
        }

        @Override
        public int getTopBound() {
            return int32Mode ? Integer.MIN_VALUE : 1;
        }

        @Override
        public int getRightBound() {
            return int32Mode ? Integer.MAX_VALUE : cols;
        }

        @Override
        public int getBottomBound() {
            return int32Mode ? Integer.MAX_VALUE : rows;
        }

    }

}
