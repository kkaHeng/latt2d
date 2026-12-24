package com.ahheng.latt2d.demo.game.world;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.SubMenu;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.util.ToggleMenuTemplate;
import com.ahheng.latt2d.demo.util.Traveller;
import com.ahheng.latt2d.demo.util.math.PerlinNoise2D;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// 大世界:固定 Int32 无限区块,每个单元格画一个 16×16 原始区块组成的渲染区块
public class WorldDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final long WORLD_SEED = 20261221L; // 世界种子
    private static final int RAW_SIZE = 16; // 原始区块边长(格)
    private static final int RAW_BLOCK_COUNT = RAW_SIZE * RAW_SIZE; // 原始区块内格数
    private static final int RAW_PER_RENDER = 16; // 渲染区块每边几个原始区块
    private static final int RAW_COUNT = RAW_PER_RENDER * RAW_PER_RENDER; // 渲染区块内原始区块数
    private static final int RENDER_SIZE = RAW_SIZE * RAW_PER_RENDER; // 渲染区块边长(格)
    private static final int RENDER_BLOCK_COUNT = RENDER_SIZE * RENDER_SIZE; // 渲染区块内格数
    private static final int CELL_SIZE_DP = RENDER_SIZE; // 一个原始像素 1dp
    private static final float SEA_LEVEL = 0.0f; // 海平面
    private static final double LATITUDE_SPAN = (double) Integer.MAX_VALUE * RENDER_SIZE; // 世界行到纬度的跨度
    private static final float CONTOUR_STEP = 0.04f; // 陆地等高线间距
    private static final int MAX_POOLED_CHUNKS = 32; // 复用渲染区块池上限

    // 后台线程复用的临时缓冲区,避免每个视觉区块都分配半兆数组
    private static final ThreadLocal<float[]> HEIGHT_SCRATCH = ThreadLocal.withInitial(
        () -> new float[(RENDER_SIZE + 2) * (RENDER_SIZE + 2)]);
    private static final ThreadLocal<int[]> COLOR_SCRATCH = ThreadLocal.withInitial(
        () -> new int[RENDER_BLOCK_COUNT]);

    // 区块任务状态
    private static final int JOB_QUEUED = 0;
    private static final int JOB_SUBMITTED = 1;
    private static final int JOB_RUNNING = 2;
    private static final int JOB_READY = 3;
    private static final int JOB_CANCELED = 4;

    // 地形噪声场:大陆、细节、湿度、温度
    private static final PerlinNoise2D CONTINENT = new PerlinNoise2D(WORLD_SEED ^ 0xA5A5A5A5A5A5A5A5L);
    private static final PerlinNoise2D DETAIL = new PerlinNoise2D(WORLD_SEED ^ 0x9E3779B97F4A7C15L);
    private static final PerlinNoise2D RIDGE = new PerlinNoise2D(WORLD_SEED ^ 0xBF58476D1CE4E5B9L);
    private static final PerlinNoise2D MOISTURE = new PerlinNoise2D(WORLD_SEED ^ 0xC2B2AE3D27D4EB4FL);
    private static final PerlinNoise2D TEMPERATURE = new PerlinNoise2D(WORLD_SEED ^ 0x165667B19E3779F9L);

    // 群系
    private static final byte BIOME_DEEP_OCEAN = 0;
    private static final byte BIOME_OCEAN = 1;
    private static final byte BIOME_SHALLOW = 2;
    private static final byte BIOME_BEACH = 3;
    private static final byte BIOME_PLAINS = 4;
    private static final byte BIOME_FOREST = 5;
    private static final byte BIOME_DARK_FOREST = 6;
    private static final byte BIOME_DESERT = 7;
    private static final byte BIOME_SAVANNA = 8;
    private static final byte BIOME_HILLS = 9;
    private static final byte BIOME_MOUNTAINS = 10;
    private static final byte BIOME_SNOW = 11;
    private static final byte BIOME_FROZEN_OCEAN = 12;
    private static final byte BIOME_FROZEN_DEEP_OCEAN = 13;
    private static final byte BIOME_FROZEN_BEACH = 14;
    private static final byte BIOME_TAIGA = 15;
    private static final byte BIOME_TUNDRA = 16;
    private static final byte BIOME_JUNGLE = 17;
    private static final byte BIOME_BADLANDS = 18;

    // 格内方块(也用于盖树、花)
    private static final byte BLOCK_WATER = 0;
    private static final byte BLOCK_SAND = 1;
    private static final byte BLOCK_GRASS = 2;
    private static final byte BLOCK_FOREST = 3;
    private static final byte BLOCK_DARK_FOREST = 4;
    private static final byte BLOCK_DESERT = 5;
    private static final byte BLOCK_SAVANNA = 6;
    private static final byte BLOCK_HILLS = 7;
    private static final byte BLOCK_MOUNTAINS = 8;
    private static final byte BLOCK_SNOW = 9;
    private static final byte BLOCK_ICE = 10;
    private static final byte BLOCK_TAIGA = 11;
    private static final byte BLOCK_TUNDRA = 12;
    private static final byte BLOCK_JUNGLE = 13;
    private static final byte BLOCK_BADLANDS = 14;

    // 群系底色
    private static final int[] BIOME_COLORS = {
        0xFF12364C, // 深海
        0xFF235B7A, // 海洋
        0xFF4C8AA5, // 浅海
        0xFFE1CC90, // 沙滩
        0xFF79A14D, // 平原
        0xFF4E7E3E, // 森林
        0xFF355F36, // 深林
        0xFFCDB176, // 沙漠
        0xFFA9A252, // 稀树草原
        0xFF7F875C, // 丘陵
        0xFF8E918D, // 山地
        0xFFE7EBE8, // 雪地
        0xFF9FC8D2, // 冻洋
        0xFF6F9DB0, // 深海冻洋
        0xFFD8E4E0, // 冻结沙滩
        0xFF426A5A, // 针叶林
        0xFF98A18A, // 苔原
        0xFF2C7B35, // 丛林
        0xFFB86A4A  // 恶地
    };

    private LattView lattView; // 区块画布
    private World world; // 区块加载器

    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板
    private final Traveller travellerMenuItem = new Traveller(new Traveller.Target() {
        @Override
        public int getLeftBound() {
            return Integer.MIN_VALUE;
        }

        @Override
        public int getTopBound() {
            return Integer.MIN_VALUE;
        }

        @Override
        public int getRightBound() {
            return Integer.MAX_VALUE;
        }

        @Override
        public int getBottomBound() {
            return Integer.MAX_VALUE;
        }

        @Override
        public AndroidViewRenderer getRenderer() {
            return lattView;
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("大世界");
        world = new World();
        setContentView(Linear(page -> {
            page.size(-1, -1).vertical();
            var host = Frame(board -> {
                board.size(-1, -1);
                board.view(new WorldView(), latt -> {
                    lattView = latt.ref();
                    int cellSize = dp2px(CELL_SIZE_DP);
                    lattView.setDefaultWidth(cellSize);
                    lattView.setDefaultHeight(cellSize);
                    lattView.setBackgroundColor(0xFF14181D);
                    lattView.setAdapter(new Adapter());
                    lattView.seek(0, 0);
                });
            });
            page.add(host, -1, 0);
            page.weight(host.ref(), 1);
        }).get());
    }

    @Override
    protected void onCreateMenuItems() {
        SubMenu travelMenu = addSubMenu("快速旅行");
        for (int i = 0; i < Traveller.LABELS.length; i++) {
            final int index = i;
            addMenuItem(travelMenu, Traveller.LABELS[i]).setOnMenuItemClickListener(item -> {
                travellerMenuItem.travel(index);
                return true;
            });
        }
        debugMenuItem.setOnChange(() -> {
            if (lattView != null) {
                lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            }
        });
        addMenuItem(debugMenuItem);
    }

    @Override
    protected void onDestroy() {
        if (world != null) {
            world.shutdown();
            world = null;
        }
        if (lattView != null) {
            lattView.setAdapter(null);
            lattView = null;
        }
        super.onDestroy();
    }

    // 画布:顺带把当前视窗交给区块加载器
    private class WorldView extends LattView {

        WorldView() {
            super(myContext());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (world != null) {
                world.syncViewport(getLayoutModel());
            }
            super.onDraw(canvas);
        }

    }

    // 区块画手
    private class ChunkHolder extends LattView.LattHolder {

        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG); // 线性过滤
        private final Rect dst = new Rect(); // 复用绘制目标
        private int chunkX;
        private int chunkY;

        void bind(int chunkX, int chunkY) {
            this.chunkX = chunkX;
            this.chunkY = chunkY;
        }

        @Override
        public void onDraw(Canvas canvas) {
            RenderChunk chunk = world != null ? world.ready(chunkX, chunkY) : null;
            if (chunk == null || chunk.bitmap == null) {
                canvas.drawColor(0xFF14181D); // 后台还在生成
                return;
            }
            dst.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(chunk.bitmap, null, dst, paint);
        }

    }

    // 适配器
    private class Adapter extends LattView.Adapter {

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            return new ChunkHolder();
        }

        @Override
        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
            ((ChunkHolder) holder).bind(col, row);
        }

        @Override
        public int getLeftBound() {
            return Integer.MIN_VALUE;
        }

        @Override
        public int getTopBound() {
            return Integer.MIN_VALUE;
        }

        @Override
        public int getRightBound() {
            return Integer.MAX_VALUE;
        }

        @Override
        public int getBottomBound() {
            return Integer.MAX_VALUE;
        }

    }

    // 区块加载器:固定 8 线程,可见区块优先,外围一圈预取
    private final class World {

        private final LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            8, 8, 0L, TimeUnit.MILLISECONDS, queue);
        private final Handler mainHandler = new Handler(Looper.getMainLooper());
        private final HashMap<Long, WorldJob> jobs = new HashMap<>();
        private final ArrayDeque<RenderChunk> chunkPool = new ArrayDeque<>();

        private int viewLeft, viewTop, viewRight, viewBottom;
        private int ringLeft, ringTop, ringRight, ringBottom;
        private boolean hasViewport;
        private boolean shutdown;

        // 视图模型有效范围一变化,就把区块集合换掉并及时取消旧任务
        void syncViewport(LayoutModel model) {
            if (shutdown || model == null
                || model.colStart > model.colEnd || model.rowStart > model.rowEnd) {
                return;
            }
            int left = model.colStart;
            int top = model.rowStart;
            int right = model.colEnd;
            int bottom = model.rowEnd;
            if (!hasViewport || left != viewLeft || top != viewTop
                || right != viewRight || bottom != viewBottom) {
                viewLeft = left;
                viewTop = top;
                viewRight = right;
                viewBottom = bottom;
                ringLeft = left == Integer.MIN_VALUE ? left : left - 1;
                ringTop = top == Integer.MIN_VALUE ? top : top - 1;
                ringRight = right == Integer.MAX_VALUE ? right : right + 1;
                ringBottom = bottom == Integer.MAX_VALUE ? bottom : bottom + 1;
                hasViewport = true;

                Iterator<Map.Entry<Long, WorldJob>> it = jobs.entrySet().iterator();
                while (it.hasNext()) {
                    WorldJob job = it.next().getValue();
                    if (!inRange(job.chunkX, job.chunkY, ringLeft, ringTop, ringRight, ringBottom)) {
                        it.remove();
                        cancelJob(job);
                    } else {
                        job.visible = inRange(job.chunkX, job.chunkY, left, top, right, bottom);
                    }
                }
            }
            schedule();
        }

        // 读取已完成区块(只读,不触发生成)
        RenderChunk ready(int chunkX, int chunkY) {
            WorldJob job = jobs.get(chunkKey(chunkX, chunkY));
            if (job == null || job.state != JOB_READY) {
                return null;
            }
            return job.chunk;
        }

        // 可见区块没齐时先取消外围,齐了才铺外围一圈
        private void schedule() {
            if (shutdown || !hasViewport) {
                return;
            }
            ensureVisibleJobs();
            boolean visiblePending = false;
            for (WorldJob job : jobs.values()) {
                if (job.visible && job.state != JOB_READY) {
                    visiblePending = true;
                    break;
                }
            }
            if (visiblePending) {
                cancelRingJobs();
                ArrayList<WorldJob> visible = new ArrayList<>();
                for (WorldJob job : jobs.values()) {
                    if (job.visible) {
                        visible.add(job);
                    }
                }
                sortByDistance(visible);
                for (WorldJob job : visible) {
                    submit(job);
                }
                return;
            }
            ensureRingJobs();
            ArrayList<WorldJob> queued = new ArrayList<>();
            for (WorldJob job : jobs.values()) {
                if (job.state == JOB_QUEUED) {
                    queued.add(job);
                }
            }
            sortByDistance(queued);
            for (WorldJob job : queued) {
                submit(job);
            }
        }

        // 把距离视窗中心近的区块排在前面,先出画面中间
        private void sortByDistance(ArrayList<WorldJob> list) {
            double centerX = (viewLeft + (double) viewRight) * 0.5;
            double centerY = (viewTop + (double) viewBottom) * 0.5;
            list.sort((a, b) -> Double.compare(
                (a.chunkX - centerX) * (a.chunkX - centerX)
                    + (a.chunkY - centerY) * (a.chunkY - centerY),
                (b.chunkX - centerX) * (b.chunkX - centerX)
                    + (b.chunkY - centerY) * (b.chunkY - centerY)));
        }

        private void ensureVisibleJobs() {
            int x = viewLeft;
            while (true) {
                int y = viewTop;
                while (true) {
                    ensureJob(x, y, true);
                    if (y == viewBottom) break;
                    y++;
                }
                if (x == viewRight) break;
                x++;
            }
        }

        private void ensureRingJobs() {
            int x = ringLeft;
            while (true) {
                int y = ringTop;
                while (true) {
                    ensureJob(x, y, false);
                    if (y == ringBottom) break;
                    y++;
                }
                if (x == ringRight) break;
                x++;
            }
        }

        private WorldJob ensureJob(int chunkX, int chunkY, boolean visible) {
            long key = chunkKey(chunkX, chunkY);
            WorldJob job = jobs.get(key);
            if (job == null) {
                job = new WorldJob(key, chunkX, chunkY, obtainChunk());
                jobs.put(key, job);
            }
            if (visible) {
                job.visible = true;
            }
            return job;
        }

        private void cancelRingJobs() {
            Iterator<Map.Entry<Long, WorldJob>> it = jobs.entrySet().iterator();
            while (it.hasNext()) {
                WorldJob job = it.next().getValue();
                if (!job.visible && job.state != JOB_READY) {
                    it.remove();
                    cancelJob(job);
                }
            }
        }

        // 提交后台生成;任务真正开始时才从 QUEUED 转 RUNNING
        private void submit(WorldJob job) {
            synchronized (job) {
                if (job.canceled || job.state != JOB_QUEUED) {
                    return;
                }
                job.state = JOB_SUBMITTED;
            }
            try {
                job.future = executor.submit(() -> {
                    synchronized (job) {
                        if (job.canceled || job.state != JOB_SUBMITTED) {
                            return;
                        }
                        job.state = JOB_RUNNING;
                    }
                    boolean success = false;
                    try {
                        success = job.chunk.generate(job.chunkX, job.chunkY);
                    } finally {
                        final boolean ok = success;
                        mainHandler.post(() -> onJobFinished(job, ok));
                    }
                });
            } catch (RejectedExecutionException e) {
                // 线程池已经关了
                synchronized (job) {
                    job.canceled = true;
                    job.state = JOB_CANCELED;
                }
                releaseChunk(job.chunk);
            }
        }

        // 取消任务;排队/已成型的直接还池,运行中的等线程退出后还
        private void cancelJob(WorldJob job) {
            boolean release = false;
            boolean running = false;
            synchronized (job) {
                job.canceled = true;
                if (job.state == JOB_QUEUED || job.state == JOB_SUBMITTED || job.state == JOB_READY) {
                    job.state = JOB_CANCELED;
                    release = true;
                } else if (job.state == JOB_RUNNING) {
                    running = true;
                }
                if (job.future != null) {
                    job.future.cancel(running);
                    if (!running) {
                        queue.remove(job.future); // 排队中的直接摘掉,不等线程来跳过
                    }
                }
            }
            if (release) {
                releaseChunk(job.chunk);
            }
        }

        // 后台线程结束后切回主线程处理
        private void onJobFinished(WorldJob job, boolean success) {
            boolean release = false;
            boolean invalidate = false;
            boolean needSchedule = false;
            synchronized (job) {
                boolean current = jobs.get(job.key) == job;
                if (job.canceled || !success) {
                    if (job.state != JOB_CANCELED) {
                        job.state = JOB_CANCELED;
                        release = true;
                    }
                    if (current) {
                        jobs.remove(job.key);
                        needSchedule = !job.visible;
                    }
                    if (current && job.visible) {
                        invalidate = true;
                    }
                } else if (!current) {
                    if (job.state != JOB_CANCELED) {
                        job.state = JOB_CANCELED;
                        release = true;
                    }
                } else {
                    job.state = JOB_READY;
                    if (job.visible) {
                        invalidate = true;
                    }
                }
            }
            if (release) {
                releaseChunk(job.chunk);
            }
            if (shutdown) {
                return;
            }
            if (needSchedule) {
                schedule();
            }
            if (invalidate && lattView != null) {
                lattView.invalidate();
            }
        }

        private RenderChunk obtainChunk() {
            RenderChunk chunk = chunkPool.pollFirst();
            return chunk != null ? chunk : new RenderChunk();
        }

        private void releaseChunk(RenderChunk chunk) {
            if (chunk != null && chunkPool.size() < MAX_POOLED_CHUNKS) {
                chunkPool.addLast(chunk);
            }
        }

        void shutdown() {
            if (shutdown) {
                return;
            }
            shutdown = true;
            for (WorldJob job : jobs.values()) {
                cancelJob(job);
            }
            jobs.clear();
            executor.shutdownNow();
        }

    }

    // 区块任务:跟着区块对象一起换状态
    private static final class WorldJob {

        final long key;
        final int chunkX;
        final int chunkY;
        final RenderChunk chunk;
        volatile int state = JOB_QUEUED;
        volatile boolean visible;
        volatile boolean canceled;
        Future<?> future;

        WorldJob(long key, int chunkX, int chunkY, RenderChunk chunk) {
            this.key = key;
            this.chunkX = chunkX;
            this.chunkY = chunkY;
            this.chunk = chunk;
        }

    }

    // 渲染区块:16×16 个原始区块,一张 256×256 位图;对象跟线程池任务一起复用
    private static final class RenderChunk {

        private RawChunk[] raws;
        private Bitmap bitmap;
        private int chunkX;
        private int chunkY;
        private boolean generated;

        private boolean generate(int chunkX, int chunkY) {
            if (Thread.currentThread().isInterrupted()) {
                return false;
            }
            if (generated && this.chunkX == chunkX && this.chunkY == chunkY) {
                return true;
            }
            generated = false;
            this.chunkX = chunkX;
            this.chunkY = chunkY;
            long baseX = (long) chunkX * RENDER_SIZE;
            long baseZ = (long) chunkY * RENDER_SIZE;
            int stride = RENDER_SIZE + 2;
            float[] borderHeights = HEIGHT_SCRATCH.get();

            // 多采一圈高程,用来算坡度,免得区块接缝处露馅
            for (int z = -1; z <= RENDER_SIZE; z++) {
                if (Thread.currentThread().isInterrupted()) {
                    return false;
                }
                for (int x = -1; x <= RENDER_SIZE; x++) {
                    borderHeights[(z + 1) * stride + (x + 1)] = elevationAt(baseX + x, baseZ + z);
                }
            }

            if (raws == null) {
                raws = new RawChunk[RAW_COUNT];
                for (int i = 0; i < raws.length; i++) {
                    raws[i] = new RawChunk();
                }
            }
            int[] colors = COLOR_SCRATCH.get();
            for (int rawZ = 0; rawZ < RAW_PER_RENDER; rawZ++) {
                for (int rawX = 0; rawX < RAW_PER_RENDER; rawX++) {
                    RawChunk raw = raws[rawZ * RAW_PER_RENDER + rawX];
                    raw.seed = mixChunkSeed(WORLD_SEED,
                        (long) chunkX * RAW_PER_RENDER + rawX,
                        (long) chunkY * RAW_PER_RENDER + rawZ);
                    for (int z = 0; z < RAW_SIZE; z++) {
                        if (Thread.currentThread().isInterrupted()) {
                            return false;
                        }
                        int globalZ = rawZ * RAW_SIZE + z;
                        for (int x = 0; x < RAW_SIZE; x++) {
                            int globalX = rawX * RAW_SIZE + x;
                            int local = z * RAW_SIZE + x;
                            long worldX = baseX + globalX;
                            long worldZ = baseZ + globalZ;
                            float elevation = borderHeights[(globalZ + 1) * stride + (globalX + 1)];
                            float moisture = (float) MOISTURE.fbm(worldX * 0.004, worldZ * 0.004, 2, 0.5, 2.0);
                            float temperature = (float) TEMPERATURE.fbm(worldX * 0.003, worldZ * 0.003, 2, 0.5, 2.0);
                            temperature -= Math.max(0f, elevation) * 0.25f;
                            float latitude = clamp((float) (worldZ / LATITUDE_SPAN), -1f, 1f);
                            float absLatitude = Math.abs(latitude);
                            temperature += (0.5f - absLatitude) * 0.70f;
                            float polarT = clamp((absLatitude - 0.62f) / 0.33f, 0f, 1f);
                            temperature -= polarT * polarT * (3f - 2f * polarT) * 1.20f;
                            byte biome = biomeAt(elevation, moisture, temperature);
                            raw.biomes[local] = biome;
                            raw.blocks[local] = blockForBiome(biome);
                            raw.heights[local] = elevation;

                            float dx = borderHeights[(globalZ + 1) * stride + (globalX + 2)]
                                - borderHeights[(globalZ + 1) * stride + globalX];
                            float dz = borderHeights[(globalZ + 2) * stride + (globalX + 1)]
                                - borderHeights[globalZ * stride + (globalX + 1)];
                            float shade = clamp(1f + dx * 16f + dz * 8f, 0.55f, 1.45f);
                            shade = shade < 0.85f ? 0.60f : (shade > 1.15f ? 1.40f : 1.0f); // 硬阴影/高光三档,避免油画感
                            int color = shadeColor(baseColor(biome), shade);
                            if (elevation >= 0f) {
                                float east = borderHeights[(globalZ + 1) * stride + (globalX + 2)];
                                float south = borderHeights[(globalZ + 2) * stride + (globalX + 1)];
                                if (contourBand(elevation) != contourBand(east)
                                    || contourBand(elevation) != contourBand(south)) {
                                    color = shadeColor(color, 0.78f); // 陆地等高线
                                }
                            }
                            colors[globalZ * RENDER_SIZE + globalX] = color;
                        }
                    }
                }
            }

            if (bitmap == null) {
                bitmap = Bitmap.createBitmap(RENDER_SIZE, RENDER_SIZE, Bitmap.Config.ARGB_8888);
            }
            bitmap.setPixels(colors, 0, RENDER_SIZE, 0, 0, RENDER_SIZE, RENDER_SIZE);
            if (Thread.currentThread().isInterrupted()) {
                return false;
            }
            generated = true;
            return true;
        }

    }

    // 原始区块:16×16 格,生成时按这个粒度存全部地形数据
    private static final class RawChunk {

        private final byte[] biomes = new byte[RAW_BLOCK_COUNT];
        private final byte[] blocks = new byte[RAW_BLOCK_COUNT];
        private final float[] heights = new float[RAW_BLOCK_COUNT];
        private long seed;

    }

    // 高程采样:大陆定海陆,细节只作用于陆地,山脊另外抬升内陆
    private static float elevationAt(long worldX, long worldZ) {
        float continent = (float) CONTINENT.fbm(worldX * 0.0028, worldZ * 0.0028, 3, 0.5, 2.0);
        float detail = (float) DETAIL.fbm(worldX * 0.010, worldZ * 0.010, 3, 0.5, 2.0);
        float ridge = 1f - Math.abs((float) RIDGE.fbm(worldX * 0.006, worldZ * 0.006, 3, 0.5, 2.0));
        float land = clamp((continent - SEA_LEVEL) / 0.16f, 0f, 1f);
        float mountain = clamp((continent - 0.10f) / 0.35f, 0f, 1f);
        return continent * 1.20f
            + detail * (0.05f + 0.18f * land)
            + ridge * 0.30f * mountain;
    }

    // 根据高程/湿度/温度定群系
    private static byte biomeAt(float elevation, float moisture, float temperature) {
        if (elevation < SEA_LEVEL) {
            if (temperature < -0.40f) {
                return elevation < SEA_LEVEL - 0.32f ? BIOME_FROZEN_DEEP_OCEAN : BIOME_FROZEN_OCEAN;
            }
            if (elevation < SEA_LEVEL - 0.32f) {
                return BIOME_DEEP_OCEAN;
            }
            if (elevation < SEA_LEVEL - 0.10f) {
                return BIOME_OCEAN;
            }
            return BIOME_SHALLOW;
        }
        if (elevation < SEA_LEVEL + 0.035f) {
            return temperature < -0.35f ? BIOME_FROZEN_BEACH : BIOME_BEACH;
        }
        if (temperature < -0.35f) {
            return BIOME_SNOW;
        }
        if (elevation > 0.38f) {
            return temperature < -0.15f ? BIOME_SNOW : BIOME_MOUNTAINS;
        }
        if (temperature < -0.15f) {
            return moisture > 0.05f ? BIOME_TAIGA : BIOME_TUNDRA;
        }
        if (temperature > 0.15f && moisture < -0.22f && elevation > 0.18f) {
            return BIOME_BADLANDS;
        }
        if (elevation > 0.24f) {
            return BIOME_HILLS;
        }
        if (moisture < -0.22f) {
            return temperature > -0.20f ? BIOME_DESERT : BIOME_SAVANNA;
        }
        if (moisture < -0.05f) {
            return BIOME_SAVANNA;
        }
        if (moisture > 0.22f) {
            return temperature > 0.15f ? BIOME_JUNGLE : BIOME_DARK_FOREST;
        }
        if (moisture > 0.06f) {
            return BIOME_FOREST;
        }
        return BIOME_PLAINS;
    }

    private static byte blockForBiome(byte biome) {
        return switch (biome) {
            case BIOME_DEEP_OCEAN, BIOME_OCEAN, BIOME_SHALLOW -> BLOCK_WATER;
            case BIOME_FROZEN_OCEAN, BIOME_FROZEN_DEEP_OCEAN -> BLOCK_ICE;
            case BIOME_BEACH -> BLOCK_SAND;
            case BIOME_FROZEN_BEACH -> BLOCK_SNOW;
            case BIOME_PLAINS -> BLOCK_GRASS;
            case BIOME_FOREST -> BLOCK_FOREST;
            case BIOME_DARK_FOREST -> BLOCK_DARK_FOREST;
            case BIOME_DESERT -> BLOCK_DESERT;
            case BIOME_SAVANNA -> BLOCK_SAVANNA;
            case BIOME_HILLS -> BLOCK_HILLS;
            case BIOME_MOUNTAINS -> BLOCK_MOUNTAINS;
            case BIOME_SNOW -> BLOCK_SNOW;
            case BIOME_TAIGA -> BLOCK_TAIGA;
            case BIOME_TUNDRA -> BLOCK_TUNDRA;
            case BIOME_JUNGLE -> BLOCK_JUNGLE;
            case BIOME_BADLANDS -> BLOCK_BADLANDS;
            default -> BLOCK_GRASS;
        };
    }

    private static int baseColor(byte biome) {
        return BIOME_COLORS[biome];
    }

    // 等高线分档(水面不画)
    private static int contourBand(float elevation) {
        return elevation < 0f ? Integer.MIN_VALUE : (int) Math.floor(elevation / CONTOUR_STEP);
    }

    // 世界种子与原始区块坐标混合成这个区块专属的随机种子
    private static long mixChunkSeed(long worldSeed, long chunkX, long chunkY) {
        long z = worldSeed;
        z ^= chunkX * 0x9E3779B97F4A7C15L;
        z ^= chunkY * 0xC2B2AE3D27D4EB4FL;
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static int shadeColor(int color, float shade) {
        int r = clampColor((int) (((color >> 16) & 0xFF) * shade));
        int g = clampColor((int) (((color >> 8) & 0xFF) * shade));
        int b = clampColor((int) ((color & 0xFF) * shade));
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long chunkKey(int chunkX, int chunkY) {
        return ((long) chunkX << 32) | (chunkY & 0xFFFFFFFFL);
    }

    private static boolean inRange(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x <= right && y >= top && y <= bottom;
    }

}
