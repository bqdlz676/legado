package io.legado.app.core.compute.card

/**
 * 为什么需要它：一批摘录导出图片前，需要一份有序的纯数据任务清单——建议文件名、目标像素
 * 尺寸、去重键，供接线层逐任务落盘。本件不访问文件系统、不建目录、不读时钟，文件名只给
 * 建议串；去重键保留可回源的原文拼接，不做不可逆哈希压缩。
 */

/** 一条导出任务（不可变纯数据）。 */
data class ExportTask(
    /** 在保留序列中的任务序号（从 0 起，供文件名与进度对齐）。 */
    val taskIndex: Int,

    /** 原始输入位置；被去重跳过的条目不进结果表，保留原位便于回源。 */
    val sourceIndex: Int,

    /** 建议文件名（含扩展名）；非法文件名字符已替换为下划线。 */
    val suggestedFileName: String,

    /** 目标宽高比预设。 */
    val preset: CardPreset,

    /** 目标宽（px）。 */
    val widthPx: Int,

    /** 目标高（px）。 */
    val heightPx: Int,

    /** 去重键：书名 · 章节 · 正文归一化拼接，可回源比对。 */
    val dedupeKey: String,
)

/** 导出源条目；只承载计划所需字段，避免计划层反向依赖 host 模型。 */
data class ExportSource(
    val bookTitle: String,
    val chapterTitle: String,
    val text: String,
)

/** 批量排计划入口：顺序保留、同键去重、尺寸随预设。 */
object ExportPlanner {

    /** 导出图片扩展名（建议名后缀，不落盘不改文件）。 */
    const val FILE_EXT: String = ".png"

    /** 文件名字段非法字符：非字母 / 数字 / 下划线 / 连字符一律替换（数字按 ASCII 档）。 */
    private val ILLEGAL_FILE_CHARS: Regex = Regex("[^\\p{L}0-9_-]")

    /**
     * 批量排计划。
     * @param sources 源条目序列；空表返回空表。
     * @param preset 目标预设尺寸档。
     * @param baseWidthPx 基准卡宽（px）。
     * @return 有序任务表；同一 [dedupeKey] 只保留首次出现，重复条目不进结果表。
     */
    fun plan(
        sources: List<ExportSource>,
        preset: CardPreset,
        baseWidthPx: Int,
    ): List<ExportTask> {
        val (w, h) = CardCrop.sizeOf(preset, baseWidthPx)
        val seen = HashSet<String>()
        val tasks = mutableListOf<ExportTask>()
        sources.forEachIndexed { i, src ->
            val key = dedupeKey(src)
            if (!seen.add(key)) return@forEachIndexed
            tasks += ExportTask(
                taskIndex = tasks.size,
                sourceIndex = i,
                suggestedFileName = fileName(src.bookTitle, tasks.size),
                preset = preset,
                widthPx = w,
                heightPx = h,
                dedupeKey = key,
            )
        }
        return tasks
    }

    /** 去重键：三段各自去空白后用竖线拼接；空白段参与拼接，保证「同书异章」不撞键。 */
    fun dedupeKey(src: ExportSource): String =
        "${src.bookTitle.trim()}|${src.chapterTitle.trim()}|${src.text.trim()}"

    /** 建议文件名：`摘录_书名_序号.png`；书名清洗后为空时落「未命名」。 */
    internal fun fileName(book: String, taskIndex: Int): String {
        val safe = book.trim().replace(ILLEGAL_FILE_CHARS, "_").ifEmpty { "未命名" }
        return "摘录_${safe}_${taskIndex + 1}$FILE_EXT"
    }
}
