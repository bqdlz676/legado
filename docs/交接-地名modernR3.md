# 交接-地名 modern R3（世界层 / 坐标回填 / 港澳台补齐）

> R2（L4 乡镇 + L5 村）已完整交付并通过 `--check`；本单把 R3 三个工作面按既有主键、分片、快照路径接着干，**不要重做本段已落产物**。

## 一、R2 已落什么（完成度 100%）

### 包内产物 `app/src/main/assets/map/modern/`

- 278 个分片：31 省片 `shards/CN-<省>.tsv`（L1-L4 + 小省 L5）+ 247 地市村片 `shards/CN-<省>-<地市>.tsv`（18 大省 L5）。
- `_index.json`：五级 minZoom/条数/字节/gzip/逐片 sha256/分片规则/格网索引登记。
- `grid_index.tsv`：坐标格网索引（当前仅表头，无坐标条目）。
- `modern_unresolved.tsv`：3 条 `MISSING-UNIT`（71/81/82）。
- 实测：L1 31 / L2 342 / L3 2978 / L4 41352 / L5 620573 = **665276 行**；坐标 null 665276；明文 138.85MB / gzip 5.94MB。

### 脚本与快照

- `data_scripts/build-place-modern.py`：纯标准库；`--update / --check / --offline / --level L1..L5`；幂等；L4 双源交叉核对；层级完整性/主键唯一/条数下限校验已内置。
- 快照 `data_scripts/_cache/modood-admin-20261202/`：provinces/cities/areas/streets.json + streets.csv + villages.csv + HK-MO-TW.json；许可与 sha256 见 `LICENSE.md`。
- 公开子集 `luowen-data/data/geo/`：`modern-l12345.tsv`、`modern-l12345.UNRESOLVED.tsv`、`LICENSE-modern.txt`。

## 二、R3 三个工作面

### 3.1 世界层（modern 国际部分）

- 底料钩子：`_cache/geonames-20261202/admin1CodesASCII.txt`（3865 行完整）；GeoNames 许可 **CC BY 4.0**，导出必须署名 `© GeoNames`。
- 待办：放宽下载限制后补 `countries` / `admin1` / `cities5000` 等成包快照（注意代理 2MB 截断坑：落快照后校行数/尾行/zip 完整性）。
- 主键体系：**ISO 3166-1 alpha-2 国家码 + GeoNames id**，与中国区划代码分库，禁止混主键；分片预留 `shards/WOR-<国家代码>.tsv`。
- featured：世界古都/名城 `featured=1`，仅首屏/发现页高亮，不是数据上限。
- 红线：OSM 仍不引入（ODbL 与零 copyleft 口径冲突）。

### 3.2 坐标回填

- 钩子已就位：`load_coord_index()` 读 `_cache/coords-*/places.csv`（`code,lng,lat`，经纬度范围校验）；命中即填 `coord`，未命中保持 `null` + `tier=3`。
- 回填后：`grid_index.tsv` 自动按 0.1° 桶收录有坐标条目；`_index.json` 的 `coordNull` 计数同步更新。
- 纪律不变：坐标只接受权威快照；**禁止**用上级政府驻地、质心、古地名坐标顶替下级或空缺点位；tier 与来源/置信度成对标注。
- 候选坐标源待核许可：政府区划驻地坐标、GeoNames（CC BY 4.0，署名）；落快照前先核许可可再分发。

### 3.3 港澳台补齐

- 现状：代码 71 台湾省 / 81 香港特别行政区 / 82 澳门特别行政区只在 unresolved 登记；`HK-MO-TW.json` 仅有层级名称、**无官方代码**，不能据此造主键。
- 待办：找权威代码源（民政部/统计局口径或等价公开名录）落快照；补齐省级及以下名录后，父级挂接与内地同规则；补不到坐标仍 `null`/`tier=3`。
- 补齐后从 `modern_unresolved.tsv` 移除对应 `MISSING-UNIT` 记录。

## 三、沿用规则（R3 必须遵守）

- 主键：modern = 官方区划代码（字符串、保前导零）；世界层 = ISO 国家码 + GeoNames id；historical = 契约 id，三层不混。
- 父级挂接按代码前缀：省 2 / 市 4 / 县 6 / 乡 9 / 村 12；挂载前校验父级在前级名录存在，断裂进 unresolved。
- TSV 列序：`code name type coord tier start end aliases source confidence level parent_code minZoom featured`。
- minZoom：省 3 / 市 5 / 县 7 / 乡 9 / 村 11；世界层 zoom 档位由 R3 按城市等级定。
- 分片命名：中国 `CN-<省>[-<地市>].tsv`；世界 `WOR-<国家>.tsv`；规则写进 `_index.json`。
- 脚本纯标准库、幂等、带 `--check`；不写 git；不跑本地编译（gradle/javac/kotlinc 均禁）；许可不符的源一律不用。
- 体量：L5 明文 130MB，默认方案为 L1-L4 内置、L5 按需下载（见 R2 报告第五节方案 B/B+）；世界层坐标点按城市等级控制内置量级。

## 四、已知坑（避坑）

1. **代理 2MB 上限**：大文件走 `git clone --depth 1` 镜像仓库，别直拉大转储；快照落盘后校验完整性，截断件不入索引。
2. **JSON 单行无换行**：条数以 `json.load` 后 `len()` 为准，别信 `wc -l`。
3. **「市辖区」占位条目**：直辖市下 L2 为「市辖区」（非专名），属名录原值；展示层勿当独立城市专名，挂接按代码归属。
4. **代码别转数值**：前导零必须保留；排序/去重/前缀都在字符串层做。
5. **坐标不可推算**：null 是源缺口不是漏填；回填走权威快照钩子。
6. **快照时点**：modood 停更于 2023-06-30，近年区划调整缺失；R3 若换更新源需在 `SOURCES.md` 登记并核许可。

## 五、关键路径速查

- 构建脚本：`data_scripts/build-place-modern.py`
- R2 报告：`docs/数据-地名modern-L45-20261202.md`
- modern 产物：`app/src/main/assets/map/modern/`
- 快照目录：`data_scripts/_cache/modood-admin-20261202/`、`data_scripts/_cache/geonames-20261202/`
- 公开子集：`luowen-data/data/geo/`
- 历史只读底料（historical 段用，本段未动）：`place_entity.txt` / `place_name.txt` / `place.txt` / `place_geo.json` / `world_place.txt` / `world_place_en.txt`

## 交接前置：下一轮仍是数据优先

1. **数据优先，不加界面**：下一轮仍是数据优先，12 包 D-01~D-12 补满补到可更新之前不谈界面；界面是数据的下游，数据没到位就做出的界面是要返工的假货。
2. **缺口穷举七步**：主源直连 → 镜像/CDN → `git clone --depth 1`（本仓实测可绕 2MB 单文件上限）→ 数据分片分卷 → 换同类 PD/CC 源（NGA GNS、Natural Earth、GeoNames、DBpedia 镜像、政府公开信息）→ 公版原文结构化抽取 → 上位数据推导（标 `coordSource=DERIVED` / `confidence=low` / 写清方法与误差，不许冒充实测）。
3. **未解三要素进 `_unresolved/`**：每条未解必须带 `triedSources[]`（试了哪个源、返回什么、为什么取不到）、`nextSources[]`、`retryPolicy`，汇总进 `app/src/main/assets/_unresolved/<域>.tsv`，由 `data_scripts/retry-unresolved.py` 接周更 CI 自动重试。
4. **只写「待考」二字算未交付**：只写「待考」二字＝未交付，退回重做；有据存疑用 `confidence=low` 并写依据，无据才进 unresolved，二者必须分开。

> 用户原话：「缺数据就找数据想办法，凭什么标待考留给用户」。

## 本域下一轮数据优先事项

1. 世界层：`_cache/geonames-20261202/admin1CodesASCII.txt`（3,865 行）已归档；放宽下载后补 countries / admin1 / cities5000 成包快照，落盘后校行数、尾行、zip 完整性；GeoNames CC BY 4.0 导出必须署名 © GeoNames；OSM（ODbL）仍不引入。
2. 坐标回填：`load_coord_index()` 读 `_cache/coords-*/places.csv`（`code,lng,lat`，经纬度范围校验），命中填 `coord`、未命中保持 `null` + `tier=3`；坐标只接受权威快照，禁止上级政府驻地、质心、古地名坐标顶替下级或空缺点位。
3. 港澳台补齐：71 台湾省 / 81 香港 / 82 澳门三条 `MISSING-UNIT` 待民政部/统计局口径或等价公开名录的权威代码源落快照；`HK-MO-TW.json` 仅有层级名称、无官方代码，不能据此造主键；补齐后从 `modern_unresolved.tsv` 移除对应记录。
4. 缺口登记：代理 2MB 上限下截断件不入索引；modood 停更于 2023-06-30，近年区划调整缺失，换更新源须在 `SOURCES.md` 登记并核许可；候选坐标源（政府区划驻地、GeoNames）落快照前先核可再分发许可。
5. 源路径：名录快照 `_cache/modood-admin-20261202/`、坐标快照 `_cache/geonames-20261202/`；公开子集 `luowen-data/data/geo/`。

