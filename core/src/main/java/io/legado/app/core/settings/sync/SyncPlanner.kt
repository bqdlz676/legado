package io.legado.app.core.settings.sync

/**
 * 同步计划生成器：算出本机相对远端需要推送（上传）的键。
 *
 * 只看「本机有、且与远端不一致」的键：远端缺值算不一致；两边值相同不出现在计划里，避免
 * 无谓回传。结果按字母序排列，便于日志比对与 diff 预览。拉取（下载）方向的键不在本计划内。
 */
object SyncPlanner {

    /** 需推送的键列表，字母序；相同值的键被排除。 */
    fun plan(local: SyncEnvelope, remote: SyncEnvelope): List<String> =
        local.values.keys
            .filter { key -> local.values[key] != remote.values[key] }
            .sorted()
}
