package io.legado.app.core.port

/**
 * 图片导出端口（FU-221：core 只产出字节，不落盘）。
 *
 * 为什么需要它：分享卡 / 配图导出需要把位图编码成 PNG 字节、把矢量图稿序列化成 SVG 文本；
 * 功能器官一旦直调平台 `Bitmap` 编码 API，纯 JVM 单测就要起图形环境才能断言产物格式。
 * 本端口把「图稿 → 可导出产物」抽象出去：生产实现桥到平台编码件，测试实现落内存桩。
 *
 * 分工冻结（与仓内既有图像端口并存，R5 对照组，互不吞并）：
 *  - [ImageMeasurePort] 只测原图宽高（字节 → 宽高）；
 *  - `ImageDecodePort` 管按目标尺寸采样解码与失败分类；
 *  - 本端口只做编码导出：位图 → PNG 字节，矢量图稿 → SVG 文本。测量 / 解码 / 导出三者
 *    输入输出与职责各不相同，禁止在本端口内回测宽高或解码字节流。
 *
 * 命名说明：仓内图像域已有测量 / 解码两个端口，按 R5 同域并存口径以 `2` 后缀区分，
 * 作为对照组保留；本件不删除、不覆盖既有端口。
 *
 * 边界：本端口只产内存产物（字节 / 文本），不写文件、不持平台位图对象；编码失败 / 格式
 * 不支持返回 `null`，不向调用方抛异常。零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface ImageExport2Port {

    /**
     * 把位图图稿编码为 PNG 字节；core 侧只拿字节，不落盘。
     *
     * @param image 纯位图描述（宽高 + ARGB 像素序列），不携带平台位图句柄。
     * @return PNG 编码字节；编码失败 / 输入非法返回 `null`。
     */
    fun exportPng(image: RasterImage): ByteArray?

    /**
     * 把矢量图稿序列化为 SVG 文本；不落盘、不渲染位图。
     *
     * @param vec 矢量图稿描述（画布尺寸 + 路径序列）。
     * @return SVG 文本；编码器不可用 / 图稿非法返回 `null`。
     */
    fun exportSvg(vec: VectorArt): String?
}

/**
 * 纯位图描述 DTO；供导出端口在不接触平台位图对象的前提下传递像素。
 *
 * @property width 宽度（像素口径）。
 * @property height 高度（像素口径）。
 * @property argb 行优先 ARGB 像素序列；长度必须等于 `width * height`，元素为 0xAARRGGBB。
 */
data class RasterImage(
    val width: Int,
    val height: Int,
    val argb: IntArray,
)

/**
 * 矢量图稿描述 DTO；与平台矢量类型解耦。
 *
 * @property width 画布宽度（坐标单位由实现层约定，端口不解释单位换算）。
 * @property height 画布高度。
 * @property paths 路径序列，按绘制顺序排列。
 */
data class VectorArt(
    val width: Int,
    val height: Int,
    val paths: List<VectorPath>,
)

/**
 * 单条矢量路径。
 *
 * @property d SVG `d` 属性口径的路径数据串。
 * @property fillArgb 填充色（0xAARRGGBB）；`null` 表示无填充。
 * @property strokeArgb 描边色（0xAARRGGBB）；`null` 表示无描边。
 * @property strokeWidth 描边宽度；`null` 表示使用实现默认值。
 */
data class VectorPath(
    val d: String,
    val fillArgb: Int?,
    val strokeArgb: Int?,
    val strokeWidth: Double?,
)
