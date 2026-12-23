# 写码单 W538 批单 · shelfancon / inkredlead / readingpergula

> 补写说明：本报告由第 18 轮（2026-12-06）主控补写。原单三包子代理在换棒时被打断，代码已落盘但报告未写；本报告只按落盘代码与派单契约逐条对照，不改代码、不改契约。
> 入库提交：`70cf69731`（8 包 32 文件）本单 3 包在内；工作分支 `wip/q549-q553-20261129`。

## 1. 范围

三包各四件（主源码 3 + 同名单测 1），共 12 个 `.kt`，三包互不 import，零平台依赖。

- `core/src/main/java/io/legado/app/core/host/shelfancon/` 350 行 · Test 164 行 / 15 测
- `core/src/main/java/io/legado/app/core/host/inkredlead/` 359 行 · Test 177 行 / 16 测
- `core/src/main/java/io/legado/app/core/host/readingpergula/` 361 行 · Test 169 行 / 15 测

## 2. 契约（判据 ↔ 文件:行）

### 包 A `shelfancon`（托臂 ancon：armLengthMm / voluteTurns → cantilever，超 320 判倾斜）

- ① armLengthMm 钳 [10, 400]：`ShelfanconHost.kt:26` ARM_MIN=10、`:29` ARM_MAX=400
- ② voluteTurns 钳 [0, 6]：`:32` TURN_MIN=0、`:35` TURN_MAX=6
- ③ cantilever = min(1, arm/400×0.6 + turns/6×0.4)：`:38` ARM_FULL、`:41` TURN_FULL、`:44` ARM_WEIGHT=0.6f、`:47` TURN_WEIGHT=0.4f、`:53` CANT_MIN、`:56` CANT_MAX
- ④ arm > 320 判 leaning：`:50` LEAN_THRESHOLD=320、`:197` `leaning = armLengthMm > LEAN_THRESHOLD`
- ⑤ 同 arm+turns 幂等 / ⑥ 四态：见 `ShelfanconHost.kt` 分发与 `refreshStage`；Reset 清标记 `:207`

### 包 B `inkredlead`（铅丹 redlead：fineness / oilRatio → opacity，油比 > 0.7 判返碱）

- ① fineness 钳 [0,1]：`InkredleadHost.kt:26`/`:29`
- ② oilRatio 钳 [0,1]：`:32`/`:35`
- ③ opacity = min(1, fine×0.65 + oil×0.35)：`:38` FINE_WEIGHT=0.65f、`:41` OIL_WEIGHT=0.35f、`:47`/`:50` 归一界
- ④ oil > 0.7 判 effloresced：`:44` EFF_THRESHOLD=0.7f、`:199` `effloresced = oilRatio > EFF_THRESHOLD`
- ⑤ 同 fine+oil 幂等 / ⑥ 四态：Reset 清标记 `:209`；快照回读 `:248`

### 包 C `readingpergula`（前廊 pergula：colonnade / eaveSpanM → shade，檐距 < 1.5 判漏光）

- ① colonnade 钳 [2,40]：`ReadingpergulaHost.kt:26`/`:29`
- ② eaveSpanM 钳 [0.5,6]：`:32`/`:35`
- ③ shade = min(1, col/40×0.45 + span/6×0.55)：`:38` COL_FULL、`:41` SPAN_FULL、`:44` COL_WEIGHT=0.45f、`:47` SPAN_WEIGHT=0.55f
- ④ span < 1.5 判 leaking：`:50` LEAK_THRESHOLD=1.5f、`:201` `leaking = eaveSpanM < LEAK_THRESHOLD`
- ⑤ 同 col+span 幂等 / ⑥ 四态：Reset 清标记 `:211`

## 3. 查重五层

- 目录名：`ls core/src/main/java/io/legado/app/core/host | grep -E '^(shelfancon|inkredlead|readingpergula)$'` 各仅一条（本包自身）。
- 类名 / 符号：`grep -rl "class \(ShelfanconHost\|InkredleadHost\|ReadingpergulaHost\)" core/src` 仅命中本包。
- 跟踪面：`git ls-files "core/src/*/java/io/legado/app/core/host/{shelfancon,inkredlead,readingpergula}/*"` 各 4 条。
- 远端：`git ls-tree -r origin/wip/q549-q553-20261129 --name-only | grep` 同名包为空（入库前）。

## 4. 闸（本报告补写时实跑）

- 语法闸：逐文件驱动跑 `data_scripts/kotlin-syntax-lint.py`，12 件逐件过（满仓跑会 rc=124 超时，已按逐文件口径）。
- 行预算：`check-line-budget.py` 只报不拦；三包主线 350/359/361 行，未越 600 档。
- 纯净度：`grep -rn "import android|androidx|java.io.|java.nio.|System.currentTimeMillis"` 三包全 0。

## 5. 二阶三阶影响 / 反例边界 / 认知成本

- 二阶：三包只写状态机，不接线，故对 app 层零影响；风险点是同域又长出一批“无调用方”的包，长期会推高 core 的文件数与新人理解成本——这条与第 17 轮 a2 判废同源，接线前须按调用点收敛，不许再堆悬空层。
- 三阶：批单把“三包一单”固定成节奏后，包名空间（建筑线脚 / 颜料 / 古室）会持续消耗；命名冲突概率随时间上升，故每单开工前必须自己跑一次 `git ls-files` 查名，不许凭记忆。
- 反例边界三条：① arm 恰 320 时不算 leaning（判据是严格大于），单测须钉边界；② 钳制后原始值仍参与幂等比对，重复提交 999 也算幂等，不会重复计 clamped；③ 未设主轴参数时投次参数被拒（REJECTED），不静默落 Ready。
- 认知成本：每包四件、命名 `<域><参数>Spec/State/Event/Mark/Stage/Stats`，读一件即可推全包；新增接手者只需读 Host 头 KDoc 的六条判据。

## 6. 未验证项

- 编译与单测：未跑（禁本地编译），真值待云端 CI。
- 接线：零调用方，属“写码期”预期状态，不是缺陷。

## 7. 交接

- 下一棒：本单不需要补件；若要接线，按 `core/host` 的端口口径接，不要就地改 Host 状态。

## 8. 新发现问题

- 换棒时子代理可能在“代码落盘、报告未写”处被打断，导致批单缺报告而代码已入库。处置：由主控按落盘代码补写报告，并在报告首行标明补写来源，不冒充原子代理自述。

域: core/host/{shelfancon,inkredlead,readingpergula}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W538 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
