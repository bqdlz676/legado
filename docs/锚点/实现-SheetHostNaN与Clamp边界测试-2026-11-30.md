# 锚点卡 · 实现-SheetHostNaN与Clamp边界测试-2026-11-30（9 条极值用例 / 只增测试）

> 用途：Q-734 挂账①（fraction 越界 clamp 落点）、②（NaN / Inf 输入）的回源锚点。逐字引文禁转述；行号以 core 源码 2026-11-30 快照为准，测试锚点以 `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` 实测为准。

## 一、逐字引文（文件:行）

### 源码真身 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:201`：`private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {`
- `:203`：`val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)`
- `:204`：`return clamped < c.DISMISS_THRESHOLD ||`
- `:205`：`(clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)`
- `:153`：`is SheetHostContract.HostAction.Drag ->`（Drag 分支）
- `:159`：`progress = action.fraction.coerceIn(`（Drag 落点夹持，区间 `0f .. MAX_HEIGHT_FRACTION`）
- `:168`：`is SheetHostContract.HostAction.Release ->`（Release 分支）
- `:184`：`is SheetHostContract.HostAction.BackPressed ->`
- `:185`：`if (state.open && state.closable) {`（closable 唯一被读取处）
- `:93`：`const val DISMISS_THRESHOLD: Float = 0.15f`
- `:96`：`const val DISMISS_VELOCITY_PX_PER_SEC: Float = 600f`
- `:99`：`const val MAX_HEIGHT_FRACTION: Float = 0.60f`

### 防护关键词扫描（空集证明无 NaN/Inf 守卫）

- 命令：`grep -n "isNaN\|isInfinite\|NaN\|INFINITY\|require\|check(" core/src/main/java/io/legado/app/core/host/SheetHostContract.kt` → 空集。

## 二、用例锚点（`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`）

| 编号 | 缺口 | 用例函数名 | 行号 | 输入 → 期望行为值 | 性质 |
| --- | --- | --- | --- | --- | --- |
| 1 | ① 负越界 | `拖拽负越界占屏比例被夹到下界` | `:156-162` | `Drag(-0.5f, 0f)` → `next.progress=0f` | clamp 落点 |
| 2 | ① 上越界 | `拖拽上越界占屏比例被夹到高度上限` | `:165-171` | `Drag(1.5f, 0f)` → `next.progress=0.60f` | clamp 落点 |
| 3 | ① +Inf | `拖拽正无穷占屏比例被夹到高度上限` | `:174-180` | `Drag(+Inf, 0f)` → `next.progress=0.60f` | clamp 落点 |
| 4 | ① -Inf | `拖拽负无穷占屏比例被夹到下界` | `:183-190` | `Drag(-Inf, 0f)` → `next.progress=0f` | clamp 落点 |
| 5 | ② NaN 落点 | `非数字占屏比例不被夹持原样进入进度` | `:198-205` | `Drag(NaN, 0f)` → `next.progress.isNaN()=true`，槽位原样 | 🔴 缺陷锁现状 |
| 6 | ② NaN 进度 | `非数字进度松手即使快甩也不关闭` | `:208-219` | progress=NaN → `Release(900f)` → `next.open=true` | 🔴 缺陷锁现状 |
| 7 | ② NaN 速度 | `非数字速度中段松手不关闭` | `:223-231` | `Drag(0.40f,0f)` → `Release(NaN)` → `next.open=true` | 🔴 缺陷锁现状 |
| 8 | ② +Inf 速度 | `正无穷速度中段快甩必须关闭` | `:234-241` | `Drag(0.40f,0f)` → `Release(+Inf)` → `next.open=false` | Inf 正常关闭 |
| 9 | ② -Inf 速度 | `负无穷速度中段松手保持展开` | `:244-252` | `Drag(0.40f,0f)` → `Release(-Inf)` → `next.open=true`，`progress=1f` | Inf 正常回弹 |

## 三、验收判据（回源命令）

- `grep -c "@Test" core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`：改前 10，改后 19。
- `git status --porcelain -- core/src/main/java/`：`SheetHostContract.kt` 为开工前既有 Q-731 注释订正（numstat `8 8`，0 行逻辑代码），本单零写入；`ComponentInteractionContract.kt` 为并行代理改动，非本单域。
- `python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` → PASS（rc=0）。
- `python3 data_scripts/check-core-purity.py` → PASS（rc=0）。
- `python3 data_scripts/check-test-fun-names.py` → PASS（rc=0）。
- `python3 data_scripts/check-test-source.py` → `ERROR=0 WARN=0`（rc=0）。

## 四、口径备注（防止下任误读）

- `shouldDismiss` 为 private，九条用例全部经 `SheetHostReducer.reduce` 公开入口驱动，不直调私有函数。
- 🔴 用例 5/6/7 是「现状锁」：生产件一旦补 NaN 归一化（修复单落地），这三条会按设计变红，必须同步改写为新口径断言，不可当作回归误修。
- `closable` 在源码中只闸 `BackPressed`（:185），不闸 Drag / Release / Close；「不可关态是否应拦手势关闭」属产品口径待裁，本单不裁决。
- 标准库语义旁证：`Float.coerceIn` 用 `<` / `>` 比较，NaN 两支恒 false → NaN 原样返回；`NaN < x` / `NaN > x` 恒 false → 判定式恒 false（永不关闭）。
