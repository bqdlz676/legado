package io.legado.app.ui.config.backuptool.state

import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.restore.conflict.ConflictKind

/**
 * 备份包清单头（不可变）。
 *
 * 既有本地 legacy 包不带清单头：此时 [BackupHeader] 整体为 null，预检面板用 [PrecheckResult.versionNote]
 * 说明「无清单头」口径，不把版本字段猜成 0 或空串后假装兼容。
 *
 * @param version 清单格式版本；恢复侧据此判断能否解析。
 * @param createdAtMs 生成时间戳（毫秒），接线层注入，本结构不读时钟。
 * @param appVersion 打包时应用版本号，仅留痕展示。
 * @param sourceName 源文件名 / 路径，供人读对账。
 */
data class BackupHeader(
    val version: Int,
    val createdAtMs: Long,
    val appVersion: String,
    val sourceName: String,
)

/**
 * 预检冲突项（不可变）。
 *
 * @param entity 实体名（书名 / 源名等）；空白由说明层兜底「实体」。
 * @param kind 冲突四态，口径对齐 [ConflictKind]。
 * @param note 人读说明，收口 core `ConflictNote` 措辞规则。
 */
data class PrecheckConflict(
    val entity: String,
    val kind: ConflictKind,
    val note: String,
)

/**
 * 预检结果（不可变）：表头 + 分组条目计数 + 冲突清单 + 缺失 / 损坏项 + 版本提示。
 *
 * @param header 清单头；legacy 包无清单头时为 null。
 * @param totalEntries 包内可识别条目总数。
 * @param byCategory 类别 → 条目数；未出现的类别不出现在结果里。
 * @param conflicts 与本地既有记录比对出的冲突项。
 * @param missing 清单中缺失的条目路径（升序）。
 * @param corrupt 在包内但校验值不符的条目路径（升序）。
 * @param versionNote 版本 / 清单头缺失提示；无提示时为 null。
 */
data class PrecheckResult(
    val header: BackupHeader?,
    val totalEntries: Int,
    val byCategory: Map<BackupCategory, Int>,
    val conflicts: List<PrecheckConflict>,
    val missing: List<String>,
    val corrupt: List<String>,
    val versionNote: String?,
)

/**
 * 预检后三选决策：覆盖写入 / 跳过冲突项 / 取消导入。
 * 与既有恢复链的关系：决策只登记在本桥；实际落地仍走既有 `Restore` 公开入口，本面板不另写恢复器。
 */
enum class ImportDecision {
    /** 覆盖：远端记录写入并替换本地同键记录。 */
    OVERWRITE,

    /** 跳过：冲突项不写，仅导入本地缺失项。 */
    SKIP,

    /** 取消：放弃本轮导入，本地数据不动。 */
    CANCEL,
}
