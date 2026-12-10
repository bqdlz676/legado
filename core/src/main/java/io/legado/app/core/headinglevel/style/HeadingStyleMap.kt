package io.legado.app.core.headinglevel.style

// 标题样式表：1..4 层级对应固定字号比与字距，越界入参夹紧到两端档位，杜绝越层拿到未定义样式
object HeadingStyleMap {

    // 预设档位：字号比 1.30/1.18/1.10/1.00，字距 0.06/0.04/0.02/0，与配额兜底档位数对齐
    private val presets = listOf(
        HeadingStyle(level = 1, sizeRatio = 1.30f, letterSpacing = 0.06f, divider = true),
        HeadingStyle(level = 2, sizeRatio = 1.18f, letterSpacing = 0.04f, divider = true),
        HeadingStyle(level = 3, sizeRatio = 1.10f, letterSpacing = 0.02f, divider = false),
        HeadingStyle(level = 4, sizeRatio = 1.00f, letterSpacing = 0.00f, divider = false)
    )

    // of：level 越界（<1 或 >4）夹紧到 1..4 取预设；返回副本保证调用方改不动表内原值
    fun of(level: Int): HeadingStyle {
        val clamped = level.coerceIn(1, presets.size)
        val style = presets[clamped - 1]
        return style.copy(level = clamped)
    }
}
