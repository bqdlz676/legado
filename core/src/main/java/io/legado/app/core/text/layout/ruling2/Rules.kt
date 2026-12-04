package io.legado.app.core.text.layout.ruling2

/**
 * 界栏三型：乌丝栏、朱丝栏、素界。
 *
 * 〔为什么每型各留线宽与留白〕三型墨色分量不同：朱色抢眼，线粗一档就要把栏缝
 * 收窄，免得两条朱线把正文挤成细条；素界不落线，线宽记零，只保留栏位供对齐。
 * 数值是排版侧默认档，主题色与用户偏好由上层覆盖，本件不持色值、不绑平台。
 *
 * @property lineWidthPx 界行线宽（px）；素界为零。
 * @property gapPx 栏间留白（px），随型取值。
 */
enum class RulingKind(
    val lineWidthPx: Int,
    val gapPx: Int,
) {
    /** 乌丝栏：墨色界行，线取最细一档，栏缝按竖排常规留白。 */
    WUSI_BAR(1, 4),

    /** 朱丝栏：朱色界行，视觉分量重，线粗一档，栏缝相应收窄让出版面。 */
    ZHSI_BAR(2, 3),

    /** 素界：不画界行，线宽记零；留白同乌丝栏，保证栏位仍可对齐。 */
    PLAIN(0, 4),
}

/**
 * 解析后的界栏样式：定型 + 是否回落标记。
 *
 * @property kind 三型之一；未识别名号回落 [RulingKind.PLAIN]。
 * @property assumed 名号未命中三型、靠素界兜底时置真；上层据此提示「界栏样式未识别」。
 */
data class RuleStyle(
    val kind: RulingKind,
    val assumed: Boolean,
) {
    /** 界行线宽（px），随型取值；素界为零。 */
    val lineWidthPx: Int get() = kind.lineWidthPx

    /** 栏间留白（px），随型取值。 */
    val gapPx: Int get() = kind.gapPx

    companion object {

        /**
         * 按名号解析界栏型。名号命中三型（忽略大小写）即用该型；未命中时回落素界
         * 并置 [assumed]。〔为什么回落而不是抛〕坏数据只降级不显形，宁可用素界兜住
         * 版面，也不让排版链路因一个未知样式中断。
         */
        fun resolve(name: String): RuleStyle {
            val match = RulingKind.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: return RuleStyle(RulingKind.PLAIN, assumed = true)
            return RuleStyle(match, assumed = false)
        }
    }
}
