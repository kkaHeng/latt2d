# API 文档

汉语 | [English](en/API.md)

> 本文档内容由 AI 生成。

## LattView / LattLayout

《天方》有两个渲染端：`LattView`（Canvas 自绘）和 `LattLayout`（原生子 View）。两者的渲染方式完全不同，但对外 API 基本一致——因为公共契约都收敛在接口 `AndroidViewRenderer` 里。下文把两者统称为「渲染端」，不同的地方会单独点出来。

- 逻辑坐标是真正的二维坐标，支持 **Int32 全域**（含 `Integer.MIN_VALUE` 与 `Integer.MAX_VALUE`）与负数坐标，不强制 0 为原点。
- 尺寸、偏移、坐标参数一律为像素（px），坐标区间默认都是**闭区间**。
- 渲染端内部已经挂载了一整套默认服务栈，日常用视图上的方法即可。需要换容器、接管生命周期或魔改引擎时，再通过 `getServiceManager()` 直接取服务操作（见后文「服务」章节）。

### 基本操作

- `void sync(float dx, float dy)`  
帧间高频滚动，按像素增量移动内容，距离无关、性能开销只跟进出视窗的行列数有关。

- `void seek(int col, int row, float dx, float dy)`  
跳转到指定逻辑坐标，并指定初始像素偏移（偏移有效范围为 `(-起始单元格尺寸, 0]`）。

- `void seek(int col, int row)`  
跳转到指定逻辑坐标，初始偏移为 0。

- `void snap()`  
把视窗吸附回合法数据范围（贴边对齐）。修改了适配器边界后调用。

> 注意两个细节：  
> 1. 渲染端上的 `seek` 和 `snap` 不会立刻改画面，而是记录下来并 `requestLayout()`，**延迟到下一次 `onLayout` 执行**；`seek` 会取消待执行的 `snap`，`snap` 会取消待执行的 `seek` 并停掉惯性动画。想要立即执行请直接调 `getScheduler().seek(...)`。  
> 2. `seek` 目标越出适配器边界时会**保持原视窗不动**，不会硬把你夹到边界上。有冻结列/行时，目标会被钳制到第一条可滚动列/行。

- `boolean isEmpty()`  
检查数据范围是否为空（左边界 > 右边界，或上边界 > 下边界，或未设置适配器）。

- `boolean isAtLeftBound()` / `boolean isAtTopBound()` / `boolean isAtRightBound()` / `boolean isAtBottomBound()`  
检查视窗是否已触及对应的像素级数据边界。

- `void cancelAnimator()`  
停止惯性滚动动画。

- `void cancelUserInput()`  
取消当前一切用户输入操作（包括正在进行的滚动和惯性动画）。

- `boolean isInteracting()`  
手指是否正在拖动网格。

- `boolean isFlinging()`  
是否处于惯性滚动中（手指已抬起，画面还在滑行）。

### 滚动开关与拦截

- `void setHorizontalScrollEnabled(boolean enabled)` / `boolean isHorizontalScrollEnabled()`  
设置/检查横向滚动开关，默认开启。

- `void setVerticalScrollEnabled(boolean enabled)` / `boolean isVerticalScrollEnabled()`  
设置/检查纵向滚动开关，默认开启。

- `void setFlingEnabled(boolean enabled)` / `boolean isFlingEnabled()`  
设置/检查松手后的惯性滑行开关，默认开启。关闭时会立刻停止正在进行的惯性滚动。

- `void requestDisallowInterceptTouchEvent(boolean disallowIntercept)`  
申请不拦截触摸事件，让单元格接管完整手势。`LattLayout` 会同时通知上层父容器和内部的输入处理器。

### 适配器与调试面板

- `Adapter getAdapter()`  
获取当前适配器（`LattView.Adapter` 或 `LattLayout.Adapter`）。

- `void setAdapter(Adapter adapter)`  
设置适配器。会取消当前手势、重置到冷启动状态并清空旧的更新请求队列。布局过程中禁止调用（会抛 `IllegalStateException`）。

- `void setDebugPanelEnabled(boolean enabled)` / `boolean isDebugPanelEnabled()`  
设置/检查调试面板开关，默认关闭。调试面板只在开启期间存在实例，关闭即注销。`LattLayout` 开启面板期间会临时把 `clipToPadding` 设为 `false`（关闭后恢复原值），避免面板被内边距裁掉。

### 尺寸与测量

- `int getColWidth(int col)` / `int getRowHeight(int row)`  
查询指定列的最终列宽、指定行的最终行高。查询结果不受当前是否开启测量影响。

- `int getDefaultWidth()` / `int getDefaultHeight()`  
获取默认列宽/行高。构造渲染端时会初始化为 **80dp × 45dp**。

- `void setDefaultWidth(int width)` / `void setDefaultHeight(int height)`  
设置默认列宽/行高。

- `void setUserWidth(int col, int width, int gravity)` / `void setUserHeight(int row, int height, int gravity)`  
手动设置指定列宽/行高，并指定对齐补偿方式。  
`width`/`height` **不能小于 0**，传 `0` 是合法的——可以用来隐藏整列/整行。调用前必须先设置适配器且坐标在适配器范围内，否则抛异常。

- `void deleteUserWidth(int col, int gravity)` / `void deleteUserHeight(int row, int gravity)`  
删除手动设置的列宽/行高，回退到测量尺寸或默认尺寸。

- `void setMeasureMode(int mode)` / `int getMeasureMode()`  
设置/获取测量模式。切换测量模式后旧的测量结果作废，并请求全量更新。

> 尺寸优先级：**用户手动设置的尺寸 > 测量出的尺寸 > 默认尺寸**。修改尺寸时，视窗内的实例会同步重排，偏移会按指定的 `gravity` 自动补偿，避免画面猛跳。合并块的宽高是组成它的轨道尺寸之和，跨过该块的单列宽/行高变化会按差值增量补偿。

测量模式常量（定义在 `AndroidViewRenderer` 与 `LayoutEngine` 中）：

- `MEASURE_MODE_NONE`（0）：不测量，只用用户尺寸或默认尺寸。
- `MEASURE_MODE_WIDTH`（1）：自动测量列宽，行高走用户尺寸或默认尺寸。
- `MEASURE_MODE_HEIGHT`（2）：自动测量行高，列宽走用户尺寸或默认尺寸。

尺寸对齐常量（`gravity` 参数取值）：

- `DIMEN_NO_SYNC`（0）：不同步补偿。
- `DIMEN_GRAVITY_CENTER`（1）：两侧均匀扩展或收缩（居中）。
- `DIMEN_GRAVITY_START`（2）：左侧/上侧不动，右侧/下侧变化。
- `DIMEN_GRAVITY_END`（3）：右侧/下侧不动，左侧/上侧变化。

### 数据更新

- `void update(int col, int row)`  
刷新指定单元格。

- `void updateRange(int colStart, int rowStart, int colEnd, int rowEnd)`  
刷新矩形区域（闭区间）内的单元格，区间非法（左 > 右或上 > 下）直接忽略。

- `void updateCol(int col)`  
刷新指定列。

- `void updateRow(int row)`  
刷新指定行。

- `void updateAll()`  
全量刷新，最省事，优先级最高。

> 更新请求会进入 FIFO 队列，在布局阶段由 `UpdateService.flush()` 统一消费。请求原样入队、不做矩形融合；一旦入队了 `updateAll`，它会清空前面的队列并独占尾部，在它被消费之前，后续局部更新请求一律拒绝入队（已经被全量覆盖了，没必要重复刷）。

### 合并单元格

- `MergeRect merge(int col, int row, int spanCols, int spanRows)`  
以 `(col, row)` 为左上角主格，合并 `spanCols` 列、`spanRows` 行，返回合并矩形。1×1 视为未合并，返回 `null`。

- `MergeRect mergeRect(int colStart, int rowStart, int colEnd, int rowEnd)`  
合并指定轨道闭区间。

- `boolean unmerge(int col, int row)`  
拆分包含指定轨道坐标的合并块，未命中返回 `false`。

- `boolean unmergeMaster(int masterCol, int masterRow)`  
按主格坐标拆分合并块，未命中返回 `false`。

- `void clearMerges()`  
清空全部合并关系。

- `boolean hasMerges()` / `int getMergeCount()`  
是否存在跨多格的合并关系 / 获取合并块数量。

- `MergeRect getMergeAt(int col, int row)`  
获取包含指定轨道坐标的合并矩形，未合并返回 `null`。

- `MergeManager getMergeManager()`  
获取合并管理器服务（更多查询接口见「MergeManager」章节）。

> **主格唯一，虚格共享**：合并块左上角是主格，只有主格拥有 `LattHolder` 实例，其余虚格不创建实例；对虚格坐标调用 `getActiveHolder(col, row)` 拿到的也是主格实例，绑定数据时收到的 `(col, row)` 恒为主格坐标。  
> 规则只有两条：**互不重叠的严格矩形**，**不能跨越冻结线**。重叠或超出适配器边界会抛 `IllegalArgumentException`。合并拓扑变更只允许在布局空闲时执行；视图上的 `merge*`/`unmerge*`/`clearMerges` 已经在内部帮你调好了 `updateAll()`。视窗外尺寸变更或边界变化时会自动清理非法/跨界合并块。

### 冻结窗格

- `void setFreezeCols(int count)` / `int getFreezeCols()`  
设置/获取冻结列数（从适配器左边界起算的列数）。

- `void setFreezeRows(int count)` / `int getFreezeRows()`  
设置/获取冻结行数（从适配器上边界起算的行数）。

- `int getFreezeWidth()` / `int getFreezeHeight()`  
获取冻结区的实际像素宽/高（不超过当前内容区尺寸）。

- `void clearFreeze()`  
清除全部冻结行和冻结列。

- `FreezePanes getFreezePanes()`  
获取冻结窗格服务，细粒度控制见「FreezePanes」章节。

> 引擎内部把画面分成四个窗格：主体、左上角固定区、顶部横向滚动区、左侧纵向滚动区。三个副窗格共享主视窗的服务栈和实例池。冻结数在数据边界内从边界开始数——左边界不是 0 也会从 `getLeftBound()` 数起。

#### 冻结分割线

- `FreezePaneDividerStyle getFreezePaneDividerStyle()` / `void setFreezePaneDividerStyle(FreezePaneDividerStyle style)`  
获取/设置冻结分割线样式，默认是主题次要文字色的 `1dp` 细线（`LineFreezePaneDividerStyle`）。设为 `null` 则不画分割线。

- `void drawFreezePaneDivider(Canvas canvas)`  
在给定的 `Canvas` 上按当前视窗和冻结尺寸画出分割线（内置两个渲染端已在绘制内容后自动调用，自定义渲染端可手动调用）。

### 缓存区（濒死区与预取区）

两个缓存区互补：**濒死向后留，预取向前抢**。濒死区暂存刚离开视窗的实例，回滚时直接拉回来省去重新创建和绑定；预取区朝运动方向的前方提前创建并绑定好实例，进视窗时直接转正。

- `void setDyingEnabled(boolean enabled)` / `boolean isDyingEnabled()`  
设置/检查是否启用濒死区，默认开启。

- `void setPrefetchEnabled(boolean enabled)` / `boolean isPrefetchEnabled()`  
设置/检查是否启用预取区，默认开启。

- `void setPrefetchExpand(int expand)`  
设置预取区向运动前方扩展的层数，默认 1。

- `void setPrefetchCount(int count)`  
设置每帧最多消费的预取任务数（每帧预算），默认 8。数值越大进窗越丝滑，但单帧创建成本越高；低端机可适当调低。

### 查询与坐标换算

- `BaseLattHolder getActiveHolder(int col, int row)`  
获取指定坐标的活跃实例。不在视窗内返回 `null`；若坐标在合并块的虚格上，返回该块的主格实例。

- `int getActiveCount()` / `int getRecycledCount()`  
获取当前活跃实例数量 / 回收池中的实例数量。

- `LayoutModel getLayoutModel()`  
获取当前布局模型的**副本**，推荐日常读取使用。

- `LayoutModel getOriginalLayoutModel()`  
获取引擎内部的原始布局模型引用。**不要修改它**，改了就是直接污染引擎状态。

- `float getColX(int col)` / `float getRowY(int row)`  
推算目标列/行在视图坐标系下的起始像素位置（含 `paddingLeft`/`paddingTop` 和冻结区宽度）。若目标落在冻结区域内，直接按冻结区坐标计算。

- `int findColumn(float x)` / `int findRow(float y)`  
根据视图坐标（含 Padding 区域）反推落点的列号/行号。

> 坐标换算方法的适用边界：  
> 这四个换算方法本质上是从当前视窗锚点出发 `while` 逐格累加尺寸，**适合视窗附近的点击命中和局部定位，不适合对远离视窗的坐标频繁调用**（距离越远迭代越长，也不支持推算冻结边界外侧不可达的方向）。  
> 算不出来时它们**不会返回 `-1` 或 `NaN`，而是直接抛异常**：引擎/尺寸服务/适配器没挂载或边界非法抛 `IllegalStateException`；目标超出适配器范围抛 `IllegalArgumentException`；像素坐标找不到落点抛 `NoSuchElementException`。点击命中场景建议 `try { ... } catch (RuntimeException e)` 兜底（`LattView` 内部就是这么干的）。

### 两端差异与专属 API

#### 构造与基础 View 行为

- `LattView(Context context)` / `LattView(Context context, AttributeSet attrs)`  
- `LattLayout(Context context)` / `LattLayout(Context context, AttributeSet attrs)`

- `void setPadding(int left, int top, int right, int bottom)`  
设置内边距并同步更新视窗可用范围。

- `void requestLayout()`  
请求布局。如果当前正处于布局事务作用域（`LayoutScope` 深度不为 0）中，请求会被暂存，等事务闭合后再统一执行，避免重入。

- `void computeScroll()`  
驱动惯性滚动（两个类都已经重写好了，正常系统机制会自动调用）。

- `ServiceManager getServiceManager()` / `Scheduler getScheduler()`  
获取服务管理器与核心调度器，通往全部服务的入口。

#### 触摸事件差异

- `LattView`：自己消费触摸。手指按下时按落点命中单元格并绑定指针，把**坐标平移到单元格本地**的 `MotionEvent` 传给 `LattView.LattHolder`。一旦手指拖动距离超过 `touchSlop` 且未申请不拦截，就取消点击/长按候选并转入网格滚动。多指按下可分别命中不同的单元格。
- `LattLayout`：标准 Android `ViewGroup` 事件分发，触摸先交给子 View `contentView`。网格开始滚动（`isInteracting()` 为真）且单元格未申请 `disallowIntercept` 时，`onInterceptTouchEvent` 会拦截后续事件转为滚动。相关标准回调均已重写：`boolean dispatchTouchEvent(MotionEvent event)`（优先分发给调试面板、驱动输入处理器与边缘效果）、`boolean onInterceptTouchEvent(MotionEvent ev)`、`boolean onTouchEvent(MotionEvent event)`。

#### LattView.LattHolder（画布端单元格）

自绘单元格通过继承 `LattView.LattHolder` 并重写以下方法来画自己、响应交互：

- `void onDraw(Canvas canvas)`  
绘制单元格内容。传入的画布**已经平移到单元格左上角并裁剪好了 `getWidth() × getHeight()` 区域**，直接从 `(0, 0)` 画即可。

- `void draw(Canvas canvas)`  
包装 `onDraw` 的绘制入口（负责 `save`/`clipRect`/`restore`），一般不需要覆写。

- `void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height)`  
默认实现是直接 `setMeasuredDimension(width, height)` 接受给定尺寸，需要内容自适应测量时再覆写。

- `void onTouchEvent(MotionEvent event)`  
单元格收到的触摸事件（坐标已转换为相对单元格左上角的本地坐标）。

- `void onClick()` / `void onLongClick()`  
单元格被点击 / 被长按。长按判定超时固定为 **400ms**，按下后移动超过 `touchSlop` 或滚动手势接管时会自动取消长按。

- `void dispatchTouch(MotionEvent event)` / `void cancelTouch()`  
触摸分发入口与取消触摸状态（一般由渲染端内部调用；有子元素需要手动分发或主动取消手势时可用）。

- `void requestDisallowInterceptTouchEvent(boolean disallowIntercept)`  
请求宿主 `LattView` 不要拦截后续触摸事件（例如单元格内绘图、拖滑块）。

- `void onRecycled()`  
默认实现会取消未触发的长按回调并解绑宿主视图引用。覆写它释放自己的资源时，建议保留 `super.onRecycled()`。

- `void invalidate()`  
请求宿主 `LattView` 重绘。

#### LattLayout.LattHolder（原生 View 单元格）

- `LattHolder(View view)`  
包装一个安卓原生 `View` 作为单元格内容，`view` 不能为 `null`。对应公开只读字段 `public final View contentView`。

- `void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height)`  
默认调用 `contentView.measure(...)`（固定方向用 `EXACTLY`，非固定方向用 `UNSPECIFIED`）并采用其测量结果。

- `void onLayout(float left, float top, int width, int height)`  
默认直接 `contentView.layout(...)` 摆放原生 View。

- `float getLeft()` / `float getTop()`  
直接返回 `contentView.getLeft()` / `getTop()`——原生 View 的实际摆放位置就是排版与事件变换的最终依据。

- `void invalidate()`  
调用 `contentView.invalidate()` 刷新原生 View。

原生 View 的点击、长按、手势直接在你的 `contentView`（比如 `TextView`、`Button` 或自定义 View）上用标准安卓监听接口写就行。需要自定义回收清理逻辑时可以覆写 `BaseLattHolder` 的 `onRecycled()`；视图离开窗格时引擎会自动把它从父 `ViewGroup` 中移除。

## 适配器（Adapter / BaseLattAdapter）

两个渲染端各自的嵌套抽象类 `LattView.Adapter`、`LattLayout.Adapter` 都继承自 `BaseLattAdapter<T extends BaseLattHolder>`，风格与 `RecyclerView.Adapter` 相似。

- `abstract T onCreateLattHolder(int type)`  
创建指定类型的单元格实例。**返回 `null` 表示该坐标是稀疏单元格**——引擎允许不创建，后续也不会给它派发 `onBindLattHolder`。

- `abstract void onBindLattHolder(T holder, int col, int row)`  
把数据绑定到单元格。`holder` 保证不为 `null`（稀疏单元格根本不会走到这里），`col`/`row` 为逻辑坐标（合并块内恒为主格坐标）。

- `int getHolderType(int col, int row)`  
获取指定坐标的单元格类型，默认返回 `0`。相同类型的实例才会从回收池复用。

- `int getLeftBound()` / `int getTopBound()` / `int getRightBound()` / `int getBottomBound()`  
数据边界（闭区间），默认分别为 `Integer.MIN_VALUE`、`Integer.MIN_VALUE`、`Integer.MAX_VALUE`、`Integer.MAX_VALUE`（即默认就是 Int32 全域）。

- `boolean contains(int col, int row)` / `boolean contains(int left, int top, int right, int bottom)`  
检查单个坐标或矩形区域是否完全落在适配器边界内。

- `boolean containsCol(int col)` / `boolean containsRow(int row)`  
检查列号/行号是否在适配器边界内。

## 单元格基类（BaseLattHolder）

`LattView.LattHolder` 与 `LattLayout.LattHolder` 的共同父类，也可以直接继承它实现自己的承载方式。

- `void measure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height)`  
测量入口（内部调用 `onMeasure`）。`hasFixedWidth`/`hasFixedHeight` 为 `true` 时，`width`/`height` 是确定尺寸；为 `false` 时属于**探测性测量**，传入的是基准尺寸（用户表 > 默认值），单元格可以按内容自行测量，也可以直接复用该基准值。

- `void setMeasuredDimension(int width, int height)`  
在 `onMeasure` 中设置期望尺寸。若不覆写 `onMeasure`，`measure` 会自动把固定方向的尺寸写进测量结果。

- `int getMeasuredWidth()` / `int getMeasuredHeight()`  
获取测量出的宽/高。

- `void layout(float l, float t, int w, int h)` / `void onLayout(float l, float t, int w, int h)`  
摆放单元格：更新记录的位置尺寸并回调 `onLayout`。一般不覆写 `layout`，覆写 `onLayout` 响应排版。

- `int getWidth()` / `int getHeight()` / `float getLeft()` / `float getTop()`  
获取实际布局宽、高，以及在视窗坐标系下的位置（含基础偏移与内边距）。

- `int getCol()` / `int getRow()` / `int getType()`  
获取实例当前绑定的列号、行号、类型。合并块中虚格共用主格实例，因此这里恒为主格坐标。

- `void onEnter()` / `void onExit()`  
实例被加入视窗 / 被移出视窗时的生命周期回调（默认空实现）。

- `void onRecycled()`  
实例被回收到回收池时调用，在这里释放大对象或解绑外部监听（默认空实现）。

- `abstract void invalidate()`  
请求重绘，由具体子类实现。

- `int getRenderStamp()` / `void setRenderStamp(int renderStamp)`  
排版/绘制去重戳。合并块跨多个轨道槽位时一轮只排/画一次（内部机制使用，自定义渲染端可复用）。

## 单元格事件监听器（LattHolderEventListener）

通过渲染端的 `addLattHolderEventListener(listener)` / `removeLattHolderEventListener(listener)` 订阅或移除。

- `void onEnter(BaseLattHolder holder)`  
单元格进入视窗。

- `void onExit(BaseLattHolder holder)`  
单元格离开视窗（若开启濒死区，此时它进入了濒死区而不是立刻回收）。

- `void onRecycled(BaseLattHolder holder)`  
单元格被回收到回收池。

> 监听器回调通过 `EventListenerManager` 派发，只做顺序无关的副作用（比如统计、记日志），不要在一个监听者里依赖另一个监听者先执行。

## 布局模型（LayoutModel）

引擎每一轮 diff 后输出的可见窗口描述。`getLayoutModel()` 拿到的是它的副本，可以随便读。

- `int colStart` / `int rowStart`  
可见区域起始列/行（闭区间），初始为 0。

- `int colEnd` / `int rowEnd`  
可见区域结束列/行（闭区间），初始为 -1；`start > end` 表示空范围。

- `float offsetX` / `float offsetY`  
可见锚点单元格相对视窗起点的像素偏移，取值范围在 `(-锚点尺寸, 0]` 区间内（视窗被边界夹住时可以为正或更大）。

- `int contentWidth` / `int contentHeight`  
当前模型覆盖的内容像素尺寸（通常略大于视窗）。

- `LayoutModel newInstance()`  
创建一份当前状态的深拷贝副本。

- `void copyTo(LayoutModel model)`  
把当前状态复制到指定模型中。

- `void reset()`  
重置为初始空状态。

- `boolean isEmpty()`  
检查模型是否为空范围。

---

## 服务（Service / Key / ServiceManager）

引擎的内核不是一个巨型类，而是一组挂在 `ServiceManager` 上的服务。两个渲染端默认通过 `LattScheduler.init(ServiceManager)` 挂载以下 12 个核心服务，再由渲染端自己补挂 `Viewport`、`UserInputHandler`、`UserInputEdgeEffect`：

`Scheduler`、`LayoutEngine`、`EventListenerManager`、`LayoutScope`、`HolderManager`、`DyingHolderManager`、`PrefetchHolderManager`、`MeasureManager`、`SizeManager`、`MergeManager`、`UpdateService`、`FreezePanes`。

> 自定义渲染端接入引擎时：创建 `LattScheduler` 并调用 `scheduler.init(serviceManager)`，然后注册你自己实现的 `Viewport`（告诉引擎怎么挂载、卸载、绑定、创建你的单元格）与 `UserInputHandler`（处理平台手势输入），并订阅 `LayoutScope.LayoutEventListener` 在事务闭合后触发刷新。两个内置渲染端就是这么写的。

每个服务接口都有一个静态常量 `KEY`（`Key<接口类型>`），凭它从 `ServiceManager` 里取实例。

### 类型键（Key<T>）

- `static <T> Key<T> of(String name, Class<T> clazz)`  
创建类型键。`name` 非空、`clazz` 非空；按 `(name, clazz)` 判等。每个服务接口自带的 `KEY` 直接拿来用即可，自定义服务请起不冲突的 `name`。

- 公开字段：`String name`（键名）、`Class<T> clazz`（期望服务类型）、`int hash`（预计算的非负哈希，供缓存槽位使用）。

### 服务生命周期（Service）

- `default void onRegisted(ServiceManager manager)`  
服务被注册到管理器时回调（默认空实现）。

- `default void onUnregisted(ServiceManager manager)`  
服务被注销时回调，在这里清理自身状态（默认空实现；`LayoutEngine` 默认会在此时 `reset()`）。

自定义服务推荐继承 `BaseService`，它帮你保存并清理 `ServiceManager` 引用：

- `ServiceManager getServiceManager()`  
获取当前挂载的服务管理器。

- `<T extends Service> T getService(Key<T> key)`  
获取其他服务（未注册返回 `null`，未挂载到管理器抛 `IllegalStateException`）。

- `<T extends Service> T getServiceNotNull(Key<T> key)`  
安全获取其他服务（未注册抛异常）。

### 服务管理器（ServiceManager）

`get` 使用直接映射槽缓存（键哈希定槽、命中直读，未命中查表回填），热路径上非常便宜，且 `get` 时不做动态类型强转——类型一致性只在注册和注销时校验。

- `<T extends Service> T get(Key<T> key)`  
获取服务实例，未注册返回 `null`。

- `<T extends Service> T getServiceNotNull(Key<T> key)`  
获取服务实例，不存在抛 `NullPointerException`。

- `<T extends Service> void register(Key<T> key, T service)`  
注册服务。若该键已有旧实例会先注销旧实例，再挂载新实例并触发其 `onRegisted`。`service` 必须是 `key.clazz` 的实例，否则抛 `IllegalArgumentException`。

- `void unregister(Key<? extends Service> key)`  
注销指定服务并触发 `onUnregisted`（不存在则无事发生）。

- `void unregisterAll()`  
注销全部服务并逐个触发 `onUnregisted`。

> **替换默认服务的姿势**：实现对应接口后调用 `serviceManager.register(MyService.KEY, myImpl)`，旧实例会自动先走 `onUnregisted` 退场。如果你在布局事务进行中替换核心服务，请自行评估渲染端与调度器里缓存的旧引用是否受影响（最稳妥是在布局空闲时替换）。

## 调度器（Scheduler）

核心事务调度器。默认实现 `LattScheduler` 负责把布局引擎、冻结窗格、单元格管理、尺寸管理、更新队列组织进一个个完整的 `LayoutScope` 事务里。

- `void init(ServiceManager manager)`  
绑定服务管理器并注册默认的 12 个核心服务。若之前已挂载过其他管理器，会先注销旧管理器上的全部服务。

- `void setAdapter(BaseLattAdapter adp)`  
设置/替换适配器（清空旧单元格、尺寸记录与合并拓扑，重建数据域）。

- `void sync(float dx, float dy)`  
帧间增量滚动（立即作用于引擎与冻结窗格）。

- `void seek(int col, int row, float dx, float dy)` / `default void seek(int col, int row)`  
立即执行距离无关跳转。越出适配器边界的坐标会被忽略（保持原视窗不变）；存在冻结区时目标自动钳制到第一条可滚动列/行。

- `void snap()`  
将视窗吸附回合法数据边界内。

- `void setMeasureMode(int mode)`  
设置测量模式（切换后清空旧测量结果并请求全量刷新）。

- `int getRefreshLeft()` / `int getRefreshTop()` / `int getRefreshRight()` / `int getRefreshBottom()`  
获取本轮刷新范围：视窗、濒死区、预取区的最大包围盒（未记录濒死/预取范围时由视窗兜底）。

- `ServiceManager getServiceManager()`  
获取当前绑定的服务管理器。

- `int getWindowLeft()` / `int getWindowTop()` / `int getWindowWidth()` / `int getWindowHeight()`  
获取当前可视内容区（不含内边距）的起始坐标与尺寸。

- `int getWindowRight()` / `int getWindowBottom()`  
获取可视内容区右缘/下缘（即 View 宽度 - 右内边距、View 高度 - 下内边距）。

- `void setViewSize(int width, int height)`  
设置整个 View 的尺寸（含 Padding）。

- `int getViewWidth()` / `int getViewHeight()`  
获取整个 View 的宽/高（含 Padding）。

- `void setWindowRect(int left, int top, int right, int bottom)`  
设置视窗内容区边界（例如传入 `paddingLeft`、`paddingTop`、`width - paddingRight`、`height - paddingBottom`）。

- `boolean isEmpty()`  
检查适配器边界是否为空。

## 布局引擎（LayoutEngine）

纯数学与状态机核心，不依赖具体 View 渲染方式。引擎内部的 `offset` 取值范围为 `(-起始锚点尺寸, 0]`。

- `boolean sync(float dx, float dy)`  
按像素增量滚动视窗，返回视窗状态是否发生变化。正数使内容向对应正方向移动。

- `boolean seek(int col, int row, float dx, float dy)` / `default boolean seek(int col, int row)`  
将视窗原点定义到指定坐标与偏移，返回是否成功（目标越界返回 `false` 并保持原状态）。

- `void updateWidth(int col, int oldWidth, int newWidth, int gravity)`  
列宽从 `oldWidth` 变为 `newWidth` 后的视窗位移补偿。

- `void updateHeight(int row, int oldHeight, int newHeight, int gravity)`  
行高变化后的视窗位移补偿。

- `void updateSize(int col, int oldWidth, int newWidth, int hGravity, int row, int oldHeight, int newHeight, int vGravity)`  
同时变更列宽与行高时的合并补偿（两个方向只扰动一次）。

- `LayoutModel getLayoutModel()`  
获取引擎内部输出的布局模型引用（**不是副本，别改字段**）。

- `boolean isAtLeftBound()` / `isAtTopBound()` / `isAtRightBound()` / `isAtBottomBound()`  
像素级边界触碰检查。

- `void reset()`  
重置视窗状态。

- `int getWindowWidth()` / `int getWindowHeight()` / `void setWindowWidth(int width)` / `void setWindowHeight(int height)`  
读取或设置引擎工作视窗宽高。

- `int getMeasureMode()` / `void setMeasureMode(int mode)`  
读取或设置测量模式（常量 `MEASURE_MODE_NONE` / `WIDTH` / `HEIGHT`）。

坐标编码静态方法（把二维 Int32 压进一个 `long` 的降维打击）：

- `static long toId(int col, int row)`  
编码坐标：`(col << 32) | (row & 0xFFFFFFFFL)`。

- `static int col(long id)` / `static int row(long id)`  
从编码中提取列号 / 行号。

> 内部接口：`BoundaryInterface`（闭区间边界读取 `getLeftBound`/`getTopBound`/`getRightBound`/`getBottomBound`）与 `PlatformInterface`（平台回调：`loadCol`/`loadRow`/`enter`/`exit`/`getColWidth`/`getRowHeight`/`onPreDiff`/`onPostDiff`）供调度器与副视窗协作使用，普通业务层无需直接触碰。

## 单元格管理器（HolderManager）

管理活跃实例与按类型分桶的回收池。主键统一使用 `LayoutEngine.toId(col, row)` 编码。

- `void enter(int col, int row)`  
主视窗单元格入职：优先从濒死区拉取，其次从预取区或回收池获取，最后通过适配器创建；随后完成绑定与测量。

- `void exit(int col, int row)`  
主视窗单元格离职：启用濒死区则移入濒死区，否则直接回收到回收池。

- `void enterSecondary(int col, int row)` / `void exitSecondary(int col, int row)`  
副窗格单元格入职/离职。副窗格离职**不进濒死区**，直接回收。

- `void recycle(BaseLattHolder holder)`  
回收指定实例（移除出活跃表并归还回收池）。

- `BaseLattHolder obtain(int type)`  
复用或创建指定类型的实例（不执行绑定流程，供测量、内部逻辑取用）。

- `BaseLattHolder getActiveHolder(int col, int row)`  
获取活跃实例；虚格坐标返回合并块主格实例；不存在返回 `null`。

- `void rebuild(int col, int row)`  
原地重建指定坐标的单元格。**只重建视窗内的**；位于濒死区或预取区里的实例会被直接回收，等真正进窗时自然重建。

- `default void updateHolder(int col, int row, LongSet visited)`  
局部刷新入口（`visited` 记录本次已处理的逻辑坐标，用于去重，含合并块虚格坐标）。

- `void updateColWidth(int col, int newWidth)` / `void updateRowHeight(int row, int newHeight)`  
列宽/行高变化后，刷新受影响活跃实例的尺寸。

- `default void remeasureMergedOnCol(int col, int oldWidth, int newWidth)` / `default void remeasureMergedOnRow(int row, int oldHeight, int newHeight)`  
跨过该列/行的活跃合并块按差值增量补偿总宽/高并重新测量（默认空实现，由默认 `LattHolderManager` 实现）。

- `default void setTargetWindow(int colStart, int rowStart, int colEnd, int rowEnd)`  
记录本轮 diff 的目标视窗闭区间：合并块只要有部分虚格仍与目标视窗相交就不离职，规避整块实例在边缘抖动时被反复销毁重建。

- `void recycleData()`  
回收全部数据池实例。

- `void setActiveHolders(LongObjectMap<BaseLattHolder> map)` / `void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map)`  
替换活跃实例表 / 回收池存储。

- `int getActiveCount()` / `int getRecycledCount()`  
获取活跃实例数 / 回收池中的实例数。

- `void clear()`  
清空全部实例与回收池。

## 濒死区（DyingHolderManager）

- `void setEnabled(boolean enabled)` / `boolean isEnabled()`  
开关濒死区，默认开启。关闭时回收全部暂存实例。

- `void setDyingExpand(int expand)` / `int getDyingExpand()`  
设置/获取濒死区向外扩展的层数（默认 1）。

- `int getDyingLeft()` / `int getDyingTop()` / `int getDyingRight()` / `int getDyingBottom()`  
获取当前濒死区逻辑范围（关闭时保持与视窗一致）。

- `void clip(int colStart, int rowStart, int colEnd, int rowEnd)`  
按给定视窗范围与扩展层数裁剪濒死区，把超出保留范围的实例回收到池中。合并块按完整矩形与保留框相交判定保留。

- `void push(BaseLattHolder holder)`  
把实例放入濒死区。

- `BaseLattHolder pull(long id)`  
按主格编码把实例移出濒死区并返回（不存在返回 `null`）。

- `BaseLattHolder peek(long id)` / `boolean has(long id)`  
查看实例（不移出）/ 检查是否存在。

- `void setDyingHolders(LongObjectMap<BaseLattHolder> map)`  
替换濒死实例存储容器。

- `int getDyingCount()`  
获取当前濒死实例数量。

- `void clear()`  
清空濒死区。

## 预取区（PrefetchHolderManager）

- `void setEnabled(boolean enabled)` / `boolean isEnabled()`  
开关预取区，默认开启。关闭时清空预取实例与队列。

- `void setPrefetchExpand(int expand)`  
设置预取区朝运动前方扩展的层数（默认 1）。

- `void setPrefetchCount(int count)`  
设置每帧预取创建数量上限（默认 8）。

- `void clip(int colStart, int rowStart, int colEnd, int rowEnd)`  
规划预取：按当前视窗运动方向重划前方条带矩形，淘汰方向外的预取实例，并把前方未持有的坐标重新排入预取队列。

- `void drain()`  
消化预取队列：单次最多创建/绑定 `prefetchCount` 个实例，后台预算严格控制单帧耗时。

- `boolean hasPending()`  
检查预取队列是否还有待消费的坐标。

- `void add(long id)`  
把指定坐标编码直接加入预取队列。

- `BaseLattHolder pull(long id)`  
把预取好的实例移出预取区（进窗转正时调用），返回实例。

- `BaseLattHolder peek(long id)` / `boolean has(long id)`  
查看实例（不移出）/ 检查是否存在。

- `int getPrefetchCount()`  
获取当前已预取的实例数。

- `int getPrefetchQueueSize()` / `int getPrefetchQueuePeak()`  
获取预取队列当前待消费数量 / 历史峰值（调试用）。

- `int getPrefetchLeft()` / `int getPrefetchTop()` / `int getPrefetchRight()` / `int getPrefetchBottom()`  
获取当前预取条带范围。

- `void setPrefetchHolders(LongObjectMap<BaseLattHolder> map)` / `void setPrefetchQueue(LongQueue queue)`  
替换预取实例表 / 预取队列（队列替换时会把未消费的旧坐标迁移过去）。

- `void clear()`  
清空预取实例与队列。

## 尺寸管理器（SizeManager）

统一管理用户手动尺寸、默认尺寸与尺寸变更通知。尺寸查询优先级始终是 **用户表 > 测量表 > 默认值**。

- `int getColWidth(int col)` / `int getRowHeight(int row)`  
按优先级查询最终列宽/行高。

- `int getDefaultWidth()` / `int getDefaultHeight()` / `void setDefaultWidth(int width)` / `void setDefaultHeight(int height)`  
读取或设置默认宽/高。修改默认尺寸会触发全量刷新以重算所有未显式指定尺寸的轨道。

- `void setUserWidth(int col, int width, int gravity)` / `void setUserHeight(int row, int height, int gravity)`  
写入用户尺寸（低成本表写入 + 单次布局扰动补偿）。

- `void deleteUserWidth(int col, int gravity)` / `void deleteUserHeight(int row, int gravity)`  
删除用户尺寸记录，回退到测量/默认尺寸。

- `boolean hasUserWidth(int col)` / `boolean hasUserHeight(int row)`  
检查某列/行是否存在手动指定的尺寸。

- `void setUserWidths(IntIntMap map)` / `void setUserHeights(IntIntMap map)`  
替换用户尺寸存储表（旧数据迁移到新表，旧表被清空，不能传同一个实例）。

- `void clear()`  
清空所有用户尺寸记录。

## 测量管理器（MeasureManager）

负责自动测量模式的列宽/行高测量、缓存测量结果与暂存探测用实例。

- `void measureCol(int col, int rowStart, int rowEnd)` / `void measureRow(int row, int colStart, int colEnd)`  
在给定轨道范围内测量指定列宽/行高并缓存结果。跨格合并块不参与单列宽/单行高测量（它的尺寸走轨道求和）。

- `int getColWidth(int col)` / `int getRowHeight(int row)`  
直接读取测量结果表中的数值，**未测量返回 `0`**。业务层要拿兜底后的有效尺寸请用 `SizeManager.getColWidth`（它会按优先级自动回退到默认尺寸）。

- `boolean hasColWidth(int col)` / `boolean hasRowHeight(int row)`  
检查该列/行是否已有测量记录（判断测量值是否存在请先调它）。

- `void remeasureCol(int col)` / `void remeasureRow(int row)`  
删除指定列/行的旧测量结果并重新测量。

- `BaseLattHolder pull(long id)`  
拿走暂存中的指定测量实例（转正为正式活跃实例时复用）。

- `void unstageAll()`  
回收并清空全部未转正的暂存测量实例。

- `void setMeasuredWidths(IntIntMap map)` / `void setMeasuredHeights(IntIntMap map)`  
替换测量结果存储表（迁移数据并清空旧表）。

- `void clear()`  
清空全部测量缓存。

## 数据更新（UpdateService）

- `void update(int col, int row)`  
入队单个单元格刷新请求。

- `void updateRange(int colStart, int rowStart, int colEnd, int rowEnd)`  
入队矩形区域刷新请求（闭区间，空区间忽略）。

- `void updateCol(int col)` / `void updateRow(int row)`  
入队整列 / 整行刷新请求。

- `void updateAll()`  
入队全量刷新请求（清空当前队列并独占，后续局部请求在其消费前拒绝入队）。

- `boolean hasPending()`  
检查队列中是否还有待消费的更新请求。

- `void flush()`  
消费全部已入队的更新请求（在布局阶段统一执行，消费过程中新入队的请求会留待下一轮，不触发无限递归布局）。

- `void clear()`  
丢弃所有尚未消费的更新请求。

## 合并管理器（MergeManager）

只管理**互不重叠的严格矩形合并关系**。合并拓扑变更仅在布局空闲时允许；此处列出的是底层服务方法（不会自动触发视图刷新），若直接在视图上操作请优先用视图的 `merge`/`unmerge` 系列方法。

- `MergeRect merge(int col, int row, int spanCols, int spanRows)` / `MergeRect mergeRect(int colStart, int rowStart, int colEnd, int rowEnd)`  
建立合并关系并返回 `MergeRect`。`1x1` 返回 `null`；越界或与已有合并重叠抛 `IllegalArgumentException`。

- `boolean unmerge(int col, int row)` / `boolean unmergeMaster(int masterCol, int masterRow)`  
按内部坐标或主格坐标拆分合并，返回是否命中并执行了拆分。

- `void clear()`  
清空全部合并关系。

- `boolean hasMerges()` / `int getMergeCount()`  
是否存在跨多格合并 / 获取合并块总数。

- `long getMasterId(int col, int row)` / `int getMasterCol(int col, int row)` / `int getMasterRow(int col, int row)`  
获取包含该轨道坐标的主格编码 / 主格列 / 主格行。坐标未参与合并时返回坐标自身。

- `MergeRect getMergeAt(int col, int row)` / `MergeRect getMergeByMaster(long masterId)`  
按内部坐标获取合并矩形，或按主格 `toId` 编码获取。不是合并块返回 `null`。

- `boolean intersectsMerge(long masterId, int left, int top, int right, int bottom)`  
检查以 `masterId` 标识的合并块是否与给定轨道闭区间矩形相交。

- `boolean hasCrossingFreeze(int freezeCols, int freezeRows)`  
检查是否存在跨越指定冻结列数/行数的合并块。

- `boolean trimInvalid()`  
清理超出当前适配器边界或跨越冻结线的合并块，返回是否有清理动作发生。

- `int sumWidth(int colStart, int colEnd)` / `int sumHeight(int rowStart, int rowEnd)`  
累加指定轨道闭区间的总像素宽/高（即合并格完整宽高）。

### 合并矩形（MergeRect）

不可变的合并区域描述（逻辑轨道闭区间，左上角即主格）：

- `public final int colStart` / `rowStart` / `colEnd` / `rowEnd`  
轨道起止坐标。构造时若 `colStart > colEnd` 或 `rowStart > rowEnd` 抛 `IllegalArgumentException`。

- `int getMasterCol()` / `int getMasterRow()` / `long getMasterId()`  
获取主格列号 / 行号 / `toId` 编码。

- `int getSpanCols()` / `int getSpanRows()`  
获取列跨度 / 行跨度（闭区间宽度，超过 Int32 上限时截断为 `Integer.MAX_VALUE`）。

- `boolean isMulti()`  
是否为跨多格合并（`1x1` 返回 `false`）。

- `boolean contains(int col, int row)`  
是否包含指定轨道坐标。

- `boolean intersects(int left, int top, int right, int bottom)`  
是否与给定的轨道闭区间矩形相交。

- `String toString()`  
格式化输出为 `[colStart,rowStart]~[colEnd,rowEnd]`。

## 冻结窗格服务（FreezePanes）

管理四个窗格的几何划分与三个副视窗引擎的状态。

窗格常量：

- `PANE_MAIN`（0）：主体滚动区。
- `PANE_FIRST`（1）：左上角固定区（不随滚动移动）。
- `PANE_TOP`（2）：顶部横向滚动区（随横向滚动移动）。
- `PANE_LEFT`（3）：左侧纵向滚动区（随纵向滚动移动）。

方法：

- `void sync(float dx, float dy)` / `void seek(int col, int row, float ofx, float ofy)` / `default void seek(int col, int row)`  
同步滚动或跳转主引擎与副窗格引擎。

- `void setFreezeRows(int count)` / `int getFreezeRows()` / `void setFreezeCols(int count)` / `int getFreezeCols()`  
设置或获取冻结行数 / 列数。

- `int getFreezeWidth()` / `int getFreezeHeight()`  
获取冻结区像素宽/高（不超过当前内容区宽高）。

- `void setWindowSize(int width, int height)`  
设置内容区可用宽高（不含 Padding），供冻结宽度裁剪计算。

- `int getPane(int col, int row)`  
返回指定逻辑坐标当前属于哪个窗格（`PANE_MAIN` / `PANE_FIRST` / `PANE_TOP` / `PANE_LEFT`）。

- `LayoutModel getFirstLayoutModel()` / `LayoutModel getTopLayoutModel()` / `LayoutModel getLeftLayoutModel()`  
获取左上角、顶部、左侧三个副视窗的布局模型。

- `int getFrozenColStart()` / `int getFrozenColEnd()` / `int getFrozenRowStart()` / `int getFrozenRowEnd()`  
获取冻结轨道闭区间（无冻结时区间为空，即 `start > end`）。

- `boolean hasVisibleFrozenCols()` / `boolean hasVisibleFrozenRows()`  
是否存在当前可见的冻结列/行。

- `int getVisibleFrozenColEnd()` / `int getVisibleFrozenRowEnd()`  
获取当前可见冻结区域的末端轨道号；`hasVisibleFrozen*` 为 `false` 时返回 `-1`。

- `boolean hasScrollCols()` / `boolean hasScrollRows()`  
是否存在可滚动的非冻结列/行。

- `int getFirstScrollCol()` / `int getFirstScrollRow()`  
获取第一条可滚动列/行（没有可滚动项时返回右边界/下边界）。

- `void setMeasureMode(int mode)`  
同步设置各副视窗引擎的测量模式。

- `void measureFrozenTracks()`  
测量冻结行列的轨道尺寸（在主体布局之后调用）。

- `void updateWidth(int col, int oldWidth, int newWidth, int gravity)` / `void updateHeight(int row, int oldHeight, int newHeight, int gravity)`  
同步冻结尺寸变化到各窗格。

- `boolean crosses(int colStart, int rowStart, int colEnd, int rowEnd, int freezeCols, int freezeRows)`  
检查指定合并矩形（若把 `freezeCols`/`freezeRows` 当作待校验的冻结数）是否会跨越冻结线。

- `void reset()` / `void clear()`  
重置各副窗格引擎状态 / 清空冻结配置。

## 用户输入处理器（UserInputHandler）

- `void onTouchEvent(MotionEvent event)`  
接收并处理触摸事件（内部基于手势识别驱动 `Scheduler.sync`、惯性滚动与边缘回弹）。

- `boolean isInteracting()`  
手指是否正在拖动交互。

- `boolean isFlinging()`  
是否正在惯性滚动。

- `void requestDisallowInterceptTouchEvent(boolean disallowIntercept)` / `default boolean isDisallowIntercept()`  
设置/查询是否处于禁止拦截状态。处于该状态时，输入处理器不喂手势识别器、不驱动网格滚动，`isInteracting` 和 `isFlinging` 保持 `false`（`UP`/`CANCEL` 状态仍会正常复位），让单元格完整接管手势。

- `boolean computeScroll()`  
推进惯性滚动动画，返回是否需要继续刷新下一帧（`true` 表示“续杯”）。

- `void cancel()`  
取消所有正在进行的输入操作与动画。

- `void cancelAnimator()`  
仅停止滚动/惯性动画。

- `void setHorizontalScrollEnabled(boolean enabled)` / `boolean isHorizontalScrollEnabled()`  
横向滚动开关，默认开启。

- `void setVerticalScrollEnabled(boolean enabled)` / `boolean isVerticalScrollEnabled()`  
纵向滚动开关，默认开启。

- `void setFlingEnabled(boolean enabled)` / `boolean isFlingEnabled()`  
惯性滚动开关，默认开启；设为 `false` 会立即中止当前惯性动画。

## 边缘效果（UserInputEdgeEffect）

封装安卓原生 `EdgeEffect` 的越界辉光/拉伸反馈。

- `EdgeEffect getEdgeEffectLeft()` / `getEdgeEffectTop()` / `getEdgeEffectRight()` / `getEdgeEffectBottom()`  
获取四个方向的边缘效果实例。

- `void pull(float dx, float dy)`  
越界拖动反馈。

- `void absorb(float vx, float vy)`  
越界甩动速度吸收。

- `void release()`  
松手释放（开始回弹动画）。

- `void finish()`  
立即结束并复位边缘效果。

- `boolean draw(Canvas canvas)`  
在画布上绘制边缘效果，返回是否还需要继续刷新下一帧。

## 事件监听管理器（EventListenerManager）

轻量的按键类型广播器。渲染端用它分发单元格生命周期事件与布局作用域进出事件。

- `<T extends EventListener> void subscribe(Key<T> type, T listener)`  
订阅某类事件。监听者必须实现 `EventListenerManager.EventListener`（通常使用现成的事件接口如 `LattHolderEventListener` 或 `LayoutScope.LayoutEventListener`）。

- `<T extends EventListener> void unsubscribe(Key<T> type, T listener)`  
取消单个监听者订阅。

- `<T extends EventListener> void unsubscribe(Key<T> type)`  
取消该类型事件的全部订阅者。

- `void clear()`  
清空所有事件类型的全部订阅者。

- `<T extends EventListener> T[] getListeners(Key<T> type)`  
获取当前该类型监听者的快照数组（无监听者返回空数组）。

- `<T extends EventListener> void fire(Key<T> type, ListenerAction<T> action)`  
同步发布事件：遍历快照依次执行 `action`。某个监听者抛异常不会打断后续监听者执行，全部执行完后统一按序打印异常堆栈。

> 设计规矩写在源码里：事件监听者必须是**顺序无关**的副作用，不得依赖其他监听者的行为。需要严格先后顺序的通知，请直接方法调用，别走事件总线。  
> `ListenerAction<T>` 是函数式接口（继承 `com.ahheng.latt2d.util.Action<T>`），所以 `fire` 直接用 Lambda 写：`em.fire(LattHolderEventListener.KEY, l -> l.onEnter(holder))`。

## 布局作用域（LayoutScope）

用来标记“一轮完整的布局事务”。`Scheduler` 在 `sync`、`seek`、尺寸更新、刷新等入口进入作用域，结束时退出。渲染端监听它的闭合来做统一排版、绘制与挂载帧回调，保证一帧内不管嵌套了多少次修改，只在外层事务结束时统一重算一次。

常量：`DEFAULT_TAG = "scope"`、`KEY = Key.of("layout.scope", LayoutScope.class)`。

- `void enter(String tag)`  
进入一层作用域（嵌套深度 +1，压入标签栈），触发 `LayoutEventListener.onEnterScope`。

- `void exit()`  
退出当前一层作用域（弹出栈顶标签），触发 `LayoutEventListener.onExitScope`。若当前深度已经是 0，抛出 `IllegalStateException`（不成对的 `enter`/`exit` 会立刻暴露，绝不帮你硬吞）。

- `boolean isIdle()`  
检查当前是否已退出全部作用域（深度为 0）。合并拓扑变更、替换适配器等操作都要求在此状态下进行。

- `int getDepth()`  
获取当前嵌套层数。

- `String getCurrentTag()`  
获取当前最内层的标签（空栈返回 `null`）。

事件接口 `LayoutScope.LayoutEventListener`（`KEY = Key.of("event.layout", LayoutEventListener.class)`）：

- `void onEnterScope(LayoutScope scope)`  
进入作用域时回调。

- `void onExitScope(LayoutScope scope)`  
离开作用域时回调。需要知道事务是否彻底闭合时，在回调里检查 `scope.isIdle()`（或 `scope.getDepth() == 0`），只有最外层退出才算一轮事务真正完成。

## 视窗承载接口（Viewport）

连接布局引擎与具体 UI 承载层的桥梁。`LattView` 实现它去触发重绘，引擎并不需要知道背后是一张 `Canvas` 还是一堆子 `View`；`LattLayout` 实现它去把 `contentView` 挂载或移除出对应的窗格容器。自定义新渲染端时实现本接口并 `register(Viewport.KEY, ...)` 即可接入。

- `void enterHolder(BaseLattHolder holder)`  
实例进入视窗时通知承载层（例如 `LattLayout` 在这里把 `contentView` 加入对应窗格的 `PaneGroup`）。

- `void exitHolder(BaseLattHolder holder)`  
实例离开视窗时通知承载层（例如从父 `ViewGroup` 中移除 `contentView`）。

- `void bindHolder(BaseLattHolder holder, int col, int row)`  
执行数据绑定（默认实现里就是转调适配器的 `onBindLattHolder`）。

- `BaseLattHolder createHolder(int holderType)`  
创建指定类型的实例（内部转调适配器 `onCreateLattHolder`，适配器返回 `null` 时这里也返回 `null`，表示稀疏单元格）。

- `void clearHolders()`  
清空承载层中的所有实例挂载（换适配器、全量重建时调用）。

- `void refresh()`  
请求一次界面刷新（例如 `LattView` 调用 `invalidate()`，`LattLayout` 调用 `requestLayout()`）。

## 调试面板（DebugPanel）

用于显示实时帧率、实际/理论帧率折线、引擎内部计数等信息的悬浮面板。通过 `DebugPanel.KEY` 挂载。

- `void start()`  
启动面板统计与帧采样。

- `void end()`  
停止统计并清理面板计时状态。

- `void onPreDraw()`  
标记一帧绘制计时开始（渲染端在绘制内容前调用）。

- `void onPostDraw(Canvas canvas)`  
结束绘制计时，并把面板自身绘制到 `canvas` 上（渲染端在绘制内容后调用）。

- `boolean onTouchEvent(MotionEvent event)`  
处理面板触摸（悬浮球拖动、展开面板、点按切换等），返回是否消费事件。**渲染端必须优先把事件传给面板**，返回 `true` 时直接 `return true` 截断，网格当无事发生。

- `void postFrame()`  
请求下一帧重绘（驱动面板曲线动画）。

- `void setRedrawAction(Runnable action)`  
设置重绘动作，通常由渲染端设为 `view::invalidate`。

## 存储替换与容器接口

引擎内部的表、集合和队列都抽象成了自有接口，不走 JDK 泛型装箱（所以遍历器和普通 `java.util.Iterator` 长得不一样，但完全不装箱）。

### 替换规则

- 尺寸表、单元格表、预取队列等 `setXxx(...)` 替换方法，都会把**旧容器中的数据自动迁移到新容器**，然后清空旧容器。
- 传入 `null` 抛 `IllegalArgumentException`；传入**当前正在使用的同一个实例**抛 `IllegalStateException`（防止自己把自己清空）。

### 长整型对象映射（LongObjectMap<T>）

活跃、濒死、预取实例表使用此接口，键是 `LayoutEngine.toId(col, row)` 编码出的 `long`：

- `T get(long key)`  
获取值，未命中返回 `null`。

- `void put(long key, T value)`  
写入键值对（已存在则覆写）。

- `T remove(long key)`  
删除指定键并返回被删的值（未命中返回 `null`）。

- `int size()` / `boolean has(long key)` / `void clear()`  
元素个数 / 是否包含键 / 清空。

- `Iterator<T> it()` / `Iterator<T> it(boolean reverse)`  
获取游标式迭代器，`reverse` 指定逆序遍历（默认 `false` 正序）。

游标迭代器用法是 `while (it.next()) { ... }`：

- `boolean next()`：前进到下一项，返回是否还有项。
- `long key()` / `T value()`：读取当前项的键与值。
- `void remove()`：删除当前项（边遍历边删除安全）。

### 整型键值映射（IntIntMap）

列宽、行高、测量结果表使用此接口：

- `int get(int key)` / `int remove(int key)`  
读取或删除，**未命中均返回 `0`**（这也是宽/高为 0 不冲突的原因，判断是否存在请配合 `has`）。

- `void put(int key, int value)`  
写入键值。

- `int size()` / `boolean has(int key)` / `void clear()`  
数量 / 是否包含键 / 清空。

- `Iterator it()` / `Iterator it(boolean reverse)`  
游标迭代器，方法为 `next()`、`key()`、`value()`、`remove()`（均返回/操作 `int`）。

### 长整型队列与集合（LongQueue / LongSet / IntObjectMap / IntList）

- `LongQueue`：`void enqueue(long value)`、`long dequeue()`、`int size()`、`void clear()`（预取 FIFO 队列）。
- `LongSet`：`boolean add(long key)`（新增返回 `true`，已存在返回 `false`）、`boolean remove(long key)`、`boolean has(long key)`、`int size()`、`boolean isEmpty()`、`void clear()`、`it()`/`it(boolean reverse)`（游标 `next()`、`value()`、`remove()`）。
- `IntObjectMap<T>`：`int` 键版本的对象映射，方法与 `LongObjectMap<T>` 相同（键类型换成 `int`）。
- `IntList`：`int get(int index)`、`void add(int value)`、`void remove(int index)`、`int size()`、`void clear()`（免装箱整数列表）。

> 默认实现都在 `com.ahheng.latt2d.map` 包下：`LongObjHash`（长整型哈希表）、`IntObjHash`（整型哈希表）、`IntIntHash`（整型键值哈希表）、`LongArrayQueue`（环形长整型队列）、`LongHashSet`（开放寻址长整型哈希集合）以及对应的 `*Sparse` 稀疏有序实现。实现都很薄，想换成自己顺手的数据结构照接口套一层就行。
