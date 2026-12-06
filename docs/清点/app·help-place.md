# app / help/place 类清单（机检）

类 14 个，跨文件 6 个，其中简单类名在他处另有同名 4 个。

- `PlaceDict` object，`help/place/PlaceDict.kt:12`，文件 48 行 ⚠同名2处 —— 模块 D3 · 地名 Provider 对外门面（冻结契约，下游 C1 时空锚定  C2 气泡解析按此对接）。 冻结 API（签名不许改）：
- `PlaceDirectory` internal object，`help/place/PlaceDirectory.kt:18`，文件 205 行 —— 地名目录：两表索引 + 同名消歧 + 种子数据 + 外部（CHGIS 资产）注册扩展点。 职责边界（模块 D3）： - 只做「名称 → 候选
- `PlaceGeo` data class，`help/place/PlaceGeo.kt:15`，文件 55 行 ⚠同名2处 —— 地名坐标  色块  投影信息（切片-05 §「点面分离」「Tier3 只画色块，绝不画点」）。 冻结对外 API：[of] 按 [Place
- `PlaceLayer` data class，`help/place/PlaceLayers.kt:15`，文件 56 行 —— 18 套朝代图层（切片-05 §「扩到 18 套」表格，年代区间与核心变化逐字照抄）。 注意：部分图层年代相互交叠（如西晋 265~316 
- `PlaceLayers` object，`help/place/PlaceLayers.kt:27`，文件 56 行 —— 18 套图层的内置目录。区间数值与切片-05 表格逐字一致，改动前先回原文核对。 *
- `PlaceChannel` enum class，`help/place/PlaceModels.kt:24`，文件 254 行 —— 学术渠道（三源交叉打分用）。与切片-05 所列三类来源一一对应， [REFERENCE] 为今址参考层，独立成层、不参与三源打分。
- `PlaceTier` enum class，`help/place/PlaceModels.kt:42`，文件 254 行 ⚠同名2处 —— Tier 分层铁律：Tier3 文献推定只画色块，绝不画点—— 不允许把「大概在某县」伪装成「精确到百米」。
- `PlaceSource` sealed class，`help/place/PlaceModels.kt:63`，文件 254 行 —— 出处标注（切片-02 §升格段「数据可信 = 命」：宁可 5000 条有出处，不要 9 万条没来路）。 本类型为冻结契约的一部分：新增来源种
- `PlaceConfidence` enum class，`help/place/PlaceModels.kt:99`，文件 254 行 —— 置信度口径（切片-05 + 模块契约 §时空锚定）： - 33 = high，默认命中； - 23 = medium，标「待校」，可进默认；
- `PlaceKind` enum class，`help/place/PlaceModels.kt:137`，文件 254 行 —— 点  面几何类型：'P' 点（城关隘渡口），'A' 面（诸侯国郡府县）。 *
- `PlaceEntity` data class，`help/place/PlaceModels.kt:171`，文件 254 行 —— `place` 表行：稳定时空实体。 @param placeId 稳定主键；CHGIS 记录透传其 place ID，内置种子用 `see
- `PlaceNameRow` data class，`help/place/PlaceModels.kt:215`，文件 254 行 —— `place_name` 表行：名称快照。同一实体在不同年代换名，每行自带起止年份与出处， 消歧时先按年代选快照，再回到实体取坐标。 @pa
- `PlaceEntry` data class，`help/place/PlaceModels.kt:230`，文件 254 行 ⚠同名3处 —— 地名候选条目（`find` 返回的扁平视图：实体字段 + 命中的名称快照合并）。 冻结对外契约：`PlaceEntry(placeId, n
- `PlaceSeedData` internal object，`help/place/PlaceSeedData.kt:16`，文件 371 行 —— 内置种子地名（模块 D3）。 为什么只放少量种子：规格 §升格段「宁可 5000 条有出处，不要 9 万条没来路」。 全量 CHGIS 矢量
