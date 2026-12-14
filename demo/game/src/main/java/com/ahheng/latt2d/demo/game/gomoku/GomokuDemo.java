package com.ahheng.latt2d.demo.game.gomoku;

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

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.ai.AiConfigProvider;
import com.ahheng.latt2d.demo.ai.AiControlPanel;
import com.ahheng.latt2d.demo.ai.AiGame;
import com.ahheng.latt2d.demo.ai.AiMatchController;
import com.ahheng.latt2d.demo.ai.AiMatchMode;
import com.ahheng.latt2d.demo.ai.AiMenu;
import com.ahheng.latt2d.demo.ai.AiOption;
import com.ahheng.latt2d.demo.ai.GameAi;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuAi;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuBoard;
import com.ahheng.latt2d.demo.game.gomoku.ai.GomokuMove;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

// 五子棋 Demo(自 tile2d 移植重做):15 路标准棋盘,素材预录制与静态摆放
// 人机/机机对战走通用 AI 框架,AI 是重做的窗口分评估 + 负极大搜索,档位选难度
public class GomokuDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int SIZE = GomokuBoard.SIZE;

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
    private final int[][] board = new int[SIZE][SIZE]; // [row-1][col-1]
    private int currentPlayer; // 当前回合:0 黑,1 白(黑先)
    private boolean gameOver;
    private int moveCount; // 已落子数
    private int lastCol; // 末手标记(0 表示无)
    private int lastRow;

    // AI 对战
    private AiMatchController<GomokuBoard, GomokuMove> controller;
    private GameAi<GomokuBoard> aiA; // 黑方 AI(null 表示人类)
    private GameAi<GomokuBoard> aiB; // 白方 AI
    private boolean aiRunning;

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

    // 展开 Int32
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(1, 1, SIZE, SIZE); // 勾选后边界扩到完整 int32
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板
    // 快速旅行:只认 Int32 大盘,有限模式 getRenderer 返回 null 整体不生效
    private final TravellerMenuItem travellerMenuItem = new TravellerMenuItem(new TravellerMenuItem.Target() {
        @Override
        public int getLeftBound() {
            return int32MenuItem.getLeftBound();
        }

        @Override
        public int getTopBound() {
            return int32MenuItem.getTopBound();
        }

        @Override
        public int getRightBound() {
            return int32MenuItem.getRightBound();
        }

        @Override
        public int getBottomBound() {
            return int32MenuItem.getBottomBound();
        }

        @Override
        public AndroidViewRenderer getRenderer() {
            return int32Mode ? lattView : null;
        }
    });
    private boolean int32Mode; // 是否展开 Int32
    private GomokuStore store; // Int32 棋盘存储(区块落盘),有限模式为 null

    // 素材:每种外观一张
    private final Picture[] pictures = new Picture[6];

    // 对局子页:返回键/Toolbar 关闭,退出停掉 AI 对战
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
            stopAiMatch();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("五子棋");
        registerMenus();
        // 棋盘完全显示在屏幕内(距边缘 8dp),格子尺寸由屏幕均分
        cellSize = (Math.min(getScreenWidth(), getScreenHeight()) - dp2px(16)) / SIZE;
        boardPad = dp2px(1.5f); // 与边框描边同宽
        initPictures();
        homePage = buildHomePage();
        setContentView(homePage); // 主页是本体,对局进子页栈
        initAiController();
    }

    // 注册菜单
    private void registerMenus() {
        addMenuItem(new BaseMenuItem("重新开始", false, this::restartMatch));
        addMenuItem(new AiMenu(this::showAiPanel));
        addMenuItem(int32MenuItem);
        int32MenuItem.setAction(() -> toggleInt32(int32MenuItem.isChecked()));
        addMenuItem(travellerMenuItem);
        addMenuItem(debugMenuItem);
        debugMenuItem.setAction(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
    }

    // 切换展开 Int32:模式切换即重开,棋盘存储随模式重建
    private void toggleInt32(boolean on) {
        if (on == int32Mode) {
            return;
        }
        int32Mode = on;
        if (on) {
            store = new GomokuStore(new File(myContext().getFilesDir(), "gomoku_int32"));
        } else if (store != null) {
            store.clear(); // 区块文件一并清掉
            store = null;
        }
        if (gameBoard != null) {
            gameBoard.store = store; // 视窗同步的目标跟着换
        }
        stopAiMatch(); // 展开 Int32 不支持 AI
        resetMatch();
        if (lattView != null) {
            applyBoardLayout();
            lattView.setHorizontalScrollEnabled(on); // Int32 大盘要能拖动视窗
            lattView.setVerticalScrollEnabled(on);
            lattView.seek(on ? 0 : 1, on ? 0 : 1); // Int32 大盘以原点为中心
        }
        postText(on ? "展开 Int32" : "有限棋盘");
    }

    // 棋盘占位:有限模式固定尺寸居中留边,Int32 大盘铺满全屏
    private void applyBoardLayout() {
        if (lattView == null) {
            return;
        }
        var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
        if (int32Mode) {
            params.width = -1;
            params.height = -1;
            params.gravity = Gravity.NO_GRAVITY;
            params.setMargins(0, 0, 0, 0);
            lattView.setPadding(0, 0, 0, 0);
            lattView.setBackground(null); // 大盘无边框
        } else {
            // 内边距让格子区与描边带隔开,不然格子底色会把贴边的描边盖掉
            params.width = (cellSize * SIZE) + boardPad * 2;
            params.height = (cellSize * SIZE) + boardPad * 2;
            params.gravity = Gravity.CENTER;
            params.setMargins(dp2px(8), dp2px(8), dp2px(8), dp2px(8));
            lattView.setPadding(boardPad, boardPad, boardPad, boardPad);
            lattView.setBackground(new BoardBorderDrawable(myContext())); // 边框即棋盘边界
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

    // 进入对局子页(已分胜负的重开,没下完的续下)
    private void startGame() {
        if (!inSubscreen()) {
            enterSubscreen(gameScreen);
        }
        if (gameOver) {
            resetMatch();
        }
    }

    // 菜单重开(清空当前局面)
    private void restartMatch() {
        resetMatch();
        postText("新棋局开始");
    }

    // 清盘
    private void resetMatch() {
        if (int32Mode) {
            store.clear(); // 连区块文件一起清
        } else {
            for (int[] row : board) {
                Arrays.fill(row, EMPTY);
            }
        }
        currentPlayer = 0;
        gameOver = false;
        moveCount = 0;
        lastCol = 0;
        lastRow = 0;
        if (lattView != null) {
            lattView.updateAll(); // 全屏重刷,清掉上一局的渲染
        }
    }

    // 读取格子颜色(Int32 走区块存储,有限走数组)
    private int stoneAt(int col, int row) {
        if (int32Mode) {
            return store.get(col, row);
        }
        if (col < 1 || col > SIZE || row < 1 || row > SIZE) {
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
        if (lastCol != 0) {
            update(lastCol, lastRow); // 旧末手标记刷掉
        }
        setStone(col, row, color);
        lastCol = col;
        lastRow = row;
        moveCount++;
        update(col, row);
        if (hasFive(col, row)) {
            gameOver = true;
            postText(color == BLACK ? "黑棋五连获胜" : "白棋五连获胜");
            syncKeepScreenOn(); // 对局结束,常亮收口
            return;
        }
        if (moveCount == SIZE * SIZE && !int32Mode) {
            gameOver = true;
            postText("棋盘已满,平局");
            syncKeepScreenOn();
            return;
        }
        currentPlayer = 1 - currentPlayer;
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
        if (lattView != null) {
            lattView.update(col, row);
        }
    }

    // ===== AI 对战 =====

    // 打开 AI 控制面板
    private void showAiPanel() {
        if (int32Mode) {
            postText("展开 Int32 不支持 AI");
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
            }
        });
        panel.setRunning(aiRunning);
        panel.show();
    }

    // 开始 AI 对决
    private void startAiMatch(AiMatchMode mode, Map<String, String> values) {
        // 在主页启动时先切到对局子页,避免"界面在主页但对局已开始"
        if (!inSubscreen()) {
            enterSubscreen(gameScreen);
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

    // 停止 AI 对决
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
                for (int row = 1; row <= SIZE; row++) {
                    for (int col = 1; col <= SIZE; col++) {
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
        controller.dispose();
        if (store != null) {
            store.flush();
            store.clear(); // Int32 对局不跨会话,区块文件直接清掉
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
                t.text("十五路棋盘,五连即胜");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            home.add(Button(com.google.android.material.button.MaterialButton.class, btn -> {
                btn.text("开始游戏");
                btn.onClick(v -> startGame());
            }), -2, -2);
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

    }

    // 棋盘(有限模式完全显示在屏幕内、距边缘 8dp、整体居中;Int32 大盘铺满)
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        // 自己 new:HDSL 反射创建够不着私有内嵌类
        host.view(new GameBoard(myContext()), latt -> {
            gameBoard = latt.ref();
            lattView = gameBoard;
            gameBoard.store = store;
            lattView.setAdapter(new Adapter());
            lattView.setDefaultWidth(cellSize); // 默认尺寸即格子尺寸(测量模式 NONE)
            lattView.setDefaultHeight(cellSize);
            applyBoardLayout(); // 占位/边框随模式
            lattView.setHorizontalScrollEnabled(int32Mode);
            lattView.setVerticalScrollEnabled(int32Mode);
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattView.seek(int32Mode ? 0 : 1, int32Mode ? 0 : 1); // Int32 大盘以原点为中心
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

    // 是否星位(天元 + 四角星,1 起算的 15 路坐标)
    private boolean isStar(int col, int row) {
        int[] stars = {4, 8, 12};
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
            return int32MenuItem.getLeftBound();
        }

        @Override
        public int getTopBound() {
            return int32MenuItem.getTopBound();
        }

        @Override
        public int getRightBound() {
            return int32MenuItem.getRightBound();
        }

        @Override
        public int getBottomBound() {
            return int32MenuItem.getBottomBound();
        }

    }

}
