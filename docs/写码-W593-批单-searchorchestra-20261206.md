# 写码-W593 搜索结果编排层交付报告 2026-12-06
范围：纯 JVM Kotlin，只新增 core/search/orchestra 三包 12 生产件 + 3 测试件；未改既有件、未 git 写、未本地编译、未联网。
DUP: 只做多源结果合并/去重/排序/加成/高亮/分页编排，不重做既有召回引擎、分词与打分；既有 SearchHit/Scorer/SearchPaging 能力不重写。

## 生产件清单（12）
- merge/HitItem.kt：来源·书 id·章节·偏移·片段·原始得分·观测时刻，不可变纯数据。
- merge/MergeHits.kt：同书同章同偏移视为同一条，保留最高分，同分留先出现者，按首次出现稳定序。
- merge/MergeLimit.kt：每书上限 + 全局上限两档，超限按得分裁；上限 ≤0 视为不限制。
- merge/MergeTrace.kt：输入数/去重数/按书保留/两档裁剪计数留痕，快照不可变。
- rank/ScoreNorm.kt：源内 min-max 归一 0..1，源权重可配；权重 0 压零，源内全同分取中性 0.5。
- rank/RankOrder.kt：加成后降序；同分时间倒序，再 bookId/章节/偏移稳定兜底。
- rank/RankBoost.kt：书架/在读/最近读逐档加成，maxBoost 硬上限截断，最终分钳 0..1。
- rank/RankExplain.kt：原始分→归一→权重→加成→最终分逐档拆解，附排查备注。
- view/HitSnippet.kt：命中词前后各 N 字，刀口补到最近词界不截词，越界下标钳进正文。
- view/HitHighlight.kt：半开区间，重叠合并、相接保留，非法丢弃、越界钳进片段长度。
- view/HitPage.kt：页宽/总页数，末页不足照出；页宽非正兜底 1，越界页码夹取。
- view/HitEmpty.kt：空态三封闭原因 + 建议词编排（历史优先、去重、剔原词），建议恒非空禁裸奔。

## 规则口径
时间由 nowMs 入参注入，不取系统钟；纯函数同参同果；空输入出空表/空态不抛异常。
不读 IO/文件/协程/日志/随机；归一除零取中性值；新逻辑只编排不回改既有检索件。

## 测试条数（org.junit，禁 kotlin.test）
- merge/MergeOrchestraTest.kt 7 件 32 断言（≥11）：同位置去重取高分、同分留先现、异位置不重排、每书裁低分、全局跨书裁剪、零/负上限不限、空输入零痕。
- rank/RankOrchestraTest.kt 11 件 28 断言（≥11）：min-max 归一、全同分 0.5、权重 0 归零、权重放大钳顶、分数降序、同分时间倒序、bookId 兜底、加成叠加、触顶截断、无位归零、解释拆解备注。
- view/ViewOrchestraTest.kt 13 件 49 断言（≥11）：片段窗口与本地区间、空正文、越界钳进、不截词、重叠合并、相接分开、非法/越界区间、总页数与末页、页宽兜底、空列表分页、建议词剔重、兜底建议、空查询不可重试。

## 未验证项
编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与期望值待 CI 轮验；本层尚无生产调用方。
RECEIPT: W593 | 12 生产件 + 3 测试件 | 测试 32/28/49 断言 | 未验证：CI 编译与执行
RECEIPT: 锚点回源 docs/清点-功能面总账-20261206.md:12（搜索未入库 2 件）、:47（进度守卫未入库 5 件）；既有件 query/SearchResult.kt、query/Scorer.kt、SearchPaging.kt
RECEIPT: 适用条款 core 零平台依赖、时间入参化、只新增不改既有、禁本地编译禁联网禁 commit/push/add
