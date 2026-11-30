# 锚点卡 · 验收-返工GlobePick比较器可测化-2026-11-30

- 关联报告：`docs/验收-返工GlobePick比较器可测化-2026-11-30.md`
- 被验 commit：`7f5c33c19bbea996d35b345ec7fdbc24c7ef00cd`
- 缺陷编号：D-1-R1（NEAREST 第二键误删无守护；生产件比较器 / 测试件比较器级用例）
- 基线分支：`wip/q549-q553-20261129`；验收 HEAD 实测 `1657fc44af78d086aed227889bf2e59d0dc4f7d2`
- 验收来源：`docs/验收-返工GlobePick并列用例-2026-11-30.md:90-95`（D-1-R1 原文逐字）

## 验收文件（本单域）

1. 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
   - `:140-144` `internal fun nearestComparator(touchX: Float, touchY: Float): Comparator<Pair<Int, GlobePickCandidate>>` = `compareBy({ distSq(touchX, touchY, it.second) }, { it.first })`。
   - `:150-151` `internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>>` = `compareBy({ it.second.rank }, { it.first })`。
   - `:160` NEAREST：`within.minWith(nearestComparator(touchX, touchY))`。
   - `:163` TOPMOST：`within.maxWith(topmostComparator())`。
   - 未触碰：`pick` 语义、`distSq`（`:166-170`）、`choose` 签名（`:153-158`）、`GlobePickResult` 结构（`:49-66`）；`internal` 未改 `public`。
2. 测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - 既有 7 条 `@Test`：`:18` `:31` `:45` `:58` `:71` `:80` `:95`，零改动（numstat 46 增 0 删）。
   - 新增 `:112-121` `nearest comparator ties on distance and breaks by index both ways`（等距双向符号非 0）。
   - 新增 `:123-132` `nearest comparator prefers shorter distance over index order`（不等距主键优先）。
   - 新增 `:134-143` `topmost comparator ties on rank and breaks by index both ways`（等 rank 双向符号非 0）。
   - 新增 `:145-154` `topmost comparator prefers higher rank over index order`（不等 rank 主键优先）。
   - 计数：`grep -c "@Test"` = 11（改前 7）。

## 比较器构造锚点

- NEAREST 主键：`distSq(touchX, touchY, it.second)`（距离平方升序）；第二键：`it.first`（索引升序）。
- TOPMOST 主键：`it.second.rank`（rank 升序，`maxWith` 取大者）；第二键：`it.first`（索引升序）。
- 等距自算：触点 `(100f,100f)`；A `(100f,90f)` distSq=100，B `(110f,100f)` distSq=100，C `(105f,100f)` distSq=25（python3 实算）。

## 删键推演锚点

- 删 `nearestComparator` 第二键：等距用例 `:112-121` `compare(a,b)==0`、`compare(b,a)==0`，`<0` 与 `>0` 两条断言同时红；不等距用例 `:123-132` 保持绿。
- 删 `topmostComparator` 第二键：等 rank 用例 `:134-143` 双向比较为 0，两条断言同时红；不等 rank 用例 `:145-154` 保持绿。
- 旧黑盒 NEAREST 并列用例 `:80-93` 删键后仍绿（D-1-R1 原盲区），由本单等距比较器级用例补守护。

## 六问判定

1. 两函数 internal 且签名对：PASS（`:140-144`、`:150-151`）。
2. `choose` 改调比较器且 `pick` 语义零变：PASS（`:160`、`:163`；选择键逐字一致）。
3. 删键推演成立（核心）：PASS（等距 / 等 rank 比较器级用例必红，无「删键仍绿」路径）。
4. 4 条用例真在测比较器：PASS（直接取比较器并断言 `cmp.compare` 双向符号，无黑盒回绕）。
5. 既有 7 条零改动：PASS（numstat 46/0，期望值回读原样）。
6. `distSq` / `choose` 签名 / `pick` 返回结构零改动：PASS（diff 仅 `choose` 体比较器来源替换）。

## 状态

- D-1-R1：静态销项成立；总判定 **有条件通过（编译面待 CI）**——编译与 11 条单测真值以云端 CI 为准，沙箱未编译、未跑测。
- 待裁：两函数为 object 成员 internal（非文件级顶层），措辞 / 归属项。
- 已入队：O-1 契约层无生产调用点；O-2 候选坐标 NaN / 无穷大入口未拦截。
- 待裁：比较器三方并列次序未写断言。
