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
| GeoNames | modern/世界：城市与一级/二级区划坐标、中外名对照 | CC BY 4.0（需署名 © GeoNames） | `geonames-cn-20261202/`（本轮）；旧 `geonames-20261202/` 仅 admin1 英文名表 | 年度 | CN.zip(32.2MB)+cities5000.zip+admin1/admin2 表落全并 testzip 通过；HK/TW/MO 小包已归档留 R4。派生 `coords-geonames-cn-20261202/places.csv`（851,498 行）接入回填 |
| NGA GNS（GEOnet Names Server）派生快照 | modern：省/地市/县级市代码锚点 + 2,457 条地名坐标；WGS-84 公有领域坐标 | 数据坐标源自美国 NGA GNS（公有领域）；名录代码经 MIT 镜像 yzchan/district 取自民政部国家地名信息库；npm 包 `astrology-china-locations` v1.1.1 代码 MIT（LICENSE 已存档） | `gns-derived-20261202/`；派生 `coords-nga-gns-20261202/places.csv`（2,768 行） | 年度 | NGA 主站 geonames.nga.mil 直连 502/连接重置不可达；本轮经 npm 派生包接入。GNS 原始 China.zip(209MB) 未直连下载，sha256 记录在 DATA-SOURCES.md |
| Mapzen/TileZen Terrarium 高程瓦片（AWS Open Data 桶 elevation-tiles-prod） | 地形：全球底图 z2–z5 高程栅格（2D 晕渲/等高线、3D 沙盘隆起、3D 球面位移共用） | 底层 DEM 为美国联邦政府作品（SRTM NASA/USGS、ETOPO NOAA、GMTED2010）公有领域；桶未随附独立 LICENSE，按 PD/CC0 等价口径使用；存疑说明见快照 `LICENSE.txt`；未用 OSM/ODbL | `terrarium-20261202/` | 年度 | R1 落 z2–z5 共 1,360 片，0 缺口；2 个越界坏点像素登记 `_defects.tsv`，源片未改写；z6 未下载（体量外推约 180MB，列按需下载档） |

## 二、本地基线与派生缓存（非外部源）

| 目录 / 文件 | 性质 | 说明 |
| --- | --- | --- |
| `legacy/` | 本地 pristine 基线 | 旧表基线快照，防止生成脚本回写产物被二次回灌；不联网 |
| `pyramid/` | 派生缓存 | 天文金字塔分层，可由 `astro_build_pyramid.py` 重建 |
| `rag-index.sqlite` | 派生缓存 | RAG 检索层索引，可删可重建，不当事实源 |

## 二·补、已评估未采用源（R5 轮 · 20261202 探测留痕）

| 源 / 端点 | 探测结果 | 未采用原因 |
| --- | --- | --- |
| NGA GNS 主站 `geonames.nga.mil` / `GNSData/China.zip` / `GNSData/` | 代理回 502，不可达；FTP `ftp://ftp.nga.mil` DNS 解析失败；web.archive.org / archive.org CONNECT 超时 | 直连与镜像、Internet Archive 快照本轮均不可取；沿用 R3 已接入 npm 派生包，待主站/官方镜像恢复后重跑预处理 |
| GeoNames 全球别名表 `alternateNamesV2.zip`（205,214,200 B）/ `alternateNames.zip`（203,259,666 B） | `download.geonames.org/export/dump/` 200 | 全球表 99% 非 CN，需 geonameId 二次关联；4GB 内存 + 代理大文件易断；主表 CN.txt 第 4 字段已携行内中文别名，预处理已抽最长 CJK 专名。暂不入包 |
| `thedavidweng/china-village-boundaries`（GitHub，挂 CC0-1.0，自述 WGS84/EPSG:4326，约 87.5 万条村级边界 Shapefile） | 检索命中并核 README | README 自陈原始出处不详、权利/授权状态不明、不建议商用，CC0 仅整理者放弃权利，上游瑕疵未清；边界多边形求驻点为质心、非实测点位；标准库无 Shapefile 解析能力。登记待评估，不进索引 |
| Wikidata `www.wikidata.org` | SSL 连接超时 | 不可达；离线 dump 体量过大，本轮不取 |
| DBpedia `dbpedia.org` 200；`downloads.dbpedia.org` 502 | 站点可达、下载域不可达 | 无现成可批量入包的国内乡镇/村 WGS-84 点位表 |
| 红线排除（沿用 R3） | `88250/city-geo`（百度 BD-09）、`xiangyuecn` 类（高德 GCJ-02）、`xmc811/mapchina`（GPL-3 / OSM ODbL） | 坐标系非法或触零 copyleft 红线，一律不收 |

## 三、新增数据源规程

1. 先在上表登记一行，注明许可与快照目录；许可原文随快照存档。
2. 零 copyleft 红线：不引入 GPL/AGPL 等强传染许可的数据集（规格 §数据源许可）。
3. 快照落 `<源>-<YYYYMMDD>/`，记录抓取时间、源站 URL、文件 sha256。
4. 生成脚本只读本目录快照（离线分支）；在线分支拉取后应回写快照目录。
