# wip/MOTION400 交付报告 · 切片-15 全局动效铁律

- 基线：43ebc9abd（wip/WAVEBASE）
- 分支：wip/MOTION400
- 代码提交 HEAD（17 个主代码 / 测试文件所在提交）：`54c27392ec1594160e562b80bb6560348fe711e9`
- 本报告文件紧随代码提交推送至 `wip/MOTION400`；分支最终 HEAD 以远端 `wip/MOTION400` 为准。
- 规格原文：`docs/落文-规格切片/切片-15-全局动效铁律.md`（7 行，未改规格文档）

## 一、规格数值 → 常量名 / 代码位置

单源 token 落点：`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`（纯数值对象，不引用 Compose / Android 类型）。

| 规格行（切片-15 原文要点） | 常量名 | 文件:行 | 取值 |
| --- | --- | --- | --- |
| 点触反馈（InkButton）120ms | `ComponentPalette.DURATION_MICRO` | app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:145 | 120 |
| 气泡弹入 250ms cubic-bezier(0.34,1.56,0.64,1) overshoot | `ComponentPalette.DURATION_BUBBLE` / `ComponentPalette.BUBBLE_EASING` | ComponentPalette.kt:151 / :174 | 250 / [0.34, 1.56, 0.64, 1] |
| 卡片浮入 stagger 350ms each cubic-bezier(0.22,0.61,0.36,1) | `ComponentPalette.DURATION_PAGE` / `ComponentPalette.CARD_ENTER_EASING` | ComponentPalette.kt:154 / :171 | 350 / [0.22, 0.61, 0.36, 1] |
| 翻页掀角 400ms cubic-bezier(0.4,0,0.2,1) | `ComponentPalette.DURATION_TURN` / `ComponentPalette.PAGE_TURN_EASING` | ComponentPalette.kt:163 / :177 | 400 / [0.4, 0, 0.2, 1] |
| 遮罩淡入淡出 200ms cubic-bezier(0.4,0,0.6,1) | `ComponentPalette.DURATION_MASK` / `ComponentPalette.MASK_EASING` | ComponentPalette.kt:157 / :180 | 200 / [0.4, 0, 0.6, 1] |
| Sheet 弹起 250ms 默认 ease-out | `ComponentPalette.DURATION_SHEET` / `ComponentPalette.SHEET_EASING` | ComponentPalette.kt:160 / :183 | 250 / [0, 0, 0.2, 1] |
| 列表滚动 — 无橡皮筋回弹 | `ComponentPalette.LIST_RUBBER_BAND_ENABLED` | ComponentPalette.kt:188 | false |
| 加载指示器 — 三个竖排云灰小点依次亮灭 600ms 循环，不放菊花 | `ComponentPalette.LOADER_DOT_COUNT` / `ComponentPalette.LOADER_DOT_CYCLE_MS` | ComponentPalette.kt:191 / :194 | 3 / 600 |

### 转发链（不另造数值，只引用上方单源）

- 翻页 400ms：
  - `TurnScheduler.TURN_DURATION_MS` → `ComponentPalette.DURATION_TURN`：app/src/main/java/io/legado/app/ui2/reader/turn/TurnScheduler.kt:50
  - `turnAnimFor` 时长取 `ComponentPalette.DURATION_TURN`，曲线取 `PAGE_TURN_EASING`：app/src/main/java/io/legado/app/ui2/page/gesture/TurnAnimator.kt:26-31
  - `VerticalTokens.PAGE_PEEK_DURATION_MS` → `ComponentPalette.DURATION_TURN`：app/src/main/java/io/legado/app/ui/book/read/vertical/VerticalTokens.kt:59
  - `InkTokens.DURATION_PEEL` → `ComponentPalette.DURATION_TURN`：app/src/main/java/io/legado/app/ui/book/read/ink/InkTokens.kt:135
  - `MotionSpec.durationFor("PAGE")` → `ComponentPalette.DURATION_TURN`：app/src/main/java/io/legado/app/ui/motion/contract/MotionSpec.kt:91
- Sheet 250ms：
  - `HalfSheetAnchors.RISE_DURATION_MS` → `ComponentPalette.DURATION_SHEET`：app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:55
  - `InkTokens.DURATION_SHEET` → `ComponentPalette.DURATION_SHEET`：InkTokens.kt:132
  - `MotionSpec.durationFor("SHEET")` → `ComponentPalette.DURATION_SHEET`：MotionSpec.kt:89
  - Compose 曲线 `ComponentTokens.sheetEasing`：app/src/main/java/io/legado/app/ui/components/ComponentTokens.kt:80；弹起调用点 easing 改指 `sheetEasing`：app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:119
- 遮罩 200ms：`HalfSheetAnchors.MASK_DURATION_MS` → `ComponentPalette.DURATION_MASK`：HalfSheetModel.kt:58
- 加载三点：相位 = `LOADER_DOT_CYCLE_MS / LOADER_DOT_COUNT`，三点 `alpha0/alpha1/alpha2` 错峰 Restart 循环：app/src/main/java/io/legado/app/ui/components/dialog/WaitOverlay.kt:75-112

### 旧偏差消除情况

- `TurnScheduler.TURN_DURATION_MS` 旧值 220ms：已改为转发 `DURATION_TURN`（TurnScheduler.kt:50）。
- `TurnAnimator` 旧取 `motion.durationMedium`（240–260ms 档）：已改为 `DURATION_TURN`，不再读皮肤中动效档（TurnAnimator.kt:26）。翻页路径上不再残留 220 / 240–260ms 时长。
- 加载指示器旧为暖金环形 1000ms 菊花（`GoldRingProgress`）：已替换为三竖排云灰点 600ms 循环；`GoldRingProgress` 私有组件已移除，全仓无残留引用。

## 二、弹簧参数单源收口

- 唯一数值源：`InkTokens.PEEL_SPRING_STIFFNESS = 220f`、`InkTokens.PEEL_SPRING_DAMPING_RATIO = 0.75f`：InkTokens.kt:265 / :268。
- `InkTurnMotion.PEEL_SPEC` 改为引用上述两个常量，不再写 260f / 0.72f 字面量：app/src/main/java/io/legado/app/ui/book/read/ink/InkTurnMotion.kt:38-41。
- `PeelSpring` 兜底默认档 `DEFAULT_STIFFNESS` / `DEFAULT_DAMPING_RATIO` 改为引用 `InkTokens` 常量，不再留 220f / 0.75f 第二套字面量：app/src/main/java/io/legado/app/ui/book/read/ink/PeelSpring.kt:132-133。
- `InkTurnMotion.SLIDE_SPEC`（300f / 0.80f）为横排滑动专属档，全仓仅此一处，未在别处复制：InkTurnMotion.kt:44。

## 三、TurnRequest 字段补齐

文件：app/src/main/java/io/legado/app/ui2/reader/turn/TurnRequest.kt

- `direction: TurnDirection`：复用既有枚举 `io.legado.app.ui2.reader.turn.TurnDirection`（Prev / Next / None），TurnRequest.kt:19。
- `progress: Float`：0f..1f；请求裁决瞬间记 0f，渲染层回填；`progressInRange()` 夹取到 [0,1]，NaN / Inf 回落 0f：TurnRequest.kt:20 / :24-25。
- 调度接线：`direction = TurnDirection.of(safeTo - safeFrom)`，`progress = 0f`：TurnScheduler.kt:27 / :33-34。
- 本仓 ui2 内 `TurnRequest` 唯一构造点为 `TurnScheduler.request`；`core/src/.../ViewportTurnArbiter.TurnRequest` 为另一套独立数据类，未改动。

## 四、单测清单（均在 app/src/test/java/io/legado/app/ui2/ 下）

### 新增

`app/src/test/java/io/legado/app/ui2/fx/GlobalMotionTokensTest.kt`
- `tap feedback duration is 120ms` — 断言 `DURATION_MICRO == 120`
- `bubble pop duration is 250ms` — 断言 `DURATION_BUBBLE == 250`
- `card float-in duration is 350ms each` — 断言 `DURATION_PAGE == 350`
- `mask fade duration is 200ms` — 断言 `DURATION_MASK == 200`
- `sheet rise duration is 250ms` — 断言 `DURATION_SHEET == 250`
- `page turn duration is 400ms` — 断言 `DURATION_TURN == 400`，并核对 `VerticalTokens.PAGE_PEEK_DURATION_MS`、`InkTokens.DURATION_PEEL`、`TurnScheduler.TURN_DURATION_MS`、`HalfSheetAnchors.RISE_DURATION_MS`、`MASK_DURATION_MS` 转发链全等
- `bubble easing is cubic-bezier 0.34 1.56 0.64 1` — `assertArrayEquals` 比对 `BUBBLE_EASING`
- `card easing is cubic-bezier 0.22 0.61 0.36 1` — 比对 `CARD_ENTER_EASING`
- `turn easing is cubic-bezier 0.4 0 0.2 1` — 比对 `PAGE_TURN_EASING`
- `mask easing is cubic-bezier 0.4 0 0.6 1` — 比对 `MASK_EASING`
- `list scroll has no rubber band` — 断言 `LIST_RUBBER_BAND_ENABLED == false`
- `loader uses three vertical dots on 600ms cycle` — 断言 `LOADER_DOT_COUNT == 3`、`LOADER_DOT_CYCLE_MS == 600`
- `peel spring spec delegates to single InkTokens source` — 断言 `InkTurnMotion.PEEL_SPEC.stiffness/dampingRatio` 与 `InkTokens.PEEL_SPRING_STIFFNESS/PEEL_SPRING_DAMPING_RATIO` 全等

`app/src/test/java/io/legado/app/ui2/reader/turn/TurnRequestMotionTest.kt`
- `adjacent next carries Next direction and turn duration` — 方向 Next、时长取 `DURATION_TURN`、进度 0
- `adjacent prev carries Prev direction` — 方向 Prev
- `same page carries None direction and zero duration` — 方向 None、时长 0
- `progress clamps to lower bound zero` — 进度 -0.5 与 0 均夹到 0
- `progress clamps to upper bound one` — 进度 1.5 与 1 均夹到 1
- `non finite progress falls back to zero` — NaN 进度回落 0

### 修改的既有测试

- `app/src/test/java/io/legado/app/ui2/page/TurnThresholdTest.kt`：`normal motion animates with turn duration 400ms`，断言 `anim.durationMs == ComponentPalette.DURATION_TURN`、`anim.easing == PAGE_TURN_EASING`（原 260ms 字面量断言已替换）。
- `app/src/test/java/io/legado/app/ui/motion/contract/MotionSpecTest.kt`：`durationThreeTiersResolveCorrectly` 中 `PAGE` 时长改断言 `ComponentPalette.DURATION_TURN`（原 350 字面量已替换）。

## 五、改动文件清单（17 个入库文件 + 本报告）

主代码：
1. app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt
2. app/src/main/java/io/legado/app/ui/components/ComponentTokens.kt
3. app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt
4. app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt
5. app/src/main/java/io/legado/app/ui/components/dialog/WaitOverlay.kt
6. app/src/main/java/io/legado/app/ui/motion/contract/MotionSpec.kt
7. app/src/main/java/io/legado/app/ui2/page/gesture/TurnAnimator.kt
8. app/src/main/java/io/legado/app/ui2/reader/turn/TurnRequest.kt
9. app/src/main/java/io/legado/app/ui2/reader/turn/TurnScheduler.kt
10. app/src/main/java/io/legado/app/ui/book/read/ink/InkTokens.kt
11. app/src/main/java/io/legado/app/ui/book/read/ink/InkTurnMotion.kt
12. app/src/main/java/io/legado/app/ui/book/read/ink/PeelSpring.kt
13. app/src/main/java/io/legado/app/ui/book/read/vertical/VerticalTokens.kt

测试：
14. app/src/test/java/io/legado/app/ui2/fx/GlobalMotionTokensTest.kt（新增）
15. app/src/test/java/io/legado/app/ui2/reader/turn/TurnRequestMotionTest.kt（新增）
16. app/src/test/java/io/legado/app/ui2/page/TurnThresholdTest.kt（修改）
17. app/src/test/java/io/legado/app/ui/motion/contract/MotionSpecTest.kt（修改）

## 六、边界与未决说明

- 本地未跑 gradlew / gradle / javac / kotlinc（按禁令，编译结论只认云端 CI）；本单测均为纯 JVM 断言，不触 Android 动画类。
- `LIST_RUBBER_BAND_ENABLED` 为规则槽位（false）；现有列表组件未开启自定义 overscroll / 橡皮筋拉伸，未引入实验性 overscroll API。
- 弹簧刚度 / 阻尼比规格原文未给数值，沿用既有冻结档 220f / 0.75f 作为单源；SLIDE 档 300f / 0.80f 为横排滑动专属，未在切片-15 数值表内。

## 七、验收返修（独立验收 FAIL 8 条逐条闭环）

- 返修基线：`02d48b430`（wip/MOTION400）；规格原文仍为 `docs/落文-规格切片/切片-15-全局动效铁律.md`。
- 共享件：`app/src/main/java/io/legado/app/ui/components/LoaderDots.kt`（顶层 `LoaderDots`，点数 / 600ms 周期 / 1/3 相位 / 默认云灰 / 竖排布局全部收口于此）。

### 1. Sheet 曲线自造 bezier（改规范 ease-out）

- 改前：`ComponentPalette.kt:183` `SHEET_EASING = [0f, 0f, 0.2f, 1f]`（自造曲线，规格原文只写「默认 ease-out」）。
- 改后：`ComponentPalette.kt:183` `SHEET_EASING = [0f, 0f, 0.58f, 1f]`，与 Compose `EaseOut` 同值。
- 新增断言：`GlobalMotionTokensTest.kt:97` `sheet easing is Compose ease-out 0 0 0_58 1`（`assertArrayEquals` 钉住四个控制点）。

### 2. WaitOverlay 三点取色（分隔线 → 云灰）

- 改前：`WaitOverlay.kt:121` 点色 `ComponentTokens.colorDivider`（8% 墨褐分隔线，遮罩上几乎不可见）。
- 改后：`WaitOverlay.kt:44-48` 改调共享 `LoaderDots`；点色走 `LoaderDots.kt:38` 默认 `ComponentTokens.textTertiary`（#9B9687 云灰）。

### 3. WaitOverlay 三点脱拍（delayMillis 塞进 repeatable）

- 改前：`WaitOverlay.kt:77-103` 三点各自 `infiniteRepeatable(tween(phaseMs, delayMillis = 0/phase/2·phase))`，重复周期被 delay 拉成 200/400/600ms 长期脱拍。
- 改后：`WaitOverlay.kt:44` 委托 `LoaderDots`；`LoaderDots.kt:43-54` 单一 600ms sweep；`LoaderDots.kt:61` 相位 `(sweep + index / LOADER_DOT_COUNT) % 1f`，三点相差 1/3 周期。

### 4. InkButton.InkLoadingDots（约 30 处调用）+ ViewLayerVideo 点色

- 改前：`InkButton.kt:50-80` 默认色 `ComponentTokens.brandGold`、`Row` 横排、keyframes 周期 `DURATION_CARD*2`（500ms）、`index*60` 错峰。
- 改后：`InkButton.kt:43-50` 薄委托 `LoaderDots`；默认色 `InkButton.kt:45` `ComponentTokens.textTertiary`；竖排 / 600ms / 1/3 相位分别见 `LoaderDots.kt:55` / `:48` / `:61`。
- `ViewLayerVideo.kt:451`：改前 `InkLoadingDots(dotColor = ComponentTokens.brandGold)` → 改后 `dotColor = ComponentTokens.textTertiary`。

### 5. InkHalfSheet.HalfSheetLoadingDots（:312 现役调用）

- 改前：`InkHalfSheet.kt:424-451` `Row` 横排、`brandGold`、硬编码 600ms 与 `100 + index*80` 错峰。
- 改后：`InkHalfSheet.kt:417-419` `LoaderDots()`，色 / 周期 / 相位 / 竖排全部走共享件。

### 6. BookshelfScreen.RefreshingIndicator

- 改前：`BookshelfScreen.kt:1309` 硬编码 `tween(600)`；`:1327` 点色 `ShelfTokens.brandGold`；本就 `Column` 竖排；相位 `index*0.33f`。
- 改后：`BookshelfScreen.kt:1305-1313` `LoaderDots`，`dotColor = ShelfTokens.textTertiary`；周期走 `LoaderDots.kt:48` `LOADER_DOT_CYCLE_MS`；相位 `LoaderDots.kt:61` 1/3 周期。

### 7. SearchFallback.SearchLoadingDots

- 改前：`SearchFallback.kt:47` `Row` 横排；`:67` 硬编码 600；`index*150` 错峰（色已合规 `SearchTokens.TEXT_TERTIARY`，未动）。
- 改后：`SearchFallback.kt:41-47` `LoaderDots`，`dotColor = SearchTokens.TEXT_TERTIARY`；竖排 / 600ms / 1/3 相位走共享件。

### 8. 测试补强（Sheet 曲线 + Peel 弹簧字面量锚点）

- 新增断言：`GlobalMotionTokensTest.kt:101` `sheet easing is Compose ease-out 0 0 0_58 1`。
- 新增断言：`GlobalMotionTokensTest.kt:135` `peel spring anchor values are 220 stiffness and 0_75 damping`（直接钉 `InkTokens.PEEL_SPRING_STIFFNESS = 220f`、`PEEL_SPRING_DAMPING_RATIO = 0.75f`；两端转发全等抓不到 InkTokens 自身漂移）。
- 既有断言保留：`GlobalMotionTokensTest.kt:127` `peel spring spec delegates to single InkTokens source`（`InkTurnMotion.PEEL_SPEC` 与 InkTokens 转发全等）；`:119` `loader uses three vertical dots on 600ms cycle`（点数 3 / 周期 600）。

### 9. CI 返修：float[] assertArrayEquals 补 delta 重载

- CI 回执（@02d48b430）：`GlobalMotionTokensTest.kt:66/74/82/90` 报「None of the following candidates is applicable」。根因：JUnit4 `org.junit.Assert` 对 `float[]` 只有 `assertArrayEquals(float[], float[], float delta)` 重载，两参版本只对 `Object[]` 存在。
- 改后：五条曲线断言全部补 `1e-6f` delta —— `GlobalMotionTokensTest.kt:66-70`（气泡）、`:75-79`（卡片）、`:84-88`（翻页）、`:93-97`（遮罩）、`:104-108`（Sheet）。
- 证据口径：本地未跑编译，签名适配依据为 JUnit4 `Assert` API；最终编译 / 单测结论以云端 CI 为准，本报告不写「编译通过」。

### 共享实现抽取结论

- 已抽：`LoaderDots.kt` 为唯一加载点核心。四族 + 等待遮罩原本在周期、相位、点色三处各自分叉，本轮再不抽就会出现第五种写法；共享核心收口点数 / 周期 / 相位 / 默认云灰色 / 竖排布局，宿主仅传 `dotSize` / `spacing` / 必要覆写色。
- 风险控制：旧四族 composable 名与签名保留为薄委托，全站约 30 处 `InkLoadingDots` 调用点零改动；抽取范围只限加载指示，未连带改动画曲线或尺寸体系。

### 三条返修硬约束核验

1. 错峰脱拍：五族代码内已无 `delayMillis`（grep 核验）；单一 600ms sweep，相位差 1/3 周期。
2. 同名遮蔽：`LoaderDots` / `InkLoadingDots` / `SearchLoadingDots` / `RefreshingIndicator` / `HalfSheetLoadingDots` 全仓各仅定义一次，无布局作用域内同名扩展；调用点均显式 import 顶层件，未出现 scope 同名静默胜出。
3. 一次性效果：本轮未新增 `LaunchedEffect` 或状态布尔边沿触发；加载点为常驻无限动画，不涉及 one-shot 事件补发。

### 边界

- 未跑 gradlew / gradle / javac / kotlinc（按禁令，编译结论只认云端 CI）。
- 书架旧三角波 alpha 改为共享窗口三角脉冲（前半程升 1、后半程回落常驻），视觉口径以规格「依次亮灭」为准。
- 本轮返修入库文件：`ComponentPalette.kt`、`LoaderDots.kt`（新增）、`InkButton.kt`、`InkHalfSheet.kt`、`dialog/WaitOverlay.kt`、`viewlayer/ViewLayerVideo.kt`、`BookshelfScreen.kt`、`SearchFallback.kt`、`GlobalMotionTokensTest.kt` + 本报告。
- 返修代码提交 HEAD：`ca28a7b326cd2509e499ccee3d055f171f0f6292`（9 个主代码 / 测试文件 + 新增 `LoaderDots.kt`）；本报告紧随其后提交，分支最终 HEAD 以远端 `wip/MOTION400` 推送后 `git ls-remote` 对账为准。
