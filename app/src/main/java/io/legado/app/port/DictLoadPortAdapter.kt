package io.legado.app.port

import io.legado.app.core.port.DictLoadPort
import io.legado.app.core.port.SeekableSource

/**
 * [DictLoadPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调平台 assets / 文件句柄）：
 *  - 既有紧凑表开门件：
 *    `app/src/main/java/io/legado/app/help/CompactDict.kt:84`
 *    `fun open(context: Context, name: String): Table?`
 *  - 既有紧凑表字节读取：
 *    `app/src/main/java/io/legado/app/help/CompactDict.kt:89`
 *    `val bytes = context.applicationContext.assets.open(name).use { it.readBytes() }`
 *  - 中文词表既有开门调用：
 *    `app/src/main/java/io/legado/app/help/ChineseDict.kt:176`
 *    `val t = CompactDict.open(context.applicationContext, "zh_ci.bin")`
 *  - 拼音词表既有开门调用：
 *    `app/src/main/java/io/legado/app/help/ChineseDict.kt:126`
 *    `val opened = CompactDict.open(context.applicationContext, "ci_pinyin.bin")`
 *
 * TODO(R3 接线)：把 [openCompact] 桥到仓内既有紧凑 / 旧格式载入件；开门失败、损坏格式
 * 一律收敛为 `null`，不外抛。在核实可调用的既有 API 之前，本类不臆造载入件方法名；
 * 当前实现用内存登记表收束，测试 / 装配经 [register] 注入字节。
 * core 侧消费方只依赖 [DictLoadPort] 接口，grep 不到本实现类名（R4）。
 */
class DictLoadPortAdapter : DictLoadPort {

    private val registry = LinkedHashMap<String, ByteArray>()

    /** 装配 / 测试注入一条字典字节；生产接线后由载入件回填，调用方不直接调本访问器。 */
    internal fun register(name: String, bytes: ByteArray) {
        registry[name] = bytes
    }

    override fun openCompact(name: String): SeekableSource? {
        if (name.isBlank()) return null
        val bytes = registry[name] ?: return null
        return InMemorySource(name, bytes)
    }

    /** 内存字节源：[readAll] 返登记字节副本，[size] 口径为原始字节数。 */
    private class InMemorySource(
        override val name: String,
        private val bytes: ByteArray,
    ) : SeekableSource {

        override fun size(): Long = bytes.size.toLong()

        override fun readAll(): ByteArray = bytes.copyOf()
    }
}
