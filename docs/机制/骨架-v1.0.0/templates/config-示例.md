# config 六处配置怎么填（附真实示例值）

> 继承路径 A 的第二步就是改这六处。这里给一组**已跑通的真实值**（来自落文 v1.0.0 首批接入），照着改比对着字段名猜快得多。
> 原则：六处之外不要动。动了就变成另一套机制，不能叫继承。

## 一、正文源（source）

只填一个路径：条款的**唯一权威文件**。

```json
"source": "docs/落文-规矩总纲.md"
```

判断标准：如果两个人同时改了两个不同文件里的同一条规则，谁是准的？那个文件就是正文源。

## 二、副本（copies）

每个副本要有：路径 + 起止标记（机器靠标记定位，不靠行号）。行号会漂，标记不漂。

```json
"copies": [
  {"path": "docs/规则总账.md", "start": "## 十一、", "end": "\n---\n"},
  {"path": "docs/机制-总控必读.md", "start": "## §21", "end": "\n---\n"}
]
```

为什么必须给标记：没有标记就只能靠"第几行到第几行"，上游一插行，下游全错位——这是副本漂移的第一大原因。

## 三、报告目录（report_dir）

验收与交付报告放哪。

```json
"report_dir": "docs"
```

回执闸只在报告目录里找报告，别把临时草稿扔进去，否则每天判红。

## 四、回执块标题（receipt_title）

报告里那个块的标题文字，必须和团队现有报告的写法**完全一致**，否则历史报告全被判"无回执"。

```json
"receipt_title": "守则回执"
```

## 五、台账（ledger）

待办唯一出口，及其允许的状态词。

```json
"ledger": "docs/现状/待办总账.md",
"ledger_states": ["已修", "已入队", "判废", "待裁", "已闭环", "已处置"]
```

一条硬规矩：**同一份台账内部只能用一套词表**。如果项目里问题台账和进度台账用词不同（落文就是这种情况），不是改配置，而是跑闸时用 `--states` 显式传对应词表——闸支持换表，但禁止两份表混在同一份台账里。

## 六、门禁表（gates）

不在 config 里，在 `gates.json`：每条门禁的 id / label / name / script / level（blocking 或 audit）/ tier（fast 或 full）/ 降级补偿。

真实示例（落文 85 条中的三条）：

```json
{"id": "g45", "label": "㊺", "name": "铁律全量同步", "script": "sync-ironrules.py --check", "level": "audit", "tier": "fast"},
{"id": "g75", "label": "75", "name": "提交域纯度", "script": "check-commit-scope.py", "level": "audit", "tier": "fast"},
{"id": "g84", "label": "84", "name": "报告守则回执块存在性", "script": "check-report-receipt.py", "level": "audit", "tier": "full"}
```

填的时候守两条：
1. `script` 指向的文件必须真实存在——分级表闸会校验，写空脚本名会被判红。
2. tier 只做流程分组，不改定级。fast 只放"每单必跑、分钟级"的两三条（副本同源 / 提交范围 / 台账），其余一律 full。

## 改完怎么验

1. `bash scripts/run-all-gates.sh --tier fast` → rc=0。
2. `bash scripts/run-all-gates.sh --tier full` → rc=0。
3. 故意改一处正文不同步副本 → 副本同源必须判红（负样本）。
4. 故意删台账一条证据 → 台账闸必须判红。

四条都过，六处配置才算填对。只跑通 1、2 不够——只绿不红说明闸没在守。
