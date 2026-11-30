# 实现报告 · SheetHostContract.shouldDismiss 三处边界测试补测（只增测试，禁碰生产件，2026-11-30）

锚点卡：`docs/锚点/实现-SheetHost边界测试补测-2026-11-30.md`

- 必读文件：`docs/机制-子代理必读.md`，sha256 前 12 位：`393f2d9f249f`
- 必读逐字引用三条（回源 `docs/机制-子代理必读.md`）：
  1. L19：「1. **改前/改后代码对照**（逐处：文件:行号 + before + after）。」
  2. L20：「2. **grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」
  3. L22：「4. **未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」

总结论：通过（静态机检四闸 PASS；编译与单测真值待云端 CI，本单未跑 gradle / kotlinc / 单测）。本单只向既有测试文件 `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` 追加 5 条 @Test（5 → 10 条），生产件 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt` 零改动，既有 5 条断言一行未改。

## 一、任务与范围

- 任务首行（逐字）：补 SheetHostContract.shouldDismiss 的三处边界测试（只增测试，禁碰生产件）。
- 三条绝对路径：
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`（只读，禁写）
  - `/home/user/Doubao/chats/38454122521460994/legado/docs/审计-core测试覆盖盘点-2026-11-30.md`（缺口来源，只读）
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/`（测试落点目录）
- 文件域（独占，硬范围只这一件测试源码 + 本单三份文档）：
  - `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`（既有文件，只追加 @Test，不改既有断言）
  - `docs/实现-SheetHost边界测试补测-2026-11-30.md`（本报告）
  - `docs/锚点/实现-SheetHost边界测试补测-2026-11-30.md`（锚点卡）
  - `docs/反思-SheetHost边界测试补测-2026-11-30.md`（反思）
- 缺口来源：`docs/审计-core测试覆盖盘点-2026-11-30.md` §3-10（L178-L180、L310）。

## 二、源码真身与缺口核对（以 core 源码为准）

`shouldDismiss` 真身（`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:201-206`，private，经 `SheetHostReducer.reduce` 公开入口驱动）：

```kotlin
private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
    val c = SheetHostContract.Contract
    val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
    return clamped < c.DISMISS_THRESHOLD ||
        (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)
}
```

- 判定式为严格 `<` / 严格 `>`：等值不落入关闭分支。
- 早退分支：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154-155`（Drag，`!state.open` 原样返回）、`:169-170`（Release，`!state.open` 原样返回）。
- closable 分支：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:185-193`（`state.open && state.closable` 才吞并并关闭；否则不吞并、状态原样）。

### 与任务书摘要 / 审计原文的差异点名

1. 任务书摘要称「closable=false 分支：禁止关闭时 shouldDismiss 恒 false」。**源码实际口径**：`closable` 只闸 `BackPressed`（:185），`Release` / `shouldDismiss` 路径**不读 closable**，源码不存在「不可关态手势快甩被拦截」的分支。审计 §3-10 原文（L180）写的是「`closable=false` 时 BackPressed 不吞并、状态原样」，与源码一致。本单按源码补 BackPressed 用例；未写「Release 被 closable 拦截」的断言（无此分支，硬写即假断言）。
2. `shouldDismiss` 为 `private`，测试不直调私有函数；全部经 `SheetHostReducer.reduce(state, action)` 公开入口驱动，断言绑行为值：`next.open` / `next.progress` / `next.closable` / `next.contentSlots` / `consumeBack`，不绑内部实现细节。
3. 止损核对：三处在源码中均有真实对应分支，**不存在「审计报告与实际不符、缺口不成立」的情形**；唯一不符点是上述 closable 摘要口径，已按源码纠正。

## 三、改动清单（文件:行 + before/after）

### 3.1 既有测试文件追加（唯一被改源码件）

文件：`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`

- before：83 行，5 条 @Test（L26 / L37 / L48 / L61 / L74），既有断言全部保留未动。
- after：150 行，10 条 @Test（原 5 条 + 新增 5 条，L84 / L95 / L106 / L117 / L136）。

### 3.2 三处缺口 × 新增用例对照表

| 缺口编号 | 审计出处（源码分支） | 新增用例（测试文件:行） | 输入值 | 期望行为值（断言绑定） |
| --- | --- | --- | --- | --- |
| ① 临界等值 · 低段阈值 | `:204` `clamped < DISMISS_THRESHOLD`（严格 `<`） | `占屏比例恰等于低段阈值松手保持展开`（:85-93） | open 态 → `Drag(0.15f, 0f)` → `Release(0f)`；fraction 恰等于 `DISMISS_THRESHOLD` 0.15f | `next.open == true`；`next.progress == 1f`（回弹全升锚点）；等值不关闭 |
| ① 临界等值 · 速度阈值 | `:205` `velocityPxPerSec > DISMISS_VELOCITY_PX_PER_SEC`（严格 `>`） | `下甩速度恰等于关闭阈值中段松手保持展开`（:96-104） | open 态 → `Drag(0.40f, 0f)` → `Release(600f)`；velocity 恰等于 600f | `next.open == true`；`next.progress == 1f`；等值不关闭 |
| ① 临界等值 · 高度上限 | `:205` `clamped < MAX_HEIGHT_FRACTION`（严格 `<`） | `占屏比例恰等于高度上限快甩仍保持展开`（:107-115） | open 态 → `Drag(0.60f, 800f)` → `Release(800f)`；fraction 恰等于 `MAX_HEIGHT_FRACTION` 0.60f，速度 800f | `next.open == true`；`next.progress == 1f`；贴上限即使快甩也不关闭 |
| ② 未打开态早退 | `:154-155` Drag 早退；`:169-170` Release 早退 | `收起态拖拽松手均原样早退`（:118-134） | closed 态（open=false, progress=0f, 带 slots）→ `Drag(0.30f, 500f)`；再 `Release(900f)` | 两动作后 `next.open == false`、`next.progress == 0f`、`contentSlots` 原样、`consumeBack == false` |
| ③ closable=false 分支 | `:185-193` BackPressed 双条件 | `不可关闭态返回键不吞并且状态原样`（:137-149） | open 态 + `closable=false` + progress=0.80f + 带 slots → `BackPressed` | `consumeBack == false`；`next.open == true`；`next.progress == 0.80f`；`next.closable == false`；`contentSlots` 原样 |

### 3.3 断言改坏推演（改坏会红）

- 若 `:204` 被后人写成 `<= DISMISS_THRESHOLD`（等值关闭），用例 ①一将在 `next.open` 处红。
- 若 `:205` 速度比较被写成 `>= 600f`，用例 ①二将红。
- 若 `:205` 高度比较被写成 `<= 0.60f`，用例 ①三将红。
- 若 `:154` / `:169` 早退守卫被删（收起态也迁移进度），用例 ② 的 `next.progress == 0f` / 槽位原样断言将红。
- 若 `:185` 双条件被改成只判 `state.open`（不可关态也吞并），用例 ③ 的 `consumeBack == false` 与 `next.closable == false` 将红。

## 四、grep 证据（真实输出）

### 4.1 shouldDismiss 真身（改前勘察命令原文）

命令：`cd /home/user/Doubao/chats/38454122521460994/legado && grep -n "fun shouldDismiss" -A 30 core/src/main/java/io/legado/app/core/host/SheetHostContract.kt && find core/src/test -name '*Sheet*' -o -name '*Host*' | sort`

```
201:    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
202-        val c = SheetHostContract.Contract
203-        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
204-        return clamped < c.DISMISS_THRESHOLD ||
205-            (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)
206-    }
207-}
core/src/test/java/io/legado/app/core/host/card/CardHostContractTest.kt
core/src/test/java/io/legado/app/core/host/ReadingHostReducerTest.kt
core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt
```

既有 `SheetHostContractTest.kt` 存在，按规则在其上追加，未新建文件。

### 4.2 @Test 改前 / 改后计数

改前（`grep -n "@Test" …SheetHostContractTest.kt`）：

```
26:    @Test
37:    @Test
48:    @Test
61:    @Test
74:    @Test
```

改前计数：`grep -c "@Test"` = **5**。

改后：

```
26:    @Test
37:    @Test
48:    @Test
61:    @Test
74:    @Test
84:    @Test
95:    @Test
106:    @Test
117:    @Test
136:    @Test
```

改后计数：`grep -c "@Test"` = **10**（净增 5）。

新增用例名回证（`grep -n "fun \`" …`）：

```
85:    fun `占屏比例恰等于低段阈值松手保持展开`() {
96:    fun `下甩速度恰等于关闭阈值中段松手保持展开`() {
107:    fun `占屏比例恰等于高度上限快甩仍保持展开`() {
118:    fun `收起态拖拽松手均原样早退`() {
137:    fun `不可关闭态返回键不吞并且状态原样`() {
```

### 4.3 生产件零改动核验

`git status --porcelain -- core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`：

```
 M core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
```

说明：该 ` M` **非本单产物**。工作树开工前即存在，为另一单 Q-731 的注释行号订正（`git diff --numstat` 改前 = `8 8`，改后仍 = `8 8`，8 行注释 / 8 行注释，0 行代码改动）。本单对生产件零写入；改前改后 numstat 一致：

```
8	8	core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
```

### 4.4 git diff --stat（core 域）

```
 .../io/legado/app/core/host/SheetHostContract.kt   | 16 +++---
 .../component/ComponentInteractionContractTest.kt  | 34 +++++++++++
 .../legado/app/core/host/SheetHostContractTest.kt  | 67 ++++++++++++++++++++++
 3 files changed, 109 insertions(+), 8 deletions(-)
```

本单只对应 `SheetHostContractTest.kt`（+67 行，唯一测试改动件）；`SheetHostContract.kt` 的 16 行符号变动为 Q-731 注释订正，`ComponentInteractionContractTest.kt` +34 为另一单产物，均未触碰。

### 4.5 四闸机检真实输出

命令：`python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`

```
KOTLIN-LINT: PASS（1 个文件）
rc=0
```

命令：`python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：37 个 .kt 无平台/androidx 与 ui 反向依赖
rc=0
```

命令：`python3 data_scripts/check-test-fun-names.py app/src/test core/src/test`

```
TEST-FUN-NAME: PASS（无反引号函数名含 . : [ ] / ; < >）
rc=0
```

命令：`python3 data_scripts/check-test-source.py app/src core/src`

```
ERROR：0
WARN：0
ERROR=0 WARN=0
rc=0
```

### 4.6 证据锚点（全路径回源，2026-11-30 工作树 `sed -n` 实测）

- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:201` — `private fun shouldDismiss(...)` 签名
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154` — Drag 分支早退条件行（`!state.open` 早退）
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:159` — Drag 落点 `action.fraction.coerceIn(...)`
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:184` — `HostAction.BackPressed` 分支
- `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt:85` — 用例 `占屏比例恰等于低段阈值松手保持展开`
- `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt:118` — 用例 `收起态拖拽松手均原样早退`
- `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt:137` — 用例 `不可关闭态返回键不吞并且状态原样`

## 五、二阶三阶影响

- 直接效果：三处缺口被行为级断言锁住——严格不等号等值方向、收起态早退、不可关态返回键口径。
- 连带影响：改动面仅限 core 测试源集，不新增 / 删除 / 改名任何 main 符号，不影响 `SheetHostReducer.reduce` 的公开签名与既有调用方；测试不 import 平台类型，core 纯度闸不受影响。
- 用户行为与维护成本：阈值 / 守卫条件若被回归改错，对应用例在 CI 直接红；未来若调整三档常数（0.15 / 0.60 / 600），需同步复核这五条用例的字面量取值。

## 六、反例与边界（先假设本单判断有误）

1. 浮点等值边界：0.15f / 0.60f / 600f 均为 `Contract` 镜像常数的字面量同值；断言绑的是 `next.open` / `next.progress` 行为值，未做「测试字面量 == 常数」的耦合比对，常数调整时用例仍按行为重判。
2. 收起态两种槽位形态：本单用带 slots 的 closed 态验证槽位原样；`HostState.Closed`（空槽）路径已被既有第 ③ 条用例覆盖，未重复。
3. closable=false × 手势关闭：源码 Release 路径不读 closable，本单不补该方向断言；若产品要求「降级态禁止手势关闭」，属新口径，需改生产件另立单（见交接）。
4. NaN / Inf fraction 与速度输入：审计 §3-10 未列，本单未覆盖，记交接挂账。

## 七、认知成本

本单未新增概念、抽象层或公开入口；沿用既有 `openState` 辅助函数与全限定类型口径（`SheetHostContract.HostState` / `HostAction`）。接手人读五条新用例即可反查 `reduce` 的三个守卫分支，无额外上下文依赖。

## 八、未验证项（显式声明）

- 未跑 gradle / kotlinc / assemble / 单元测试（本仓硬红线：编译与单测真值只由云端 CI 给）；五条用例的运行期通过性待 CI 证实。
- 未上真机；未测 Compose / 视觉侧接缝表现（本单范围纯 core 状态机）。
- 生产件 Q-731 注释订正的内容本单未复核其正确性，只确认本单未写入该文件。

## 九、交接（发现但未改的跨模块问题）

1. 审计 §3-10 第四点：`Drag` fraction 越界 clamp 到 0..0.60 的落点未直接断言（`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:159-161`）；不在本单三缺口内，建议另派一条 clamp 落点补测单。
2. 口径待产品确认：`closable=false` 当前只拦返回键，不拦拖拽 / 快甩关闭；若降级态（加载 / 禁用）要求手势也不可关，源码缺该守卫，需产品确认后另立生产件改动单。
3. 双份常数：`Contract` 阈值 / 速度 / 上限与 `ui/components/HalfSheetModel.kt` 的 `HalfSheetAnchors` 双份镜像，源码注释已登记「旧件下沉 core 后收口」，本单不处理。
