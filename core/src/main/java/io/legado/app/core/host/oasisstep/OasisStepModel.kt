package io.legado.app.core.host.oasisstep

// 覆盖度五阶分级：点 / 斑 / 片 / 带 / 域。
// 为什么按覆盖面积比分级：水系与地形注记需要先判断一块地物是孤点、碎斑还是连片，
// 阶别直接决定注记字号与线宽，阈值在本文件写死，不在调用方散落配置。
enum class OasisStepLevel(
    val code: String,
    val label: String,
    val lower: Double,
    val upper: Double,
    val upperInclusive: Boolean
) {
    DOTS("dots", "点", 0.00, 0.01, false),
    SPOT("spot", "斑", 0.01, 0.05, false),
    PATCH("patch", "片", 0.05, 0.15, false),
    BELT("belt", "带", 0.15, 0.40, false),
    DOMAIN("domain", "域", 0.40, 1.00, true);

    // 判断一个比值是否落在本阶区间；闭开口径由 upperInclusive 决定，集中在模型层。
    fun contains(coverage: Double): Boolean {
        val lowerOk = coverage >= lower
        val upperOk = if (upperInclusive) coverage <= upper else coverage < upper
        return lowerOk && upperOk
    }

    companion object {
        // 阶边界表，按升序排列；等值归属规则：左闭右开，最上一阶域闭区间到 1.0。
        // 边界值 0.01 归斑、0.05 归片、0.15 归带、0.40 归域，写死不做四舍五入。
        val BOUNDARIES: List<Double> = listOf(0.01, 0.05, 0.15, 0.40)

        fun ordered(): List<OasisStepLevel> = values().toList()

        // 按 code 反查阶别；找不到返回 null，调用方判空，不抛异常。
        fun byCode(code: String): OasisStepLevel? {
            return ordered().firstOrNull { it.code == code }
        }
    }
}

// 分级失败码：覆盖度是比值，越界与脏值单列，便于上层标灰而不是崩在注记循环里。
enum class OasisStepError {
    E_NAN,
    E_INF,
    E_BELOW_ZERO,
    E_ABOVE_ONE
}

// 成功结果：带上落阶、阶边界与阶内位置，位置供注记层做同阶内的细微大小微调。
data class OasisStepSuccess(
    val coverage: Double,
    val level: OasisStepLevel,
    val bandLower: Double,
    val bandUpper: Double,
    val ratioInBand: Double
)

sealed class OasisStepResult {
    data class Success(val value: OasisStepSuccess) : OasisStepResult()
    data class Failure(val code: OasisStepError, val reason: String) : OasisStepResult()
}

// 批次分布：各阶计数与总数，供图例按占比排序。
data class OasisStepDistribution(
    val total: Int,
    val counts: Map<OasisStepLevel, Int>,
    val majority: OasisStepLevel?
)

// 边界行：把一个阶的阈值与文案打包，供导出阶表或写测试对照表时逐行引用。
data class OasisStepBoundaryRow(
    val code: String,
    val label: String,
    val lower: Double,
    val upper: Double,
    val upperInclusive: Boolean
)

// 阶别计数行：阶别与落位数量成对出现，图例按行渲染。
data class OasisStepCountRow(
    val level: OasisStepLevel,
    val count: Int
)
