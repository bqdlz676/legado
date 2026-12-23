package io.legado.app.ui.book.info

import io.legado.app.ui.components.InkIconSet

/**
 * 文件类型 → 矢量图标映射（切片-24 `FILE_TYPES` 落点）。
 *
 * 为什么映射单独收成纯 JVM 对象：详情页徽章只按归一化后缀取图标，后缀归一化规则与
 * 图标对应关系由普通 JVM 单测钉在本对象上，不依赖 Android runtime、不测像素。
 *
 * 语义对应（切片-24 文件类型三件：epub / txt / pdf，细线方框内各装小字 e / 横线 / 圆点）：
 *  - [EPUB] → [InkIconSet.TYPE_EPUB]；[TXT] → [InkIconSet.TYPE_TXT]；[PDF] → [InkIconSet.TYPE_PDF]。
 *
 * 回落：umd / mobi / azw3 / 音频 / 视频 / 在线书源等无登记图标类型返回 null，徽章整体不出现，
 * 不拿 txt 方框顶替其他格式。
 */
object FileTypeIcons {

    /** 归一化后缀常量（小写、去点），与界面侧折算口径一致。 */
    const val EPUB: String = "epub"
    const val TXT: String = "txt"
    const val PDF: String = "pdf"

    /** 后缀 → 图标；空 / 未知后缀返回 null。入参不区分大小写、容忍前导点号。 */
    fun iconFor(suffix: String?): Int? {
        val normalized = suffix
            ?.trim()
            ?.lowercase()
            ?.removePrefix(".")
            ?: return null
        return when (normalized) {
            EPUB -> InkIconSet.TYPE_EPUB
            TXT -> InkIconSet.TYPE_TXT
            PDF -> InkIconSet.TYPE_PDF
            else -> null
        }
    }

    /** 三类已知后缀按固定顺序陈列的图标清单，供单测断言三枚齐全、不重复。 */
    val ordered: List<Int> = listOf(EPUB, TXT, PDF).map { iconFor(it)!! }
}
