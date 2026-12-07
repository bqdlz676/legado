package io.legado.app.model.unresolved

import android.content.Context
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray

/**
 * 认领暂停闸：读取开放考据出站箱里 pending 的台账条目 id 集合。
 *
 * 口径对齐方案 §4.2 / §5.4：条目被人工认领（出站箱 pending）期间，自愈通道暂停探测，
 * 避免与人工考据双写；认领放弃 / 采纳后由流水线或后续版本回退，本闸只读当前私有快照。
 *
 * 分层说明：出站箱记录由 `ui.lexicon.reward.RewardOutboxStore` 落盘；本闸在 model 层
 * 按其私有文件 schema 只读解析 `ledgerId` / `status` 两个字段，不反向引用 ui 类型，
 * 不写出站箱、不改台账。文件缺件 / 损坏按空集合兜底，不抛穿透。
 */
object RewardClaimGate {

    /** 出站箱私有文件名（与 RewardOutboxStore 落盘名一致）。 */
    private const val OUTBOX_FILE = "reward_outbox.json"

    /** 已认领（pending）台账 id 集合；解析失败 / 缺件返空表。 */
    fun claimedLedgerIds(context: Context): Set<String> = runCatching {
        val file = java.io.File(context.filesDir, OUTBOX_FILE)
        if (!file.isFile) return@runCatching emptySet()
        val json = file.readText(Charsets.UTF_8)
        val rows = GSON.fromJsonArray<Map<String, Any?>>(json).getOrElse { emptyList() }
        rows.filter { it["status"]?.toString() == "PENDING" }
            .mapNotNull { it["ledgerId"]?.toString()?.takeIf(String::isNotBlank) }
            .toSet()
    }.getOrElse { emptySet() }
}
