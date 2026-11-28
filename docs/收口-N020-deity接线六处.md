# 收口 · N-020 deity 接线「三处 vs 实测六处」差异只读核验与收口补丁

> 性质：只读核验 + 收口补丁文本。本单未改任何代码、规格、登记册、队列、锚点卡、冻结口径；未编译；未做 git 写操作。
> 核验起因：Q-525 报告 `docs/核查-N020-deity字段兼容.md:13` 指出现行规格「接线三处」口径不准，实测六处；本单逐处打开仓内真实代码复核 W1–W7，判定必需性，并给出切片 / 候选 A / 冻结裁决四处文档的可执行收口补丁。
> 取证方式：仓内全路径 + 行号锚点，行号均经 `sed -n` 逐条验非空；grep 复跑零命中项已标注 rc=1。
> 对照基准：`docs/裁决-N020-D16第18类冻结契约.md`（选项甲＞丙＞乙，未拍板前代码侧不擅加枚举）；`docs/规格设计-N020-候选A.md`；`docs/落文-规格切片/切片-27-国学宇宙观层.md`。

## 〇、结论摘要

1. **落点口径（本报告统一采用）：代码接线五处 + 数据种子一处 + 测试断言一处，共 7 个落点（W1–W7）。** 代码接线五处：W1 `ArtifactCategory` 枚举第 18 项、W2 `ArtifactSchema` 表与 type 清单、W3 `ArtifactRegistry.REGISTRATIONS` 注册项、W4 `EmptyEntityProvider.categoryForType` 分支、W5 `ArtifactSlots.ALL` 槽位登记；数据种子一处：W6 `ArtifactSeedTable` deity 条目组；测试断言一处：W7 清点 / 分流计数与期望清单同单更新。
2. **Q-525 的 W1–W6 实测口径成立。** 原规格三处（W2/W3/W4）之外，漏列 W1 枚举项、W5 Slots 槽位、W6 种子条目组；测试面 W7 另立。
3. **W5 确为第四处代码接线，漏接真会「永不进气泡链」。** 适配层 `app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41` 只遍历 `ArtifactSlots.entitySlots`；deity 不进 `ArtifactSlots.ALL` 即不进 `entitySlots`，即使 W1–W4、W6 全接，阅读气泡链也永不查询 deity。
4. **必需性：W1–W5 代码接线在选项甲架构下全部必需；W6 必需但归类「数据」非「代码接线」；W7 必需测试面，单列。** 裁决前代码侧七落点均不可挂 deity；其中 W1 另受判据三-1 冻结面二硬门禁，裁决行 + 锚点卡 + 判据三-1 同步前不可加枚举项。
5. **收口补丁共四处**：`docs/落文-规格切片/切片-27-国学宇宙观层.md:623`、`docs/规格设计-N020-候选A.md:842`、`docs/规格设计-N020-候选A.md:901`、`docs/裁决-N020-D16第18类冻结契约.md:117`（CE6）；另在新发现问题节登记同文档 `docs/裁决-N020-D16第18类冻结契约.md:128`、`docs/裁决-N020-D16第18类冻结契约.md:151` 与 `docs/规格设计-N020-候选A.md:1093` 三处连带遗漏。
6. **未发现第七处并行登记表**：主代码类别引用仅三张登记表，包外只读消费一处；无序列化白名单；测试 fixture 无硬编码第二份类别清单；道相侧零 artifact 类别引用（详见第五节）。

## 一、W1–W7 核验表（全路径 + 行号 + 函数/常量 + 现有分支 + 缺 deity 运行时后果）

| 落点 | 全路径 + 行号 | 函数 / 常量名 | 现有分支 / 现状 | 缺 deity 时的运行时后果 |
|---|---|---|---|---|
| W1 枚举项 | `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:16`（枚举体 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:26-77`；冻结注释 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:10`；清点清单 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:83` `WIRES`；反查 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:86` `byWire`） | `enum class ArtifactCategory`，17 项常量 `PERSON`…`LANDSCAPE` | 17 项，无 `DEITY`/deity 常量；`app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:10` 注释「类别名不许改写、不许增删（判据三-1）」 | 无枚举常量可挂；W3 注册表 `category`、W5 槽位 `category`、兜底 `fallbackKind` 均无归属对象；编译期缺符号，或 `category=null` 经 `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:48` 退化为 `Kind.WORD`；`WIRES` 清点不含 deity |
| W2 Schema 表 | `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:58`（`NEW_TABLES`；表结构 `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:11-19` `SchemaTable`；既有表清单 `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:64` `EXISTING_TABLES`） | `object ArtifactSchema`，五张新表 `ARTIFACT/ARCHITECTURE/ASTRONOMY/FOOD/LANDSCAPE` | 五张新表，无 deity 表；type 清单无 deity 取值 | schema 清点与测试断言不认 deity 表；未来文件源无表名登记。注意：`isValidType` 在主代码零调用，仅 `app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:67`、`app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:71` 引用，W2 漏接不产生运行时拦截缺失，属元数据 / 清点面退化 |
| W3 注册表项 | `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26`（`REGISTRATIONS`；反查 `byId` `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:251`、`byType` `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:260`；登记结构 `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:30-41`；兜底 kind `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistration.kt:48` `fallbackKind`） | `object ArtifactRegistry`，17 条 `ArtifactRegistration` | 17 条登记，无 deity id；`dish` 一条 `category=null` 待枚举回填 | `byType`/`byId` 查不到 deity，`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:49-50` 直接落未命中兜底壳，不串类 |
| W4 Provider 分支 | `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35`（`categoryForType(type)`；兜底 `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:53` `else -> null`） | `private fun categoryForType(type: String): ArtifactCategory?`，16 组 when 分支 | 既有表名 + 各 schema type 逐组映射，无 deity 分支 | 落 `else -> null`；`app/src/main/java/io/legado/app/help/artifact/ArtifactFallback.kt:49` `category?.fallbackKind ?: Kind.WORD`，气泡类别保真退化为 `Kind.WORD` |
| W5 Slots 槽位 | `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57`（`ALL` 清单；映射表 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:197` `byCategory`；实体链 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:200` `entitySlots`；既有槽 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:203` `existingSlots`） | `object ArtifactSlots`，17 条 `ArtifactSlot`（既有槽 3 + 实体链 14） | 无 deity 槽位；适配层消费点 `app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41` `for (slot in ArtifactSlots.entitySlots)`；装配点 `app/src/main/java/io/legado/app/help/bubble/BubbleResolver.kt:157` | 漏此条：deity 不进 `ALL` → 不进 `entitySlots` → 适配层永不查询 deity，阅读气泡不出现；且 `app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:20` 双向 size 断言（`entries.size == byCategory.size`）直接判红 |
| W6 种子条目组 | `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19`（`entries` 映射；取数 `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:563` `forRegistration`；接口 `app/src/main/java/io/legado/app/help/artifact/provider/ArtifactSeedSource.kt:18` `entriesFor`） | `object ArtifactSeedTable`，内存 `Map<String, List<ArtifactEntry>>`，实测 60 条 `ArtifactEntry(` 构造、16 个注册 id 组 | 无 deity id 组；既有槽 person/place 不重复种子 | 注册表有登记但 `entriesFor` 返回空列表，`app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:67-70` 走空列表未收录兜底；W6 是数据落点，不是路由 / 装配代码接线 |
| W7 测试断言 | `app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:26`、`app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:31-36`、`app/src/test/java/io/legado/app/help/artifact/ArtifactContractTest.kt:42`；`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:18`、`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:19`、`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:20`、`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:44`；`app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt:20-26`、`app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt:25`、`app/src/test/java/io/legado/app/help/artifact/registry/ArtifactRegistryTest.kt:51`；动态派生 `app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:209`、`app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:214` | 计数 / 逐字期望清单断言 | 硬编码 17（枚举、清点、注册表）、17 项 wire 期望、14（实体槽位）、15（实体登记）、5（新表）；`app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:214` 按 `entitySlots.size` 动态派生，非硬编码 | 追加类别后未同单更新：17/14/15/5 计数与 wire 期望清单断言全红，CI 红；动态派生测试随 Slots 单源自动跟随，不需另改清单 |

## 二、必需性判定（含裁决前可做 / 不可做边界）

### 2.1 逐条判定

1. **W1 枚举项 —— 必需，裁决门禁内不可动。** 选项甲架构下注册表 `category`、槽位 `category`、兜底 `fallbackKind` 都要挂枚举常量；无 W1 则后五处代码接线无归属对象。冻结依据：`app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:10` 判据三-1 注释；闸门见 `docs/裁决-N020-D16第18类冻结契约.md:136`、`docs/裁决-N020-D16第18类冻结契约.md:151`。裁决行落 `docs/规则冲突清单.md`、锚点卡与判据三-1 同步改写之前，不可加 enum entry。
2. **W2 Schema 表 —— 必需（元数据 / 清点面），非运行时闸门。** 为清点测试、未来文件源表名登记所需；当前 `isValidType` 主代码零调用（仅测试引用），漏 W2 不会在运行时拦截未知 type，但测试清点与后续文件源接入会缺表名登记。裁决后同单落地。
3. **W3 注册表项 —— 必需（运行时路由唯一闸门）。** 路由反查只经 `ArtifactRegistry.byType`/`byId`；漏 W3 直接未命中兜底，气泡不命中。裁决后同单落地。
4. **W4 Provider 分支 —— 必需（类别保真）。** 漏 W4 类别退化为 `Kind.WORD`，兜底气泡丢失类别归属。裁决后同单落地。
5. **W5 Slots 槽位 —— 必需（气泡链入口，规格三处与 CE6 共同漏列的第四处代码接线）。** 适配层只遍历 `entitySlots`；漏 W5 是「接线全做完但气泡永不出现」的静默缺口。裁决后同单落地。
6. **W6 种子条目组 —— 必需数据落点，归类「数据」非「代码接线」。** 注册表 / 槽位 / 分支就绪后，无 W6 仍走空列表兜底；W6 改的是内存数据映射，不引入新路由逻辑。
7. **W7 测试断言 —— 必需测试面，单独列。** 既有计数与期望清单必须与代码同单改写；测试期望清单不得先于裁决改 17→18（`docs/裁决-N020-D16第18类冻结契约.md:152`）。

### 2.2 裁决前 / 后边界

- **裁决前可做**：仅文档 / 规格口径收口（本报告三处补丁文本）、预研与台账登记；代码侧七个落点均不可挂 deity。
- **裁决后可做**：W1–W5 代码接线同单落地，W6 数据条目组同单入库，W7 计数与期望清单同单更新；先对齐 39/45 单测基线再叠 deity 新断言（CE3，`docs/裁决-N020-D16第18类冻结契约.md:114`）。
- **二阶 / 三阶影响**：W5 漏接是二阶静默缺口（W1–W4、W6 单测可能部分转绿，但气泡链不可达）；W7 漏接是一阶 CI 红；若后续发现页 D21 索引露出 deity，须复用同一 `EntityProvider` 查询与唯一映射源，不在索引页另建神表（CE10，`docs/裁决-N020-D16第18类冻结契约.md:121`）。

## 三、四处收口补丁（原文 → 建议替换；本单不改文档，仅给文本）

> 统一口径：**代码接线五处（W1 裁决门禁内）+ 数据种子一处（W6）+ 测试断言一处（W7），共 7 个落点；裁决通过后同单落地，缺一不算接线完成。** 替换句中代码锚点一律全路径。

### P1. `docs/落文-规格切片/切片-27-国学宇宙观层.md:623`（§8.1 第 6 条，「接线三处同步」）

- 原文：`6. 接线三处同步：ArtifactSchema 登 deity 表与四 type、ArtifactRegistry.REGISTRATIONS 追加一条登记、EmptyEntityProvider.categoryForType 补 type→category 分支；缺第三处会落 else -> null 退化为 Kind.WORD 兜底，类别保真度丢失（预研 §1.4-3、§4.1）。`
- 建议替换：`6. 接线七落点同步（均以 Q-523 冻结契约裁决通过为前置，未拍板前代码侧不挂 deity）：代码接线五处——app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt 追加拟议第 18 类枚举项（W1，裁决门禁内）、app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt 登 deity 表与 type 清单（W2）、app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26 追加一条登记（W3）、app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35 补 type→category 分支（W4）、app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57 追加 deity 槽位（W5，适配层 app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41 只遍历 entitySlots，漏此条 deity 永不进气泡链）；数据种子一处——app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19 增 deity 条目组（W6）；测试断言一处——清点 / 分流计数与 wire 期望清单同单更新（W7）。缺 W4 落 else -> null 退化为 Kind.WORD；缺 W5 适配层不查询 deity；缺 W3 注册表查不到落未命中兜底；缺 W6 登记在但种子空列表兜底；缺 W7 既有 17/14/15/5 计数断言 CI 红（预研 §1.4-3、§4.1）。`

### P2. `docs/规格设计-N020-候选A.md:842`（卷八 S3-D 文件域 2，「四处不挂 deity」且漏 Slots）

- 原文：`2. 文件域（D16 deity 库，独立验收，归 help/artifact/；下列接线均以 Q-523 冻结契约裁决通过为前置，未拍板前枚举 / schema / 注册表 / Provider 分支四处不挂 deity）：seed/ArtifactSeedTable.kt 只增 deity 条目组（A/B 39 条可回源 + C/D 7 条骨架池）、registry/ArtifactRegistry.kt 只增注册项、ArtifactSchema.kt 只增 deity 表与四 type、ArtifactCategory.kt 裁决后只增拟议第 18 类枚举项、EmptyEntityProvider.kt 只补 type→category 分支。`
- 建议替换：`2. 文件域（D16 deity 库，独立验收，归 help/artifact/；下列接线均以 Q-523 冻结契约裁决通过为前置，未拍板前枚举 / schema / 注册表 / Provider 分支 / 槽位登记不挂 deity）：代码接线五处——app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26 只增注册项、app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:58 只增 deity 表与 type 清单、app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:16 裁决后只增拟议第 18 类枚举项、app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35 只补 type→category 分支、app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57 只增 deity 槽位（适配层遍历入口）；数据种子一处——app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19 只增 deity 条目组（A/B 39 条可回源 + C/D 7 条骨架池）；测试断言一处——清点 / 分流计数与 wire 期望清单同单更新。`

### P3. `docs/规格设计-N020-候选A.md:901`（卷九 §一 条目 6，「接线三处同步」）

- 原文：`6. 接线三处同步：ArtifactSchema 登 deity 表与四 type、ArtifactRegistry.REGISTRATIONS 追加一条登记、EmptyEntityProvider.categoryForType 补 type→category 分支；缺第三处会落 else -> null 退化为 Kind.WORD 兜底，类别保真度丢失（预研 §1.4-3、§4.1）。`
- 建议替换：`6. 接线七落点同步（裁决通过后落地）：代码接线五处——app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:16 第 18 类枚举项、app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:58 表与 type 清单、app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26 注册项、app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35 分支、app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57 槽位登记；数据种子一处——app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19 deity 条目组；测试断言一处——清点 / 分流计数与期望清单同单更新。缺 Provider 分支落 else -> null 退化为 Kind.WORD；漏 Slots 槽位适配层不查询 deity；漏注册表项 byType 查不到落未命中兜底；漏种子条目组返回空列表兜底；漏测试更新既有计数断言 CI 红（预研 §1.4-3、§4.1）。`

### P4. `docs/裁决-N020-D16第18类冻结契约.md:117`（CE6，「四处接线漏一处即退化」）

- 原文：`- **CE6 四处接线漏一处即类别保真退化。** 候选 A 自列接线点 docs/规格设计-N020-候选A.md:842：schema 表与 type、注册表追加、app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35 分支、种子 46 条；漏 Provider 分支则 deity 走 app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:53 else -> null，气泡退 Kind.WORD 兜底。边界：四处同单落地，缺一不算接线完成。`
- 建议替换：`- **CE6 七落点漏一处即类别保真退化或气泡不进气泡链。** 实测接线面为代码接线五处 + 数据种子一处 + 测试断言一处，共 7 落点：W1 app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt:16 第 18 类枚举项（裁决门禁内）、W2 app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt:58 表与 type 清单、W3 app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26 注册项、W4 app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35 分支、W5 app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57 槽位登记（适配层 app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41 只遍历 entitySlots，漏 W5 则 deity 永不被查询）、W6 app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:19 deity 条目组（数据）、W7 清点 / 分流测试断言（测试面）。漏 W4 走 app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:53 else -> null，气泡退 Kind.WORD；漏 W5 阅读气泡链不出现 deity；漏 W7 计数断言 CI 红。边界：七落点同单落地，缺一不算接线完成；W1 未过冻结裁决前不可动。`

## 四、反例（漏点 → 具体现象，一行一句）

- 漏 W5：`app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41` 只遍历 `entitySlots`，deity 不进 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57` `ALL` → 适配层永不查询 deity，阅读气泡不出现；`app/src/test/java/io/legado/app/help/artifact/ArtifactSlotsTest.kt:20` 双向 size 断言红。
- 漏 W1：枚举无常量，注册表 `category`、槽位 `category`、兜底 `fallbackKind` 无归属对象，编译缺符号或挂 null 退化 `Kind.WORD`，`WIRES` 清点不含 deity。
- 漏 W7：既有 17/14/15/5 计数与 wire 期望清单断言全红，CI 红。
- 漏 W3：`byType`/`byId` 查不到 → `app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:50` 未命中兜底壳，气泡不命中。
- 漏 W4：落 `else -> null` → `app/src/main/java/io/legado/app/help/artifact/ArtifactFallback.kt:49` 退化 `Kind.WORD`，类别保真丢失。
- 漏 W6：登记在但种子空 → `app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:69-70` 空列表未收录兜底。

## 五、第二处并行登记表排查（避免漏第七处）

1. **主代码类别引用面**：grep `ArtifactCategory.<常量>` 全仓 main 源码，类别引用仅落在三张登记表——`app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt`（W3）、`app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt`（W4）、`app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt`（W5）；包外只读消费仅 `app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:41`；装配点 `app/src/main/java/io/legado/app/help/bubble/BubbleResolver.kt:157`。
2. **序列化 / 持久化白名单**：`app/src/main/java/io/legado/app/help/artifact/` 目录内 grep `kotlinx.serialization`、`Gson`、`JSONObject`、`@Serializable`、`JsonClass` 零命中（rc=1）；artifact 层无 JSON / XML / 键值反序列化代码，不存在第二份序列化类别白名单。
3. **测试 fixture**：`app/src/test/java/io/legado/app/help/artifact/provider/RegistryEntityProviderTest.kt:27-31` `FakeSource` 按注册 id 注入条目，无类别清单；`app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:209`、`app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:214` 从 `entitySlots` 动态派生允许 type 集合与条数，无硬编码第二份类别列表。
4. **道相侧**：`app/src/main/java/io/legado/app/ui/map/globe/astro/` 目录 grep `ArtifactCategory`、`ArtifactSlots`、`REGISTRATIONS` 零命中（rc=1）；道相侧按 id 只读引用，不另建类别映射。
5. **结论**：未发现第七处并行登记表；唯一随类别数变化的测试派生点是 `app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:214`，它从 Slots 单源动态取 size，接线时不需另改清单。

## 六、未验证项

1. 本单为只读静态核查，未跑编译 / 单测 / CI；代码侧是否已被接入 deity 枚举 / 分支不在本单断言内。
2. D21 发现页名物索引是否露出 deity 类别未拍板（CE10，`docs/裁决-N020-D16第18类冻结契约.md:121`）；本单不扩索引页消费点。
3. 预研底账 `agents/s_000K94vDlu6/artifacts/神仙体系预研.md` 不在仓内索引根，46 条分组计数（A27/B12/C4/D3）以候选 A 卷九自述为准，未逐条对照预研名录。
4. 裁决选项甲 / 乙 / 丙最终取舍未出；本报告口径按选项甲（枚举扩第 18 类）撰写，若裁决落乙（旁路独立 Provider）或丙（两层分离），W1/W4/W5 口径须随裁决另调。
5. 道相侧筛神键（`wuxing`/`direction`/`yueLingMonth`/`guardianStar`）在 `astro/cosmo/` 的读取与高亮接线归 N-020 文件域，不在本 artifact 核查面内。
6. 详情 Sheet 宿主未接：`app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:96` 与 `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:114` 均 `OpenArtifact -> null`；deity chip 一期置灰，可达性 / 被使用性判据宿主接线前不可证。
7. 候选 A 附录二未验证项 14（wire 类别名、schema 终名待拍板回填，`docs/规格设计-N020-候选A.md:1120`）不在本单收口范围，保持待裁。

## 七、新发现问题

1. `docs/裁决-N020-D16第18类冻结契约.md:128` 最小改动路径第 4 条写「代码同单四处接线」，实列五项（枚举 / Schema / 注册表 / 种子表 / Provider 分支）且漏 W5 Slots 槽位——待裁（随 P4 CE6 补丁一并回填为五处代码接线，并补 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57` 路径）。
2. `docs/裁决-N020-D16第18类冻结契约.md:151` 明文闸门列举 `app/src/main/java/io/legado/app/help/artifact/ArtifactCategory.kt` / `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt` / `app/src/main/java/io/legado/app/help/artifact/registry/ArtifactRegistry.kt:26` / `app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt:17` / `app/src/main/java/io/legado/app/help/artifact/EmptyEntityProvider.kt:35`，漏列 `app/src/main/java/io/legado/app/help/artifact/ArtifactSlots.kt:57` 禁止挂 deity——已入队（闸门清单补 Slots 路径，裁决前槽位登记同样不得挂 deity）。
3. `docs/规格设计-N020-候选A.md:1093` 附录条目 22 仍写「接线三处须同步（Schema 表与 type、Registry 登记、categoryForType 分支）」，未含枚举项、Slots 槽位、种子组与测试断言——已入队（随 P3 同口径收口为七落点）。
4. `docs/规格设计-N020-候选A.md:842` 现状「四处」计数与实列五文件不符（种子表 / 注册表 / Schema / 枚举项 / Provider 分支），且漏 Slots——待裁（随 P2 收口为五处代码 + 一处数据 + 一处测试）。
5. `app/src/main/java/io/legado/app/help/artifact/ArtifactSchema.kt` 的 `isValidType` 主代码零调用，W2 漏接不产生运行时拦截缺失，仅清点 / 测试面退化；后续接线单不得误以为「加表即拦截未知 type」——已闭环（本单第二节 W2 已实测记录；运行时路由唯一闸门为 `ArtifactRegistry.byType`）。
6. 除已登记的 17 项硬编码计数外，`app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:214` 按 `entitySlots.size` 动态派生，不构成第二份硬编码类别清单——已闭环（第五节排查确认无第七处并行登记表，该测试随 Slots 单源自动跟随）。
7. 既有收口报告 `docs/收口-N020候选A-17与18类表述.md:223` 只指出 `docs/规格设计-N020-候选A.md:842`、`docs/规格设计-N020-候选A.md:901`「四处 vs 三处口径不齐」，未识别漏列的 W5 Slots 代码接线点；本单补齐该缺口——已处置（本报告 P1–P4 补丁与第一节 W5 行号锚点可回源）。
