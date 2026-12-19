package com.ahheng.latt2d.demo.ai;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

// 通用对战控制器:负责轮询驱动 AI、后台思考、执行动作、对外广播状态
// 与具体游戏无关,游戏侧只要实现 AiGame
public class AiMatchController<S, A> {

    // 状态回调(均在 UI 线程)
    public interface Listener {
        // 对局开始
        void onMatchStarted(AiMatchMode mode);

        // AI 开始思考
        void onThinking(int player, String aiName);

        // AI 已经出手
        void onMoveApplied(int player, String aiName);

        // 对局结束
        void onMatchFinished();

        // 出错
        void onError(Throwable error);
    }

    private static final long TICK_MS = 40; // 轮询间隔
    private long minThinkMillis = 1000L; // 机机对决时 AI 的最小思考时长

    private final AiGame<S, A> game; // 游戏适配器
    private final ExecutorService thinkPool = Executors.newSingleThreadExecutor(); // 思考线程
    private final AtomicBoolean thinking = new AtomicBoolean(false); // 是否正在思考
    private Listener listener; // 状态回调
    private AiMatchMode mode = AiMatchMode.NONE; // 当前模式
    private boolean running; // 是否在轮询
    private boolean paused; // 是否暂停(页面不可见)
    private volatile boolean disposed; // 是否已销毁
    // 世代号:start/stop 都会推进,用来丢弃上一场遗留的思考结果
    // 重置对局后旧线程算完的那一手绝不能落到新局面上
    private volatile long generation;
    private Scheduler scheduler; // UI 调度器

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || disposed) return;
            step();
            if (running && !disposed) {
                post(tick, TICK_MS);
            }
        }
    };

    public AiMatchController(AiGame<S, A> game) {
        this.game = game;
    }

    // 设置回调
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // 设置 UI 调度器
    public void setScheduler(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    // 设置机机对决的最小思考时长(0 表示不等待)
    public void setMinThinkMillis(long millis) {
        this.minThinkMillis = Math.max(0, millis);
    }

    // 当前模式
    public AiMatchMode getMode() {
        return mode;
    }

    // 启动对战
    public void start(AiMatchMode newMode) {
        if (disposed || !newMode.isRunning()) return;
        generation++; // 让上一场还没算完的思考作废
        mode = newMode;
        running = true;
        paused = false;
        thinking.set(false);
        if (listener != null) listener.onMatchStarted(mode);
        post(tick, 0);
    }

    // 停止对战:立刻作废进行中的思考,不再落子
    public void stop() {
        // 即使 running 已是 false,也要推进世代号,挡掉还在后台跑的思考
        generation++;
        thinking.set(false);
        if (!running) {
            cancel(tick);
            mode = AiMatchMode.NONE;
            return;
        }
        running = false;
        cancel(tick);
        mode = AiMatchMode.NONE;
        if (listener != null) listener.onMatchFinished();
    }

    // 只作废当前这一手思考,对战继续进行(悔棋等"局面被改写"的操作要调它)
    // 与 stop 的区别:轮询不停,AI 会在新局面上重新思考
    public void cancelThinking() {
        generation++;
        thinking.set(false);
        cancel(tick);
        if (running && !disposed && !paused) post(tick, 0);
    }

    // 暂停(页面不可见):轮询一起停,别在后台空转
    public void pause() {
        paused = true;
        cancel(tick);
    }

    // 恢复(页面可见):重新挂上轮询
    public void resume() {
        if (!running || disposed) return;
        paused = false;
        cancel(tick);
        post(tick, 0);
    }

    // 销毁(页面关闭时调用)
    public void dispose() {
        stop();
        disposed = true;
        cancel(tick);
        thinkPool.shutdownNow();
        listener = null;
    }

    // 单次轮询:轮到 AI 就派发后台思考
    private void step() {
        if (paused) return;
        if (game.isFinished()) {
            stop();
            return;
        }
        if (game.isBusy() || !game.isAiTurn()) return;
        var player = game.currentPlayer();
        var ai = game.aiOf(player);
        if (ai == null) return;
        if (!thinking.compareAndSet(false, true)) return; // 上一手还在思考
        if (listener != null) listener.onThinking(player, ai.getName());
        var state = game.snapshot();
        var gen = generation;
        thinkPool.execute(() -> think(player, ai, state, gen));
    }

    // 后台思考,完成后回到 UI 线程落子
    private void think(int player, GameAi<S> ai, S state, long gen) {
        var thinkStart = System.currentTimeMillis();
        var aborted = new AtomicBoolean(false); // 本次思考是否被中途取消
        Object action = null;
        Throwable error = null;
        try {
            // 对局已被重置/停止时,思考线程要尽快收手,别白算完再砸到新局面上
            if (!disposed && !paused && gen == generation) {
                action = ai.chooseMove(state, new AiCancel() {
                    @Override
                    public boolean isCancelled() {
                        // 世代号变了或已销毁:让 AI 立刻放弃
                        // 页面只是暂时不可见时不算作废,算完的结果在回调里再判断
                        if (disposed || gen != generation) {
                            aborted.set(true);
                            return true;
                        }
                        return false;
                    }
                });
            }
        } catch (Throwable e) {
            error = e;
        }
        var result = action;
        var failure = error;
        // 最小思考时长就是延时:思考快就等够再落子,思考慢就直接落子
        var waited = System.currentTimeMillis() - thinkStart;
        var delay = mode == AiMatchMode.AI_VS_AI
            ? Math.max(0, minThinkMillis - waited) : 0;
        post(() -> {
            // 世代号变了说明这一手已经过期(重置/停止/重开),直接丢弃
            if (gen != generation) return;
            thinking.set(false);
            if (disposed || paused) return;
            if (failure != null) {
                running = false;
                cancel(tick);
                if (listener != null) listener.onError(failure);
                return;
            }
            // 被中途取消的思考不算"无着可走",不能把整场比对停掉
            if (aborted.get()) return;
            if (result == null || game.isFinished()) {
                stop();
                return;
            }
            applyUnchecked(result);
            if (listener != null) listener.onMoveApplied(player, ai.getName());
        }, delay);
    }

    private void post(Runnable action, long delay) {
        if (scheduler != null) {
            scheduler.postDelayed(action, delay);
        }
    }

    private void cancel(Runnable action) {
        if (scheduler != null) scheduler.removeCallbacks(action);
    }

    // 应用动作(动作类型由游戏实现保证)
    @SuppressWarnings("unchecked")
    private void applyUnchecked(Object action) {
        game.apply((A) action);
    }

    // 轻量调度抽象,避免 AI 框架直接依赖安卓 View
    public interface Scheduler {

        void postDelayed(Runnable action, long delayMillis);

        void removeCallbacks(Runnable action);

    }

}
