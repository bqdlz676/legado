# 交接-地名 modern 下一段（D-04 后续单接手用）

> 本段 = D-04 第一段：modern L1/L2/L3 省/地市/区县。本单已完整交付并通过 `--check`；
> 下一段按本单的主键、分片命名、快照路径接着干，**不要重做本段已落产物**。

## 一、本段已落什么（完成度 100%）

### 包内产物 `app/src/main/assets/map/modern/`

- `shards/CN-<省代码>.tsv`：31 片，合计 3351 行（省 31 / 地市 342 / 区县 2978），分片正文 603048 字节。
- `_index.json`：级别元数据、minZoom、各级条数、坐标 null 率、逐片 `file/provinceCode/provinceName/rows/bytes/sha256`、缺口说明。
- `modern_unresolved.tsv`：3 条 `MISSING-UNIT`（港澳台省级单元）。

### 脚本与接线

- `data_scripts/build-place-modern.py`：纯标准库；`--update` 生成、`--check` 重算比对、`--offline` 口径保留（脚本本身不联网）；幂等（行按代码排序、无时间戳/随机序）。
- `data_scripts/data-manifest.py`：已补 `map/modern/` 二级目录归入 GEO 域；`_index.json` 与 unresolved 反查到 `build-place-modern.py`，分片按目录前缀反查。

### 公开子集 `luowen-data/data/geo/`

- `modern-l123.tsv`、`modern-l123.UNRESOLVED.tsv`、`LICENSE-modern.txt`（CC BY 4.0 整理层 / 底层政府公开信息 + WTFPL 汇编）。

### 快照 `data_scripts/_cache/`

- `modood-admin-20261202/`：`provinces.json`(31) / `cities.json`(342) / `areas.json`(2978) / `streets.json`(41352，L4 预留，本段未消费)；附 `LICENSE.txt`。
- `geonames-20261202/`：仅 `admin1CodesASCII.txt`(3865 行) 完整；附 `ATTRIBUTION.txt`（CC BY 4.0 署名义务）。
- 两源已登记 `_cache/SOURCES.md`。

## 二、主键与分片命名规则（下一段必须沿用）

- **modern 主键 = 官方区划代码**（字符串，保留前导零；本段代码均为数字，不要转成 int 丢零）。
- 代码位数：省 2 / 地市 4 / 区县 6 / 乡镇 9 / 村 12（GB/T 2260 前缀体系）。
- 父级挂接按代码前缀：地市父级=`code[:2]`，区县父级=`code[:4]`，乡镇父级=`code[:6]`，村父级=`code[:9]`；挂载前必须校验父级在前级名录中存在，断裂进 unresolved。
- 分片命名：中国按省 `shards/CN-<省代码>.tsv`；世界层预留 `shards/WOR-<国家代码>.tsv`（国家代码用 ISO 3166-1 alpha-2，与中国区划代码分库，不混主键）。
- TSV 列序（契约十列在前，modern 扩展在后）：
  `code  name  type  coord  tier  start  end  aliases  source  confidence  level  parent_code  minZoom  featured`
  - `coord`：`null` 或 `lng,lat`；`tier`：无坐标权威源时固定 `3`；`start/end/aliases` 现代层留空。
  - `minZoom`：省 3 / 市 5 / 县 7 / 乡镇 9 / 村 11。

## 三、下一段四个工作面，各自从哪接着干

### 3.1 L4 乡镇（最近接续）

- 底料：`data_scripts/_cache/modood-admin-20261202/streets.json`（41352 条，字段 `code,name,areaCode,cityCode,provinceCode`）。
- 做法：仿 `build-place-modern.py` 装配 L4 记录，父级=`code[:6]`；coord 无权威源继续 `null`/`tier=3`；并入现有省分片或单开 `shards/CN-<省>.L4.tsv`（建议同片内追加，保持视口一次取一片）。
- 注意：`streets.json` 无坐标、无村级名录；不要把乡镇名挂到区县质心坐标上。

### 3.2 L5 村

- 现状：**本地与可达源均无村级（社区/村）名录快照**。下一段先解决名录源（统计用城乡划分代码村级表，政府公开信息），落 `_cache/modern-admin-<日期>/` 后再装配；名录未到位前 L5 保持空 schema + 缺口记录，不许造村名。
- 坐标：村级无权威坐标一律 `null`/`tier=3`；有名称、有父级、可检索即满足底线。

### 3.3 世界层

- 底料钩子已留：`_cache/geonames-20261202/admin1CodesASCII.txt`；GeoNames 许可 CC BY 4.0，导出必须署名 `© GeoNames`。
- 待办：放宽下载后补 `countries` / `admin1` / `cities5000` 等成包快照；世界 featured 古都/名城标记 `featured=1`，仅作首屏/发现页高亮，不是数据上限。
- 主键用 ISO 国家码 + GeoNames id，禁止与中国区划代码共用命名空间。
- 注意：OSM 仍不引入（ODbL 与零 copyleft 口径冲突）。

### 3.4 historical 历史时空本体（与 modern 平行的一层）

- 位置：`app/src/main/assets/map/historical/`，**主键=契约 id**（不是区划代码），轴是朝代/年份；规模按 ≥500 中国 + 世界古都名城。
- 只读输入：根目录 `place_entity.txt` / `place_name.txt` / `place.txt` / `place_geo.json` / `world_place.txt` / `world_place_en.txt`（均未被本段改动）。
- 必做：同地异名互斥裁决表 `place_alias_conflicts.tsv`（candidate_a, candidate_b, decision=merge|keep-separate|unresolved, reason, source）；`place_unresolved.tsv`；tier 与 confidence 成对；抽不到出处的条目不收。
- 与 modern 的唯一连接：historical 条目经 `place_name` 别名链挂 modern 区划代码；挂不上写 `modern_code=null` 进 unresolved。
- 九部正史地理志深度抽取基座与 `historical_coverage.tsv` 属该段任务，本段未建相关产物。

## 四、本段踩过的坑（下一段避坑）

1. **下载 2MB 上限**：代理单文件截断在 2MiB；GeoNames 大 zip / txt 都会被切坏（`zipfile.BadZipFile` 或尾目录缺失）。落快照后必须校验：zip 用 `unzip -t`，txt 核对行数与尾行；截断件勿入索引。
2. **JSON 单行无换行**：modood 各 `.json` 是单行序列化，`wc -l` 显示 0 不代表空；条数要以 `json.load` 后 `len()` 为准。
3. **「市辖区」占位条目**：直辖市下 L2 名称为「市辖区」（非专名），属名录原值；展示层勿当成独立城市专名，L4/L5 挂接时按代码归属即可。
4. **代码别转数值**：区划代码是字符串主键，前导零必须保留；排序、去重、父级前缀都在字符串层做。
5. **坐标不可推算**：本段三级坐标全 null 是源缺口，不是漏填；后续回填走 `load_coord_index()` 同款权威快照钩子，禁止用上级政府驻地/质心/古地名坐标顶替。
6. **manifest 二级目录识别**：清单 `classify()` 原来只看 basename 与首级目录；分层目录 `map/modern/`、`map/historical/` 需按 `parts[:2]` 归域，新层落地时照此补登记。
7. **编码**：快照与产物一律 UTF-8；TSV 用制表符分隔，名称内不含制表符/换行。

## 五、纪律复述（适用后续单）

- 脚本纯标准库、幂等、提供 `--check`；不写 git；不跑 gradle/gradle/javac/kotlinc 等本地编译；编译只走云端 CI。
- 无据不造数：坐标、名录、出处任一缺失就进 unresolved 并写原因，不静默、不降级砍级。
- 新逻辑先接好再删旧；产物先 grep 确认真正落盘，再谈完成。
- 既有 L4 缓存 `streets.json` 与本段产物都保留，勿删、勿重复抓取。

## 六、关键路径速查

- 本段脚本：`data_scripts/build-place-modern.py`
- 本段报告：`docs/数据-地名modern-L123-20261202.md`
- modern 产物：`app/src/main/assets/map/modern/`
- 历史只读底料：`app/src/main/assets/place_entity.txt`、`place_name.txt`、`place.txt`、`place_geo.json`、`world_place.txt`、`world_place_en.txt`
- 快照目录：`data_scripts/_cache/modood-admin-20261202/`、`data_scripts/_cache/geonames-20261202/`

## 交接前置：下一轮仍是数据优先

1. **数据优先，不加界面**：下一轮仍是数据优先，12 包 D-01~D-12 补满补到可更新之前不谈界面；界面是数据的下游，数据没到位就做出的界面是要返工的假货。
2. **缺口穷举七步**：主源直连 → 镜像/CDN → `git clone --depth 1`（本仓实测可绕 2MB 单文件上限）→ 数据分片分卷 → 换同类 PD/CC 源（NGA GNS、Natural Earth、GeoNames、DBpedia 镜像、政府公开信息）→ 公版原文结构化抽取 → 上位数据推导（标 `coordSource=DERIVED` / `confidence=low` / 写清方法与误差，不许冒充实测）。
3. **未解三要素进 `_unresolved/`**：每条未解必须带 `triedSources[]`（试了哪个源、返回什么、为什么取不到）、`nextSources[]`、`retryPolicy`，汇总进 `app/src/main/assets/_unresolved/<域>.tsv`，由 `data_scripts/retry-unresolved.py` 接周更 CI 自动重试。
4. **只写「待考」二字算未交付**：只写「待考」二字＝未交付，退回重做；有据存疑用 `confidence=low` 并写依据，无据才进 unresolved，二者必须分开。

> 用户原话：「缺数据就找数据想办法，凭什么标待考留给用户」。

## 本域下一轮数据优先事项

1. L4 乡镇：底料 `streets.json`（41,352 条）已缓存，仿 `build-place-modern.py` 装配 L4 记录、父级=`code[:6]`；无权威坐标继续 `null`/`tier=3`，不把乡镇名挂到区县质心坐标上。
2. L5 村：本地与可达源均无村级（社区/村）名录快照；先解决统计用城乡划分代码村级表（政府公开信息），落 `_cache/modern-admin-<日期>/` 后再装配；名录未到位前保持空 schema + 缺口记录，不许造村名。
3. 世界层：补 countries / admin1 / cities5000 成包快照；主键 ISO 国家码 + GeoNames id，独立命名空间；OSM 不引入。
4. historical 历史时空本体与 modern 平行另立：只读底料六件（`place_entity.txt` / `place_name.txt` / `place.txt` / `place_geo.json` / `world_place.txt` / `world_place_en.txt`）；先做同地异名互斥裁决表与 `place_unresolved.tsv`；挂不上 modern 区划代码写 `modern_code=null` 进 unresolved。
5. 源路径：快照 `_cache/modood-admin-20261202/`、`_cache/geonames-20261202/`；大文件受 2MB 上限约束，落盘后 `unzip -t` / 核对行数尾行，截断件勿入索引。

