package io.legado.app.core.port

/**
 * 字体解析端口（副作用端口，实现可换）。
 *
 * 为什么需要它：选字体、判字重、配斜体需要从字体字节里读出族名 / 粗细 / 样式；功能
 * 编排一旦直调平台 `Typeface` 解析 API，纯 JVM 测试无法喂字节断言元数据。本端口把
 * 「字体字节 → 元数据」的解析抽象出去：生产实现接平台 / 解析库，测试实现走内存登记
 * 表。
 *
 * 与既有端口分工：[FontSourcePort] 回答「字体从哪来、字节能不能拿到」；本端口回答
 * 「拿到的字节是什么字体、多重、是否斜体」。取字节归来源端口，解析归本端口，两端不互相
 * 调用。
 *
 * 边界：只回纯数据元数据，不构造平台字体句柄（句柄归视觉侧）；字节损坏 / 不支持返回
 * `null`，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface FontParsePort {

    /** 解析字体字节元数据；损坏 / 不支持的格式返回 `null`。 */
    fun parse(bytes: ByteArray): FontMeta?
}

/**
 * 字体元数据纯数据 DTO；不携带任何平台类型。
 *
 * @param family 族名（原样保留大小写与空格）。
 * @param weight 字重（100..900 口径，常规 400、粗体 700）。
 * @param italic 是否斜体。
 */
data class FontMeta(val family: String, val weight: Int, val italic: Boolean)

/**
 * 内存假实现：按字节内容登记元数据，未登记字节返回 `null`。
 *
 * 为什么按内容比对而不是按标识：解析端口的输入就是字节本身，用内容相等比对才能模拟
 * 「同一字节流解析出同一份元数据」；标识归类是来源端口的职责。
 */
class FakeFontParsePort(
    private val registry: List<Pair<ByteArray, FontMeta>> = emptyList(),
) : FontParsePort {

    override fun parse(bytes: ByteArray): FontMeta? =
        registry.firstOrNull { (known, _) -> known.contentEquals(bytes) }?.second
}
