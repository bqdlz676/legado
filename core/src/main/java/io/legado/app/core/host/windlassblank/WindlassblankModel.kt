package io.legado.app.core.host.windlassblank

/**
 * 兜底结果：六种异常输入各自归一后的确定对象。
 * 铁律：任何一条字段都不可为 null，任何分支都不抛异常；数值要么是清洗后的兜底值，要么是零。
 */
data class BlankOutcome(
    val caseCode: Int, // 兜底情形码：4001 空矿硐；4002 零硐径；4003 负硐深；4004 全 NaN；4005 极巨；4006 极微
    val caseLabel: String, // 情形人读名，供注记页标注残误类型
    val diameter: Double, // 兜底后硐径，米
    val depth: Double, // 兜底后硐深，米
    val supportDensity: Double, // 兜底后支护密度，架每米
    val area: Double, // 兜底后断面面积，平方米
    val ventilation: Double, // 兜底后通风量，立方米每秒
    val oreVolume: Double, // 兜底后可采体积，立方米
    val recovered: Boolean, // 是否回收到可注记口径；空矿硐为假，其余清洗分支为真
    val reason: String // 兜底理由，说明原值为何被替换成什么
)

/**
 * 六种兜底情形的常量码与名：集中在此，Host 与 Stats 共用，避免各处手抄数字。
 */
object BlankCases {
    const val EMPTY_SHAFT: Int = 4001 // 空矿硐：清单里没有任何硐段
    const val ZERO_DIAMETER: Int = 4002 // 零硐径：断面直径为零
    const val NEGATIVE_DEPTH: Int = 4003 // 负硐深：深度记述为负
    const val ALL_NAN: Int = 4004 // 参数全 NaN：三条入参都非有限
    const val OVER_LIMIT: Int = 4005 // 极巨：超出史志注记上限
    const val UNDER_LIMIT: Int = 4006 // 极微：低于可注记下限

    /** 情形码到名的对照：查不到返回"未知情形"，不抛异常 */
    fun labelOf(code: Int): String = when (code) {
        EMPTY_SHAFT -> "空矿硐"
        ZERO_DIAMETER -> "零硐径"
        NEGATIVE_DEPTH -> "负硐深"
        ALL_NAN -> "参数全 NaN"
        OVER_LIMIT -> "极巨"
        UNDER_LIMIT -> "极微"
        else -> "未知情形"
    }
}

/**
 * 兜底聚合统计口径：总数、回收数、未回收数、六种情形各自计数。
 */
data class BlankStats(
    val total: Int, // 传入兜底条目总数
    val recoveredCount: Int, // 回收到可注记口径的条目数
    val unrecoveredCount: Int, // 未回收条目数（空矿硐一类）
    val emptyCount: Int, // 空矿硐条数
    val zeroDiameterCount: Int, // 零硐径条数
    val negativeDepthCount: Int, // 负硐深条数
    val allNanCount: Int, // 全 NaN 条数
    val overLimitCount: Int, // 极巨条数
    val underLimitCount: Int // 极微条数
)
