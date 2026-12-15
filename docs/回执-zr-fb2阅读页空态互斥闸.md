# 回执：阅读页整页空态互斥闸（wip/zr-fb2）

基线提交 `822b14fa6`；本批只做三路整页空态的互斥组合，不改 `InkEmptyStates` /
`HorizontalEmptyStates` / `InkOfflinePolicy` 的文案与判定语义，不动 `InkTextPageSurface`
内部排版（ContentTextView 上屏 / 内边距 / 无障碍读法一行未改）。

## 一、问题成因（验收 P1-1）

基线三个整页居中空态出口各自独立判定，同屏可叠两层甚至三层：

1. 文字面通用空态：`InkTextPageSurface.kt:103`（`state !is Ready` 即叠 `InkEmptyStates` 文案）；
2. 横排正文空：`InkReaderShell.kt:441`（`bodyEmptyHint != null` 叠 `HorizontalEmptyStates` 文案）；
3. 离线无缓存整页空态：`InkReaderShell.kt:613`（`InkOfflinePolicy.hintOf` 非空叠 NoCache 文案）。

横排空章 / 离线无章时，通用等待态、横排提示、NoCache 提示在同一居中盒叠放，互相抢注意力。

## 二、优先级与裁决落点（文件:行）

单一决策源：新纯函数件 `InkEmptySlot.kt`，裁决函数 `InkEmptySlotArbitrator.decide`
（`app/src/main/java/io/legado/app/ui/book/read/ink/InkEmptySlot.kt:46`）。

优先级自上而下，前序命中即返回，同屏只出一路：

1. **离线无缓存** `OfflineNoCache`（`InkEmptySlot.kt:51-54`）：最具体的整页故障（断网 +
   本章未下载），自带重试；压过通用「章节还没载入」与横排「本章暂无正文」——后两句解释不了
   断网根因。
2. **横排正文空** `HorizontalBody`（`InkEmptySlot.kt:56-58`）：横排模式特有口径，章已就绪
   但正文空白，文案提示切回竖排；通用空态给不出模式口径。
3. **通用空态** `Generic`（`InkEmptySlot.kt:60-62`）：无书 / 无章 / 空章 / 排版失败，最不
   具体，末位兜底。
4. **就绪** `Ready`（`InkEmptySlot.kt:63`）：不出任何整页空态层。

壳层只渲染裁决结果，不再各处各写 if：

- 通用空态块闸：`InkReaderShell.kt:440`（`genericEmptyVisible = emptySlot is Generic`）→
  `InkTextPageSurface.kt:109`（`genericEmptyVisible && state !is Ready`）；
- 横排正文空块闸：`InkReaderShell.kt:445`（`emptySlot as? HorizontalBody`）；
- NoCache 整页块闸：`InkReaderShell.kt:617`（`emptySlot as? OfflineNoCache`）；
- 装配层裁决：`InkReaderBook.kt:396-402`，结果经 `emptySlot` 传入壳（`InkReaderBook.kt:428`）。

## 三、三条边界用户看到什么

1. **离线无缓存**（断网 + 本章 0 缓存 + 失败信号）：只出 NoCache 整页空态——标题
   「这一章没有缓存」，说明「现在没有网络，本章也没下载过；联网后回到本章即可续读」，
   附「重试」按钮；通用等待文案与横排提示同时压住，不叠字。
2. **横排正文空**（横排 + 章就绪 + 正文全空白，非离线无缓存）：只出横排 BODY 文案——标题
   「本章暂无正文」，说明「横排只显示现代文段落；古籍竖排请切回竖排模式」；文字面通用
   EmptyContent 文案压住。竖排空章仍走通用出口，口径不变。
3. **排版失败 / 无章 / 无书**（无离线整页出口、非横排空提示）：只出文字面通用空态
   （`InkEmptyStates` 既有四态文案，排版失败可重试）；横排块与 NoCache 块不出。
4. **就绪**：三路整页空态全不出；顶部横幅（Retry / ReadingCache）不在本闸管辖，维持基线
   既有行为。

## 四、单测清单（纯 JVM，不测渲染）

`app/src/test/java/io/legado/app/ui/book/read/ink/InkEmptySlotArbitratorTest.kt`：

- `offline_no_cache_beats_horizontal_body_and_generic`：NoCache 同时叠横排提示 + 无章态，
  只裁决 OfflineNoCache，文案锚 `TITLE_NO_CACHE`，可重试；
- `offline_no_cache_suppresses_generic_layout_failed_too`：NoCache 压住 LayoutFailed 通用态；
- `horizontal_body_beats_generic_empty_content`：横排 BODY 压住通用 EmptyContent；
- `generic_falls_back_for_each_non_ready_state`：NoBook / NoChapter / EmptyContent /
  LayoutFailed 四类逐归 Generic，状态原样回带；
- `ready_emits_no_empty_slot`：就绪态裁决 Ready，三层整页空态都不出；
- `retry_banner_does_not_open_full_page_empty`：在线失败横幅态不串成 NoCache 整页空态；
- `reading_cache_banner_does_not_open_full_page_empty`：离线读缓存横幅态不出整页空态；
- `arbitration_always_returns_exactly_one_slot`：4 outcome × 2 bodyHint × 5 state 全矩阵，
  裁决结果恒为四个出口之一，不存在两路同时胜出的复合结果。

## 五、二三阶影响推演

- **会不会把该显示的空态抑制掉**：不会。每路出口的触发信号原样进裁决——NoCache 仍由
  `InkOfflinePolicy.hintOf` 判出，横排 BODY 仍由 `bodyEmptyHint` 判出，通用态仍由
  `textPageState()` 归类；裁决只决定「谁上屏」，不改变任何一路的命中条件。被压住的文案与
  胜出文案回答的是同一件事（这一页没内容），胜出者根因更具体；无一路边界在裁决里被漏判。
- **就绪态不受影响**：Ready 结果下文字面既有 `state !is Ready` 双闸仍在，正常翻页不闪空态；
  新增 `genericEmptyVisible` 参数默认 `true`，除本壳外无其他调用方，旧行为零变化。
- **横幅与整页空态不互斥**：Retry / ReadingCache 是顶部横幅（槽位在顶部、不占居中整页），
  基线即与正文 / 通用提示并存；本批只管整页居中三路，横幅口径一行未动。
- **残留风险**：NoCache 与横排 BODY 同时成立时横排提示被压住——NoCache 根因（断网无缓存）
  优先于模式提示，联网回本章后横排口径仍可再提示；若验收要求 NoCache 文案附带模式提示，
  再扩 `OfflineNoCache` 负载即可，裁决优先级不动。
- **未触碰**：`InkTextPageSurface` 排版内部、`VerticalPageView`、引擎页表；未新增裸色；
  未留旧参数兼容层（壳 `bodyEmptyHint` 形参已由 `emptySlot` 替换，唯一调用方同步改接）；
  未推 main，只推 `wip/zr-fb2`。
