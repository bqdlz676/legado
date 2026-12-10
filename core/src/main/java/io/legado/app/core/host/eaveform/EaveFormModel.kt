package io.legado.app.core.host.eaveform

/**
 * 檐·举折断面模型：以开间、柱高、材等推定额枋断面与屋盖举折曲线采样点。
 *
 * 口径参照宋《营造法式》材分制度：材分八等，材厚（厚寸）随等递减；额枋广厚比取二比一，
 * 适用厅堂小式额枋的断面推定，大殿大额枋需另行加大。举折按开间档位定举高比例，
 * 曲线自檐口（起举为 0）向脊榑（起举为举高）逐段采样。
 * 本文件只声明形状与封闭状态集合，所有计算在 Host 内完成。
 */

/**
 * 举折曲线上的一个采样点。
 *
 * @property x 自檐口至脊榑的水平占比，落在 [0, 1]；0 为檐口，1 为脊榑。
 * @property y 相对檐口的起举高度（米）；檐口为 0，脊榑为全举高。
 */
data class EavePoint(
    val x: Double,
    val y: Double,
)

/**
 * 断面与举折结果快照。
 *
 * @property bayWidth 开间（米），必须为正且非 NaN。
 * @property columnHeight 柱高（米），必须为正且非 NaN。
 * @property grade 材等，取 1（一等材，最大）至 8（八等材，最小）。
 * @property beamWidth 额枋广（寸），由材厚按二比一推定。
 * @property beamDepth 额枋厚（寸），即该材等对应的材厚。
 * @property overhang 出檐（米），自柱心向外挑出，按柱高比例估。
 * @property rise 举高（米），脊榑相对檐口的总起举量。
 * @property curve 举折曲线采样点，自檐口至脊榑单调递增。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class EaveModel(
    val bayWidth: Double,
    val columnHeight: Double,
    val grade: Int,
    val beamWidth: Double,
    val beamDepth: Double,
    val overhang: Double,
    val rise: Double,
    val curve: List<EavePoint>,
    val nowMs: Long,
)

/**
 * 四态封闭集合：就绪 / 降级（开间过窄、过宽或柱高偏矮，仍可出断面但需提示）/ 空态 / 失败。
 * 禁 null 兜底：每个分支都落在一个具体子型上；失败态附首个违规入参下标。
 */
sealed class EaveState {

    /** 断面与举折换算成立，开间、柱高、材等都在合理区间。 */
    data class Ready(val model: EaveModel) : EaveState()

    /** 结果可用，但开间过窄 / 过宽或柱高偏矮，需提示工艺风险。 */
    data class Degraded(val model: EaveModel, val reason: String) : EaveState()

    /** 输入缺项，附文案建议；本族为单构件推定，Host 不主动发射，保留以凑齐四态封闭集。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : EaveState()

    /** 输入非法（NaN、非正尺寸、材等越界），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : EaveState()
}
