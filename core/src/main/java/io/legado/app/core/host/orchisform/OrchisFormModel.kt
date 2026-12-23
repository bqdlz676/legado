package io.legado.app.core.host.orchisform

/**
 * 兰纹·形态模型：纯数据与不变量声明，不持有状态机、不引用其他 host 包。
 *
 * 口径：纹样样本以「间距 gap（毫米）+ 朝向角 angle（度）」描述；
 * 间距必须非负，角度必须落在 [0, 360)，NaN 视为非法入参，由 Host 拒收。
 * 本文件只声明形状与封闭状态集合，所有计算都在 Host 内完成。
 */

/** 单条纹样样本：gap 为相邻两纹的间距，angle 为纹样朝向角。 */
data class FormSample(
    val gap: Double,
    val angle: Double,
)

/** 对称轴类别：镜像成对 / 旋转等分 / 无对称。 */
enum class SymmetryKind {
    MIRROR,
    ROTATIONAL,
    NONE,
}

/**
 * 归一化形态描述快照。
 *
 * @property sampleCount 参与计算的样本条数。
 * @property meanGap 平均间距（毫米），全零间距时记 0，不产生无穷值。
 * @property repeatPeriod 重复周期：众数间距，并列时取较小值以保证结果确定。
 * @property density 密度：单位长度内的纹样数 = 样本数 / 平均间距。
 * @property symmetry 对称轴判定结果。
 * @property angleSpread 角度离散度 = 最大角 - 最小角。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class FormModel(
    val sampleCount: Int,
    val meanGap: Double,
    val repeatPeriod: Double,
    val density: Double,
    val symmetry: SymmetryKind,
    val angleSpread: Double,
    val nowMs: Long,
)

/**
 * 四态封闭集合：就绪 / 降级（可算但样本偏少或偏密）/ 空态 / 失败。
 * 禁 null 兜底：每个分支都落在一个具体子型上；失败态附首个违规样本下标。
 */
sealed class FormState {

    /** 形态换算成立，样本量与间距都在合理区间。 */
    data class Ready(val model: FormModel) : FormState()

    /** 结果可用，但样本偏少、全零间距或过密，需提示工艺风险。 */
    data class Degraded(val model: FormModel, val reason: String) : FormState()

    /** 输入缺项（样本列表为空），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : FormState()

    /** 输入非法（NaN、负数、角度越界、条数超上限），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : FormState()
}
