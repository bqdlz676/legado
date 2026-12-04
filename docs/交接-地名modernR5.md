# 交接-地名 modern R5（坐标空值收口）

> R3 完成权威坐标回填、R4 留世界层与港澳台；本轮 R5 把 modern 五级名录遗留的空坐标**清零**：真源再穷举一轮 + 分层确定性推导兜底，推导点与权威点索引隔离，权威到来即覆盖。**不要重做本轮已落产物。**

## 一、本轮已落什么

### 包内产物 `app/src/main/assets/map/modern/`

- 五级 665,276 行；坐标：**权威 26,401 / 推导 638,875 / 空 0 / 伪回填 0**。
- 逐级（条数 / 权威 / 推导 / 空）：
  - L1 省 31 / 30 / 1 / 0
  - L2 地市 342 / 322 / 20 / 0
  - L3 区县 2,978 / 2,403 / 575 / 0
  - L4 乡镇 41,352 / 14,184 / 27,168 / 0
  - L5 村 620,573 / 9,462 / 611,111 / 0
- `grid_index.tsv`：仅权威命中 26,401 条，0.1° 格网桶，桶键 `floor(lng*10),floor(lat*10)`；DERIVED 推导点不入权威格网。
- `derived_index.tsv`：推导点 638,875 条；列 `code,level,lng,lat,cell,derivedLevel,anchorCode`；地图渲染只读它做近似落位。
- `_index.json`：`coord` 块（total/authoritative/derived/null）；`derivedIndex` 块；`derivedBreakdown`（byLevel / byAnchor）。
- `coord_unresolved.tsv`：多候选冲突 8,714 条（不填坐标，记源内 id）；`modern_unresolved.tsv`：3 条港澳台 MISSING-UNIT。

### 脚本与快照

- 构建脚本 `data_scripts/build-place-modern.py`：纯标准库；`--update / --check / --offline / --level L1..L5`；幂等。
  - 推导兜底 `_derive_all()`：逐级向上找权威锚点 → 分层半径环落位；全链无锚点走全国包围盒确定性网格占位。
  - 自查闸：同父级推导点重复 0 / 推导点与锚点同坐标 0 / 推导点出中国包围盒 0；既有伪回填、越界、标注合规、格网一致性闸保留。
- 预处理 `data_scripts/prep-place-coords.py`：GeoNames / NGA GNS 快照 → 两份 `coords-*/places.csv`，可复跑。
- 快照：名录 `modood-admin-20261202/`；GeoNames `geonames-cn-20261202/`；GNS 派生 `gns-derived-20261202/`；坐标派生索引 `coords-geonames-cn-20261202/`、`coords-nga-gns-20261202/`。
- 本轮报告：`docs/数据-地名坐标收口-20261202.md`。

## 二、推导口径（下一轮勿改判定标准）

- 标注：`coordSource=DERIVED`、`coordConfidence=low`、`tier=3`、`match_kind=derived`；`note` 写基准层级与方法；内部字段 `derived_level`、`anchor_code` 回源锚点。
- 半径：L5 村+乡镇锚点 0.015°；L5 村回退区县及以上 0.05°；L4 乡镇回退 0.08°；L3/L2/L1 兜底 0.08°。
- 落位：同锚点组内按代码排序、角度均分；半径 `radius×(0.6+0.4×hash)`，hash = `code|name` MD5 前 8 位归一；经度半径按纬度余弦修正；六入 6 位小数。
- none-anchor（全链无锚点，6,182 条）：包围盒 lng 73.0–136.0 / lat 17.0–54.0 内双哈希网格占位，note 明示不可用于定位。
- 覆盖机制：索引构建期全量重建；权威坐标回填后，对应行自动移出 `derived_index.tsv`、进入 `grid_index.tsv`，不保留旧推导行。

## 三、下一轮工作面（按优先级）

1. **高等级推导补真源（596 条，最优先）**：清单 `data_scripts/_cache/coord-derived-highlevel.tsv`（L1 1 + L2 20 + L3 575）。等级高、数量少，优先接权威源；录取回权威后即从 derived 索引移出。
2. **多候选冲突第二源交叉复核（8,714 条）**：明细 `coord_unresolved.tsv`；引入第二 WGS-84 源后按省+父+名消歧，唯一命中再填。
3. **NGA GNS 直连镜像恢复**：主站 `geonames.nga.mil` 本轮仍 502、FTP DNS 不通、Archive 超时；待官方镜像可达后直连 China.zip（209MB）重跑预处理，扩 L4/L5 权威覆盖。
4. **GeoNames 中文别名展开（可选增强）**：主表 f[3] 行内别名已抽最长 CJK；如需简称/旧名唯一命中，在 prep 侧把每条全部 CJK 别名展开为可匹配名，走既有省+父+名唯一规则；全球 `alternateNamesV2.zip` 205MB 不入包。
5. **港澳台代码补齐（R4 遗留）**：71/81/82 待权威名录补官方代码与坐标；`HK-MO-TW.json` 仅名称参考，不得据此造主键。
6. **none-anchor 占位（6,182 条）**：明细由 `derived_index.tsv` 按 `derivedLevel=none-anchor` 过滤；这些点仅作身份挂接，禁止用于定位，后续随上级锚点补全而替换。

## 四、沿用规则（必须遵守）

- 主键：modern 国内 = 官方区划代码（字符串、保前导零）；世界层 = ISO alpha-2 + GeoNames id；historical = 契约 id，三层不混。
- 坐标纪律：权威依据才填 tier 2；推导必须显式 low/tier3/note；禁止上级驻地/质心/邻近点/古地名坐标冒充下级或空缺点位。
- 许可红线：BD-09 / GCJ-02 偏移源不收；GPL / AGPL / ODbL 不收；只收 MIT/Apache/CC0/CC BY/政府公开且 WGS-84（或可无损换算）。
- 脚本纯标准库、幂等、带 `--check`；不写 git；不跑本地编译（gradle/javac/kotlinc 均禁）。
- 体量：L5 明文约 1.48 亿字节走分片；流式写盘，不一次性拼大字符串；本机 4GB 内存。

## 五、已知坑（避坑）

1. **代理大文件易断**：大转储走断点续传循环 + `zipfile.testzip()`；截断件不入索引；`git clone --depth 1` 是绕单文件上限的备选。
2. **GeoNames 县以下层级编码基本缺失**：乡镇/村三元匹配无法核验父级，不为此放宽三元规则；同名 ADM 行与驻地 PPL 行双候选严格留空。
3. **边界省份推导点**：新疆最西、海南最南、黑龙江最北落位要钳进中国包围盒；闸门外推计数为 0。
4. **JSON 单行无换行**：条数以 `json.load` 后 `len()` 为准，别信 `wc -l`。
5. **代码别转数值**：前导零保留；排序/去重/前缀都在字符串层做。
6. **生成物冲突先重跑**：`grid_index.tsv` / `derived_index.tsv` / 分片 / `_index.json` 都是脚本投影，手 merge 等于拼两份不一致投影；冲突时重跑 `--update`。

## 六、关键路径速查

- 构建脚本：`data_scripts/build-place-modern.py`
- 坐标预处理：`data_scripts/prep-place-coords.py`
- 本轮报告：`docs/数据-地名坐标收口-20261202.md`
- modern 产物：`app/src/main/assets/map/modern/`
- 高等级推导清单：`data_scripts/_cache/coord-derived-highlevel.tsv`
- 公开子集：`luowen-data/data/geo/`
- 坐标快照：`data_scripts/_cache/geonames-cn-20261202/`、`gns-derived-20261202/`

## 交接前置：下一轮仍是数据优先

1. 数据优先，不加界面：界面是数据下游，数据没到位就做出的界面是要返工的假货。
2. 缺口穷举顺序：主源直连 → 镜像/CDN → `git clone --depth 1` → 分片分卷 → 同类 PD/CC 源（NGA GNS、Natural Earth、GeoNames、DBpedia 镜像、政府公开信息）→ 公版原文结构化抽取 → 上位确定性推导（标 DERIVED/low/写清方法与误差，不冒充实测）。
3. 未解三要素进留痕：每条未解带 `triedSources / nextSources / retryPolicy`；只写「待考」二字算未交付。
4. 权威覆盖闭环：推导点是临时占位，一旦录取回权威坐标必须覆盖并同步移出 derived 索引；不保留双份坐标。

> 用户原话：「缺数据就找数据想办法，凭什么标待考留给用户」；同时「每种边界必须有迂回方案，不允许空白态或崩溃」。本轮口径：真源优先，拿不到就分层确定性推导并明确标记，可被权威值覆盖。
