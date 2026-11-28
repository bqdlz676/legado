# 裁决 · N-020 deity 字段类型口径（tier 类型 / duty-body 分工 / system wire）

> 性质：只读裁决建议。本单不改代码、不改规格 / 候选 A/B、不改登记册 / 队列 / 锚点卡 / 冻结口径，不编译、不 git 写。
> 裁决对象：D16 名物库第 18 类拟议条目 `deity` 中两处未定口径——①`tier` 复用仓内哪一套类型；②`duty` 与 `body` 如何分工；附带裁 `system` 枚举 wire 口径。
> 前置核查：`docs/核查-N020-deity字段兼容.md`（字段兼容与接线点实测，本单不重复其全量清单，只裁分叉口径）。
> 被裁规格：`docs/落文-规格切片/切片-27-国学宇宙观层.md:636`–`docs/落文-规格切片/切片-27-国学宇宙观层.md:651`（§8.3）；`docs/规格设计-N020-候选A.md:916`–`docs/规格设计-N020-候选A.md:929`（卷九 §三）；`docs/规格设计-N020-候选A.md:771`（C-31 断言）。
> 取证方式：仓内全路径 + 行号锚点，行号均经 `sed -n` 逐条验非空；未编译、未跑测试。最终拍板归选型 / 拍板代理，本单只给裁决建议与反例审查。

## 一、结论摘要

1. **`tier` 裁决：挂 `ConfidenceTier` 枚举（非空，默认 `ConfidenceTier.L3`）**，复用 `app/src/main/java/io/legado/app/help/person/PersonTier.kt:19` 定义，对齐 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57` 既有写法；禁止 `String?`、禁止 `Int?`。若接线单把 deity 专属字段一律做成可空扩展形参，兜底退为 `ConfidenceTier? = null`，类型族仍锁死在 `ConfidenceTier`。
2. **`duty` / `body` 裁决：方案甲——`duty` 独立结构化字段，`body` 回归十七类共用气泡槽位（引文 / 语境短述，可空）**；职司只写进 `duty`，不与 `body` 双写。`headline` 放体系 + 名号，`detail` 留详文。
3. **`system` 裁决：新建 `DeitySystem` 枚举必须带显式 `wire: String`**，wire 钉死小写四值 `state_cult / myth / taoist / folk`；裸枚举不加 wire 会在未来落库时产出常量名，与 C-31 逐字断言不符。
4. **接线单硬约束共 5 条**（见第五节）：类型、默认值、序列化、查询、C/D 空骨架各一条。

## 二、`tier` 类型裁决

### 2.1 仓内实测：tier 字段分属两条语义轴、四个类型族

前置核查单记「三套类型」（枚举 / String / Int）。本次逐处读使用点后补全：仓内 `tier` 实为**两条语义轴**——置信分层轴（来源桶 + 能否默认命中）与地理精度轴（坐标层级），每条轴各有枚举与裸值两种编码。

| 族 | 类型 | 锚点（全路径 + 行号） | 语义轴 | 取值 / 默认 | 与 deity 的关系 |
|---|---|---|---|---|---|
| 置信轴 · 强类型枚举 | `ConfidenceTier` | `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57`；定义 `app/src/main/java/io/legado/app/help/person/PersonTier.kt:19`；同型使用 `app/src/main/java/io/legado/app/help/person/PersonDupRow.kt:17` | 置信分层：来源桶 + 能否默认命中 | `L1` / `L2` / `L3`，默认 `ConfidenceTier.L3`（`app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57`） | **同轴，候选** |
| 置信轴 · 契约层 String 副本 | `String` | `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:119` | 同一置信轴的 DTO wire 副本；排序见 `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractResolver.kt:65` | 字面值 `"L1"` / `"L2"` / `"L3"`；兜底未命中条 `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractResolver.kt:54` 写 `"L3"` | 同轴但丢类型，次选 |
| 地理精度轴 · Int 族 | `Int` / `Int?` | `app/src/main/java/io/legado/app/help/PlaceGeo.kt:46`（`Int = 3`）；`app/src/main/java/io/legado/app/help/NameResolver.kt:25`（`Int?`）；`app/src/main/java/io/legado/app/help/PlaceTimeDict.kt:35`；`app/src/main/java/io/legado/app/help/chrono/ChronoPlaces.kt:28`；`app/src/main/java/io/legado/app/help/chrono/ContextAnchor.kt:73` | 地理精度：1 遗址实测 / 2 考证坐标 / 3 文献推定 | Int 档位，`app/src/main/java/io/legado/app/help/PlaceGeo.kt:46` 默认 3 | 错轴，排除 |
| 地理精度轴 · 强类型枚举 | `PlaceTier` | `app/src/main/java/io/legado/app/help/place/PlaceGeo.kt:18`；`app/src/main/java/io/legado/app/help/place/PlaceModels.kt:177`；`app/src/main/java/io/legado/app/help/place/PlaceModels.kt:235`；枚举定义 `app/src/main/java/io/legado/app/help/place/PlaceModels.kt:42` | 同上地理精度轴的新地名层枚举封装 | `T1_SITE` 等，内嵌 `level: Int` | 错轴，排除 |

### 2.2 三选一对比（裁决口径）

| 对比项 | `ConfidenceTier`（枚举） | `String?`（契约副本口径） | `Int?`（地理精度口径） |
|---|---|---|---|
| 语义是否同轴 | 同轴：规格 `docs/落文-规格切片/切片-27-国学宇宙观层.md:647`「复用既有 L1/L2/L3 置信分层与校核口径，不另造可靠性模型」 | 同轴：注释明写「与人物分层口径一致」（`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:115`–`119` 段） | 错轴：Int 档位是坐标实测 / 考证 / 推定，神祇无坐标精度概念 |
| 类型安全 | 编译期拦截异写；枚举成员 `canDefault` 可直接调用（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:22`） | 裸字符串可写入 `"l1"` / `"L4"` / `"核心"`，编译期不拦；排序 `when` 兜底 `else -> 2`（`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractResolver.kt:70` 段），脏值静默落 L3 位 | Int 数字无语义自描述；1/2/3 在两地各自指代不同档位，混读无编译提示 |
| 既有消费链复用 | `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:90` `tierOf`、`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:96` `countByTier`、`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:270` `canDefault` 默认命中闸、`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:293` `tierRank` 全是枚举签名 | 跨层合并须手写枚举 ↔ String 映射；`countByTier(tier: ConfidenceTier)` 不收 String | 既有人员链全部不可套用；`tierRank` 的枚举 `when` 分支对 Int 不成立 |
| 默认兜底口径 | 无置信按 `L3` 兜底：`app/src/main/java/io/legado/app/help/person/PersonTier.kt:34`–`39` `fromConfidence` 末支 `else -> L3`；与 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57` 默认 `L3` 一致 | 无枚举兜底谓词；未知值只能在比较处静默降级 | 无对应兜底规则；L3 孤证存疑会被读成 Tier3 文献推定 |
| 序列化现状 | 当前 artifact 层无 JSON / DB 持久化代码（核查 §2.4），内存枚举零成本；枚举已带 `wire: String`（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:20`，`L1`/`L2`/`L3` 字面值 `app/src/main/java/io/legado/app/help/person/PersonTier.kt:24`–`26`） | 本身就是 wire 形态，但字面值无枚举约束 | Int 落库无档位字典可对 |

### 2.3 裁决结论与理由

**`tier: ConfidenceTier = ConfidenceTier.L3`**（非空枚举，默认孤证兜底层）。

理由逐条：

1. **规格语义锁死置信轴。** 切片 `docs/落文-规格切片/切片-27-国学宇宙观层.md:647` 明写「复用既有 L1/L2/L3 置信分层」，`ConfidenceTier` 的分层定义（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:19`–`26`：L1 手校核心 / L2 多源核验 / L3 孤证存疑）与该口径一一对应；地理精度族无论 Int 还是 `PlaceTier` 都是坐标层级，与「来源可靠性」无关，排除。
2. **既有人员链可直接复用。** 默认命中闸 `it.tier.canDefault`（`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:270`）、计数 `countByTier`（`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:96`）、排序 `tierRank`（`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:293`）均按枚举签名编写；deity 条目接入后可沿用同一套过滤与候选排序逻辑，不另造可靠性模型。
3. **默认值口径与 PersonProfile 对齐。** `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57` 即 `tier: ConfidenceTier = ConfidenceTier.L3`；deity 种子 A/B 组可按来源显式给 L1/L2，C/D 骨架与无置信条目按 L3 兜底，不猜层级。
4. **String 副本是契约 DTO 层的折中，不是域模型口径。** `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:119` 的 String 类型服务于跨层气泡契约解耦；artifact 域数据载体应与 `PersonProfile` 同型存枚举，跨到契约层时再经 `.wire` 映射，避免域内先丢类型。

### 2.4 序列化影响

- **现状：** artifact 层当前无 `kotlinx.serialization` / Gson / `JSONObject` 反序列化代码（核查 §2.4 实测零命中）；种子为纯内存 `Map<String, List<ArtifactEntry>>`（`app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19`），枚举在内存模型内无序列化成本。
- **未来文件源面：** `ConfidenceTier` 已带 `wire: String` 字段（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:20`），`L1`/`L2`/`L3` 字面值见 `app/src/main/java/io/legado/app/help/person/PersonTier.kt:24`–`26`；后续文件源落地时，持久化须显式取 `wire` 列或挂显式序列化器。注意 kotlinx.serialization 默认按枚举常量名序列化，不会自动读 `wire` 字段——此坑与 `ArtifactCategory` 同型，落地时一并处理（见第八节新发现问题 3）。
- **不引入第二套分层：** 不得为 deity 另造 `DeityTier` 枚举；`proofread`（校核与否，`app/src/main/java/io/legado/app/help/person/PersonProfile.kt:58` `Boolean = false`）与 `reviewTag`（三源展示标注，`app/src/main/java/io/legado/app/help/person/PersonProfile.kt:60` `String? = null`）沿用既有两轴分离口径，与 `tier` 各司其职。

### 2.5 与既有 seed 表兼容性 / 默认值

- 既有 60 处种子构造点 + 1 处测试助手构造点（核查 §2.3 实测 61 点）均不传 `tier`；新形参带默认 `ConfidenceTier.L3` 后旧点零改动编译通过。
- 种子表当前无 deity 条目组；A/B 组库内可回源条目按实据给层，C/D 骨架条目落 L3，不把「待回源」条目抬进 L1/L2 默认命中池。
- 可空兜底口径：若接线单架构要求 deity 专属形参全部可空，则字段写 `ConfidenceTier? = null`；此时消费侧调用 `canDefault` 前必须判空，禁止裸调（反例见第六节反例 3）。

## 三、`duty` 与 `body` 分工裁决

### 3.1 `body` 现有语义实测（已被占用）

- `body` 是 `ArtifactEntry` 十七类共用槽位：`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:33` 注释「气泡内一句话 / 两到三行解释」；同数据类 `headline`（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:32`）为一行摘要，`detail`（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:34`）为半屏 Sheet 完整内容。
- 种子实例口径：草木条目 `body` 写典籍引文 / 语境句（`app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:26` 桃条 `body = "《诗经·周南·桃夭》：「桃之夭夭，灼灼其华。」"`），`detail` 才放合成释义。即 `body` 的既有语义是「气泡次行文案」，不是某一类专属的职司槽。
- 规格内部重叠：`docs/落文-规格切片/切片-27-国学宇宙观层.md:639` 一句之内写「`duty: String`——职司一句话；headline 放体系 + 名号，body 放职司一句」；候选 A 同文 `docs/规格设计-N020-候选A.md:917`。同一句职司落两个字段，存在双写漂移风险（核查 §2.2 第 2 条、H 节新发现问题 4）。

### 3.2 三方案对比

| 对比项 | 方案甲：`duty` 独立字段，`body` 留空 / 短述 | 方案乙：不设 `duty`，职司并入 `body` | 方案丙：`duty` 仅筛选索引，`body` 用于展示 |
|---|---|---|---|
| 字段结构 | `duty` 结构化职司一句；`body` 回归共用槽位（引文 / 语境，可空）；`detail` 详文 | 砍 `duty`，职司写进 `body` | 双字段并存：`duty` 存索引副本，`body` 存展示副本 |
| 共用槽位口径 | `body` 维持十七类一致语义，deity 不改义 | `body` 在 deity 类被改义为「职司」，与草木 / 鸟兽引文口径分叉 | `body` 仍被改义，且与 `duty` 内容重复 |
| 结构化取用 | 职司是独立键，后续检索 / 筛选 / 卡面职司行可直接读 `duty` | 职司混在自由文案里，只能全文匹配，无法按键取用 | 索引与展示分离，但同一句存两处 |
| 文案漂移 | 两槽内容不同（职司 vs 引文），无重复可漂 | 单一槽位无内部漂移，但牺牲结构化 | 改一处漏一处，两槽文案必然漂移 |
| 种子体积 | `duty` 一句 + `body` 引文一句，不重复 | 最省（少一个字段） | 最费（职司句存两份） |
| 规格一致性 | 规格已列 `duty` 为新增字段（`docs/规格设计-N020-候选A.md:1100` 摘要行在列）；本方案保留字段、只裁分工 | 砍字段属规格变更，须回选型 / 拍板代理改规格与摘要行 | 规格未要求索引 / 展示双副本 |
| 现存消费点 | 卡面职司行；未来职司检索键 | 无结构化消费点 | 当前道相筛神闭环 C-33 只按五行 / 方位 / 月令筛（`docs/规格设计-N020-候选A.md` C-33 段），`duty` 无现存筛选消费点 |

### 3.3 裁决选择：方案甲

**`duty: String = ""` 独立承载职司一句；`body` 回归共用气泡槽位，只放典籍引文 / 语境短述，无引文时留空；`headline` 放体系 + 名号；`detail` 留详文。**

分工口径逐条：

- `headline`：体系 + 名号（如「国家祀典 · 社神」），空白由装配层回退到 `name`（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:32` 既有回退口径）。
- `duty`：职司一句，只写所司何事 / 职守（如「平九州、土地之神」），短、固定口径，供卡面职司行与后续结构化检索。
- `body`：典籍引文或语境句；deity 条目无可引句时置空，**禁止把 `duty` 句复制进 `body`**。
- `detail`：半屏 Sheet 详文；本期种子只落摘要口径，全量详文归后续数据片（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:34` 既有口径）。

### 3.4 二阶影响推演

1. **卡面展示：** 四层分工清晰——`headline` 体系名号、`duty` 职司行、`body` 引文次行（可空）、`detail` 详文；空槽不渲染行（对齐 C-30 既有 `readableOrNull` 先例，`docs/规格设计-N020-候选A.md:771` 段 C-30），不出现空行或 `"null"` 串行。
2. **搜索 / 归并：** 别名归并仍走既有 `aliases` 匹配链；职司检索走 `duty` 结构化字段；`body` 仍参与气泡全文案展示，不另起索引。
3. **种子体积：** `duty` 与 `body` 各一句且内容不重复；比方案丙少一份职司副本，比方案乙多一个轻量字符串字段。
4. **C/D 骨架条目：** C/D 7 条 `duty = ""`、`body = ""`、`detail = ""`；`licenseRegistered = false`、`sourceAnchor = null`（C-31 断言 `docs/规格设计-N020-候选A.md:771`），不写职司详文与灵验描述。
5. **三阶风险（跨模块）：** 若后续道相层想按职司反查神祇，方案甲的 `duty` 是现成键；方案乙此时要回头从 `body` 文案里解析职司，方案丙则要先裁决两份副本以哪份为准。方案甲在扩展面上不欠债。
6. **反向自检（假设方案甲错误）：** 反对证据——若一期卡面根本不设独立职司行、`body` 引文位也长期为空，则 `duty` 是无消费点的冗余字段。边界处置：`duty` 默认 `""`，空串不渲染；即便一期不展示，结构化键保留给二期检索，不构成兼容债。此反例不推翻方案甲。

## 四、`system` 枚举 wire 裁决

### 4.1 是否必须带 `wire: String`

**必须带。** 依据：

1. **断言口径：** C-31 要求每条 `system` 取值 `state_cult / myth / taoist / folk`（`docs/规格设计-N020-候选A.md:771`）；四体系为首要分组维度，规格明写「不用自由字符串防同类异写」（`docs/落文-规格切片/切片-27-国学宇宙观层.md:638` 段）。
2. **既有枚举范式：** 仓内枚举均显式声明 `wire: String` 字面值——`app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:17`–`18`、`app/src/main/java/io/legado/app/help/person/PersonTier.kt:20`、`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:19`–`20`（`Kind` 枚举）。
3. **序列化风险：** 若按裸枚举不加 `wire`，未来文件源经 kotlinx.serialization 落盘时默认产出枚举常量名 `STATE_CULT` 等大写下划线形态，与 C-31 小写 wire 断言逐字比对即红；跨层按 wire 反查也无值可配。当前内存模型虽无持久化代码（核查 §2.4），枚举定义须在一期就把 wire 钉死，不给后续留漂移面。

### 4.2 最小定义样例（仅 Kotlin 声明建议，不落代码文件）

```kotlin
enum class DeitySystem(
    val wire: String,
    val label: String,
) {
    STATE_CULT("state_cult", "国家祀典"),
    MYTH("myth", "上古神话"),
    TAOIST("taoist", "道教神谱"),
    FOLK("folk", "民间神祇");

    companion object {
        /** 按 wire 字面值反查；未知值返回 null，不抛异常（对齐未命中兜底口径）。 */
        fun fromWire(wire: String?): DeitySystem? =
            entries.firstOrNull { it.wire == wire }
    }
}
```

约束：四个常量与切片 `docs/落文-规格切片/切片-27-国学宇宙观层.md:638` 段体系名一一对应；`wire` 只允许上述四个小写字面值；反查失败返 `null` 走兜底，不抛异常。枚举常量名是否入 `ArtifactCategory` 第 18 项归冻结契约闸门 G2/G3，不在本单裁决面内。

## 五、接线单必须遵守的 5 条硬约束

1. **类型约束：** deity `tier` 挂 `ConfidenceTier` 枚举（非空默认 `ConfidenceTier.L3`；可空扩展形参退 `ConfidenceTier? = null`），禁止 `String?`、禁止 `Int?`、禁止另造 `DeityTier`；`system` 挂新建 `DeitySystem` 枚举，禁止自由字符串；`proofread: Boolean = false`、`reviewTag: String? = null` 对齐 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:58` 与 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:60`。
2. **默认值约束：** `ArtifactEntry` 新增形参全部带默认值，保证既有 61 个构造点零改动编译通过（核查 H5）：可空字段默认 `null`，`relations` 默认 `emptyList()`，`proofread / licenseRegistered` 默认 `false`，`duty / originCitation` 默认 `""`，`tier = ConfidenceTier.L3`；`system` 在非 deity 旧调用点不传时取可空 `null` 或枚举默认值，不得替条目猜体系归属。
3. **序列化约束：** 枚举 wire 字面值钉死小写四值 `state_cult / myth / taoist / folk`；未来文件源 / 落库必须取枚举 `wire` 字段，禁止按枚举常量名序列化；一期内存模型不引入 JSON / DB 持久化代码。
4. **查询约束：** 路由仍走既有 `EntityProvider.query(name, type, anchor)`（`app/src/main/java/io/legado/app/help/artifact/EntityProvider.kt:29`）与注册表 `byType` 反查（`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:50`）；tier 过滤与默认命中闸复用 `canDefault` 及既有 `tierRank` 口径，不另造分层；`type = "deity"` 为自由字符串，`ArtifactSchema.isValidType` 非运行时闸门（核查 §三）。
5. **C/D 空骨架约束：** C/D 7 条 `sourceAnchor = null`、`licenseRegistered = false`、`duty = ""`、`body = ""`、`detail = ""`，`tier = ConfidenceTier.L3` 孤证兜底；不写职司详文与灵验描述；空字段不渲染行，不出现 `"null"` 串行或占位神名。

## 六、反例清单（选错导致的具体编译 / 序列化 / 查询问题）

1. **反例 1：`tier` 错挂 `Int?`（地理精度口径）。**
   - 编译：`canDefault` 是 `ConfidenceTier` 枚举成员（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:22`），Int 上无此属性，`tier.canDefault` 编译 `Unresolved reference`；`ConfidenceTier.fromConfidence(...)`（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:34`）返回枚举，赋给 `Int?` 类型不匹配编译红。
   - 语义：L3 孤证存疑被读成 Tier3 文献推定；神祇条目无坐标概念，精度档位无从填起。
   - 查询：`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:293` 的 `tierRank` 是枚举 `when` 分支，套不上 Int；默认命中闸 `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:270` 失效，候选排序无既有规则可依。
2. **反例 2：`tier` 错挂 `String?`（契约副本口径）。**
   - 编译期不拦异写：`"l1"` / `"L4"` / `"核心"` 均可入库；排序侧 `else -> 2` 兜底（`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractResolver.kt:70` 段）使脏值静默落 L3 位，不报错。
   - 跨域合并：`countByTier(tier: ConfidenceTier)`（`app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:96`）不收 String，须手写枚举 ↔ String 映射；漏分支即落 L3 或空指针。
   - 序列化：字面值无枚举约束，未来落库 `"L1"` / `"L1 "` / `"l1"` 漂移无类型层拦截。
3. **反例 3：`tier` 做成可空且默认 `null`，消费侧漏判空。**
   - C/D 骨架条目 `tier = null`，`tier.canDefault` 裸调即空指针；与 `fromConfidence` 无置信按 L3 兜底口径（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:39`）不符。若坚持可空，调用点必须先判空再取 `canDefault`。
4. **反例 4：`duty` / `body` 未裁分工即落地双写。**
   - 种子把同一句职司写进 `duty` 与 `body`；后续改职司只改一处，卡面两槽文案漂移；检索键（`duty`）与展示文案（`body`）口径分叉，核对时无法判断哪份为准。
5. **反例 5：`DeitySystem` 裸枚举不加 `wire`。**
   - 未来文件源经 kotlinx 落盘产出 `STATE_CULT` 常量名，C-31 断言 `state_cult`（`docs/规格设计-N020-候选A.md:771`）逐字比对红；`fromWire` 反查无小写值可配，四体系分组统计失配。
6. **反例 6：`system` 用自由字符串替代枚举。**
   - 同类异写 `stateCult` / `祀典` / `StateCult` 进入种子，编译期无拦截；四体系分组计数与筛神键按字面值匹配时漏配，且事后无法区分异写与新体系。

## 七、未验证项

1. **未来文件源 / JSON 加载器：** 仓内当前无 artifact 种子文件加载实现，枚举序列化、可空字段持久化的真实行为未实测；待数据片落地后补核（核查 §七.1）。
2. **`duty` 的道相消费点：** 一期 C-33 正向筛神闭环只按五行 / 方位 / 月令月筛（`docs/规格设计-N020-候选A.md` C-33 段），是否存在按职司反查神祇的后续入口未拍板；本单按「保留结构化键」预留。
3. **人物库持久化层：** `PersonProfile` 是否经 `AppearanceRecord` 等表落库、`tier` 枚举在 DB 层如何存储，本单未核；artifact 层当前无持久化代码。
4. **候选 B 口径：** 本单只核候选 A 与切片 27，未与 `docs/规格设计-N020-候选B.md` 逐字段比对。
5. **枚举入册闸门：** `DeitySystem` 常量命名、类别 wire 名是否进 `ArtifactCategory` 第 18 项，归冻结契约闸门 G2/G3；本单只裁字段类型与 wire 口径。
6. **真机观感与 Sheet 可达性：** 神仙卡布局、反跳定位、候选列表实机表现归后续 L3 真机验收；详情 Sheet 宿主未接前 deity chip 置灰（核查 H9）。

## 八、新发现问题

1. **仓内 `tier` 实为两轴四族，核查单「三套类型」清单不全：** 地理精度轴除 Int 五处外，另有 `PlaceTier` 枚举族（`app/src/main/java/io/legado/app/help/place/PlaceGeo.kt:18`、`app/src/main/java/io/legado/app/help/place/PlaceModels.kt:177`、`app/src/main/java/io/legado/app/help/place/PlaceModels.kt:235`、定义 `app/src/main/java/io/legado/app/help/place/PlaceModels.kt:42`）；置信轴另有契约层 String 副本一族。处置状态：已闭环（本单第二节补全清单；接线单按置信轴选 `ConfidenceTier`，不借用地理精度族任何一族）。
2. **`ContextAnchor.Candidate.tier` 槽位被复用为偏好排位档：** `app/src/main/java/io/legado/app/help/bubble/PersonProvider.kt:145` 按 `preferred` 写 `1 / 0`，与该槽坐标层级 1 实测 / 2 考证 / 3 推定语义混置（槽位定义 `app/src/main/java/io/legado/app/help/chrono/ContextAnchor.kt:73`）。处置状态：已入队（归地名 / 契约层后续清理；deity 不向该槽写 tier 值）。
3. **`ConfidenceTier.wire` 字段存在但仓内无序列化器消费：** 未来 kotlinx 落盘默认按枚举常量名序列化，`wire` 不会自动生效；当前内存模型无此问题，文件源落地前属未实现面。处置状态：待裁（文件源落地时补显式序列化器或 wire 列；本单不实现）。
4. **候选 A 摘要行字段清单漏列四个筛神键：** `docs/规格设计-N020-候选A.md:1100` 未列 `wuxing / direction / yueLingMonth / guardianStar`，与详列 `docs/规格设计-N020-候选A.md:926`–`929` 及切片 `docs/落文-规格切片/切片-27-国学宇宙观层.md:648`–`651` 不符（核查 H8 已记）。处置状态：待裁（以切片详列为准回填摘要；接线单不得按摘要行裁字段）。
5. **置信轴跨层缺集中映射函数：** 域内枚举 `ConfidenceTier` 与契约层 String `"L1" / "L2" / "L3"` 并存（`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:119`、`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractResolver.kt:54`），跨层转换靠各调用点手写，无集中映射出口。处置状态：已入队（deity 域内先存枚举；跨到 Candidate 契约层时经 `.wire` 映射，集中函数归后续契约层整理单）。
