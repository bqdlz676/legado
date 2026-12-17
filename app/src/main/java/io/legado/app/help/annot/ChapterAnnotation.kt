package io.legado.app.help.annot

/**
 * 章句注释 · 纯函数模型（切片-04 §8「注释/批注播放」）。
 *
 * 〔为什么不依赖排版实体〕本文件只收字符偏移 / 区间 / 拼接这类纯值与纯判定，
 * 不引 Android、不引 Compose；引擎 [io.legado.app.ui.book.read.page.entities.TextChapter]
 * 经壳层适配成 [AnnotationPageSnapshot] 喂进来，纯函数可在 JVM 单测里直接造夹具验证。
 *
 * 〔区间口径〕start/end 为章节内字符偏移半开区间 `[start, end)`：与分页行的
 * `chapterPosition..chapterPosition+length` 同口径，命中判定统一用 `until`，避免端点重复归属。
 */

/** 章节内通用注本标签：条目未标 edition、前缀又拆不出注本名时回落，不冒充某家注。 */
const val ANNOTATION_GENERIC_EDITION: String = "注"

/**
 * 注释条淡入 / 淡出时长（毫秒）。规格 §8：偏移变化后注释条淡出 200ms → 查新注 → 淡入 200ms。
 * 〔为什么单独立常量〕既有 [io.legado.app.ui.book.read.ink.InkTokens] 时长档里 200ms 属遮罩档，
 * 语义不同；本常量是注释条轮替节奏的唯一真源，UI 与单测都从这里取，不在调用处写裸 200。
 */
const val ANNOTATION_BAR_FADE_MS: Int = 200

/**
 * 注本枚举：规格 §8 选择器列出的常见注本。
 *
 * 数据里若出现未枚举的注本标签（别家注 / 疏），按原文标签保留追加，不强压回这三档；
 * 枚举只承担「已知注本」的默认排序与展示兜底。
 */
enum class AnnotationEdition(val label: String) {
    /** 《春秋左传》杜预注（公版）。 */
    DU_YU("杜预注"),

    /** 《春秋左传》孔颖达疏（公版）。 */
    KONG_YINGDA("孔颖达疏"),

    /** 杨伯峻《春秋左传注》。 */
    YANG_BOJUN("杨伯峻注");

    companion object {
        /** 已知注本名标签，按枚举顺序；选择器默认全集。 */
        val knownLabels: List<String> get() = entries.map { it.label }

        /** 规整外部注本标签：去空白；空串回落 [ANNOTATION_GENERIC_EDITION]。 */
        fun normalize(raw: String?): String =
            raw?.trim().orEmpty().ifEmpty { ANNOTATION_GENERIC_EDITION }
    }
}

/**
 * 章句注释条目。
 *
 * @param start 区间首字在章节内的字符偏移（含）。
 * @param end 区间尾字偏移（不含）。
 * @param text 注文正文；不含「【注本】」前缀，前缀在解析层拆到 [edition]。
 * @param edition 注本名标签，见 [AnnotationEdition]；未知名目保留原文。
 */
data class ChapterAnnotation(
    val start: Int,
    val end: Int,
    val text: String,
    val edition: String,
)

/** 分页快照一行：[chapterOffset] 为首字章节偏移，[length] 为行内字数（含标点）。 */
data class AnnotationLineSnapshot(
    val chapterOffset: Int,
    val length: Int,
)

/** 分页快照一页：[index] 为页序号，[lines] 按视觉行序。 */
data class AnnotationPageSnapshot(
    val index: Int,
    val lines: List<AnnotationLineSnapshot>,
)

/** 偏移定位结果：落在 [pageIndex] 页 [lineIndex] 行，行首偏移 [chapterOffset]；定位不到为 null。 */
data class AnnotationPageLine(
    val pageIndex: Int,
    val lineIndex: Int,
    val chapterOffset: Int,
)

/**
 * 注释条纯判定 / 映射 / 拼接收口；全部无副作用，便于 JVM 单测逐项回源。
 */
object AnnotationLayout {

    /**
     * 把章节字符偏移映射到「页号 + 行号」。
     *
     * @param chapterOffset 章节内字符偏移。
     * @param pages 分页快照；空表 / 偏移落在行缝外返回 null（调用方按「无定位」兜底，不猜最近行）。
     */
    fun offsetToPageLine(
        chapterOffset: Int,
        pages: List<AnnotationPageSnapshot>,
    ): AnnotationPageLine? {
        pages.forEachIndexed { pageIndex, page ->
            page.lines.forEachIndexed { lineIndex, line ->
                if (chapterOffset in line.chapterOffset until line.chapterOffset + line.length) {
                    return AnnotationPageLine(pageIndex, lineIndex, line.chapterOffset)
                }
            }
        }
        return null
    }

    /** 命中判定：第一条区间覆盖偏移的注释；无命中返回 null。区间半开 [start, end)。 */
    fun annotationAt(offset: Int, annotations: List<ChapterAnnotation>): ChapterAnnotation? =
        annotations.firstOrNull { offset in it.start until it.end }

    /** 命中偏移的全部注释（同一段多本注并存时都保留，供注本筛选）。 */
    fun annotationsAt(offset: Int, annotations: List<ChapterAnnotation>): List<ChapterAnnotation> =
        annotations.filter { offset in it.start until it.end }

    /**
     * 多选注本拼接：按入参顺序过滤已勾选注本，逐条拼成「【注本】注文」，条间换行。
     *
     * 〔规格口径〕§8：勾选一个或多个——底部注释条自动拼接多本注释，按注本名分隔。
     * 未勾选任何注本 / 命中为空 / 过滤后为空 → 返空串，UI 据此收起条体，不占位、不冒充有注。
     */
    fun combineEditions(
        annotations: List<ChapterAnnotation>,
        selectedEditions: Set<String>,
    ): String {
        if (annotations.isEmpty() || selectedEditions.isEmpty()) return ""
        val picked = annotations.filter { it.edition in selectedEditions }
        if (picked.isEmpty()) return ""
        return picked.joinToString("\n") { "【${it.edition}】${it.text}" }
    }

    /** 注本标签去重保序：选择器条目与默认勾选集合同一口径。 */
    fun availableEditions(annotations: List<ChapterAnnotation>): List<String> =
        annotations.map { it.edition }.distinct()
}
