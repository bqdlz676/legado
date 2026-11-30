# scripts/ 通用机制脚本说明

六个脚本均只依赖 Python 3 标准库，不写死任何项目名或仓内路径；路径、标题、条目形态
全部由 `config.json` / `gates.json` 接线。拷到任何 App 项目（Android / iOS / Web /
后端）改配置即可跑。

## 目录与接线

```
mechanism-kit/
├── config.json            # 脚本接线：正文件、副本、报告目录、回执标题
├── gates.json             # 分级表：渠道注册 + 每条门禁的定级与补偿
├── scripts/
│   ├── sync-rules.py      # 单一正文源 → 多处副本，逐条同源校验
│   ├── check-receipt.py   # 报告回执闸
│   └── check-levels.py    # 分级表：渠道注册与补偿规则校验
└── demo/                  # 最小可跑示例（正文件、两份副本、两份报告）
```

`config.json` 键位：

- `source`：唯一规则正文文件路径（相对 kit 根）。
- `copies`：副本列表，每项 `{path, label}`；副本中的照录段由 `sync-rules.py` 生成。
- `report_dir`：报告目录；`report_glob`：报告文件名通配（默认 `*.md`）。
- `receipt_title`：回执块标题文字（默认「守则回执」）。
- `legacy_note`：留档豁免串（报告内出现即放行；置空关闭豁免）。
- `entry_code_regex`：条目条号正则；`null` 用内置默认（形如 `R1`、`Q-01`、`A12`）。
- `markers.begin` / `markers.end`：副本照录段的起止标记。

## 一、sync-rules.py —— 正文同步与同源校验

**机制**：正文件是唯一事实源；副本照录段由脚本生成，手改无效。`--check` 逐条比对
「条号集合 + 归一化哈希」（归一化只去 Markdown 标记与全部空白，字句不动），任一副本
缺条、多条、不同序或正文不同源即 FAIL。

```
python3 scripts/sync-rules.py --check            # 校验，漂移 rc=1
python3 scripts/sync-rules.py --write            # 按正文件重写所有副本段（幂等）
python3 scripts/sync-rules.py --selftest         # 内置正/负样本自测
python3 scripts/sync-rules.py --check --config X  # 指定配置文件
```


**取块口径（易踩，首批接入实测）**：一份报告里出现多个行首块标题时，本闸只认**最后一个**（报告习惯把最终回执放在末尾）。随之而来的硬约束是：报告尾部不许再贴"样例回执"或"回执模板示例"——那段样例同样行首命中，会把真回执挤掉，闸从此恒红。样例要展示请放进「四、自测真实输出」这类带说明的语境里，并避开行首标题写法。

**退出码**：

| rc | 含义 |
|----|------|
| 0 | PASS：正文件与所有副本逐条同源 |
| 1 | FAIL：条号集合不一致 / 正文不同源 / 副本段标记缺失 |
| 2 | EMPTY：正文件解析不到任何条目（合法空集，不判 PASS） |
| 3 | ENV：配置缺失不可读、正文件不存在等环境错误 |

**自测覆盖**：正样本三处一致；负样本一篡改副本正文必红；负样本二副本删条必红；
复原后再次一致。

## 二、check-receipt.py —— 回执闸

**机制（窄核心）**：每份报告必须有行首的回执块标题，且块内至少命中一类可回查痕迹：
指纹对（`file.md=<12 位哈希>`）、`文件:行号`、`文件::符号`、`commit:<12 位以上>`、
或自检命令（`python3 ...py`）。只有标题、没有痕迹的空块按没有回执判红。本闸不验
痕迹真伪（指纹现行与否、引用是否回源），那是细判闸的职责。

```
python3 scripts/check-receipt.py                      # 扫描 report_dir
python3 scripts/check-receipt.py 报告文件.md ...      # 显式直判
python3 scripts/check-receipt.py --selftest           # 内置正/负样本自测
python3 scripts/check-receipt.py --config X
```

**退出码**：

| rc | 含义 |
|----|------|
| 0 | PASS：全部待检报告合规 |
| 1 | FAIL：有报告缺回执块，或块内无可回查痕迹 |
| 2 | EMPTY：本轮无待检报告（合法空集，不判 PASS） |
| 3 | ENV：报告目录不存在 / 不可读（不许按空集静默 PASS） |

**自测覆盖**：正样本（回执块 + 指纹/文件:行）；负样本一缺块；负样本二空块无痕迹；
负样本三散文提及但非行首标题；空集 rc=2；环境错误 rc=3。

## 三、check-levels.py —— 分级表校验

**机制**：

- 顶层 `compensation_channels` 必须是非空字典；每个渠道登记
  `description` / `evidence` / `command`；证据若是仓内路径必须真实存在。
- `blocking`：补偿必须为 `null`（阻断项不允许降级补偿）。
- `audit`：补偿必须是 `{channels, note}`，channels 非空且键全部在册，note 非空。
- 未知 level 判红。

```
python3 scripts/check-levels.py                # 校验 gates.json
python3 scripts/check-levels.py --config X     # 指定分级表
python3 scripts/check-levels.py --selftest
```

**退出码**：

| rc | 含义 |
|----|------|
| 0 | PASS：分级表合规 |
| 1 | FAIL：未注册渠道 / blocking 带补偿 / 空 channels / 空 note / 证据缺失等 |
| 2 | EMPTY：gates 列表为空（合法空集，不判 PASS） |
| 3 | ENV：分级表缺失 / JSON 非法 / 顶层结构错误 |

**自测覆盖**：正样本；负样本未注册渠道、blocking 带补偿、空 channels、空 note、
证据路径不存在，共五项均判红。

## 四、check-commit-scope.py —— 提交范围闸

- 作用：校验"暂存区里的文件 ⊆ 本次声明的改动范围"，防止并行流把一个提交里混进别人的半成品。
- 用法：`python3 scripts/check-commit-scope.py --repo <仓库> --declare "docs/a.md,src/b.kt"`
- 四态：0 暂存全部落在声明内 / 1 有越界文件（逐条列出）/ 2 暂存为空（合法空集，不算通过）/ 3 不是 git 仓库或 git 失败。
- 自测：`--selftest`，四通路（合规 / 越界 / 空集 / 非仓库）。
- 为什么要有它：目录级 `git add` 与"别人先暂存我后提交"是本仓真实事故（提交误带速查表），人眼看不出，机器一行就能查。

## 五、check-ledger.py —— 台账闸

- 作用：台账是闭环唯一的合拢点，本闸逐条判"状态词在不在白名单"与"条目有没有可回查证据（文件:行 / 提交 sha / 命令 / 仓内路径）"。
- 用法：`python3 scripts/check-ledger.py --ledger <台账>`；`--states "进行中,未开始,..."` 换词表。
- 四态：0 全条合规 / 1 有条目缺状态词或缺证据 / 2 台账里没有条目（合法空集）/ 3 台账不存在或读不了。
- 自测：`--selftest`，五通路（正样本 / 无状态词 / 无证据 / 空集 / 环境错误）加词表切换正反回归。
- 为什么必须带反证：同一份台账在 A 词表下 PASS、在 B 词表下必须判红；否则换词表形同虚设（比不设闸更危险，因为它会给出假的通过）。

## 六、gen-receipt.py —— 回执骨架生成

- 作用：自动取"改了哪些文件 + 版本锚点"，人只补"必读清单 / 引用条款 / 校验命令 / 未验证项"，把回执从"凭记忆写"变成"填空"。
- 用法：`python3 scripts/gen-receipt.py --repo <仓库> --staged`（或 `--worktree`），`--out` 写入、`--append` 追加。
- 关键细节：所有 git 调用带 `-c core.quotepath=false`，否则中文路径会变成八进制转义；无提交的仓库版本锚点写 `<无提交>`；取不到改动时返回 3 而不是输出空骨架。
- 为什么自动：134 份报告里回执格式漂移是返工常见项，机器生骨架比人记格式便宜。

## 七、run-all-gates.sh —— 分级轮跑

- 用法：`bash scripts/run-all-gates.sh --tier fast`（每单必跑）/ `--tier full`（收口轮）。
- 判读：任一 full 档门禁 rc=1 或 3 即整体红；rc=2 记空集不判通过也不判失败；全部 0 或 2 才歇。
- 为什么分档：全量每单都跑会把单均时间推到不可接受，档位只改检查重量、不改闭环结构——任何档位都不许跳过提交范围与台账两站。

## 八、在 demo 上跑一遍

```
cd mechanism-kit
python3 scripts/sync-rules.py --write     # 由 demo/source-rules.md 生成两份副本
python3 scripts/sync-rules.py --check     # PASS
python3 scripts/check-receipt.py demo/reports/report-with-receipt.md   # PASS
python3 scripts/check-receipt.py demo/reports/report-without-receipt.md # FAIL, rc=1
python3 scripts/check-levels.py          # PASS
python3 scripts/sync-rules.py --selftest && python3 scripts/check-receipt.py --selftest && python3 scripts/check-levels.py --selftest
```

三个 `--selftest` 均 rc=0，才算机制接好。
