package io.legado.app.core.host.springwellblank

/**
 * 空态入参六类：路亭形制注记在旧数据里可能出现的残缺与极端取值。
 * 每一类都必须落到确定对象，不允许 null、不允许抛异常。
 */
enum class BlankCase(
    // 情形名：直写残缺类型，供图鉴侧空态卡片标注
    val label: String
) {
    // 空亭面：面阔记 0，亭面未量到
    EMPTY_FACE("空亭面"),
    // 零进深：进深记 0，前后方向未闭合
    ZERO_DEPTH("零进深"),
    // 负檐高：檐高记成负值，净空方向颠倒
    NEGATIVE_EAVE("负檐高"),
    // 全参数 NaN：三项均为非数值占位
    ALL_NAN("全参数NaN"),
    // 极巨：尺寸大到超出工程尺度，疑似单位错误
    HUGE("极巨"),
    // 极微：尺寸小到不可量，疑似漏录小数点
    TINY("极微")
}

/**
 * 空态兜底模型：保留原始残缺值，另存兜底修复后的可用值与修复标记。
 * 适用条件：任何入参组合都返回本类型；可用值恒为正有限数，note 说明兜底原因。
 */
data class SpringwellBlankModel(
    // 残缺情形：对应六类之一，统计与卡片按此分组
    val case: BlankCase,
    // 原始面阔：残缺值原样保留，便于回溯是哪一项录坏
    val rawWidth: Double,
    // 原始进深：残缺值原样保留
    val rawDepth: Double,
    // 原始檐高：残缺值原样保留
    val rawHeight: Double,
    // 兜底后面阔：可用尺度，恒为正有限数
    val width: Double,
    // 兜底后进深：可用尺度，恒为正有限数
    val depth: Double,
    // 兜底后檐高：可用净空，恒为正有限数
    val eaveHeight: Double,
    // 修复标记：任一参数经过兜底即为 true，全正常为 false
    val recovered: Boolean,
    // 兜底注记：说明哪一项因何被替换，不写空串
    val note: String
) {

    /** 三项可用值是否齐备：均为正有限数才算通过空态兜底。 */
    fun isUsable(): Boolean = width > 0.0 && depth > 0.0 && eaveHeight > 0.0

    companion object {
        // 兜底面阔（米）：取普通路亭单开间常用尺度
        const val FALLBACK_WIDTH: Double = 3.0
        // 兜底进深（米）：取普通路亭前后常用尺度
        const val FALLBACK_DEPTH: Double = 2.0
        // 兜底檐高（米）：取常人可通行的净高下限
        const val FALLBACK_HEIGHT: Double = 2.8
        // 极巨阈值（米）：超过此值视为单位或记录错误，不参与工程折算
        const val HUGE_THRESHOLD: Double = 1e10
        // 极微阈值（米）：低于此正值视为漏录小数点，按不可量处理
        const val TINY_THRESHOLD: Double = 1e-6
    }
}
