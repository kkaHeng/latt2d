# Latt2D

Endless horizons, boundless worlds. Rooted as a mountain, light as the wind.

English | [汉语](README.md)

[![](https://jitpack.io/v/kkaHeng/latt2d.svg)](https://jitpack.io/#kkaHeng/latt2d)

**Latt2D** is a **two-dimensional** scrollable grid container.

> Built for **spreadsheets**, **games**, **charts**, **maps** and more.

![Excel Grid](screenshots/excel.jpg)

## Features

- [x] **Easy to pick up**: `RecyclerView`-style adapters.
- [x] **Boundless space**: data bounds scale up to the full **Int32** coordinate space.
- [x] **Two rendering paradigms**: self-drawn canvas and native views—all yours.
- [x] **Flexible sizing**: automatic measuring and low-cost size updates.
- [x] **Real spreadsheets**: merged cells, freeze panes and more.
- [x] **Precision-safe**: no visible pixel drift, even at the edge of the world.
- [x] **Replaceable containers**: most internal containers can be swapped for your own implementations.
- [x] **Lightweight**: zero third-party dependencies, Java 8 ready.

## Get Started

### Add Dependency

Add the JitPack repository in `settings.gradle` at your project root:

```gradle
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }   // add this line
    }
}
```

**Option 1**: declare the coordinates directly in your module's `build.gradle`:

```gradle
dependencies {
    implementation 'com.github.kkaHeng:latt2d:26.12.2'
}
```

**Option 2**: use the version catalog (`gradle/libs.versions.toml`)—pick either Option 1 or Option 2.

Declare it first:

```toml
[versions]
latt2d = "26.12.2"

[libraries]
latt2d = { group = "com.github.kkaHeng", name = "latt2d", version.ref = "latt2d" }
```

Then reference it in your module's `build.gradle`:

```gradle
dependencies {
    implementation libs.latt2d
}
```

### Example Code

```java
LattLayout lattLayout = new LattLayout(context);

lattLayout.setAdapter(new LattLayout.Adapter() {

    @Override
    public LattLayout.LattHolder onCreateLattHolder(int type) {
        return new LattLayout.LattHolder(new TextView(context));
        // Returning null works too—just make sure holder types match
    }

    @Override
    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
        // Never called for null (sparse) cells! No need to null-check holder
        TextView tv = (TextView) holder.contentView;
        tv.setText("(" + col + ", " + row + ")");
    }

    // Restrict data bounds; defaults to the full Int32 range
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

## More Docs

[API Documentation](docs/en/API.md)

## Demo Showcase

### Breadth

Demos in **Breadth** focus on behavior correctness, verifying specific features and testing interactions.

- **Basic Rendering**  
Verifies engine behavior correctness and parity between the two renderers. (Unlocks menu: **Debug Panel**)
- **Free Scroll**  
Verifies free scrolling, fling inertia and edge rebound effects. (Unlocks menus: **Expand Int32**, **Quick Travel**)
- **Size Changes**  
Verifies auto-measuring and frequent randomized size changes. (Unlocks menus: **Random Resize**, **Measure Mode**)
- **Touch Events**  
Verifies touch event dispatch, with ripple feedback on cell click and long-press.
- **Multi-Type Cells**  
Verifies multiple cell types coexisting—distributed with Perlin noise—along with `null` (sparse) cell compatibility.
- **Paint Whiteboard**  
Verifies that cells can take full ownership of touch events without conflicting with grid scrolling. Doodle freely on a giant canvas; strokes fade over time.
- **Data Updates**  
Verifies all data update methods by updating specified cells periodically to observe refresh behavior.
- **Merged Cells**  
Verifies lifecycle behavior of large merged blocks: virtual cells share a single master instance with zero instance rebuilds across blocks. Unlocks menus: **Merge Fullscreen**, **Clear Merges**.
- **Freeze Panes**  
Verifies coordination between the main viewport and three secondary panes—preset table with frozen top row and left columns. (Unlocks menus: **Freeze Rows**, **Freeze Columns**)
- **Benchmark**  
Verifies mathematical correctness and micro-performance of the engine.

### Depth

Demos in **Depth** focus on multi-scenario exploration, combining multiple capabilities and applying them in full application workflows.

- **Spreadsheet Editor**  
Explores basic spreadsheet editing, supporting CSV and TSV import/export with format conversion.
- **Excel Grid**  
Explores classic spreadsheet fundamentals built heavily on the engine's core features.
- **Quoridor**  
Explores turn-based strategy on a fixed board, testing grid snapping, with PvE and AI-vs-AI play.
- **Snake**  
Explores frequent partial state updates in classic gameplay, with an AI autopilot.
- **Gomoku**  
Explores state mutation and interaction in classic board games, with PvE and AI-vs-AI play.
- **Tetris**  
Explores streaming data sources mapped onto a grid, with an AI autopilot.
- **Minesweeper**  
Explores chunked data interaction on massive expanded Int32 boards, with an AI autopilot.
- **World Demo**  
Explores functionally generated data sources: unbounded top-down terrain generated on background threads with chunked caching and no persistence.

> All demos were generated by AI.

### Common Menus

- **Debug Panel**: displays real-time frame rates and internal engine metrics.
- **Expand Int32**: expands the adapter bounds to the **full Int32 space**, or shrinks them back.
- **Quick Travel**: jump anywhere within data bounds—eight directions, random jumps, back to origin `(0, 0)` and more.
- **Random Resize**: animates random changes to multiple column widths or row heights at once.
- **Measure Mode**: choose **Measure Width**, **Measure Height**, or **No Measure**.

---

> Author: ahheng  
> Email: kkaheng163@163.com

## License

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)

> One mountain, one tiger. Borrow the strokes; build a peak of your own.

---

> The content of this document was generated by AI.
