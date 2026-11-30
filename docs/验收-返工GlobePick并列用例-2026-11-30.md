锚点卡：docs/锚点/验收-返工GlobePick并列用例-2026-11-30.md

# 验收报告 · 返工 GlobePick 并列用例是否真销 D-1（只判不改）2026-11-30

- 被验 commit：`2052cd372ede2ca41e2b8e8574e66de3bf969476`（分支 `wip/q549-q553-20261129`，提交题「test(globe): GlobePick 补两条并列场景用例，销验收 D-1」）
- 总结论：**FAIL（部分销项）**。TOPMOST 并列次序被用例 2 真锁住；NEAREST 并列用例 1 在删掉比较器第二键后仍绿，D-1 判据 5.3 点名的 `:146` NEAREST 次序键「误删」路径未被行为用例捕获，硬残留 1 条。
- 判据覆盖：六问 5 项 PASS（Q1 / Q3 / Q4 / Q5 / Q6），Q2 部分 FAIL（TOPMOST 子项 PASS、NEAREST 误删子项 FAIL）。
- 新缺陷数：1（D-1-R1）；观察项 3（OBS-1 HEAD 记账漂移、OBS-2 锚点尾行号各偏 1、OBS-3 返工报告 index 删除/未跟踪副本 churn）。
- 验收身份：独立验收 AI，只读不改；未 add / commit / push / revert / checkout，未跑 gradle / gradlew / javac / kotlinc / assemble / 单测。

## ANCHOR-ACK（首段逐字回执）

1. 任务首行逐字：独立验收 GlobePick 并列用例是否真销 D-1（只判不改）。
2. 三条绝对路径：
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - `/home/user/Doubao/chats/38454122521460994/legado/docs/返工-GlobePick并列用例-2026-11-30.md`
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
3. 第一步命令：`cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '78,112p' core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt && md5sum core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

## 一、被验对象与判据回源

- 被验改动：测试件新增两条 `@Test`，`@Test` 计数 5 → 7；生产件冻结。
- 缺陷来源逐字（`docs/验收-GlobePick补验-2026-11-30.md:83-91`，维度 5 FAIL 硬缺陷 D-1）：
  - 判据原句：「测试是否有真正锁住并列次序的用例（只锁主键不算）；若无并列场景断言，判缺陷。」
  - 5.3 原句：「第二选择器 `it.first`（索引次序键，`:146`、`:151`）的并列胜负路径无任何断言；次序键被误删、方向写反或算子调换时，现有五个用例仍会全绿，测试锁不住该行为。」
- 返工报告：`docs/返工-GlobePick并列用例-2026-11-30.md`；锚点卡：`docs/锚点/返工-GlobePick并列用例-2026-11-30.md`。
- 生产件选择算子（回源对照，`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`）：
  - `:145-147` NEAREST：`within.minWith(compareBy({ distSq(touchX, touchY, it.second) }, { it.first }))`
  - `:150-152` TOPMOST：`within.maxWith(compareBy({ it.second.rank }, { it.first }))`
  - `:155-159` `distSq`：`dx*dx + dy*dy`。

## 二、六问逐条判定

### Q1 并列是否严格相等 —— PASS

- 用例 1（NEAREST，测试件 `:84-87`）：触点 `(100f,100f)`，半径 `20f`（radiusSq=400）。
  - A（index 0，id=11）`(100f,90f,1)`：dx=0、dy=-10，distSq=0²+10²=100。
  - B（index 1，id=12）`(110f,100f,1)`：dx=10、dy=0，distSq=10²+0²=100。
  - 自算（python3 实跑，非看注释）：`A distSq= 100 B distSq= 100 equal= True`；`A in= True B in= True`。整数字面量，100 在 Float 内精确表示，无阈值凑等距。
- 用例 2（TOPMOST，测试件 `:99-102`）：两候选 `rank` 同为 Int `2`（同一整数，严格相等）；坐标 `(100f,100f)` distSq=0、`(102f,100f)` distSq=4，均 ≤ radiusSq 400。
- 证据：测试件 `:85-86`、`:100-101`；生产件 `:155-159`。

### Q2 胜负是否真被锁（本单核心，删键推演独立完成）—— FAIL（部分：TOPMOST PASS / NEAREST 误删 FAIL）

- 推演前提（Kotlin stdlib 语义，独立核对）：`minWith` 仅当 `comparator.compare(e, min) < 0` 才替换，比较为 0 时保留先遍历者；`maxWith` 仅当 `> 0` 才替换，比较为 0 时保留先遍历者。生产件 `:94` `mapIndexed` 装索引，列表遍历序即索引序，先遍历者 = index 0。

- 用例 1 · NEAREST（index0=id11，index1=id12，distSq 均 100）：
  - 现状含第二键：主键相等 → 第二键 `it.first` 升序 → index 0 胜 = id11，断言 `:90` `assertEquals(11L, ...)` 绿。
  - **删掉第二键 `{ it.first }`**：比较器退化为 `compareBy({ distSq(...) })`，两候选比较返回 0 → `minWith` 保留先遍历者 index 0 = id11；断言期望 11L → **仍绿，不变红**。
  - 结论：用例 1 **检测不到 NEAREST 第二键被误删**。
  - 旁证边界：第二键方向写反（降序）→ `minWith` 取 index 1=id12 → 用例 1 红，方向锁得住；算子 `minWith`↔`maxWith` 调换：等键时两者都保留先遍历者 id11，用例 1 仍绿（NEAREST 算子方向由既有非并列用例测试件 `:19-29` 距离 0 vs 25 锁住）。

- 用例 2 · TOPMOST（index0=id21，index1=id22，rank 均 2）：
  - 现状含第二键：主键相等 → 第二键 `it.first` 升序，`maxWith` 取较大 index = index 1 = id22，断言 `:105` `assertEquals(22L, ...)` 绿。
  - **删掉第二键 `{ it.first }`**：比较器退化为 `compareBy({ it.second.rank })`，比较返回 0 → `maxWith` 保留先遍历者 index 0 = id21；断言期望 22L → **变红**。
  - 结论：用例 2 **真锁住 TOPMOST 第二键删除**。

- 对照 D-1 判据 5.3：误删场景同时点名 `:146`（NEAREST）与 `:151`（TOPMOST）。TOPMOST 侧已销项；NEAREST 侧 `:146` 第二键误删路径在行为层零捕获，**D-1 对 NEAREST 未真销项**。
- 结构性原因（独立判断，不替写码方辩护，也不苛责）：stdlib `minWith` 相等时默认保留先遍历者，而索引恒等于遍历序，「索引靠前」就是默认行为；在本 API 形状下，NEAREST 第二键对默认语义是显式确定性备忘，黑盒行为用例天然观察不到其存在与否。这是真实结构性盲区，不是测试写法疏漏，但按止损口径「删键后仍绿即判 FAIL」，该子项记 FAIL。
- 写码方自述局限（返工报告 `:146`）与本验收推演一致：它如实声明「用例 1 检测不到 NEAREST 索引第二键被删除」。自述成立，但如实声明不等于销项。

### Q3 断言是否同时核 chosen.id 与 alternatives —— PASS

- 用例 1（测试件 `:89-92`）：`assertTrue(result.hit)`；`assertEquals(11L, result.chosen!!.id)`；`assertEquals(1, result.alternatives.size)`；`assertEquals(12L, result.alternatives.first().id)`。chosen 与落选方身份都被断言，不是只断言非空。
- 用例 2（测试件 `:104-107`）：`assertTrue(result.hit)`；`assertEquals(22L, result.chosen!!.id)`；`assertEquals(1, result.alternatives.size)`；`assertEquals(21L, result.alternatives.first().id)`。双侧锁定成立。

### Q4 既有 5 条是否零改动 —— PASS（提交级逐 hunk）

- `git show 2052cd37 -- <测试件>` 唯一 hunk：`@@ -76,4 +76,34 @@`，hunk 体内全部为上下文行与 `+` 新增行，**0 个 `-` 删除行**；既有 5 条 `@Test`（测试件 `:18` `:31` `:45` `:58` `:71`）落在 hunk 之外。
- `git diff HEAD -- <测试件>` 空输出；`grep -c "@Test"` 实测 = 7。
- 工作区 `git status` 该件曾标 `MM`，但内容级 `git diff HEAD` 为空（stat 脏标记，非内容漂移）。

### Q5 生产件零改动 / md5 —— PASS

- `md5sum core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt` 实测：`f133cbd890ebac1a298346ec5a3279db`，与约定值逐字一致。
- `git diff HEAD -- <生产件>` 空输出；`git show --name-only 2052cd37` 不含生产件；生产件被 git 跟踪（`git ls-files` 命中）。

### Q6 返工报告锚点抽 6 条回源 —— PASS（6/6 命中，另记 2 处观察项）

1. 返工报告 `:19` → 验收报告 `:83-91` 维度 5 FAIL / D-1：实读命中「维度 5 · 测试覆盖（并列次序锁定） —— FAIL（硬缺陷 D-1）」。
2. 返工报告 `:31` → 测试件 `:21-22` nearest 候选 `(100f,100f)` / `(105f,100f)`：`sed -n '21,22p'` 逐字命中。
3. 返工报告 `:33` → 测试件 `:48-49` 同名候选 `(105f,100f)` / `(104f,100f)`：`sed -n '48,49p'` 逐字命中。
4. 返工报告 `:54` → 生产件 `:145-147` NEAREST `minWith(compareBy({ distSq(...) }, { it.first }))`：逐字命中。
5. 返工报告 `:54` → 生产件 `:150-152` TOPMOST `maxWith(compareBy({ it.second.rank }, { it.first }))`：逐字命中。
6. 返工报告 `:178-179` → 验收报告 `:141` O-1 契约层无调用点、`:142` O-2 候选坐标有限性未拦截：逐字命中。
7. 旁抽锚点卡 → 测试件既有 `@Test` 行号 `:18 :31 :45 :58 :71`：`grep -n '@Test'` 全部命中。

## 三、缺陷清单（编号 + 文件:行 + 原文 + 应改成什么）

### D-1-R1（硬缺陷，测试件 / 静态守护层）：NEAREST 第二键误删未被任何断言捕获

- 编号：D-1-R1（D-1 残留子项）。
- 文件:行：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:146`（被锁对象）；`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:80-93`（未锁住它的用例 1）。
- 现状原文（生产件 `:146`）：`compareBy({ distSq(touchX, touchY, it.second) }, { it.first })`。
- 缺陷：删掉第二选择器 `{ it.first }` 后，NEAREST 等距并列结果仍由 stdlib 默认「保留先遍历者」退回 index 0，用例 1 期望 id=11 不变，测试全绿；D-1 判据 5.3 点名的 `:146` 误删路径无守护。
- 应改成什么（三选一，可测可复验）：
  1. 静态结构锁（推荐，改动最小，不动生产行为）：在 `data_scripts/` 门禁或测试内加源级断言，正则校验 `:146` NEAREST 比较器仍含第二选择器 `{ it.first }`；删键即门禁红。复验方式：临时删键跑该门禁应判红，恢复后转绿（负向自测须先断言删前命中 ≥1 处，W5）。
  2. 行为级显式序（需生产件改动，另单评估）：给候选引入独立于列表遍历序的稳定序字段，用例断言该字段胜出；本单生产件冻结，不在本实施。
  3. 判据收窄并留痕：承认 NEAREST 删键与 stdlib 默认行为等价、无可观察差，将 D-1「误删」子情形从行为锁定降级为静态回源对照，仅 TOPMOST 保留行为断言；此口径变更须总控 / 验收复核后落台账，写码方不得自行降级。

### OBS-1（观察项，非硬缺陷）：返工报告 HEAD 记账漂移

- 文件:行：`docs/返工-GlobePick并列用例-2026-11-30.md:18`；`docs/锚点/返工-GlobePick并列用例-2026-11-30.md`（基线行）。
- 原文：「收工 HEAD 实测 `eaba2f280f1df11b04532978aef586a0e01083a0`」。
- 实况：真正触碰测试件的提交是 `2052cd372ede2ca41e2b8e8574e66de3bf969476`；`eaba2f28` 为其上游祖先提交（`fix(gate): lint 与 symbol-existence 扩到 core 源集`）。HEAD 记录与实际提交不符，属记账漂移，建议下棒回填为真实销项提交 sha。

### OBS-2（观察项，非硬缺陷）：新用例行号锚点尾行各偏 1

- 文件:行：返工报告 `:47-48`、锚点卡「改动文件」节，称新用例 `:80-94` / `:95-109`。
- 实况：用例 1 实测 `:80-93`（`:94` 空行），用例 2 实测 `:95-108`（`:109` 为类闭合 `}`）。首行锚点准，尾行各偏 1；建议回填实测区间。

### OBS-3（观察项，非硬缺陷）：返工报告 index 删除 / 未跟踪副本 churn

- 文件:行：`docs/返工-GlobePick并列用例-2026-11-30.md`。
- 实况：`git status` 该报告在 index 记为 `D`（暂存删除），工作区另存为未跟踪副本；`git show HEAD:<报告>` 与磁盘副本 `diff` 逐字节 IDENTICAL（均 202 行）。属他人在途的删除/重建操作，本验收全程只读未触碰；回源锚点以磁盘副本为准，内容与 HEAD 版一致，不影响 Q6 判定。

## 四、改坏推演（验收侧自查反例）

- 反例一（NEAREST 第二键被删）：`:146` 去掉 `{ it.first }`，等距时 `minWith` 比较为 0 保留先遍历者 index 0 = id11，用例 1 绿 → 现网守护缺失，即 D-1-R1。
- 反例二（TOPMOST 第二键被删）：`:151` 去掉 `{ it.first }`，等 rank 时 `maxWith` 保留先遍历者 index 0 = id21，用例 2 期望 id22 → 红。已被锁住。
- 反例三（次序方向写反）：NEAREST 第二键改降序 → 取 id12，用例 1 红；TOPMOST 第二键改降序 → 取 id21，用例 2 红。方向两侧均锁得住。
- 反例四（落选方漏进 alternatives）：任一条用例的 `alternatives.size == 1` 或 `alternatives.first().id` 断言会红；两条用例双侧锁定成立（Q3）。
- 反例五（既有 5 条被暗改）：提交 hunk 0 删除行，既有用例主键取值与验收报告 `:128-130` 记录一致（距离 0 vs 25、rank 1 vs 2、距离 25 vs 16）。
- 编译面风险清单：本单验收对象为既有测试文件新增两个 `@Test` 方法；无新增生产符号、无签名 / 可见性改动、无跨文件新调用；测试件 import 为 6 条既有 JUnit 断言（`org.junit.Assert.*`、`org.junit.Test`），未随本单增减。若编译面出错，预期红点为测试件内未解析引用或断言签名不符，由云端 CI 单测给出真值。

## 五、未验证项（显式声明）

- 未本地编译：未跑 gradlew / gradle / javac / kotlinc / assemble；编译真值待云端 CI。
- 未跑单测：七条用例是否全绿由云端单测给，沙箱未执行；本报告不对「测试通过」背书。
- 未真机、未走视觉走查：core 纯函数层测试，无渲染产物。
- NEAREST 第二键的存在性目前仅由生产件源码回源对照（Q5 md5 未变）旁证，无行为 / 静态断言守护（见 D-1-R1）。
- 证据包 `check-onboarding.py` 聚合扫描报 22 处他份存量报告指纹 / 引用问题，均不属本单面，未计入本单缺陷。

## 六、新发现问题（按机制状态词登记）

1. D-1-R1 NEAREST 第二键误删无守护：**待裁**（三选一补法见第三节；静态结构锁为推荐路径，落地后需新验收复验删键应红）。
2. OBS-1 返工报告 HEAD sha 记为上游祖先提交：**已入队**（下棒回填为 `2052cd372ede2ca41e2b8e8574e66de3bf969476`）。
3. OBS-2 新用例锚点尾行各偏 1：**已入队**（回填 `:80-93` / `:95-108`）。
4. OBS-3 返工报告 index 删除 / 未跟踪副本 churn：**已入队**（他人在途状态，内容与 HEAD 逐字节一致；由总控核对该报告最终落库形态）。
5. O-1 GlobePick 契约层无生产调用点（沿用验收报告 `:141`）：**已入队**（上层集成单顺调用链核对可达性，本单未动）。
6. O-2 候选坐标 NaN / 无穷大入口未拦截（沿用验收报告 `:142`）：**已入队**（另单评估入口有限性校验，旧实现既有，非本单回归）。

## 七、自检真实输出（本报告落盘前后实跑，可复跑）

### 7.1 第一步锚点命令（sed 78-112 + md5sum）

```
$ cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '78,112p' core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt && md5sum core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
    }

    @Test
    fun `nearest tie of equal distance picks earlier index`() {
        // 两候选到触点 (100f,100f) 距离平方严格相等：A(100f,90f)=100，B(110f,100f)=100；
        // NEAREST 主键相等时第二键索引升序，索引 0（前列）者胜出。
        val candidates = listOf(
            candidate(11, "洛邑", 100f, 90f, 1),
            candidate(12, "邯郸", 110f, 100f, 1),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f)
        assertTrue(result.hit)
        assertEquals(11L, result.chosen!!.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(12L, result.alternatives.first().id)
    }

    @Test
    fun `topmost tie of equal rank picks later index`() {
        // 两候选 rank 同为 Int 2，坐标均在半径内；TOPMOST 主键相等时第二键索引升序，
        // maxWith 下索引 1（后列）者胜出。
        val candidates = listOf(
            candidate(21, "邺城", 100f, 100f, 2),
            candidate(22, "许昌", 102f, 100f, 2),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f, GlobePickMode.TOPMOST)
        assertTrue(result.hit)
        assertEquals(22L, result.chosen!!.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(21L, result.alternatives.first().id)
    }
}
f133cbd890ebac1a298346ec5a3279db  core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
```

### 7.2 提交统计（git show --stat 2052cd37）

```
$ git show --stat 2052cd37
commit 2052cd372ede2ca41e2b8e8574e66de3bf969476
Author: Chaokai Huang <bqdlz676@users.noreply.github.com>
Date:   Mon Nov 30 19:26:40 2026 +0800

    test(globe): GlobePick 补两条并列场景用例，销验收 D-1

 .../legado/app/core/globe/GlobePickContractTest.kt |  30 +++
 .../返工-GlobePick并列用例-2026-11-30.md"          | 202 +++++++++++++++++++++
 .../锚点/返工-GlobePick并列用例-2026-11-30.md"     |  36 ++++
 3 files changed, 268 insertions(+)
```

### 7.3 距离平方自算

```
$ python3 -c "a=(100-100)**2+(90-100)**2; b=(110-100)**2+(100-100)**2; print(a,b,a==b)"
100 100 True
```

### 7.4 门禁脚本（对本报告实跑，rc 与输出原样贴入）

```
$ python3 data_scripts/check-report-fields.py docs/验收-返工GlobePick并列用例-2026-11-30.md
PASS docs/验收-返工GlobePick并列用例-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
rc=0

$ python3 data_scripts/check-report-receipt.py docs/验收-返工GlobePick并列用例-2026-11-30.md
PASS docs/验收-返工GlobePick并列用例-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
rc=0

$ python3 data_scripts/check-problem-finding.py docs/验收-返工GlobePick并列用例-2026-11-30.md
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
rc=0
```

- 旁证：`check-onboarding.py` 聚合扫描报 22 处问题，逐条核对均为他份存量报告，本报告文件名未出现在 FAIL 清单；本报告指纹 `aed62135458c` 与三条引用回源通过。

## 守则回执块

- 指纹：`docs/机制-验收代理必读.md=aed62135458c`
- 逐字引用 1：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」（`docs/机制-验收代理必读.md:10`）
- 逐字引用 2：「1. **规格原文 / 切片**：用户原文里的每条要求，逐条找落点；」（`docs/机制-验收代理必读.md:18`）
- 逐字引用 3：「- 数量类结论必须给"命令 + 真实输出"，不许只给结论数字。」（`docs/机制-验收代理必读.md:28`）
- 适用条款：独立验收不复用写码代理（§1）；规格 / 契约 / 判据逐字对照（§2）；自己取数自算 distSq / md5 / 计数（§3）；编译面不替 CI 背书，未跑单测列入未验证项（§9）；锚点两步回源（W6）；负向推演先确认删前命中（W5）。
