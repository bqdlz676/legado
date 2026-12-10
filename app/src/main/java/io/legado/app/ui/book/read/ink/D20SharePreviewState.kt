package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 分享卡预览半屏 · 壳层状态（patch218 承接 D20-分享 残余）。
 *
 * 职责：承接既有 [D20ShareEntryState.prepare] 装配出的 [ShareCardParams]，驱动预览半屏
 * 开合、导出请求与结果回执。本层**不持** Bitmap / Context / Uri 句柄：位图由宿主 Compose
 * 图层通道取得，落盘走既有 [io.legado.app.ui.card.ShareCard] 导出函数，本层不造第二套截图 /
 * 编码 / 命名规则。
 *
 * 状态机互斥：[CLOSED] 关闭 → [READY] 可预览 / 可导出 → [EXPORTING] 导出中（防重入）→
 * [EXPORTED] 已导出 / [FAILED] 失败可重试；[FAILED] 回到 [READY] 出口允许再次发起。
 */
enum class D20SharePreviewStatus {
    /** 半屏关闭；无入参快照。 */
    CLOSED,

    /** 入参就绪，可预览 / 可导出。 */
    READY,

    /** 导出请求已交宿主，等待位图落盘回执；重复点击不产生第二份请求。 */
    EXPORTING,

    /** 既有导出函数返回可访问 Uri，回执已挂状态。 */
    EXPORTED,

    /** 导出返回空（既有降级链已兜底）；可再次发起导出。 */
    FAILED,
}

/**
 * 一次待导出请求：书名 / 日期 / 文件名快照。
 *
 * 文件名复用既有 [io.legado.app.ui.card.shareCardFileName]（非法字符清洗 + 空书名兜底），
 * 本件不另立命名规则。
 */
data class ShareExportRequest(
    val bookName: String,
    val date: String,
    val fileName: String,
)

/**
 * 预览半屏状态持有件；纯状态迁移，不触 Android 存储 / Compose 图层。
 *
 * 兜底：入参为 `null`（无选中段）时保持 [CLOSED]，不产出空卡；导出回执空串按失败处理。
 */
class D20SharePreviewState {

    /** 当前状态；默认关闭。 */
    var status by mutableStateOf(D20SharePreviewStatus.CLOSED)
        private set

    /** 卡面入参快照；`null` = 无可预览卡片。 */
    var params: ShareCardParams? by mutableStateOf<ShareCardParams?>(null)
        private set

    /** 已导出回执 Uri 串；未导出 / 失败为 `null`。 */
    var exportedUri: String? by mutableStateOf<String?>(null)
        private set

    /** 半屏是否可见；关闭态不渲染卡面槽。 */
    val visible: Boolean get() = status != D20SharePreviewStatus.CLOSED

    /** 是否允许发起导出：就绪态与失败重试态可导出，导出中 / 已导出不可重复发起。 */
    val canExport: Boolean
        get() = status == D20SharePreviewStatus.READY || status == D20SharePreviewStatus.FAILED

    /**
     * 打开预览半屏。
     *
     * @param params 既有适配层装配的卡面入参；`null` 表示无选中段，保持关闭不产空卡。
     */
    fun open(params: ShareCardParams?) {
        if (params == null) {
            this.params = null
            exportedUri = null
            status = D20SharePreviewStatus.CLOSED
            return
        }
        this.params = params
        exportedUri = null
        status = D20SharePreviewStatus.READY
    }

    /**
     * 取待导出请求；无入参快照返回 `null`。
     * 文件名委托既有 [D20ShareAdapter.fileName]，与既有书摘图命名口径一致。
     */
    fun exportRequest(): ShareExportRequest? {
        val snapshot = params ?: return null
        return ShareExportRequest(
            bookName = snapshot.sheetName,
            date = snapshot.date,
            fileName = D20ShareAdapter.fileName(snapshot.sheetName, snapshot.date),
        )
    }

    /**
     * 发起导出：仅 [READY] / [FAILED] 可发起；迁入 [EXPORTING] 并回传请求。
     * 不可导出态（导出中 / 已导出 / 关闭）返回 `null`，宿主不重复截图落盘。
     */
    fun beginExport(): ShareExportRequest? {
        if (!canExport) return null
        val request = exportRequest() ?: return null
        status = D20SharePreviewStatus.EXPORTING
        return request
    }

    /**
     * 导出结果回执。
     *
     * @param uri 既有导出函数返回的 Uri 串；空白 / `null` 按失败落 [FAILED]，清空旧回执。
     */
    fun onExportResult(uri: String?) {
        val candidate = uri.orEmpty()
        if (candidate.isBlank()) {
            exportedUri = null
            status = D20SharePreviewStatus.FAILED
            return
        }
        exportedUri = candidate
        status = D20SharePreviewStatus.EXPORTED
    }

    /** 关闭半屏：清入参快照与回执，回到关闭态。 */
    fun dismiss() {
        status = D20SharePreviewStatus.CLOSED
        params = null
        exportedUri = null
    }
}
