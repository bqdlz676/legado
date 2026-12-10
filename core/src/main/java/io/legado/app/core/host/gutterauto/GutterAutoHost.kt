package io.legado.app.core.host.gutterauto

/**
 * 四边留白自动推荐主机。
 *
 * 由字号与行距档位推算上下（天地头）、外（书口）、内（订口）四边留白。
 *
 * 排版约定：
 * 1. 天地头基准 = 字号 × 档位系数（紧凑 20 / 适中 30 / 宽松 40，百分数取整）。
 * 2. 书口比订口宽出字号的一成；订口不为负。
 * 3. 上下严格相等，对称校验只看差值是否为 0。
 * 4. 推荐值超出画布时降级：天地头各取画布高四分之一，书口取宽四分之一、订口取八分之一。
 * 5. 纯 JVM：整数运算，Long 中间量，无平台依赖与协程。
 */
class GutterAutoHost {

    /** 依据模型输入推荐四边留白，返回四态之一。
     * 先验画布与档位再算字号基准，脏画布直接收口失败，避免后续整数乘法溢出到负边距。 */
    fun resolve(model: GutterAutoModel): GutterAutoState {
        val width = model.canvasWidth
        val height = model.canvasHeight

        if (width <= 0L || height <= 0L) {
            return GutterAutoState.Failed(
                "画布宽高必须为正：width=$width height=$height"
            )
        }

        val tier = model.lineTier
        if (tier < 1 || tier > 3) {
            return GutterAutoState.Failed(
                "行距档位须在 1..3：lineTier=$tier"
            )
        }

        val fontSize = model.fontSize
        if (fontSize <= 0) {
            return GutterAutoState.Empty(
                "字号为零或为负，字号基准无法成立：fontSize=$fontSize"
            )
        }

        val factor = verticalFactor(tier)
        val unit = fontSize.toLong()
        val top = unit * factor / 100L
        val bottom = top
        val halfGap = unit * 10L / 100L
        val outer = top + halfGap
        val innerRaw = top - halfGap
        val inner = if (innerRaw < 0L) 0L else innerRaw

        val verticalSum = top + bottom
        val horizontalSum = outer + inner
        if (verticalSum > height || horizontalSum > width) {
            val stats = clampedStats(width, height)
            return GutterAutoState.Degraded(
                stats,
                "推荐留白超界，按画布四分之一口径收缩"
            )
        }

        val stats = GutterAutoStats(
            top = top,
            bottom = bottom,
            outer = outer,
            inner = inner,
            symmetric = top == bottom
        )
        return GutterAutoState.Ready(stats)
    }

    /** 档位到天地头系数的映射：紧凑 20、适中 30、宽松 40。 */
    private fun verticalFactor(tier: Int): Int {
        return when (tier) {
            1 -> 20
            2 -> 30
            else -> 40
        }
    }

    /** 超界降级口径：天地头各取高四分之一，书口取宽四分之一，订口取宽八分之一。 */
    private fun clampedStats(width: Long, height: Long): GutterAutoStats {
        val clampedTop = height / 4L
        val clampedOuter = width / 4L
        val clampedInner = width / 8L
        return GutterAutoStats(
            top = clampedTop,
            bottom = clampedTop,
            outer = clampedOuter,
            inner = clampedInner,
            symmetric = true
        )
    }
}
