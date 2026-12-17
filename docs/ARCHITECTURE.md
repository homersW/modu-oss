# 架构

这份文档只讲**约束**和**边界**，不讲每个类怎么用（那看代码）。目的是让改动前先知道「哪些地方不能随手动」。

## 一、分层

```
app                  ← 壳：Navigation、导入链路、DI 装配（墨读 modu 单 flavor）
 ├─ feature:*        ← 页面（Compose），只依赖 core + engine/parser 的公开类型
 ├─ core:data        ← 仓储实现：书库聚合、备份编解码/导入计划、标注、统计
 │   ├─ core:database ← Room
 │   └─ core:storage  ← DataStore + SAF
 ├─ core:model       ← 纯 Kotlin 模型（含 SessionClock），**无 Android 依赖**
 ├─ engine:reader    ← 分页引擎（纯 JVM）
 ├─ engine:archive   ← 压缩包安全限制
 └─ parser:txt/epub  ← 格式解析
```

依赖方向**单向**：`feature → core/engine/parser → core:model`。
`core:model` 不依赖任何 Android 类，所以它的测试是纯 JVM 的，跑得最快。

`core:designsystem` 是所有页面共用的设计层：设计令牌（颜色/字号/间距/圆角）、共用控件、
以及**全部自绘图标**（`Glyphs.kt`）。项目里没有 Material 图标 —— 见下面第四条。

## 二、三条硬约定（阅读页）

这三条写在 `ReaderViewModel` 的类注释里，是整份代码里最不能破的东西：

### 1. 位置只有一种：`ReadingPosition(chapterIndex, charOffset)`

页码、百分比、虚拟页都是它的**下游产物**。任何地方想做「跳到第 N 页」，都必须先换算回
`charOffset` 再落库 —— 因为字号、行距、屏幕尺寸任何一项变了，第 N 页就不是原来那段文字了。

### 2. 百分比不能反推位置

唯一允许「百分比 → 位置」的入口是用户拖动进度条，而且落地后立刻变回 `charOffset`，
之后就不再使用百分比。否则一次排版变化就能让进度漂移。

### 3. 排版变化不动位置

改字号/行距/边距只重新分页，锚点始终是当前的 `charOffset`。这也是为什么
「排版参数变了 → 重新分页」是一条独立的、可测试的路径（`ReaderRelayout`）。

## 三、分页引擎是纯 JVM 的

`engine:reader` 不 import 任何 `android.*`。它接受「文本 + 度量参数 + 视口尺寸」，
产出「行区间 + 每行对应的字符范围」。

好处是：换行、标点挤压、代理对、缩进这些最容易错的东西可以**在 JVM 上直接单测**，
不需要设备、不需要 Robolectric。绘制层（`ReaderPaint`）才接触 `android.graphics`。

⚠️ 绘制与测量必须用**同一套度量**。两端对齐时每行的字距都不一样，
所以「量这一行」必须用「画这一行」的那支画笔（`lineInkPaint`）——
用基础画笔去量，选区块会比文字窄，行尾那个字就盖不住。

## 四、图标全部自绘

`core/designsystem/component/Glyphs.kt` 里是全部图标，规范：

| 项 | 值 |
| --- | --- |
| 画布 | 24dp |
| 描边 | 1.6dp |
| 圆角 | 2.5dp |
| 端点 | 圆头 |
| 光学放大 | 1.15（画布仍是 24dp） |

语义分工：**箭头 = 方向**（移动 / 排序），**chevron = 层级**（展开 / 收起 / 可进入）。

新增图标时注意：**必须放大检查**。24dp 下「路径没闭合」「两条线撞在一起」这类问题
会退化成"有点糊"，肉眼在设备上看不出来。

## 五、完全离线是构建约束，不是口号

`app/src/main/AndroidManifest.xml` 不声明 `android.permission.INTERNET`。
所以任何联网依赖（统计 SDK、崩溃上报、在线字体、广告）都不可能工作 —— 这是刻意的。

新增依赖后请复核合并结果里有没有带进 INTERNET：

```bash
aapt2 dump permissions app/build/outputs/apk/modu/debug/app-modu-debug.apk
```

## 六、单一应用（墨读 modu）

应用只有一个 flavor `modu`，`applicationId = com.modu`，不含文件管理模块。

- `app/src/modu` 里的 `FileManagerEntry.kt` 是空实现桩，让 `IReadApp` 保持可编译；
- 改动后验证 `assembleModuDebug` 即可；
- 代码里不要用 `BuildConfig.FLAVOR` 做业务分支，改用装配层注入（见 `IReadApp.kt` 的注释）。

## 七、数据与备份

- Room schema 当前 v3，11 张表；迁移有测试（`core:database/src/test`），改表必须同时加迁移与测试。
- 备份是 JSON + 校验和，恢复走**两段式**：先 `preview()` 解析并生成导入计划（冲突/重复都在这一步算清），
  用户确认后才 `apply()`；`apply()` 整笔包在 `db.withTransaction` 里，失败整笔回滚。
- 恢复后的「重建章节」在事务之外，允许单本失败（源文件可能不在本机）。

## 八、测试策略

| 层 | 方式 |
| --- | --- |
| `core:model` / `engine:*` | 纯 JVM 单测，无 Android |
| `core:data` / `core:database` | JVM + 假实现；数据库迁移用 Robolectric |
| `feature:*` | 状态机用 JVM 单测（假 Gateway / 假 Measurer）；渲染用 Robolectric |
| 手势 / SAF / 真实字体 | **没有自动化**，靠人工走查 |

写测试的两条经验：

1. 涉及 `delay` 的协程测试用 `advanceTimeBy` / `runCurrent`，**不要**用 `advanceUntilIdle` ——
   它会把所有延时一次推完，断言全部失效；
2. 抽取一个组件时，把它的读数收敛成一个窄接口（见 `ReaderAutoReadController.ReaderAutoReadEnv`），
   测试就只需要一个几行的假实现，不必造整个 ViewModel + Gateway。
