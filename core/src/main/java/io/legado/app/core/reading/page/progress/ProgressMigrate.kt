package io.legado.app.core.reading.page.progress

/**
 * 旧版进度迁移：识别历史版本串，越界补默认，升版本号到 v1。
 *
 * 〔支持旧形〕
 * - `v1:<current>:<total>:<firstChar>`：现行版，直通夹取。
 * - `v0:<current>:<total>`：旧二字段版，firstChar 缺省补 0。
 * - 裸三整数 / 裸二整数：无版本前缀的历史落字，按序补缺省。
 * - 其余非法串：回落 [PageProgress.Empty]，不抛异常。
 *
 * [Outcome.upgraded] 为 true 表示由旧版升到 v1；[Outcome.traces] 记录补默认 / 回落动作。
 */
object ProgressMigrate {

    data class Outcome(
        val progress: PageProgress,
        val upgraded: Boolean,
        val traces: List<String>,
    )

    fun migrate(raw: String?): Outcome {
        if (raw.isNullOrBlank()) {
            return Outcome(PageProgress.Empty, false, listOf("空串回落默认进度"))
        }

        val parts = raw.trim().split(":")
        val numbered = parts.map { it.toIntOrNull() }

        // 现行 v1：四字段齐全，直通夹取。
        if (parts[0] == "v1" && parts.size == 4 && numbered.subList(1, 4).all { it != null }) {
            val current = numbered[1]!!
            val total = numbered[2]!!
            val first = numbered[3]!!
            return Outcome(PageProgress.of(current, total, first), false, emptyList())
        }

        // 旧 v0：二字段，firstChar 缺省补 0，升版本号。
        if (parts[0] == "v0" && parts.size == 3 && numbered[1] != null && numbered[2] != null) {
            val progress = PageProgress.of(numbered[1]!!, numbered[2]!!, 0)
            return Outcome(progress, true, listOf("v0 旧版升 v1：firstChar 缺省补 0"))
        }

        // 无前缀裸三整数：current / total / firstChar。
        if (parts.size == 3 && numbered.all { it != null }) {
            val progress = PageProgress.of(numbered[0]!!, numbered[1]!!, numbered[2]!!)
            return Outcome(progress, true, listOf("无前缀旧形升 v1"))
        }

        // 无前缀裸二整数：current / total，firstChar 补 0。
        if (parts.size == 2 && numbered.all { it != null }) {
            val progress = PageProgress.of(numbered[0]!!, numbered[1]!!, 0)
            return Outcome(progress, true, listOf("二字段旧形升 v1：firstChar 缺省补 0"))
        }

        return Outcome(PageProgress.Empty, false, listOf("非法串回落默认进度"))
    }
}
