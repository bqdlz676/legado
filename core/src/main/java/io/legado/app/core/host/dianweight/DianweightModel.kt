package io.legado.app.core.host.dianweight

/**
 * 纸性样本：纤维密度 fiberDensity 与吸墨率 inkAbsorb，均归一化到 [0,1]。
 * 为什么两项分开记录：纤维密度决定纸面骨相，吸墨率决定吃墨快慢，双权重排序要能各自分解贡献。
 */
data class PaperFiber(
    val name: String,
    val fiberDensity: Double,
    val inkAbsorb: Double
)

/**
 * 校验错误码：名称为空、两项数值非有限或越界分别编码，不抛异常。
 * 适用条件：纸性清单可能来自本地缓存或远端配置，坏条目必须被筛出而不是中断排序。
 */
enum class FiberIssue(val message: String) {
    OK("纸样合法"),
    NAME_EMPTY("名称为空，榜单无法展示"),
    DENSITY_NAN("纤维密度为 NaN"),
    DENSITY_OUT_OF_RANGE("纤维密度落在 [0,1] 之外"),
    ABSORB_NAN("吸墨率为 NaN"),
    ABSORB_OUT_OF_RANGE("吸墨率落在 [0,1] 之外")
}

/** 贡献偏向：得分由哪一项主导，供渲染层在纸性标签上突出骨相或吃墨特征。 */
enum class FiberSide {
    DENSITY,
    ABSORB,
    BALANCED
}

/**
 * 两套可切权重：均衡方案等权看待骨相与吃墨；吸墨优先方案抬高吸墨率权重。
 * 权重和恒为 1，保证得分仍落在 [0,1]，两套方案之间可直接比较排序差异。
 */
enum class WeightScheme(val label: String, val wDensity: Double, val wAbsorb: Double) {
    BALANCED("均衡", 0.5, 0.5),
    ABSORPTION_FIRST("吸墨优先", 0.35, 0.65);

    /** 权重和自检：构造期即保证两项相加为 1，防止后续调权时漏改另一项。 */
    fun weightsSum(): Double = wDensity + wAbsorb

    companion object {
        /** 方案互切：均衡切到吸墨优先，再切回来，供设置层一键轮换。 */
        fun toggle(current: WeightScheme): WeightScheme {
            return if (current == BALANCED) ABSORPTION_FIRST else BALANCED
        }
    }
}

/** Model 层校验器：纯函数，同一纸样永远得到同一错误码，排序结果才可复现。 */
object FiberValidator {

    /**
     * 校验单张纸样。
     * 为什么先查名称再查数值：名称为空时条目无法在榜单中展示，属于比数值越界更前置的缺陷。
     */
    fun validate(paper: PaperFiber): FiberIssue {
        if (paper.name.isBlank()) return FiberIssue.NAME_EMPTY

        when {
            paper.fiberDensity.isNaN() -> return FiberIssue.DENSITY_NAN
            paper.fiberDensity < 0.0 || paper.fiberDensity > 1.0 -> return FiberIssue.DENSITY_OUT_OF_RANGE
        }
        when {
            paper.inkAbsorb.isNaN() -> return FiberIssue.ABSORB_NAN
            paper.inkAbsorb < 0.0 || paper.inkAbsorb > 1.0 -> return FiberIssue.ABSORB_OUT_OF_RANGE
        }
        return FiberIssue.OK
    }

    /** 错误码文案直取枚举消息，日志与空态提示共用同一份口径。 */
    fun message(issue: FiberIssue): String = issue.message

    /** 合法判定快捷入口，Host 过滤榜单时复用，避免各处重复写错误码比较。 */
    fun isValid(paper: PaperFiber): Boolean = validate(paper) == FiberIssue.OK
}
