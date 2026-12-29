package com.ahheng.latt2d.demo.game.gomoku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.game.GameConfig;
import com.ahheng.latt2d.demo.ai.AiConfigProvider;
import com.ahheng.latt2d.demo.ai.AiControlPanel;
import com.ahheng.latt2d.demo.ai.AiGame;
import com.ahheng.latt2d.demo.ai.AiMatchController;
import com.ahheng.latt2d.demo.ai.AiMatchMode;
import com.ahheng.latt2d.demo.ai.AiOption;
import com.ahheng.latt2d.demo.ai.GameAi;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.util.android.AppFiles;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuAi;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuBoard;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuMove;
import com.ahheng.latt2d.demo.util.android.ShotSaver;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.util.ToggleMenuTemplate;
import com.ahheng.latt2d.demo.util.Traveller;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

// 五子棋 Demo(自 tile2d 移植重做):15 路标准棋盘,素材预录制与静态摆放
// 人机/机机对战走通用 AI 框架,AI 是重做的窗口分评估 + 负极大搜索,档位选难度
public class GomokuDemo extends UiPage implements HDSL, UiMod, MResMod {


    // 棋子颜色(与棋盘模型一致)
    private static final int EMPTY = GomokuBoard.EMPTY;
    private static final int BLACK = GomokuBoard.BLACK;
    private static final int WHITE = GomokuBoard.WHITE;

    // 扁平配色
    private static final int BOARD_COLOR = 0xFFF2E3C2; // 浅木底
    private static final int LINE_COLOR = 0xFFB08954; // 格线
    private static final int STAR_COLOR = 0xFF8B6A3E; // 星位
    private static final int BLACK_STONE = 0xFF1E1E1E; // 黑子
    private static final int WHITE_STONE = 0xFFFDFDFD; // 白子
    private static final int WHITE_EDGE = 0xFF9E9E9E; // 白子描边
    private static final int MARK_COLOR = 0xFFE53935; // 末手标记

    // 素材类型
    private static final int B_BLANK = 0;
    private static final int B_STAR = 1;
    private static final int B_BLACK = 2;
    private static final int B_WHITE = 3;
    private static final int B_BLACK_MARK = 4;
    private static final int B_WHITE_MARK = 5;

    // 对局状态
    private static final int FIRST_SIZE = 9; // 第一档边长(全部档位共用这一档的适配格宽)
    private int size = FIRST_SIZE; // 场地边长(有限模式,由开始的档位决定)
    private boolean scrollBoard; // 当前档位是否允许滚动(某轴实际能不能滚还要比该轴棋盘尺寸与可用空间)
    private int[][] board; // [row-1][col-1](resetMatch 按边长分配)
    private int currentPlayer; // 当前回合:0 黑,1 白(黑先)
    private boolean gameOver;
    private int moveCount; // 已落子数
    private int lastCol; // 末手标记坐标(有无看 hasLast,Int32 下 0 是合法坐标)
    private int lastRow;
    private boolean hasLast;

    // 跟随:帧回调里平滑逼近 AI 落点;用户触摸期间让位,松手恢复
    private final Choreographer choreographer = Choreographer.getInstance();
    private boolean followEnabled = true; // 触摸中暂停
    private boolean hasFollowTarget; // 是否有 AI 落点要跟(人类落子会清掉)
    private boolean followScheduled; // 帧回调是否已排
    private int followCol;
    private int followRow;

    private final Choreographer.FrameCallback followCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            followScheduled = false;
            stepFollow();
        }
    };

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
        var subtitle = "棋盘 " + size + "×" + size + " · 手数 " + moveCount;
        // 截图瞬间临时关掉调试面板,画完恢复
        var wasDebug = lattView.isDebugPanelEnabled();
        var bitmap = shotSaver.compose(lattView, "五子棋", subtitle,
            () -> lattView.setDebugPanelEnabled(false),
            () -> lattView.setDebugPanelEnabled(wasDebug));
        shotSaver.save(bitmap, "gomoku");
    }

    // 每帧:目标偏离屏幕中心就按剩余向量 15% 逼近,到位或用户接管即停帧
    private void stepFollow() {
        if (lattView == null || cellSize <= 0 || !followEnabled || !hasFollowTarget) {
            return; // 停帧,等下次 AI 落子/松手再起
        }
        if (lattView.isInteracting()) {
            return; // 用户手上正拖着,让位
        }
        try {
            float tx = lattView.getColX(followCol) + cellSize / 2f;
            float ty = lattView.getRowY(followRow) + cellSize / 2f;
            float dx = lattView.getWidth() / 2f - tx;
            float dy = lattView.getHeight() / 2f - ty;
            if (Math.abs(dx) > 0.5f || Math.abs(dy) > 0.5f) {
                lattView.sync(dx * 0.15f, dy * 0.15f);
                scheduleFollow(); // 还没到位,续帧
            }
        } catch (IllegalStateException | IllegalArgumentException ignored) {
            // 引擎未启动/目标不可达:跳过
        }
    }

    private void scheduleFollow() {
        if (followScheduled) {
            return;
        }
        followScheduled = true;
        choreographer.postFrameCallback(followCallback);
    }

    // 收掉跟随:清掉目标,已排的帧回调也直接摘掉
    private void stopFollow() {
        hasFollowTarget = false;
        if (followScheduled) {
            followScheduled = false;
            choreographer.removeFrameCallback(followCallback);
        }
    }

    // AI 对战
    private AiMatchController<GomokuBoard, GomokuMove> controller;
    private AiControlPanel aiPanel; // 挂着的 AI 面板(页面销毁时关掉)
    private GameAi<GomokuBoard> aiA; // 黑方 AI(null 表示人类)
    private GameAi<GomokuBoard> aiB; // 白方 AI
    private boolean aiRunning;
    private AiMatchMode lastAiMode; // 上次的 AI 配置(重开自动续)
    private Map<String, String> lastAiValues;
    private GameConfig pendingConfig; // 待施加的开始档位(进对局页 onEnter 时生效)

    // 视图
    private View homePage; // 主页(页面本体)
    private LattView lattView; // 棋盘
    private GameBoard gameBoard; // 棋盘视图(引用视窗同步用的 store)
    private final Handler ui = new Handler(Looper.getMainLooper()); // AI 调度
    private int cellSize; // 格子像素
    private int boardPad; // 棋盘内边距(容纳一圈描边,免得被格子底色盖掉)

    // 页面是否可见(onResume 与 onPause 维护)
    private boolean pageVisible;
    private boolean keepScreenOn; // 窗口当前是否已加常亮标志

    // 展开 Int32(现在是开始按钮的档位,不再有切换菜单)
    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板
    private final ShotSaver shotSaver = new ShotSaver(this); // 截图
    // 快速旅行:只认 Int32 大盘,有限模式 getRenderer 返回 null 整体不生效
    private final Traveller travellerMenuItem = new Traveller(new Traveller.Target() {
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
            return int32Mode ? Integer.MAX_VALUE : size;
        }

        @Override
        public int getBottomBound() {
            return int32Mode ? Integer.MAX_VALUE : size;
        }

        @Override
        public AndroidViewRenderer getRenderer() {
            return int32Mode ? lattView : null;
        }
    });
    private boolean int32Mode; // 是否展开 Int32
    private GomokuStore store; // Int32 棋盘存储(区块落盘),有限模式为 null
    private final List<int[]> int32Moves = new ArrayList<>(); // Int32 落子记录{col,row,color}(AI 快照回放用)

    // 素材:每种外观一张
    private final Picture[] pictures = new Picture[6];

    // 对局子页:返回键/Toolbar 关闭,退出停掉 AI 对战;进出状态在 onEnter/onExit 处理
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
        }

        @Override
        protected void onExit() {
            stopAiMatch();
            stopFollow(); // 退子页不再跟帧
            if (store != null) {
                store.flush(); // 存档落盘,重开可续可观察
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("五子棋");
        boardPad = dp2px(1.5f); // 与边框描边同宽
        homePage = buildHomePage();
        shotSaver.register(); // 截图权限回调(挂载后注册)
        setContentView(homePage); // 主页是本体,对局进子页栈
        initAiController();
    }

    @Override
    protected void onCreateMenuItems() {
        addMenuItem("重新开始").setOnMenuItemClickListener(item -> {
            restartMatch();
            return true;
        });
        addMenuItem("AI 玩家").setOnMenuItemClickListener(item -> {
            showAiPanel();
            return true;
        });
        SubMenu travelMenu = addSubMenu("快速旅行");
        for (int i = 0; i < Traveller.LABELS.length; i++) {
            final int index = i;
            addMenuItem(travelMenu, Traveller.LABELS[i]).setOnMenuItemClickListener(item -> {
                travellerMenuItem.travel(index);
                return true;
            });
        }
        addMenuItem("保存截图").setOnMenuItemClickListener(item -> {
            saveScreenshot();
            return true;
        });
        debugMenuItem.setOnChange(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
        addMenuItem(debugMenuItem);
    }

    // 应用档位(Int32 大盘/有限盘):模式变化即换存储;存档留在盘上,回本模式还能续
    private void applyPreset(boolean int32) {
        if (int32 != int32Mode) {
            int32Mode = int32;
            if (int32) {
                store = new GomokuStore(new File(AppFiles.dir(myContext()), "gomoku_int32"));
            } else if (store != null) {
                store.flush(); // 不删档,落盘后搁下
                store = null;
            }
            if (gameBoard != null) {
                gameBoard.store = store; // 视窗同步的目标跟着换
            }
        }
        stopAiMatch(); // 换档不保留对局中的 AI
        lastAiMode = null; // 档位变了,旧 AI 配置作废
        lastAiValues = null;
        if (lattView != null) {
            remeasureBoard();
        }
    }

    // 棋盘占位:逐轴比较棋盘尺寸与可用上限(由 post 后传入),装得下的轴收缩居中并关滚动,装不下的轴铺满并开滚动
    private void applyBoardLayout(int maxW, int maxH) {
        if (lattView == null) {
            return;
        }
        var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
        int boardW = cellSize * size + boardPad * 2;
        int boardH = cellSize * size + boardPad * 2;
        boolean canScrollH = scrollBoard && (int32Mode || boardW > maxW);
        boolean canScrollV = scrollBoard && (int32Mode || boardH > maxH);
        lattView.setHorizontalScrollEnabled(canScrollH);
        lattView.setVerticalScrollEnabled(canScrollV);

        params.setMargins(dp2px(8), dp2px(8), dp2px(8), dp2px(8));
        params.width = canScrollH ? -1 : boardW;
        params.height = canScrollV ? -1 : boardH;
        int gravityX = canScrollH ? Gravity.NO_GRAVITY : Gravity.CENTER_HORIZONTAL;
        int gravityY = canScrollV ? Gravity.NO_GRAVITY : Gravity.CENTER_VERTICAL;
        params.gravity = gravityX | gravityY;
        if (int32Mode) {
            lattView.setPadding(0, 0, 0, 0);
            lattView.setBackground(null); // Int32 无边框
        } else {
            // 内边距让格子区与描边带隔开,不然格子底色会把贴边的描边盖掉
            lattView.setPadding(boardPad, boardPad, boardPad, boardPad);
            lattView.setBackground(new BoardBorderDrawable(myContext()));
        }
        lattView.setLayoutParams(params);
    }

    // 初始化 AI 控制器
    private void initAiController() {
        controller = new AiMatchController<>(buildAiGame());
        controller.setScheduler(new AiMatchController.Scheduler() {
            @Override
            public void postDelayed(Runnable action, long delayMillis) {
                ui.postDelayed(action, delayMillis);
            }

            @Override
            public void removeCallbacks(Runnable action) {
                ui.removeCallbacks(action);
            }
        });
        controller.setListener(new AiMatchController.Listener() {
            @Override
            public void onMatchStarted(AiMatchMode mode) {
            }

            @Override
            public void onThinking(int player, String aiName) {
            }

            @Override
            public void onMoveApplied(int player, String aiName) {
                // AI 落子:帧回调平滑跟随到落点
                if (hasLast) {
                    followCol = lastCol;
                    followRow = lastRow;
                    hasFollowTarget = true;
                    followEnabled = true;
                    scheduleFollow();
                }
            }

            @Override
            public void onMatchFinished() {
                aiRunning = false;
            }

            @Override
            public void onError(Throwable error) {
                postText("AI 出错: " + error);
                aiRunning = false;
            }
        });
    }

    // ===== 对局流程 =====

    // 开始一局(带档位:有限盘路数或 Int32 大盘);进对局页后 onEnter 施加
    private void startGame(GameConfig config) {
        pendingConfig = config;
        if (!inSubUiPage()) {
            enterSubUiPage(gameScreen); // 先进对局子页,onEnter 里施加档位
        } else {
            applyPendingConfig(); // 已在对局页,直接施加
        }
    }

    // onEnter 施加开始档位:Int32 有存档续档(重开可观察),否则(含全部有限盘)新局
    private void applyPendingConfig() {
        var config = pendingConfig;
        if (config == null) {
            return;
        }
        pendingConfig = null;
        size = config.getInt("size", FIRST_SIZE);
        scrollBoard = config.getInt("scroll", 1) != 0;
        applyPreset(config.has("int32"));
        var meta = int32Mode && store != null ? store.readMeta() : null;
        if (meta != null) {
            resumeGame(meta); // 有存档:续上
        } else {
            resetMatch(); // 新局:直接删档
        }
        if (lattView != null && cellSize > 0) {
            lattView.seek(int32Mode ? 0 : 1, int32Mode ? 0 : 1); // 窗口归位
        }
    }

    // 续档:棋盘内容在区块里,对局状态从 meta 回填;结束局只读,活局接着下
    private void resumeGame(int[] meta) {
        currentPlayer = meta[0];
        gameOver = meta[1] == 1;
        moveCount = meta[2];
        hasLast = meta[3] == 1;
        lastCol = meta[4];
        lastRow = meta[5];
        stopFollow(); // 旧局的跟随目标作废
        if (lattView != null && cellSize > 0) {
            lattView.updateAll();
        }
        postText(gameOver ? "上局已结束,仅供观察,菜单可重新开始" : "已续上上次的对局");
    }

    // 对局状态进档(仅 Int32 有存档,有限盘无存档概念)
    private void saveMeta() {
        if (int32Mode && store != null) {
            store.setMeta(currentPlayer, gameOver, moveCount, hasLast, lastCol, lastRow);
        }
    }

    // 菜单重开:AI 模式下自动让 AI 先行
    private void restartMatch() {
        resetMatch();
        if (lastAiMode != null) {
            startAiMatch(lastAiMode, lastAiValues);
            return;
        }
        postText("新棋局开始");
    }

    // 清盘(新局:直接删档)
    private void resetMatch() {
        if (int32Mode) {
            store.clear(); // 连区块文件一起清
        } else {
            board = new int[size][size];
        }
        currentPlayer = 0;
        gameOver = false;
        moveCount = 0;
        lastCol = 0;
        lastRow = 0;
        hasLast = false;
        int32Moves.clear();
        stopFollow(); // 旧局的跟随目标作废
        saveMeta(); // 新局状态进档,回到本档续的就是这局
        if (lattView != null && cellSize > 0) { // 棋盘未完成首帧测量时不刷(格子尺寸未定)
            lattView.updateAll(); // 全屏重刷,清掉上一局的渲染
        }
    }

    // 读取格子颜色(Int32 走区块存储,有限走数组)
    private int stoneAt(int col, int row) {
        if (int32Mode) {
            return store.get(col, row);
        }
        if (col < 1 || col > size || row < 1 || row > size) {
            return EMPTY;
        }
        return board[row - 1][col - 1];
    }

    // 写入格子颜色
    private void setStone(int col, int row, int color) {
        if (int32Mode) {
            store.set(col, row, color);
        } else {
            board[row - 1][col - 1] = color;
        }
    }

    // 落子:写棋盘、判胜负、换手
    private void applyMove(int col, int row) {
        if (gameOver || stoneAt(col, row) != EMPTY) {
            return;
        }
        int color = currentPlayer == 0 ? BLACK : WHITE;
        if (hasLast) {
            update(lastCol, lastRow); // 旧末手标记刷掉
        }
        setStone(col, row, color);
        lastCol = col;
        lastRow = row;
        hasLast = true;
        if (int32Mode) {
            int32Moves.add(new int[]{col, row, color}); // 稀疏盘的落子记录,快照回放用
        }
        moveCount++;
        update(col, row);
        if (hasFive(col, row)) {
            gameOver = true;
            saveMeta(); // 结束状态进档,重开只读观察
            postText(color == BLACK ? "黑棋五连获胜" : "白棋五连获胜");
            syncKeepScreenOn(); // 对局结束,常亮收口
            return;
        }
        if (moveCount == size * size && !int32Mode) {
            gameOver = true;
            saveMeta();
            postText("棋盘已满,平局");
            syncKeepScreenOn();
            return;
        }
        currentPlayer = 1 - currentPlayer;
        saveMeta(); // 每手进档,中途退出重开可续
        syncKeepScreenOn(); // 开打/停手/换手都从这里汇合
    }

    // 从落点向四个方向查五连
    private boolean hasFive(int col, int row) {
        int color = stoneAt(col, row);
        if (color == EMPTY) {
            return false; // 空格没有"连珠"可言(否则整排空格都会被数成五连)
        }
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            int count = 1;
            int c = col + d[0];
            int r = row + d[1];
            while (stoneAt(c, r) == color) {
                count++;
                c += d[0];
                r += d[1];
            }
            c = col - d[0];
            r = row - d[1];
            while (stoneAt(c, r) == color) {
                count++;
                c -= d[0];
                r -= d[1];
            }
            if (count >= 5) {
                return true;
            }
        }
        return false;
    }

    // 通知渲染端刷新某格
    private void update(int col, int row) {
        if (lattView != null && cellSize > 0) {
            lattView.update(col, row);
        }
    }

    // ===== AI 对战 =====

    // 打开 AI 控制面板
    private void showAiPanel() {
        if (int32Mode) {
            postText("展开 Int32 模式不支持 AI");
            return;
        }
        var panel = new AiControlPanel(this, new AiConfigProvider() {
            @Override
            public List<AiOption> options() {
                return List.of(
                    AiOption.choice("level", "AI 难度", 1, GomokuAi.levelNames()),
                    AiOption.choiceIn(AiMatchMode.AI_VS_AI, "minThink", "最小思考时长", 3,
                        "1 秒", "2 秒", "3 秒", "禁用")
                );
            }

            @Override
            public void onStart(AiMatchMode mode, Map<String, String> values) {
                startAiMatch(mode, values);
            }

            @Override
            public void onStop() {
                stopAiMatch();
                lastAiMode = null; // 用户主动停 AI,重开不再自动续
                lastAiValues = null;
            }
        });
        aiPanel = panel;
        panel.setRunning(aiRunning);
        panel.show();
    }

    // 开始 AI 对决(记忆配置,重开后自动续)
    private void startAiMatch(AiMatchMode mode, Map<String, String> values) {
        lastAiMode = mode;
        lastAiValues = values;
        // 在主页启动时先切到对局子页,避免"界面在主页但对局已开始"
        if (!inSubUiPage()) {
            enterSubUiPage(gameScreen);
        }
        if (gameOver) {
            resetMatch();
        }
        var level = values.getOrDefault("level", "普通");
        // 机机对决的最小落子间隔(默认禁用),人机不受影响
        controller.stop();
        controller.setMinThinkMillis(parseMinThink(values.get("minThink")));
        aiRunning = true;
        // 人机:黑(A)由人控制、白(B)为 AI;机机:双方都是 AI
        aiA = mode == AiMatchMode.AI_VS_AI ? new GomokuAi(BLACK, level) : null;
        aiB = new GomokuAi(WHITE, level);
        controller.start(mode);
        syncKeepScreenOn(); // 机机对决开打,常亮
    }

    // 解析最小思考时长
    private static long parseMinThink(String value) {
        if (value == null) return 0L;
        return switch (value) {
            case "1 秒" -> 1000L;
            case "2 秒" -> 2000L;
            case "3 秒" -> 3000L;
            default -> 0L;
        };
    }

    // 停止 AI 对决(不忘记忆配置:菜单重开还要自动续)
    private void stopAiMatch() {
        aiRunning = false;
        aiA = null;
        aiB = null;
        controller.stop();
        syncKeepScreenOn(); // 停手/退出对局,常亮收口
    }

    // 构建 AI 框架用的对局适配器
    private AiGame<GomokuBoard, GomokuMove> buildAiGame() {
        return new AiGame<>() {
            @Override
            public GomokuBoard snapshot() {
                var state = new GomokuBoard();
                // 空盘首手参考点:有限盘落天元,Int32 落原点
                state.centerCol = int32Mode ? 0 : size / 2 + 1;
                state.centerRow = int32Mode ? 0 : size / 2 + 1;
                if (!int32Mode) {
                    state.boundMin = 1; // 有限盘给边界,AI 候选不得越界
                    state.boundMax = size;
                }
                if (int32Mode) {
                    // 稀疏大棋盘直接回放落子记录
                    for (var m : int32Moves) {
                        state.place(m[0], m[1], m[2]);
                    }
                    return state;
                }
                for (int row = 1; row <= size; row++) {
                    for (int col = 1; col <= size; col++) {
                        int color = board[row - 1][col - 1];
                        if (color != EMPTY) {
                            state.place(col, row, color);
                        }
                    }
                }
                return state;
            }

            @Override
            public boolean isAiTurn() {
                if (!aiRunning || gameOver) {
                    return false;
                }
                return (currentPlayer == 0 ? aiA : aiB) != null;
            }

            @Override
            public int currentPlayer() {
                return currentPlayer;
            }

            @Override
            public GameAi<GomokuBoard> aiOf(int player) {
                return player == 0 ? aiA : aiB;
            }

            @Override
            public void apply(GomokuMove move) {
                applyMove(move.col, move.row);
            }

            @Override
            public boolean isFinished() {
                return gameOver;
            }

            @Override
            public boolean isBusy() {
                return false;
            }
        };
    }

    // ===== 生命周期 =====

    @Override
    protected void onResume() {
        super.onResume();
        pageVisible = true;
        controller.resume();
        syncKeepScreenOn();
    }

    @Override
    protected void onPause() {
        // 退到后台暂停 AI 轮询,避免后台自弈耗电;Int32 棋盘脏块落盘
        pageVisible = false;
        controller.pause();
        stopFollow(); // 后台不跟帧
        syncKeepScreenOn(); // 离开页面立刻关掉常亮
        if (store != null) {
            store.flush();
        }
        super.onPause();
    }

    // 同步屏幕常亮:只有"机机对决正在这页上跑"才亮
    private void syncKeepScreenOn() {
        var activity = getActivity();
        if (activity == null) {
            return;
        }
        var wanted = pageVisible && aiRunning && !gameOver
            && aiA != null && aiB != null; // 双方都是 AI 才算机机对局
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

    @Override
    protected void onDestroy() {
        // 页面销毁一定解除常亮,避免把标志留在被复用的窗口上
        pageVisible = false;
        aiRunning = false;
        syncKeepScreenOn();
        choreographer.removeFrameCallback(followCallback);
        controller.dispose();
        if (aiPanel != null) {
            aiPanel.dismiss();
            aiPanel = null;
        }
        ui.removeCallbacksAndMessages(null); // 清掉控制器留在主线程的未决回调
        if (store != null) {
            store.flush(); // 存档保留,重开可续可观察(结束局只读)
            store = null;
        }
        if (lattView != null) {
            lattView.setAdapter(null);
            lattView = null;
            gameBoard = null;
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
                t.text("五子棋");
                t.textSize(30);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            home.add(Text(t -> {
                t.text("五连即胜,档位决定棋盘");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            // 开始按钮:每个按钮一种档位
            for (var config : new GameConfig[]{
                new GameConfig("9路").put("size", FIRST_SIZE).put("scroll", 0),
                new GameConfig("13路").put("size", 13),
                new GameConfig("15路").put("size", 15),
                new GameConfig("19路").put("size", 19),
                new GameConfig("Int32").put("int32", 1),
            }) {
                final var preset = config;
                home.add(Button(com.google.android.material.button.MaterialButton.class, btn -> {
                    btn.text("开始 - " + preset.label());
                    btn.onClick(v -> startGame(preset));
                }), -2, -2);
            }
        }).get();
    }

    // 游戏页:棋盘撑满
    private View buildGamePage() {
        return Frame(page -> {
            page.size(-1, -1);
            page.view(Linear(inner -> {
                inner.size(-1, -1);
                inner.vertical();
                // 棋盘(权重撑满)
                var boardHost = Frame(board -> {
                    board.size(-1, -1);
                    buildBoard(board);
                });
                inner.add(boardHost, -1, 0); // add 直接收 Component
                inner.weight(boardHost.ref(), 1); // 在线性布局代码块里给子组件设权重
            }).get(), -1, -1);
        }).get();
    }

    // 棋盘视图:每帧把当前视窗同步给区块存储(视口外的块不驻内存)
    // 静态内嵌类:HDSL 按 (Context) 反射找构造方法,非静态内嵌类会多出外层实例参数
    private static class GameBoard extends LattView {

        GomokuDemo page; // 外层页面(跟随联动用)

        GomokuStore store; // 随页面同步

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

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                page.followEnabled = false; // 用户接管,跟随让位
            } else if (action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_CANCEL) {
                page.followEnabled = true; // 松手恢复跟随
                page.scheduleFollow();
            }
            return super.onTouchEvent(event);
        }

    }

    // 棋盘(全部档位共用同一格宽:第一档 9 路不滚动居中显示,其余档位支持滚动)
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        // 自己 new:HDSL 反射创建够不着私有内嵌类
        host.view(new GameBoard(myContext()), latt -> {
            gameBoard = latt.ref();
            lattView = gameBoard;
            gameBoard.store = store;
            gameBoard.page = this;
            lattView.setAdapter(new Adapter());
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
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
            // 公共格宽只按第一档 FIRST_SIZE 适配一次,其余档位(含 Int32)都复用同一格宽
            int inset = boardPad * 2 + dp2px(16);
            int cell = Math.min((lattView.getWidth() - inset) / FIRST_SIZE,
                    (lattView.getHeight() - inset) / FIRST_SIZE);
            if (cell <= 0) {
                return;
            }
            if (cellSize != cell) {
                cellSize = cell;
                initPictures(); // 格宽没变就不重复录制素材
            }
            lattView.setDefaultWidth(cellSize);
            lattView.setDefaultHeight(cellSize);
            // post 之后父容器已测量完毕,直接取父容器宽高扣除外边距作为各轴可用上限
            var host = (android.view.View) lattView.getParent();
            int maxW = host.getWidth() - dp2px(16);
            int maxH = host.getHeight() - dp2px(16);
            applyBoardLayout(maxW, maxH);
            lattView.seek(int32Mode ? 0 : 1, int32Mode ? 0 : 1); // Int32 大盘以原点为中心,有限盘回左上角
        });
    }

    // ===== 素材 =====

    // 素材预录制:每种外观一张,单元格只摆放
    private void initPictures() {
        pictures[B_BLANK] = record(canvas -> drawGridCell(canvas, false));
        pictures[B_STAR] = record(canvas -> drawGridCell(canvas, true));
        pictures[B_BLACK] = record(canvas -> drawStoneWith(canvas, BLACK, false));
        pictures[B_WHITE] = record(canvas -> drawStoneWith(canvas, WHITE, false));
        pictures[B_BLACK_MARK] = record(canvas -> drawStoneWith(canvas, BLACK, true));
        pictures[B_WHITE_MARK] = record(canvas -> drawStoneWith(canvas, WHITE, true));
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

    // 棋盘格:木色底 + 上/左两条半线(与邻格衔接成连续棋盘线),星位加中心圆点
    private void drawGridCell(Canvas canvas, boolean star) {
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(BOARD_COLOR);
        canvas.drawRect(0, 0, cellSize, cellSize, paint);
        paint.setColor(LINE_COLOR);
        paint.setStrokeWidth(Math.max(1f, dp2px(0.6f)));
        canvas.drawLine(0, 0, cellSize, 0, paint);
        canvas.drawLine(0, 0, 0, cellSize, paint);
        if (star) {
            paint.setColor(STAR_COLOR);
            canvas.drawCircle(cellSize / 2f, cellSize / 2f, Math.max(2f, dp2px(2.5f)), paint);
        }
    }

    // 棋子格:棋盘格 + 扁平圆子 + 末手红点
    private void drawStoneWith(Canvas canvas, int color, boolean mark) {
        drawGridCell(canvas, false);
        float cx = cellSize / 2f;
        float cy = cellSize / 2f;
        float r = cellSize * 0.42f;
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color == BLACK ? BLACK_STONE : WHITE_STONE);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, dp2px(1)));
        paint.setColor(color == BLACK ? BLACK_STONE : WHITE_EDGE);
        canvas.drawCircle(cx, cy, r, paint);
        if (mark) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(MARK_COLOR);
            canvas.drawCircle(cx, cy, r * 0.25f, paint);
        }
    }

    // 是否星位(四角星 + 天元,星位线随档位换算:19/15 路在 4 线,13/9 路在 3 线)
    private boolean isStar(int col, int row) {
        int line = size >= 15 ? 4 : 3;
        int center = size / 2 + 1;
        int[] stars = {line, center, size + 1 - line};
        for (int sc : stars) {
            for (int sr : stars) {
                if (sc == col && sr == row) {
                    return true;
                }
            }
        }
        return false;
    }

    // ===== 单元格与适配器 =====

    // 单元格:只按棋盘现状摆放素材
    private class CellHolder extends LattView.LattHolder {

        @Override
        public void onDraw(Canvas canvas) {
            int col = getCol();
            int row = getRow();
            int stone = stoneAt(col, row);
            boolean last = stone != EMPTY && lastCol == col && lastRow == row;
            Picture pic;
            if (stone == BLACK) {
                pic = pictures[last ? B_BLACK_MARK : B_BLACK];
            } else if (stone == WHITE) {
                pic = pictures[last ? B_WHITE_MARK : B_WHITE];
            } else {
                pic = pictures[!int32Mode && isStar(col, row) ? B_STAR : B_BLANK];
            }
            if (pic != null) {
                canvas.drawPicture(pic);
            }
        }

        @Override
        public void onClick() {
            if (gameOver) {
                return;
            }
            if ((currentPlayer == 0 ? aiA : aiB) != null) {
                return; // AI 回合,忽略人类落子
            }
            hasFollowTarget = false; // 人类自己落的子,不需要跟
            applyMove(getCol(), getRow());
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
            return int32Mode ? Integer.MAX_VALUE : size;
        }

        @Override
        public int getBottomBound() {
            return int32Mode ? Integer.MAX_VALUE : size;
        }

    }

}
