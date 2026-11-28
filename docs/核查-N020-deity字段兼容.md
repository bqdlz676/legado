# 核查 · N-020 deity 实体字段与 D16 名物库现有代码兼容核查

> 性质：只读核查。本单未改任何代码、规格、登记册、队列、锚点卡；未编译；未做任何 git 写操作。
> 核查对象：拟在 D16 名物库新增第 18 类 `deity` 的实体字段，与仓内 `app/src/main/java/io/legado/app/help/artifact/` 现有代码的真实兼容性。
> 字段来源：`docs/落文-规格切片/切片-27-国学宇宙观层.md:634`–`docs/落文-规格切片/切片-27-国学宇宙观层.md:651`（§8.3）；候选 A 原文 `docs/规格设计-N020-候选A.md:916`–`docs/规格设计-N020-候选A.md:929`。
> 边界说明：既有冻结契约预研 `docs/裁决-N020-D16第18类冻结契约.md` 只裁类别冻结面，不裁字段；本单只核字段，不重复裁决类别是否可入枚举。
> 取证方式：仓内全路径 + 行号锚点，行号均经 `sed -n` 逐条验非空；未编译、未跑测试。

## 一、结论摘要

1. **重名冲突：无硬性编译级重名。** 16 个新增字段名在 `ArtifactEntry` 现有 12 个形参（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:29`–`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:40`）中均不重复；仓内跨类同名仅 `parentId`（`app/src/main/java/io/legado/app/model/localBook/EpubToc.kt:8`、`app/src/main/java/io/legado/app/model/localBook/PdfOutline.kt:17`，且类型为 `Int?`，与本单拟用 `String?` 不同），不构成跨类编译冲突。
2. **最大兼容硬点是构造器默认值，不是字段名。** `ArtifactEntry` 现有构造器全部形参无默认值；仓内实测 **61 个构造点**（种子表 60 + 测试助手 1）。新增非空形参若不给默认值，61 处旧调用点全部编译红；可空字段、集合、布尔给默认值后旧点可不改。
3. **规格写的「三处接线」不准确，实测代码接线为六处。** 规格 §8.3 第 6 条（`docs/落文-规格切片/切片-27-国学宇宙观层.md:623`）列 schema、注册表、`EmptyEntityProvider` 三处；实测还漏列：①`ArtifactCategory` 枚举第 18 项；②`ArtifactSlots` 装配登记表追加槽位（第四处代码接线，规格三处与冻结契约 CE6 均未列）；③种子表条目组。
4. **`type="deity"` 在查询层是自由字符串，运行时不会被 schema 拒绝。** `ArtifactSchema.isValidType` 在主代码零调用，仅测试引用；Provider 路由只经过注册表 `byType`，未登记即落未命中兜底。
5. **清点/分流测试硬编码 17、14、15、5 共 7 处断言，追加类别后同单必须更新，否则红。**
6. **字段类型口径有一处分叉待裁：`tier` 在仓内并存三套类型**（`ConfidenceTier` 枚举 / `String` / `Int`），规格称「复用既有 L1/L2/L3 口径」但未指类型；建议复用 `ConfidenceTier`，不可裸造新分层。
7. **不建议另表。** 现有 `EntityProvider`/`SeedSource` 契约全部围绕 `List<ArtifactEntry>` 泛化；另立 deity 表会破坏这条纯 JVM 数据载体链。deity 专属字段以可空扩展形参挂同一数据类即可。

## 二、逐字段核对

### 2.1 复用既有字段（§8.3 第 1 条，`docs/落文-规格切片/切片-27-国学宇宙观层.md:636`）

既有数据类形参见 `app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:29`–`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:40`。

| 复用字段 | 既有类型 / 行号 | 核对结论 | 判定 |
|---|---|---|---|
| `id` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:29` | 同名同型，无冲突；deity id 与 `OpenArtifact.artifactId` 同值（`docs/落文-规格切片/切片-27-国学宇宙观层.md:630`） | 可直接加 |
| `name` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:30` | 同名同型，无冲突 | 可直接加 |
| `type` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:31` | 同名同型；deity 条目 `type="deity"`，与候选 A `docs/规格设计-N020-候选A.md:898`「type 为自由字符串」一致 | 可直接加 |
| `headline` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:32` | 同名同型；规格口径 headline 放体系 + 名号 | 可直接加 |
| `body` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:33` | 同名同型；注意与新增 `duty` 口径重叠（见 2.2 第 2 条），分工待裁 | 可直接加 |
| `detail` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:34` | 同名同型；C/D 骨架条目为空详文口径（`docs/规格设计-N020-候选A.md:771`） | 可直接加 |
| `aliases` | `List<String>`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:35` | 同名同型；别名归并走既有匹配链 `app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:73` | 可直接加 |
| `source` | `String`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:36` | 同名同型；与新增 `originCitation` 分工：`source` 为出处标注，`originCitation` 为公版书名 + 篇卷 | 可直接加 |
| `relatedArtifactIds` | `List<String>`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:38` | 同名同型；帝佐互链、同名异轨挂边用此字段（`docs/落文-规格切片/切片-27-国学宇宙观层.md:739`） | 可直接加 |
| `longitude` | `Double?`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:39` | 神祇不可考置 null，不猜值；可空兼容 | 可直接加 |
| `latitude` | `Double?`，`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:40` | 同上，可空兼容 | 可直接加 |

### 2.2 新增字段（§8.3 第 2 条，`docs/落文-规格切片/切片-27-国学宇宙观层.md:636`–`docs/落文-规格切片/切片-27-国学宇宙观层.md:651`）

| # | 拟增字段 | 规格类型 | 仓内同名 / 同型核查 | 核对结论 | 判定 |
|---|---|---|---|---|---|
| 1 | `system` | `DeitySystem` 枚举（`STATE_CULT/MYTH/TAOIST/FOLK`） | 仓内无 `DeitySystem` 类型（全仓 grep 零命中）；无重名 | 枚举需新建。口径风险：C-31 断言 wire 取值为小写 `state_cult/myth/taoist/folk`（`docs/规格设计-N020-候选A.md:771`）；仓内既有枚举均带显式 `wire: String` 字面值（`app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:18`、`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:20`、`app/src/main/java/io/legado/app/help/person/PersonTier.kt:20`）。若按裸枚举不加 wire，后续落库/序列化会产出 `STATE_CULT` 常量名，与断言字面值不符 | 需改 schema（枚举定义须带 wire 或序列化别名） |
| 2 | `duty` | `String` | 仓内无同名字段；无重名 | 非空 `String`。构造器无默认值（见 2.3），需给默认 `""` 或改调用点。语义提示：规格同时写「body 放职司一句」（`docs/落文-规格切片/切片-27-国学宇宙观层.md:639`），`duty` 与 `body` 职司口径重叠，落地前须裁二者分工，避免双写漂移 | 需改调用点（默认值兜底） |
| 3 | `originCitation` | `String` | 仓内无同名 | 非空 `String`；同 2.3 默认值问题。与既有 `source` 字段分工见 2.1 | 需改调用点（默认值兜底） |
| 4 | `sourceAnchor` | `String?` | 仓内无同名 | 可空，兼容；外部公版条目留 null，以 `licenseRegistered` 区分（`docs/落文-规格切片/切片-27-国学宇宙观层.md:641`） | 可直接加（可空形参带 null 默认值） |
| 5 | `licenseRegistered` | `Boolean` | 仓内无同名 | 非空 `Boolean`；需默认 `false` 对齐骨架池口径（`docs/规格设计-N020-候选A.md:920`）。注意规格写「未登记为 true 的条目不进全量」，字段语义是许可登记闸，不是可靠性分层 | 需改调用点（默认 false） |
| 6 | `parentId` | `String?` | `ArtifactEntry` 内无重名；跨类同名：`app/src/main/java/io/legado/app/model/localBook/EpubToc.kt:8` `parentId: Int?`、`app/src/main/java/io/legado/app/model/localBook/PdfOutline.kt:17` `parentId: Int?` | 跨类不同包、不同类型，不构成编译冲突；可空 `String?` 兼容。借用既有命名时注释须写明本类指向「从属神祇条目 id」（如句芒 → 太皞，`docs/落文-规格切片/切片-27-国学宇宙观层.md:643`），勿与目录树父子节点混读 | 可直接加（可空形参带 null 默认值） |
| 7 | `relations` | `List<String>` | 仓内无同名 | 与既有 `relatedArtifactIds: List<String>`（`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:38`）分工不同：本字段为同列/配祀/从属文字注记，不建图（`docs/落文-规格切片/切片-27-国学宇宙观层.md:644`）；建议默认 `emptyList()`，注释写明与主键挂边字段的边界 | 可直接加（集合默认 emptyList） |
| 8 | `variantNote` | `String?` | 仓内无同名 | 可空，兼容；只列异说不写取舍（`docs/落文-规格切片/切片-27-国学宇宙观层.md:645`） | 可直接加（可空形参带 null 默认值） |
| 9 | `disambiguation` | `String?` | 仓内无同名 | 可空，兼容；同名分立消歧注记（后土/土地/东君，`docs/落文-规格切片/切片-27-国学宇宙观层.md:739`） | 可直接加（可空形参带 null 默认值） |
| 10a | `tier` | 复用 L1/L2/L3 置信分层 | 仓内类型分叉三处：`app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57` `tier: ConfidenceTier`；`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:119` `tier: String`；`app/src/main/java/io/legado/app/help/PlaceGeo.kt:46` `tier: Int = 3`；另 `app/src/main/java/io/legado/app/help/NameResolver.kt:25` `tier: Int?` | 规格未指类型。按「复用既有 L1/L2/L3 口径」应挂 `ConfidenceTier` 枚举（`app/src/main/java/io/legado/app/help/person/PersonTier.kt:19`，L1/L2/L3 见 `:24`–`:26`）或其 wire 字符串；不得另造分层枚举。类型选型属待裁项，接线单须先定类型再落字段 | 需改 schema（类型待裁，建议 ConfidenceTier） |
| 10b | `proofread` | 复用校核口径 | 既有 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:58` `proofread: Boolean = false` | 可直接对齐既有类型 `Boolean`，默认 `false`；口径沿用「confidence 管可靠性、proofread 管校没校过」的两轴分离（`app/src/main/java/io/legado/app/help/person/PersonProfile.kt:33`） | 可直接加（默认 false） |
| 10c | `reviewTag` | 复用三源展示标注 | 既有 `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:60` `reviewTag: String? = null`；标注规则见 `app/src/main/java/io/legado/app/help/person/PersonTier.kt:47`–`app/src/main/java/io/legado/app/help/person/PersonTier.kt:51` | 对齐既有 `String?`，默认 null；null 不标，「待校」/「待考·来源冲突」取值沿用既有口径 | 可直接加（可空形参带 null 默认值） |
| 11 | `wuxing` | `String?` | 仓内无同名 | 可空，兼容；取值木/火/土/金/水，无归属置 null（`docs/落文-规格切片/切片-27-国学宇宙观层.md:648`） | 可直接加（可空形参带 null 默认值） |
| 12 | `direction` | `String?` | 仓内主代码无同名字段；`app/src/main/java/io/legado/app/ui/book/manga/ReadMangaActivity.kt:492` 起为局部变量 `direction: Int`，非类字段，不冲突 | 可空 `String?` 兼容；取值东/南/中/西/北，中央组不造第六锚点（`docs/落文-规格切片/切片-27-国学宇宙观层.md:649`） | 可直接加（可空形参带 null 默认值） |
| 13 | `yueLingMonth` | `String?` | 仓内无同名 | 可空，兼容；月次取值与 T4 月令表同值（`docs/落文-规格切片/切片-27-国学宇宙观层.md:650`） | 可直接加（可空形参带 null 默认值） |
| 14 | `guardianStar` | `String?` | 仓内无同名 | 可空，兼容；只回链既有 astronomy 星宿条目，不新建星宿条目（`docs/落文-规格切片/切片-27-国学宇宙观层.md:651`） | 可直接加（可空形参带 null 默认值） |

### 2.3 构造器调用点与默认值兼容（硬点一）

- 数据类现状：`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:28`–`app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:41`，12 个形参**全部无默认值**。
- 实测构造点：
  - 种子表 `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19`–`app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:560`，`grep -c "ArtifactEntry("` 实测 **60** 处；
  - 测试助手 `app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt:48`–`app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt:55`，1 处 `seedEntry` 构造；
  - 合计 **61** 个构造点。
- Kotlin 兼容规则：data class 新增形参若不给默认值，全部既有调用点必须显式传参，否则编译红。按 2.2 逐条结论：可空字段（`sourceAnchor/parentId/variantNote/disambiguation/reviewTag/wuxing/direction/yueLingMonth/guardianStar`）、集合（`relations`）、布尔（`proofread/licenseRegistered`）均可带默认值使旧点不破坏；两个非空 `String`（`duty/originCitation`）与 `system`、`tier` 必须先定默认取值（空串或枚举默认层），否则 61 处全红。
- 反向核查：仓内不存在第二套 `ArtifactEntry` 构造重载或伴生工厂方法，旧点无法经重载兜底。

### 2.4 序列化 / 枚举承载核查

- 现状：artifact 层无 JSON / XML / 键值反序列化代码；对 `kotlinx.serialization`、`Gson`、`JSONObject` 的 grep 在 `app/src/main/java/io/legado/app/help/artifact/` 零命中。
- 种子为纯内存 Kotlin 映射：`app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19` `entries: Map<String, List<ArtifactEntry>>`；读取接口 `app/src/main/java/io/legado/app/help/artifact/provider/ArtifactSeedSource.kt:18` `entriesFor(registrationId): List<ArtifactEntry>`。
- 注册项虽预留资产路径形参 `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:19`（`assetPath`，形如 `artifact/seed/<id>.json`），但仓内无对应文件加载实现，`app/src/main/assets/` 下亦无 artifact 种子 JSON 文件。
- 结论：**当前内存模型天然承载可空字段与枚举，无既有序列化格式需要兼容**；但未来文件源落地时，`DeitySystem` 枚举的 wire 取值（小写四值）必须在枚举定义或序列化器上钉死，否则落库字面值漂移（见 2.2 第 1 条）。这是未实现面，不是现存硬冲突。

## 三、query 签名与 type 校验实测

- 接口签名：`app/src/main/java/io/legado/app/help/artifact/EntityProvider.kt:29` `fun query(name: String, type: String, anchor: Any?): BubbleContent`。`type` 形参类型为裸 `String`，接口层不做类别校验；注释明确「未知 type 走兜底，不抛异常」（`app/src/main/java/io/legado/app/help/artifact/EntityProvider.kt:23`）。
- 路由实测：`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:49` 经 `ArtifactRegistry.byType(type)` 反查登记；查不到即 `:50` 落未命中兜底壳，不串类。
- schema 校验调用面：`ArtifactSchema.isValidType`（`app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:76`–`app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:78`）在主代码**零调用**，仅被测试 `app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:67`–`app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:71`、`:177`、`:180` 引用。即 `type="deity"` 不会被 schema 表声明在运行时拒绝；schema 表当前是元数据 + 测试清点口径，不是运行时闸门。
- 空实现反查：`app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35`–`app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:53` `categoryForType(type)` 为 `when` 分支，`:53` `else -> null`。补 deity 分支落点：在 `:52` landscape 分支之后、`:53` else 之前加 `"deity" -> ArtifactCategory.<第18项>`（枚举常量名待拍板，闸门 G2/G3）。不补的退化行为：`category=null` → 兜底 kind 退化为 `Kind.WORD`（`app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:48` `category?.fallbackKind ?: Kind.WORD`），类别保真度丢失。
- 既有槽隔离：`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:53` 对 `EXISTING_SLOT` 登记只回兜底壳；deity 走 `ENTITY_PROVIDER` 路由，不触碰人物/地名双轨隔离。

## 四、接线点清单（规格「三处」 vs 实测六处）

规格 §8.3 第 6 条（`docs/落文-规格切片/切片-27-国学宇宙观层.md:623`）自列三处：①`ArtifactSchema` 登 deity 表与四 type；②`ArtifactRegistry.REGISTRATIONS` 追加一条登记；③`EmptyEntityProvider.categoryForType` 补分支。冻结契约 CE6（`docs/裁决-N020-D16第18类冻结契约.md:117`）另把「种子 46 条」列为第四处。

实测完整接线面如下（代码域，不含文档/锚点卡同步）：

| 序 | 接线点 | 全路径 + 行号 | 规格三处是否覆盖 | 漏接后果 |
|---|---|---|---|---|
| W1 | `ArtifactCategory` 枚举追加第 18 项 | `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:16`（枚举体 `:26`–`:77`） | 否（属冻结面，闸门 G2/G3） | 无枚举常量可挂；注册表 `category`、Slots 登记、兜底 kind 均无归属对象 |
| W2 | `ArtifactSchema` 新表 + type 清单 | `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:58`（`NEW_TABLES`）；表结构 `:11`–`:19` | 是（规格第①处） | schema 清点与测试断言不认 deity 表；未来文件源无表名登记 |
| W3 | `ArtifactRegistry.REGISTRATIONS` 追加登记 | `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26`；登记结构 `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:30`–`:41` | 是（规格第②处） | `byType`/`byId` 查不到 deity，Provider 直接落未命中兜底（`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:50`） |
| W4 | `EmptyEntityProvider.categoryForType` 补分支 | `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35`（else 兜底 `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:53`） | 是（规格第③处） | 落 `else -> null`，气泡类别保真退化为 `Kind.WORD` |
| W5 | **`ArtifactSlots.ALL` 追加 deity 槽位（漏列的第四处代码接线）** | `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57`（`ALL` 清单）；映射表 `:197` `byCategory`；实体链 `:200` `entitySlots` | 否；规格三处与冻结契约 CE6 均未列 | 气泡适配层只遍历 `ArtifactSlots.entitySlots`（`app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41`）；漏此条，即使 W1–W4、W6 全接，阅读气泡链也永不查询 deity。另 `app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:20` 双向 size 断言（`byCategory.size == entries.size`），枚举加项而槽位不加项即红 |
| W6 | 种子表 deity 条目组 | `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19`（`entries` 映射）；取数 `:563` `forRegistration` | 否（冻结契约 CE6 列为第四处） | 注册表有登记但 `entriesFor` 返回空列表，命中路径走 `app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:67`–`:70` 空列表兜底 |
| W7 | 清点 / 分流测试断言同单更新 | 见五、硬冲突 H1–H3 | 否（测试面，规格未列） | 追加类别后既有计数断言全红 |

补充核查：主代码不存在对 `ArtifactCategory.entries` 的穷举 `when`（唯一类别反查 `when` 在 `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35`，带 `else -> null`，语法上不强制补分支）；`ArtifactLoadStrategy` 接口按 `ArtifactCategory` 透传（`app/src/main/java/io/legado/app/help/artifact/policy/ArtifactLoadStrategy.kt:39`–`:45`），枚举加项后策略实现无需改签名。

## 五、硬冲突清单

| 编号 | 硬点 | 证据锚点（全路径 + 行号） | 冲突性质 |
|---|---|---|---|
| H1 | 枚举清点硬编码 17 | `app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:26` `assertEquals(17, ArtifactCategory.entries.size)`；`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:18` `assertEquals(17, ArtifactCategory.entries.size)` | 追加第 18 项后断言红 |
| H2 | wire 清单逐字硬编码 17 项 | `app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:36` `assertEquals(expected, ArtifactCategory.WIRES)`（期望清单 `:31`–`:35`）；`app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt:26` `assertEquals(expected, ArtifactRegistry.DISPLAY_NAMES)`（清单 `:20`–`:24`） | 新类别 wire 名须同单进期望清单，否则红；wire 终名待拍板（闸门 G3） |
| H3 | 槽位映射计数硬编码 17 / 14 | `app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:19` `assertEquals(17, ArtifactSlots.byCategory.size)`；`:20` `assertEquals(entries.size, byCategory.size)`；`:44` `assertEquals(14, ArtifactSlots.entitySlots.size)` | Slots 漏接（W5）或计数未更新即红 |
| H4 | 注册表 / 分流计数硬编码 17 / 15 / 5 | `app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt:25` `assertEquals(17, REGISTRATIONS.size)`；`:51` `assertEquals(15, entity.size)`；`app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:42` `assertEquals(5, byName.size)` | 新登记 / 新表未同单进测试即红 |
| H5 | 构造器无默认值，非空新形参打破 61 个旧构造点 | `app/src/main/java/io/legado/app/help/artifact/entry/ArtifactEntry.kt:29`–`:40`；种子 60 处 `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19`–`:560`；测试 1 处 `app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt:48`–`:55` | 不给默认值即编译红（见 2.3） |
| H6 | `tier` 类型口径分叉待裁 | `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:57`（`ConfidenceTier`）；`app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:119`（`String`）；`app/src/main/java/io/legado/app/help/PlaceGeo.kt:46`（`Int`） | 类型不定无法落字段；错挂类型会与既有消歧/展示轴错位 |
| H7 | `DeitySystem` 枚举 wire 口径未定 | 枚举常量 `STATE_CULT` 等见 `docs/落文-规格切片/切片-27-国学宇宙观层.md:638`；wire 小写断言见 `docs/规格设计-N020-候选A.md:771`；既有枚举 wire 范式见 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:18` | 无 wire 定义时，未来序列化/落库字面值与断言不符 |
| H8 | 规格源文件内部字段清单不一致 | 候选 A 摘要行 `docs/规格设计-N020-候选A.md:1100` 仅列 system/duty/originCitation/sourceAnchor/licenseRegistered/parentId/relations/variantNote/disambiguation/tier/proofread/reviewTag，漏列 `wuxing/direction/yueLingMonth/guardianStar` 四字段；与详列 `docs/规格设计-N020-候选A.md:926`–`:929` 及切片 `docs/落文-规格切片/切片-27-国学宇宙观层.md:648`–`:651` 不符 | 以哪份为准待裁；按摘要实现会漏四个筛神键字段 |
| H9 | 详情 Sheet 宿主未接，deity 动作一期不可达 | `app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:96` `OpenArtifact -> null`；`app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:114` `is ContractAction.OpenArtifact -> null` | 非编译冲突；deity chip 一期置灰，可达性/被使用性判据宿主接线前不可证（冻结契约 CE9 已记） |

## 六、最小改动建议（仅在裁决放行后执行；本单不改代码）

1. **数据类形参全部带默认值**：可空字段默认 `null`，`relations` 默认 `emptyList()`，`proofread/licenseRegistered` 默认 `false`，`duty/originCitation` 默认 `""`，`system`/`tier` 定枚举默认值（建议 `tier = ConfidenceTier.L3` 对齐孤证兜底口径）。这样 61 个旧构造点零改动编译通过。
2. **枚举仿既有范式**：`DeitySystem` 仿 `ArtifactCategory`/`ConfidenceTier` 带 `wire: String`，wire 取 `state_cult/myth/taoist/folk`；`tier` 复用 `ConfidenceTier`，不另造分层。
3. **六处代码接线同单落地**：W1 枚举项 → W2 Schema 表 → W3 注册表项 → W4 EmptyProvider 分支 → W5 Slots 槽位 → W6 种子组；W5 是最易漏的一处（适配层遍历入口）。
4. **测试同单更新**：H1–H4 全部计数与期望清单随类别数改写；先对齐既有 39/45 单测基线口径（冻结契约 CE3），再叠 deity 新断言，不在晃动基数上叠计数。
5. **不另立 deity 表**：`EntityProvider.query`、`ArtifactSeedSource.entriesFor`、`RegistryEntityProvider` 全链围绕 `ArtifactEntry` 泛化（`app/src/main/java/io/legado/app/help/artifact/provider/ArtifactSeedSource.kt:18`）；另表会迫使接口泛型与种子源分叉。deity 专属字段挂同一数据类的可空扩展形参即可。
6. **冻结面先行**：W1 属裁决闸门 G2/G3 范围；裁决行落 `docs/规则冲突清单.md`、锚点卡与判据三-1 同步改写之前，代码侧不得加枚举值（`docs/裁决-N020-D16第18类冻结契约.md:151`）。

## 七、未验证项

1. **未来文件源 / JSON 加载器**：仓内当前无 artifact 种子文件加载实现，枚举序列化、可空字段持久化的真实行为未实测；待数据片落地后补核。
2. **D21 名物索引页是否露出 deity 类别**：规格未拍板（冻结契约 CE10）；本单不扩索引页消费点。
3. **候选 B 口径**：本单只核候选 A 与切片 27，未与 `docs/规格设计-N020-候选B.md` 逐字段比对。
4. **道相侧筛神键消费点**：`wuxing/direction/yueLingMonth/guardianStar` 在 `ui/map/globe/astro/cosmo/` 侧的读取与高亮接线，属 N-020 道相文件域，不在本 artifact 域核查面内。
5. **真机观感与 Sheet 可达性**：神仙卡布局、反跳定位、候选列表实机表现归后续 L3 真机验收；宿主未接前 chip 置灰。
6. **C/D 组骨架条目许可登记**：`licenseRegistered=false` 条目的台账流转（`docs/台账-数据源许可.md`）归数据片流程，本单只核字段承载。

## 八、新发现问题

1. **W5 `ArtifactSlots` 装配登记表是规格「三处接线」与冻结契约 CE6 共同漏列的第四处代码接线**：适配层只遍历 `ArtifactSlots.entitySlots`（`app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41`），漏接则 deity 永不进气泡链；且 `app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:20` 双向 size 断言会直接判红。处置状态：已入队（待 N-022 接线单把 W5 补入接线清单与派单范围）。
2. **候选 A 摘要行字段清单漏列 `wuxing/direction/yueLingMonth/guardianStar` 四筛神键字段**（`docs/规格设计-N020-候选A.md:1100` 与 `:926`–`:929` 不符）。处置状态：待裁（以切片 §8.3 详列为准还是回填摘要，归选型/拍板代理定；接线单不得按摘要行裁字段）。
3. **`tier` 类型在仓内并存 `ConfidenceTier`/`String`/`Int` 三套口径**，规格未指类型即写「复用 L1/L2/L3」。处置状态：待裁（建议复用 `ConfidenceTier`；类型选型回填前，数据类字段不落地）。
4. **`duty` 与 `body` 职司口径重叠**：规格既写 `duty` 为职司一句话，又写 body 放职司一句（`docs/落文-规格切片/切片-27-国学宇宙观层.md:639`）。处置状态：待裁（分工口径回填前，种子文案不得双写同一内容）。
5. **`ArtifactSchema.isValidType` 主代码零调用**，schema 表声明当前不构成运行时闸门；若后续接线单误以为「加表即拦截未知 type」，路由判断会错位。处置状态：已闭环（本单第三节已实测记录；后续接线单按注册表 `byType` 为唯一路由闸门理解）。
6. **`parentId` 命名借用自目录树模型**（`app/src/main/java/io/legado/app/model/localBook/EpubToc.kt:8`、`app/src/main/java/io/legado/app/model/localBook/PdfOutline.kt:17` 为 `Int?`），跨类不冲突但语义易混。处置状态：已处置（落地时字段注释须写明指向从属神祇条目 id，不与目录父子节点混读）。
