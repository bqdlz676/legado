# 外部数据源登记（SOURCES）

> 每条外部源一行：源名 / 用途 / 许可 / 快照目录命名 / 更新频率 / 现状快照。
> 许可以各源站当前公开声明为准；落快照时必须把当次许可声明原文抄进快照目录，
> 不得凭印象填写。快照目录命名统一 `<源>-<YYYYMMDD>/`。
> 对应 `docs/派单队列.md` 第 1288 行「来源快照」条。

## 一、已登记外部源

| 源名 | 用途域 | 许可（以源站声明为准） | 快照目录 | 更新频率 | 现状快照 / 缺口 |
| --- | --- | --- | --- | --- | --- |
| CBDB（中国历代人物传记资料库） | 人物：姓名/字号/生卒/朝代/身份 | CC BY-NC 4.0（非商用；商用需另获授权） | `cbdb-<YYYYMMDD>/` | 季度 | 现状 `cbdb_person.txt`（待迁规范目录） |
| CHGIS（中国历史地理信息系统） | 地理：历史疆域/地名沿革 | V6 EULA：仅限非商用学术研究与教育用途；商用须另签 CHGIS Commercial Data License；§5 禁止整体再分发/重打包；强制引用 "CHGIS Version 6. (c) Fairbank Center for Chinese Studies and the Institute for Chinese Historical Geography at Fudan University, Dec 2016."（Dataverse 部分元数据标 CC0-1.0，图层实体受 EULA 约束） | `chgis-20261206/` | 年度 | 2026-12-06 探测可达：主站 `chgis.fas.harvard.edu`；图层在 Harvard Dataverse 集合 `chgis_v2`…`chgis_v6`（1820 / 1911 / 时间序列府县点面、水系湖泊，WGS84 与 Xian80 双投影）。快照仅留参考件：`CHGIS_V6_EULA.txt/.pdf`、`CHGIS_V6_README.txt`、`CHGIS_data_dictionary.zip`（字段字典）、`China_Periods_ReignDates.zip`（朝代/纪年年代锚）；**图层 shapefile 未拉取、不进随包**。仓内现状：`place_entity.txt` 134 行、`ancient_coords.tsv` 10,516 行均无 CHGIS 收录号，method 全为 modern-county-seat / centroid-of-region / modern-alias，0 条 CHGIS 权威锚点；替代锚点源 Natural Earth（PD）、NGA GNS（PD）、GeoNames（CC BY 4.0 需署名） |
| ctext（中国哲学书电子化计划） | 文献：引文/字频/正文出处 | 见站点版权页（GPL/数据复用条款） | `ctext-<YYYYMMDD>/` | 季度 | **缺口**：尚无独立快照 |
| Unihan（Unicode 汉字数据库） | 词典：字形/读音/释义 | Unicode License V3（宽松自由许可；许可原文已随快照存档） | `unihan-20261206/`；脚本输入 `data_scripts/sources/Unihan.zip` | 年度 | 2026-12-06 拉取 `https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip`，8,340,649 B，sha256 `4c93ea9c1f636451729a840978f1667a53886af37ba854fdcce109721c63d43e`；8 成员（Readings / IRGSources / Variants / DictionaryLikeData 等）；离线解析 102,999 字头（kDefinition 23,310 / kMandarin 44,355）；许可原文 `unihan-20261206/LICENSE.txt`，清单 `unihan-20261206/MANIFEST.json` |
| Natural Earth | 地理：水系/底图矢量 | 公有领域（Public Domain） | `naturalearth-<YYYYMMDD>/` | 年度 | 现状 `ne_50m_rivers.geojson`、`ne_110m_rivers.geojson`、`ne_10m_lakes.geojson`、`ne_10m_coastline.geojson`、`ne_10m_admin_0_countries.geojson`、`ne_10m_rivers_lake_centerlines.geojson`（待迁规范目录） |
| Wikidata | 交叉验证：人物/地名消歧 | CC0（公有领域贡献） | `wikidata-<YYYYMMDD>/` | 季度 | **缺口**：尚无快照 |
| HYG / BSC5（Yale Bright Star Catalogue） | 天文：亮星坐标/星等/光谱 | BSC5 分量公版；HYG 汇编按 `docs/台账-数据源许可.md` 条目 S-04 记 **CC BY-SA 4.0**（含相同方式共享义务，与「公版研究数据」笼统口径不同） | `hyg-<YYYYMMDD>/` | 年度 | 现状 `src/hygdata_v41.csv`（33,932,548 B）；**缺口**：快照内无 LICENSE 抄本，LICENSE 地址仅以字符串存在于 `astro_build_pyramid.py::licenseUrl` |
| modood 行政区划汇编（源：国家统计局 2023 统计用区划代码，政府公开信息） | modern：省/地市/区县/乡镇/村五级名录与官方代码 | 汇编 WTFPL v2（零 copyleft）；底层名录为政府公开信息；许可原文见快照 `LICENSE.md` / `LICENSE-WTFPL.txt` | `modood-admin-20261202/` | 年度 | 现状 provinces/cities/areas/streets.json + streets.csv（L4 交叉核对，41352 双源零差异）+ villages.csv（L5，620573）+ HK-MO-TW.json（仅名称参考，无代码）；上游停更于 2023-06-30；**缺口**：港澳台无官方代码、无坐标 |
| GeoNames | modern/世界：城市与一级/二级区划坐标、中外名对照 | CC BY 4.0（需署名 © GeoNames） | `geonames-cn-20261202/`（本轮）；旧 `geonames-20261202/` 仅 admin1 英文名表，仅 `ATTRIBUTION.txt` 无 LICENSE，`grep` 无脚本消费＝历史残留，待删 | 年度 | CN.zip(32.2MB)+cities5000.zip+admin1/admin2 表落全并 testzip 通过；HK/TW/MO 小包已归档留 R4。派生 `coords-geonames-cn-20261202/places.csv`（851,498 行）接入回填 |
| NGA GNS（GEOnet Names Server）派生快照 | modern：省/地市/县级市代码锚点 + 2,457 条地名坐标；WGS-84 公有领域坐标 | 数据坐标源自美国 NGA GNS（公有领域）；名录代码经 MIT 镜像 yzchan/district 取自民政部国家地名信息库；npm 包 `astrology-china-locations` v1.1.1 代码 MIT（LICENSE 已存档） | `gns-derived-20261202/`；派生 `coords-nga-gns-20261202/places.csv`（2,768 行） | 年度 | NGA 主站 geonames.nga.mil 直连 502/连接重置不可达；本轮经 npm 派生包接入。GNS 原始 China.zip(209MB) 未直连下载，sha256 记录在 DATA-SOURCES.md |
| Mapzen/TileZen Terrarium 高程瓦片（AWS Open Data 桶 elevation-tiles-prod） | 地形：全球底图 z2–z5 高程栅格（2D 晕渲/等高线、3D 沙盘隆起、3D 球面位移共用） | 底层 DEM 为美国联邦政府作品（SRTM NASA/USGS、ETOPO NOAA、GMTED2010）公有领域；桶未随附独立 LICENSE，按 PD/CC0 等价口径使用；存疑说明见快照 `LICENSE.txt`；未用 OSM/ODbL | `terrarium-20261202/` | 年度 | R1 落 z2–z5 共 1,360 片，0 缺口；2 个越界坏点像素登记 `_defects.tsv`，源片未改写；z6 未下载（体量外推约 180MB，列按需下载档） |

| NASA Blue Marble: Next Generation w/ Topography and Bathymetry (2004-08) | 地图：全球卫星底图纹理（3D 沙盘 / 地球仪卫星层，切片-19 LOD0–2 共用） | 美国联邦政府作品，公有领域（NASA 内容在美国一般不受版权约束；须署名 NASA；禁暗示背书） | `blue-marble-<YYYYMMDD>/` | 年度 | 快照 `blue-marble-20261202/`（原图 + LICENSE.txt + MANIFEST.tsv；源 URL 见 MANIFEST.tsv） |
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
| CC-CEDICT（MDBG 发布，`mdbg.net/chinese/dictionary?page=cc-cedict`） | 2026-12-06 可达；快照 `cedict-20261206/cedict.txt`（+ `.txt.gz`），125,527 条，gz 3,989,266 B / txt 9,887,200 B；gz sha256 `db0f2dfb53755f47a448c87067d42d195af315965833d61917921ee30f4e7272`；字段 `trad simp [pinyin] /gloss/` 全量解析通过；与 `zh_ci.bin` 词键重叠 37,794（31.0%） | 许可 **CC BY-SA 4.0**（署名 + 相同方式共享）：并入随包词典资产会触发 SA 传染义务，与仓内 GPLv3 应用及 PD/自有词典层混编存在许可冲突；且词条释义为英文，与 `zh_ci` 中文释义槽位 schema 不匹配，31% 键已重复。本轮只入快照/台账作交叉核对参考，不直灌随包 bin；若另出独立可选词典包并整体按 BY-SA 4.0 履行署名 + SA 发布，需法务/产品另行决策 |

## 三、新增数据源规程

1. 先在上表登记一行，注明许可与快照目录；许可原文随快照存档。
2. 零 copyleft 红线：不引入 GPL/AGPL 等强传染许可的数据集（规格 §数据源许可）。
3. 快照落 `<源>-<YYYYMMDD>/`，记录抓取时间、源站 URL、文件 sha256。
4. 生成脚本只读本目录快照（离线分支）；在线分支拉取后应回写快照目录。

## 四、2026-12-02 补登记（脚本在用、主表原先缺行）

> 为什么单列一节：这 10 类源在 `data_scripts/*.py` 里已有实际用法，主表却一行没有，属「用了不认账」。
> 本节只做登记与状态标注，**不构成许可结论**；凡写「无原文」的，一律不得据此主张可发布。
> 逐条证据见 `docs/数据-核对-外链与许可-20261202.md` 第 2.2 节。

| 源名 | 用途域 | 许可（以源站声明为准） | 快照目录 | 更新频率 | 现状 / 缺口 |
| --- | --- | --- | --- | --- | --- |
| DBpedia | 马恩专题事实层（`build-marx-data.py::S1`） | 脚本自标 CC BY-SA 3.0；**快照内无许可原文** | `marx-20261202/dbp_*.json` | 季度 | 产物已进包 `topics/marx/`；许可未落实，待法务 |
| 中文维基文库 `zh.wikisource.org` | 战役候选、campaign/marx 候选（`build-campaigns.py`、`collect-unresolved.py`） | 站点版权页为准；**快照 `campaigns-src/` 无许可说明** | `campaigns-src/` | 季度 | 仅候选标注，未批量抓数；入包前必须补许可原文 |
| OpenStreetMap | 无（禁用源） | ODbL，触零 copyleft 红线 | 不落快照 | — | `place-sources-20261202/SOURCES.md` 已记「本域不使用其任何要素」，脚本内仅 pending 标注，未抓数 |
| 康熙字典网 `www.kangxizidian.com` | 实体域复核候选（`collect-unresolved.py`） | 未核 | 不落快照 | — | 仅 pending 候选，未抓数 |
| ian.org Schlyter 星表 | astro 域候选（`collect-unresolved.py`） | 未核 | 不落快照 | — | 仅 pending 候选，未抓数 |
| USGS SRTM DEM `e4ftl01.cr.usgs.gov` | Terrarium 底层 DEM | 美国联邦政府作品，公有领域 | 随 `terrarium-20261202/` | 年度 | 脚本标 `srtm-pd|pending`；此前只作 Terrarium 行文字提及，现单列 |
| GEBCO 海深模型 `www.gebco.net` | Terrarium 底层海深 | 公开海深数据集，条款见站点 | 随 `terrarium-20261202/` | 年度 | 脚本标 `gebco-pd|pending`；同上 |
| npm `shunshi-kangxi-core` | 词典：康熙原文与现代释义（`build_dict.py::KANGXI_URL`） | MIT（`data_scripts/sources/kangxi-core.tgz` 内 `package/LICENSE`，Copyright 2026 Shunshi.AI） | `dict-20261202/` | 年度 | **许可原文已存在但未抄进快照目录**，待抄；该源产物已入包 |
| 马恩专题网页事实层（10 域 12 条：`news.china.com.cn`、`paper.people.com.cn`、`world.people.com.cn`、`m.people.cn`、`cpc.people.com.cn`、`epaper.gmw.cn`、`www.dswxyjy.org.cn`、`higher.smartedu.cn`、`lkb.csnu.edu.cn`、`m.toutiao.com`） | 马恩专题事实与引文（`build-marx-data.py::S5a`–`S5l`） | 脚本自标 `PUBLIC-WEB-FACT`；**无任何站点版权/许可原文留痕** | `marx-20261202/` | 季度 | 产物已进包；其中译本摘录标 `TRANSLATION-CPC-PENDING`，属最高风险项 |
| 公开年鉴候选 `people.com.cn` | campaign 域候选（`collect-unresolved.py`） | 未核 | 不落快照 | — | 仅 pending 候选，未抓数 |

## 五、待法务三件（发布前必须清）

1. 马恩专题：译本摘录与 10 个网页事实层域，无许可原文。
2. CBDB 人物：`person.txt` 88,578 行按 CC BY-NC 4.0 入库，快照无许可原文，非商用边界需书面确认。
3. CHGIS / ctext 地名层：`place_entity.txt` / `place_name.txt` 已带溯源行入包，但无独立快照、条款未核。
