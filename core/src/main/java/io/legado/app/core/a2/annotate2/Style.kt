package io.legado.app.core.a2.annotate2

/**
 * 标注样式三级优先级。
 *
 * 为什么排这个序：下划线最轻，只做痕迹提示；高亮是视觉强调，压过下划线；批注带
 * 评注内容，权重最高，应压过前两者。rank 大者覆盖小者。
 */
enum class StyleLevel(val rank: Int) {
    UNDERLINE(0),
    HIGHLIGHT(1),
    ANNOTATION(2),
}

/**
 * 一条标注样式。
 *
 * @param level 优先级级别
 * @param label 样式标签，回显给上层渲染
 */
data class AnnotationStyle(
    val level: StyleLevel,
    val label: String,
)

/** 样式冲突决议结果。 */
enum class StyleDecision {
    /** 来者级别更高，覆盖既有。 */
    UPGRADE_INCOMING,

    /** 来者级别更低，拒绝降级，保留既有。 */
    DOWNGRADE_REJECTED,

    /** 同级相叠，无客观高低序，保留先入者。 */
    CONFLICT_KEEP_FIRST,
}

/** 样式决议回执：裁决结论、胜出样式、是否同级冲突。 */
data class StyleResolution(
    val decision: StyleDecision,
    val winner: AnnotationStyle,
    val conflict: Boolean,
)

/**
 * 标注样式优先级裁决。
 *
 * 为什么同级保留先入者：同级样式之间没有客观高低序，后到的一条不具备覆盖先到一条的
 * 依据；先入者是读者先打下的判断，若被后入静默抹掉，初判就丢失且无法追溯。同级冲突
 * 因此只标记、不覆盖，胜负归先入者，后入信息交上层另行并列展示。
 */
object StyleResolver {

    /**
     * 裁决既有样式与新到样式。
     *
     * @param existing 先入样式（既有标注）
     * @param incoming 后到样式（新到标注）
     */
    fun resolve(existing: AnnotationStyle, incoming: AnnotationStyle): StyleResolution {
        val cmp = incoming.level.rank.compareTo(existing.level.rank)
        return when {
            cmp > 0 -> StyleResolution(
                decision = StyleDecision.UPGRADE_INCOMING,
                winner = incoming,
                conflict = false,
            )
            cmp < 0 -> StyleResolution(
                decision = StyleDecision.DOWNGRADE_REJECTED,
                winner = existing,
                conflict = false,
            )
            else -> StyleResolution(
                decision = StyleDecision.CONFLICT_KEEP_FIRST,
                winner = existing,
                conflict = true,
            )
        }
    }
}
