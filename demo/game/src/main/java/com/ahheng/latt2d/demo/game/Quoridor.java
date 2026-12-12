package com.ahheng.latt2d.demo.game;

import android.Manifest;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.ai.AiConfigProvider;
import com.ahheng.latt2d.demo.ai.AiControlPanel;
import com.ahheng.latt2d.demo.ai.AiGame;
import com.ahheng.latt2d.demo.ai.AiMatchController;
import com.ahheng.latt2d.demo.ai.GameAi;
import com.ahheng.latt2d.demo.game.ai.QuoridorAi;
import com.ahheng.latt2d.demo.game.ai.QuoridorBoard;
import com.ahheng.latt2d.demo.game.ai.QuoridorMove;
import com.ahheng.latt2d.demo.ai.AiMatchMode;
import com.ahheng.latt2d.demo.ai.AiMenu;
import com.ahheng.latt2d.demo.ai.AiOption;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.canvas.LattView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// 步步为营
public class Quoridor extends UiPage implements HDSL, UiMod, MResMod {

    // ===== 常量 =====

    private static final int MAP_WIDTH = 9; // 地图宽度(不算间隔)
    private static final int MAP_HEIGHT = 9; // 地图高度(不算间隔)
    private static final int BOARD_COUNT = 10; // 双方的最大可用板子数

    private static final int COLOR_A = 0xFF1E88E5; // 玩家 A 配色
    private static final int COLOR_B = 0xFFFB8C00; // 玩家 B 配色
    private static final String LABEL_A = "甲"; // 玩家 A 标注
    private static final String LABEL_B = "乙"; // 玩家 B 标注

    // 视觉比例(相对单元格尺寸)
    private static final float WALL_THICK_RATIO = 0.16f; // 挡板总厚度
    private static final float WALL_TIP_TRIM_RATIO = 0.14f; // 圆角端内缩,接缝处留缝
    private static final float PAWN_INNER_RATIO = 0.20f; // 棋子本体半径
    private static final float PAWN_OUTER_RATIO = 0.30f; // 棋子外圈半径
    private static final float PAWN_RING_RATIO = 0.03f; // 外圈线宽
    private static final float PAWN_TEXT_RATIO = 0.24f; // 标注字号
    private static final int GHOST_ALPHA_FILL = 0x3A; // 残影本体透明度
    private static final int GHOST_ALPHA_RING = 0x5C; // 残影外圈透明度

    // 单元格四边
    private static final int EDGE_TOP = 0;
    private static final int EDGE_RIGHT = 1;
    private static final int EDGE_BOTTOM = 2;
    private static final int EDGE_LEFT = 3;

    // 方向
    private static final int DIR_UP = 0;
    private static final int DIR_RIGHT = 1;
    private static final int DIR_DOWN = 2;
    private static final int DIR_LEFT = 3;

    // 单元格内容
    private static final int CELL_BLANK = 0; // 空白
    private static final int CELL_PLAYER_A = 1; // 玩家 A
    private static final int CELL_PLAYER_B = 2; // 玩家 B

    // ===== 数据模型 =====

    // 玩家(或 AI)实体
    public static class Player {

        public int col; // 当前逻辑列
        public int row; // 当前逻辑行
        public int boardCount; // 剩余可用板子数量

    }

    // 挡板:横挡占 col、col+1 两格且封住 row 与 row+1 之间;竖挡反之
    private static final class Wall {

        final boolean horizontal; // 横挡封上下,竖挡封左右
        final int col; // 起点列
        final int row; // 起点行
        final int color; // 0 玩家 A,1 玩家 B

        Wall(boolean horizontal, int col, int row, int color) {
            this.horizontal = horizontal;
            this.col = col;
            this.row = row;
            this.color = color;
        }

    }

    // 玩家动作(用于悔棋)
    private static final class Action {

        static final int TYPE_MOVE = 0; // 移动
        static final int TYPE_WALL = 1; // 放板

        final int type; // 动作类型
        final int player; // 执行者:0 A,1 B
        final int fromCol; // 移动前
        final int fromRow;
        final int toCol; // 移动后
        final int toRow;
        final Wall wall; // 放置的挡板(移动为 null)
        final int prevBoardCount; // 放板前的板数

        Action(int type, int player, int fromCol, int fromRow, int toCol, int toRow,
               Wall wall, int prevBoardCount) {
            this.type = type;
            this.player = player;
            this.fromCol = fromCol;
            this.fromRow = fromRow;
            this.toCol = toCol;
            this.toRow = toRow;
            this.wall = wall;
            this.prevBoardCount = prevBoardCount;
        }

    }

    // ===== 字段 =====

    // 渲染
    private LattView lattView; // 棋盘
    private int cellSize; // 单元格尺寸
    private int padding; // 棋盘内边距
    private Picture blankPicture; // 空白单元格
    private Picture playerAPicture; // 玩家 A 棋子
    private Picture playerBPicture; // 玩家 B 棋子
    private Picture ghostAPicture; // 玩家 A 上一步的半透明残影
    private Picture ghostBPicture; // 玩家 B 上一步的半透明残影
    private int lastACol; // 玩家 A 上一步所在格(0 表示没有)
    private int lastARow;
    private int lastBCol; // 玩家 B 上一步所在格(0 表示没有)
    private int lastBRow;
    private Picture wallAPicture; // 玩家 A 挡板片段
    private Picture wallBPicture; // 玩家 B 挡板片段

    // 对局
    private Player playerA; // 先手玩家(或 AI)
    private Player playerB; // 后手玩家(或 AI)
    private final List<Wall> walls = new ArrayList<>(); // 已放置的挡板
    private int currentPlayer; // 当前回合:0 A,1 B(先手 A)
    private boolean gameOver; // 是否已分胜负
    private final boolean[][] moveTargets = new boolean[MAP_WIDTH + 2][MAP_HEIGHT + 2]; // 可走格
    private final ActionManager actionManager = new ActionManager();

    // 摆放
    private boolean aiRunning; // AI 对战中
    private GameAi<QuoridorBoard> aiA; // 玩家 A 的 AI
    private GameAi<QuoridorBoard> aiB; // 玩家 B 的 AI
    private AiMatchController<QuoridorBoard, QuoridorMove> controller; // AI 对战控制器

    private boolean restartPending; // 返回主页时对局还没结束,下次开始要重开
    private boolean pageVisible; // 页面是否可见(onResume 与 onPause 维护)
    private boolean keepScreenOn; // 窗口当前是否已加常亮标志
    private boolean placing; // 是否处于摆放模式
    private Wall pending; // 待放置的挡板
    private PlacementOverlay overlay; // 摆放覆盖层
    private LinearLayout buttonBar; // 三个按钮的容器
    private FloatingActionButton cancelButton; // 取消
    private FloatingActionButton rotateButton; // 旋转
    private FloatingActionButton confirmButton; // 确定

    // 页面
    private View homePage; // 游戏主页
    private View gamePage; // 游戏布局
    private MaterialButton aButton; // 玩家 A 放板开关
    private MaterialButton bButton; // 玩家 B 放板开关

    // 截图
    private Bitmap pendingShot; // 待保存的截图
    private boolean screenshotMode; // 截图中(不画选择框)
    private ActivityResultLauncher<String> permissionLauncher; // 存储权限申请

    // ===== 生命周期 =====

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("步步为营");
        registerMenus();
        registerPermissionLauncher();
        computeCellSize();
        initPlayers();
        initPictures();
        homePage = buildHomePage();
        gamePage = buildGamePage();
        setContentView(Frame(root -> {
            root.size(-1, -1);
            root.view(homePage, -1, -1);
            root.view(gamePage, -1, -1);
            gamePage.setVisibility(View.GONE); // 游戏布局默认隐藏
        }).get());
        initAiController();
    }

    // 初始化 AI 控制器
    private void initAiController() {
        controller = new AiMatchController<>(buildAiGame());
        controller.setScheduler(new AiMatchController.Scheduler() {
            @Override
            public void postDelayed(Runnable action, long delayMillis) {
                if (overlay != null) {
                    overlay.postDelayed(action, delayMillis);
                }
            }

            @Override
            public void removeCallbacks(Runnable action) {
                if (overlay != null) overlay.removeCallbacks(action);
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
                refreshTurn();
            }

            @Override
            public void onError(Throwable error) {
                postText("AI 出错: " + error);
                aiRunning = false;
                refreshTurn();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        pageVisible = true;
        if (controller != null) controller.resume();
        syncKeepScreenOn();
    }

    @Override
    protected void onPause() {
        pageVisible = false;
        if (controller != null) controller.pause();
        syncKeepScreenOn(); // 离开页面立刻关掉常亮
        super.onPause();
    }

    // 同步屏幕常亮:只有"机机对决正在这页上跑"才亮
    // 离开页面、对局结束、回到主页都会把条件打掉,所以统一在这里判断
    private void syncKeepScreenOn() {
        var activity = getActivity();
        if (activity == null) return;
        var wanted = pageVisible && aiRunning && !gameOver
            && aiA != null && aiB != null; // 双方都是 AI 才算机机对局
        if (wanted == keepScreenOn) return; // 没变化,不动窗口标志
        if (wanted) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        keepScreenOn = wanted;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_STATE, serialize());
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState == null) return;
        var data = savedInstanceState.getString(KEY_STATE);
        if (data != null) deserialize(data);
    }

    @Override
    protected void onDestroy() {
        // 页面销毁一定解除常亮,避免把标志留在被复用的窗口上
        pageVisible = false;
        aiRunning = false;
        syncKeepScreenOn();
        if (controller != null) {
            controller.dispose();
            controller = null;
        }
        aiA = null;
        aiB = null;
        exitPlacement();
        if (lattView != null) {
            lattView.cancelAnimator();
            lattView.setAdapter(null);
            lattView = null;
        }
        overlay = null;
        homePage = null;
        gamePage = null;
        aButton = null;
        bButton = null;
        buttonBar = null;
        cancelButton = null;
        rotateButton = null;
        confirmButton = null;
        blankPicture = null;
        playerAPicture = null;
        playerBPicture = null;
        ghostAPicture = null;
        ghostBPicture = null;
        wallAPicture = null;
        wallBPicture = null;
        pendingShot = null;
        super.onDestroy();
    }

    // ===== 状态序列化 =====

    private static final String KEY_STATE = "quoridor_state"; // Bundle 键

    // 序列化为 JSON
    private String serialize() {
        try {
            var root = new JSONObject();
            root.put("turn", currentPlayer);
            root.put("over", gameOver);
            root.put("started", gamePage != null && gamePage.getVisibility() == View.VISIBLE);
            root.put("restart", restartPending);
            root.put("placing", placing);
            root.put("a", playerJson(playerA));
            root.put("b", playerJson(playerB));
            // 上一步残影:旋转屏幕后要还原,否则标识会突然消失
            root.put("ghostA", lastACol + "," + lastARow);
            root.put("ghostB", lastBCol + "," + lastBRow);
            var wallArray = new JSONArray();
            for (var wall : walls) {
                wallArray.put(wallJson(wall));
            }
            root.put("walls", wallArray);
            root.put("pending", pending == null ? JSONObject.NULL : wallJson(pending));
            var history = new JSONArray();
            for (var action : actionManager.history()) {
                var item = new JSONObject();
                item.put("type", action.type);
                item.put("player", action.player);
                item.put("fromCol", action.fromCol);
                item.put("fromRow", action.fromRow);
                item.put("toCol", action.toCol);
                item.put("toRow", action.toRow);
                item.put("wall", action.wall == null ? -1 : walls.indexOf(action.wall));
                item.put("prevCount", action.prevBoardCount);
                history.put(item);
            }
            root.put("history", history);
            return root.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    // 从 JSON 恢复
    private void deserialize(String data) {
        try {
            var root = new JSONObject(data);
            currentPlayer = root.optInt("turn", 0);
            gameOver = root.optBoolean("over");
            var started = root.optBoolean("started");
            restartPending = root.optBoolean("restart");
            placing = root.optBoolean("placing");
            readPlayer(root.optJSONObject("a"), playerA, MAP_HEIGHT);
            readPlayer(root.optJSONObject("b"), playerB, 1);
            readGhost(root.optString("ghostA"), true);
            readGhost(root.optString("ghostB"), false);
            walls.clear();
            var wallArray = root.optJSONArray("walls");
            if (wallArray != null) {
                for (var i = 0; i < wallArray.length(); i++) {
                    var item = wallArray.optJSONObject(i);
                    if (item != null) walls.add(wallFrom(item));
                }
            }
            pending = null;
            var pendingItem = root.optJSONObject("pending");
            if (pendingItem != null) pending = wallFrom(pendingItem);
            var actions = new ArrayList<Action>();
            var history = root.optJSONArray("history");
            if (history != null) {
                for (var i = 0; i < history.length(); i++) {
                    var item = history.optJSONObject(i);
                    if (item == null) continue;
                    var index = item.optInt("wall", -1);
                    var wall = index >= 0 && index < walls.size() ? walls.get(index) : null;
                    actions.add(new Action(item.optInt("type", 0), item.optInt("player", 0),
                        item.optInt("fromCol", 0), item.optInt("fromRow", 0),
                        item.optInt("toCol", 0), item.optInt("toRow", 0),
                        wall, item.optInt("prevCount", 0)));
                }
            }
            actionManager.restore(actions);
            if (!started) return;
            startGame();
            if (placing && pending != null && overlay != null) {
                overlay.post(() -> {
                    if (overlay == null || pending == null) return;
                    overlay.setVisibility(View.VISIBLE);
                    overlay.invalidate();
                    updateButtons();
                });
            }
        } catch (JSONException e) {
            postText("对局状态恢复失败");
        }
    }

    // 玩家 -> JSON
    private static JSONObject playerJson(Player player) {
        var item = new JSONObject();
        try {
            item.put("col", player.col);
            item.put("row", player.row);
            item.put("boardCount", player.boardCount);
        } catch (JSONException ignored) {
        }
        return item;
    }

    // JSON -> 玩家
    private static void readPlayer(JSONObject item, Player player, int defaultRow) {
        if (item == null) return;
        player.col = item.optInt("col", (MAP_WIDTH + 1) / 2);
        player.row = item.optInt("row", defaultRow);
        player.boardCount = item.optInt("boardCount", BOARD_COUNT);
    }

    // 读取残影坐标("col,row",空或非法则不显示)
    private void readGhost(String value, boolean isA) {
        var col = 0;
        var row = 0;
        if (value != null && value.indexOf(',') > 0) {
            try {
                var parts = value.split(",");
                col = Integer.parseInt(parts[0].trim());
                row = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException ignored) {
                col = 0;
                row = 0;
            }
        }
        if (!onBoard(col, row)) {
            col = 0;
            row = 0;
        }
        if (isA) {
            lastACol = col;
            lastARow = row;
        } else {
            lastBCol = col;
            lastBRow = row;
        }
    }

    // 挡板 -> JSON
    private static JSONObject wallJson(Wall wall) {
        var item = new JSONObject();
        try {
            item.put("h", wall.horizontal);
            item.put("col", wall.col);
            item.put("row", wall.row);
            item.put("color", wall.color);
        } catch (JSONException ignored) {
        }
        return item;
    }

    // JSON -> 挡板
    private static Wall wallFrom(JSONObject item) {
        return new Wall(item.optBoolean("h"), item.optInt("col", 1),
            item.optInt("row", 1), item.optInt("color", 0));
    }

    // ===== 初始化 =====

    // 按屏幕计算单元格尺寸
    private void computeCellSize() {
        padding = dp2px(8); // 棋盘内边距
        var margin = dp2px(8); // 棋盘外边距
        var screenMin = Math.min(getScreenWidth(), getScreenHeight());
        var minCellSize = dp2px(38); // 最小单元格尺寸
        var mapRectSize = screenMin - (margin * 2) - (padding * 2); // 单元格可用区域
        var minMapSize = Math.min(MAP_WIDTH, MAP_HEIGHT); // 游戏逻辑地图最小大小
        cellSize = Math.max(minCellSize, mapRectSize / minMapSize); // 平铺均分,放不下时靠引擎滚动
    }

    // 初始化玩家位置
    private void initPlayers() {
        playerA = new Player();
        playerA.col = (MAP_WIDTH + 1) / 2;
        playerA.row = MAP_HEIGHT;
        playerA.boardCount = BOARD_COUNT;
        playerB = new Player();
        playerB.col = (MAP_WIDTH + 1) / 2;
        playerB.row = 1;
        playerB.boardCount = BOARD_COUNT;
    }

    // 清掉上一步残影(开新局、悔棋之后都要清)
    private void clearGhosts() {
        lastACol = 0;
        lastARow = 0;
        lastBCol = 0;
        lastBRow = 0;
    }

    // 预录制:两个玩家、空单元格、两种颜色的挡板片段、两种残影
    private void initPictures() {
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 录制用画笔
        blankPicture = record(canvas -> drawBlankCell(canvas, paint));
        playerAPicture = record(canvas -> drawPlayer(canvas, paint, COLOR_A, LABEL_A));
        playerBPicture = record(canvas -> drawPlayer(canvas, paint, COLOR_B, LABEL_B));
        ghostAPicture = record(canvas -> drawGhost(canvas, paint, COLOR_A));
        ghostBPicture = record(canvas -> drawGhost(canvas, paint, COLOR_B));
        wallAPicture = record(canvas -> drawWallPiece(canvas, paint, COLOR_A));
        wallBPicture = record(canvas -> drawWallPiece(canvas, paint, COLOR_B));
    }

    // 页面菜单
    private void registerMenus() {
        addMenuItem(new BaseMenuItem("悔棋", false, actionManager::undo));
        addMenuItem(new BaseMenuItem("保存截图", false, this::saveScreenshot));
        addMenuItem(new AiMenu(this::showAiPanel));
    }

    // ===== AI 对决 =====

    // 打开 AI 控制中枢
    private void showAiPanel() {
        var panel = new AiControlPanel(this, new AiConfigProvider() {
            @Override
            public List<AiOption> options() {
                return buildAiOptions();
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

    // 本游戏支持的 AI 配置项
    private List<AiOption> buildAiOptions() {
        return List.of(
            AiOption.choice("level", "AI 难度", 1, QuoridorAi.levelNames()),
            AiOption.choiceIn(AiMatchMode.AI_VS_AI, "minThink", "最小思考时长", 1,
                "1 秒", "2 秒", "3 秒", "禁用")
        );
    }

    // 开始 AI 对决
    private void startAiMatch(AiMatchMode mode, Map<String, String> values) {
        // 在主页启动时先切到游戏界面,避免"界面在主页但对局已开始"
        if (homePage != null) homePage.setVisibility(View.GONE);
        if (gamePage != null) gamePage.setVisibility(View.VISIBLE);
        // 已分胜负、或上次从没打完的主页返回,都重开一局
        if (gameOver || restartPending) resetMatch();
        var level = values.getOrDefault("level", "普通");
        var minThink = parseMinThink(values.get("minThink"));
        // 停止上一场,避免重复启动
        if (controller != null) {
            controller.stop();
            controller.setMinThinkMillis(minThink);
        }
        aiRunning = true;
        // 人机:A 由人控制、B 为 AI;机机:双方都是 AI
        aiA = mode == AiMatchMode.AI_VS_AI ? new QuoridorAi(0, level) : null;
        aiB = new QuoridorAi(1, level);
        refreshTurn();
        controller.start(mode);
    }

    // 解析最小思考时长
    private static long parseMinThink(String value) {
        if (value == null) return 1000L;
        return switch (value) {
            case "2 秒" -> 2000L;
            case "3 秒" -> 3000L;
            case "禁用" -> 0L;
            default -> 1000L;
        };
    }

    // 停止 AI 对决
    private void stopAiMatch() {
        aiRunning = false;
        aiA = null;
        aiB = null;
        controller.stop();
        refreshTurn();
    }

    // 构建 AI 框架用的对局适配器
    private AiGame<QuoridorBoard, QuoridorMove> buildAiGame() {
        return new AiGame<>() {
            @Override
            public QuoridorBoard snapshot() {
                var board = new QuoridorBoard();
                board.aCol = playerA.col;
                board.aRow = playerA.row;
                board.aWalls = playerA.boardCount;
                board.bCol = playerB.col;
                board.bRow = playerB.row;
                board.bWalls = playerB.boardCount;
                for (var wall : walls) {
                    board.setWall(wall.horizontal, wall.col, wall.row);
                }
                return board;
            }

            @Override
            public boolean isAiTurn() {
                if (!aiRunning || gameOver) return false;
                return (currentPlayer == 0 ? aiA : aiB) != null;
            }

            @Override
            public int currentPlayer() {
                return currentPlayer;
            }

            @Override
            public GameAi<QuoridorBoard> aiOf(int player) {
                return player == 0 ? aiA : aiB;
            }

            @Override
            public void apply(QuoridorMove move) {
                if (move.isWall()) {
                    var wall = new Wall(move.horizontal, move.col, move.row, currentPlayer);
                    // AI 产生的挡板同样要过界面规则(重叠/中心重合/不封死路径)
                    if (canPlace(wall)) {
                        pending = wall;
                        commit();
                        return;
                    }
                    // 非法挡板:退化为一个合法走子,避免对局卡死
                    var fallback = firstLegalPawnMove();
                    if (fallback != null) moveTo(fallback[0], fallback[1]);
                } else {
                    moveTo(move.col, move.row);
                }
            }

            @Override
            public boolean isFinished() {
                return gameOver;
            }

            @Override
            public boolean isBusy() {
                return placing;
            }
        };
    }

    // 存储权限申请(Android 10 以下才需要)
    private void registerPermissionLauncher() {
        permissionLauncher = getActivity().registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    saveToGallery(pendingShot);
                } else {
                    saveToPrivate(pendingShot);
                }
                pendingShot = null;
            });
    }

    // ===== 规则 =====

    // 指定边上的挡板颜色(0 无,1 A 色,2 B 色)
    private int edgeColor(int col, int row, int edge) {
        for (var wall : walls) {
            if (wall.horizontal) {
                if (edge == EDGE_BOTTOM && row == wall.row
                    && (col == wall.col || col == wall.col + 1)) {
                    return wall.color + 1;
                }
                if (edge == EDGE_TOP && row == wall.row + 1
                    && (col == wall.col || col == wall.col + 1)) {
                    return wall.color + 1;
                }
            } else {
                if (edge == EDGE_RIGHT && col == wall.col
                    && (row == wall.row || row == wall.row + 1)) {
                    return wall.color + 1;
                }
                if (edge == EDGE_LEFT && col == wall.col + 1
                    && (row == wall.row || row == wall.row + 1)) {
                    return wall.color + 1;
                }
            }
        }
        return 0;
    }

    // 指定边是否位于挡板的终点(起点返回 false)
    private boolean edgeEnd(int col, int row, int edge) {
        for (var wall : walls) {
            if (wall.horizontal) {
                if (edge == EDGE_BOTTOM && row == wall.row
                    && (col == wall.col || col == wall.col + 1)) {
                    return col == wall.col + 1;
                }
                if (edge == EDGE_TOP && row == wall.row + 1
                    && (col == wall.col || col == wall.col + 1)) {
                    return col == wall.col + 1;
                }
            } else {
                if (edge == EDGE_RIGHT && col == wall.col
                    && (row == wall.row || row == wall.row + 1)) {
                    return row == wall.row + 1;
                }
                if (edge == EDGE_LEFT && col == wall.col + 1
                    && (row == wall.row || row == wall.row + 1)) {
                    return row == wall.row + 1;
                }
            }
        }
        return false;
    }

    // 单元格内容类型
    private int contentOf(int col, int row) {
        if (isPlayer(playerA, col, row)) return CELL_PLAYER_A;
        if (isPlayer(playerB, col, row)) return CELL_PLAYER_B;
        return CELL_BLANK;
    }

    // 该格是否要画残影(0 无,1 A 色,2 B 色)
    // 棋子正占着的位置不画:残影是"上一步"的痕迹,和本体重叠只会显得脏
    private int ghostOf(int col, int row) {
        if (contentOf(col, row) != CELL_BLANK) return 0;
        if (lastACol == col && lastARow == row) return 1;
        if (lastBCol == col && lastBRow == row) return 2;
        return 0;
    }

    // 判断坐标是否是某个玩家
    private boolean isPlayer(Player player, int col, int row) {
        return player != null && player.col == col && player.row == row;
    }

    // 相邻两格之间的边是否被挡板封住
    private boolean edgeBlocked(int col, int row, int dir, List<Wall> walls) {
        for (var w : walls) {
            if (w.horizontal) {
                if (dir == DIR_UP && row == w.row + 1 && (col == w.col || col == w.col + 1)) return true;
                if (dir == DIR_DOWN && row == w.row && (col == w.col || col == w.col + 1)) return true;
            } else {
                if (dir == DIR_LEFT && col == w.col + 1 && (row == w.row || row == w.row + 1)) return true;
                if (dir == DIR_RIGHT && col == w.col && (row == w.row || row == w.row + 1)) return true;
            }
        }
        return false;
    }

    // 当前玩家的合法落点:一步、跳过对方、被堵时斜跳
    private List<int[]> legalMoves(Player p, Player o) {
        var moves = new ArrayList<int[]>();
        for (var dir = 0; dir < 4; dir++) {
            var nc = p.col + dx(dir);
            var nr = p.row + dy(dir);
            if (!onBoard(nc, nr) || edgeBlocked(p.col, p.row, dir, walls)) continue;
            if (o.col == nc && o.row == nr) {
                // 对方占位:先试直跳
                var jc = nc + dx(dir);
                var jr = nr + dy(dir);
                if (onBoard(jc, jr) && !edgeBlocked(nc, nr, dir, walls)) {
                    moves.add(new int[]{jc, jr});
                } else {
                    // 直跳被挡:向两侧斜跳
                    for (var side = 0; side < 4; side++) {
                        if (side == dir || side == opposite(dir)) continue;
                        var sc = nc + dx(side);
                        var sr = nr + dy(side);
                        if (onBoard(sc, sr) && !edgeBlocked(nc, nr, side, walls)
                            && !(o.col == sc && o.row == sr)) {
                            moves.add(new int[]{sc, sr});
                        }
                    }
                }
            } else {
                moves.add(new int[]{nc, nr});
            }
        }
        return moves;
    }

    // 玩家能否走到目标整行(广度优先)
    private boolean hasPath(Player player, int goalRow, List<Wall> walls) {
        if (player == null) return true;
        var visited = new boolean[MAP_WIDTH + 2][MAP_HEIGHT + 2];
        var queue = new ArrayDeque<int[]>();
        queue.add(new int[]{player.col, player.row});
        visited[player.col][player.row] = true;
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (cell[1] == goalRow) return true;
            for (var dir = 0; dir < 4; dir++) {
                if (edgeBlocked(cell[0], cell[1], dir, walls)) continue;
                var nc = cell[0] + dx(dir);
                var nr = cell[1] + dy(dir);
                if (!onBoard(nc, nr) || visited[nc][nr]) continue;
                visited[nc][nr] = true;
                queue.add(new int[]{nc, nr});
            }
        }
        return false;
    }

    // 几何合法性:界内、两端任意重叠、中心重合(含旋转 90 度的十字架)
    private boolean geometryLegal(Wall wall) {
        if (wall.horizontal) {
            if (wall.col < 1 || wall.col + 1 > MAP_WIDTH) return false;
            if (wall.row < 1 || wall.row >= MAP_HEIGHT) return false;
        } else {
            if (wall.row < 1 || wall.row + 1 > MAP_HEIGHT) return false;
            if (wall.col < 1 || wall.col >= MAP_WIDTH) return false;
        }
        for (var other : walls) {
            // 中心重合一律禁止:同一锚点无论方向都算十字架
            if (other.col == wall.col && other.row == wall.row) return false;
            // 同向且任意半边重叠
            if (other.horizontal == wall.horizontal) {
                if (wall.horizontal) {
                    if (other.row == wall.row && Math.abs(other.col - wall.col) < 2) return false;
                } else {
                    if (other.col == wall.col && Math.abs(other.row - wall.row) < 2) return false;
                }
            }
        }
        return true;
    }

    // 摆放规则:几何合法,且双方仍能抵达目标行
    private boolean canPlace(Wall wall) {
        if (!geometryLegal(wall)) return false;
        // 双方都必须还能抵达各自的目标行
        var trial = new ArrayList<>(walls);
        trial.add(wall);
        if (!hasPath(playerA, 1, trial)) return false;
        if (!hasPath(playerB, MAP_HEIGHT, trial)) return false;
        return true;
    }

    // ===== 回合 =====

    // 刷新回合:高亮可走格、切换可用按钮
    private void refreshTurn() {
        for (var c = 0; c < moveTargets.length; c++) {
            Arrays.fill(moveTargets[c], false);
        }
        // 只有轮到人类时才显示可走格
        var humanTurn = !gameOver && (currentPlayer == 0 ? aiA : aiB) == null;
        if (humanTurn) {
            var p = currentPlayer == 0 ? playerA : playerB;
            var o = currentPlayer == 0 ? playerB : playerA;
            for (var move : legalMoves(p, o)) {
                moveTargets[move[0]][move[1]] = true;
            }
        }
        // 每个玩家的放板按钮只在该玩家由人控制时显示
        var showA = !gameOver && aiA == null;
        var showB = !gameOver && aiB == null;
        if (aButton != null) {
            aButton.setVisibility(showA ? View.VISIBLE : View.GONE);
            aButton.setText("玩家 A 放板(" + playerA.boardCount + ")");
            aButton.setEnabled(showA && currentPlayer == 0 && playerA.boardCount > 0);
        }
        if (bButton != null) {
            bButton.setVisibility(showB ? View.VISIBLE : View.GONE);
            bButton.setText("玩家 B 放板(" + playerB.boardCount + ")");
            bButton.setEnabled(showB && currentPlayer == 1 && playerB.boardCount > 0);
        }
        if (lattView != null) lattView.updateAll();
        // 对局状态(开打/分胜负/停手)都从这里汇合,常亮也在这里收口
        syncKeepScreenOn();
    }

    // 当前玩家走到目标格
    private void moveTo(int col, int row) {
        var p = currentPlayer == 0 ? playerA : playerB;
        actionManager.pushMove(currentPlayer, p.col, p.row, col, row);
        // 记下走之前的格子,给对手和自己留一枚"上一步"残影
        if (currentPlayer == 0) {
            lastACol = p.col;
            lastARow = p.row;
        } else {
            lastBCol = p.col;
            lastBRow = p.row;
        }
        p.col = col;
        p.row = row;
        var goalRow = currentPlayer == 0 ? 1 : MAP_HEIGHT;
        if (row == goalRow) {
            postText("玩家 " + (currentPlayer == 0 ? "A" : "B") + " 获胜");
            gameOver = true;
            refreshTurn();
            return;
        }
        currentPlayer = 1 - currentPlayer;
        refreshTurn();
    }

    // ===== 摆放 =====

    // 开始摆放(重复点击会归位到棋盘中间)
    private void startPlacement(int color) {
        if (gameOver) return;
        if (isHumanLocked()) return; // AI 思考中,忽略人类操作
        if (color != currentPlayer) return; // 只轮到自己
        if ((color == 0 ? playerA : playerB).boardCount <= 0) return;
        placing = true;
        pending = centerWall(color);
        if (overlay != null) {
            overlay.setVisibility(View.VISIBLE);
            overlay.invalidate();
            updateButtons();
        }
    }

    // 取一个合法走子(AI 兜底用)
    private int[] firstLegalPawnMove() {
        var p = currentPlayer == 0 ? playerA : playerB;
        var o = currentPlayer == 0 ? playerB : playerA;
        var moves = legalMoves(p, o);
        return moves.isEmpty() ? null : moves.get(0);
    }

    // 当前回合是否由 AI 控制(此时人类操作应被忽略)
    private boolean isHumanLocked() {
        if (gameOver) return true;
        return (currentPlayer == 0 ? aiA : aiB) != null;
    }

    // 棋盘中间的挡板
    private Wall centerWall(int color) {
        return new Wall(true, (MAP_WIDTH + 1) / 2, (MAP_HEIGHT + 1) / 2, color);
    }

    // 确定摆放(检查放在这里)
    private void confirmPlacement() {
        if (pending == null) return;
        if (!canPlace(pending)) {
            postText("这里不能放板子");
            return;
        }
        commit();
    }

    // 退出摆放模式
    private void exitPlacement() {
        placing = false;
        pending = null;
        if (overlay != null) {
            overlay.setVisibility(View.GONE);
            overlay.invalidate();
            updateButtons();
        }
    }

    // 落地当前挡板
    private void commit() {
        if (pending == null) return;
        // 硬校验:任意路径(人类/AI)都不允许落地非法挡板
        if (!geometryLegal(pending)) {
            exitPlacement();
            return;
        }
        var placer = pending.color == 0 ? playerA : playerB;
        actionManager.pushWall(pending.color, pending, placer.boardCount);
        walls.add(pending);
        if (placer.boardCount > 0) placer.boardCount--;
        exitPlacement();
        currentPlayer = 1 - currentPlayer; // 换手
        refreshTurn();
    }

    // 旋转挡板方向(不做摆放校验)
    private void rotatePending() {
        if (pending == null) return;
        pending = new Wall(!pending.horizontal, pending.col, pending.row, pending.color);
        if (overlay != null) overlay.invalidate();
    }

    // 预览矩形(视图坐标系,两端按圆角内缩量与成品一致)
    private void previewRect(RectF rect) {
        var thick = cellSize * WALL_THICK_RATIO;
        var trim = cellSize * WALL_TIP_TRIM_RATIO;
        var ox = lattView.getLeft() + padding;
        var oy = lattView.getTop() + padding;
        if (pending.horizontal) {
            rect.set(ox + (pending.col - 1) * cellSize + trim, oy + pending.row * cellSize - thick / 2f,
                ox + (pending.col + 1) * cellSize - trim, oy + pending.row * cellSize + thick / 2f);
        } else {
            rect.set(ox + pending.col * cellSize - thick / 2f, oy + (pending.row - 1) * cellSize + trim,
                ox + pending.col * cellSize + thick / 2f, oy + (pending.row + 1) * cellSize - trim);
        }
    }

    // 按钮的布局参数(按钮之间留 16dp)
    private LinearLayout.LayoutParams fabParams() {
        var params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMarginStart(dp2px(8));
        params.setMarginEnd(dp2px(8));
        return params;
    }

    // 更新按钮容器:整体定位并限制在屏幕内
    private void updateButtons() {
        if (buttonBar == null) return;
        var visible = placing && pending != null;
        buttonBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;
        buttonBar.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        var w = buttonBar.getMeasuredWidth();
        var h = buttonBar.getMeasuredHeight();
        var rect = new RectF();
        previewRect(rect);
        var parent = (View) buttonBar.getParent();
        var maxX = Math.max(0, parent.getWidth() - w);
        var maxY = Math.max(0, parent.getHeight() - h);
        var x = Math.min(maxX, Math.max(0, rect.centerX() - w / 2f));
        var y = Math.min(maxY, Math.max(0, rect.top - h - dp2px(16)));
        buttonBar.setX(x);
        buttonBar.setY(y);
    }

    // 图标按钮(Material 3 浮动按钮,默认正圆、图标居中)
    private FloatingActionButton iconButton(int iconRes, View.OnClickListener listener) {
        var button = new FloatingActionButton(myContext());
        button.setImageResource(iconRes);
        // 图标固定白色,避免主题 tint 改色
        button.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        button.setSize(FloatingActionButton.SIZE_MINI); // 小号
        button.setElevation(dp2px(6));
        button.setOnClickListener(listener);
        return button;
    }

    // 摆放覆盖层:遮罩 + 半透明预览,拖动吸附
    private class PlacementOverlay extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 预览画笔
        private final RectF rect = new RectF();

        PlacementOverlay(Context context) {
            super(context);
            setVisibility(GONE);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (pending == null) return;
            paint.setStyle(Paint.Style.FILL);
            // 整个棋盘蒙上半透明黑色遮罩
            paint.setColor(0x99000000);
            canvas.drawRect(lattView.getLeft(), lattView.getTop(),
                lattView.getRight(), lattView.getBottom(), paint);
            // 预览挡板画在遮罩之上
            previewRect(rect);
            paint.setColor(pending.color == 0 ? 0x801E88E5 : 0x80FB8C00);
            canvas.drawRoundRect(rect, dp2px(3), dp2px(3), paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (pending == null) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> snapToNearest(event.getX(), event.getY());
                default -> {
                }
            }
            return true;
        }

        // 挡板中心吸附到最近的网格十字线交点
        private void snapToNearest(float x, float y) {
            var ox = lattView.getLeft() + padding;
            var oy = lattView.getTop() + padding;
            var col = Math.round((x - ox) / cellSize);
            var row = Math.round((y - oy) / cellSize);
            col = Math.max(1, Math.min(MAP_WIDTH - 1, col));
            row = Math.max(1, Math.min(MAP_HEIGHT - 1, row));
            if (pending.col != col || pending.row != row) {
                pending = new Wall(pending.horizontal, col, row, pending.color);
                invalidate();
                updateButtons();
            }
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
                t.text("步步为营");
                t.textSize(30);
                t.textColor(color(M_COLOR_ON_SURFACE));
            }), -2, -2);
            home.add(Text(t -> {
                t.text("九乘九棋盘,先抵达对边者胜");
                t.textSize(14);
                t.marginDp(8);
                t.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
            }), -2, -2);
            home.add(Button(MaterialButton.class, btn -> {
                btn.text("开始游戏");
                btn.onClick(v -> startGame());
            }), -2, -2);
        }).get();
    }

    // 游戏布局:返回 + 放板开关 + 棋盘 + 放板开关
    private View buildGamePage() {
        return Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            // 顶部:返回游戏主页(描边样式)
            pageLayout.add(Button(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btn.text("返回主页");
                btn.marginDp(8);
                btn.onClick(v -> backToHome());
            }), -1, -2);
            // 顶部:玩家 B 放板开关
            pageLayout.add(Button(MaterialButton.class, btn -> {
                bButton = btn.ref();
                btn.text("玩家 B 放板(" + playerB.boardCount + ")");
                btn.marginDp(8);
                btn.onClick(v -> startPlacement(1));
            }), -1, -2);
            pageLayout.add(Frame(gameLayout -> {
                pageLayout.weight(gameLayout, 1); // 纵向自动分配高度
                buildBoard(gameLayout);
                buildPlacementBar(gameLayout);
            }), -1, 0);
            // 底部:玩家 A 放板开关
            pageLayout.add(Button(MaterialButton.class, btn -> {
                aButton = btn.ref();
                btn.text("玩家 A 放板(" + playerA.boardCount + ")");
                btn.marginDp(8);
                btn.onClick(v -> startPlacement(0));
            }), -1, -2);
        }).get();
    }

    // 棋盘视图与覆盖层
    private void buildBoard(RefFrame<FrameLayout, ?> host) {
        host.view(LattView.class, latt -> {
            var margin = dp2px(8);
            // 外边距让视图背景不贴屏幕边缘,内边距让棋盘内容与边框留出间隙
            latt.margin(margin);
            latt.padding(padding);
            latt.size(
                (cellSize * MAP_WIDTH) + (padding * 2),
                (cellSize * MAP_HEIGHT) + (padding * 2)
            );
            // 主题描边
            latt.background(new BoardBorderDrawable(myContext()));
            lattView = latt.ref();
            // 居中
            var params = (FrameLayout.LayoutParams) lattView.getLayoutParams();
            params.gravity = Gravity.CENTER;
            // 必须先设适配器,再设用户尺寸
            lattView.setAdapter(new Adapter());
            // 逻辑坐标从 1 起算,9x9 平铺
            for (var col = 1; col <= MAP_WIDTH; col++) {
                lattView.setUserWidth(col, cellSize, LattView.DIMEN_GRAVITY_START);
            }
            for (var row = 1; row <= MAP_HEIGHT; row++) {
                lattView.setUserHeight(row, cellSize, LattView.DIMEN_GRAVITY_START);
            }
            lattView.seek(1, 1);
            // 内容不超出屏幕时禁用对应方向的滚动
            var boardWidth = (cellSize * MAP_WIDTH) + (padding * 2) + (margin * 2);
            var boardHeight = (cellSize * MAP_HEIGHT) + (padding * 2) + (margin * 2);
            lattView.setHorizontalScrollEnabled(boardWidth > getScreenWidth());
            lattView.setVerticalScrollEnabled(boardHeight > getScreenHeight());
        });
        // 摆放覆盖层(悬浮在棋盘之上,只画遮罩与预览)
        overlay = new PlacementOverlay(myContext());
        host.view(overlay, -1, -1);
    }

    // 三个浮动按钮
    private void buildPlacementBar(RefFrame<FrameLayout, ?> host) {
        cancelButton = iconButton(R.drawable.ic_cancel, v -> exitPlacement());
        rotateButton = iconButton(R.drawable.ic_rotate, v -> {
            rotatePending();
            updateButtons();
        });
        confirmButton = iconButton(R.drawable.ic_confirm, v -> confirmPlacement());
        buttonBar = new LinearLayout(myContext());
        buttonBar.setOrientation(LinearLayout.HORIZONTAL);
        buttonBar.setVisibility(View.GONE);
        buttonBar.addView(cancelButton, fabParams());
        buttonBar.addView(rotateButton, fabParams());
        buttonBar.addView(confirmButton, fabParams());
        host.view(buttonBar, -2, -2);
    }

    // 开始游戏(已分胜负、或上次是从没打完的主页返回,都重开一局)
    private void startGame() {
        if (gameOver || restartPending) resetMatch();
        if (homePage != null) homePage.setVisibility(View.GONE);
        if (gamePage != null) gamePage.setVisibility(View.VISIBLE);
        refreshTurn();
    }

    // 重开一局
    private void resetMatch() {
        stopAiMatch();
        exitPlacement();
        walls.clear();
        actionManager.clear();
        initPlayers();
        clearGhosts();
        currentPlayer = 0;
        gameOver = false;
        restartPending = false;
        refreshTurn();
    }

    // 返回游戏主页:对局未结束时记下,下次开始游戏重开
    private void backToHome() {
        stopAiMatch();
        exitPlacement();
        if (!gameOver) restartPending = true;
        if (gamePage != null) gamePage.setVisibility(View.GONE);
        if (homePage != null) homePage.setVisibility(View.VISIBLE);
    }

    // ===== 截图 =====

    // 保存截图:标题 + 配置副标题 + 游戏区域 + 页脚
    private void saveScreenshot() {
        if (lattView == null || lattView.getWidth() == 0) {
            postText("棋盘还没准备好");
            return;
        }
        var margin = dp2px(8); // 标题、副标题、棋盘、页脚共享的外边距
        var titleSize = dp2px(22);
        var subSize = dp2px(13);
        var footSize = dp2px(11);
        var titleH = dp2px(30);
        var subH = dp2px(22);
        var boardW = lattView.getWidth();
        var boardH = lattView.getHeight();
        var width = boardW + margin * 2;
        var titleTop = margin;
        var subTop = titleTop + titleH;
        var boardTop = subTop + subH + margin;
        var footTop = boardTop + boardH + margin; // 页脚上外边距
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(Paint.Align.LEFT);
        // 页脚高度用字体度量算
        paint.setTextSize(footSize);
        var footMetrics = paint.getFontMetrics();
        var footBaseline = footTop - footMetrics.ascent;
        var height = (int) Math.ceil(footBaseline + footMetrics.descent + margin);
        var bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(bitmap);
        canvas.drawColor(color(M_COLOR_SURFACE)); // 底色
        // 主标题
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(titleSize);
        paint.setColor(color(M_COLOR_ON_SURFACE));
        canvas.drawText("步步为营", margin, titleTop - paint.getFontMetrics().ascent, paint);
        // 副标题:游戏配置(最大板子数)
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(subSize);
        paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
        var subtitle = "棋盘 " + MAP_WIDTH + "×" + MAP_HEIGHT
            + " · 玩家A 板 " + BOARD_COUNT
            + " · 玩家B 板 " + BOARD_COUNT;
        canvas.drawText(subtitle, margin, subTop - paint.getFontMetrics().ascent, paint);
        // 页脚:《天方》二维网格引擎
        paint.setTextSize(footSize);
        canvas.drawText("《天方》二维网格引擎", margin, footBaseline, paint);
        // 游戏区域(含最外侧边框与外边距)
        canvas.save();
        canvas.translate(margin, boardTop);
        screenshotMode = true; // 不画选择框
        try {
            lattView.draw(canvas);
        } finally {
            screenshotMode = false;
        }
        canvas.restore();
        // 优先存相册,必要时申请权限;拒绝则存私有目录
        pendingShot = bitmap;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToGallery(bitmap);
            pendingShot = null;
        } else if (ContextCompat.checkSelfPermission(myContext(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            saveToGallery(bitmap);
            pendingShot = null;
        } else {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
    }

    // 截图文件名:格式化时间
    private static String shotName() {
        var time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        return "quoridor-" + time + ".png";
    }

    // 保存到相册 Pictures/Latt2D
    private void saveToGallery(Bitmap bitmap) {
        if (bitmap == null) return;
        var name = shotName();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + File.separator + "Latt2D");
                var uri = myContext().getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    saveToPrivate(bitmap);
                    return;
                }
                try (var out = myContext().getContentResolver().openOutputStream(uri)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                postText("截图已保存到相册 Pictures/Latt2D/" + name);
            } else {
                var dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "Latt2D");
                if (!dir.exists() && !dir.mkdirs()) {
                    saveToPrivate(bitmap);
                    return;
                }
                var file = new File(dir, name);
                try (var out = new FileOutputStream(file)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                MediaScannerConnection.scanFile(myContext(),
                    new String[]{file.getAbsolutePath()}, new String[]{"image/png"}, null);
                postText("截图已保存到相册 Pictures/Latt2D/" + name);
            }
        } catch (Exception e) {
            postText("保存相册失败,改存私有目录:" + e.getMessage());
            saveToPrivate(bitmap);
        }
    }

    // 保存到应用私有目录
    private void saveToPrivate(Bitmap bitmap) {
        if (bitmap == null) return;
        var dir = new File(myContext().getExternalFilesDir(null), "screenshots");
        if (!dir.exists() && !dir.mkdirs()) {
            postText("无法创建截图目录");
            return;
        }
        var file = new File(dir, shotName());
        try (var out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            postText("截图已保存:" + file.getAbsolutePath());
        } catch (IOException e) {
            postText("截图保存失败:" + e.getMessage());
        }
    }

    // ===== 渲染 =====

    // 单元格:自带状态,只绘制自己这一格的内容
    private class CellHolder extends LattView.LattHolder {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 画笔
        private int content; // 内容类型
        private int ghost; // 残影颜色:0 无,1 A 色,2 B 色
        private final int[] edges = new int[4]; // 四边的挡板颜色:0 无,1 A 色,2 B 色
        private final boolean[] edgeEnds = new boolean[4]; // 四边是否位于挡板终点

        // 绑定单元格状态
        void bind(int col, int row) {
            content = contentOf(col, row);
            ghost = ghostOf(col, row);
            edges[EDGE_TOP] = edgeColor(col, row, EDGE_TOP);
            edges[EDGE_RIGHT] = edgeColor(col, row, EDGE_RIGHT);
            edges[EDGE_BOTTOM] = edgeColor(col, row, EDGE_BOTTOM);
            edges[EDGE_LEFT] = edgeColor(col, row, EDGE_LEFT);
            edgeEnds[EDGE_TOP] = edgeEnd(col, row, EDGE_TOP);
            edgeEnds[EDGE_RIGHT] = edgeEnd(col, row, EDGE_RIGHT);
            edgeEnds[EDGE_BOTTOM] = edgeEnd(col, row, EDGE_BOTTOM);
            edgeEnds[EDGE_LEFT] = edgeEnd(col, row, EDGE_LEFT);
        }

        @Override
        public void onClick() {
            if (isHumanLocked()) return; // AI 思考中,忽略人类操作
            if (moveTargets[getCol()][getRow()]) {
                moveTo(getCol(), getRow()); // 可走格:落子
            }
        }

        @Override
        public void onDraw(Canvas canvas) {
            canvas.drawPicture(blankPicture); // 空白单元格(边框)
            // 可走格:虚线选择框(截图时不画)
            if (!screenshotMode && moveTargets[getCol()][getRow()]) {
                drawSelectFrame(canvas);
            }
            // 四边挡板:每种边由旋转后的片段拼出
            for (var edge = 0; edge < 4; edge++) {
                if (edges[edge] != 0) {
                    drawWall(canvas, edge, edges[edge], edgeEnds[edge]);
                }
            }
            // 上一步残影:画在棋子下面,棋子回到原位时会被盖住
            if (ghost != 0) {
                canvas.drawPicture(ghost == 1 ? ghostAPicture : ghostBPicture);
            }
            // 棋子
            if (content == CELL_PLAYER_A) {
                canvas.drawPicture(playerAPicture);
            } else if (content == CELL_PLAYER_B) {
                canvas.drawPicture(playerBPicture);
            }
        }

        // 可走格虚线框
        private void drawSelectFrame(Canvas canvas) {
            var inset = dp2px(3);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp2px(2));
            paint.setColor(COLOR_A);
            paint.setPathEffect(new DashPathEffect(new float[]{dp2px(5), dp2px(4)}, 0));
            canvas.drawRoundRect(inset, inset, cellSize - inset, cellSize - inset,
                dp2px(6), dp2px(6), paint);
            paint.setPathEffect(null);
        }

        // 某条边的挡板片段:同一张图按边与起点/终点旋转翻转
        private void drawWall(Canvas canvas, int edge, int color, boolean end) {
            var picture = color == 1 ? wallAPicture : wallBPicture;
            var save = canvas.save();
            var cx = cellSize / 2f;
            var cy = cellSize / 2f;
            switch (edge) {
                case EDGE_BOTTOM -> {
                    if (end) canvas.scale(-1, 1, cx, cy); // 水平翻转
                }
                case EDGE_TOP -> {
                    if (end) canvas.rotate(180, cx, cy); // 旋转 180
                    else canvas.scale(1, -1, cx, cy); // 垂直翻转
                }
                case EDGE_RIGHT -> {
                    // 翻转换角要在单元格坐标系里做,先 scale 再 rotate
                    if (!end) canvas.scale(1, -1, cx, cy);
                    canvas.rotate(-90, cx, cy); // 逆时针
                }
                default -> { // EDGE_LEFT
                    if (end) canvas.scale(1, -1, cx, cy);
                    canvas.rotate(90, cx, cy); // 顺时针
                }
            }
            canvas.drawPicture(picture);
            canvas.restoreToCount(save);
        }

    }

    // 单元格内容绘制
    private interface CellContent {
        void draw(Canvas canvas);
    }

    // 录制一张单元格图片
    private Picture record(CellContent content) {
        var picture = new Picture();
        var canvas = picture.beginRecording(cellSize, cellSize);
        content.draw(canvas);
        picture.endRecording();
        return picture;
    }

    // 空白单元格:0.5dp 边框
    private void drawBlankCell(Canvas canvas, Paint paint) {
        var stroke = dp2px(0.5f);
        var half = stroke / 2f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(color(M_COLOR_ON_SURFACE));
        canvas.drawRect(half, half, cellSize - half, cellSize - half, paint);
    }

    // 棋子:小本体 + 外圈边框 + 标注
    private void drawPlayer(Canvas canvas, Paint paint, int pawnColor, String label) {
        var center = cellSize / 2f;
        var inner = cellSize * PAWN_INNER_RATIO; // 棋子本体
        var outer = cellSize * PAWN_OUTER_RATIO; // 外圈边框
        var ring = cellSize * PAWN_RING_RATIO; // 外圈线宽
        // 棋子本体(小圆)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pawnColor);
        canvas.drawCircle(center, center, inner, paint);
        // 外圈边框,与本体内圈之间留出间距
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ring);
        canvas.drawCircle(center, center, outer, paint);
        // 中间标注
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(cellSize * PAWN_TEXT_RATIO);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        var metrics = paint.getFontMetrics();
        var baseline = center - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(label, center, baseline, paint);
    }

    // 上一步残影:只画淡色本体与细圈,不带标注,一眼能看出"刚从这里走开"
    private void drawGhost(Canvas canvas, Paint paint, int pawnColor) {
        var center = cellSize / 2f;
        var inner = cellSize * PAWN_INNER_RATIO * 0.78f; // 比实体略小,避免抢戏
        var outer = cellSize * PAWN_OUTER_RATIO * 0.92f;
        var ring = cellSize * PAWN_RING_RATIO * 0.7f;
        // 本体:半透明填充
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((pawnColor & 0x00FFFFFF) | (GHOST_ALPHA_FILL << 24));
        canvas.drawCircle(center, center, inner, paint);
        // 外圈:虚线描边,和"可走格"的实线区分开
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ring);
        paint.setColor((pawnColor & 0x00FFFFFF) | (GHOST_ALPHA_RING << 24));
        paint.setPathEffect(new DashPathEffect(new float[]{dp2px(3), dp2px(3)}, 0));
        canvas.drawCircle(center, center, outer, paint);
        paint.setPathEffect(null);
    }

    // 挡板片段:底边条,只有外端一侧(左上角)一处圆角,沿轴线镜像
    // 圆角端沿轴线内缩 WALL_TIP_TRIM_RATIO,让两块板相接处留出缝,避免拼成一根长条
    private void drawWallPiece(Canvas canvas, Paint paint, int color) {
        var thick = cellSize * WALL_THICK_RATIO / 2f; // 总厚占单元格的 16%,每格一半
        var trim = cellSize * WALL_TIP_TRIM_RATIO; // 圆角端内缩量
        var y0 = cellSize - thick; // 片段上沿
        var radius = thick; // 唯一圆角半径
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        var path = new Path();
        path.moveTo(trim, y0 + radius);
        path.quadTo(trim, y0, trim + radius, y0); // 左上角圆角(外端)
        path.lineTo(cellSize, y0);
        path.lineTo(cellSize, cellSize);
        path.lineTo(trim, cellSize);
        path.close();
        canvas.drawPath(path, paint);
    }

    // ===== 动作 =====

    // 动作管理器:记录每一步,支持悔棋
    private final class ActionManager {

        private final Deque<Action> history = new ArrayDeque<>(); // 动作栈

        // 记录移动
        void pushMove(int player, int fromCol, int fromRow, int toCol, int toRow) {
            history.addLast(new Action(Action.TYPE_MOVE, player,
                fromCol, fromRow, toCol, toRow, null, 0));
        }

        // 记录放板(prevBoardCount 为放板前剩余数)
        void pushWall(int player, Wall wall, int prevBoardCount) {
            history.addLast(new Action(Action.TYPE_WALL, player,
                0, 0, 0, 0, wall, prevBoardCount));
        }

        // 清空历史
        void clear() {
            history.clear();
        }

        // 当前历史副本(用于快照)
        List<Action> history() {
            return new ArrayList<>(history);
        }

        // 恢复历史(用于快照)
        void restore(List<Action> actions) {
            history.clear();
            if (actions != null) history.addAll(actions);
        }

        // 悔棋:撤销一个回合,退到"该谁走还是谁走"
        // 只撤一步会让回合在双方之间来回换,连点悔棋就像在左右拉扯,所以这里
        // 一直撤到轮回操作方(人机=人类,其余=当前行棋方)为止
        void undo() {
            if (history.isEmpty()) {
                postText("没有可悔的棋");
                return;
            }
            var owner = undoOwner();
            do {
                revert(history.pollLast());
            } while (!history.isEmpty() && currentPlayer != owner);
            gameOver = false;
            clearGhosts(); // 悔棋后"上一步"已经不存在了
            exitPlacement();
            refreshTurn();
            // 局面已经改完,再作废后台那一手;控制器会在新局面上重新思考
            if (controller != null) controller.cancelThinking();
        }

        // 回退单个动作
        private void revert(Action action) {
            if (action.type == Action.TYPE_WALL) {
                walls.remove(action.wall);
                var placer = action.player == 0 ? playerA : playerB;
                placer.boardCount = action.prevBoardCount;
            } else {
                var mover = action.player == 0 ? playerA : playerB;
                mover.col = action.fromCol;
                mover.row = action.fromRow;
            }
            currentPlayer = action.player; // 轮回执行者
        }

    }

    // 悔棋要退回到哪一方:人机以人类为准,双人与机机以当前行棋方为准
    private int undoOwner() {
        if (aiA == null && aiB != null) return 0; // 人类执 A
        if (aiB == null && aiA != null) return 1; // 人类执 B
        return currentPlayer; // 双人对战 / 机机对决
    }

    // ===== 适配器 =====

    private class Adapter extends LattView.Adapter {

        @Override
        public int getHolderType(int col, int row) {
            return 0; // 单类型
        }

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            return new CellHolder();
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
            return MAP_WIDTH;
        }

        @Override
        public int getBottomBound() {
            return MAP_HEIGHT;
        }

    }

    // ===== 工具 =====

    private static int dx(int dir) {
        return dir == DIR_RIGHT ? 1 : dir == DIR_LEFT ? -1 : 0;
    }

    private static int dy(int dir) {
        return dir == DIR_DOWN ? 1 : dir == DIR_UP ? -1 : 0;
    }

    private static int opposite(int dir) {
        return (dir + 2) % 4;
    }

    private boolean onBoard(int col, int row) {
        return col >= 1 && col <= MAP_WIDTH && row >= 1 && row <= MAP_HEIGHT;
    }

}
