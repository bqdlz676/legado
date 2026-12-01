package io.legado.app.core.port

/**
 * 图像尺寸测量端口（副作用端口，实现可换）。
 *
 * 为什么需要它：缩略图排布、气泡配图占位、地图图标缩放都需要先知道原图宽高；功能逻辑
 * 一旦直调平台 `BitmapFactory`，纯 JVM 测试无法喂字节断言尺寸。本端口把「图像字节 →
 * 宽高」的测量抽象出去：生产实现接平台解码测量，测试实现走内存登记表。
 *
 * 谁消费它：core 内需要按原图比例做布局预算的编排器官；消费方拿到 [ImageSize] 后只算
 * 比例与占位，不持有位图对象（位图解码与绘制归视觉侧）。
 *
 * 边界：只回宽高两个整数，不回像素密度 / 角点 / 透明度；字节损坏 / 格式不支持返回
 * `null`，宽高非法（≤0）不构造成员。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface ImageMeasurePort {

    /** 测量图像字节宽高；损坏 / 不支持的格式返回 `null`。 */
    fun measure(bytes: ByteArray): ImageSize?
}

/**
 * 图像尺寸纯数据 DTO；宽高均为正整数。
 *
 * @param width 宽度（像素口径，测量实现给出）。
 * @param height 高度（像素口径，测量实现给出）。
 */
data class ImageSize(val width: Int, val height: Int)

/**
 * 内存假实现：按字节内容登记尺寸，未登记字节返回 `null`。
 *
 * 为什么按内容比对：测量端口的输入是字节流，内容相等即同一图；标识归类不在本端口职责
 * 内。
 */
class FakeImageMeasurePort(
    private val registry: List<Pair<ByteArray, ImageSize>> = emptyList(),
) : ImageMeasurePort {

    override fun measure(bytes: ByteArray): ImageSize? =
        registry.firstOrNull { (known, _) -> known.contentEquals(bytes) }?.second
}
