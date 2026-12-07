package io.legado.app.core.host.pontoonform

/**
 * 形制输入：计算跨径 L、拱矢 f、桥面净宽 b，单位均为米。
 *
 * 为什么用裸 Double 而不是可空装箱类型：本层是纯计算宿主，不持有任何平台状态，
 * 空值、越界与非有限值一律由 [io.legado.app.core.host.pontoonform.PontoonFormHost]
 * 落成带错误码的确定结果，调用方只判 code，不需要到处判空与 try/catch。
 */
data class PontoonFormInput(
    val spanM: Double,
    val riseM: Double,
    val widthM: Double
) {
    companion object {
        /** 入参全部合法，派生量计算成功。 */
        const val OK = 0

        /** 跨径缺失或非有限（NaN / 正负无穷）。 */
        const val ERR_SPAN_NONFINITE = 1

        /** 跨径非正：跨径是尺寸量，必须大于 0。 */
        const val ERR_SPAN_NONPOSITIVE = 2

        /** 拱矢为负：高差不能取负值。 */
        const val ERR_RISE_NEGATIVE = 3

        /** 拱矢非有限。 */
        const val ERR_RISE_NONFINITE = 4

        /** 桥宽非正：净宽必须大于 0。 */
        const val ERR_WIDTH_NONPOSITIVE = 5

        /** 桥宽非有限。 */
        const val ERR_WIDTH_NONFINITE = 6

        /** 矢跨比物理不合理：拱矢高于跨径，f > L。 */
        const val ERR_RISE_EXCEEDS_SPAN = 7

        /** 矢跨比过坦：低于工程下限，拱轴线近似公式失真。 */
        const val ERR_FLAT_TOO_LOW = 8

        /** 坦拱上界：矢跨比不超过 0.1 归坦拱。 */
        const val RATIO_FLAT = 0.1

        /** 浅拱上界：0.1 到 0.2 之间归浅拱，超过归陡拱。 */
        const val RATIO_MID = 0.2

        /** 窄桥警示宽度（米）：低于此值在统计层单列。 */
        const val NARROW_DECK_WIDTH = 6.0

        /** 长跨警示跨径（米）：达到此值在统计层单列。 */
        const val LONG_SPAN = 120.0
    }
}

/**
 * 形制结果：派生量与错误码打包在同一对象里返回。
 *
 * 为什么非法输入也回同一对象而不是抛异常：上层聚合（统计、排序、列表渲染）
 * 可以无条件遍历结果；非法时派生量回退为 0.0，保证结果自身仍可被安全求和与比较。
 */
data class PontoonFormResult(
    val code: Int,
    val message: String,
    /** 矢跨比 f / L，无量纲；非法时为 0.0。 */
    val riseSpanRatio: Double,
    /** 拱轴系数 m，悬链线拱轴特征值的近似刻画，无量纲。 */
    val axisFactor: Double,
    /** 承载能力指数：相对量，只用于同批桥段之间排序比较，不对应工程吨位。 */
    val capacityIndex: Double,
    /** 拱型标签：坦拱 / 浅拱 / 陡拱 / 非法。 */
    val band: String,
    val spanM: Double,
    val riseM: Double,
    val widthM: Double
) {
    /** 是否为成功记录：统计层只聚合 code 等于 OK 的条目。 */
    fun isOk(): Boolean = code == PontoonFormInput.OK
}
