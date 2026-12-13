package io.legado.app.ui.book.explore

/**
 * 落文 · 搜索 / 发现结果行只读快照（纯数据契约）。
 *
 * 〔为什么是纯数据〕本件不引 Compose runtime / Android 框架，JVM 单测可直接构造并断言
 * 序位、可见性、档位、方向；Composable 只负责把业务指针快照写入 [BookRowUiState]，
 * 不在本件内做布局裁决。
 *
 * 序位口径取自旧链（证据见 `docs/研究/接线/接线-R67.md`）：
 * - 旧布局 `item_search.xml`：封面 → 书架圆点 → 阅读记录圆点 → 书名 → 来源数徽标；
 *   元信息链 书名 → 作者 → 分类标签行 → 最新章 → 简介。
 * - 旧适配器 `SearchAdapter.bind`：徽标值 = `SearchBook.origins.size`；
 *   书架圆点可见 = 已在书架；记录圆点可见 = 不在书架且有阅读记录；最新章 / 标签空则隐藏。
 */
data class BookRowUiState(
    /** 书名（旧 `tv_name`） */
    val name: String,
    /** 作者行文案（旧 `tv_author`，已套 `author_show` 模板） */
    val author: String,
    /** 最新章标题原文；null / 空串表示旧 `tv_lasted` gone */
    val latestChapterTitle: String?,
    /** 简介文案（旧 `tv_introduce`，已套简介兜底模板） */
    val intro: String,
    /** 分类标签（旧 `ll_kind` / `SearchBook.getKindList()`） */
    val kinds: List<String>,
    /** 书架圆点可见（旧 `iv_in_bookshelf`） */
    val shelfIndicatorVisible: Boolean,
    /** 阅读记录圆点可见（旧 `iv_read_record`） */
    val recordIndicatorVisible: Boolean,
    /** 来源数徽标值（旧 `bv_originCount` = `SearchBook.origins.size`）；0 时徽标按旧口径隐藏 */
    val originCount: Int,
    /** 当前布局方向是否 RTL；来自 `LocalLayoutDirection`，参与标题行序位裁决 */
    val isRtl: Boolean,
    /** 标题行子项序位（旧链：封面 → 书架圆点 → 记录圆点 → 书名 → 徽标） */
    val titleRow: List<TitleSlot>,
    /** 元信息行自上而下序位（旧链：作者 → 标签 → 最新章 → 简介） */
    val metadataOrder: List<MetadataSlot>,
    /** 简介最大行数档位（旧 `tv_introduce` `maxLines=3`） */
    val introMaxLines: Int,
    /** 封面是否垂直居中对齐（旧 `iv_cover` `verticalBias=0.5`） */
    val coverVerticalCentered: Boolean,
    /** 封面宽档位 dp（旧 `iv_cover` 80dp） */
    val coverWidthDp: Int,
    /** 封面高档位 dp（旧 `iv_cover` 110dp） */
    val coverHeightDp: Int,
) {

    /** 标题行子项（旧 `item_search.xml` 标题行节点） */
    enum class TitleSlot {
        /** `iv_cover` */
        Cover,

        /** `iv_in_bookshelf` 书架圆点 */
        ShelfIndicator,

        /** `iv_read_record` 阅读记录圆点 */
        RecordIndicator,

        /** `tv_name` 书名 */
        Name,

        /** `bv_originCount` 来源数徽标 */
        OriginBadge,
    }

    /** 元信息行子项（旧 `item_search.xml` 元信息链节点） */
    enum class MetadataSlot {
        /** `tv_author` */
        Author,

        /** `ll_kind` 分类标签独立行 */
        Labels,

        /** `tv_lasted` 最新章 */
        Lasted,

        /** `tv_introduce` 简介 */
        Intro,
    }

    companion object {
        /** 简介最大行数（旧 XML `item_search.xml:130` `maxLines="3"`） */
        const val INTRO_MAX_LINES: Int = 3

        /** 封面宽档位 dp（旧 XML `item_search.xml:11` `layout_width="80dp"`） */
        const val COVER_WIDTH_DP: Int = 80

        /** 封面高档位 dp（旧 XML `item_search.xml:12` `layout_height="110dp"`） */
        const val COVER_HEIGHT_DP: Int = 110

        /** 标题行旧链序位（LTR 口径；RTL 下 Compose 按 start/end 自动镜像，枚举序位不变） */
        val titleRowChain: List<TitleSlot> = listOf(
            TitleSlot.Cover,
            TitleSlot.ShelfIndicator,
            TitleSlot.RecordIndicator,
            TitleSlot.Name,
            TitleSlot.OriginBadge,
        )

        /** 元信息旧链序位：author → kind → lasted → introduce */
        val metadataChain: List<MetadataSlot> = listOf(
            MetadataSlot.Author,
            MetadataSlot.Labels,
            MetadataSlot.Lasted,
            MetadataSlot.Intro,
        )

        /**
         * 业务指针 → 纯快照。
         *
         * @param name 书名
         * @param author 作者行文案（外层已套模板）
         * @param latestChapterTitle 最新章标题；空归一为 null（旧 `tv_lasted` gone）
         * @param intro 简介文案（外层已套兜底模板）
         * @param kinds 分类标签
         * @param shelfIndicatorVisible 书架圆点可见
         * @param recordIndicatorVisible 阅读记录圆点可见
         * @param originCount 来源数（`SearchBook.origins.size`）
         * @param isRtl 当前是否 RTL 布局
         */
        fun from(
            name: String,
            author: String,
            latestChapterTitle: String?,
            intro: String,
            kinds: List<String>,
            shelfIndicatorVisible: Boolean,
            recordIndicatorVisible: Boolean,
            originCount: Int,
            isRtl: Boolean,
        ): BookRowUiState = BookRowUiState(
            name = name,
            author = author,
            latestChapterTitle = latestChapterTitle?.takeIf { it.isNotEmpty() },
            intro = intro,
            kinds = kinds,
            shelfIndicatorVisible = shelfIndicatorVisible,
            recordIndicatorVisible = recordIndicatorVisible,
            originCount = originCount,
            isRtl = isRtl,
            titleRow = titleRowChain,
            metadataOrder = metadataChain,
            introMaxLines = INTRO_MAX_LINES,
            coverVerticalCentered = true,
            coverWidthDp = COVER_WIDTH_DP,
            coverHeightDp = COVER_HEIGHT_DP,
        )
    }
}
