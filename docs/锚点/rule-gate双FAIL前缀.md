# 锚点卡 · rule-gate bad() 双 FAIL 前缀幂等剥离（N-06 / Q-875）

- 自身路径：docs/锚点/rule-gate双FAIL前缀.md
- 关联报告：docs/修复-rule-gate双FAIL前缀.md
- 仓库根：/home/user/Doubao/chats/38454122521460994/legado
- 文件域：data_scripts/rule-gate.sh、docs/修复-rule-gate双FAIL前缀.md、本卡；未改 app/src、未改任何门禁判据/级别/退出码、未做 git 写操作、未跑本地编译。

## 一、逐字引文（文件:行，仓根相对全路径）

- `data_scripts/rule-gate.sh:16`：`bad() {`（失败登记与回显函数定义起点）。
- `HEAD:data_scripts/rule-gate.sh:22`：改前原行 `say "$1" "FAIL  $2"`（外层固定拼 `FAIL  `，未剥内层已有前缀；现工作树已替换为 `$flat` 口径）。
- `data_scripts/rule-gate.sh:35`：改后回显行 `say "$1" "FAIL  $flat"`（内层前缀剥净后，与机读清单同一归一文本）。
- `data_scripts/pre-push-check.sh:188`：`while IFS= read -r line; do`（机读清单逐行展示消费点，不做前缀匹配）。
- `data_scripts/seed-check.sh:17`：`step(){ # step <名称> <命令...> —— 只看末行 + rc；rc≠0 记 FAIL`。
- `data_scripts/check-test-assert-truth.py:602`：`print('FAIL %s:%s [%s] %s' % (path, line, kind, msg))`（内层空格前缀形态来源）。
- `data_scripts/check-ci-green.py:209`：`raise SystemExit("FAIL：找不到 commit %s 的 workflow run（可能还没触发或被取消）" % commit)`（内层全角冒号形态来源）。

## 二、机械判据（可被 grep / 实跑命中）

1. 剥离分支回证：`grep -n "FAIL:\*|FAIL：\|FAIL\\ \*" data_scripts/rule-gate.sh` 命中 `bad()` 内 case 分支一行。
2. 判据未动回证：`grep -n "FAIL=1" data_scripts/rule-gate.sh` 仍仅 `bad()` 内置位一处；`gate_active` / `skip_audit` / `skip_full` / 末行 `exit 0/1` 段落无改动。
3. 语法检查：`bash -n data_scripts/rule-gate.sh` 通过，无告警。
4. 双前缀清零：改前全量档 `grep -c "FAIL  FAIL\|FAIL：FAIL\|FAIL: FAIL" before.log` = 8；改后同口径 after.log = 0。
5. verdict 比对：改前改后全量档 FAIL 集合 27 vs 26，唯一差集 `77文件域互斥` 系台账并发改写环境漂移（台账 mtime 19:49:54 落在两次跑批之间）；内层闸 `check-file-domain-conflict.py` 单独复跑 PASS，本单未改该脚本。
6. 下游兼容：`grep -rn "gate_failures\|gate_cur" data_scripts/*.py` 零命中；CI `verify.yml:1239` 选行只 grep 内层 stdout 令牌，不解析编排器包装行。

## 三、改动清单（本单落盘）

- `data_scripts/rule-gate.sh:16-37`：`bad()` 增加行首 `FAIL:` / `FAIL：` / `FAIL ` 前缀幂等剥离循环（最多三层），控制台回显改用归一剥前缀后的 `$flat`；判定条件、级别、退出码语义未动。
- `docs/修复-rule-gate双FAIL前缀.md`：本单报告（含守则回执、改坏推演、证据锚点、diff 回贴）。
- 本卡：`docs/锚点/rule-gate双FAIL前缀.md`。
