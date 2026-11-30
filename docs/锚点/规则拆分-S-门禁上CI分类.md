# 锚点卡 · 规则拆分-S-门禁上CI分类

> 用途：83 条门禁「能否进 CI」分类与接线方案前置锚点。只读审计：未改 workflow、未改 rule-gate.sh、未改任何脚本；未跑门禁脚本本体，未跑 gradlew/gradle/javac/kotlinc。
> 明细报告：`docs/规则拆分/S-门禁上CI分类-2026-11-30.md`（83 条逐条行号/输入/理由/覆盖现状）。
> 计数注记（2026-11-30 补）：文中「83 条」为审计时点快照；2026-11-30 起在册 84 条（新增 g84 报告守则回执块存在性，audit），快照计数不回改。

## 一、回源文件（文件:行）

- `data_scripts/gate-levels.json`：顶层 `gates` 数组 83 条，字段 id/name/level/script/scope/nature/reasoning。
- `data_scripts/rule-gate.sh`：83 条执行块；逐条行号见明细报告表格「rule-gate.sh 行」列。
- `.github/workflows/verify.yml:141-191` `static-gate`（read-only，always runs）；`:150` `fetch-depth: 0`；`:164` 已跑 g14（无文件参数 --strict）；`:168` 已跑 g55；`:145` timeout 10 分钟；`:867-869` `lane-summary` needs `static-gate`。
- `.github/workflows/package.yml:59/142/252` `fetch-depth: 0`；`:238/:348` `check-apk-budget.py`（APK 产物，不在 83 条内）。
- `.github/workflows/screenshot.yml:101` `frame-manifest.py`（帧产物 manifest；g52 帧层的落点候选）。
- `data_scripts/pre-push-check.sh`：本地链路，未被任何 workflow 调用。

## 二、分类汇总（83 条；blocking 28 / audit 55）

- C1 可进 verify 静态段：44 条（blocking 13 / audit 31）。输入全为 checkout 后入库文件：`app/src`、`screenshot/src`、`docs/`、`data_scripts/`、`.github/workflows/`、入库基线/清单 json、冻结哈希。
- C2 可进 verify 但需条件：18 条（blocking 9 / audit 9）。历史/ref 类：g23/g39/g40/g48/g51/g56/g59/g63/g64/g65/g66/g67/g74/g75；网络类：g35/g69/g71（rc=3 UNVERIFIED 容忍）。
- C3 只能构建/截图产物后：1 条（g52，帧层 PNG 来自 screenshot artifact；源码层哈希可静态）。
- C4 只能本地：20 条（blocking 6 / audit 14）。未提交工作区 g01/g14/g20/g21/g44；本机环境 g02/g10/g15/g33；沙箱轨迹 g27/g50/g57/g60/g70/g79；调度运行态 g11/g13/g29/g38/g43。

## 三、接线分组（建议顺序，详见明细 §三）

- A 机制自洽：g49 → g54 → g53 → g47 → g09。
- B docs/台账文本（audit，`||` 收集式）：g03/g04/g05/g06/g07/g08/g12/g16/g17/g24/g25/g26/g30/g31/g36/g37/g41/g42/g45/g46/g58/g62/g72/g73/g77/g78/g80/g81/g83。
- C 源码静态扫描：g34/g28/g32/g18/g19/g61 → g22/g68/g76/g82。
- D git 历史/diff 面：g55 → g23/g39/g40/g48/g51/g56/g59/g63/g64/g65/g66/g67/g74/g75。
- E 网络类：g35 → g69 → g71（容忍 UNVERIFIED）。
- F 产物后：g52 帧层挂 screenshot manifest 之后。

## 四、首跑预计变红（风险 ≥3，详见明细 §四）

1. g62 锚点行号：全量 docs 存量行号漂移，首跑批量红。
2. g37 验收字样：历史 docs 空口 claim 累积，首跑红一片。
3. g78 判据证据对齐：台账已验收行存量缺证据/锚点。
4. g76 成员级孤儿：存量 28 条死链在册未清。
5. g80 事故台账自洽：22 条编号处置归类未填。
6. g82 视觉分离：基线棘轮，基线缺失 rc=3 ENV；存量 110 处直引。
7. D 组 ref 风险：检出未保留 `origin/main` ref 时走 ENV；main 推送窗口为空须按空集口径，不判 PASS。
