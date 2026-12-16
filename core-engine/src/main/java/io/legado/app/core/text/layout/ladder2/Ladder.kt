package io.legado.app.core.text.layout.ladder2

/**
 * 一级阶梯档：落定层级与其生效参数 + 本档被裁决留下的标记。
 *
 * @property depth 本档层级。
 * @property sizeScale 生效字号倍率。
 * @property gapBeforeLines 生效题前空行。
 * @property keepWithNextLines 连带正文行数。
 * @property forced 下级倍率倒挂，已被强制压到上一档减一步长。
 * @property inverted 本档与上级题前间距倒挂，两档间距已交换。
 * @property tooSmall 末档倍率跌破正文下限，已抬到下限。
 */
data class Rung(
    val depth: Int,
    val sizeScale: Float,
    val gapBeforeLines: Int,
    val keepWithNextLines: Int,
    val forced: Boolean,
    val inverted: Boolean,
    val tooSmall: Boolean,
)

/**
 * 多级标题阶梯回执：各档按 depth 升序，字号随层级递减、题前间距随层级回落。
 *
 * @property rungs 阶梯档，depth 1（最高档）在前。
 * @property forcedCount 倒挂被强制下一档的档数。
 * @property invertedCount 间距倒挂并交换的对数。
 * @property tooSmallCount 末档跌破下限被抬高的次数。
 */
data class Ladder(
    val rungs: List<Rung>,
    val forcedCount: Int,
    val invertedCount: Int,
    val tooSmallCount: Int,
) {

    companion object {
        /** 正文可注入字号倍率下限：末档不得低于此值。 */
        const val MIN_BODY_SCALE = 0.85f

        /** 强制下一档时相邻档倍率差。 */
        const val DEFAULT_SIZE_STEP = 0.1f

        /**
         * 由一组标题参数生成阶梯。
         *
         * 〔口径〕同级同 size：同一 depth 只取首条参数；下级倍率必须严格小于上级，
         * 倒挂则压到上一档减一步长并标 [Rung.forced]；上级题前间距不得小于下级，
         * 倒挂标 [Rung.inverted] 并交换两档间距；末档倍率跌破下限抬到下限标 [Rung.tooSmall]。
         */
        fun ladder(
            levels: List<Level>,
            minBodyScale: Float = MIN_BODY_SCALE,
            sizeStep: Float = DEFAULT_SIZE_STEP,
        ): Ladder {
            // 同级合并：保留首条，depth 升序。
            val byDepth: Map<Int, Level> = levels.associateBy { it.depth }
            val ordered = byDepth.keys.sorted().map { byDepth.getValue(it) }

            var forcedCount = 0
            var invertedCount = 0
            var tooSmallCount = 0

            var rungs: List<Rung> = ordered.map { level ->
                Rung(
                    depth = level.depth,
                    sizeScale = level.sizeScale,
                    gapBeforeLines = level.gapBeforeLines,
                    keepWithNextLines = level.keepWithNextLines,
                    forced = false,
                    inverted = false,
                    tooSmall = false,
                )
            }

            // 字号严格递减：下级不小于上级 → 强制下一档。
            for (i in 1 until rungs.size) {
                val upper = rungs[i - 1]
                val lower = rungs[i]
                if (lower.sizeScale >= upper.sizeScale) {
                    val forcedSize = (upper.sizeScale - sizeStep).coerceAtLeast(minBodyScale)
                    rungs = rungs.toMutableList().also {
                        it[i] = lower.copy(sizeScale = forcedSize, forced = true)
                    }
                    forcedCount += 1
                }
            }

            // 间距上级不得小于下级：倒挂交换两档间距并标 inverted。
            for (i in 1 until rungs.size) {
                val upper = rungs[i - 1]
                val lower = rungs[i]
                if (upper.gapBeforeLines < lower.gapBeforeLines) {
                    rungs = rungs.toMutableList().also {
                        it[i - 1] = upper.copy(gapBeforeLines = lower.gapBeforeLines)
                        it[i] = lower.copy(gapBeforeLines = upper.gapBeforeLines, inverted = true)
                    }
                    invertedCount += 1
                }
            }

            // 末档下限兜底：跌破正文可注入下限即抬到下限。
            if (rungs.isNotEmpty()) {
                val last = rungs.last()
                if (last.sizeScale < minBodyScale) {
                    rungs = rungs.toMutableList().also {
                        it[it.size - 1] = last.copy(sizeScale = minBodyScale, tooSmall = true)
                    }
                    tooSmallCount += 1
                }
            }

            return Ladder(
                rungs = rungs,
                forcedCount = forcedCount,
                invertedCount = invertedCount,
                tooSmallCount = tooSmallCount,
            )
        }
    }
}
