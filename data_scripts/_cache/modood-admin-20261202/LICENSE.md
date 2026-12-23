# 快照许可与来源登记（modood-admin-20261202）

## 源仓库

- 名称：modood/Administrative-divisions-of-China
- URL：https://github.com/modood/Administrative-divisions-of-China
- 取法：`git clone --depth 1`（未取全历史，只取本目录登记的文件）
- 抓取日期：2026-12-02
- 上游 commit：`c49d495b40ac73eb1a66f6eeae5f8fd10696f035`（commit 时间 2025-12-27 18:03 +0800）
- 上游数据时点：2023 年统计用区划代码和城乡划分代码（截止 2023-06-30，发布 2023-09-11）

## 许可核验（可再分发）

- 汇编仓库许可：**WTFPL v2**（Do What The Fuck You Want To Public License，零 copyleft），
  原文存档于本目录 `LICENSE-WTFPL.txt`；不限制再分发、修改与商用，与仓库「零 copyleft 红线」相容。
- 底层数据：中华人民共和国国家统计局 / 民政部 行政区划与城乡划分代码，属**政府公开信息**，
  名称与代码可自由引用。
- 本快照未引入 OSM / ODbL 数据；未引入 GeoNames（CC BY 4.0）进本目录。
- 落文结构化整理层（TSV 产物）按仓库惯例标 CC BY 4.0，署名「落文项目」；许可见
  `luowen-data/data/geo/LICENSE-modern.txt`。

## 本目录归档文件与 sha256

| 文件 | 用途 | 字节 | sha256 |
| --- | --- | --- | --- |
| `provinces.json` | L1 省（31） | 1081 | （第一段已登记） |
| `cities.json` | L2 地市（342） | 19528 | （第一段已登记） |
| `areas.json` | L3 区县（2978） | 228316 | （第一段已登记） |
| `streets.json` | L4 乡镇主名录（41352） | 4153221 | （第一段已登记） |
| `streets.csv` | L4 交叉核对快照（41352） | 1630789 | `831dc1c483079cee166717118e57f4b69ef6212c699dbd4bff868b59513ac14b` |
| `villages.csv` | L5 村/居委会名录（620573） | 37730558 | `31a824829aeef7b472fced6a3f9f8321cbd9fb26661052be98904f9763ec88ce` |
| `HK-MO-TW.json` | 港澳台名称参考表（**无官方代码**，仅参考，不入主键） | 8028 | `546616aa6ec7239d9bcf02cb063539652604162b1ab74ef65293537c54ea3534` |

> `villages.json`（84.9MB）未归档；脚本只消费体积更小的 `villages.csv`，内容同一份名录。

## 已知口径与缺口（不静默）

1. 上游项目自述「数据不再更新」：国家统计局自 2024-10 起不再公开具体区划代码，
   本快照停留在 2023-06-30 口径；撤县设区、撤镇设街等近年调整不在本名录内。
2. 快照未含港澳台三个省级单元的**官方代码**；`HK-MO-TW.json` 只有层级名称、无代码，
   不能据此构造主键，留 R3 段找权威代码源补齐。
3. 名录不含任何坐标；本层坐标一律 `null` + `tier=3`，禁止用上级质心冒充。
4. 字段：`code,name,streetCode,provinceCode,cityCode,areaCode`（villages.csv）；
   代码位数 乡 9 / 村 12，父级按代码前缀挂接。
