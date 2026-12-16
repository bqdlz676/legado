package io.legado.app.ui.book.read.ink

import kotlin.math.PI
import kotlin.math.sin

/**
 * 翻页弹簧档位与页缘辉光联动纯口径（X56）。
 *
 * 双风格保留：[PageTurnStyle.PeelCorner]（竖排掀角）/ [PageTurnStyle.Slide]（横排滑动）
 * 各自一档弹簧参数；Peel 档刚度 / 阻尼比单源在 [InkTokens]，本对象只做命名转发；
 * 转场进度由既有二阶 spring 积分器 [PeelSpring] 物理驱动，不使用固定时长 tween 补间。
 *
 * 辉光口径：强度只由翻页进度与方向派生——方向决定辉光落在哪条页缘（Prev 左缘 /
 * Next 右缘），进度决定强度包络；静止（进度 0 / 已整定复位）恒为 0，不出静态装饰光。
 *
 * 纯 JVM：不 import Android / Compose，可离线单测；本件不持有帧时钟与绘制对象。
 */

/**
 * 翻页弹簧档位（不可变纯数据）。
 *
 * @param stiffness 刚度 k；越大回复越快，须 > 0（非法值在积分器构造侧回落兜底档）。
 * @param dampingRatio 阻尼比 ζ；<1 欠阻尼留轻微回弹，=1 临界阻尼，>1 过阻尼。
 */
data class TurnSpringSpec(
    val stiffness: Float,
    val dampingRatio: Float,
)

object InkTurnMotion {

    /**
     * PeelCorner 档：略欠阻尼，纸角到位带一丝轻微回弹，整定落在 400ms 量级。
     *
     * 弹簧物理参数单源在 [InkTokens]（PEEL_SPRING_STIFFNESS / PEEL_SPRING_DAMPING_RATIO）；
     * 本档只做规格命名转发，不在此另写刚度 / 阻尼比字面量，避免两套 Peel 默认值漂移。
     */
    val PEEL_SPEC: TurnSpringSpec = TurnSpringSpec(
        stiffness = InkTokens.PEEL_SPRING_STIFFNESS,
        dampingRatio = InkTokens.PEEL_SPRING_DAMPING_RATIO,
    )

    /** Slide 档：偏稳落，少过冲，整页跟手滑出不拖沓。横排滑动专属档，不在别处复制。 */
    val SLIDE_SPEC: TurnSpringSpec = TurnSpringSpec(stiffness = 300f, dampingRatio = 0.80f)

    /** 风格 → 弹簧档位；未收录形态回落 Peel 档兜底，不抛异常。 */
    fun spec(style: PageTurnStyle): TurnSpringSpec = when (style) {
        PageTurnStyle.PeelCorner -> PEEL_SPEC
        PageTurnStyle.Slide -> SLIDE_SPEC
    }

    /**
     * 方向 → 页缘侧号：Prev 回上一页，辉光落左缘，记 -1；Next 下翻，辉光落右缘，记 +1。
     * 侧号只供绘制层选边，不抬高强度。
     */
    fun edgeSign(direction: EdgeDirection): Float =
        if (direction == EdgeDirection.Next) 1f else -1f

    /**
     * 页缘辉光强度 0f..1f。
     *
     * 联动公式：`intensity = GLOW_PEAK · sin(π·p)`，`p` = 夹取到 [0,1] 的翻页进度。
     *  - p = 0（未起手 / 整定后复位）→ 0：静态页面不亮；
     *  - p ≈ 0.5（翻页中段）→ 峰值：辉光最盛；
     *  - p → 1（落定前）→ 0：首尾收敛，不拖一条常驻亮边。
     * 方向只切换辉光所在页缘（[edgeSign]），不改变强度包络。
     *
     * 非法入参（NaN / Inf）按进度 0 处理，返回 0，不产生 NaN 强度。
     */
    fun glowIntensity(progress: Float, direction: EdgeDirection): Float {
        if (!progress.isFinite()) return 0f
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f || p >= 1f) return 0f
        val envelope = sin(PI * p).toFloat()
        return (envelope * GLOW_PEAK).coerceIn(0f, 1f)
    }

    /** 辉光峰值强度（包络上限）；一档常量，变体不另传私有峰值。 */
    private const val GLOW_PEAK: Float = 0.85f
}
