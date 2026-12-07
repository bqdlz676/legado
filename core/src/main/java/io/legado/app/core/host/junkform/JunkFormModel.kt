package io.legado.app.core.host.junkform

// 型线采样三要素：船长、船宽、吃水，单位统一为米。
// 为什么只收三个标量：漕运注记只需要相对型线判断，不接船模曲面；
// 引入曲面网格会把 core 层绑死到几何库，违反 core 纯净约束。
data class HullSample(
    val length: Double,
    val beam: Double,
    val draft: Double
)

// 失败码枚举写死：注记层按码分流（脏值标灰、失稳不绘型线）。
// 为什么不用异常：翻页与排版链路要求解析失败可恢复，抛异常会中断整页渲染，
// 因此所有越界、脏值都走返回对象，不向上抛。
enum class JunkFormError {
    E_NAN,          // 任一尺寸为 NaN，无法参与几何运算
    E_INF,          // 任一尺寸为无穷大，属上游数据错误
    E_NONPOS,       // 尺寸非正，型线无物理意义
    E_DRAFT_ZERO,   // 吃水为零，稳性公式退化
    E_RANGE,        // 长宽比或宽吃水比越出常规排水型船区间
    E_DEGENERATE    // 估算初稳心高非正，船型失稳
}

// 成功结果容器：长宽比、方形系数、稳性指数均无量纲；
// 三者都是比值，字段名不带单位后缀，防止下游误当米或吨使用。
data class JunkFormSuccess(
    val aspectRatio: Double,
    val blockCoefficient: Double,
    val stabilityIndex: Double
)

// 结果密封类：成功与失败穷尽分支，调用方用 when 匹配，杜绝 null 逃逸。
sealed class JunkFormResult {
    data class Success(val value: JunkFormSuccess) : JunkFormResult()
    data class Failure(val code: JunkFormError, val reason: String) : JunkFormResult()
}

// 船型肥瘦档：按长宽比分瘦长/中等/肥短三档，供注记层选不同型线标号。
// 阈值取经验分界：长宽比 6 以上偏瘦长，4 以下偏肥短，中间归中等。
enum class HullClass(val lower: Double, val label: String) {
    SLENDER(6.0, "瘦长"),
    MEDIUM(4.0, "中等"),
    FAT(0.0, "肥短");

    companion object {
        // 等值归属：达到阈值归入更瘦长一档，边界样本不两档摇摆。
        fun of(aspect: Double): HullClass {
            return when {
                aspect >= SLENDER.lower -> SLENDER
                aspect >= MEDIUM.lower -> MEDIUM
                else -> FAT
            }
        }
    }
}

// 型线量级标记：区分常规、极巨、极微，供兜底层决定是否先做单位核查。
enum class HullMagnitude(val label: String) {
    NORMAL("常规"),
    HUGE("极巨"),
    TINY("极微")
}
