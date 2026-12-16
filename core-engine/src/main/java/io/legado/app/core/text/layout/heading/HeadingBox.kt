package io.legado.app.core.text.layout.heading

import kotlin.math.floor

/** 副题相对正题的字号递减档（px）。 */
private const val SUBTITLE_SIZE_STEP = 2

/** 题下注相对副题再减一档（px）。 */
private const val NOTE_SIZE_STEP = 2

/** 题下注缩进：两个单字估宽，注文从版心内缩起。 */
private const val NOTE_INDENT_CHARS = 2

/** 每个字号档位对应的字号增量（px）。 */
private const val FONT_RANK_STEP = 2

/**
 * 排版规格：版心宽高、基准字号、单字估宽、行高、书写模式。尺寸全部由调用方注入，
 * 本件不读资产、不测量字形；真实字宽测量归渲染接线层。
 *
 * @property availableWidth 版心可用宽（px），横排居中与副题右对齐的总盘子。
 * @property availableHeight 版心可用高（px），竖排竖向居中的总盘子。
 * @property baseFontSize 基准字号（px），层级档位在此之上叠加。
 * @property charWidth 单字估宽（px）：题宽与缩进估算用。
 * @property lineHeight 单行行高（px）。
 * @property vertical 是否竖排；竖排题块沿版心高竖向居中。
 */
data class HeadingSpec(
    val availableWidth: Int,
    val availableHeight: Int,
    val baseFontSize: Int = 16,
    val charWidth: Int = 10,
    val lineHeight: Int = 20,
    val vertical: Boolean = false,
) {
    /** 单字估宽 ≤0 时不除零，退到最小字宽的保守口径。 */
    internal val safeCharWidth: Int get() = charWidth.coerceAtLeast(1)
}

/** 题字角色：正题 / 副题 / 题下注。 */
enum class HeadingRole { TITLE, SUBTITLE, NOTE }

/**
 * 一条落位题行：角色、文本、主轴偏移、交叉轴偏移、字号、缩进。
 *
 * @property primaryOffset 横排左空（px）；竖排留 0，竖向位置见 [crossOffset]。
 * @property crossOffset 竖排竖向居中偏移（px）；横排为行序号，供纵向叠乘。
 * @property fontSize 本行字号（px）。
 * @property indent 本行缩进（px）；正题与副题为 0，题下注内缩。
 */
data class LaidHeadingLine(
    val role: HeadingRole,
    val text: String,
    val primaryOffset: Int,
    val crossOffset: Int,
    val fontSize: Int,
    val indent: Int,
)

/**
 * 题字排布内核：卷题居中（横排按版心宽、竖排按版心高），字号按层级递增，
 * 副题小一号另起右对齐，题下注更小且缩进。纯几何与文本落位，不绑渲染。
 */
class HeadingBox {

    /** 执行排布；空标题直出空行列表，不产出版式。同一输入重复调用结果一致。 */
    fun layout(heading: Heading, spec: HeadingSpec): HeadingLayoutResult {
        if (heading.isBlank) return HeadingLayoutResult(heading, spec, emptyList())

        val lines = mutableListOf<LaidHeadingLine>()
        val titleFont = titleFontSize(heading.level, spec)
        val titleWidth = heading.title.length * spec.safeCharWidth

        // 居中口径：横排按版心宽算左空，竖排按版心高算竖向居中偏移；向下取整、不为负。
        val centerSpan = if (spec.vertical) spec.availableHeight else spec.availableWidth
        val centeredOffset = floor((centerSpan - titleWidth) / 2.0).toInt().coerceAtLeast(0)
        lines += LaidHeadingLine(
            role = HeadingRole.TITLE,
            text = heading.title,
            primaryOffset = if (spec.vertical) 0 else centeredOffset,
            crossOffset = if (spec.vertical) centeredOffset else 0,
            fontSize = titleFont,
            indent = 0,
        )

        if (heading.hasSubtitle) {
            val sub = heading.subtitle!!.trim()
            val subWidth = sub.length * spec.safeCharWidth
            // 副题另起一行、右对齐：左空 = 版心宽 − 副题宽，不为负。
            val subX = (spec.availableWidth - subWidth).coerceAtLeast(0)
            lines += LaidHeadingLine(
                role = HeadingRole.SUBTITLE,
                text = sub,
                primaryOffset = subX,
                crossOffset = lines.size,
                fontSize = titleFont - SUBTITLE_SIZE_STEP,
                indent = 0,
            )
        }

        if (heading.hasNote) {
            val note = heading.note!!.trim()
            val indent = NOTE_INDENT_CHARS * spec.safeCharWidth
            lines += LaidHeadingLine(
                role = HeadingRole.NOTE,
                text = note,
                primaryOffset = indent,
                crossOffset = lines.size,
                fontSize = titleFont - SUBTITLE_SIZE_STEP - NOTE_SIZE_STEP,
                indent = indent,
            )
        }

        return HeadingLayoutResult(heading, spec, lines.toList())
    }

    /** 正题字号：基准字号 + 层级档位差；档位差为层级 rank 乘一档步长。 */
    private fun titleFontSize(level: HeadingLevel, spec: HeadingSpec): Int =
        spec.baseFontSize + level.fontSizeRank * FONT_RANK_STEP
}

/**
 * 排版结果：原模型回指 + 规格 + 落位题行。分页与统计由后续件派生。
 */
data class HeadingLayoutResult(
    val heading: Heading,
    val spec: HeadingSpec,
    val lines: List<LaidHeadingLine>,
) {
    /** 落位题行数；空标题为 0。 */
    val lineCount: Int get() = lines.size
}
