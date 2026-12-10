# 修红 · roundToInt 接收者类型 N 分区（2026-12-08）

## 一、任务锚点

- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- CI 实证：job `147192022678`，run `47980018414`
- 范围（三包，互不 import）：
  - `core/src/main/java/io/legado/app/core/host/inkchromeoxide13/Host.kt`
  - `core/src/main/java/io/legado/app/core/host/readingpinax13/Host.kt`
  - `core/src/main/java/io/legado/app/core/host/shelfabacus17/Host.kt`
- 机制口径（不许变）：双峰统计；`dominanceMilli = round(10000.0 * max(lowCount, highCount) / (lowCount + highCount))`；空计数返回 0。
- 约束遵守：未跑 git / gradlew / gradle / javac / kotlinc；未读规格文档；未整仓扫描；测试文件、包名、类名、字段名、文件路径均未改。

## 二、CI 报错对照（任务书原文，逐字回源）

1. `inkchromeoxide13/Host.kt:95:16` — `Candidate 'fun Double.roundToInt(): Int' is inapplicable because of a receiver type mismatch.`
2. `readingpinax13/Host.kt:85:9` — 同上。
3. `readingpinax13/Host.kt:95:16` — 同上。
4. `shelfabacus17/Host.kt:85:9` — 同上。
5. `shelfabacus17/Host.kt:95:16` — 同上。

报错含义：`.roundToInt()` 的接收者不是 `Double`（也不是 `Float`），而是 `Int`/`Long` 一类整型；`kotlin.math` 只给 `Double`/`Float` 提供 `roundToInt` 扩展，整型接收者无候选可用。行号以 grep 实际定位为准（任务书已允许漂移）。

## 三、磁盘现状逐处判定（grep 定位 + 类型推断）

三包内 `roundToInt()` 调用共 5 处，逐一核对接收者表达式：

1. `inkchromeoxide13/Host.kt:95`
   - 接收者表达式：`(SCALE.toDouble() * dominant.toDouble() / total.toDouble())`
   - 类型推断：`SCALE: Int` → `.toDouble(): Double`；`dominant: Int`（`if (lowCount >= highCount) lowCount else highCount`，两侧均 `Int`）→ `Double`；`total: Int`（`lowCount + highCount`，均 `Int`）→ `Double`；`Double * Double / Double = Double`。
   - 判定：接收者为 `Double`，`Double.roundToInt()` 候选适用。✅

2. `readingpinax13/Host.kt:85`
   - 接收者表达式：`(SCALE.toDouble() * slips.toDouble() / SLIPS_MAX.toDouble())`
   - 类型推断：`slips: Int`，`SLIPS_MAX: Int = 36`，均 `.toDouble()`；`Double * Double / Double = Double`。
   - 判定：接收者为 `Double`。✅

3. `readingpinax13/Host.kt:95`
   - 接收者表达式：`(SCALE.toDouble() * dominant.toDouble() / total.toDouble())`
   - 类型推断：同第 1 处，`Double`。✅

4. `shelfabacus17/Host.kt:85`
   - 接收者表达式：`(SCALE.toDouble() * bead.toDouble() / BEAD_MAX.toDouble())`
   - 类型推断：`bead: Int`，`BEAD_MAX: Int = 24`，均 `.toDouble()`；`Double * Double / Double = Double`。
   - 判定：接收者为 `Double`。✅

5. `shelfabacus17/Host.kt:95`
   - 接收者表达式：`(SCALE.toDouble() * dominant.toDouble() / total.toDouble())`
   - 类型推断：同第 1 处，`Double`。✅

补充核对：

- 三包 `Stats.kt` 的 `eventTotal / lowCount / highCount / ClampCount / successCount` 全部 `Int`（已逐字段 grep 核对）；`Model.kt` 字段均 `Int`；三包内无 `Float`/`Long` 局部量混入取整链。
- `inkchromeoxide13/Host.kt:85` 为 `chrome * SAMPLE_STEP`（`Int` 直乘，规格口径即整数乘 1000，不取整），不在本轮报错清单内，保持原样。
- 三包 `Host.kt` 第 3 行均有 `import kotlin.math.roundToInt`，无本地同名扩展遮蔽。

## 四、修法与语义守恒

- 修法口径：取整链先在 `Double` 上做乘除，再 `.roundToInt()`；整数参与处显式 `.toDouble()`（任务书允许的三种等价写法之一：`10000.0 * mx / total`、中间量声明为 `Double`、整数前 `.toDouble()`）。
- 语义未变：分子系数仍是 10000；`dominant` 仍是两侧计数较大者；`total = lowCount + highCount`；`total == 0` 仍提前返回 0；`scoreMilli` 仍等于 `dominanceMilli`；样本分界 `< 5000` 低侧、`>= 5000` 高侧未动。
- 取整口径：`kotlin.math.roundToInt`，半值远离零；基准与补充用例无 `.5` 半值边界。

### 改动前 / 改动后逐行对照

说明：本地已核对的两份工作副本（主仓库 `legado/`、`wt-redfix/`）三包 `Host.kt` 均已是下文「改动后」形态；`legado-b/`、`legado-origin-5958efb4b/` 为上游旧快照，不含本三包。CI 快照中的修前逐字行未在本地留存可回源快照，下列修前行是按编译器报错（接收者为整型）与 W632 公式还原的 `Int` 整除等价写法，仅作对照，不作逐字回源锚点。

1. `inkchromeoxide13/Host.kt:95`
   - 修前（还原，Int 整除）：`return (SCALE * dominant / total).roundToInt()` —— 整型相乘再整型整除，结果 `Int`，接收者类型不匹配。
   - 修后（磁盘现状，逐字）：`return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()`

2. `readingpinax13/Host.kt:85`
   - 修前（还原，Int 整除）：`(SCALE * slips / SLIPS_MAX).roundToInt()`
   - 修后（磁盘现状，逐字）：`(SCALE.toDouble() * slips.toDouble() / SLIPS_MAX.toDouble()).roundToInt()`

3. `readingpinax13/Host.kt:95`
   - 修前（还原，Int 整除）：`return (SCALE * dominant / total).roundToInt()`
   - 修后（磁盘现状，逐字）：`return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()`

4. `shelfabacus17/Host.kt:85`
   - 修前（还原，Int 整除）：`(SCALE * bead / BEAD_MAX).roundToInt()`
   - 修后（磁盘现状，逐字）：`(SCALE.toDouble() * bead.toDouble() / BEAD_MAX.toDouble()).roundToInt()`

5. `shelfabacus17/Host.kt:95`
   - 修前（还原，Int 整除）：`return (SCALE * dominant / total).roundToInt()`
   - 修后（磁盘现状，逐字）：`return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()`

## 五、Python 复算（浮点四舍五入 vs 整型整除截断，对测试断言）

取整函数按 Kotlin `roundToInt` 口径实现：正数 `floor(x + 0.5)`，半值远离零。复算覆盖三包基准与补充用例全部入参。

- readingpinax13 样本 `round(10000.0 * slips / 36.0)`：
  - slips 36：断言 10000，浮点 10000，整除 10000，一致。
  - slips 18：断言 5000，浮点 5000，整除 5000，一致。
  - slips 12：断言 3333，浮点 3333，整除 3333，一致。
  - slips 4：断言 1111，浮点 1111，整除 1111，一致。
  - slips 27：断言 7500，浮点 7500，整除 7500，一致。
  - slips 17：断言 4722，浮点 4722，整除 4722，一致。
  - slips 0：断言 0，浮点 0，整除 0，一致。
- shelfabacus17 样本 `round(10000.0 * bead / 24.0)`：
  - bead 24：断言 10000，浮点 10000，整除 10000，一致。
  - bead 12：断言 5000，浮点 5000，整除 5000，一致。
  - bead 6：断言 2500，浮点 2500，整除 2500，一致。
  - bead 0：断言 0，浮点 0，整除 0，一致。
  - bead 18：断言 7500，浮点 7500，整除 7500，一致。
  - bead 11：断言 4583，浮点 4583，整除 4583，一致。
- dominanceMilli `round(10000.0 * max(low, high) / (low + high))`：
  - low 0 / high 1：断言 10000，浮点 10000，整除 10000，一致。
  - low 0 / high 2：断言 10000，浮点 10000，整除 10000，一致。
  - low 1 / high 2：断言 6667，浮点 6667，整除 6666，**整除截断与断言不一致**（10000*2/3 = 6666.67，截断得 6666，四舍五入得 6667）。
  - low 2 / high 2：断言 5000，浮点 5000，整除 5000，一致。
  - low 2 / high 3：断言 6000，浮点 6000，整除 6000，一致。
  - low 1 / high 0：断言 10000，浮点 10000，整除 10000，一致。
  - low 3 / high 0：断言 10000，浮点 10000，整除 10000，一致。

结论：浮点四舍五入写法与全部 20 条样本/优势度断言一致；整型整除写法在 `low 1 / high 2` 一例上丢精度（6666 ≠ 6667），不可采用。当前磁盘代码为浮点写法，口径与断言一致。

## 六、grep 复核输出（命令原文与结果）

命令：

```
grep -n "roundToInt()" \
  core/src/main/java/io/legado/app/core/host/inkchromeoxide13/Host.kt \
  core/src/main/java/io/legado/app/core/host/readingpinax13/Host.kt \
  core/src/main/java/io/legado/app/core/host/shelfabacus17/Host.kt
```

结果（逐字）：

```
core/src/main/java/io/legado/app/core/host/inkchromeoxide13/Host.kt:95:        return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()
core/src/main/java/io/legado/app/core/host/readingpinax13/Host.kt:85:        (SCALE.toDouble() * slips.toDouble() / SLIPS_MAX.toDouble()).roundToInt()
core/src/main/java/io/legado/app/core/host/readingpinax13/Host.kt:95:        return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()
core/src/main/java/io/legado/app/core/host/shelfabacus17/Host.kt:85:        (SCALE.toDouble() * bead.toDouble() / BEAD_MAX.toDouble()).roundToInt()
core/src/main/java/io/legado/app/core/host/shelfabacus17/Host.kt:95:        return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()
```

每一处的乘除链均含 `.toDouble()` 显式转换，接收者推断为 `Double`；三包内无第二个 `roundToInt()` 调用点，无遗留整型接收者。

## 七、测试文件未改动核对

- 测试文件（mtime 2026-12-08 11:20，本单未触碰）：
  - `core/src/test/java/io/legado/app/core/host/inkchromeoxide13/ChromeBimodalHostTest.kt`
  - `core/src/test/java/io/legado/app/core/host/readingpinax13/SlipBimodalHostTest.kt`
  - `core/src/test/java/io/legado/app/core/host/shelfabacus17/BeadBimodalHostTest.kt`
- 关键断言回源（`sampleMilli` / `dominanceMilli` / `scoreMilli`）：
  - rp13：`:37` 10000、`:40` 10000、`:50` 5000、`:53` 10000、`:63` 3333、`:66` 6667、`:77` 1111、`:80` 5000、`:92` 7500、`:95` 6000、`:115` 3333、`:117` 1111、`:119` 4722、`:122` 10000、`:135` 6667、`:148` 5000、`:218` 6000。
  - ab17：`:37` 10000、`:40` 10000、`:50` 5000、`:53` 10000、`:63` 2500、`:66` 6667、`:77` 0、`:80` 5000、`:92` 7500、`:95` 6000、`:115` 2500、`:117` 0、`:119` 4583、`:122` 10000、`:135` 6667、`:148` 5000、`:218` 6000。
  - io13：`:37` 10000、`:40` 10000、`:50` 5000、`:53` 10000、`:63` 4000、`:66` 6667、`:77` 1000、`:80` 5000、`:92` 9000、`:95` 6000、`:115` 4000、`:117` 1000、`:119` 0、`:122` 10000、`:135` 6667、`:148` 5000、`:218` 6000。
- 上述断言与第五节浮点复算逐一吻合；本单未改任何测试行。

## 八、二阶 / 三阶影响与边界

- 二阶：三包快照键仍为 `sampleMilli / lowCount / highCount / dominanceMilli / scoreMilli` 五键，键序未变；上游消费方按键取值不受影响。
- 三阶：`dominanceMilli` 与 `scoreMilli` 同值的派生关系未动；Reset 清两计数、不清 `eventTotal`/`clampCount` 的既有口径未动。
- 边界：`total == 0` 仍在取整前提前返回 0，无双侧除零；越界入参仍先 `coerceIn` 再算样本，钳制计数口径未动。
- 未验证项：按约束禁本地编译，类型正确性与单测红绿以云端 CI 为准；本单未跑 gradle / javac / kotlinc，未 add / commit / push。

## 九、结论

- 三包五个 `roundToInt()` 调用点接收者均为 `Double`，编译候选 `Double.roundToInt()` 适用；浮点写法与全部测试断言一致。
- 磁盘现状已是修后形态；本单未再改动源码行（避免对等价正确写法做无收益改写），仅完成定位、类型核对、复算与留档。
- 待云端 CI 复跑确认 job `147192022678` 对应五处 `receiver type mismatch` 报错消除。
