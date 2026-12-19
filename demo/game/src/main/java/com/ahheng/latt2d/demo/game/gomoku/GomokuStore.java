package com.ahheng.latt2d.demo.game.gomoku;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

// Int32 棋盘存储:32×32 区块切分,活跃块驻内存(LRU),冷块落盘(每块一个文件),防大范围对局内存溢出
// 区块对象走对象池复用;视口外的块不驻留缓存,读写走临时块(改完立刻落盘)
// 对局状态(谁走/是否结束/手数/末手)与块无关:meta 文件持久,构造读回,setMeta 标脏,flush 落盘
// 序列化用自定义二进制(区块头 + 载荷长度前缀 + 逐格一字节,行主序),不用 Java 自带序列化
public class GomokuStore {

    private static final int CHUNK = 32; // 区块边长
    private static final int MAX_LOADED = 8; // 内存活跃块上限,超出把最久未用的写盘逐出
    private static final int MAGIC = 0x474D4B43; // "GMKC"
    private static final int VERSION = 1;

    private final File dir; // 区块文件目录
    private final File metaFile; // 对局状态文件

    // 区块:32×32 逐格颜色
    private static final class Chunk {
        final byte[] cells = new byte[CHUNK * CHUNK]; // 0 空 1 黑 2 白
        boolean cached; // 是否驻留缓存(临时块用完即还池)
        boolean dirty; // 有待写盘的改动
    }

    // 活跃区块(get/put 都会提升 LRU 顺序,超限自动逐出队首)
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

    // 当前视口(区块坐标);视口外的块不驻留
    private boolean hasViewport;
    private long viewportCxStart;
    private long viewportCxEnd;
    private long viewportCyStart;
    private long viewportCyEnd;

    // 对局状态(重开续局/观察用):{当前手, 结束, 手数, 有末手, 末手列, 末手行}
    private int metaPlayer;
    private boolean metaOver;
    private int metaMoves;
    private boolean metaHasLast;
    private int metaLastCol;
    private int metaLastRow;
    private boolean metaDirty;

    public GomokuStore(File dir) {
        this.dir = dir;
        this.metaFile = new File(dir, "meta.bin");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("无法创建棋盘区块目录: " + dir);
        }
        loadMeta();
    }

    // 写入对局状态(标脏,flush 落盘)
    public void setMeta(int player, boolean over, int moves, boolean hasLast, int lastCol, int lastRow) {
        metaPlayer = player;
        metaOver = over;
        metaMoves = moves;
        metaHasLast = hasLast;
        metaLastCol = lastCol;
        metaLastRow = lastRow;
        metaDirty = true;
    }

    // 读回对局状态(没有存档返回 null;棋盘内容本身在区块里,页面回填这些字段即可续局)
    public int[] readMeta() {
        if (!metaFile.exists()) {
            return null;
        }
        return new int[]{metaPlayer, metaOver ? 1 : 0, metaMoves,
            metaHasLast ? 1 : 0, metaLastCol, metaLastRow};
    }

    // 同步视口(由页面在重绘时回传布局模型)
    public void setViewport(int colStart, int rowStart, int colEnd, int rowEnd) {
        viewportCxStart = Math.floorDiv(Math.min(colStart, colEnd), CHUNK);
        viewportCxEnd = Math.floorDiv(Math.max(colStart, colEnd), CHUNK);
        viewportCyStart = Math.floorDiv(Math.min(rowStart, rowEnd), CHUNK);
        viewportCyEnd = Math.floorDiv(Math.max(rowStart, rowEnd), CHUNK);
        hasViewport = true;
    }

    // 读取格子颜色
    public int get(int col, int row) {
        var chunk = chunkOf(col, row);
        int color = chunk.cells[offset(col, row)] & 0xFF;
        if (!chunk.cached) {
            recycle(chunk); // 临时块用完即还池
        }
        return color;
    }

    // 写入格子颜色
    public void set(int col, int row, int color) {
        var chunk = chunkOf(col, row);
        chunk.cells[offset(col, row)] = (byte) color;
        if (chunk.cached) {
            chunk.dirty = true;
        } else {
            writeChunk(chunkKey(col, row), chunk); // 视口外的改动立刻落盘,不驻内存
            recycle(chunk);
        }
    }

    // 清空(内存 + 全部区块文件 + 对局状态)
    public void clear() {
        loaded.clear();
        metaPlayer = 0;
        metaOver = false;
        metaMoves = 0;
        metaHasLast = false;
        metaLastCol = 0;
        metaLastRow = 0;
        metaDirty = false;
        var files = dir.listFiles();
        if (files != null) {
            for (var file : files) {
                file.delete(); // 存档一并删掉,盘上与内存归零
            }
        }
    }

    // 脏块与对局状态全部落盘(页面切后台/销毁/退子页时调用);meta 最后写,不会领先于区块
    public void flush() {
        for (var entry : loaded.entrySet()) {
            if (entry.getValue().dirty) {
                writeChunk(entry.getKey(), entry.getValue());
            }
        }
        if (metaDirty) {
            saveMeta();
        }
    }

    // 读回对局状态:魔数校验,逐字段读,读不全当没有
    private void loadMeta() {
        if (!metaFile.exists()) {
            return; // 没有存档,从零开始
        }
        try (var in = new DataInputStream(new BufferedInputStream(new FileInputStream(metaFile)))) {
            if (in.readInt() != MAGIC) {
                return; // 不认识的文件,当没有
            }
            in.readInt(); // 版本:只读不校验
            metaPlayer = in.readInt();
            metaOver = in.read() == 1;
            metaMoves = in.readInt();
            metaHasLast = in.read() == 1;
            metaLastCol = in.readInt();
            metaLastRow = in.readInt();
        } catch (IOException e) {
            // 读不出来当没有,不中断对局
        }
    }

    // 写盘对局状态
    private void saveMeta() {
        try (var out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(metaFile)))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(metaPlayer);
            out.write(metaOver ? 1 : 0);
            out.writeInt(metaMoves);
            out.write(metaHasLast ? 1 : 0);
            out.writeInt(metaLastCol);
            out.writeInt(metaLastRow);
            metaDirty = false;
        } catch (IOException e) {
            // 写失败留着下次 flush 再试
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
        if (!hasViewport || nearViewport(col, row)) {
            chunk.cached = true;
            loaded.put(key, chunk); // 超限时回调里逐出最旧块
        }
        return chunk;
    }

    // 是否在视口附近(视窗外扩一圈区块,邻块判定/预取都算)
    private boolean nearViewport(int col, int row) {
        long cx = Math.floorDiv(col, CHUNK);
        long cy = Math.floorDiv(row, CHUNK);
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
        long cx = Math.floorDiv(col, CHUNK);
        long cy = Math.floorDiv(row, CHUNK);
        return (cx << 32) | (cy & 0xFFFFFFFFL);
    }

    // 区块内偏移(行主序;floorMod 处理负坐标)
    private static int offset(int col, int row) {
        return Math.floorMod(row, CHUNK) * CHUNK + Math.floorMod(col, CHUNK);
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
