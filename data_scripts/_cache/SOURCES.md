# 外部数据源登记（SOURCES）

> 每条外部源一行：源名 / 用途 / 许可 / 快照目录命名 / 更新频率 / 现状快照。
> 许可以各源站当前公开声明为准；落快照时必须把当次许可声明原文抄进快照目录，
> 不得凭印象填写。快照目录命名统一 `<源>-<YYYYMMDD>/`。
> 对应 `docs/派单队列.md` 第 1288 行「来源快照」条。

## 一、已登记外部源

| 源名 | 用途域 | 许可（以源站声明为准） | 快照目录 | 更新频率 | 现状快照 / 缺口 |
| --- | --- | --- | --- | --- | --- |
| CBDB（中国历代人物传记资料库） | 人物：姓名/字号/生卒/朝代/身份 | CC BY-NC 4.0（非商用；商用需另获授权） | `cbdb-<YYYYMMDD>/` | 季度 | 现状 `cbdb_person.txt`（待迁规范目录） |
| CHGIS（中国历史地理信息系统） | 地理：历史疆域/地名沿革 | 学术研究使用，商用授权另询 | `chgis-<YYYYMMDD>/` | 年度 | **缺口**：尚无独立快照 |
| ctext（中国哲学书电子化计划） | 文献：引文/字频/正文出处 | 见站点版权页（GPL/数据复用条款） | `ctext-<YYYYMMDD>/` | 季度 | **缺口**：尚无独立快照 |
| Unihan（Unicode 汉字数据库） | 词典：字形/读音/释义 | Unicode 自由许可（Unicode License） | `unihan-<YYYYMMDD>/` | 年度 | 现状由 `build_dict.py` 运行期下载（待落快照） |
| Natural Earth | 地理：水系/底图矢量 | 公有领域（Public Domain） | `naturalearth-<YYYYMMDD>/` | 年度 | 现状 `ne_50m_rivers.geojson`、`ne_110m_rivers.geojson`（待迁规范目录） |
| Wikidata | 交叉验证：人物/地名消歧 | CC0（公有领域贡献） | `wikidata-<YYYYMMDD>/` | 季度 | **缺口**：尚无快照 |
| HYG / BSC5（Yale Bright Star Catalogue） | 天文：亮星坐标/星等/光谱 | 公版研究数据；HYG 汇编见其 LICENSE | `hyg-<YYYYMMDD>/` | 年度 | 现状 `src/hygdata_v41.csv`（待迁规范目录） |
| modood 行政区划汇编（源：国家统计局 2023 统计用区划代码，政府公开信息） | modern：省/地市/区县/乡镇/村五级名录与官方代码 | 汇编 WTFPL v2（零 copyleft）；底层名录为政府公开信息；许可原文见快照 `LICENSE.md` / `LICENSE-WTFPL.txt` | `modood-admin-20261202/` | 年度 | 现状 provinces/cities/areas/streets.json + streets.csv（L4 交叉核对，41352 双源零差异）+ villages.csv（L5，620573）+ HK-MO-TW.json（仅名称参考，无代码）；上游停更于 2023-06-30；**缺口**：港澳台无官方代码、无坐标 |
| GeoNames | modern/世界：城市与一级/二级区划坐标、中外名对照 | CC BY 4.0（需署名） | `geonames-20261202/` | 年度 | **部分缺口**：仅 `admin1CodesASCII.txt` 落全；代理 2MB 上限内 CN.zip(32MB)/cities5000.zip(5.7MB)/admin2Codes.txt(2.37MB) 未能完整下载，坐标索引本段未启用 |

## 二、本地基线与派生缓存（非外部源）

| 目录 / 文件 | 性质 | 说明 |
| --- | --- | --- |
| `legacy/` | 本地 pristine 基线 | 旧表基线快照，防止生成脚本回写产物被二次回灌；不联网 |
| `pyramid/` | 派生缓存 | 天文金字塔分层，可由 `astro_build_pyramid.py` 重建 |
| `rag-index.sqlite` | 派生缓存 | RAG 检索层索引，可删可重建，不当事实源 |

## 三、新增数据源规程

1. 先在上表登记一行，注明许可与快照目录；许可原文随快照存档。
2. 零 copyleft 红线：不引入 GPL/AGPL 等强传染许可的数据集（规格 §数据源许可）。
3. 快照落 `<源>-<YYYYMMDD>/`，记录抓取时间、源站 URL、文件 sha256。
4. 生成脚本只读本目录快照（离线分支）；在线分支拉取后应回写快照目录。
