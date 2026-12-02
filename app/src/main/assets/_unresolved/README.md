# `_unresolved/` 未解条目登记与机器重试台账

本目录是「数据获取铁律」（`docs/派单队列.md` 尾部「数据获取铁律」节，2026-12-02 用户令：
「缺数据就找数据想办法，凭什么标待考留给用户」）的机器底座：

- 任何一条数据取不到，不许只标「待考」丢给用户；必须在此登记一条台账，
  写明已试路径、下一轮候选源、重试条件，由周更 CI 自动重试并回写状态。
- 本目录是**单向汇总**结果：各包自己的 `*_unresolved.tsv` 是原始证据，
  只被读取、不被删除或改写；汇总由 `data_scripts/collect-unresolved.py` 幂等生成。
- 重试只做真实探测与证据落盘，**绝不自动回写各包主数据**；
  新解条目先落 `SOLVED-CANDIDATE`，经人工/下一轮核对后才允许入主表。

## 域与文件

| 文件 | 域 | 归属说明 |
| --- | --- | --- |
| `dict.tsv` | dict 字典 | **R4 在飞流水线所有**（`data_scripts/fill-dict-gloss3.py` 写）；本目录脚本只读不写，避免与回填进程抢文件。 |
| `people.tsv` | people 人物 | collect 汇总生成。 |
| `place.tsv` | place 地名（现代/历史层） | collect 汇总生成。 |
| `water.tsv` | water 水系 | collect 汇总生成；当前为空表带头。 |
| `campaign.tsv` | campaign 战役/党史行程 | collect 汇总生成。 |
| `entity.tsv` | entity 名物草木 | collect 汇总生成。 |
| `allusion.tsv` | allusion 典故 | collect 汇总生成；含铁律前遗留批量回填项。 |
| `astro.tsv` | astro 天文星官 | collect 汇总生成。 |
| `books.tsv` | books 书籍原文 | collect 汇总生成；当前为空表带头。 |
| `marx.tsv` | marx 马克思编年 | collect 汇总生成。 |
| `_evidence/<id>.txt` | — | 重试探测取回的片段证据，供人工/下一轮核对；不进包。 |
| `_retry_log.tsv` | — | 每轮重试的流水台账（时间、域、条数、新解/仍缺/源失效计数）。 |

## 统一列（11 列，制表符分隔）

| 列名 | 含义 | 填写口径 |
| --- | --- | --- |
| `id` | 条目唯一键 | `域前缀-源文件-源主键`；不含制表符/换行。 |
| `domain` | 域名 | 上表十个域之一。 |
| `subject` | 条目对象 | 人名/地名/字头/典故词等，便于人工检索与闸门反查。 |
| `missingFields` | 缺什么 | 缺失字段或缺口原因（一句话）。 |
| `triedSources` | 已试源 | `;` 分隔的三元组，格式 `源名\|URL\|结果`；URL 无则填 `-`。 |
| `nextSources` | 候选源 | 同上；下一轮重试按此逐条真实探测。 |
| `retryPolicy` | 重试策略 | 合法枚举 + 一句条件，格式 `枚举: 条件`。 |
| `attempts` | 已探测轮次 | 整数；每真实探测一轮 +1。 |
| `lastAttemptUtc` | 最近探测时间 | ISO 8601 UTC；未探测为空。 |
| `status` | 状态 | 见下「状态枚举」。 |
| `note` | 备注 | 缺哪样、人工提示、遗留来源等。 |

### 三元组格式

`triedSources` / `nextSources` 内每条源记为：

```
源名|URL|结果
```

- `URL`：可探测的 http(s) 链接；本地派生源填 `-`。
- `结果`：已试源记返回情况（如 `multi-candidate` / `missing-gloss` / `recorded`）；
  候选源记 `pending`。
- 多条用 `;` 分隔；三元组内部不得再出现 `;` 或制表符。

### `retryPolicy` 枚举

- `weekly`：周更 CI 自动重试（默认）。条件写在冒号后，如
  `weekly: 快照刷新后重跑 prep+build；GNS 直连镜像恢复后补接`。
- `on-source-change`：仅当候选源内容变更时重核；条件写明触发口径。
- `manual`：不自动跑，只进统计；需人工核源后再处置。

### 状态枚举

| 状态 | 含义 |
| --- | --- |
| `NEW` | 新登记，尚未探测。 |
| `INCOMPLETE` | 汇总时缺三要素（triedSources/nextSources/retryPolicy 任一），待补。 |
| `STILL-MISSING` | 探测过，候选源仍无有效内容。 |
| `SOLVED-CANDIDATE` | 探测到可解析内容，证据落 `_evidence/`；待复核后才许入主表。 |
| `SOURCE-DEAD` | 候选源全部失效，需换域外源。 |
| `LEGACY-BACKLOG` | 铁律前遗留的批量回填项，挂对应回填流水线消化。 |
| `MANUAL` | 策略为 `manual`，只统计不自动探测。 |

## 脚本与接线

- `data_scripts/collect-unresolved.py`：扫描各包 `*_unresolved.tsv`，按域映射合并进本目录；
  幂等，`--check` 只比对不写；不删除任何既有源文件。
- `data_scripts/retry-unresolved.py`：按 `nextSources` 真实探测（HEAD 优先，不支持再 GET 前 4KB，
  超时 8 秒），回写 `attempts/lastAttemptUtc/status`，证据落 `_evidence/`；
  `manual` 策略只统计。
- `data_scripts/check-unresolved-completeness.py`：完整性闸。三要素缺失判 FAIL；
  业务数据行出现「待考」但同域台账无对应条目判 FAIL（裸待考）；
  `SOLVED-CANDIDATE` 超 14 天未复核记 WARN。
- 周更 CI：`.github/workflows/data-refresh.yml` 串行接线
  collect → retry（`--limit 200`，`continue-on-error`）→ 完整性闸（不 `continue-on-error`，
  它红了就该红）。
