# 锚点卡 · 验收-返工GlobePick并列用例-2026-11-30

- 关联报告：`docs/验收-返工GlobePick并列用例-2026-11-30.md`
- 缺陷编号：验收 D-1 返工复验（并列次序无断言锁定，测试件）
- 基线分支：`wip/q549-q553-20261129`；被验 commit `2052cd372ede2ca41e2b8e8574e66de3bf969476`
- 验收来源：`docs/验收-GlobePick补验-2026-11-30.md:83-91`（维度 5 FAIL / D-1）、`:124-137`（D-1 原文）；返工件 `docs/返工-GlobePick并列用例-2026-11-30.md`

## 被验文件（本单域）

1. `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
   - 既有 5 条 `@Test`：`:18` `:31` `:45` `:58` `:71`，提交 hunk 0 删除行，零改动。
   - 新增 `:80-93` `nearest tie of equal distance picks earlier index`（NEAREST 等距并列，index 0 id=11 胜，id=12 入 alternatives）。
   - 新增 `:95-108` `topmost tie of equal rank picks later index`（TOPMOST 等 rank 并列，index 1 id=22 胜，id=21 入 alternatives）。
   - 计数：`grep -c "@Test"` = 7；提交 diff `30 insertions(+), 0 deletions(-)`。
2. 生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`：零 diff；md5 `f133cbd890ebac1a298346ec5a3279db`。

## 六问判定锚点

- Q1 并列严格相等：PASS。A `(100f,90f)` distSq=100；B `(110f,100f)` distSq=100；自算 equal=True，均 ≤ radiusSq 400；用例 2 rank 同为 Int 2。落点测试件 `:85-86`、`:100-101`；生产件 `:155-159`。
- Q2 删键推演：**FAIL（部分）**。
  - TOPMOST 用例 2：删 `:151` 第二键 → `maxWith` 保留先遍历者 id=21 ≠ 期望 22 → 红，已锁住。
  - NEAREST 用例 1：删 `:146` 第二键 → `minWith` 相等保留先遍历者 id=11 = 期望 11 → **仍绿，未锁住**（D-1-R1）。
- Q3 chosen + alternatives 双断言：PASS。测试件 `:90-92`、`:105-107`。
- Q4 既有 5 条零改动：PASS。`git show 2052cd37` 唯一 hunk `@@ -76,4 +76,34 @@`，0 删除行。
- Q5 生产件 md5：PASS。`f133cbd890ebac1a298346ec5a3279db`，与约定值一致。
- Q6 报告锚点回源：PASS。抽 6 条命中验收报告 `:83-91`、`:141`、`:142` 与测试件 `:21-22`、`:48-49`、生产件 `:145-147`、`:150-152`。

## 残留与观察项

- D-1-R1（待裁）：NEAREST `:146` 第二键误删无行为 / 静态守护；补法三选一（静态结构锁 / 显式序字段 / 判据收窄留痕），见验收报告第三节。
- OBS-1（已入队）：返工报告 `:18` HEAD 记为上游祖先 `eaba2f28...`，应为 `2052cd37...`。
- OBS-2（已入队）：新用例锚点尾行各偏 1，实测 `:80-93` / `:95-108`。

## 机检与未验证

- 门禁：`check-report-fields.py` / `check-report-receipt.py` / `check-problem-finding.py` 对本报告实跑（输出回填验收报告 §7.4）。
- 编译 / 单测真值以云端 CI 为准；本验收未本地编译、未跑单测、未真机。

## 状态

- D-1：**未完全闭环**（TOPMOST 已闭环；NEAREST 误删子项 D-1-R1 待裁返工，新验收复验）。
- O-1 契约层无调用点：已入队；O-2 候选坐标有限性未拦截：已入队。
