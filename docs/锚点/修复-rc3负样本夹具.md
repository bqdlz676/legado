# 锚点卡 · rc3 负样本夹具（ENV 分支首次机测 + 空集分流对照）

路径：docs/锚点/修复-rc3负样本夹具.md
规范：docs/规范-门禁退出码四态.md
报告：docs/修复-rc3负样本夹具-2026-11-30.md
回源：python3 -m py_compile 两脚本（PY_COMPILE_OK）；两脚本 `--selftest` 退出码均 0。

类别：门禁 selftest 补测；ENV(rc=3) 异常路径负样本；EMPTY 与 ENV 分流对照；不改判据阈值。

## 一、对象与改动面

- `data_scripts/check-dependency-symbols.py`：`changed_kt_files()` git 失败 → None → main `:119 return 3`。
- `data_scripts/check-dispatch-ledger.py`：`head_commit_ts()` git 失败 → None → main `:67 return 3`。
- 两处生产出口判码核对均为正确的 3，本单未改任何生产出口码；只补 selftest 夹具与注释。
- 未改 `gate-levels.json`、`rule-gate.sh`、workflow；未跑编译链；未 git add/commit/push。

## 二、逐处回源锚点（改后）

- `check-dependency-symbols.py:215-233` — ENV 负样本一：PATH 首位假 git（exit 128），断言 rc=3。
- `check-dependency-symbols.py:237-251` — ENV 负样本二：PATH 无 git 二进制，FileNotFoundError 兜底，断言 rc=3。
- `check-dependency-symbols.py:256-268` — EMPTY 对照：真 git 空仓无 kt 改动，断言 `!= 3`（实测现有设计 rc=0）。
- `check-dispatch-ledger.py:300-314` — ENV 负样本一：非 git 目录跑真 `git log`，先还原生产 `head_commit_ts`，断言 rc=3。
- `check-dispatch-ledger.py:318-337` — ENV 负样本二：PATH 无 git 二进制，异常兜底，断言 rc=3。
- `check-dispatch-ledger.py:338-341` — finally 还原 LEDGER / head_commit_ts / ROOT。

## 三、机械可判判据

1. git 非零退出或二进制不可执行 → 收集/时间戳函数返回 None → 调用方判 ENV rc=3，不许 traceback 退出 1，不许按空集 PASS。
2. git 成功且集合为空 → 空列表走空集通路，不得被带进 ENV(rc=3)；空集与 None 严格区分。
3. 改坏证明：两处 `return 3` 临时改 `return 0` 后，对应 selftest 均 AssertionError 变红（退出 1），还原后复跑全绿。
4. 夹具临时目录 `/tmp` 全部 rmtree 自删；PATH/全局常量 finally 还原，无残留、无 MUTATION 标记。

## 四、口径边界与登记项

- N1 已入队：dep-symbols 空集出口仍 `PASS`/rc=0，0→2 EMPTY 码值迁移属前批挂账，本单未迁判据。
- N2 已入队：dispatch-ledger 无独立空集出口；EMPTY 语义若需补，另立判据，本单不造。
- N3 待裁：rule-gate.sh rc=3 按 UNVERIFIED skip，与「ENV 必须记失败」口径差，交上层裁。
- N4 已闭环：两脚本 ENV 分支零覆盖，本单补负样本 + 改坏验证。
- N5 已处置：dispatch-ledger ENV 夹具须先还原 lambda 注入的 `head_commit_ts`，否则打不到断裂通路。
