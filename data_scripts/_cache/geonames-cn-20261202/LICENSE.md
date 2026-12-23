# 快照许可与来源登记（geonames-cn-20261202）

## 源

- 名称：GeoNames Gazetteer（中国范围转储 + 辅助区划表）
- URL：https://download.geonames.org/export/dump/ ；项目站 https://www.geonames.org/
- 抓取日期：2026-12-02
- 取法：直连 HTTP 下载；大文件 `CN.zip` 经断点续传循环拉满（代理对长连接有节流，
  每次续传新建连接重置节流）；落盘后 `zipfile.testzip()` 校验通过，截断件不入索引。
- 坐标基准：WGS-84 经纬度（GeoNames 原生坐标系，未做 GCJ-02/BD-09 偏移转换）。

## 许可核验（可再分发）

- **CC BY 4.0**（Creative Commons Attribution 4.0）；转储 readme.txt 首行明文：
  “This work is licensed under a Creative Commons Attribution 4.0 License,
  see https://creativecommons.org/licenses/by/4.0/”。
- 署名要求：二次分发必须保留出处标注 **© GeoNames**（https://www.geonames.org）；
  公开子集 `luowen-data/data/geo/LICENSE-modern.txt` 已同步补署名。
- 本快照未引入 OSM / ODbL 数据；未使用高德/百度等带版权或 GCJ-02 偏移的坐标表。
- 数据按 “as is” 提供，不保证精度、时效性与完整性；落文侧不据此外推质心或邻近点。

## 本目录归档文件与 sha256

| 文件 | 用途 | 字节 | sha256 |
| --- | --- | --- | --- |
| `CN.zip` | 中国全量 gazetteer（解压 `CN.txt`，962,857 行） | 32,234,601 | `0e172e460c8be6f6c8f1ab81f79cd18cfa1dd96114a174633e6b26b1f7c28888` |
| `cities5000.zip` | 人口 ≥5000 或 PPLA 点位子集（兜底核对） | 5,733,574 | `4dda62ba92917347fedac9525363c17eb77904b9fbad5cf4c29be332b6aa130b` |
| `admin1CodesASCII.txt` | 一级区划英文名表（备用核对） | 151,571 | `2e4867f5397acb056ea26377601b57af37cb4c81399770225018e9e439e91ad3` |
| `admin2Codes.txt` | 二级区划英文名表（备用核对） | 2,371,567 | `228a4a693be0fb2f17b7f027508c20f25d15157a9eb60d26b18019dba8c8ed8e` |
| `countryInfo.txt` | 国家信息表（R4 世界层备用） | 32,112 | `79f8f59ea01cbb40438bf1856dd6c2ff201f03f8fc72d0530b2646aaf603ef04` |
| `readme.txt` | 转储格式与许可声明原文 | 8,843 | `b1957379b6c1242c700c98ac9a8aa0a09f56c3c0a50ee72175527005f48ef2c5` |

派生索引（构建脚本消费，非外部原始数据）：

| 文件 | 用途 | 行数 | sha256 |
| --- | --- | --- | --- |
| `../../coords-geonames-cn-20261202/places.csv` | 抽取归一后的坐标索引（adminCode,name,lat,lng,level,source,parentName,provinceName,geonameId,featureCode） | 851,498 | `ad0a8c14f4fe2bc4ed525591159b8b89c530c44827cd6ef02cfed2485e16d486` |

## 口径与缺口（不静默）

1. GeoNames 不含 GB/T 2260 区划代码；本轮「代码精确匹配」桶为 0，命中全部走
   「省 + 父级 + 名称」三元唯一匹配（medium / tier 2）。
2. 县以下（乡镇/村）行的 admin3/admin4 层级编码在 GeoNames 中国数据中基本缺失，
   三元无法核验父级，L4/L5 本轮保持 `null / tier=3`，未放宽规则充数。
3. 同名多候选（如同城双条目）一律不填，记入 `modern/coord_unresolved.tsv`。
4. 繁体/简称/旧称与名录专名不一致的条目（如「內蒙古」对「内蒙古自治区」）不强行匹配。
5. 港澳台省级单元仍无权威代码，留待 R4；本快照不含世界层点位。
