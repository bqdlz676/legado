锚点卡：docs/锚点/返工-GlobePick比较器可测化-2026-11-30.md

# 返工 · GlobePick 两个比较器提为 internal 可测函数（销验收 D-1-R1）2026-11-30

## ANCHOR-ACK（首段逐字回执）

1. 任务首行逐字：按验收 D-1-R1 把 GlobePick 两个比较器提为 internal 可测函数，让删键即红。
2. 三条绝对路径：
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - `/home/user/Doubao/chats/38454122521460994/legado/docs/验收-返工GlobePick并列用例-2026-11-30.md`
3. 第一步命令：`cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '140,165p' core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt && grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`

- 基线分支：`wip/q549-q553-20261129`；开工 HEAD 实测 `9696ee7a3385699bc77b181433668db028164224`。
- 总结论：**PASS（本单改动落盘）**。两个 internal 比较器落盘；`choose` 改调比较器函数，比较器两级选择键与原文逐字一致；比较器级用例 4 条落盘；`@Test` 计数 7 → 11；删键推演逐条成立。编译与单测真值待云端 CI，本单未本地编译、未跑单测。

## 一、缺陷原文逐字（验收 D-1-R1，回源 `docs/验收-返工GlobePick并列用例-2026-11-30.md:90-95`）

> ### D-1-R1（硬缺陷，测试件 / 静态守护层）：NEAREST 第二键误删未被任何断言捕获
>
> - 编号：D-1-R1（D-1 残留子项）。
> - 文件:行：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:146`（被锁对象）；`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:80-93`（未锁住它的用例 1）。
> - 现状原文（生产件 `:146`）：`compareBy({ distSq(touchX, touchY, it.second) }, { it.first })`。
> - 缺陷：删掉第二选择器 `{ it.first }` 后，NEAREST 等距并列结果仍由 stdlib 默认「保留先遍历者」退回 index 0，用例 1 期望 id=11 不变，测试全绿；D-1 判据 5.3 点名的 `:146` 误删路径无守护。

任务书缺陷口径逐字：NEAREST 用例删掉 `:146` 的 `{ it.first }` 后仍绿，因为索引恒等于遍历序、`minWith` 相等保留先遍历者；黑盒用例天然观察不到该键。本单采用验收代理补法 ②：生产件引入可独立测试的比较器。

## 二、改动清单（文件:行 + before/after）

### 2.1 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

**改动 1：新增两个 internal 比较器函数（`:136-153`）。**

- 新签名 1：`internal fun nearestComparator(touchX: Float, touchY: Float): Comparator<Pair<Int, GlobePickCandidate>>`
- 新签名 2：`internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>>`
- 返回类型按止损口径显式标注 `Comparator<Pair<Int, GlobePickCandidate>>`，不依赖类型推断。

**改动 2：`choose` 两个分支改调比较器函数（`:155-164`），行为逐字节等价。**

before（改前 `:141-153`）：

```kotlin
    private fun choose(
        within: List<Pair<Int, GlobePickCandidate>>,
        mode: GlobePickMode,
        touchX: Float,
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        // minWith 收 Comparator；compareBy 两级选择键均为 Comparable（Float / Int），
        // 不再把 Pair 当选择键（Pair 非 Comparable，旧选择算子类型推断失败）。
        GlobePickMode.NEAREST -> within.minWith(
            compareBy({ distSq(touchX, touchY, it.second) }, { it.first })
        )

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(
            compareBy({ it.second.rank }, { it.first })
        )
    }
```

after（改后 `:136-164`）：

```kotlin
    /**
     * NEAREST 比较器（internal 可测）：主键距离平方升序，并列取索引靠前（索引升序）。
     * 提为独立函数：测试直接对比较器断言双向符号，与列表遍历序解耦；第二键被删即红。
     */
    internal fun nearestComparator(
        touchX: Float,
        touchY: Float,
    ): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ distSq(touchX, touchY, it.second) }, { it.first })

    /**
     * TOPMOST 比较器（internal 可测）：主键 rank 升序（由 maxWith 取大者），并列取索引升序；
     * 提为独立函数供比较器级用例直接断言，与遍历序解耦。
     */
    internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ it.second.rank }, { it.first })

    private fun choose(
        within: List<Pair<Int, GlobePickCandidate>>,
        mode: GlobePickMode,
        touchX: Float,
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        GlobePickMode.NEAREST -> within.minWith(nearestComparator(touchX, touchY))

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(topmostComparator())
    }
```

未触碰：`pick()` 返回值语义、`distSq`（`:166-170`）、`choose` 签名、`pickByName`、既有 7 条用例期望值；`internal` 未改 `public`。

### 2.2 测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`

新增 4 条比较器级用例（`:112-154`），与 pick 黑盒解耦：

1. `:112-121` `nearest comparator ties on distance and breaks by index both ways`：等距，index 0 与 1，断言 `compare(a,b) < 0` 且 `compare(b,a) > 0`（严格非 0）。
2. `:123-132` `nearest comparator prefers shorter distance over index order`：不等距，索引方向与距离方向相反，断言主键距离决定胜负。
3. `:134-143` `topmost comparator ties on rank and breaks by index both ways`：等 rank，index 0 与 1，断言双向符号相反且非 0。
4. `:145-154` `topmost comparator prefers higher rank over index order`：不等 rank，索引方向与 rank 方向相反，断言主键 rank 决定胜负。

既有 7 条 `@Test`（`:18` `:31` `:45` `:58` `:71` `:80` `:95`）零改动；既有断言期望值回证：`:90` `assertEquals(11L, ...)`、`:92` `assertEquals(12L, ...)`、`:105` `assertEquals(22L, ...)`、`:107` `assertEquals(21L, ...)` 均原样保留。

## 三、grep 回证（真实输出）

### 3.1 生产件新符号

```
$ grep -n "internal fun nearestComparator\|internal fun topmostComparator" core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
140:    internal fun nearestComparator(
150:    internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>> =
```

### 3.2 新符号调用方反查（生产 + 测试）

```
$ grep -rn "nearestComparator\|topmostComparator" core/src --include=*.kt
core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:140:    internal fun nearestComparator(
core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:150:    internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>> =
core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:160:        GlobePickMode.NEAREST -> within.minWith(nearestComparator(touchX, touchY))
core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:163:        GlobePickMode.TOPMOST -> within.maxWith(topmostComparator())
core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:116:        val cmp = GlobePickContract.nearestComparator(100f, 100f)
core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:127:        val cmp = GlobePickContract.nearestComparator(100f, 100f)
core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:138:        val cmp = GlobePickContract.topmostComparator()
core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:149:        val cmp = GlobePickContract.topmostComparator()
```

生产调用方仅 `choose` 一处；测试调用方 4 处；无 app 侧 / 跨模块引用。`check-orphan-entries.py --list` 未命中两个新符号。

### 3.3 `@Test` 计数

```
$ grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
改前：7
改后：11
```

## 四、删键推演（改坏推演，逐条说明哪几条断言会红）

推演前提：`compareBy({ 主键 }, { it.first })` 两级选择键；删掉第二键后比较器退化为单键 `compareBy({ 主键 })`，主键相等时 `compare` 双向均返回 0。

### 4.1 从 `nearestComparator` 删掉 `{ it.first }`

- 等距用例（`:112-121`，A index 0 `(100f,90f)` distSq=100，B index 1 `(110f,100f)` distSq=100）：
  - 删键后 `cmp.compare(a, b) == 0`，断言 `assertTrue(cmp.compare(a, b) < 0)` → `0 < 0` 为 false，**红**。
  - 删键后 `cmp.compare(b, a) == 0`，断言 `assertTrue(cmp.compare(b, a) > 0)` → `0 > 0` 为 false，**红**。
  - 双向两条断言同时红，证明第二键存在性被比较器级用例锁住；这正是旧黑盒用例观察不到、本单补上的守护面。
- 不等距用例（`:123-132`，A index 0 `(110f,100f)` distSq=100，B index 1 `(105f,100f)` distSq=25）：主键距离不等，符号仍由 distSq 决定，删第二键不改变符号 → **保持绿**。该用例锁主键，不承担第二键守护。

### 4.2 从 `topmostComparator` 删掉 `{ it.first }`

- 等 rank 用例（`:134-143`，A index 0 rank 2，B index 1 rank 2）：
  - 删键后 `cmp.compare(a, b) == 0`，`assertTrue(cmp.compare(a, b) < 0)` **红**。
  - 删键后 `cmp.compare(b, a) == 0`，`assertTrue(cmp.compare(b, a) > 0)` **红**。
- 不等 rank 用例（`:145-154`，A index 0 rank 1，B index 1 rank 2）：主键 rank 不等，删键后符号不变 → **保持绿**。

### 4.3 与既有黑盒用例的对照

- 旧黑盒 NEAREST 并列用例（`:80-93`）：删 NEAREST 第二键后，`minWith` 相等保留先遍历者 index 0 = id11，期望 11L 不变，**仍绿**——即 D-1-R1 原盲区；本单新增的等距比较器级用例（4.1 第一条）在同一删键路径上变红，盲区被补上。
- 旧黑盒 TOPMOST 并列用例（`:95-108`）：删 TOPMOST 第二键后 `maxWith` 保留先遍历者 index 0 = id21，期望 22L，**红**；该侧此前已锁住，本单比较器级用例（4.2 第一条）再叠一层与遍历序解耦的断言。

### 4.4 距离平方自算（python3 实跑，非看注释）

```
$ python3 -c "a=(100-100)**2+(90-100)**2; b=(110-100)**2+(100-100)**2; c=(105-100)**2+(100-100)**2; print(a,b,c)"
100 100 25
```

## 五、二阶三阶影响

- 直接效果：`choose` 两个分支由内联 `compareBy` 改为调用两个 internal 函数；比较器两级选择键与原文逐字一致（主键 `distSq` / `rank`，第二键 `it.first`），pick 行为等价。
- 连带影响：grep 回证生产调用方仅 `choose`，测试调用方 4 处；`pick` / `pickByName` / `distSq` / `choose` 签名与返回语义未动；`internal` 仅 core 模块内可见，app 侧与其他模块不感知，无跨模块 API 变更。
- 长期维护：比较器构造从 `choose` 内联上移为命名函数，后续增第三选择键或调整并列口径，比较器层是唯一落点；比较器可被独立单测，不再依赖黑盒遍历序。
- 二阶风险：若未来 core 拆分为多个编译模块，`internal` 跨模块不可见，测试与生产需留在同一模块；届时按模块边界重新评估可见性，本单不预判拆分。

## 六、反例与边界

- 空数据：`choose` 仅在 `within.isNotEmpty()` 时被调用（`GlobePickContract.kt:97`）；比较器本身不消费列表，空候选路径走 `GlobePickResult.EMPTY`，不受本单改动影响。
- 候选坐标 NaN / 无穷大：`pick` 入口已拦触点有限性（`:88`）；候选坐标有限性未拦截属既有观察项 O-2，比较器透传 `distSq`，本单不扩面（见第八节交接）。
- 三方并列：第二键索引升序对三方仍给出确定次序；本单比较器级用例只覆盖双方双向，三方次序未写断言（列入未验证项与待裁问题）。
- 浮点等距：用例坐标为整数、距离平方 100 / 25，Float 内精确表示，无阈值凑等距。
- 反例自查：若比较器第二键方向写反（降序），等距用例 `compare(a,b) > 0` 与 `compare(b,a) < 0`，双向断言同样红；方向与存在性两侧均被覆盖。

## 七、认知成本

- 新增两个命名函数与各一句注释，未新增抽象层、未引入新类型；接手人先读 `nearestComparator` / `topmostComparator` 即知两级选择键与并列口径。
- 概念增量：仅「比较器可独立测试」一层；`choose` 现在是调度点，比较规则在函数体，命名与职责一一对应，无需要上下文才能理解的隐式约定。

## 八、新发现问题（按机制状态词登记）

1. O-1 GlobePick 契约层无生产调用点（沿用验收报告 `docs/验收-GlobePick并列用例-2026-11-30.md:141`）：**已入队**（上层集成单顺调用链核对可达性，本单未动）。
2. O-2 候选坐标 NaN / 无穷大入口未拦截（沿用验收报告 `:142`）：**已入队**（另单评估入口有限性校验，旧实现既有，非本单回归）。
3. 比较器三方并列次序未写断言：**待裁**（双方双向已锁第二键存在性；是否补三方用例由验收 / 总控裁定）。

## 九、自检真实输出（本报告落盘前后实跑，可复跑）

### 9.1 生产件 `sed -n '140,165p'` 改前

```
$ cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '140,165p' core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt && grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        // minWith 收 Comparator；compareBy 两级选择键均为 Comparable（Float / Int），
        // 不再把 Pair 当选择键（Pair 非 Comparable，旧选择算子类型推断失败）。
        GlobePickMode.NEAREST -> within.minWith(
            compareBy({ distSq(touchX, touchY, it.second) }, { it.first })
        )

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(
            compareBy({ it.second.rank }, { it.first })
        )
    }

    private fun distSq(touchX: Float, touchY: Float, c: GlobePickCandidate): Float {
        val dx = c.x - touchX
        val dy = c.y - touchY
        return dx * dx + dy * dy
    }
}
7
```

### 9.2 生产件 `sed -n '136,166p'` 改后

```
$ sed -n '136,166p' core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
    /**
     * NEAREST 比较器（internal 可测）：主键距离平方升序，并列取索引靠前（索引升序）。
     * 提为独立函数：测试直接对比较器断言双向符号，与列表遍历序解耦；第二键被删即红。
     */
    internal fun nearestComparator(
        touchX: Float,
        touchY: Float,
    ): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ distSq(touchX, touchY, it.second) }, { it.first })

    /**
     * TOPMOST 比较器（internal 可测）：主键 rank 升序（由 maxWith 取大者），并列取索引升序；
     * 提为独立函数供比较器级用例直接断言，与遍历序解耦。
     */
    internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ it.second.rank }, { it.first })

    private fun choose(
        within: List<Pair<Int, GlobePickCandidate>>,
        mode: GlobePickMode,
        touchX: Float,
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        GlobePickMode.NEAREST -> within.minWith(nearestComparator(touchX, touchY))

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(topmostComparator())
    }

    private fun distSq(touchX: Float, touchY: Float, c: GlobePickCandidate): Float {
```

### 9.3 语法预检与纯度门禁

```
$ python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
KOTLIN-LINT: PASS（1 个文件）
rc=0

$ python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
KOTLIN-LINT: PASS（1 个文件）
rc=0

$ python3 data_scripts/check-core-purity.py
✓ core 纯净：37 个 .kt 无平台/androidx 与 ui 反向依赖
rc=0
```

### 9.4 报告门禁（落盘后实跑，rc 与输出原样贴入）

```
$ python3 data_scripts/check-report-fields.py docs/返工-GlobePick比较器可测化-2026-11-30.md
PASS docs/返工-GlobePick比较器可测化-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
rc=0

$ python3 data_scripts/check-report-receipt.py docs/返工-GlobePick比较器可测化-2026-11-30.md
PASS docs/返工-GlobePick比较器可测化-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
rc=0

$ python3 data_scripts/check-problem-finding.py docs/返工-GlobePick比较器可测化-2026-11-30.md
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
rc=0
```

## 十、未验证项（显式声明）

- 未本地编译：未跑 gradlew / gradle / javac / kotlinc / assemble；编译真值待云端 CI。
- 未跑单测：11 条用例是否全绿由云端单测给出，沙箱未执行；本报告不对「测试通过」背书。
- 未真机、未走视觉走查：core 纯函数层测试，无渲染产物。
- 三方并列次序未写断言；比较器在多模块拆分场景下的 internal 可见性未验证。
- 新比较器函数仅在 core 模块内被 `choose` 与测试引用；上层生产调用链可达性沿用 O-1 待核。

## 守则回执块

- 指纹：`docs/机制-子代理必读.md=393f2d9f249f`
- 逐字引用 1：「1. **改前/改后代码对照**（逐处：文件:行号 + before + after）。」（`docs/机制-子代理必读.md:19`）
- 逐字引用 2：「3. **数字必须自己算**：行数、计数、字节、sha 不许估；量不出来就写"未测"。」（`docs/机制-子代理必读.md:21`）
- 逐字引用 3：「4. **未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」（`docs/机制-子代理必读.md:22`）
- 适用条款：R57 一条缺陷一单（只修 D-1-R1，其余发现登记交接）；禁 git 写操作（未 add/commit/push/revert/checkout）；禁本地编译（编译真值交云端 CI）；文件域独占（仅碰生产件与测试件两个白名单文件）；证据链 grep 回证（每处改动贴真实命令输出）。
