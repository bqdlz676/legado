锚点卡：docs/锚点/rule-gate双FAIL前缀.md

# 修复-rule-gate 双 FAIL 前缀（N-06 / Q-875）

## 守则回执

- 指纹：docs/机制-总控必读.md=8b699785475d；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:16）
- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:17）
- 逐字引用 3：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:18）
- 适用条款：R57 一条缺陷一单（只修 rule-gate.sh 的 bad() 前缀拼接一处，域外问题记交接节不动手）；禁 git 写操作（本单未做 add/commit/push/revert/checkout）；禁本地编译（未跑 gradle/gradlew/javac/kotlinc，仅跑 bash/python3 门禁与自检脚本）；文件域独占（只动 data_scripts/rule-gate.sh 与本报告、本锚点卡；工作区他人未提交改动未删未改）；§1 证据链（改前改后全量档实录比对、grep 回证，未验证项显式声明）。
- 监察复核：无监察位（2026-12-01 用户令撤除）

## 一、总结论

- 总结论：PASS（本单范围）。`data_scripts/rule-gate.sh` 的 `bad()` 在拼错误行时，对消息体本身已带 `FAIL:` / `FAIL：` / `FAIL ` 前缀的子闸输出再拼一次外层前缀，产出 `FAIL  FAIL: ...` 双前缀；已在前缀拼接这一处做幂等剥离，判定条件、级别、退出码语义一字未动。
- 改前全量档实跑双前缀行 8 条（含半角冒号、全角冒号、空格三种内层前缀形态）；改后全量档双前缀残留 0 条。
- 改前改后两次全量档逐门禁 verdict 比对：FAIL 集合 27 → 26，唯一差集 `77文件域互斥` FAIL→PASS，系共享沙箱内兄弟代理在两次跑批之间改写台账所致（环境漂移），非本单改动引起；本单 diff 仅落在 `bad()` 表现层，不参与任何闸的退出码判定。
- 仓库 HEAD：c1eb4a91853b16160dba2026d48eba9ffeba285b（基线未提交，本单未做 git 写操作）。本单不自评验收通过：门禁 verdict 实录只证明表现层改动未翻转现行判定；是否验收通过归独立验收代理判定。

## 二、现象复现（改前原始输出）

### 2.1 函数原状（data_scripts/rule-gate.sh:16-23）

改前 `bad()` 末行为 `say "$1" "FAIL  $2"`：外层固定拼 `FAIL  `，而 `$2` 来自各闸把内层脚本 stdout grep 出来的失败行；内层脚本失败行本身常以 `FAIL` 开头（见 §五 核查清单），于是同一行出现两层 FAIL。

### 2.2 最小复现（逐字提取改前函数，喂三种已带前缀的输入 + 一条无前缀对照）

改前原始输出（harness 实录，未做修饰）：

```
--- 用例1：输入已带半角冒号前缀 FAIL: ---
⑯台账新鲜度                         FAIL  FAIL: 超硬上限 12 > 8
--- 用例2：输入已带全角冒号前缀 FAIL： ---
㉗子代理存活                         FAIL  FAIL：agent s_x 已超时未报
--- 用例3：输入已带空格前缀 FAIL  ---
64单测判据真值                       FAIL  FAIL  ATT012 缺断言真值
--- 用例4：对照——无前缀普通消息 ---
②远端同步                            FAIL  无法访问远端
```

用例 1–3 双前缀成立；用例 4 无前缀消息单层前缀，属正常形态。

### 2.3 全量档实跑命中（改前 before.log 行号实录）

```
11: ⑯台账新鲜度        FAIL  FAIL  在飞 8 条，超硬上限 5
13: ⑱队列满槽          FAIL  FAIL  PENDING Q-860「…缺号即 FAIL；…」存活 382 分钟…
327: 69CI三同时        FAIL  FAIL：找不到 commit c1eb4a91… 的 workflow run（可能还没触发或被取消）
352: ㉖接手链          FAIL  FAIL ㉖ b新鲜度：未过
374: ㊳子代理熔断      FAIL  FAIL  Q-870 已跑 326 分钟（> 60）… FAIL  Q-874 已跑 214 分钟…
378: ㊷清单状态词      FAIL  FAIL  [报告脱钩] D26 → … FAIL  [报告脱钩] L1 → …
379: ㊸验收积压深度    FAIL  FAIL  可立即送验收的积压 16 条 > 阈值 10… FAIL  最老待验单 D29…
417: 82视觉与运作代码分离 FAIL  FAIL C3 界面域总数上升：1913 > 基线 1882 …
```

台账在飞单 Q-875（N-06）即记录本缺陷：「`rule-gate.sh` `bad()` :22 直接拼 `FAIL  $2`，子闸消息体自带「XXX: FAIL」时失单清单出现双 FAIL 字样，人读机读都歧义」。

## 三、修法（只动前缀拼接一处）

### 3.1 改动内容

`bad()` 在既有空白归一之后、登记清单与回显之前，加一段幂等剥离循环：若消息体行首已是 `FAIL:` / `FAIL：` / `FAIL ` 前缀，先剥掉该层并清前导空白，最多循环三层兜底嵌套；剥完再进 `FAIL_ITEMS` 登记、`/tmp/.gate_failures` 机读清单与控制台回显。控制台行由原 `$2` 改用归一剥前缀后的同一 `$flat`，与机读清单口径对齐（原实现清单用 `$flat`、控制台用原始 `$2`，两处文本不一致，属同一表现层缺陷的顺带对齐）。

### 3.2 明确未动的部分

- 未动任何闸的判定条件：内层脚本退出码、grep 选行、阈值、白名单一行未改。
- 未动门禁级别：`gate_levels.json`、`gate_active` / `skip_audit` / `skip_full` 分级过滤未碰。
- 未动退出码语义：`FAIL=1` 仍只由 `bad()` 置位；`ok` / `say` / `skip_*` 不登记失败；末行 `GATE: PASS/FAIL` 与 `exit 0/1` 逻辑未改。
- 剥离只认行首词法前缀；消息中段、尾段的 `FAIL` 字样原样保留（改后实录见 §4.3）。

### 3.3 改后最小复现实录

```
--- 用例1：输入已带半角冒号前缀 FAIL: ---
⑯台账新鲜度                         FAIL  超硬上限 12 > 8
--- 用例2：输入已带全角冒号前缀 FAIL： ---
㉗子代理存活                         FAIL  agent s_x 已超时未报
--- 用例3：输入已带空格前缀 FAIL  ---
64单测判据真值                       FAIL  ATT012 缺断言真值
--- 用例4：对照——无前缀普通消息 ---
②远端同步                            FAIL  无法访问远端
--- 用例5：三层嵌套兜底 FAIL  FAIL: FAIL：x ---
86在册反向差集                       FAIL  s_x tools=99
--- 用例6：FAIL 为词首连字符，不许误剥 FAIL-COUNT ---
x                                    FAIL  FAIL-COUNT 3 项待核
```

用例 5 三层嵌套剥净；用例 6 连字符词 `FAIL-COUNT` 不匹配空格/冒号分支，原样保留，未被误剥。

## 四、改前改后全量档 verdict 比对

### 4.1 跑批口径

- 命令：`bash data_scripts/rule-gate.sh`（默认 full 全量档；未加 `--fast` / `--blocking-only` 过滤）。
- 改前日志 `/tmp/repro-gate/before.log`（收尾 19:46:56，EXIT=1）；改后日志 `/tmp/repro-gate/after.log`（收尾 20:10:11，EXIT=1）。
- verdict 提取口径：只认展示列首 token 为门禁结论的行（`ok`→PASS、`FAIL`→FAIL、`SKIP(`→SKIP、`EMPTY`→EMPTY、`WARN`→WARN 提示行）；纯信息行、INFO/提示/续行、耗时汇总表、✗ 终结清单、SKIP-LEGACY 存量明细不计入门禁 verdict。

### 4.2 分布与 diff

- PASS：改前 53，改后 54。
- FAIL：改前 27，改后 26。
- EMPTY：改前 1，改后 1。
- WARN（孤儿/锚点提示行，不阻断）：改前 248，改后 252。

FAIL 集合逐条 diff（`diff before.fail after.fail`）唯一差集：

```
23d22
< 77文件域互斥
```

其余 26 条 FAIL 门禁两侧逐条同名同态；EMPTY 两侧各 1 条；PASS 行除 g77 外一一对应。WARN 提示行多出 4 条，均为 `⑲锚点卡(孤儿提示)` 非阻断提示。

### 4.3 残余差异归因（环境漂移，非本单改动）

- `77文件域互斥` 改前 FAIL：`FILE-DOMAIN-CONFLICT: FAIL（1 对在飞单文件域相同或父子重叠）✗ 行 883 ↔ 行 893：check-anchor-card.py ↔ check-anchor-card.py`；改后 PASS：`在飞 7 行，域重叠 0`。
- 时间证据：台账 `docs/派单台账.md` mtime 19:49:54，落在两次跑批收尾时刻 19:46:56 与 20:10:11 之间；共享沙箱内兄弟代理在此窗口改写了台账在飞行（Q-889 / Q-893 等行状态与文件域已变动）。
- 判据隔离证据：g77 判定输入是台账/队列在飞行，由内层 `data_scripts/check-file-domain-conflict.py` 退出码决定；本单未改该脚本、未改 g77 接线块。改后单独复跑该内层闸：`FILE-DOMAIN-CONFLICT: PASS（在飞 7 行，域重叠 0；白名单 0 条）`，与改后全量档一致。
- 本单 diff 只在 `bad()` 表现层：外层 `FAIL=1` 置位、rc 回收（`pool_read` / `$?`）、`FAIL_ITEMS` 增量计数均未触碰，表现层文本不可能翻转内层闸退出码。
- 4 条新增 WARN 孤儿提示同为兄弟代理新落锚点卡所致，提示级不阻断，不参与门禁 verdict 结论。

### 4.4 双前缀残留比对

- 改前 `grep -c "FAIL  FAIL\|FAIL：FAIL\|FAIL: FAIL" before.log` = 8。
- 改后同口径 `after.log` = 0。
- 改后保留的行内中段 `FAIL` 字样示例（非行首，剥离循环不动）：`㊳子代理熔断 FAIL  Q-870 … FAIL Q-874 …`、`㊷清单状态词 … FAIL [报告脱钩] L1 … LEDGER-STATUS: FAIL（…）`，与改前同义，仅行首内层前缀被剥。

### 4.5 语法检查

`bash -n data_scripts/rule-gate.sh` → 通过（无语法告警，SYNTAX-OK）。

## 五、下游消费方兼容核查（谁在消费门禁输出前缀）

穷举仓内对 rule-gate 输出与 `/tmp/.gate_failures`、`/tmp/.gate_cur` 的消费点：

1. `data_scripts/pre-push-check.sh:189-191`：总门禁失败后逐行 `read` `/tmp/.gate_failures` 拼进 `FAIL_STEPS` 展示，**不做任何 `FAIL` 前缀 grep 匹配**；剥离内层前缀只改展示文案，匹配与计数不受影响。
2. `data_scripts/seed-check.sh:17`：`step()` 只按子命令退出码 `rc≠0` 记 FAIL，不解析输出前缀；外层 `FAIL  ` 包装仍在，rc 判定通路不变。
3. `.github/workflows/verify.yml:1239`：CI 跑的是编排器内联抄写的独立闸副本，对**内层脚本 stdout** grep `PASS|FAIL|UNVERIFIED|EMPTY|✗|·` 令牌；不解析 rule-gate.sh 的 `bad()` 包装行，剥离包装内层前缀不影响 CI 选行。
4. Python 侧：`grep -rn "gate_failures\|gate_cur" data_scripts/*.py` 零命中；无脚本机读两份临时文件的前缀词法。
5. 内层调用点（rule-gate.sh 各 `bad` 实参）：grep 选行发生在传进 `bad()` 之前，剥离在 `bad()` 内部最后一步，调用点选行口径未受影响。

结论：仓内无消费方依赖「机读清单/控制台行首保留内层 FAIL 词法」做匹配；本剥离不需要同步兼容改动。若未来新增消费方按行首内层 `FAIL` 前缀解析 `/tmp/.gate_failures`，须在该消费点复查（现仓无此消费方，已 grep 留证）。

## 六、C 改坏推演（自查反例）

### 6.1 幂等剥离会不会掩盖真 FAIL

- 正向：真红的置位链路是「内层闸 rc≠0 → 调用点走 `bad()` → `FAIL=1` 且登记 `FAIL_ITEMS`」；剥离只改 `$flat` 的展示文本，不置零 `FAIL`、不删登记项、不改 rc。外层包装 `FAIL  ` 仍固定回显，人眼与外层匹配仍能看到失败态。
- 反例一（最危险形态）：若实现写成「消息体含 FAIL 字样就不报红」，才会掩盖真 FAIL。本实现不是：case 分支只匹配**行首** `FAIL:` / `FAIL：` / `FAIL `，中段与尾段 `FAIL` 原样保留（§4.4 实录）。
- 反例二：剥成空消息会不会让红行变成无原因空壳？输入纯 `FAIL`（无分隔符）三个分支都不匹配，直接 break 原样保留；输入 `FAIL: ` 剥后为空串属极端边界，此时该行仍登记进 `FAIL_ITEMS`、`FAIL=1` 仍置位，不会因文案空而翻绿。
- 反例三：三层循环会不会剥过头、把正文里正常开头的 `FAIL` 单词吃掉？分支要求 FAIL 后紧跟冒号或空白；正文以 `FAIL-`、`FAIL（`、`FAIL《` 开头均不命中（用例 6 已验证连字符形态）。

### 6.2 下游消费方会不会漏判

- 展示型消费（pre-push-check.sh）：读整行展示，前缀剥不剥都不影响它枚举失败项；失败项条数由 `FAIL_ITEMS` / 清单行数决定，未被剥离减少。
- 退出码型消费（seed-check.sh）：只认 rc，文本层零依赖。
- CI 型消费（verify.yml）：跑独立副本选内层 stdout 令牌，与编排器包装文本隔离。
- 机读清单 `/tmp/.gate_failures`：格式仍为 `步骤名｜原因`，分隔符 `｜` 未变；仅原因段行首内层前缀被剥。已穷举无 Python/CI 按该清单行首词法做匹配。

### 6.3 二阶、三阶影响推演

- 二阶：控制台与机读清单首次使用同一归一文本，两处原因描述不再打架；后续按清单追因时不会再看到「控制台双前缀、清单单前缀」的口径差。
- 二阶：失单清单（✗ 终结行）源自 `FAIL_ITEMS`，同步剥前缀，终结行不再出现双 FAIL；人读定位更直接。
- 三阶：若后续把门禁输出接入自动归类/统计脚本，按外层 `FAIL  ` 包装分组的逻辑不受影响；按内层前缀二次分组的逻辑目前不存在，落地时需以内层令牌（如 `LEDGER-STATUS: FAIL`）为准，而非行首展示词。
- 历史包袱排查：同文件 `data_scripts/rule-gate.sh:557` 既有一处对 `FRESH_FAIL` 先 `sed 's/^FAIL  *//'` 再进 `ok()` 豁免文案——说明剥行首内层前缀是本仓既有口径，本次 `bad()` 与之对齐，未引入新风格。

## 七、D 证据锚点（文件:行，可回源）

1. `data_scripts/rule-gate.sh:16` — `bad()` 函数定义起点。
2. `HEAD:data_scripts/rule-gate.sh:22` — 改前原行 `say "$1" "FAIL  $2"`（双前缀拼接点；现工作树该行已被 §八 diff 替换为 `$flat` 口径）。
3. `data_scripts/rule-gate.sh:35` — 改后回显行 `say "$1" "FAIL  $flat"`（剥前缀后统一口径）。
4. `data_scripts/pre-push-check.sh:189` — 唯一机读清单消费点，逐行 `read` 展示、不做前缀 grep。
5. `data_scripts/seed-check.sh:17` — `step()` 只按 rc 记 FAIL，不解析输出前缀。
6. `data_scripts/check-test-assert-truth.py:602` — 内层闸失败行前缀形态 `FAIL %s:%s [%s] %s`（空格分隔，g64 实参来源）。
7. `data_scripts/check-ci-green.py:209` — 内层闸全角冒号形态 `FAIL：找不到 commit %s 的 workflow run…`（69 实参来源）。
8. `data_scripts/check-onboarding.py:143` — 回执闸「逐字引用至少 3 条且回源命中」判据位置。
9. `.github/workflows/verify.yml:1239` — CI 内联副本选行口径（grep 内层 stdout 令牌，不解析编排器包装行）。

## 八、git diff 回贴

本单相对会话前工作树的改动仅限 `data_scripts/rule-gate.sh` 的 `bad()` 一处（其余 vs HEAD 的 hunk 为前序批次未提交留档，非本单产物）。聚焦 hunk（`diff -u`，HEAD 版函数段 vs 现工作树函数段）：

```diff
--- bad.head.txt（HEAD:data_scripts/rule-gate.sh 函数段）
+++ bad.current.txt（现工作树 函数段）
@@ -4,7 +4,21 @@
   FAIL=1
   local flat=${2//$'\n'/ / }
   flat=$(printf '%s' "$flat" | sed 's/[[:space:]]\+/ /g')
+  # 前缀幂等剥离（仅表现层；不改门禁判定条件、级别、退出码语义）：子闸消息体本身已带
+  # FAIL 前缀（半角冒号 / 全角冒号 / 空格分隔）时不再二次拼接，避免失单清单与控制台出现
+  # `FAIL  FAIL: ...` 双前缀；循环最多剥三层兜底嵌套，每层剥完清一次前导空白。
+  local _pass=0
+  while [ "$_pass" -lt 3 ]; do
+    case "$flat" in
+      FAIL:*|FAIL：*) flat="${flat#FAIL:}"; flat="${flat#FAIL：}" ;;
+      FAIL\ *) flat="${flat#FAIL }" ;;
+      *) break ;;
+    esac
+    flat="${flat#"${flat%%[![:space:]]*}"}"
+    _pass=$((_pass+1))
+  done
   FAIL_ITEMS+=("$1｜$flat")
   printf '%s｜%s\n' "$1" "$flat" >> "$MANIFEST"
-  say "$1" "FAIL  $2"
+  say "$1" "FAIL  $flat"
 }
```

## 九、新发现问题与遗留

- 遗留（未动手）：改前改后两次全量档之间，台账/队列被兄弟代理并发改写，g77 与 4 条孤儿提示出现环境漂移；本单未追改台账，归属对应在飞单收口，（处置：待裁，本报告未记录处置）
- 遗留（未动手）：全量档现存 26 条 FAIL 为存量治理债（回执债、积压、空等、视觉域计数等），不在本单一条缺陷一单范围内，留对应治理单，（处置：待裁，本报告未记录处置）
- 记录：`bad()` 原实现控制台用原始 `$2`、清单用归一 `$flat` 的双口径已在本单对齐；若后续发现其他 say/ok 调用点存在同类「内层前缀再包装」，按本单剥离口径统一，不在本单扩面，（处置：待裁，本报告未记录处置）
- 交接（跨模块问题，本单未动手）：`python3 data_scripts/check-report-fields.py` 聚合口径下另有 10 份兄弟在飞报告不合格，归属对应写码/验收单收口——`docs/修复-Q-858-前台直取池额度闸.md`（A 缺锚点卡）、`docs/修复-Q-864-反向差集闸.md`（C 改坏节 / D 锚点 3）、`docs/修复-Q-870-回执核查面收口.md`（C / D 锚点 4）、`docs/修复-Q864-L1-队列latch.md`（C / D 锚点 4）、`docs/验收-复核-Q855-D18D19壳位与字段.md`（A）、`docs/验收-复核-Q856-恢复侧时钟口径.md`（A）、`docs/验收-复核-Q864-反向差集闸.md`（A / C / D 锚点 3）、`docs/验收-复核-Q868-FtoB跨闸收口.md`（A）、`docs/验收-复核-Q869-Q861阻断项收口.md`（A）、`docs/验收-复核-Q871-池豁免降级.md`（A / C）。本单报告显式路径自检 REPORT-FIELDS PASS、ONBOARD PASS、锚点卡 PASS，（处置：待裁，本报告未记录处置）
