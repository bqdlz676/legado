package io.legado.app.ui.book.read.sharecard

import android.content.Context
import android.graphics.Bitmap
import io.legado.app.core.compute.card.ShareCardBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 书摘分享卡 · 导出流程门面（X44）。
 *
 * 把桥接装配 → 离屏渲染 → 落盘导出串成阅读页可直接调用的一段；Activity 只负责取入参、
 * 起协程、收回执与系统分享，不接触版式 / 位图 / 落盘细节。
 *
 * 口径：
 *  - 版式与水印只吃 `core/compute/card` 公开契约，本门面不自拟规格；
 *  - 渲染位图在导出回执后统一回收，不长时间占内存；
 *  - 任意环节落空（空摘录 / 渲染异常 / 存储不足 / 落盘异常）都收口为结果失败原因，不抛崩。
 */
object ShareCardFlow {

    /**
     * 一次完整导出：装配帧 → 离屏渲染位图 → PNG 落盘。
     *
     * @param context 宿主 Context；不长期持有。
     * @param input 书摘入参（书名 / 作者 / 章节 / 正文 / 进度脚注）。
     * @param watermark 水印配置（开关 / 档位 / 锚点 / 边距 / 透明度 / 文案）。
     * @param background 背景档（纸白 / 暗色 / 护眼 / 宣纸纹理）；缺省纸白，非法值内核回落收口。
     * @return 导出结果；成功条目含 Uri / 路径 / 尺寸 / 体积，失败带确定原因。
     */
    suspend fun export(
        context: Context,
        input: ShareCardInput,
        watermark: ShareWatermarkConfig,
        background: ShareCardBackground = ShareCardBackground.PAPER,
    ): ShareCardExportResult {
        val frames = ShareCardLayoutBridge.plan(input, watermark, background)
        if (frames.isEmpty()) {
            return ShareCardExportResult(emptyList(), "书摘正文为空，未生成卡片")
        }
        val bitmaps = frames.map { frame -> ShareCardRenderer.render(frame) }
        return try {
            ShareCardExporter.export(context, frames, bitmaps)
        } finally {
            // 回执已落盘，位图不再被引用：统一回收，防长文摘多页位图积压内存。
            bitmaps.forEach { it.recycle() }
        }
    }

    /**
     * 批量导出（三期：多选书摘多卡 + 长图拼接）。
     *
     * 流程：逐条装配帧 → 离屏渲染 → 存储预检 → 逐卡落盘 → 可选长图拼接落盘。
     *
     * @param context 宿主 Context；不长期持有。
     * @param inputs 多条书摘入参；空白正文条目先过滤。
     * @param watermark 水印配置。
     * @param background 背景档（纸白 / 暗色 / 护眼 / 宣纸纹理）；缺省纸白，非法值内核回落收口。
     * @param options 批量选项（是否拼长图 / 卡间留白）。
     * @return 批量结果：成功单卡 + 可选长图 + 确定失败原因；无有效摘录 / 渲染失败 / 存储不足 / 落盘异常
     * 均收口在 [ShareCardBatchResult.failureReason]，不向 UI 抛异常。
     */
    suspend fun exportBatch(
        context: Context,
        inputs: List<ShareCardInput>,
        watermark: ShareWatermarkConfig,
        background: ShareCardBackground = ShareCardBackground.PAPER,
        options: ShareCardBatchOptions = ShareCardBatchOptions(),
    ): ShareCardBatchResult {
        val validInputs = inputs.filter { it.excerpt.isNotBlank() }
        if (validInputs.isEmpty()) {
            return ShareCardBatchResult(emptyList(), null, "暂无划线或书签，无可摘内容")
        }

        val planned = withContext(Dispatchers.Default) {
            ShareCardLayoutBridge.planBatch(validInputs, watermark, background)
        }
        if (planned.isEmpty()) {
            return ShareCardBatchResult(emptyList(), null, "书摘正文为空，未生成卡片")
        }
        val frames = planned.flatMap { it.second }

        val bitmaps: List<Bitmap> = try {
            withContext(Dispatchers.Default) { frames.map { ShareCardRenderer.render(it) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return ShareCardBatchResult(emptyList(), null, "位图渲染失败：${e.message ?: "未知异常"}")
        }

        // 存储预检：可用空间不足直接收口，不落半成品、不留半截文件。
        val neededBytes = ShareCardExporter.estimateNeededBytes(bitmaps)
        if (ShareCardExporter.freeBytesAvailable(context) < neededBytes) {
            bitmaps.forEach { it.recycle() }
            return ShareCardBatchResult(emptyList(), null, "存储空间不足，无法落盘，请清理后重试")
        }

        val items: List<ExportedCard>
        val longImage: LongImageExport?
        var stitched: Bitmap? = null
        try {
            items = ShareCardExporter.export(context, frames, bitmaps).items
            if (options.stitchLongImage && bitmaps.size > 1) {
                stitched = withContext(Dispatchers.Default) {
                    ShareCardStitcher.stitch(bitmaps, options.gapPx)
                }
                longImage = stitched?.let {
                    ShareCardExporter.exportLongImage(context, it, bitmaps.size, longImageBaseName(validInputs))
                }
            } else {
                longImage = null
            }
        } finally {
            stitched?.recycle()
            bitmaps.forEach { it.recycle() }
        }

        val failure = when {
            items.isEmpty() && longImage == null -> "图片导出失败，书摘文字未写成图片，可重试"
            items.size < frames.size -> "部分卡片导出失败，可重试未成功条目"
            else -> null
        }
        return ShareCardBatchResult(items, longImage, failure)
    }

    /** 长图文件名主干：取首条书名，缺省回落「摘录」；扩展名与「_长图」由导出件补。 */
    private fun longImageBaseName(inputs: List<ShareCardInput>): String =
        inputs.firstOrNull()?.bookTitle?.trim().orEmpty().ifBlank { "摘录" }
}
