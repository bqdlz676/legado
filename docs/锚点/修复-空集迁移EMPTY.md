# 锚点卡 · 空集迁移 EMPTY(rc=2)（2026-11-30）

> 用途：合法空集出口由 rc=0 PASS 迁 rc=2 EMPTY 的定位锚点。主报告：`docs/修复-空集迁移EMPTY-2026-11-30.md`。判据：通道正常、跑完空集 → 2；业务正常空结果 → 保留 0；验不了 → 3（本单不追溯）。

## M 组：已迁 rc=2（9 处）

- `check-dependency-symbols.py:125` 本轮无 .kt 改动（已知点 1）
- `check-dispatch-ledger.py:119` 台账/队列双侧无 Q 号行（已知点 2，新补独立出口）
- `check-commit-provenance.py:123` 窗口内无 commit
- `check-commit-split.py:197` 窗口内无历史 commit
- `check-commit-trailer.py:89` 窗口内无提交（WARN-only 判据未动）
- `check-onboarding.py:575` 本轮无报告改动且样板已接通
- `check-push-track.py:77` range 内无待推提交（工具脚本，未接线门禁）
- `check-symbol-existence.py:885` --changed 改动面无 .kt（文案早标 EMPTY，码值旧留 0）
- `check-visual-separation.py:176` --changed 无 .kt 改动

## K 组：保留 PASS/WARN rc=0（9 处）

- `check-accept-claim.py:41` 全仓无"验收通过"文件，规则要求即无
- `check-agent-timeout.py:47` RUNNING 0 条，无超时对象
- `check-queue-liveness.py:104` 队列在、RUNNING 0 无死单
- `check-file-domain-conflict.py:288` active 非空、kept 空=验过零冲突
- `check-orphan-members.py:142` items 非空、dead 空=验过零孤儿
- `check-anchor-integrity.py:33` 无锚点 WARN 放行，下游时间窗兜底
- `check-visual-baseline.py:147` 工序未启动空登记项，WARN 降级
- `check-queue-running.py:67` / `check-dispatch-queue.py:152` 队列有行、判据跑完零违规

## 挂账（未迁，需 rule-gate 联动分流）

- G1 `check-unpushed-reports.py:119` g48；G2 `check-member-consumers.py:986` g65；G3 `check-member-override.py:829` g66；G4 `check-test-assert-truth.py:628` g64
- G5 `check-dispatch-ledger.py` g11 待补 rc=2 放行分支（真仓空集不可达）

## 验收判据

- 空集夹具断言 rc=2；真违规仍 rc=1；K 组业务空结果 rc=0；`py_compile` 全过、`--selftest` 全绿；N=18=M(9)+K(9)。
- 未改判据阈值 / gate-levels.json / rule-gate.sh / workflow / 既有 md；未跑本地编译；未 git 写操作。

## 回执指纹

- docs/机制-子代理必读.md=393f2d9f249f；docs/规范-门禁退出码四态.md=66d8235bd1dd
