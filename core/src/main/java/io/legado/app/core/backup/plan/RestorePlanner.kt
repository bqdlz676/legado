package io.legado.app.core.backup.plan

import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.model.BackupManifest

/**
 * 恢复顺序编排：按固定类别优先序把待恢复条目排成路径列表。
 *
 * 为什么顺序固定：恢复是有依赖的——先落设置打底，应用才能以正确配置运行；再落源规则，
 * 书条目解析才有规则可用；随后是书本体、阅读进度、书签批注；封面可再生放后；杂项最后。
 * 若顺序交给上层随意编排，可能出现进度先于书本体写入、源规则缺失时解析书条目等中间态。
 * 同一类别内按路径字典序升序，保证同一份清单两次编排结果一致。
 */
private val RESTORE_PRIORITY: List<BackupCategory> = listOf(
    BackupCategory.Settings,
    BackupCategory.Sources,
    BackupCategory.Books,
    BackupCategory.Progress,
    BackupCategory.Marks,
    BackupCategory.Covers,
    BackupCategory.Other,
)

/**
 * 据清单与校验结论排出恢复路径列表。
 *
 * [RestoreVerdict.Partial] 时跳过损坏项与缺失项，只排可恢复条目；[RestoreVerdict.Ok]
 * 时排全部清单条目。返回路径顺序即建议的读取写回顺序。
 */
fun plan(manifest: BackupManifest, verdict: RestoreVerdict): List<String> {
    val skip = when (verdict) {
        RestoreVerdict.Ok -> emptySet()
        is RestoreVerdict.Partial -> (verdict.missing + verdict.corrupt).toSet()
    }
    return RESTORE_PRIORITY.flatMap { category ->
        manifest.entries
            .filter { it.category == category && it.path !in skip }
            .sortedBy { it.path }
            .map { it.path }
    }
}
