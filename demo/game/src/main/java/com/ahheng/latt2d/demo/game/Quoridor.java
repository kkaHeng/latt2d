package com.ahheng.latt2d.demo.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.view.MotionEvent;
import android.view.View;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.game.drawable.BoardBorderDrawable;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.canvas.LattView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

// 步步为营
public class Quoridor extends UiPage implements HDSL, UiMod, MResMod {

    // 渲染配置
    private LattView lattView; // 渲染器
    private int cellSize; // 单元格尺寸
    private int padding; // 棋盘内边距

    // 游戏配置
    private int mapWidth = 9; // 地图宽度(不算间隔)
    private int mapHeight = 9; // 地图高度(不算间隔)
    private int boardCount = 10; // 双方的板子数量

    // 游戏运行时
    private Player playerA; // 先手玩家(或 AI)
    private Player playerB; // 后手玩家(或 AI)

    // 挡板:长度固定 2 格,落在相邻两行/两列之间
    private final List<Wall> walls = new ArrayList<>();

    // 摆放状态
    private boolean placing; // 是否处于摆放模式
    private Wall pending; // 待放置的挡板
    private PlacementOverlay overlay; // 摆放覆盖层
    private LinearLayout buttonBar; // 三个按钮的容器
    private FloatingActionButton cancelButton; // 取消
    private FloatingActionButton rotateButton; // 旋转
    private FloatingActionButton confirmButton; // 确定

    // 预录制内容:尺寸固定,绘制时直接重放
    private Picture blankPicture; // 空白单元格
    private Picture playerAPicture; // 玩家 A
    private Picture playerBPicture; // 玩家 B
    private Picture wallAPicture; // 玩家 A 的挡板片段
    private Picture wallBPicture; // 玩家 B 的挡板片段

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("步步为营");
        padding = dp2px(8); // 棋盘内边距
        var margin = dp2px(8); // 棋盘外边距
        var screenWidth = getScreenWidth();
        var screenHeight = getScreenHeight();
        var screenMin = Math.min(screenWidth, screenHeight);
        var minCellSize = dp2px(38); // 最小单元格尺寸
        var mapRectSize = screenMin - (margin * 2) - (padding * 2); // 单元格可用区域
        var minMapSize = Math.min(mapWidth, mapHeight); // 游戏逻辑地图最小大小
        cellSize = Math.max(minCellSize, mapRectSize / minMapSize); // 平铺均分,放不下时靠引擎滚动
        initPlayers(); // 放置两个玩家
        // 调试:放两块挡板观察效果
        walls.add(new Wall(true, 3, 3, 0)); // 玩家 A 的横挡
        walls.add(new Wall(false, 6, 4, 1)); // 玩家 B 的竖挡
        initPictures(); // 预录制单元格与挡板片段
        setContentView(Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            // 顶部:玩家 B 放板开关
            pageLayout.add(Button(MaterialButton.class, btn -> {
                btn.text("玩家 B 放板");
                btn.onClick(v -> startPlacement(1));
            }), -1, -2);
            pageLayout.add(Frame(gameLayout -> {
                pageLayout.weight(gameLayout, 1); // 纵向自动分配高度
                gameLayout.backgroundColor(0x1A64B5F6); // 调试:淡蓝半透明底色,观察边距
                gameLayout.view(LattView.class, latt -> {
                    gameLayout.gravity(latt, Gravity.CENTER);
                    // 外边距让视图背景不贴屏幕边缘,内边距让棋盘内容与边框留出间隙
                    latt.margin(margin);
                    latt.padding(padding);
                    latt.size(
                        (cellSize * mapWidth) + (padding * 2),
                        (cellSize * mapHeight) + (padding * 2)
                    );
                    // 1.5dp 主题描边
                    latt.background(new BoardBorderDrawable(myContext()));
                    lattView = latt.ref();
                    // 必须先设适配器,再设用户尺寸
                    lattView.setAdapter(new Adapter());
                    // 逻辑坐标从 1 起算,9x9 平铺
                    for (var col = 1; col <= mapWidth; col++) {
                        lattView.setUserWidth(col, cellSize, LattView.DIMEN_GRAVITY_START);
                    }
                    for (var row = 1; row <= mapHeight; row++) {
                        lattView.setUserHeight(row, cellSize, LattView.DIMEN_GRAVITY_START);
                    }
                    lattView.seek(1, 1);
                    // 内容不超出屏幕时禁用对应方向的滚动
                    var boardWidth = (cellSize * mapWidth) + (padding * 2) + (margin * 2);
                    var boardHeight = (cellSize * mapHeight) + (padding * 2) + (margin * 2);
                    lattView.setHorizontalScrollEnabled(boardWidth > screenWidth);
                    lattView.setVerticalScrollEnabled(boardHeight > screenHeight);
                });
                // 摆放覆盖层(悬浮在棋盘之上,只画预览)
                overlay = new PlacementOverlay(myContext());
                gameLayout.view(overlay, -1, -1);
                // 三个浮动图标按钮,层级高于覆盖层
                cancelButton = iconButton(R.drawable.ic_cancel, v -> exitPlacement());
                rotateButton = iconButton(R.drawable.ic_rotate, v -> {
                    rotatePending();
                    updateButtons();
                });
                confirmButton = iconButton(R.drawable.ic_confirm, v -> confirmPlacement());
                // 三个按钮套一层横向布局,整层定位并限制在屏幕内
                buttonBar = new LinearLayout(myContext());
                buttonBar.setOrientation(LinearLayout.HORIZONTAL);
                buttonBar.setVisibility(View.GONE);
                buttonBar.addView(cancelButton, fabParams());
                buttonBar.addView(rotateButton, fabParams());
                buttonBar.addView(confirmButton, fabParams());
                gameLayout.view(buttonBar, -2, -2);
            }), -1, 0);
            // 底部:玩家 A 放板开关
            pageLayout.add(Button(MaterialButton.class, btn -> {
                btn.text("玩家 A 放板");
                btn.onClick(v -> startPlacement(0));
            }), -1, -2);
        }).get());
    }

    // 玩家(或 AI)动作
    public static class Action {

        public static final int TYPE_MAKE = 0; // 落子
        public static final int TYPE_WALL = 1; // 挡板

        public final int action; // 动作类型

        public Action(int action) {
            this.action = action;
        }

        public int col; // 起始列
        public int row; // 起始行

    }

    // 玩家(或 AI)实体
    public static class Player {

        public int col; // 当前逻辑列
        public int row; // 当前逻辑行
        public int boardCount; // 剩余可用板子数量

        public final ArrayDeque<Action> actions = new ArrayDeque<>(); // 操作记录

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

    // 单元格四边
    private static final int EDGE_TOP = 0;
    private static final int EDGE_RIGHT = 1;
    private static final int EDGE_BOTTOM = 2;
    private static final int EDGE_LEFT = 3;

    // 单元格内容
    public static final int CELL_BLANK = 0; // 空白
    public static final int CELL_PLAYER_A = 1; // 玩家 A
    public static final int CELL_PLAYER_B = 2; // 玩家 B
    public static final int CELL_GOAL = 3; // 目标(可点击)

    // 单元格:自带状态,只绘制自己这一格的内容
    private class CellHolder extends LattView.LattHolder {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 画笔
        private int content; // 内容类型
        private final int[] edges = new int[4]; // 四边的挡板颜色:0 无,1 A 色,2 B 色

        // 绑定单元格状态
        void bind(int col, int row) {
            content = contentOf(col, row);
            edges[EDGE_TOP] = edgeColor(col, row, EDGE_TOP);
            edges[EDGE_RIGHT] = edgeColor(col, row, EDGE_RIGHT);
            edges[EDGE_BOTTOM] = edgeColor(col, row, EDGE_BOTTOM);
            edges[EDGE_LEFT] = edgeColor(col, row, EDGE_LEFT);
        }

        @Override
        public void onClick() {
            var content = contentOf(getCol(), getRow());
            if (content == CELL_PLAYER_A) {
                postText("玩家 A 在这里");
            } else if (content == CELL_PLAYER_B) {
                postText("玩家 B 在这里");
            }
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.drawPicture(blankPicture); // 空白单元格(边框)
            // 四边挡板:每种边由旋转后的片段拼出
            for (var edge = 0; edge < 4; edge++) {
                if (edges[edge] != 0) {
                    drawWall(canvas, edge, edges[edge]);
                }
            }
            // 棋子
            if (content == CELL_PLAYER_A) {
                canvas.drawPicture(playerAPicture);
            } else if (content == CELL_PLAYER_B) {
                canvas.drawPicture(playerBPicture);
            }
        }

        // 某条边的挡板片段(以底边为基准旋转)
        private void drawWall(Canvas canvas, int edge, int color) {
            var picture = color == 1 ? wallAPicture : wallBPicture;
            var save = canvas.save();
            canvas.rotate(switch (edge) {
                case EDGE_TOP -> 180;
                case EDGE_RIGHT -> 270;
                case EDGE_BOTTOM -> 0;
                default -> 90; // EDGE_LEFT
            }, cellSize / 2f, cellSize / 2f);
            canvas.drawPicture(picture);
            canvas.restoreToCount(save);
        }

    }

    // 单元格内容绘制
    private interface CellContent {
        void draw(Canvas canvas);
    }

    // 初始化玩家位置
    private void initPlayers() {
        playerA = new Player();
        playerA.col = (mapWidth + 1) / 2;
        playerA.row = mapHeight;
        playerA.boardCount = boardCount;
        playerB = new Player();
        playerB.col = (mapWidth + 1) / 2;
        playerB.row = 1;
        playerB.boardCount = boardCount;
    }

    // 预录制:两个玩家、空单元格、两种颜色的挡板片段
    private void initPictures() {
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 录制用画笔
        blankPicture = record(canvas -> drawBlankCell(canvas, paint));
        playerAPicture = record(canvas -> drawPlayer(canvas, paint, 0xFF1E88E5, "A"));
        playerBPicture = record(canvas -> drawPlayer(canvas, paint, 0xFFFB8C00, "B"));
        wallAPicture = record(canvas -> drawWallPiece(canvas, paint, 0xFF1E88E5));
        wallBPicture = record(canvas -> drawWallPiece(canvas, paint, 0xFFFB8C00));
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
        var inner = cellSize * 0.20f; // 棋子本体
        var outer = cellSize * 0.30f; // 外圈边框
        var ring = dp2px(1.2f); // 外圈线宽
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
        paint.setTextSize(cellSize * 0.24f);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        var metrics = paint.getFontMetrics();
        var baseline = center - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(label, center, baseline, paint);
    }

    // 挡板片段:贴边,靠边界一侧半圆角,外侧保持尖角
    private void drawWallPiece(Canvas canvas, Paint paint, int color) {
        var thick = dp2px(4) / 2f; // 总厚 4dp,每格 2dp
        var y0 = cellSize - thick; // 片段上沿(贴边界那侧)
        var rx = thick * 3; // 横向圆角半径,大一些才明显
        var ry = thick; // 纵向半径受厚度限制
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        // 手工构形,绕开 addRoundRect 的半径钳制
        var path = new Path();
        path.moveTo(rx, y0);
        path.lineTo(cellSize - rx, y0);
        path.quadTo(cellSize, y0, cellSize, y0 + ry);
        path.lineTo(cellSize, cellSize);
        path.lineTo(0, cellSize);
        path.lineTo(0, y0 + ry);
        path.quadTo(0, y0, rx, y0);
        path.close();
        canvas.drawPath(path, paint);
    }

    // 单元格内容类型
    private int contentOf(int col, int row) {
        if (isPlayer(playerA, col, row)) {
            return CELL_PLAYER_A;
        }
        if (isPlayer(playerB, col, row)) {
            return CELL_PLAYER_B;
        }
        return CELL_BLANK;
    }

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

    // 判断坐标是否是某个玩家
    private boolean isPlayer(Player player, int col, int row) {
        return player != null && player.col == col && player.row == row;
    }

    // 摆放规则:界内、任意半边不重叠、中心不交叉(不区分是谁的板子)
    private boolean canPlace(Wall wall) {
        if (wall.horizontal) {
            if (wall.col < 1 || wall.col + 1 > mapWidth) return false;
            if (wall.row < 1 || wall.row >= mapHeight) return false;
        } else {
            if (wall.row < 1 || wall.row + 1 > mapHeight) return false;
            if (wall.col < 1 || wall.col >= mapWidth) return false;
        }
        for (var other : walls) {
            // 中心重合一律禁止(两端是否重叠都不行)
            if (centerX(other) == centerX(wall) && centerY(other) == centerY(wall)) {
                return false;
            }
            if (other.horizontal == wall.horizontal) {
                if (wall.horizontal) {
                    if (other.row == wall.row && Math.abs(other.col - wall.col) < 2) return false;
                } else {
                    if (other.col == wall.col && Math.abs(other.row - wall.row) < 2) return false;
                }
            }
            // 中心重合已在上面统一拦掉,异向挡板剩下的只会是端点接触
        }
        // 第二道检查:双方都必须还能抵达各自的目标行
        var trial = new ArrayList<>(walls);
        trial.add(wall);
        if (!hasPath(playerA, 1, trial)) return false;
        if (!hasPath(playerB, mapHeight, trial)) return false;
        return true;
    }

    // 方向
    private static final int DIR_UP = 0;
    private static final int DIR_RIGHT = 1;
    private static final int DIR_DOWN = 2;
    private static final int DIR_LEFT = 3;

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

    // 玩家能否走到目标整行(广度优先)
    private boolean hasPath(Player player, int goalRow, List<Wall> walls) {
        if (player == null) return true;
        var visited = new boolean[mapWidth + 2][mapHeight + 2];
        var queue = new ArrayDeque<int[]>();
        queue.add(new int[]{player.col, player.row});
        visited[player.col][player.row] = true;
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (cell[1] == goalRow) return true;
            for (var dir = 0; dir < 4; dir++) {
                if (edgeBlocked(cell[0], cell[1], dir, walls)) continue;
                var nc = cell[0] + (dir == DIR_RIGHT ? 1 : dir == DIR_LEFT ? -1 : 0);
                var nr = cell[1] + (dir == DIR_DOWN ? 1 : dir == DIR_UP ? -1 : 0);
                if (nc < 1 || nc > mapWidth || nr < 1 || nr > mapHeight) continue;
                if (visited[nc][nr]) continue;
                visited[nc][nr] = true;
                queue.add(new int[]{nc, nr});
            }
        }
        return false;
    }

    // 挡板中心坐标(几何上横挡跨 x∈[c-1,c+1]、竖挡跨 y∈[r-1,r+1],中心都是 (col,row))
    private static int centerX(Wall wall) {
        return wall.col;
    }

    private static int centerY(Wall wall) {
        return wall.row;
    }

    // 开始摆放(重复点击会归位到棋盘中间)
    private void startPlacement(int color) {
        placing = true;
        pending = centerWall(color);
        if (overlay != null) {
            overlay.setVisibility(View.VISIBLE);
            overlay.invalidate();
            updateButtons();
        }
    }

    // 棋盘中间的挡板
    private Wall centerWall(int color) {
        return new Wall(true, (mapWidth + 1) / 2, (mapHeight + 1) / 2, color);
    }

    // 确定摆放(检查放在这里)
    private void confirmPlacement() {
        if (pending == null) {
            return;
        }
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
        walls.add(pending);
        var col = pending.col;
        var row = pending.row;
        exitPlacement();
        // 刷新受影响的单元格(挡板覆盖 2x2 区域)
        for (var c = col; c <= col + 1; c++) {
            for (var r = row; r <= row + 1; r++) {
                if (c >= 1 && c <= mapWidth && r >= 1 && r <= mapHeight) {
                    lattView.update(c, r);
                }
            }
        }
    }

    // 旋转挡板方向(不做摆放校验)
    private void rotatePending() {
        if (pending == null) return;
        pending = new Wall(!pending.horizontal, pending.col, pending.row, pending.color);
        if (overlay != null) overlay.invalidate();
    }

    // 预览矩形(视图坐标系)
    private void previewRect(RectF rect) {
        var thick = dp2px(6);
        var ox = lattView.getLeft() + padding;
        var oy = lattView.getTop() + padding;
        if (pending.horizontal) {
            rect.set(ox + (pending.col - 1) * cellSize, oy + pending.row * cellSize - thick / 2f,
                ox + (pending.col + 1) * cellSize, oy + pending.row * cellSize + thick / 2f);
        } else {
            rect.set(ox + pending.col * cellSize - thick / 2f, oy + (pending.row - 1) * cellSize,
                ox + pending.col * cellSize + thick / 2f, oy + (pending.row + 1) * cellSize);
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

    // 摆放覆盖层:只画半透明预览,拖动吸附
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
            col = Math.max(1, Math.min(mapWidth - 1, col));
            row = Math.max(1, Math.min(mapHeight - 1, row));
            if (pending.col != col || pending.row != row) {
                pending = new Wall(pending.horizontal, col, row, pending.color);
                invalidate();
                updateButtons();
            }
        }

    }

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
            return mapWidth;
        }

        @Override
        public int getBottomBound() {
            return mapHeight;
        }

    }

}
