# 验收 · 返工 GlobePick 比较器可测化（D-1-R1 销项复验）2026-11-30

锚点卡：docs/锚点/验收-返工GlobePick比较器可测化-2026-11-30.md

- 验收身份：独立验收 AI，只判不改；未改代码、未改报告、未 add/commit/push、未跑 gradle/kotlinc/javac。
- 被验 commit：`7f5c33c19bbea996d35b345ec7fdbc24c7ef00cd`（test(globe): 两个比较器提 internal 可测，销 D-1-R1 删键仍绿）
- 基线分支：`wip/q549-q553-20261129`；验收时 HEAD 实测 `1657fc44af78d086aed227889bf2e59d0dc4f7d2`。
- 机制必读指纹：`docs/机制-验收代理必读.md=aed62135458c`（sha256 前 12 位，实跑 `sha256sum` 截取）。
- 验收对象三件：
  - `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
  - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
  - `docs/返工-GlobePick比较器可测化-2026-11-30.md`

## 一、总结论

- **总判定：有条件通过（编译面待 CI）**。静态六问 6/6 PASS；D-1-R1 的静态销项成立——两个 internal 比较器落盘、`choose` 改调比较器、4 条比较器级用例直接对 `compare` 符号断言、既有 7 条零改动、`distSq`/`choose` 签名/`pick` 返回结构零改动。
- 按机制 §9 硬规：本单新增 internal 符号并涉及可见性，验收结论上限为「有条件通过（编译面待 CI）」，**禁止判 PASS**；编译与 11 条单测是否全绿以云端 clean 编译 + 单测为准，沙箱未编译、未跑测，本报告不替 CI 背书。
- 止损口径复核：删键推演结论为「比较器级等距用例会红」，**未出现「删键仍绿」**，不触发 FAIL 止损。

## 二、六问逐条判定（PASS/FAIL + 文件:行 证据）

### 问 1：两函数 internal 且签名对 —— PASS

- `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`：`internal fun nearestComparator(touchX: Float, touchY: Float): Comparator<Pair<Int, GlobePickCandidate>>`，函数体 `compareBy({ distSq(touchX, touchY, it.second) }, { it.first })`。
- `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`：`internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>>`，函数体 `compareBy({ it.second.rank }, { it.first })`。
- 可见性实读为 `internal`，未写成 `public`（无越权扩大 API）；返回类型显式标注 `Comparator<Pair<Int, GlobePickCandidate>>`，与任务书签名逐字一致。
- 反查命令真实输出（`grep -rn "nearestComparator\|topmostComparator" core/src --include=*.kt`）：定义两处、生产调用两处、测试调用四处，无 app 侧 / 跨模块引用。

### 问 2：`choose` 改调比较器且 `pick` 语义零变 —— PASS

- 被验提交 diff 逐 hunk 核对：
  - NEAREST 分支（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）：旧 `within.minWith(compareBy({ distSq(touchX, touchY, it.second) }, { it.first })` → 新 `within.minWith(nearestComparator(touchX, touchY))`。
  - TOPMOST 分支（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）：旧 `within.maxWith(compareBy({ it.second.rank }, { it.first })` → 新 `within.maxWith(topmostComparator())`。
- 比较器两级选择键与旧内联表达式逐字一致：NEAREST 主键 `distSq(...)`、第二键 `it.first`；TOPMOST 主键 `it.second.rank`、第二键 `it.first`。参数来源从内联 `compareBy` 变为命名函数，比较语义未变。
- `pick()` 主体（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）与 `pickByName()`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）在该提交 diff 中无 hunk，返回快照结构未触碰。

### 问 3：删键推演是否成立（核心）—— PASS

独立推演（不采信写码方自评；距离平方由 python3 实算）：

推演前提：`compareBy({ 主键 }, { it.first })` 两级选择键；删掉第二键后退化为单键 `compareBy({ 主键 })`，主键相等时 `compare(a,b)==0` 且 `compare(b,a)==0`，双向均非严格符号。

1. 从 `nearestComparator` 删掉 `{ it.first }`：
   - 等距用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`（A index 0 `(100f,90f)`、B index 1 `(110f,100f)`，触点 `(100f,100f)`；实算 distSq 100 vs 100）：
     - 删键后 `cmp.compare(a,b)==0`，断言 `assertTrue(cmp.compare(a,b) < 0)`（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`）→ `0 < 0` 为 false，**红**。
     - 删键后 `cmp.compare(b,a)==0`，断言 `assertTrue(cmp.compare(b,a) > 0)`（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`）→ `0 > 0` 为 false，**红**。
     - 双向两条断言同时红，第二键存在性被比较器级用例锁住。
   - 不等距用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`（A `(110f,100f)` distSq=100，B `(105f,100f)` distSq=25）：主键距离不等，删第二键不改变符号 → **保持绿**；该用例锁主键，不承担第二键守护。
2. 从 `topmostComparator` 删掉 `{ it.first }`：
   - 等 rank 用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`（A rank 2 index 0，B rank 2 index 1）：删键后双向比较为 0，`assertTrue(cmp.compare(a,b) < 0)`（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`）与 `assertTrue(cmp.compare(b,a) > 0)`（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`）**同时红**。
   - 不等 rank 用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`（A rank 1 index 0，B rank 2 index 1）：主键 rank 不等，删键后符号不变 → **保持绿**。
3. 与既有黑盒用例对照：旧黑盒 NEAREST 并列用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 删键后，`minWith` 相等保留先遍历者 index 0 = id11，期望 `11L` 不变，**仍绿**——即 D-1-R1 原盲区；本单新增的等距比较器级用例（上面第 1 条）在同一删键路径上变红，盲区被补上。旧黑盒 TOPMOST 并列用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 删键后 `maxWith` 保留先遍历者 index 0 = id21，期望 `22L`，本就红，该侧此前已锁住。
4. 推演结论：删 NEAREST / TOPMOST 第二键后，比较器级等距用例必红；不存在「删键仍绿」的路径。核心判据成立。

### 问 4：新增 4 条比较器级用例真在测比较器 —— PASS

- `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 取 `GlobePickContract.nearestComparator(100f, 100f)`；`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 取 `GlobePickContract.topmostComparator()`。
- 4 条断言全部打在 `cmp.compare(a, b)` / `cmp.compare(b, a)` 双向符号上（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`），入参为 `Pair<Int, GlobePickCandidate>`。
- 4 条用例体内无 `pick(` / `pickByName(` 调用，未绕回黑盒；测试件内 `pick(` / `pickByName(` 仅出现在既有 7 条（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`）。

### 问 5：既有 7 条用例期望值零改动（-0 行）—— PASS

- `git show 7f5c33c1 --numstat` 实测：测试件 `46 0`（46 增 0 删）；生产件 `19 8`。
- 既有 7 条 `@Test` 落点：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest`；期望值回读原文：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(1L, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(3L, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(3L, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(9L, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(GlobePickResult.EMPTY, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(11L, ...)`、`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` `assertEquals(22L, ...)`，均原样保留。
- 测试件 diff 无任何 `-` 业务行（numstat 删项为 0）。

### 问 6：`distSq` / `choose` 签名 / `pick` 返回值结构零改动 —— PASS

- `distSq`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）函数体 `dx*dx + dy*dy` 在 diff 中为上下文行，未改。
- `choose` 签名（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`：`within: List<Pair<Int, GlobePickCandidate>>, mode, touchX, touchY`，返回 `Pair<Int, GlobePickCandidate>`）为上下文行，未改；改动仅发生在函数体两个分支的比较器来源。
- `GlobePickResult` 数据类（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`）与 `EMPTY` 伴生对象无 hunk；生产件 8 行删除全部为 `choose` 体内联 `compareBy` 旧行与两行旧注释，已在 diff 逐行核对，未触及 `distSq` 与返回结构。

## 三、改坏 / 删键推演汇总（验收类必含段）

- 删 `nearestComparator` 第二键：等距用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 两条双向断言同红；不等距用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 保持绿。
- 删 `topmostComparator` 第二键：等 rank 用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 两条双向断言同红；不等 rank 用例 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt::GlobePickContractTest` 保持绿。
- 旧黑盒 NEAREST 并列用例删键后仍绿（原盲区），由本单等距比较器级用例补守护；推演未发现任何「删键仍绿」的比较器级断言缺口。

## 四、编译面风险清单（§9）

- 新增符号：`nearestComparator`、`topmostComparator`，均为 `object GlobePickContract` 内 `internal` 成员；生产调用方仅 `choose`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`、`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt::GlobePickContract`），测试调用方 4 处。
- 跨包 import：测试件 6 条 `org.junit.Assert.*` / `org.junit.Test`，为既有 import，本单未新增 import。
- 未把 internal 类型 `public` 暴露到模块外；返回类型 `Comparator<Pair<Int, GlobePickCandidate>>` 为模块内可见。
- 「如果这里错了 CI 会怎么红」推演：若 core 测试源集与生产源集不属同一编译模块，`internal` 成员在测试件处会报 unresolved reference；若 `compareBy` 泛型选择键类型推断失败，报 type mismatch / overloading resolution 错误。两类均只有编译器能判，列入未验证项。

## 五、新发现问题（每条带处置状态词）

1. 提交信息与反思 §3 称两函数为「顶层函数」，实际实现为 `object GlobePickContract` 的成员 internal 函数（非文件级顶层声明）；任务书问 1 未要求文件级顶层，同模块内可见性成立，功能不阻塞。状态：**待裁**（措辞 / 归属项，由总控裁定是否要求搬迁为文件级顶层）。
2. O-1 契约层无生产调用点（沿用 `docs/验收-返工GlobePick并列用例-2026-11-30.md:141`）：上层集成单顺调用链核对可达性，本单未动。状态：**已入队**。
3. O-2 候选坐标 NaN / 无穷大入口未拦截（沿用验收报告 `:142`）：旧实现既有，非本单回归；另单评估入口有限性校验。状态：**已入队**。
4. 比较器三方并列次序未写断言：双方双向已锁第二键存在性，三方次序是否补用例由验收 / 总控裁定。状态：**待裁**。

## 六、未验证项（显式声明）

- 未本地编译：未跑 gradlew / gradle / javac / kotlinc / assemble；编译真值待云端 CI。
- 未跑单测：11 条用例是否全绿由云端单测给出，沙箱未执行；本报告不对「测试通过」背书。
- `internal` 在 core 未来拆分多模块场景下的跨模块可见性未验证。
- 真机 / 视觉走查不适用：本单为 core 纯函数层，无渲染产物。
- 上层生产调用链可达性沿用 O-1，未在本单顺链验证。

## 七、自检真实输出（可复跑）

### 7.1 生产件 `sed -n '135,175p'`（首步命令原样）

```
$ cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '135,175p' core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt && grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt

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
        val dx = c.x - touchX
        val dy = c.y - touchY
        return dx * dx + dy * dy
    }
}
```

### 7.2 `@Test` 计数（首步命令第二段）

```
$ grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
11
```

### 7.3 被验提交 `git show 7f5c33c1 --stat`

```
$ git show 7f5c33c1 --stat
commit 7f5c33c19bbea996d35b345ec7fdbc24c7ef00cd
Author: Chaokai Huang <bqdlz676@users.noreply.github.com>
Date:   Mon Nov 30 19:59:32 2026 +0800

    test(globe): 两个比较器提 internal 可测，销 D-1-R1 删键仍绿

    - nearestComparator(touchX,touchY) / topmostComparator() 各提为 internal 顶层函数
    - choose 改调两函数，pick 语义/distSq/choose 签名零改动
    - 测试 7→11：等距双向 compare 符号相反且非 0、不等距主键优先、等 rank 双向、不等 rank 主键优先
    - 删 NEAREST 第二键 → 等距用例 <0/>0 两条断言同红

    Wip: 编译与单测真值待 CI

 .../io/legado/app/core/globe/GlobePickContract.kt  |  27 +-
 .../legado/app/core/globe/GlobePickContractTest.kt |  46 +++
 ...257\346\265\213\345\214\226-D1R1-2026-11-30.md" |  24 ++
 ...\217\257\346\265\213\345\214\226-2026-11-30.md" | 316 +++++++++++++++++++++
 ...\217\257\346\265\213\345\214\226-2026-11-30.md" |  45 +++
 5 files changed, 450 insertions(+), 8 deletions(-)
```

### 7.4 numstat 增删行（测试件 46/0，生产件 19/8）

```
$ git show 7f5c33c1 --numstat -- core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
19 8	core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
46 0	core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
```

### 7.5 距离平方独立实算

```
$ python3 -c "a=(100-100)**2+(90-100)**2; b=(110-100)**2+(100-100)**2; c=(105-100)**2+(100-100)**2; print('tie pair:',a,b,'| unequal:',a,c)"
tie pair: 100 100 | unequal: 100 25
```

### 7.6 证据工作台（`--rev 7f5c33c1` 快照）

```
$ python3 data_scripts/acceptance-evidence.py --rev 7f5c33c1 --paths core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
## 验收证据包（acceptance-evidence.py --rev 7f5c33c1）

### 1. 改动面
- `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`（状态 M，171 行）
- `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`（状态 M，155 行）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [跨包引用] `core/src/test/.../GlobePickContractTest.kt`：跨包 import 6 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNotNull；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test

### 4. 三值建议
- **结论：PASS**（脚本静态启发式；按机制 §9 人工收紧为「有条件通过（编译面待 CI）」）
```

### 7.7 报告门禁（落盘后实跑，输出原样贴入）

```
$ python3 data_scripts/check-report-fields.py docs/验收-返工GlobePick比较器可测化-2026-11-30.md
PASS docs/验收-返工GlobePick比较器可测化-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
rc=0

$ python3 data_scripts/check-report-receipt.py docs/验收-返工GlobePick比较器可测化-2026-11-30.md
PASS docs/验收-返工GlobePick比较器可测化-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
rc=0

$ python3 data_scripts/check-problem-finding.py docs/验收-返工GlobePick比较器可测化-2026-11-30.md
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
rc=0

$ python3 data_scripts/check-anchor-card.py docs/锚点/验收-返工GlobePick比较器可测化-2026-11-30.md
── docs/锚点/验收-返工GlobePick比较器可测化-2026-11-30.md  → 豁免
汇总: PASS=1 FAIL=0（共 1 份）
rc=0
```

## 守则回执块

- 指纹：`docs/机制-验收代理必读.md=aed62135458c`
- 逐字引用 1：「不采信写码方的自评：它说"已验证"不算证据；它给的计数要你自己重算。」（`docs/机制-验收代理必读.md:10`）
- 逐字引用 2：「数量类结论必须给"命令 + 真实输出"，不许只给结论数字。」（`docs/机制-验收代理必读.md:28`）
- 逐字引用 3：「凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」（`docs/机制-验收代理必读.md:89`）
- 适用条款：只判不改（未改代码 / 报告，未 commit/push/revert/checkout）；禁本地编译（编译与单测真值交云端 CI）；证据链 grep / sed 回证（每问贴文件:行 与真实命令输出）；验收独立性（未采信写码方自评，计数与距离平方全部自算）；新发现问题逐条带状态词；未验证项显式声明，不以「应该没问题」代替。
