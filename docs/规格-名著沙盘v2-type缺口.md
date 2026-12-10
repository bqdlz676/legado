# 名著沙盘 v2 · type 缺口裁决（N-021）

> 输入：`docs/研究-名著沙盘-场景类型扩编提案.md`（193 行，已通读）、`docs/研究-名著沙盘-三部地点表.md`（17 条待裁）、`docs/验收-选型-四大名著沙盘.md` §九.8。
> 输出：17 条逐条裁决 + 沙盘侧 type 白名单定版 + 进 D16 的路径与条件。**本文不改任何 `.kt`**。

## 一、先分清两个 type 平面（这一节决定后面全部裁决）

反馈指出的问题成立：§九.8 要求「type 缺口前置裁决」，§九.1 又要求「新开域不进壳」。二者看似打架，是因为混用了两个不同的 type：

| 平面 | 归谁 | 作用 | 改它的代价 |
|---|---|---|---|
| **沙盘渲染 type**（`assets/sandbox/*.json` 的 `places[].type`） | 本线（20 棒） | 只决定画什么体块、挂哪个图标、标签走什么密度 | 改一个字符串常量，零 D16 影响 |
| **ArtifactSchema.types**（`help/artifact/ArtifactSchema.kt`） | D16 / 主控 | 决定实体在阅读页以什么卡片呈现、消费方怎么分支 | 动白名单要跑 g65 四处消费方扫描，动类别要用户拍板 |

裁决：**沙盘自己那层 type 由本文件定版，不等 D16**；只有当地点要作为 artifact 卡片落到阅读页（而不是沙盘内部体块）时，才需要 D16 扩 type。这样既满足「缺口前置」，又不违反「不进壳」。

## 二、17 条逐条裁决

裁决只允许四个出口：`既有八类之一` / `沙盘新增 garden|water` / `other（兜底，保点不保形）` / `改归 place 平面不入沙盘 type`。

| # | 条目（书 · 名） | 提案建议 | 我的裁决 | 理由（含二阶影响） |
|---|---|---|---|---|
| 1 | 三国 · 虎牢关 | landscape `pass` | `other` + tag `关隘` | 关隘不是建筑，画成体块会误导；保点、靠 tag 与图标缺口位区分。新增 `pass` 只为一个语义，白名单膨胀的维护成本大于收益 |
| 2 | 三国 · 官渡 | landscape `battlefield` | `other` + tag `战场` | 同上；战场是**事件**的空间，事件已由 `events[]` 表达，地点只需坐标锚 |
| 3 | 三国 · 赤壁 | landscape `battlefield` | `other` + tag `战场`+`水战` | 同上；水战语义靠 tag，不靠 type |
| 4 | 三国 · 长坂坡 | landscape `battlefield` | `other` + tag `战场` | 同上 |
| 5 | 三国 · 五丈原 | landscape `battlefield` | `other` + tag `战场` | 同上 |
| 6 | 三国 · 隆中草庐 | architecture `yard` | `academy` + tag `草庐` | 草庐在演义里功能就是诸葛亮讲学论政之处，落 `academy`（书院/学舍）比新造 `yard` 更贴功能、且零扩编 |
| 7 | 西游 · 高老庄 | architecture `village` | `other` + tag `村落` | 庄户不是殿宇也不是园圃；同 1 的膨胀理由 |
| 8 | 西游 · 女儿国 | place 分流 | 不入 architecture，`palace` | 国度以都城为代表物，落 `palace` 最少歧义 |
| 9 | 西游 · 车迟国 | place 分流 | 不入 architecture，`palace` | 同上 |
| 10 | 西游 · 东海龙宫 | architecture `water_palace` | `palace` + tag `水府` | 龙宫形制本就是殿宇，只是在水下；新增 `water_palace` 属于「为一个例子造一类」 |
| 11 | 西游 · 蟠桃园 | architecture `garden` | **`garden`** | 真缺口：园圃需要独立的画法（开阔、树阵、无围合主殿），与院落体块完全不同 |
| 12 | 水浒 · 忠义堂 | architecture `court` | `pavilion` + tag `厅堂` | 忠义堂是聚义厅堂，形制介于亭榭与殿宇之间；落 `pavilion` 保留开敞感，避免抬成 `palace`（提案自己也警告「把低规制实体抬成殿宇」） |
| 13 | 水浒 · 祝家庄 | architecture `fort` | `other` + tag `庄寨` | 防御据点不是殿宇；同 1 |
| 14 | 水浒 · 快活林 | architecture `market` | `other` + tag `市井` | 经营性市井无建筑主体，标点即可 |
| 15 | 水浒 · 野猪林 | landscape `forest` | `other` + tag `林莽` | 林地是地形属性，应走地形补丁（`patchRef` 的植被层），不是建筑 type |
| 16 | 水浒 · 沧州牢城 | architecture `fort` | `other` + tag `营寨` | 同 13 |
| 17 | 水浒 · 清风寨 | architecture `fort` | `other` + tag `营寨` | 同 13 |
| 附 | 三国 · 汜水关（未标待裁） | 同虎牢关 | `other` + tag `关隘` | 与 1 一致；与虎牢关是否同一实体交数据侧核，不影响 type |
| 附 | 水浒 · 鸳鸯楼（未标待裁） | `palace`/`yard` | `palace` + tag `府第` | 张都监府第，官署府邸，落 `palace` |

裁决统计：`garden` 1 条（蟠桃园）；`academy` 1 条（隆中草庐）；`pavilion` 1 条（忠义堂）；`palace` 4 条（女儿国、车迟国、东海龙宫、鸳鸯楼）；`other` 12 条（全部带语义 tag）。**零新增 type（除已定的 garden/water）、零类别变动、零 `.kt` 改动。**

## 三、沙盘侧 type 白名单定版（11 项）

| type | 画法 | 图标 | 备注 |
|---|---|---|---|
| `temple` | 佛寺式院落 + 塔刹 | `ic_place_temple` | 既有 |
| `daoist` | 道观 + 山门 | `ic_place_daoist` | 既有 |
| `tower` | 高台楼阁 | `ic_place_tower` | 既有 |
| `palace` | 主殿 + 庑房 | `ic_place_palace` | 既有；水府/府第靠 tag 区分 |
| `pavilion` | 开敞亭榭 | `ic_place_pavilion` | 既有；厅堂靠 tag |
| `bridge` | 拱桥/廊桥 | `ic_place_bridge` | 既有 |
| `tomb` | 封土 + 石碑 | `ic_place_tomb` | 既有 |
| `academy` | 讲堂 + 院墙 | `ic_place_academy` | 既有；草庐靠 tag |
| `garden` | 开阔园圃（树阵 + 曲径，无主殿） | `ic_place_garden`（补画位） | v2 新增 |
| `water` | 水体面（非体块） | `ic_place_water`（补画位） | v2 新增；`RiverLine` 走几何，见 §四 |
| `other` | 单点 + 地面标记 | `ic_place_other`（补画位） | 兜底；12 条落此 |

## 四、`water` 与 `RiverLine` 的关系（回答 N-003 遗留问题）

- `type=water` 只表示「此处是水体」，**几何**另有字段：`places[].geometry`（可选，`{kind:"polygon"|"polyline", pts:[[x,y],...]}`）。
- 无 `geometry` 时按「圆点 + 水波纹」画，不空白。
- 为什么不把几何塞进 tag：tag 是字符串数组，塞坐标会变成不可校的字符串数学。
- 该字段是本文件新定，需回填进 `docs/规格-名著沙盘v2-骨架schema.md`（已列入下一批）。

## 五、若将来必须进 D16 的路径（不擅自做，写清条件）

触发条件：地点要作为 artifact 卡片出现在阅读页（`OpenArtifact` 结果），而非沙盘内体块。

流程（提案 §2.1 口径，我照抄不改）：
1. 只在 `ArtifactSchema.ARCHITECTURE.types` 字符串列表内追加，**不动表名、不动 `ArtifactCategory` 十八类、不新增 sealed Action**。
2. 建议取值（按优先级）：`garden`（已定）> `yard` > `court` > `fort` > `market` > `village` > `pass` > `battlefield` > `forest`。
3. 提交前跑 `data_scripts/check-member-consumers.py` 四处消费方扫描：`EmptyEntityProvider.categoryForType` 分支 / Registry 登记 / Slots 槽位 / SeedTable 分组。
4. 任一消费方需要新分支 → 该 type 不进本批，退回 `other` + tag。

## 六、为什么坚决不新增第 19 类

- 第 19 类要用户拍板（提案 §一冻结口径），本线无权。
- 沙盘是**读数据**的一侧，不是**定实体类别**的一侧；为渲染方便去改全局实体分类，是把局部需求写进全局契约，二阶影响是每个消费方都要为新类别加分支。
- 用 tag 承载语义（关隘/战场/市井/水府）成本为零，且 tag 不参与枚举分支，不会漏处理。
