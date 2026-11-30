package io.legado.app.core.port

/**
 * Port 类接口（字体来源副作用端口，实现可换）。
 *
 * 归属理由：字体字节从哪里来（内置资产目录 / 用户字体目录 / 打包资源）是跨实现的副作用——
 * 功能编排一旦直调 AssetManager / 文件系统，就无法在纯 JVM 单测里用假实现跑通。
 * 本端口把「枚举可用字体 / 判可用 / 取体积 / 取字节」抽象出去：生产实现走平台来源，
 * 测试实现走内存假表。符合规范 §1.3「Port 是可接的前提」，与 [ClockPort] 同类。
 *
 * 边界（core 纯度）：本接口零 android import；不出现 Typeface / FontFamily / 资源句柄，
 * 句柄构造与排版呈现归视觉侧。所有方法不得抛异常：读不到一律返回空集合 / null / false，
 * 由上层回退路径收口，不出空白态、不崩。
 */
interface FontSourcePort {

    /** 列出本来源下全部可用字体标识（文件名 / 资源名，原样保留大小写）；不可读返回空集合。 */
    fun listAvailable(): List<String>

    /** 该标识是否就位且可读取；取不到 / 不可读返回 false，不许抛异常。 */
    fun isAvailable(identity: String): Boolean

    /** 标识对应体积（字节）；不存在 / 不可读返回 null（供体积红线校验，不参与缺字回退）。 */
    fun sizeOf(identity: String): Long?

    /** 按标识取全部字节；不存在 / 损坏 / 读取失败返回 null，由上层走回退链。 */
    fun bytesOf(identity: String): ByteArray?
}

/**
 * Noop 实现：永远返回空 / null / false，供装配缺失时占位（规范 §4.2 缺失降级）。
 * 与 [io.legado.app.core.provider.NoopEntityProvider] 同口径：视觉侧按「没有可用字体」
 * 渲染，直落系统兜底，不崩。
 */
class NoopFontSourcePort : FontSourcePort {

    override fun listAvailable(): List<String> = emptyList()

    override fun isAvailable(identity: String): Boolean = false

    override fun sizeOf(identity: String): Long? = null

    override fun bytesOf(identity: String): ByteArray? = null
}
