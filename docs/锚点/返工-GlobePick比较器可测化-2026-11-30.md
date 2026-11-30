# 锚点卡 · 返工-GlobePick比较器可测化-2026-11-30

- 关联报告：`docs/返工-GlobePick比较器可测化-2026-11-30.md`
- 缺陷编号：验收 D-1-R1（NEAREST 第二键误删无守护，生产件比较器 / 测试件比较器级用例）
- 基线分支：`wip/q549-q553-20261129`；开工 HEAD 实测 `9696ee7a3385699bc77b181433668db028164224`
- 验收来源：`docs/验收-返工GlobePick并列用例-2026-11-30.md:90-95`（D-1-R1 原文）

## 改动文件（本单域）

1. 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
   - `:140-146` 新增 `internal fun nearestComparator(touchX: Float, touchY: Float): Comparator<Pair<Int, GlobePickCandidate>>` = `compareBy({ distSq(touchX, touchY, it.second) }, { it.first })`。
   - `:150-152` 新增 `internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>>` = `compareBy({ it.second.rank }, { it.first })`。
   - `:160` NEAREST 分支：`within.minWith(nearestComparator(touchX, touchY))`。
   - `:163` TOPMOST 分支：`within.maxWith(topmostComparator())`。
   - 未触碰：`pick` 语义、`distSq`（`:166-170`）、`choose` 签名；`internal` 未改 `public`。
2. 测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - 既有 7 条 `@Test`：`:18` `:31` `:45` `:58` `:71` `:80` `:95`，零改动。
   - 新增 `:112-121` `nearest comparator ties on distance and breaks by index both ways`（等距双向符号非 0）。
   - 新增 `:123-132` `nearest comparator prefers shorter distance over index order`（不等距主键优先）。
   - 新增 `:134-143` `topmost comparator ties on rank and breaks by index both ways`（等 rank 双向符号非 0）。
   - 新增 `:145-154` `topmost comparator prefers higher rank over index order`（不等 rank 主键优先）。
   - 计数：`grep -c "@Test"` 改前 7 → 改后 11。

## 比较器构造锚点

- NEAREST 主键：`distSq(touchX, touchY, it.second)`（距离平方升序）；第二键：`it.first`（索引升序）。
- TOPMOST 主键：`it.second.rank`（rank 升序，`maxWith` 取大者）；第二键：`it.first`（索引升序）。
- 等距自算：触点 `(100f,100f)`；A `(100f,90f)` distSq=100，B `(110f,100f)` distSq=100，C `(105f,100f)` distSq=25。

## 删键推演锚点

- 删 `nearestComparator` 第二键：等距用例 `compare(a,b)==0`、`compare(b,a)==0`，`<0` 与 `>0` 两条断言同时红；不等距用例保持绿。
- 删 `topmostComparator` 第二键：等 rank 用例双向比较为 0，两条断言同时红；不等 rank 用例保持绿。
- 旧黑盒 NEAREST 并列用例删键后仍绿（D-1-R1 原盲区），由本单等距比较器级用例补守护。

## 机检结论

- `python3 data_scripts/kotlin-syntax-lint.py` 生产件 / 测试件均 PASS，rc=0。
- `python3 data_scripts/check-core-purity.py` PASS，rc=0。
- 编译 / 单测真值以云端 CI 为准；本单未本地编译、未跑单测。

## 状态

- D-1-R1：已闭环（两个 internal 比较器与 4 条比较器级用例落盘，待 CI 单测复验）。
- O-1 契约层无生产调用点：已入队；O-2 候选坐标有限性未拦截：已入队；比较器三方并列次序断言：待裁。
