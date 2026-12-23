# 写码-W568-批单-excerptcard-20261206

## 1 产出
- 目录 `core/src/main/java/io/legado/app/core/host/excerptcard/`（只新增，未改未删既有文件）：
  - `ExcerptCardModel.kt` 58 行：`ExcerptCard`、`CardStyle{Silk,Ink,Paper}`、`CardRender`、`CardOptions`。
  - `ExcerptCardHost.kt` 83 行：`build` / `batch` / `validate`，内置 `stats` 累计计数。
  - `ExcerptCardStats.kt` 73 行：`CardStatsSnapshot(built, truncated, rejected)` + `ExcerptCardStats`（bumpBuilt/bumpTruncated/bumpRejected/merge/snapshot）。
- 测试 `core/src/test/java/io/legado/app/core/host/excerptcard/ExcerptCardTest.kt` 192 行，19 条（判据 ≥14）。
- 体例：纯 Kotlin 纯 JVM；无 android/androidx/协程/IO/日志/时钟/随机；org.junit 4，未引 kotlin.test。

## 2 截断与校验规则
- maxChars 夹取 20..2000；正文超上限按字符截断并追加「…」，计 truncated。
- 批注仅在 showNote 为真且去空白非空时另起一行「注：」拼入；空白批注忽略该开关。
- footer = 书名 · 章节 · 时间戳文本；时间戳由入参 formatMs(Long)→String 透传，Host 不读系统钟。
- batch 空表返回空表，顺序与入参一致。
- validate：空书名「书名不能为空」、空正文「正文不能为空」、批注超 500 字「批注超出最大长度 500 字」，各一条；全通过返回空表。
- 三种 style 只作外部渲染标记，不改变 title/body/footer 文本。

## 3 判据锚点（测试覆盖，@Test 起始行）
- 截断与省略号 → :32；未截断原样 → :42；下限夹 20 → :50；上限夹 2000 → :58。
- 空白批注忽略 → :66；非空批注拼入 → :74；showNote 关 → :81。
- footer 拼接 → :88；formatMs 透传时间戳不读钟 → :95；batch 空表 → :104；batch 顺序与计数 → :110。
- validate 空书名 → :120；空正文 → :128；超长批注 → :135；全通过空表 → :144。
- 三 style 文本一致 → :151；Stats 三计数自增 → :161；merge 不改写原组 → :173；快照不可变 → :183。

## 4 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc，未跑语法闸。
- 未联网、未改既有文件；Host 不做去重、不持久化、不发请求。
- 已知取舍：截断按字符 take；批注长度只在 validate 校验，渲染时不再二次截断。

## 判重
DUP: `core/compute/ExcerptCardLayout.kt`（W67 摘录卡排版规划器，类名为 ExcerptCardLayout/ExcerptCardSpec/ExcerptCardLayoutSnapshot/Result，职责是三段排版与档位缩放）；本包 ExcerptCard* 为卡片数据生成与校验，包路径、类名、职责、语义未全确凿，按只新增处置，判废 0、对照组 0。

RECEIPT: W568 | 新建 3+1 | 测试 19 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W568-批单-excerptcard-20261206.md
