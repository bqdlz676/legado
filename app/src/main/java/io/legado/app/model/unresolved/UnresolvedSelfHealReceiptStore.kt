package io.legado.app.model.unresolved

import android.content.Context
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import java.io.File

/**
 * 自愈回执流水（应用私有目录暂存）。
 *
 * 落盘位置：`<context.filesDir>/unresolved_selfheal_flow.json`——应用私有目录，
 * 非 `app/src/main/assets/`。本件不提供任何写台账 / 主表 / `data_manifest.json` 的入口；
 * 候选证据本体归流水线落 `_evidence/`，App 侧只记件名与判定留痕。
 *
 * 兜底：文件缺件 / 损坏按空序列处理；写入失败 [append] 返 false，不把 IO 异常抛进任务链路。
 * 口径对齐出站箱纪律：重复跑幂等覆盖写由调用方在条目级裁决，本流水只追加本轮回执。
 */
class UnresolvedSelfHealReceiptStore(context: Context) {

    private val flowFile: File = File(context.filesDir, FILE_NAME)

    /** 全量回执（按落盘序）；解析失败 / 缺件返空表。 */
    fun list(): List<SelfHealReceipt> = runCatching {
        if (!flowFile.isFile) return@runCatching emptyList()
        val json = flowFile.readText(Charsets.UTF_8)
        GSON.fromJsonArray<SelfHealReceipt>(json).getOrElse { emptyList() }
    }.getOrElse { emptyList() }

    /** 追加一批回执；入库成功全量回写私有文件并返 true；IO / 序列化失败返 false。 */
    fun append(receipts: List<SelfHealReceipt>): Boolean {
        if (receipts.isEmpty()) return true
        val next = list() + receipts
        return runCatching {
            flowFile.parentFile?.mkdirs()
            flowFile.writeText(GSON.toJson(next), Charsets.UTF_8)
            true
        }.getOrElse { false }
    }

    private companion object {
        const val FILE_NAME = "unresolved_selfheal_flow.json"
    }
}
