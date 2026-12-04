package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * [AssetLineReader] 单测：混排行尾切分口径、缺件返空序列并留降级痕。
 * 夹具用内存假源注入，不读 assets、不跑编译链。
 */
class AssetLineReaderTest {

    private fun sourceOf(files: Map<String, String>): AssetSource = object : AssetSource {
        override fun open(path: String): InputStream? =
            files[path]?.let { ByteArrayInputStream(it.toByteArray(StandardCharsets.UTF_8)) }

        override fun exists(path: String): Boolean = files.containsKey(path)

        override fun bytes(path: String): Long = files[path]?.length?.toLong() ?: -1L

        override fun list(prefix: String): List<String> = emptyList()
    }

    /** ① CRLF / LF / 单独 CR 混排：三种行尾都切成独立行，不留残留 terminator。 */
    @Test
    fun `mixed CRLF LF and CR line endings split into lines`() {
        val content = "# header\ral:00001\t甲\t甲\tci:1\nexact\thigh\tzh.bin\r\n"
        val reader = AssetLineReader(sourceOf(mapOf("lemma.tsv" to content)), DegradationLog())

        val lines = reader("lemma.tsv").toList()

        assertEquals(3, lines.size)
        assertEquals("# header", lines[0])
        assertEquals("al:00001\t甲\t甲\tci:1", lines[1])
        assertEquals("exact\thigh\tzh.bin", lines[2])
    }

    /** ② 缺文件：返回空序列，不抛；降级缓冲记一条 reason=`missing`。 */
    @Test
    fun `missing file yields empty sequence and records missing degradation`() {
        val log = DegradationLog()
        val reader = AssetLineReader(sourceOf(emptyMap()), log)

        val lines = reader("people/person_relation.tsv").toList()

        assertTrue(lines.isEmpty())
        assertEquals(1, log.size())
        val record = log.snapshot().first()
        assertEquals("people/person_relation.tsv", record.path)
        assertEquals("missing", record.reason)
    }
}
