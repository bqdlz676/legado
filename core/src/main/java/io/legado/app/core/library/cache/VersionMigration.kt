package io.legado.app.core.library.cache

/**
 * Schema 版本号：主版本 + 次版本，纯值对象。
 *
 * @param major 主版本；主版本号变动即视为跨代 schema，需要迁移
 * @param minor 次版本；同主版本内的兼容修订，不触发迁移
 */
data class SchemaVersion(val major: Int, val minor: Int)

/**
 * 是否需要迁移：仅当目标主版本高于来源主版本时为 true。
 *
 * 同主版本（含次版本升降）走兼容路径，不迁移；主版本回退（downgrade）本件不规划迁移，
 * 由接线层按降级策略另行处理，纯判定不做改写。
 */
fun needsMigration(from: SchemaVersion, to: SchemaVersion): Boolean = to.major > from.major

/**
 * 生成按序迁移步骤名；纯字符串计划，不触碰任何实际数据改写。
 *
 * 返回口径：
 * - 不需要迁移（同主版本 / 回退）→ 空清单；
 * - 主版本升级 → 固定四步有序计划：快照可读校验 → 主版本 schema 迁移 → 字段映射与归一化
 *   → 写入新版本号。步骤名供日志与进度条回源展示，本件不执行其中任何一步。
 */
fun migratePlan(from: SchemaVersion, to: SchemaVersion): List<String> {
    if (!needsMigration(from, to)) return emptyList()
    return listOf(
        "校验当前快照可读",
        "迁移主版本 schema：${from.major} → ${to.major}",
        "字段映射与归一化",
        "写入新版本号 ${to.major}.${to.minor}",
    )
}
