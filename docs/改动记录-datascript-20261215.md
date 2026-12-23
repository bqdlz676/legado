# 数据生成脚本剥回修复与 topic manifest 重算（2026-12-15，DATASCRIPT）

## 背景

`ebe18352c` 人工按公开出处补齐了 `topics/cpc/long_march.json`：82 节点中 11 条明载兵力/建制
（`troops`），其余 71 条 `troops` 留空并挂封闭备注 `troopsNote="未查到可靠出处"`；
`topics/marx/timeline.json` 262 条订正了 2 条年份（铁路 1829→1830、太平天国 1853→1851）。

上一位交付点名的跨模块遗留：

1. `data_scripts/build-cpc-data.py` 的 `LM_NODES` 种子不带 `troops`，旧版 `--update` 用种子整表
   重建 `nodes`，人工补齐的 `troops` / `troopsNote` 会被剥回 `null`；
2. 两份 topic manifest（`topic_cpc_manifest.json`、`topic_marx_manifest.json`）的 bytes / sha256
   随上述资产变更后已漂移，未重算。

## 本单改动

- `data_scripts/build-cpc-data.py`：种子与产物解耦。
  - 新增 `LM_MANUAL_FIELDS = ("troops", "troopsNote", "manual", "troopsSource")` 人工补齐白名单；
  - `_build_long_march` 先按既有节点 `id` 建索引，种子只重建骨架字段（id/date/place/lon/lat/event/
    branch/source/confidence），白名单字段按 `id` 从既有产物合并保留，缺省不回填、不覆盖；
  - 顶层人工说明 `note` 改为 `setdefault` 保留既有文案，种子只在缺省时补默认值；
  - `manual` / `troopsSource` 为预留人工标记位，脚本自身不生成，节点上一旦出现即一并保留。
- `app/src/main/assets/topics/cpc/topic_cpc_manifest.json`：按真实文件重算 bytes / sha256 / rows。
- `app/src/main/assets/topics/marx/topic_marx_manifest.json`：按真实文件重算 timeline.json 条目
  bytes / sha256；counts、licenseDistribution、crossPoints、validation 与种子实算一致，未改动。

## 零丢失证据（沙箱 dry-run，未触碰仓库资产）

在 `/tmp` 沙箱用 main 真实资产跑 `python3 build-cpc-data.py`（默认即 update）：

- 节点数：82 → 82；
- `troops` 非空：11 → 11；`troopsNote` 非空：82 → 82；
- 逐节点逐字段比对 `troops` / `troopsNote`：差异 0 条；`segments` 17 段保留；顶层 `note` 保留；
- 重写后的 `long_march.json` 与原件字节一致（sha256 `1895b47367f7…`，50032 字节）；
- 两脚本 `--check` 均 RC=0。

## manifest 重算前后对照

| 文件 | 清单字段 | 重算前 | 重算后（真实文件） |
| --- | --- | --- | --- |
| cpc/long_march.json | bytes | 44497 | 50032 |
| cpc/long_march.json | sha256 | 191174bd424b…d6afe | 1895b47367f7…d4c354f |
| marx/timeline.json | bytes | 122904 | 122929 |
| marx/timeline.json | sha256 | abefe651ad2a…bd5f34 | f650c3bc5362…b7a812 |

其余条目（base_areas / events / chishui_phases / 两个 unresolved tsv / sources.md / concepts / routes）
bytes、sha256 本就与真实文件一致，未改动。

## 遗留交接（本单未修，避免越界）

`data_scripts/build-marx-data.py` 的世界史种子两行仍是旧年份：铁路通车 `1829`、太平天国 `1853`，
而 `timeline.json` 已订正为 `1830` / `1851`（条目详情文案也是人工改写）。在重跑 marx `--update`
之前，需先把这两行种子的年份、标题、详情文本与资产对齐，否则下次更新会把人工订正剥回。
本单未改 marx 脚本，仅重算其清单。
