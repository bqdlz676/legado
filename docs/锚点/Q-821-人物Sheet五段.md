# 锚点卡 · Q-821 人物 Sheet 五段（切片-11 §5.2 固定顺序）

> 前置：B1 阅读页点字半屏覆盖层（`ReaderSheetOverlay`）；Q-791 同章同现 `coAppearedPersonIds`；Q-763/Q-781 出场持久化 `appearancesOf`；Q-762 同名分组 `candidatesOf`。本单把人物 Sheet 从「通用正文摘录」占位升级为 §5.2 五段固定顺序。
> 范围：`app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`（新增 403 行）、`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`（人物调用点接线）、`app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`（三个可选字段）+ 本单 docs；不碰 `InkHalfSheet` / `ReaderSheetExitGate` / `InkReadActivity` / `PersonDetailActivity`；未 commit / push；禁本地编译。

## 一、逐字引文（文件:符号）

- `docs/落文-规格切片/切片-11-半屏Sheet.md:18`：「① 本段行为（一句加粗）」；`:20`「② 本段同场人物（纯文本列表，每人一行，点一下切过去）」；`:22`「③ 本书时间轴（竖排时间线：首次出场→关键事迹→末次）」；`:24`「④ 档案（本名/字/号/封号/生卒/谱系 表格对齐）」；`:26`「⑤ 同名的其他 N 人 ›」；段间「云灰 1px 线」（`:19/:21/:23/:25`）。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:36-41`：五段枚举 `ACTION / CAST / TIMELINE / ARCHIVE / DOUBLETS`，顺序即规格铁律。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:123`：纯函数入口 `buildPersonSheetSections(request, resolver)`，非 Composable，可补 JVM 单测。
- `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:146`：`coAppearedPersonIds(personId, limit = 8)`；`:137`：`appearancesOf(raw)`；`PersonProfile.kt:99`：`candidatesOf(name)`。
- `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:51`：`COLOR_DIVIDER`；`ComponentTokens.kt:31`：`colorDivider` 令牌透出。

## 二、机械判据（9 条，全部可被 grep / lint 命中）

1. **五段各自分支可 grep**：`grep -n "PersonSectionKind.ACTION\|PersonSectionKind.CAST\|PersonSectionKind.TIMELINE\|PersonSectionKind.ARCHIVE\|PersonSectionKind.DOUBLETS" PersonSheetSections.kt` 五段各命中装配分支（L136 / L185 / L221 / L254 / L292），无缺段。
2. **顺序行号递增可 grep**：五段在纯函数内的装配行号 `136 < 185 < 221 < 254 < 292`，与枚举声明 `ACTION→CAST→TIMELINE→ARCHIVE→DOUBLETS`（L37-41）逐字一致；调换顺序会破坏行号单调与枚举序，验收可机械比对。
3. **分隔线走令牌、零内联 hex**：`grep -n "colorDivider\|0x[0-9A-Fa-f]\{8\}" PersonSheetSections.kt` 仅命中 `ComponentTokens.colorDivider`（L397，另有 L303 注释引用色基名），无 8 位裸色值；色基为 `ComponentPalette.COLOR_DIVIDER`（经令牌透出，不写 hex）。
4. **空段省略点可 grep**：② `castSection` 零共现 `lines` 为空 → 外层 `if (it.lines.isNotEmpty())` 不入列（L172-189 / 装配 L144-146）；③ 无出场返回空段（L205）；④ 六字段全空返回空段（L248）；⑤ 剔除本人后为 0 返回空段（L286）；① 无 excerpt 且无 detail 行返回 null（L161-169）。
5. **纯函数入口可 grep**：`grep -n "internal fun buildPersonSheetSections" PersonSheetSections.kt` 命中 L123；签名 `(request: ReaderDetailRequest, resolver: PersonSheetResolver): List<PersonSheetSection>`，函数体内无 `@Composable`、无 Compose 类型；渲染在 `PersonSheetSectionList`（L307）。
6. **request 新字段带默认值可 grep**：`grep -n "personId: String? = null\|bookId: String? = null\|chapterId: String? = null" ReaderDetailRequest.kt` 命中 L54-56；main 侧 4 处调用与测试侧调用（计数以 `grep -c` 实测为准，不写手数）全部命名传参，默认值兜底，旧调用方零改动。
7. **容错 runCatching 可 grep**：`grep -n "runCatching" PersonSheetSections.kt` 命中档案解析 L128、共现 L178、展示名 L181、出场 L199、当前书 L201、候选 L282 六路；失败按空段 / 兜底名处理，不抛进渲染层。
8. **五段全空落兜底文案可 grep**：`grep -n "MISSING_TEXT" ReaderSheetOverlay.kt` 命中人物调用点空段分支；`grep -n "HalfSheetFallback.MISSING_TEXT" PersonSheetSections.kt` 命中档案缺值 L251 / 生卒 L267；不留空白态。
9. **同场上限 8 可 grep**：`grep -n "CAST_LIMIT = 8" PersonSheetSections.kt` 命中 L109；共现查询 `coAppeared(key, CAST_LIMIT)`（L178）。

## 三、口径与取舍

- **resolver 抽象选型**：装配纯函数不直连 `PersonDirectory` 单例，经 `PersonSheetResolver` 接口（L64）取数；生产实现 `DefaultPersonSheetResolver`（L86）薄委托既有门面，测试可注入桩覆盖空表 / 坏数据。为什么：任务约束 2 要求纯函数可测，单例无复位入口（Q-819 挂账），接口注入是绕开单例污染的唯一可测路径。
- **personId 回退选型**：`request.personId` 为空时用 `token` 称呼走 `profileOf` 归一查档；查不到档案不猜身份，档案段本名回退 token 原文，其余字段显 `HalfSheetFallback.MISSING_TEXT`（现值为「无载」，`HalfSheetModel.kt:179`，四个 Sheet 共用唯一占位常量）。
- **当前书过滤选型**：时间轴先取 `request.bookId`，空则回退 `ReadBook.book?.bookUrl`；两者都不可定位时跨书保留出场，不凭空丢记录。
- **档案对齐选型**：标签列固定宽 56dp（`ArchiveRow` L363），右值占满剩余行宽；缺值显「无载」（同上共用常量，不另造「—」）。
- **不做**：不改 `InkHalfSheet` 容器与既有分区模型 `HalfSheetContent`；不补 JVM 单测（本单预算内只留纯函数入口，测试单另派）；不接线 `ContentTextView` 传新字段（文件域红线，新字段暂由装配层回退口径消费）。

## 四、兜底边界

| 边界情形 | 实现兜法 |
| --- | --- |
| 档案 / 出场 / 共现 / 候选查询抛异常 | 每路 `runCatching` 收敛为空段 / 兜底名，渲染层不崩 |
| 五段全空 | 人物调用点落 `HalfSheetFallback.MISSING_TEXT`，不留空白态 |
| 同组仅本人 | ⑤ 剔除本人后为 0，整段省略，不出「同名的其他 0 人 ›」 |
| 单条出场 | 首末同条不重复列末次；事迹置于首末之间 |
| 生卒单边无载 | 缺侧显「无载」，双边无载仍保留该行并显「无载」（表格行位固定，2026-12-01 裁决判废「抽行」口径，见 `docs/裁决-Q821-验收新发现-2026-12-01.md`）|
| 共现对方档案查不到 | 兜底「人物#」+ 主键尾 6 位（Q-795 N2 同口径） |
| 当前书不可定位 | 时间轴跨书保留，不按空 bookId 误过滤 |

## 五、未覆盖风险（交验收复核）

- `request.personId / bookId / chapterId` 暂无 main 调用方填值（`ContentTextView` 不在本单文件域）；现走称呼与 `ReadBook` 回退口径，待后续接线单把命中主键 / 书号灌入。
- 纯函数尚无 JVM 单测；桩 resolver 注入路径已留，测试用例另派。
- 编译面、运行期渲染、真机点击切换真值待云端 CI 与验收回填，本单不替 CI 背书。
