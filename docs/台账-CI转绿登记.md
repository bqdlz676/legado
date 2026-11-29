# 台账 · CI 转绿登记（2026-11-24，commit a978f15 / run 45404217394）

> 纯文档轮：未改任何 `.kt`/`.xml`/`.py`，未 git 写、未编译。

## 一、改动文档（5 份）

| # | 文件 | 改动 |
|---|---|---|
| 1 | `docs/复盘-CI连红到全绿-根因清单.md` | 新建（44 行）：九连红时间线 → 三段收敛 → 8 例根因表（2 例测试自身写错 / 6 例生产逻辑缺约束）→ 编译通过≠逻辑通过教训 |
| 2 | `docs/口径冻结-2026-11-24-15点后.md` | 追加 F-62~F-66（修红三同时判据 / HOLD 豁免 / 士气回合节流 / 短 base64 签名探针 / 扫描型测试失效模式），各含为什么·适用条件 |
| 3 | `docs/问题清单.md` | A 区新增 A14「CI 编译红 9 连红→全绿」✅ 关闭；D29 判据 7 改已闭环（`maxSdkVersion=28`），判据 9 仍 D27 阻塞 |
| 4 | `docs/落文-模块契约索引.md` | v2.21 → v2.22，新增 v2.22 变更段；F 区间同步至 F-66 |
| 5 | `data_scripts/rule-gate.sh` | 唯一脚本改动：④ 版本判据串 `v2.21`→`v2.22`（grep 模式 + ok/bad 标签同行同步） |

## 二、闸门原文（末尾行）

- `bash data_scripts/rule-gate.sh`（exit 0）：
  - `④索引版本                            ok    v2.22`
  - `GATE: PASS（可继续下一步）`
  - 备注：`①工作区自盘  有未提交改动`（本轮之前已存在的 Manifest 改动与未跟踪扫描日志，非本轮新增）。
- `bash data_scripts/spec-check.sh`（exit 0）：
  - `✓ ③ 缺陷号覆盖已立项规格` / `✓ ④ 每个[已立项]缺陷号都在问题清单找到` / `✓ ⑤ 每个[已验收]都有验收证据`
  - `SPEC-CHECK: 结构完整（切片连续、无硬缺口）`
- `bash data_scripts/resume-state.sh`（exit 0；上下文快照脚本，无 PASS/FAIL 判据行）：
  - `HEAD: a978f15 …`；`远端: ## main...origin/main`
  - `45404217394 a978f15 completed success` / `45398476801 82e1afc completed failure` / `45397719262 2ff867d completed failure`

## 三、结论

三道闸门均无 FAIL；唯一告警为工作区既有未提交改动（非本轮文档改动引入）。

## 四、2026-11-29 HEAD `1deb881` CI 真值（第 18 棒实查）

- 提交链真值：`ececef6` Verify run `46223326014` **failure**（编译红，已由后续修复）；`7f12097` run `46224351012`、`b0efad8` run `46224422828` 均 **cancelled**（同 ref 连推排队互相顶替，不作绿证据）；`1deb881` Verify run `46225237990` **success**（event=workflow_dispatch，branch=`wip/q549-q553-20261129`）。
- 三同时实查（`python3 data_scripts/check-ci-green.py --run 46225237990`）：车道 Verify=success、编译错 0、测试失败行 0、BUILD SUCCESSFUL 在位；聚合 3979 条 failures=0 errors=0 skipped=0。
- 另两条车道现状：`screenshot.yml` 只在 main 的 push/PR 触发且 job 带 `if: refs/heads/main`；`package.yml` 由 Verify `workflow_run` 链式触发。本分支为隔离开发分支（用户口径「主分支不动」），两条车道未触发，属结构性事实，非 Verify 红。
- 门禁 69 结论：Verify 车道绿，但三同时要求三条车道齐；在 wip 分支上 69 保持 audit 红，解除条件＝本批合入 main 后由 main 触发 Screenshot/Package 并留 run id。

### 四·续（44118d1 复验）
- `44118d1`（fix(test) 三处语料断言，仅三个测试文件）Verify run `46239328331` **success**：四片 1/4~4/4 全 success、Aggregate & assert test totals success、Slow bench success、Rhino eval success、Static gate success；编译错 0、测试失败行 0、BUILD SUCCESSFUL 在位。Screenshot/Package 仍未触发（wip 分支结构，同 G-14）。
