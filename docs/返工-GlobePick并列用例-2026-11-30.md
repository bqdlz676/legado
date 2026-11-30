锚点卡：docs/锚点/返工-GlobePick并列用例-2026-11-30.md

# 返工报告 · GlobePickContractTest 并列场景补两条用例（验收 D-1）2026-11-30

## ANCHOR-ACK（首段逐字回执）

1. 任务首行逐字：按验收 D-1 给 GlobePickContractTest 补两条并列场景用例（只加测试，不动生产件）。
2. 三条绝对路径：
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
   - `/home/user/Doubao/chats/38454122521460994/legado/docs/验收-GlobePick补验-2026-11-30.md`
3. 第一步命令：`cd /home/user/Doubao/chats/38454122521460994/legado && sed -n '1,40p' core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt && grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`

## 一、任务与范围

- 总结论：**PASS（测试件补两条并列断言；生产件零 diff；kotlin-syntax-lint PASS）**；编译与单测真值只由云端 CI 给出，本单未跑任何 gradle / kotlinc / javac / assemble。
- 范围：只加两条 `@Test`；既有 5 条用例零改动；生产件 `GlobePickContract.kt` 零改动；未 add / commit / push / revert / checkout。
- 基线：分支 `wip/q549-q553-20261129`；收工 HEAD 实测 `eaba2f280f1df11b04532978aef586a0e01083a0`（`git rev-parse HEAD` 自取）。
- 缺陷来源：验收报告 `docs/验收-GlobePick补验-2026-11-30.md:83-91` 维度 5 判 FAIL，硬缺陷 D-1（并列次序无断言锁定）。

## 二、D-1 缺陷原文（逐字抄录验收报告，不概括）

> 维度 5 · 测试覆盖（并列次序锁定） —— FAIL（硬缺陷 D-1）
> 判据原句：测试是否有真正锁住并列次序的用例（只锁主键不算）；若无并列场景断言，判缺陷。

### D-1（硬缺陷，测试件）：并列次序无断言锁定

- 编号：D-1
- 文件:行：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`（全件 5 个用例均无并列场景）
- 现状原文（用例主键取值，逐字取自测试件）：
  - `:21-22` nearest：候选 1 `(100f,100f)`、候选 2 `(105f,100f)`，距离平方 0 vs 25；
  - `:34-35` topmost：rank 1 vs 2；
  - `:48-49` 同名：距离平方 25 vs 16。
- 判据：维度 5 要求并列次序被真正锁住；当前第二选择器 `it.first` 的胜负路径零断言，次序键误删 / 方向反转 / 算子调换均不会被测试捕获。
- 应改成什么（可测、可复验）：
  1. 新增 NEAREST 并列用例：触点 `(100f,100f)`，半径内两候选距离平方相等——候选 A `(100f,90f)`（index 0）、候选 B `(110f,100f)`（index 1），两者 `distSq` 均为 100；断言 `result.chosen!!.id` 等于 A（索引靠前）。
  2. 新增 TOPMOST 并列用例：半径内两候选 `rank` 相等、坐标均在半径内；断言 `result.chosen!!.id` 等于后列者（索引靠后）。
  3. 两条用例可各补一条 `alternatives` 断言，确认落选方进入展开清单。
- 返工责任面：测试件；生产件 `GlobePickContract.kt` 本单判定不改。

## 三、改动清单（文件:行 + before/after）

### 3.1 测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`

- before：5 个 `@Test`（`:18` `:31` `:45` `:58` `:71`），无距离平方相等、无 rank 相等的并列场景。
- after：7 个 `@Test`；新增两条：
  - `:80-94` `nearest tie of equal distance picks earlier index`（NEAREST 等距并列取索引靠前）。
  - `:95-109` `topmost tie of equal rank picks later index`（TOPMOST 等 rank 并列取索引靠后）。
- diff 统计（`git diff --stat` 本域）：`GlobePickContractTest.kt | 30 ++++++++++++++++++++++`，`1 file changed, 30 insertions(+), 0 deletions(-)`。0 删除即既有 5 条逐行未动。

### 3.2 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

- 零改动：改前 / 改后 md5 均为 `f133cbd890ebac1a298346ec5a3279db`；`git diff --name-only -- <生产件>` 输出为空。
- 选择算子未触碰：`GlobePickContract.kt:145-147` NEAREST `minWith(compareBy({ distSq(...) }, { it.first }))`；`:150-152` TOPMOST `maxWith(compareBy({ it.second.rank }, { it.first }))`；`:155` `distSq`。

## 四、两条用例构造（严格相等，不近似）

### 4.1 用例 1 · NEAREST 等距并列取索引靠前（`GlobePickContractTest.kt:80-94`）

- 触点 `(100f,100f)`，半径 `20f`（radiusSq=400）。
- 候选 A（index 0，id=11）：`(100f, 90f, rank=1)`，dx=0、dy=-10，distSq=0²+10²=100。
- 候选 B（index 1，id=12）：`(110f, 100f, rank=1)`，dx=10、dy=0，distSq=10²+0²=100。
- 两候选距离平方严格相等（整数字面量，Float 内 100 精确表示，无近似凑等距）；均在半径内。
- 断言：`result.hit=true`；`result.chosen!!.id == 11L`（索引 0 前列胜出）；`alternatives.size == 1`；`alternatives.first().id == 12L`（落选方进展开清单）。

### 4.2 用例 2 · TOPMOST 等 rank 并列取索引靠后（`GlobePickContractTest.kt:95-109`）

- 触点 `(100f,100f)`，半径 `20f`，模式 `GlobePickMode.TOPMOST`。
- 候选 A（index 0，id=21）：`(100f, 100f, rank=2)`，distSq=0。
- 候选 B（index 1，id=22）：`(102f, 100f, rank=2)`，distSq=4。
- 两候选 `rank` 同为 Int `2`（同一整数，严格相等）；坐标均在半径内。
- 断言：`result.hit=true`；`result.chosen!!.id == 22L`（索引 1 后列胜出）；`alternatives.size == 1`；`alternatives.first().id == 21L`（落选方进展开清单）。

## 五、自检真实输出（本单落盘前后实跑）

### 5.1 改前 `@Test` 计数

```
$ cd /home/user/Doubao/chats/38454122521460994/legado && grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
5
```

### 5.2 改后 `@Test` 计数

```
$ grep -c "@Test" core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
7
```

### 5.3 新用例原文（`sed -n '80,109p'`）

```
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
```

### 5.4 生产件零改动回证

```
$ md5sum core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
f133cbd890ebac1a298346ec5a3279db  core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
$ git diff --name-only -- core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
（空输出）
```

### 5.5 Kotlin 语法预检

```
$ python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt
KOTLIN-LINT: PASS（1 个文件）
lint rc=0
```

## 六、改坏推演（自查反例）

- 反例一（TOPMOST 第二键被删）：若 `GlobePickContract.kt:151` 第二选择器 `{ it.first }` 被删，rank 相等时 `maxWith` 比较器返回 0，保留先遍历者（索引 0）；用例 2 期望索引 1（id=22），实际会取索引 0（id=21），`assertEquals(22L, ...)` 判红。用例 2 直接锁住 TOPMOST 索引次序键。
- 反例二（次序键方向写反 / 算子调换）：若 TOPMOST 误用降序键或 `minWith`，等 rank 时取前列，用例 2 红；若 NEAREST 索引键写成降序，等距时取索引 1（id=12），用例 1 期望 id=11，判红。
- 反例三（落选方未进 alternatives）：若实现把落选候选漏在 `alternatives` 之外，`alternatives.size == 1` 或 `alternatives.first().id` 断言判红；两条用例都同时锁 chosen 与 alternatives，能区分"两个候选都被同一结果吞掉"的假过。
- 已知局限（如实声明）：NEAREST 等距时，`minWith` 在比较器相等时默认保留先遍历者，恰好等于"索引靠前"；因此用例 1 检测不到"NEAREST 索引第二键被删除"（删除后胜者仍是索引 0），它锁的是等距确定性次序、不抛不返 null、落选方进清单；NEAREST 第二键的存在性主要由代码回源与用例 2 的反向口径旁证。

## 七、二阶三阶影响

- 直接效果：测试件新增两条并列断言路径，把 D-1 指出的第二选择器胜负路径纳入测试。
- 连带影响：未改生产件、未改公开签名（`pick` / `pickByName` / `GlobePickCandidate` / `GlobePickResult` 结构不变）；无新公开入口、无新调用方；上层集成不受影响。
- 用户行为：纯函数层测试，无运行时行为变化，真机观感与性能不适用。
- 维护成本：新增两个测试名，沿用既有反引号短语风格与既有 `candidate()` 辅助构造器；未新增概念、未加抽象层，接手人读两条用例即可理解并列口径。

## 八、反例与边界

1. 空候选：两条用例均传两候选；空列表空快照路径由既有 `GlobePickContractTest.kt:72-78` 哨兵用例覆盖，本单不重复构造。
2. 半径外降级：两候选 distSq 为 100 / 4 / 0，均 ≤ radiusSq 400，确定落在半径内；半径外最近邻兜底由既有 `:59-69` 用例覆盖。
3. NaN / 无穷坐标：验收报告 O-2 已登记（候选坐标有限性入口未拦截，旧实现既有）；本单不构造、不修，属另单评估范围。
4. 浮点相等稳健性：坐标全部取整数字面量，dx / dy 为精确整数，平方 100、4 在 Float 内可精确表示；未使用近似阈值凑等距，并列条件为严格相等。
5. 去重前置核查：`pick()` `:94-95` 仅按 `mapIndexed` 装索引、按半径过滤，未在选择前去重；两条并列候选可被 `within` 同时保留，并列场景可构造（未触发止损）。

## 九、认知成本

- 本单未引入新术语：沿用既有 NEAREST / TOPMOST、rank、distSq、alternatives 口径。
- 两条用例与既有五条同文件、同辅助函数、同断言体例；无跨文件跳转要求。
- 唯一需要接手人注意的点见 §六 已知局限：NEAREST 等距并列与"保留先遍历者"默认重合，用例 1 不承担删除检测职责。

## 十、未验证项（显式声明）

- 未本地编译：未跑 gradlew / gradle / javac / kotlinc / assemble；编译真值待云端 CI。
- 未跑单测：`GlobePickContractTest.kt` 未在沙箱执行；七条用例是否全绿由云端单测给。
- 未真机、未走视觉走查：本单为 core 纯函数层测试，无渲染产物。
- 本单未改动 `data_scripts/`、`.github/` 与任何生产件；工作区内其他代理的未提交改动未触碰。

## 十一、交接（发现但未改的跨模块问题）

- O-1 GlobePick 契约层无生产调用点：沿用验收报告 `docs/验收-GlobePick补验-2026-11-30.md:141` 登记，本单不判生产件缺陷，建议上层集成单顺调用链核对可达性。
- O-2 候选坐标 NaN / 无穷大入口未拦截：沿用验收报告 `:142` 登记，旧实现既有，非本单回归，建议另单评估入口有限性校验。

## 守则回执块

- 指纹（当前磁盘实算，sha256 前 12 位）：`docs/机制-子代理必读.md=393f2d9f249f`
- 逐字引用 1：「R48 一次性：你不接追加任务；改完即交报告，不再等新指示。」（`docs/机制-子代理必读.md:12`）
- 逐字引用 2：「禁本地编译：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（`docs/机制-子代理必读.md:14`）
- 逐字引用 3：「文件域独占：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）不许删、不许改、不许提交。」（`docs/机制-子代理必读.md:15`）
- 适用条款：
  - 一条缺陷一单：只修 D-1，O-1 / O-2 记入交接未动手（`docs/机制-子代理必读.md:10` R57）。
  - 一次性：改完即交报告，不接追加任务（`:12` R48）。
  - 禁本地编译：编译 / 单测真值留待云端 CI（`:14`）。
  - 文件域独占：只碰测试件与本单两份文档，他人未提交改动未删未改未提交（`:15`）。
- 闸末行真实输出（本报告落盘后实跑）：
  - `python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt` → rc=0：`KOTLIN-LINT: PASS（1 个文件）`
  - `python3 data_scripts/check-report-fields.py docs/返工-GlobePick并列用例-2026-11-30.md` → rc=0：`PASS docs/返工-GlobePick并列用例-2026-11-30.md` / `REPORT-FIELDS: PASS（1 份，0 份不合格）`
  - `python3 data_scripts/check-report-receipt.py docs/返工-GlobePick并列用例-2026-11-30.md` → rc=0：`PASS docs/返工-GlobePick并列用例-2026-11-30.md` / `REPORT-RECEIPT: PASS（1 份报告均含守则回执块）`
  - `python3 data_scripts/check-report-fields.py --pending-status --paths docs/返工-GlobePick并列用例-2026-11-30.md` → rc=0：`REPORT-STATUS: PASS（本轮报告的问题条目均带状态词）`

## 新发现问题（按机制状态词登记）

1. D-1 并列次序无测试锁定：**已闭环**（NEAREST / TOPMOST 两条并列断言落盘，待云端 CI 单测复验全绿）。
2. O-1 GlobePick 契约层无生产调用点：**已入队**（上层集成单核对可达性，本单未动）。
3. O-2 候选坐标 NaN / 无穷大入口未拦截：**已入队**（另单评估入口有限性校验；旧实现既有，非本单回归）。
