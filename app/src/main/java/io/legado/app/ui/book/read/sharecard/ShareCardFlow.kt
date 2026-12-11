package io.legado.app.ui.book.read.sharecard

import android.content.Context

/**
 * 书摘分享卡 · 导出流程门面（X44）。
 *
 * 把桥接装配 → 离屏渲染 → 落盘导出串成阅读页可直接调用的一段；Activity 只负责取入参、
 * 起协程、收回执与系统分享，不接触版式 / 位图 / 落盘细节。
 *
 * 口径：
 *  - 版式与水印只吃 `core/compute/card` 公开契约，本门面不自拟规格；
 *  - 渲染位图在导出回执后统一回收，不长时间占内存；
 *  - 任意环节落空（空摘录 / 落盘异常）都收口为 [ShareCardExportResult.failureReason]，不抛崩。
 */
object ShareCardFlow {

    /**
     * 一次完整导出：装配帧 → 离屏渲染位图 → PNG 落盘。
     *
     * @param context 宿主 Context；不长期持有。
     * @param input 书摘入参（书名 / 作者 / 章节 / 正文 / 进度脚注）。
     * @param watermark 水印配置（开关 / 档位 / 锚点 / 边距 / 透明度 / 文案）。
     * @return 导出结果；成功条目含 Uri / 路径 / 尺寸 / 体积，失败带确定原因。
     */
    suspend fun export(
        context: Context,
        input: ShareCardInput,
        watermark: ShareWatermarkConfig,
    ): ShareCardExportResult {
        val frames = ShareCardLayoutBridge.plan(input, watermark)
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
}
