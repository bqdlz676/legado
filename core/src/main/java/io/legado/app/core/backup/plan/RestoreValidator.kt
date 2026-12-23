package io.legado.app.core.backup.plan

import io.legado.app.core.backup.model.BackupEntry
import io.legado.app.core.backup.model.BackupManifest

/**
 * 恢复校验结论：完整可恢复，或部分可恢复（缺失项与损坏项分别列出）。
 *
 * 为什么分两类而不是一个失败清单：缺失是备份包里根本没有这份条目，损坏是条目在但
 * 校验值对不上；前者恢复时跳过即可，后者可能被污染、需上层决定是否隔离，处置动作不同。
 */
sealed interface RestoreVerdict {

    /** 完整：清单条目全部到齐且校验值相符。 */
    object Ok : RestoreVerdict

    /**
     * 部分可恢复。
     *
     * @param missing 清单中未在回包出现的条目路径（升序）。
     * @param corrupt 条目在但校验值与清单不符的路径（升序）。
     */
    data class Partial(
        val missing: List<String>,
        val corrupt: List<String>,
    ) : RestoreVerdict
}

/**
 * 对照清单核对回包条目：分别找出缺失项与损坏项，出封闭结论。
 *
 * 判定规则：清单条目在回包中找不到 → 记缺失；找到但两侧校验值均已校验且不相等 →
 * 记损坏。任一侧校验值为未校验标记（-1）时不判损坏，留待读取字节后再核。
 * 本函数纯：不读字节、不碰端口、不抛异常；同输入两次结论一致。
 */
fun validate(manifest: BackupManifest, present: List<BackupEntry>): RestoreVerdict {
    val byPath = present.associateBy { it.path }
    val missing = mutableListOf<String>()
    val corrupt = mutableListOf<String>()

    for (entry in manifest.entries) {
        val got = byPath[entry.path]
        if (got == null) {
            missing += entry.path
            continue
        }
        val bothChecked = entry.crc32 >= 0L && got.crc32 >= 0L
        if (bothChecked && entry.crc32 != got.crc32) {
            corrupt += entry.path
        }
    }

    return if (missing.isEmpty() && corrupt.isEmpty()) {
        RestoreVerdict.Ok
    } else {
        RestoreVerdict.Partial(missing.sorted(), corrupt.sorted())
    }
}
