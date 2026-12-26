# 天方

远眺万里，天地无垠。屹立如山，移步轻盈。

汉语 | [English](README.en.md)

[![](https://jitpack.io/v/kkaHeng/latt2d.svg)](https://jitpack.io/#kkaHeng/latt2d)

《天方》（Latt2D）是一个**二维**可滚动网格容器。

> 适用**表格**、**游戏**、**图表**、**地图**等场景。

![Excel 表格](screenshots/excel.jpg)

## 功能特性

- [x] **快速上手**：`RecyclerView`风格的适配器。
- [x] **空间解放**：数据范围支持扩展至**Int32**全域。
- [x] **渲染分化**：自绘和原生组件全都要。
- [x] **灵活尺寸**：自动测量、低成本修改尺寸。
- [x] **复杂表格**：单元格合并、冻结窗格等。
- [x] **精度安全**：在世界尽头也不会出现明显像素错位的情况。
- [x] **容器替换**：多数内部容器都支持替换为自定义实现。
- [x] **轻装上阵**：没有第三方依赖、Java8起用。

## 马上使用
### 添加依赖

在项目根目录的 `settings.gradle` 里添加 JitPack 仓库：

```gradle
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }   // 加这一行
    }
}
```

**方式一**：直接写坐标，加在模块的 `build.gradle`：

```gradle
dependencies {
    implementation 'com.github.kkaHeng:latt2d:26.12.2'
}
```

**方式二**：用版本目录（`gradle/libs.versions.toml`），与方式一二选一。

先登记：

```toml
[versions]
latt2d = "26.12.2"

[libraries]
latt2d = { group = "com.github.kkaHeng", name = "latt2d", version.ref = "latt2d" }
```

再在模块的 `build.gradle` 里引用：

```gradle
dependencies {
    implementation libs.latt2d
}
```

### 示例代码

```java
LattLayout lattLayout = new LattLayout(context);

lattLayout.setAdapter(new LattLayout.Adapter() {

    @Override
    public LattLayout.LattHolder onCreateLattHolder(int type) {
        return new LattLayout.LattHolder(new TextView(context));
        // 也可以返回 null 哦，注意类型匹配
    }

    @Override
    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
        // null 单元格不会调用这个方法！不需要检查 null
        TextView tv = (TextView) holder.contentView;
        tv.setText("(" + col + ", " + row + ")");
    }

    // 限定数据范围，默认是 Int32 全域
    @Override
    public int getLeftBound()   { return 0; }
    @Override
    public int getTopBound()    { return 0; }
    @Override
    public int getRightBound()  { return 99; }
    @Override
    public int getBottomBound() { return 99; }
});
```

## 其他文档

[API 文档](docs/API.md)

## 演示 Demo
### 广度

**广度**分类中的 Demo 更加侧重行为正确性、特定功能验证、交互验证等。

- **基础渲染**  
验证引擎的行为正确性、双渲染端的同步性。(解锁菜单：**调试面板**)
- **自由滚动**  
验证自由滚动能力、体验惯性滚动与边缘回弹等效果。(解锁菜单：**展开 Int32**、**快速旅行**)
- **尺寸变化**  
验证自动测量、频繁随机修改尺寸等功能。(解锁菜单：**随机调整尺寸**、**测量模式**)
- **触摸事件**  
验证触摸事件分发，体验点击与长按的单元格水波纹效果。
- **多类型单元格**  
验证多种类型同时存在的行为，并利用柏林噪声自动分配单元格类型。同时验证 null(空) 单元格的兼容性。
- **绘画白板**  
验证单元格获取完整触摸事件权限的能力，避免与滚动功能冲突，可以体验在大画板单元格中绘图。
- **数据更新**  
验证各种更新数据的方法，定时更新指定数据以观察更新效果。
- **合并单元格**  
验证大单元格的各种行为与生命周期，且单元格实例唯一，虚格不存在实例。表格场景的标配功能之一。(解锁菜单：**合并全屏**、**清空合并**)
- **冻结窗格**  
验证主视窗与三个副视窗的协作能力，表格初见端倪。表格场景的标配功能之一。(解锁菜单：**冻结行数**、**冻结列数**)
- **基准测试**  
验证引擎的数学正确性与微观性能表现。

### 深度

**深度**分类中的 Demo 更加侧重多场景探索、多功能融合、深度融合真实业务等。

- **表格编辑**  
探索基础的表格编辑能力，支持 CSV 与 TSV 格式，并且能够互相转换。
- **Excel 表格**  
探索经典电子表格的基础编辑功能，充分利用了引擎的各种特性。
- **步步为营**  
探索经典固定棋盘对弈，考验网格吸附支持，支持人机对决与机机对决。
- **贪吃蛇**  
探索经典游戏中频繁局部更新状态的能力，支持 AI 托管。
- **五子棋**  
探索经典游戏中状态变更与交互的能力，支持人机对决与机机对决。
- **俄罗斯方块**  
探索经典游戏中与网格相似的流式数据源适配能力，支持 AI 托管。
- **扫雷**  
探索经典游戏在超大范围中区块化数据交互的能力，支持 AI 托管。
- **大世界**  
探索函数式生成数据源的交互能力，结合不存档的子线程区块化生成，创造一张巨大的世界地图。

> Demo 全部由 AI 生成

### 通用菜单

- **调试面板**：实时显示帧率与引擎内部状态等信息。
- **展开 Int32**：将适配器数据范围扩展至 **Int32 全域**，或收缩到原数据范围。
- **快速旅行**：支持在数据范围内快速跳转，包括八个方位、随机跳转、回到原点(0)等。
- **随机调整尺寸**：利用动画同时随机修改多列/行的尺寸。
- **测量模式**：可选**测量宽度**、**测量高度**、**不测量**。

---

> 作者：阿恒  
> 邮箱：kkaheng163@163.com

## 许可证

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)

> 立场之固，不容二虎。临摹刻录，自可成山。