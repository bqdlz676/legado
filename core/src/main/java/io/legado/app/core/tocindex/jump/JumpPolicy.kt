package io.legado.app.core.tocindex.jump

/**
 * 跳转回退口径枚举：下标越界与章节号越界各自的兜底方式。
 */
enum class FallbackMode {
    /** 夹紧端点：下标 <0 落首条，>= 条目数落末条；章节号越界同样落最近端点。 */
    CLAMP_EDGE,

    /** 最近邻：章节号在有序号列中找差值绝对值最小者；并列取先现。 */
    NEAREST,
}

/**
 * 跳转定位口径策略（不可变纯数据）。
 *
 * 为什么独立成件：下标 / 章节号越界的回退方式属可配置规则，集中此处定义，避免定位分支里
 * 散落分支判断；同一策略贯穿两个定位入口，口径一致可复核。
 *
 * @param anchorFallback 锚点下标越界回退方式；缺省夹紧端点
 * @param chapterNoFallback 章节号越界回退方式；缺省最近邻
 */
data class JumpPolicy(
    val anchorFallback: FallbackMode,
    val chapterNoFallback: FallbackMode,
) {
    companion object {
        /** 缺省策略工厂：下标夹紧端点，章节号最近邻，契合目录「跳到最接近的一章」的直觉。 */
        fun defaultPolicy(): JumpPolicy =
            JumpPolicy(
                anchorFallback = FallbackMode.CLAMP_EDGE,
                chapterNoFallback = FallbackMode.NEAREST,
            )
    }
}
