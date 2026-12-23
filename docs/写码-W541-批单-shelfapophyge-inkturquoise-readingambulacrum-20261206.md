# 写码单 W541 批单 · shelfapophyge / inkturquoise / readingambulacrum

> 补写说明：本报告由第 18 轮（2026-12-06）主控补写。原单两包（shelfapophyge / inkturquoise）代码已落盘、报告未写；第三包 `readingambulacrum` 换棒时只建了空目录，由主控按同一契约补写 4 件（提交 `387fef7b8`）。本报告按落盘代码逐条对照，不改契约。
> 入库提交：`70cf69731`（前两包）+ `387fef7b8`（第三包）。

## 1. 范围

三包各四件，共 12 个 `.kt`，三包互不 import，零平台依赖。

- `core/src/main/java/io/legado/app/core/host/shelfapophyge/` 369 行 · Test 203 行 / 19 测
- `core/src/main/java/io/legado/app/core/host/inkturquoise/` 369 行 · Test 203 行 / 19 测
- `core/src/main/java/io/legado/app/core/host/readingambulacrum/` 354 行 · Test 162 行 / 13 测（主控补写）

## 2. 契约（判据 ↔ 文件:行）

### 包 A `shelfapophyge`（柱脚起弧 apophyge：radiusMm / transitionRatio → cushion，过渡 < 0.15 判断弧）

- ① radiusMm 钳 [2,50]：`ShelfapophygeHost.kt:28` RADIUS_MIN=2f、`:31` RADIUS_MAX=50f
- ② transitionRatio 钳 [0,1]：`:37` TRANSITION_MIN=0f、`:40` TRANSITION_MAX=1f
- ③ cushion = min(1, r/50×0.5 + t×0.5)：`:34` RADIUS_WEIGHT、`:43` TRANSITION_WEIGHT、`:46`/`:49` 归一界、`:206` `recomputeCushion()`
- ④ transition < 0.15 判 broken：`:52` BROKEN_GATE=0.15f、`:142`/`:188` 置位
- ⑤ 同 r+t 幂等 / ⑥ 四态：Reset 清标记 `:218`

### 包 B `inkturquoise`（石绿 turquoise：grain / copperRatio → saturation，铜比 < 0.1 判发闷）

- ① grain 钳 [0,1]：`InkturquoiseHost.kt:28`/`:31`
- ② copperRatio 钳 [0,1]：`:37`/`:40`
- ③ saturation = min(1, grain×0.35 + copper×0.65)：`:34` GRAIN_WEIGHT=0.35f、`:43` COPPER_WEIGHT=0.65f、`:46`/`:49` 归一界、`:206` `recomputeSaturation()`
- ④ copper < 0.1 判 dulled：`:52` DULLED_GATE=0.1f、`:142`/`:188` 置位
- ⑤ 同 grain+copper 幂等 / ⑥ 四态：Reset 清标记 `:218`

### 包 C `readingambulacrum`（廊段 ambulacrum：bays / turnNodes → flow，转角 > 12 判淤塞）

- ① bays 钳 [1,80]：`ReadingambulacrumHost.kt:28` BAYS_MIN=1、`:31` BAYS_MAX=80
- ② turnNodes 钳 [0,16]：`:37` TURNS_MIN=0、`:40` TURNS_MAX=16
- ③ flow = min(1, bays/80×0.55 + (16−turns)/16×0.45)：`:34` BAYS_WEIGHT=0.55f、`:43` TURNS_WEIGHT=0.45f、`:46`/`:49` 归一界、`:198` `recomputeFlow()`
- ④ turns > 12 判 congested：`:52` CONGESTED_GATE=12、`:138`/`:180` 置位
- ⑤ 同 bays+turns 幂等（原始值比对）/ ⑥ 四态：Reset 清标记 `:210`

## 3. 查重五层

- 目录名：三包名在 `core/src/main/java/io/legado/app/core/host` 下唯一。
- 类名 / 符号：`class \(ShelfapophygeHost\|InkturquoiseHost\|ReadingambulacrumHost\)` 仅本包命中。
- 跟踪面：`git ls-files` 各 4 条（第三包由提交 `387fef7b8` 补齐）。
- 远端：入库前为空。

## 4. 闸（补写时实跑）

- 语法闸逐文件过 12 件；行预算只报不拦，主线 354–369 行，未越 600 档。
- 纯净度 grep 三包全 0；`readingambulacrum` 的 13 条 @Test 已逐条钉判据（含 12/13 端点与 1/80 极值）。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

- 二阶：三包同为悬空内核；`readingambulacrum` 是主控补写，风格与另两包一致（同模板、同 Mark/Stage 口径），不会形成第二套写法。
- 三阶：补包路径证明“空目录 + 无人报告”是换棒的常见断点；下一棒若看到空目录，按 `git ls-files` 与目录内容差异判定是“未开工”还是“已开工”，不要当已入库。
- 反例边界三条：① turns 恰 12 不判淤塞、13 才判；② 未设 bays 时 turns 被拒且快照保持 Empty（不静默 Ready）；③ 钳制后的原始值参与幂等，重复越界上报不重复计 clamped。
- 认知成本：三包同构，任一包 Host 头 KDoc 即完整契约。

## 6. 未验证项

- 编译与单测未跑（禁本地编译），真值待云端 CI。
- 接线：零调用方，写码期预期状态。

## 7. 交接

- `readingambulacrum` 已补齐；W541 三包齐件，无需再派补件单。

## 8. 新发现问题

- 换棒断点会留下“空目录”，与“未开工”肉眼难分。建议下一棒开工先跑一次空目录扫描（`find core -type d -empty`），把空目录当未完成登记，不当已交付。

域: core/host/{shelfapophyge,inkturquoise,readingambulacrum}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W541 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
