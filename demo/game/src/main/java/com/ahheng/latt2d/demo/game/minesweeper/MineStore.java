package com.ahheng.latt2d.demo.game.minesweeper;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

// 扫雷棋盘存储(Int32):区块边长 32,块坐标就是坐标 >> 5(算术移位,负数即 floor),块内偏移取低 5 位
// 只存已探索格子(翻开/插旗),未动的格子缺省就是 0
// 视窗压住的区块必驻内存;外扩一圈实时装载,离远的写盘卸载
// 有限盘不走这里(小盘数组直查),雷区另行放数组,这里只管探索状态
// 探索统计与对局状态(结束标记/种子/保护格/计时)都与块无关:构造时从 stats 文件读回,set 增量改动,flush 时写盘
// 序列化用自定义二进制(区块头 + 载荷长度前缀 + 逐格一字节,行主序),不用 Java 自带序列化
public class MineStore {

    private static final int CHUNK_BITS = 5; // 区块边长 = 1 << 5 = 32
    private static final int CHUNK = 1 << CHUNK_BITS;
    private static final int CHUNK_MASK = CHUNK - 1;
    private static final int MAX_LOADED = 32; // 内存活跃块上限(视窗块 + 外扩一圈,留余量)
    private static final int MAGIC = 0x4D4E5357; // "MNSW"
    private static final int VERSION = 1;

    // 格子状态位:翻开 | 插旗 | 爆雷 | 数字 0..8(存 2~5 位);终局亮雷走全局结束态判定,不逐格写状态
    public static final int BIT_REVEALED = 0x01;
    public static final int BIT_FLAGGED = 0x02;
    public static final int BIT_BOOM = 0x40;
    private static final int NUM_SHIFT = 2;
    private static final int NUM_MASK = 0x3C;

    public static boolean revealed(int state) {
        return (state & BIT_REVEALED) != 0;
    }

    public static boolean flagged(int state) {
        return (state & BIT_FLAGGED) != 0;
    }

    public static boolean boom(int state) {
        return (state & BIT_BOOM) != 0;
    }

    public static int number(int state) {
        return (state & NUM_MASK) >> NUM_SHIFT;
    }

    // 打包格子状态(翻开的零格就是 BIT_REVEALED)
    public static int pack(boolean revealed, boolean flagged, int number) {
        return (revealed ? BIT_REVEALED : 0) | (flagged ? BIT_FLAGGED : 0) | (number << NUM_SHIFT);
    }

    private final File dir; // 区块文件目录

    // 区块:32×32 逐格状态
    private static final class Chunk {
        final byte[] cells = new byte[CHUNK * CHUNK];
        boolean cached; // 是否驻留缓存(临时块用完即还池)
        boolean dirty; // 有待写盘的改动
    }

    // 活跃区块(get/put 都会提升 LRU 顺序,超限自动逐出队首兜底)
    private final LinkedHashMap<Long, Chunk> loaded = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Chunk> eldest) {
            if (size() <= MAX_LOADED) {
                return false;
            }
            writeChunk(eldest.getKey(), eldest.getValue());
            recycle(eldest.getValue());
            return true;
        }
    };

    // 区块对象池(还池前清零,取出的块必是干净的)
    private final java.util.ArrayDeque<Chunk> pool = new java.util.ArrayDeque<>();

    // 当前视口(区块坐标);外扩一圈内的块才驻留
    private boolean hasViewport;
    private long viewportCxStart;
    private long viewportCxEnd;
    private long viewportCyStart;
    private long viewportCyEnd;

    // 探索统计(翻开格数/旗数):持久记录,与块装卸无关;变动不频繁,BigInteger 足够
    private BigInteger revealedCount = BigInteger.ZERO;
    private BigInteger flagCount = BigInteger.ZERO;
    private boolean statsDirty; // 有待写盘的统计改动

    // 对局状态随存档走:结束标记/局种子/首点保护格/已计时间(重开可续可观察,靠它们复原雷局)
    private boolean overFlag;
    private long savedSeed;
    private int firstCol = -1;
    private int firstRow = -1;
    private long savedElapsed;
    private int densityPermille = 156; // 本局布雷密度(‰),新存档时写入,续档从存档读回

    public MineStore(File dir) {
        this.dir = dir;
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("无法创建扫雷区块目录: " + dir);
        }
        loadStats(); // 计数器与对局状态跟存档走,构造即读回
    }

    public BigInteger revealedCount() {
        return revealedCount;
    }

    public BigInteger flagCount() {
        return flagCount;
    }

    public boolean gameOver() {
        return overFlag;
    }

    public void setGameOver(boolean over) {
        overFlag = over;
        statsDirty = true;
    }

    public long seed() {
        return savedSeed;
    }

    public void setSeed(long seed) {
        savedSeed = seed;
        statsDirty = true;
    }

    public int firstCol() {
        return firstCol;
    }

    public int firstRow() {
        return firstRow;
    }

    // 首点保护格(没落首点存 -1,-1)
    public void setFirstCell(int col, int row) {
        firstCol = col;
        firstRow = row;
        statsDirty = true;
    }

    public int densityPermille() {
        return densityPermille;
    }

    public void setDensityPermille(int densityPermille) {
        this.densityPermille = Math.max(1, densityPermille);
        statsDirty = true;
    }

    public long elapsedMs() {
        return savedElapsed;
    }

    public void setElapsedMs(long ms) {
        savedElapsed = ms;
        statsDirty = true;
    }

    // 盘上是否有存档(统计文件在,或有任何区块文件)
    public boolean hasSave() {
        if (statsFile().exists()) {
            return true;
        }
        var files = dir.listFiles();
        return files != null && files.length > 0;
    }

    // 同步视口(由页面在重绘时回传布局模型):顺带把离远的块写盘卸载
    public void setViewport(int colStart, int rowStart, int colEnd, int rowEnd) {
        viewportCxStart = Math.min(colStart, colEnd) >> CHUNK_BITS;
        viewportCxEnd = Math.max(colStart, colEnd) >> CHUNK_BITS;
        viewportCyStart = Math.min(rowStart, rowEnd) >> CHUNK_BITS;
        viewportCyEnd = Math.max(rowStart, rowEnd) >> CHUNK_BITS;
        hasViewport = true;
        var it = loaded.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!nearViewportChunk(entry.getKey())) {
                if (entry.getValue().dirty) {
                    writeChunk(entry.getKey(), entry.getValue());
                }
                recycle(entry.getValue());
                it.remove();
            }
        }
    }

    // 读取格子状态(未探索返回 0)
    public int get(int col, int row) {
        var chunk = chunkOf(col, row);
        int state = chunk.cells[offset(col, row)] & 0xFF;
        if (!chunk.cached) {
            recycle(chunk); // 临时块用完即还池
        }
        return state;
    }

    // 写入格子状态(计数器随位变化增减)
    public void set(int col, int row, int state) {
        var chunk = chunkOf(col, row);
        int old = chunk.cells[offset(col, row)] & 0xFF;
        chunk.cells[offset(col, row)] = (byte) state;
        if (!revealed(old) && revealed(state)) {
            revealedCount = revealedCount.add(BigInteger.ONE);
            statsDirty = true;
        }
        if (!flagged(old) && flagged(state)) {
            flagCount = flagCount.add(BigInteger.ONE);
            statsDirty = true;
        }
        if (flagged(old) && !flagged(state)) {
            flagCount = flagCount.subtract(BigInteger.ONE);
            statsDirty = true;
        }
        if (chunk.cached) {
            chunk.dirty = true;
        } else {
            writeChunk(chunkKey(col, row), chunk); // 视口外的改动立刻落盘,不驻内存
            recycle(chunk);
        }
    }

    // 清空(内存 + 全部区块文件 + 统计 + 对局状态)
    public void clear() {
        loaded.clear();
        revealedCount = BigInteger.ZERO;
        flagCount = BigInteger.ZERO;
        overFlag = false;
        savedSeed = 0;
        firstCol = -1;
        firstRow = -1;
        savedElapsed = 0;
        densityPermille = 156;
        statsDirty = false;
        var files = dir.listFiles();
        if (files != null) {
            for (var file : files) {
                file.delete(); // 存档一并删掉,盘上与内存归零
            }
        }
    }

    // 脏块与统计全部落盘(页面切后台/销毁时调用)
    public void flush() {
        for (var entry : loaded.entrySet()) {
            if (entry.getValue().dirty) {
                writeChunk(entry.getKey(), entry.getValue());
            }
        }
        if (statsDirty) {
            saveStats();
        }
    }

    // 取格子所在块:缓存命中 / 视口附近装载驻留 / 视口外临时块(cached=false)
    private Chunk chunkOf(int col, int row) {
        long key = chunkKey(col, row);
        var chunk = loaded.get(key); // get 即提升 LRU 顺序
        if (chunk != null) {
            return chunk;
        }
        chunk = obtain();
        readChunk(key, chunk);
        if (!hasViewport || nearViewportChunk(key)) {
            chunk.cached = true;
            loaded.put(key, chunk); // 超限时回调里逐出最旧块兜底
        }
        return chunk;
    }

    // 是否在视口外扩一圈内(按区块坐标算,不按格子)
    private boolean nearViewportChunk(long key) {
        long cx = (int) (key >> 32);
        long cy = (int) key;
        return cx >= viewportCxStart - 1 && cx <= viewportCxEnd + 1
            && cy >= viewportCyStart - 1 && cy <= viewportCyEnd + 1;
    }

    private Chunk obtain() {
        var chunk = pool.pollFirst();
        return chunk != null ? chunk : new Chunk();
    }

    private void recycle(Chunk chunk) {
        Arrays.fill(chunk.cells, (byte) 0);
        chunk.dirty = false;
        chunk.cached = false;
        if (pool.size() < MAX_LOADED) {
            pool.addLast(chunk);
        }
    }

    private static long chunkKey(int col, int row) {
        return ((long) (col >> CHUNK_BITS) << 32) | ((row >> CHUNK_BITS) & 0xFFFFFFFFL);
    }

    // 区块内偏移(行主序;低 5 位,负坐标自动落在本块内)
    private static int offset(int col, int row) {
        return ((row & CHUNK_MASK) << CHUNK_BITS) | (col & CHUNK_MASK);
    }

    private static int cx(long key) {
        return (int) (key >> 32);
    }

    private static int cy(long key) {
        return (int) key;
    }

    private File fileOf(long key) {
        return new File(dir, "chunk_" + cx(key) + "_" + cy(key) + ".bin");
    }

    private File statsFile() {
        return new File(dir, "stats.bin");
    }

    // 读回存档:魔数校验,字段按序读,读不全当没有(增量赋值,读多少算多少)
    private void loadStats() {
        var file = statsFile();
        if (!file.exists()) {
            return; // 没有存档,从零开始
        }
        try (var in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            if (in.readInt() != MAGIC) {
                return; // 不认识的文件,当没有
            }
            in.readInt(); // 版本:只读不校验
            revealedCount = new BigInteger(readBytes(in));
            flagCount = new BigInteger(readBytes(in));
            overFlag = in.read() == 1;
            savedSeed = in.readLong();
            firstCol = in.readInt();
            firstRow = in.readInt();
            savedElapsed = in.readLong();
            if (in.available() >= 4) {
                int d = in.readInt();
                if (d > 0 && d < 1000) {
                    densityPermille = d;
                }
            }
        } catch (IOException | NumberFormatException e) {
            // 读不出来当没有,不中断对局
        }
    }

    // 写盘存档:统计 + 对局状态
    private void saveStats() {
        try (var out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(statsFile())))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            writeBytes(out, revealedCount.toByteArray());
            writeBytes(out, flagCount.toByteArray());
            out.write(overFlag ? 1 : 0);
            out.writeLong(savedSeed);
            out.writeInt(firstCol);
            out.writeInt(firstRow);
            out.writeLong(savedElapsed);
            out.writeInt(densityPermille);
            statsDirty = false;
        } catch (IOException e) {
            // 写失败留着下次 flush 再试
        }
    }

    private static void writeBytes(DataOutputStream out, byte[] bytes) throws IOException {
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static byte[] readBytes(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0 || len > 1024) {
            throw new IOException("统计字段长度异常: " + len);
        }
        var bytes = new byte[len];
        in.readFully(bytes);
        return bytes;
    }

    // 装载区块进指定对象:魔数/坐标校验,载荷带长度前缀——后续版本在尾部加字段不影响旧代码读取
    private void readChunk(long key, Chunk chunk) {
        var file = fileOf(key);
        if (!file.exists()) {
            return; // 池里取出的块本就是清零的,当空块
        }
        try (var in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            if (in.readInt() != MAGIC) {
                return; // 不认识的文件,当空块
            }
            in.readInt(); // 版本:只读不校验,新增内容靠载荷长度前缀向前兼容
            if (in.readInt() != cx(key) || in.readInt() != cy(key)) {
                return; // 坐标对不上,当空块
            }
            int len = in.readInt(); // 载荷字节数
            if (len < 0) {
                return;
            }
            // 只读自己认得的格子数,多出的(新版本字段)留在文件里不碰
            for (int i = 0; i < len; i++) {
                int b = in.read();
                if (b < 0) {
                    break; // 文件被截断,读到哪算哪
                }
                if (i < chunk.cells.length) {
                    chunk.cells[i] = (byte) b;
                }
            }
        } catch (IOException e) {
            // 读不出来当空块,不中断对局
        }
    }

    // 写盘:头部(魔数/版本/区块坐标/载荷长度) + 逐格字节
    private void writeChunk(long key, Chunk chunk) {
        try (var out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(fileOf(key))))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(cx(key));
            out.writeInt(cy(key));
            out.writeInt(chunk.cells.length); // 载荷长度:读取按长度走,尾部加字段向前兼容
            out.write(chunk.cells);
            chunk.dirty = false;
        } catch (IOException e) {
            // 写盘失败,块留在内存里继续用(下次逐出/flush 再试)
        }
    }

}
