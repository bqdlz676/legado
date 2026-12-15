package io.legado.app.ui2.shelfpage.state

/**
 * 数据源 → [RawSpineEntry] 纯映射（四段链第〇段：宿主书卷流归一为生产者入参）。
 *
 * 〔为什么不碰 Room / Compose〕
 * 本件只收原始字段拼成的 [SourceBookRecord]，不引用 Room 实体也不引用 Compose 类型，
 * 普通 JVM 单测可直接喂确定入参断言确定输出；Room 实体 → record 的薄适配归宿主包。
 *
 * 〔归一口径〕
 *  - 进度 = 已读章序 / 总章数，总章数未知回落 0；NaN / 越界夹到 [0,1]（与 ShelfBook 二次归一兜底一致）；
 *  - 未读章数负数收敛为 0；
 *  - 封面种子取 id + 书名的稳定哈希，禁 Random，同书同种子；
 *  - 数据层不再带脊宽：渲染宽度由 [ShelfSpineTokens.spineWidthDp] 按屏宽现算。
 */

/** 宿主书卷拆出的书脊入参字段（Room 实体的纯数据快照，便于 JVM 直测）。 */
data class SourceBookRecord(
    val id: String,
    val title: String,
    val author: String,
    val durChapterIndex: Int,
    val totalChapterNum: Int,
    val unread: Int,
)

/** 书卷原始记录 → 书脊原始条目映射器（纯 JVM）。 */
object ShelfSpineSource {

    /** 单条记录归一为 [RawSpineEntry]；空白 id 回落书名，再回落作者，保证身份键非空。 */
    fun entry(record: SourceBookRecord): RawSpineEntry {
        val id = record.id.ifBlank { record.title }.ifBlank { record.author }
        return RawSpineEntry(
            id = id.trim(),
            title = record.title.trim(),
            author = record.author.trim(),
            coverSeed = stableSeed(id, record.title),
            progress = progressOf(record.durChapterIndex, record.totalChapterNum),
            unread = record.unread.coerceAtLeast(0),
            spineWidthDp = 0f,
        )
    }

    /** 批量映射；原列表不改，返回新列表。 */
    fun entries(records: List<SourceBookRecord>): List<RawSpineEntry> =
        records.map(::entry)

    /**
     * 章节口径进度：已读章序 + 1 / 总章数；总章数 ≤ 0 回落 0；非有限 / 越界夹到 [0,1]。
     * 与主卡片 ShelfBookMath.progressOf 同口径，书脊侧不另写一把尺子。
     */
    fun progressOf(durChapterIndex: Int, totalChapterNum: Int): Float {
        if (totalChapterNum <= 0) return 0f
        val raw = (durChapterIndex + 1).toFloat() / totalChapterNum
        return when {
            raw.isNaN() -> 0f
            raw < 0f -> 0f
            raw > 1f -> 1f
            else -> raw
        }
    }

    /** 确定性封面种子：id 哈希叠书名哈希，取非负 Long；同书同种子，不用 Random。 */
    fun stableSeed(id: String, title: String): Long {
        val h = id.hashCode().toLong() * 31L + title.hashCode().toLong()
        return h and 0x7FFFFFFFFFFFFFFFL
    }
}
