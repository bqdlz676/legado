# 交接-地名 modern R4（世界层 + 港澳台代码补齐）

> R3（中国范围权威坐标回填）已交付并通过 `--check`；本单把 R4 两个工作面按既有主键、分片、快照路径接着干，**不要重做本段已落产物**。

## 一、R3 已落什么

### 包内产物 `app/src/main/assets/map/modern/`

- 278 个分片；五级 665,276 行（L1 31 / L2 342 / L3 2,978 / L4 41,352 / L5 620,573）。
- 坐标回填：权威命中 26,401（GeoNames 26,085 / NGA GNS 派生 316），DERIVED 推导兜底 6,843（全 L5 村），无坐标 632,032；匹配分 codeExact 314 / nameTriple 2,270 / nameProvince 23,817。
- `grid_index.tsv`：26,401 条权威命中（DERIVED 推导点不入格网），0.1° 桶，桶键 `floor(lng*10),floor(lat*10)`。
- `coord_unresolved.tsv`：8,714 条多候选冲突（不填坐标，记源内 id）；行内附 `triedSources/nextSources/retryPolicy`。
- `_index.json`：`schemaVersion 3`；逐级 `coordFilled/coordNull`，总计 `coord`（total/authoritative/derived/null/filledRate/matchBy）；格网规则与桶键登记。
- `modern_unresolved.tsv`：3 条 `MISSING-UNIT`（71 台湾省 / 81 香港特别行政区 / 82 澳门特别行政区）。
- 全量未回填留痕报告：`data_scripts/_cache/coord-unresolved-report.tsv`（工作证据，不打包 APK）；每条 null 名录带 tried/next/retry/note。

### 脚本与快照

- 构建脚本 `data_scripts/build-place-modern.py`：纯标准库；`--update / --check / --offline / --level L1..L5`；幂等；坐标钩子 `load_coord_index()` 读 `coords-*/places.csv`（列：`adminCode,name,lat,lng,level,source,parentName,provinceName,geonameId,featureCode`）。
- 预处理脚本 `data_scripts/prep-place-coords.py`：GeoNames 原始转储 → `places.csv`，可复跑。
- 坐标快照 `data_scripts/_cache/geonames-cn-20261202/`：`CN.zip`、`cities5000.zip`、admin1/admin2 表、`countryInfo.txt`（R4 世界层备用）、`readme.txt`；HK/TW/MO 小包已归档留 R4；许可与逐文件 sha256 见 `LICENSE.md`。
- GNS 派生快照 `data_scripts/_cache/gns-derived-20261202/`：adm 396 条 + locations 2,457 条，LICENSE(MIT)、DATA-SOURCES.md、THIRD-PARTY-NOTICES.md 已存档；派生索引 `coords-nga-gns-20261202/places.csv`。
- 名录快照 `data_scripts/_cache/modood-admin-20261202/`：五级名录 + `HK-MO-TW.json`（仅名称参考，无代码）。
- R3 报告：`docs/数据-地名坐标回填-20261202.md`。

## 二、R4 工作面 A：世界层（modern 国际部分）

### 主键与分库

- 世界层主键 = **ISO 3166-1 alpha-2 国家码 + GeoNames id**，与中国区划代码分库，禁止混主键。
- 分片预留 `shards/WOR-<国家代码>.tsv`；与中国 `CN-<省>[-<地市>].tsv` 并列，规则写进 `_index.json` 的 `shardRule`。
- 记录字段沿用 modern 契约 16 列：`code name type coord tier start end aliases source confidence level parent_code minZoom featured coordSource coordConfidence`；世界层 `code` 列填 GeoNames id，国家码单独成列（建议 `countryCode`），勿与国内 2/4/6/9/12 位数字代码前缀规则混用。

### 底料与许可

- 已归档备用：`geonames-cn-20261202/countryInfo.txt`（国家信息）、`admin1CodesASCII.txt`（一级区划英文名）；需要时再拉 `cities15000.zip` / `cities5000.zip` / 各国标杆转储，落快照后校行数、尾行、zip 完整性。
- GeoNames **CC BY 4.0**，导出必须署名 **© GeoNames（https://www.geonames.org）**；公开子集 `LICENSE-modern.txt` 同步补署名口径。
- 红线不变：OSM / ODbL 不引入；高德/百度等 GCJ-02 偏移、版权不清的表不采用。

### 装配要点

- 层级建议：国家级（minZoom 2-3）→ 一级行政区（minZoom 4-5）→ 城市/居民地（按人口档位 6-10）；具体 zoom 档位由 R4 按城市等级定，登记进 `_index.json`。
- `featured=1` 仅用于世界古都/名城首屏高亮，不是数据上限。
- 坐标纪律同本轮：只填权威快照坐标；同名多候选不填、进冲突表；禁止质心/邻近点顶替。
- 世界层与国内层在检索、格网索引、公开子集导出时分开统计；`grid_index.tsv` 桶规则沿用 0.1°。

### 待办核对项

- 国家重名/一地多名消歧：GeoNames `alternateNames` 取中文专名的归一规则可复用 `prep-place-coords.py` 的 CJK 抽取。
- 边界争议地区点位按 GeoNames 原始归属落库，不在客户端做主张性标注。

## 三、R4 工作面 B：港澳台代码补齐

- 现状：71 台湾省、81 香港特别行政区、82 澳门特别行政区只在 `modern_unresolved.tsv` 登记为 `MISSING-UNIT`；`HK-MO-TW.json` 仅有层级名称、**无官方代码**，不能据此造主键。
- 待办：找权威代码源（民政部/国家统计局口径或等价公开名录）落快照，登记许可与 sha256 进 `_cache/<源>-20261202/LICENSE.md`，并在 `SOURCES.md` 同步。
- 补齐后：省级及以下名录按与内地同规则挂接父级；坐标仍按 R3 纪律回填，取不到保持 `null / tier=3`；随后从 `modern_unresolved.tsv` 移除对应 `MISSING-UNIT` 记录。
- 代码口径注意：港澳台代码与 GB/T 2260 国内代码同表展示但分库标注；不可把 GeoNames admin 代码当官方区划代码。

## 四、沿用规则（R4 必须遵守）

- 主键：modern 国内 = 官方区划代码（字符串、保前导零）；世界层 = ISO alpha-2 + GeoNames id；historical = 契约 id，三层不混。
- 父级挂接：国内按代码前缀 2/4/6/9/12；世界层按 GeoNames admin 层级（admin1/admin2/admin3），挂载前校验父级存在，断裂进 unresolved。
- 坐标：有权威依据填 `coord` 且 tier 2，带 `coordSource/coordConfidence`；无依据 `null / tier=3`；禁止上级驻地/质心/古地名坐标冒充。
- 脚本纯标准库、幂等、带 `--check`；不写 git；不跑本地编译（gradle/javac/kotlinc 均禁）；许可不符的源一律不用。
- 体量：L5 明文 131.4MB 走按需下载；世界层点位按城市等级控制内置量级，明细进 `_index.json` 逐片清单。

## 五、已知坑（避坑）

1. **代理长连接节流**：大转储直连会慢/断；用断点续传循环（每次新建连接）拉满，落盘后 `zipfile.testzip()` 校验；截断件不入索引。`git clone --depth 1` 是绕开下载上限的备选路径。
2. **JSON 单行无换行**：条数以 `json.load` 后 `len()` 为准，别信 `wc -l`。
3. **GeoNames 中文名在 alternateNames**：`name` 列多为拼音/英文，中文专名需从别名表 CJK 词抽取；无中文的行不参与匹配。
4. **县以下层级编码缺失**：GeoNames 中国行 admin3/admin4 基本为空，乡镇/村三元匹配无法核验父级；不要为此放宽三元规则。
5. **同名双候选**：同城常出现 ADM 行与驻地 PPL 行两条记录，严格按多候选留空，记 GeoNames id 可回源。
6. **快照时点**：modood 停更于 2023-06-30；近年区划调整缺失，换源须在 `SOURCES.md` 登记并核许可。
7. **代码别转数值**：前导零保留；排序/去重/前缀都在字符串层做。

## 六、关键路径速查

- 构建脚本：`data_scripts/build-place-modern.py`
- 坐标预处理：`data_scripts/prep-place-coords.py`
- R3 报告：`docs/数据-地名坐标回填-20261202.md`
- modern 产物：`app/src/main/assets/map/modern/`
- 名录快照：`data_scripts/_cache/modood-admin-20261202/`
- 坐标快照：`data_scripts/_cache/geonames-cn-20261202/`；派生索引 `data_scripts/_cache/coords-geonames-cn-20261202/places.csv`
- 公开子集：`luowen-data/data/geo/`
- 历史只读底料（historical 段用，R4 不动）：`place_entity.txt` / `place_name.txt` / `place.txt` / `place_geo.json` / `world_place.txt` / `world_place_en.txt`

## 交接前置：下一轮仍是数据优先

1. **数据优先，不加界面**：下一轮仍是数据优先，12 包 D-01~D-12 补满补到可更新之前不谈界面；界面是数据的下游，数据没到位就做出的界面是要返工的假货。
2. **缺口穷举七步**：主源直连 → 镜像/CDN → `git clone --depth 1`（本仓实测可绕 2MB 单文件上限）→ 数据分片分卷 → 换同类 PD/CC 源（NGA GNS、Natural Earth、GeoNames、DBpedia 镜像、政府公开信息）→ 公版原文结构化抽取 → 上位数据推导（标 `coordSource=DERIVED` / `confidence=low` / 写清方法与误差，不许冒充实测）。
3. **未解三要素进 `_unresolved/`**：每条未解必须带 `triedSources[]`（试了哪个源、返回什么、为什么取不到）、`nextSources[]`、`retryPolicy`，汇总进 `app/src/main/assets/_unresolved/<域>.tsv`，由 `data_scripts/retry-unresolved.py` 接周更 CI 自动重试。
4. **只写「待考」二字算未交付**：只写「待考」二字＝未交付，退回重做；有据存疑用 `confidence=low` 并写依据，无据才进 unresolved，二者必须分开。

> 用户原话：「缺数据就找数据想办法，凭什么标待考留给用户」。

## 本域下一轮数据优先事项

1. 世界层装配：备用 `countryInfo.txt`、`admin1CodesASCII.txt`，按需拉 cities15000 / cities5000 与各国标杆转储；主键 ISO 3166-1 alpha-2 国家码 + GeoNames id，与中国区划代码分库；层级 zoom 按城市档位定并登记进 `_index.json`。
2. 港澳台代码补齐：找民政部/国家统计局权威名录落快照，登记许可与 sha256 进 `_cache/<源>-20261202/LICENSE.md` 并同步 `SOURCES.md`；GeoNames admin 代码不得当官方区划代码；补齐后按内地同规则挂接父级。
3. 坐标纪律：同城 ADM 行与驻地 PPL 行双候选严格留空，记源内 id 进 `coord_unresolved.tsv`（现 8,714 条冲突）；禁止质心/邻近点顶替；中文名从 alternateNames 的 CJK 词抽取，无中文行不参与匹配。DERIVED 推导点须显式标注 low/tier3/note，不得冒充实测。
4. 未解三要素：GeoNames 中国行 admin3/admin4 基本为空，乡镇/村三元匹配无法核验父级，不为此放宽三元规则；断裂挂接进 unresolved 记原因与兜底口径。
5. 源路径：坐标快照 `_cache/geonames-cn-20261202/`，预处理 `prep-place-coords.py` 可复跑；大转储走断点续传循环 + `zipfile.testzip()` 校验，备选 `git clone --depth 1` 绕开下载上限。

