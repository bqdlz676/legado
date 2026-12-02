# `_cache/` 外部源快照目录

本目录存放数据生成脚本的**外部源快照**与本地派生缓存，是「断网可重建」的兜底依据
（对应 `docs/派单队列.md` 第 1288 行「来源快照」条）。

## 1. 目录与命名规则

- 每个外部源单独一个快照目录，命名：`<源>-<YYYYMMDD>/`，例如 `cbdb-20261202/`、
  `naturalearth-20261202/`。
- 快照目录内保留源文件原样、抓取时间、源站 URL 与许可声明；版本记录见同目录
  `SOURCES.md`（仓库根副本：`data_scripts/_cache/SOURCES.md`）。
- 派生缓存（金字塔层、RAG 索引等）放在 `pyramid/`、`src/` 等子目录，可删可重建，
  不得当作事实源。

## 2. 离线重建口径

- 环境变量 `LEGADO_DATA_OFFLINE=1` 时，`data_scripts/refresh-data.sh` 走快照分支：
  只使用本目录既有快照，不发起联网请求。
- 脚本优先读本目录快照；快照缺失时，联网脚本才回源拉取（在线分支）。
- 新增数据源时：先在 `SOURCES.md` 登记一行（源名 / 许可 / 快照目录 / 更新频率），
  再落快照目录；未登记的源不得进生成脚本。

## 3. 入库口径

- 快照与派生缓存体积大、可重建，整体被根 `.gitignore` 排除，**不进 git**。
- 本 README 与 `SOURCES.md` 是约定模板，通过 gitignore 例外保留入库，供离线重建与
  许可审计回源。

## 4. 现状快照对照

| 现状文件 | 对应外部源 | 规范快照目录（待迁移） |
| --- | --- | --- |
| `cbdb_person.txt` | CBDB 人物库 | `cbdb-<YYYYMMDD>/` |
| `ne_50m_rivers.geojson` / `ne_110m_rivers.geojson` | Natural Earth 水系 | `naturalearth-<YYYYMMDD>/` |
| `src/hygdata_v41.csv` | HYG / BSC5 恒星表 | `hyg-<YYYYMMDD>/` |
| `legacy/` | 旧表基线快照（本地 pristine 回灌基线） | 本地基线，非外部源 |
| `pyramid/` | 天文金字塔派生缓存 | 派生缓存，可重建 |
| `rag-index.sqlite` | RAG 检索层缓存 | 派生缓存，可重建 |
