package io.legado.app.core.host.drumblank

/**
 * 兜底类别枚举：六种残误输入各占一类，另设 NONE 表示参数有效。
 * 口径：每一类都必须返回确定对象，禁止 null、禁止抛异常；安全字段取夹取后的中性参照值。
 */
enum class BlankKind(
    val code: String, // 机器可读类别码，便于注记表落库
    val label: String, // 人读类别名，供条目展示
    val errorCode: Int // 对应错误码；NONE 为 0
) {
    NONE("none", "有效", 0),
    EMPTY_DRUM("empty_drum", "空卷筒", 5001),
    ZERO_CRANK("zero_crank", "零摇柄半径", 5002),
    NEG_DEPTH("neg_depth", "负井深", 5003),
    ALL_NAN("all_nan", "参数全 NaN", 5004),
    HUGE("huge", "极巨超上限", 5005),
    TINY("tiny", "极微低于下限", 5006);

    /** 是否为残误类别：错误码非 0 即需兜底 */
    fun isFallback(): Boolean = errorCode != 0
}

/**
 * 兜底输入：三项形制参数，与辘轳形制包口径一致，单位米。
 * 原始值原样保留，便于注记排查残误来源。
 */
data class BlankInput(
    val drumDiameter: Double, // 卷筒直径，米
    val crankRadius: Double, // 摇柄回转半径，米
    val wellDepth: Double // 井深，米
)

/**
 * 兜底结果：原始三项、夹取后的安全三项、示意派生量、类别与错误码。
 * 非法入参也返回确定对象：安全字段取中性参照值，派生量非 NaN、非无穷。
 */
data class BlankResult(
    val kind: BlankKind, // 判定类别；有效时为 NONE
    val rawDiameter: Double, // 原始卷筒直径
    val rawCrank: Double, // 原始摇柄半径
    val rawDepth: Double, // 原始井深
    val safeDiameter: Double, // 夹取后的安全直径，米
    val safeCrank: Double, // 夹取后的安全摇柄半径，米
    val safeDepth: Double, // 夹取后的安全井深，米
    val fallbackTurns: Double, // 示意提水转数；兜底口径下为中性参照值
    val fallbackVolumeL: Double, // 示意每转提水量，升
    val fallbackTimeSeconds: Double, // 示意单次耗时，秒
    val errorCode: Int, // 0 有效；其余与 BlankKind 错误码一致
    val message: String // 人读说明，供注记与排查
) {
    /** 是否为有效条目：错误码为 0 才算通过 */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 兜底聚合统计口径：六类各自计数，另记有效数、兜底数与残缺率。
 */
data class BlankStats(
    val total: Int, // 传入条目总数
    val validCount: Int, // 有效条目数
    val fallbackCount: Int, // 兜底条目数
    val emptyDrumCount: Int, // 空卷筒条数
    val zeroCrankCount: Int, // 零摇柄半径条数
    val negDepthCount: Int, // 负井深条数
    val allNanCount: Int, // 全 NaN 条数
    val hugeCount: Int, // 极巨条数
    val tinyCount: Int, // 极微条数
    val invalidRatio: Double // 兜底条目占总条目比例，0 到 1
)
