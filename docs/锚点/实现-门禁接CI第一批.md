# 锚点卡 · 门禁接 CI 第一批（A/B 组只报告不阻断）

> 实现报告 `docs/实现-门禁接CI第一批-2026-11-30.md`；卡内行号可回源 `.github/workflows/verify.yml` 与 `data_scripts/rule-gate.sh`。

## 一、事实锚点

- 新增 job：`verify.yml:990` `gate-report-ab`，`name: Gate report (A/B groups, report-only)`；`:992` `continue-on-error: true`；`:993` `runs-on: ubuntu-latest`；`:994` `timeout-minutes: 10`。
- 步骤三枚：`:997` Checkout（`fetch-depth: 0`）；`:1001` Run A/B gate report (collect-only, non-blocking)；`:1217` Upload gate report artifact（artifact 名 `gate-report-ab`，路径 `gate-report-ab.txt`）。
- 接线 29 条：A 组 8 条 g03/g04/g05/g06/g07/g08/g12/g30；B 组 21 条 g16/g17/g24/g25/g26/g31/g36/g37/g41/g42/g45/g46/g58/g62/g72/g73/g77/g78/g80/g81/g83。
- 调用方式逐条抄自 `rule-gate.sh` 执行块：脚本闸命令见实现报告 §四；内联闸 g03/g04/g05/g06/g08/g12 逻辑逐字搬运自对应行号块。
- 四态口径：0=PASS / 1=FAIL / 2=EMPTY(rc=2) / 3=ENV(rc=3)；末行 `合计: PASS x / FAIL y / EMPTY z / ENV w`；完整输出入 `$GITHUB_STEP_SUMMARY` 并上传 artifact。
- 隔离事实：新 job 无 `needs`；现有 9 个 job（classify-paths/static-gate/discover/test-shard/rhino-eval-tests/slow-bench-tests/test-aggregate/lane-summary/test-baseline）无一引用新 job。

## 二、可测判据

1. YAML 语法：`python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/verify.yml'))"` 通过；job 列表末位为 `gate-report-ab`，前 9 个不变。
2. 纯新增：`git diff --numstat .github/workflows/verify.yml` 为 `243 0`（+243 / -0），无删除行。
3. 嵌入脚本 `bash -n` 通过；本地冒烟 29 条全跑完，合计 PASS 26 / FAIL 3 / EMPTY 0 / ENV 0（FAIL：g24/g42/g62）。
4. 未接组不出现：job 内无 C 组源码扫描、无 D 组 `origin/main`/`git log`/`git diff`、无 E 组 API 请求、无 F 组产物依赖。

## 三、边界 / 不覆盖什么

- 本批只报告不阻断：红项不置 job 失败结论；存量修完后再评估切阻断，本单不改任何 level。
- 依赖历史/ref 的 D 组、网络 E 组、产物后 F 组、本地运行态 C4 均未接；分类报告 A 小节 g49/g54/g53/g47/g09 留待后续批次。
- 回滚：删除 `verify.yml:981-1222` 整个 job 块即恢复原流水线；无脚本/基线/level 连带改动。
