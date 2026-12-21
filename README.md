# 天方

[![](https://jitpack.io/v/kkaHeng/latt2d.svg)](https://jitpack.io/#kkaHeng/latt2d)

《天方》（Latt2D）是一个**二维**可滚动网格容器。

适用**表格**、**游戏**、**图表**、**地图**等场景。

## 功能特性
### 快速上手

采用**RecyclerView**风格的**适配器**模式，大幅降低你的学习成本。

由于**Latt2D**的逻辑坐标是**二维空间**语义，部分方法并不会完全采用**RecyclerView**的风格。

### 空间解放

逻辑坐标空间最大支持 **Int32** 全坐标，包括`MIN_VALUE`和`MAX_VALUE`。

同时，不强制`0`作为原点，支持使用负数坐标。视窗在**边界附近**也不会导致**性能下降**和**视觉异常**。

### 渲染分化

同时支持**LattView**与**LattLayout**，自绘与原生控件都支持。

布局引擎拥有移植潜力，可以移植到其他**平台**甚至其他**编程语言**。

### 灵活尺寸

支持**低成本**修改指定列、行的尺寸，如果在视窗外修改，成本还会进一步降低。

支持根据测量模式自动测量列宽或行高：
1. **列宽模式**：自适应列宽，行高使用自定义或默认值。
2. **行高模式**：自适应行高，列宽使用自定义或默认值。
3. **不测量**：只用自定义或默认值。

> 如果手动修改了列宽或行高，它将拥有最高优先级。

---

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
    implementation 'com.github.kkaHeng:latt2d:26.12.1'
}
```

**方式二**：用版本目录（`gradle/libs.versions.toml`），与方式一二选一。

先登记：

```toml
[versions]
latt2d = "26.12.1"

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

---

> 作者：阿恒  
> 邮箱：kkaheng163@163.com

## 许可证

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)
