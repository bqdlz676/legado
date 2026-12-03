package io.legado.app.core.text.layout.spread

/**
 * 松手去向：向前翻 / 向后翻 / 原位留住。
 */
enum class ReleaseVerdict {

    /** 向前（下一页）。 */
    FORWARD,

    /** 向后（上一页）。 */
    BACK,

    /** 边界被拒或弹回原位，不换页。 */
    STAY,
}

/**
 * 松手判定结果：去向、目标页序号、是否需要播翻页动画。
 *
 * @property verdict 松手去向。
 * @property targetPage 目标页序号（0 起）；被拒时回落到合法边界页。
 * @property animate 是否需要翻页动画；边界被拒 / 弹回原位不播。
 */
data class ReleaseDecision(
    val verdict: ReleaseVerdict,
    val targetPage: Int,
    val animate: Boolean,
) {

    companion object {

        /**
         * 按拖拽进度与抬手速度判去向。
         *
         * 〔速度覆盖口径〕速度绝对值超过 [velocityThreshold] 时，方向由速度定，
         * 盖过进度落位：快速甩动即使进度没过半也按甩动方向翻；速度在阈值内才看进度。
         *
         * 〔边界口径〕首页向后、末页向前一律拒绝：去向回落到原位页，[animate] 为 `false`，
         * 不吐越界目标序号。
         *
         * @param currentPage 当前页序号（0 起）。
         * @param totalPages 总页数；非正按 0 钳制。
         * @param progress 拖拽进度 0..1；越界先钳制再参与判定。
         * @param velocity 抬手速度：正向前、负向后，量级为速度阈值口径。
         * @param forwardThreshold 进度过半阈值；`<` 阈值判弹回，`≥` 阈值判翻过去。
         * @param velocityThreshold 速度覆盖阈值；负值按 0 钳制。
         */
        fun decide(
            currentPage: Int,
            totalPages: Int,
            progress: Float,
            velocity: Float,
            forwardThreshold: Float = 0.5f,
            velocityThreshold: Float = 0.1f,
        ): ReleaseDecision {
            val safeTotal = totalPages.coerceAtLeast(0)
            val safeCurrent = currentPage.coerceIn(0, (safeTotal - 1).coerceAtLeast(0))
            val p = progress.coerceIn(0f, 1f)
            val threshold = forwardThreshold.coerceIn(0f, 1f)
            val vThresh = velocityThreshold.coerceAtLeast(0f)

            val direction = when {
                velocity > vThresh -> ReleaseVerdict.FORWARD
                velocity < -vThresh -> ReleaseVerdict.BACK
                p >= threshold -> ReleaseVerdict.FORWARD
                else -> ReleaseVerdict.BACK
            }

            return when (direction) {
                ReleaseVerdict.FORWARD -> {
                    if (safeCurrent >= safeTotal - 1) {
                        ReleaseDecision(ReleaseVerdict.STAY, safeCurrent, animate = false)
                    } else {
                        ReleaseDecision(ReleaseVerdict.FORWARD, safeCurrent + 1, animate = true)
                    }
                }

                ReleaseVerdict.BACK -> {
                    if (safeCurrent <= 0) {
                        ReleaseDecision(ReleaseVerdict.STAY, targetPage = 0, animate = false)
                    } else {
                        ReleaseDecision(ReleaseVerdict.BACK, safeCurrent - 1, animate = true)
                    }
                }

                ReleaseVerdict.STAY -> ReleaseDecision(ReleaseVerdict.STAY, safeCurrent, animate = false)
            }
        }
    }
}
