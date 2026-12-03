package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.text.glossary.LineReader
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * 真实资产行流：把注入的 [AssetSource] 字节流适配成装配层 [LineReader]。
 *
 * 为什么单列一件：Catalog / Loader 只认函数类型行序列，不碰句柄与编码；本件是生产侧
 * 唯一接 assets 的位置，测试侧另用内存假源注入行序列，两侧装载逻辑零分叉。
 *
 * 〔流式口径〕缓冲读行器逐行 readLine，不 readBytes 整表入内存（大表不落地）；`\r\n`、
 * `\n`、单独 `\r` 三种行尾由读行器收口。缺件不抛：开流即 null 时记一条 reason=`missing`
 * 进降级缓冲并返回空序列，装配层按空台账走；流中途异常同样收尾不抛，已读出的行照常带出。
 */
class AssetLineReader(
    private val source: AssetSource,
    private val degradationLog: DegradationLog,
) {

    /** 装配层行序列口；[relPath] 相对 assets 根。 */
    operator fun invoke(relPath: String): Sequence<String> {
        val stream = source.open(relPath) ?: run {
            degradationLog.record(relPath, "missing")
            return emptySequence()
        }
        return sequence {
            val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8))
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    yield(line)
                }
            } catch (_: Throwable) {
                // 读流中途失败：关句柄收尾，不向装配层抛穿透异常。
                runCatching { stream.close() }
            } finally {
                runCatching { reader.close() }
            }
        }
    }

    /** 包成 Catalog 可直接注入的函数类型；引用本件实例，不复制行序列。 */
    fun asLineReader(): LineReader = { relPath -> invoke(relPath) }
}
