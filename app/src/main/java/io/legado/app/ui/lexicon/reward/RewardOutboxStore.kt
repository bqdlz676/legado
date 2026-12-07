package io.legado.app.ui.lexicon.reward

import android.content.Context
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import java.io.File
import java.time.Instant
import java.util.UUID

/**
 * 开放考据出站箱（应用私有目录暂存）。
 *
 * 落盘位置：`<context.filesDir>/reward_outbox.json`——应用私有目录，非 `app/src/main/assets/`。
 * 本件不提供任何写 assets 主表 / 写 `data_manifest.json` 的入口；复核采纳与入库一律由数据流水线
 * `--promote` → `sync-ledger` → manifest 脚本重建完成，App 侧不触碰这三步。
 *
 * 兜底：文件缺件 / 损坏按空序列处理；写入失败 [add] 返 false，不把 IO 异常抛进 UI 链路。
 * 重复提交：同 ledgerId 多条记录并案保留，不覆盖首条（方案 §4.5 重复提交口径）。
 */
class RewardOutboxStore(context: Context) {

    private val outboxFile: File = File(context.filesDir, FILE_NAME)

    /** 全量出站箱记录（按落盘序）；解析失败 / 缺件返空表。 */
    fun list(): List<RewardSubmission> = runCatching {
        if (!outboxFile.isFile) return@runCatching emptyList()
        val json = outboxFile.readText(Charsets.UTF_8)
        GSON.fromJsonArray<RewardSubmission>(json).getOrElse { emptyList() }
    }.getOrElse { emptyList() }

    /** 已认领（pending）台账 id 集合：供列表「已认领 · 待审」角标回显。 */
    fun claimedLedgerIds(): Set<String> =
        list()
            .filter { it.status == RewardSubmissionStatus.PENDING }
            .map { it.ledgerId }
            .toSet()

    /**
     * 登记一条提交记录。
     *
     * 出处必填校验不通过（[RewardSubmission.hasRequiredSource] 为 false）直接拒收入箱；
     * 入库成功全量回写私有文件并返 true；IO / 序列化失败返 false，不抛穿透。
     */
    fun add(
        ledgerId: String,
        subject: String,
        domain: String,
        claimant: String,
        sourceLocation: String,
        excerpt: String,
    ): Boolean {
        val submission = RewardSubmission(
            submissionId = UUID.randomUUID().toString(),
            ledgerId = ledgerId,
            subject = subject,
            domain = domain,
            claimant = claimant.trim(),
            sourceLocation = sourceLocation.trim(),
            excerpt = excerpt.trim(),
            submittedAtUtc = Instant.now().toString(),
            status = RewardSubmissionStatus.PENDING,
        )
        if (!submission.hasRequiredSource) return false
        val next = list() + submission
        return runCatching {
            outboxFile.parentFile?.mkdirs()
            outboxFile.writeText(GSON.toJson(next), Charsets.UTF_8)
            true
        }.getOrElse { false }
    }

    private companion object {
        const val FILE_NAME = "reward_outbox.json"
    }
}
