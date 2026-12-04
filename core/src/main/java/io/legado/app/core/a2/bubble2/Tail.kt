package io.legado.app.core.a2.bubble2

/** 尾角朝向：与锚点所在侧反向，指向被锚定的目标。 */
enum class TailDirection {
    /** 尾角朝上。 */
    UP,

    /** 尾角朝下。 */
    DOWN,

    /** 尾角朝左。 */
    LEFT,

    /** 尾角朝右。 */
    RIGHT,
}

/**
 * 气泡尾角快照。
 *
 * @param direction 尾角朝向
 * @param length 尾角长度；非法输入回退默认长度
 * @param invalid 长度 ≤0 判非法，输入不可用但仍给默认尾角保证可绘制
 */
data class Tail(
    val direction: TailDirection,
    val length: Double,
    val invalid: Boolean,
) {

    companion object {
        /** 尾角装配器：归一朝向与长度，非法长度回退默认而不抛空。 */

        /** 非法长度回退的默认尾角长度：常用小三角尾高，保证仍能成角。 */
        const val DEFAULT_LENGTH: Double = 12.0

        /**
         * 装一枚尾角。
         *
         * 长度 ≤0 判 invalid，长度回退 [DEFAULT_LENGTH]；朝向不做文字归一，由调用方显式给四值之一，
         * 避免方向词别名在两层各立一套口径。
         */
        fun make(direction: TailDirection, length: Double): Tail {
            val invalid = length <= 0.0
            val safeLength = if (invalid) DEFAULT_LENGTH else length
            return Tail(
                direction = direction,
                length = safeLength,
                invalid = invalid,
            )
        }
    }
}

