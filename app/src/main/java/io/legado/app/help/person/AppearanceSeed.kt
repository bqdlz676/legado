package io.legado.app.help.person

/**
 * 逐章出场表（person_chapter_event）最小种子回填。
 *
 * 出场表本质是阅读副产物（见 [AppearanceTable] 类注释）：正常链路由阅读会话登记，
 * 冷启动为空。本种子只补三条可回源的公版典籍出场记录，保证无阅读会话时，
 * 「人物 → 书 / 章 / 首见句」这条查询链也能取到一条真实条目，而不是空表。
 *
 * 口径约束：
 * - personId 全部回指 [PersonDirectory] 已有种子人物，不另造主键、不另造第二套人物数据源；
 * - 首见句逐字出自所标篇卷，生卒/事件年份取人物种子已载年份，史书无载的不补；
 * - 出处标注到《史记》篇卷，URL 为中国哲学书电子化计划（ctext）对应篇页，公版可核。
 */
internal object AppearanceSeed {

    /** 一条种子出场记录 + 回源出处；[sourceUrl] 为空表示出处仅到典籍篇卷、未挂网页链接。 */
    data class SeedRecord(
        val record: AppearanceRecord,
        val sourceLabel: String,
        val sourceUrl: String?,
    )

    val records: List<SeedRecord> = listOf(
        SeedRecord(
            record = AppearanceRecord(
                personId = "seed:kongzi",
                bookId = "史记",
                chapterId = "shiji-47",
                order = 1,
                chapterTitle = "孔子世家",
                line = "孔子生鲁昌平乡陬邑",
                eventTime = "-551",
            ),
            sourceLabel = "《史记·卷四十七·孔子世家第十七》",
            sourceUrl = "https://ctext.org/shiji/kong-zi-shi-jia/zh",
        ),
        SeedRecord(
            record = AppearanceRecord(
                personId = "seed:xiangyu",
                bookId = "史记",
                chapterId = "shiji-7",
                order = 1,
                chapterTitle = "项羽本纪",
                line = "项籍者，下相人也，字羽",
                eventTime = "-232",
            ),
            sourceLabel = "《史记·卷七·项羽本纪第七》",
            sourceUrl = "https://ctext.org/shiji/xiang-yu-ben-ji/zh",
        ),
        SeedRecord(
            record = AppearanceRecord(
                personId = "seed:liubang",
                bookId = "史记",
                chapterId = "shiji-8",
                order = 1,
                chapterTitle = "高祖本纪",
                line = "高祖，沛丰邑中阳里人，姓刘氏，字季",
                eventTime = "-256",
            ),
            sourceLabel = "《史记·卷八·高祖本纪第八》",
            sourceUrl = "https://ctext.org/shiji/gao-zu-ben-ji/zh",
        ),
    )
}
