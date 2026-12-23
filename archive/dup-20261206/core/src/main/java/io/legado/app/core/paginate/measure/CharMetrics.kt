package io.legado.app.core.paginate.measure

/**
 * 字宽与行高度量接口（本层唯一的字体依赖注入点）。
 *
 * 为什么字宽要注入：分页测量层是纯 JVM 规则内核，不持有字体、不读平台绘制上下文，
 * 也不直接调安卓 Paint / 字体测量 API。真实字宽由上层接线层把平台度量结果包成本接口
 * 传入；单测里换成等宽夹具即可逐字断言断行与宽度，规则与字体实现解耦——换字体、换
 * 度量源、改字距都不改本层断行分页逻辑。
 *
 * 口径：宽度单位 px，非负；行高为单行基线高，不随字符变化；实现必须确定性，同一字符
 * 两次询问返回同值。
 */
interface CharMetrics {

    /**
     * 返回单个 UTF-16 code unit 的渲染宽度（px）。
     *
     * 代理对（emoji、扩展汉字等占两个 code unit 的字形）由调用方按两个 Char 分别询问，
     * 本接口不感知字形簇；附加符号 / 变体选择符的宽度归属留接线层度量口径处理。
     */
    fun widthOf(ch: Char): Float

    /** 返回单行文字基线高（px，正数）；分页时按行高累加版心可用高度。 */
    fun lineHeight(): Float
}

/**
 * 等宽度量夹具：每个字符同宽、行高固定。
 *
 * 用途：单测构造可逐字推算宽度的确定性环境；无字体兜底路径也可临时使用。生产排版
 * 不应依赖本类的等宽假设，真实字宽必须由平台度量实现注入。
 *
 * @param charWidth 单字符宽度（px）
 * @param lineHeightPx 单行基线高（px）
 */
class MonoMetrics(
    val charWidth: Float,
    val lineHeightPx: Float,
) : CharMetrics {

    override fun widthOf(ch: Char): Float = charWidth

    override fun lineHeight(): Float = lineHeightPx
}
