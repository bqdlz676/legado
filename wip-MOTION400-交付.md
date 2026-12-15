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
