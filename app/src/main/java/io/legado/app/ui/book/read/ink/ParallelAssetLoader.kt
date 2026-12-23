package io.legado.app.ui.book.read.ink

import android.content.Context
import io.legado.app.core.compare.ParallelAlignment
import io.legado.app.core.compare.ParallelCatalog
import io.legado.app.core.compare.ParallelEntry
import io.legado.app.core.compare.ParallelSegment
import io.legado.app.constant.AppLog
import java.nio.charset.StandardCharsets

/**
 * 对照双列阅读 · 内置资产装载器（薄 Android 接缝）。
 *
 * 分层口径：TSV 解析与异文判定全在 core 纯函数 [ParallelCatalog] / [ParallelAlignment]；
 * 本件只负责把 APK `assets/reading/parallel/` 下的目录与段落文件读成文本喂给纯函数。
 *
 * 兜底口径：资产缺件 / 读流异常 / 空文件一律返回空列表，不抛异常、不伪造条目；
 * 上层选择器据此落「本章无可对照」兜底态，不白屏不崩。
 */
internal class ParallelAssetLoader(context: Context) {

    private val assets = context.applicationContext.assets

    /** 装载对照目录（`parallel_index.tsv`）；失败返回空列表。 */
    fun loadCatalog(): List<ParallelEntry> {
        val text = readText(CATALOG_PATH) ?: return emptyList()
        return ParallelCatalog.parseIndex(text)
    }

    /** 按配对编号装载段落 TSV（`$id.tsv`）；编号为空或失败返回空列表。 */
    fun loadSegments(id: String): List<ParallelSegment> {
        if (id.isBlank()) return emptyList()
        val text = readText(segmentPath(id)) ?: return emptyList()
        return ParallelAlignment.parseSegments(text)
    }

    /** 读资产为 UTF-8 文本；任一步失败返回 null，由调用方走兜底。 */
    private fun readText(path: String): String? = runCatching {
        assets.open(path).use { stream ->
            stream.readBytes().toString(StandardCharsets.UTF_8)
        }
    }.fold(
        onSuccess = { it },
        onFailure = { AppLog.put("对照资产读取失败：$path", it); null },
    )

    private fun segmentPath(id: String): String = "$PARALLEL_DIR/$id.tsv"

    companion object {
        /** 资产目录前缀；与 `app/src/main/assets/reading/parallel/` 对齐。 */
        private const val PARALLEL_DIR = "reading/parallel"

        /** 目录 TSV 相对资产根路径。 */
        const val CATALOG_PATH = "$PARALLEL_DIR/parallel_index.tsv"
    }
}
