# 锚点卡 · 返工-GlobePick并列用例-2026-11-30

- 关联报告：`docs/返工-GlobePick并列用例-2026-11-30.md`
- 缺陷编号：验收 D-1（并列次序无断言锁定，测试件）
- 基线分支：`wip/q549-q553-20261129`；收工 HEAD 实测 `eaba2f280f1df11b04532978aef586a0e01083a0`
- 验收来源：`docs/验收-GlobePick补验-2026-11-30.md:83-91`（维度 5 FAIL）、`:124-137`（D-1 原文）

## 改动文件（本单域）

1. `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - 既有 5 条 `@Test`：`:18` `:31` `:45` `:58` `:71`，零改动。
   - 新增 `:80-94` `nearest tie of equal distance picks earlier index`（NEAREST 等距并列取索引靠前）。
   - 新增 `:95-109` `topmost tie of equal rank picks later index`（TOPMOST 等 rank 并列取索引靠后）。
   - 计数：`grep -c "@Test"` 改前 5 → 改后 7；diff `30 insertions(+), 0 deletions(-)`。
2. 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`：零 diff；md5 `f133cbd890ebac1a298346ec5a3279db`。

## 并列构造锚点

- NEAREST：触点 `(100f,100f)`；A `(100f,90f)` distSq=100（index 0，id=11 胜）；B `(110f,100f)` distSq=100（index 1，id=12 入 alternatives）。
- TOPMOST：触点 `(100f,100f)`，rank 同为 Int 2；A `(100f,100f)`（index 0，id=21 入 alternatives）；B `(102f,100f)`（index 1，id=22 胜）。

## 生产件选择算子（未触碰，回源对照）

- `GlobePickContract.kt:145-147` NEAREST = `within.minWith(compareBy({ distSq(...) }, { it.first }))`
- `GlobePickContract.kt:150-152` TOPMOST = `within.maxWith(compareBy({ it.second.rank }, { it.first }))`
- `GlobePickContract.kt:155` `distSq`

## 机检结论

- `python3 data_scripts/kotlin-syntax-lint.py <测试件>` → PASS，rc=0。
- 编译 / 单测真值以云端 CI 为准；本单未本地编译、未跑单测。

## 状态

- D-1：已闭环（两条并列断言落盘，待 CI 单测复验）。
- O-1 契约层无调用点：已入队；O-2 候选坐标有限性未拦截：已入队。
