package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * D27 音效资产落地契约测试（纯 JVM，无 Robolectric / 无 mock 到虚无）。
 *
 * 解析器以真实 `res/raw/` 目录的文件名清单驱动：注册表 12 个可发声键全部解析为
 * [SoundAssetStatus.PRESENT]，两项无声恒为 [SoundAssetStatus.SILENT]；
 * `assets-manifest.json` 与注册表 key / raw 名一一对应，体积、时长、sha256 与
 * 落盘文件逐项一致。
 */
class SoundAssetLandingTest {

    private val snapshotRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }.first { root ->
            listOf("src/app/src/main/res/raw", "app/src/main/res/raw").any { File(root, it).isDir }
        }
    }

    private val rawDir: File by lazy {
        listOf("src/app/src/main/res/raw", "app/src/main/res/raw")
            .map { File(snapshotRoot, it) }
            .first { it.isDir }
    }

    private val manifestFile: File by lazy {
        File(snapshotRoot, "tools/assets-manifest.json")
    }

    /** 真实文件名清单驱动的解析器：资源名 = raw 目录下文件名去扩展名（对齐 Android 侧 getIdentifier 口径）。 */
    private val realResolver: SoundAssetResolver by lazy {
        val stems = rawDir.listFiles()?.map { it.nameWithoutExtension }.orEmpty().toSet()
        SoundAssetResolver { rawName -> rawName in stems }
    }

    private val audibleEntries: List<SoundRegistryEntry>
        get() = SoundRegistry.entries.filter { !it.silent }

    private data class ManifestEntry(
        val eventKey: String,
        val rawName: String,
        val path: String,
        val bytes: Long,
        val sha256: String,
        val durationMs: Int,
    )

    private fun parseManifest(): List<ManifestEntry> {
        val text = manifestFile.readText()
        val blocks = Regex("""\{[^{}]*"eventKey"[^{}]*\}""").findAll(text).toList()
        return blocks.map { match ->
            val body = match.value
            fun stringField(key: String): String =
                Regex("""\"$key"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1)
                    ?: error("manifest 缺字段 $key")
            fun longField(key: String): Long =
                Regex("""\"$key"\s*:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toLong()
                    ?: error("manifest 缺字段 $key")
            ManifestEntry(
                eventKey = stringField("eventKey"),
                rawName = stringField("rawName"),
                path = stringField("path"),
                bytes = longField("bytes"),
                sha256 = stringField("sha256"),
                durationMs = longField("durationMs").toInt(),
            )
        }
    }

    private data class WavHeader(
        val audioFormat: Int,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val frames: Int,
    )

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or (bytes[offset + 1].toInt() and 0xff shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xff) or
            ((bytes[offset + 1].toLong() and 0xff) shl 8) or
            ((bytes[offset + 2].toLong() and 0xff) shl 16) or
            ((bytes[offset + 3].toLong() and 0xff) shl 24)

    private fun parseWavHeader(file: File): WavHeader {
        val bytes = file.readBytes()
        assertTrue("${file.name} 文件过短", bytes.size >= 44)
        assertEquals("RIFF", String(bytes.copyOfRange(0, 4)))
        assertEquals("WAVE", String(bytes.copyOfRange(8, 12)))
        val audioFormat = u16(bytes, 20)
        val channels = u16(bytes, 22)
        val sampleRate = u32(bytes, 24).toInt()
        val bitsPerSample = u16(bytes, 34)
        var frames = 0
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes.copyOfRange(offset, offset + 4))
            val chunkSize = u32(bytes, offset + 4).toInt()
            if (chunkId == "data") {
                frames = chunkSize / (channels * bitsPerSample / 8)
                break
            }
            offset += 8 + chunkSize + (chunkSize and 1)
        }
        return WavHeader(audioFormat, channels, sampleRate, bitsPerSample, frames)
    }

    // 1. 12 个可发声键对真实 raw 目录全部 PRESENT。
    @Test
    fun allAudibleEntriesResolvePresentAgainstRealRawDir() {
        audibleEntries.forEach { entry ->
            assertEquals(
                "${entry.eventKey} 应在 raw 目录解析为在位",
                SoundAssetStatus.PRESENT,
                SoundRegistry.resolveStatus(entry, realResolver),
            )
        }
        assertEquals(12, audibleEntries.size)
    }

    // 2. raw 目录真实文件名集合与注册表可发声 raw 名一一对应。
    @Test
    fun realRawDirStemsMatchRegistryRawNames() {
        val expected = audibleEntries.map { it.assetPath ?: error("可发声条目应有资源名") }.toSet()
        val onDisk = rawDir.listFiles()
            ?.filter { it.name.startsWith("ink_") }
            ?.map { it.nameWithoutExtension }
            .orEmpty()
            .toSet()
        assertEquals(expected, onDisk)
    }

    // 3. 两项无声条目对真实解析器恒为 SILENT，不查资源表。
    @Test
    fun silentEntriesResolveSilentAgainstRealResolver() {
        SoundRegistry.silentEntries().forEach { entry ->
            assertEquals(
                "${entry.eventKey} 为规格无声项",
                SoundAssetStatus.SILENT,
                SoundRegistry.resolveStatus(entry, realResolver),
            )
        }
    }

    // 4. 真实资产在位时，缺失清单为空。
    @Test
    fun missingEntriesListEmptyAgainstRealAssets() {
        assertTrue(SoundRegistry.missingEntries(realResolver).isEmpty())
    }

    // 5. manifest 的 eventKey 集合与注册表可发声键集合全等。
    @Test
    fun manifestEventKeysMatchRegistryAudibleKeys() {
        val manifestKeys = parseManifest().map { it.eventKey }.toSet()
        assertEquals(audibleEntries.map { it.eventKey }.toSet(), manifestKeys)
    }

    // 6. manifest 的 rawName 集合与注册表归宿资源名全等。
    @Test
    fun manifestRawNamesMatchRegistryRawNames() {
        val expected = audibleEntries.map { it.assetPath ?: error("可发声条目应有资源名") }.toSet()
        assertEquals(expected, parseManifest().map { it.rawName }.toSet())
    }

    // 7. manifest 登记的路径在磁盘上真实存在。
    @Test
    fun manifestPathsExistOnDisk() {
        parseManifest().forEach { entry ->
            assertTrue("${entry.eventKey} 路径不在磁盘：${entry.path}", File(snapshotRoot, entry.path).isFile)
        }
    }

    // 8. manifest 字节数与文件实际长度一致。
    @Test
    fun manifestBytesMatchActualFileLength() {
        parseManifest().forEach { entry ->
            assertEquals(entry.eventKey, entry.bytes, File(snapshotRoot, entry.path).length())
        }
    }

    // 9. manifest 的 sha256 与文件实际摘要一致。
    @Test
    fun manifestSha256MatchesFileDigest() {
        val digest = MessageDigest.getInstance("SHA-256")
        parseManifest().forEach { entry ->
            val actual = digest.digest(File(snapshotRoot, entry.path).readBytes())
                .joinToString("") { "%02x".format(it) }
            assertEquals(entry.eventKey, entry.sha256, actual)
        }
    }

    // 10. 单文件体积 < 200KB。
    @Test
    fun everyAssetUnderPerFileSizeCap() {
        parseManifest().forEach { entry ->
            assertTrue("${entry.eventKey} 体积 ${entry.bytes}B 超 200KB", entry.bytes < 200L * 1024)
        }
    }

    // 11. 打包时长落在 60–400ms 窗口。
    @Test
    fun everyAssetDurationWithinPackagingWindow() {
        parseManifest().forEach { entry ->
            assertTrue(
                "${entry.eventKey} 时长 ${entry.durationMs}ms 越界",
                entry.durationMs in 60..400,
            )
        }
    }

    // 12. 每个 WAV 为 PCM / 16-bit / 单声道 / 44.1kHz。
    @Test
    fun everyAssetIsPcm16Mono44100() {
        parseManifest().forEach { entry ->
            val header = parseWavHeader(File(snapshotRoot, entry.path))
            assertEquals("${entry.eventKey} 非 PCM", 1, header.audioFormat)
            assertEquals("${entry.eventKey} 非单声道", 1, header.channels)
            assertEquals("${entry.eventKey} 采样率不符", 44100, header.sampleRate)
            assertEquals("${entry.eventKey} 位深不符", 16, header.bitsPerSample)
        }
    }

    // 13. raw 目录下不存在注册表之外的 ink_* 资产。
    @Test
    fun noUnregisteredInkAssetOnDisk() {
        val registered = audibleEntries.map { it.assetPath ?: error("可发声条目应有资源名") }.toSet()
        rawDir.listFiles()
            ?.filter { it.name.startsWith("ink_") }
            ?.forEach { file ->
                assertTrue("未登记资产 ${file.nameWithoutExtension}", file.nameWithoutExtension in registered)
            }
    }

    // 14. manifest 时长与 WAV 头实测帧数折算时长一致。
    @Test
    fun manifestDurationMatchesWavHeaderFrames() {
        parseManifest().forEach { entry ->
            val header = parseWavHeader(File(snapshotRoot, entry.path))
            val actualMs = Math.round(header.frames.toDouble() / header.sampleRate * 1000)
            assertEquals(entry.eventKey, entry.durationMs, actualMs)
        }
    }
}
