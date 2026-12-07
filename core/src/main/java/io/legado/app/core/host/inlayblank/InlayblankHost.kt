package io.legado.app.core.host.inlayblank

/**
 * 空态核查状态机迁移器（纯 JVM，纯整数算法；查询进结论出）。
 *
 * 迁移要点：
 * - 宽/封厚/胶量为负或胶量越界直接判 Failed，不进空态判断；
 * - 优先级：嵌片宽为零 → 封厚非法（非正）→ 胶量为零；
 * - 命中空态判 Empty，回执带文案键与操作建议；
 * - 胶量 1–49 判 Degraded（偏少提醒）；胶量 ≥ 50 判 Ready。
 *
 * 边界兜底：非法输入不崩；重复核查覆盖上一轮结论，累计统计只增不减。
 */
class InlayblankHost {

    var state: BlankReport = BlankReport(BlankKind.None, "", "", InlayblankStage.Empty, "")
        private set

    var stage: InlayblankStage = InlayblankStage.Empty
        private set

    var reason: String = ""
        private set

    var stats: InlayblankStats = InlayblankStats.Empty
        private set

    /** 查询入口：先计入事件总数，再按规则裁决。 */
    fun evaluate(query: BlankQuery): BlankReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val report = resolve(query)
        state = report
        stage = report.stage
        reason = report.reason
        return report
    }

    private fun resolve(query: BlankQuery): BlankReport {
        if (query.inlayW < 0 || query.coverThickness < 0 ||
            query.glueMg < 0 || query.glueMg > MAX_GLUE
        ) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return BlankReport(
                kind = BlankKind.None,
                copyKey = "",
                advice = "",
                stage = InlayblankStage.Failed,
                reason = "宽/封厚/胶量非法",
            )
        }
        if (query.inlayW == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            return BlankReport(
                kind = BlankKind.WidthZero,
                copyKey = KEY_WIDTH_ZERO,
                advice = "请先量取嵌片宽度再落刀",
                stage = InlayblankStage.Empty,
                reason = "嵌片宽为零",
            )
        }
        if (query.coverThickness <= 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                coverIllegalCount = stats.coverIllegalCount + 1,
            )
            return BlankReport(
                kind = BlankKind.CoverIllegal,
                copyKey = KEY_COVER_ILLEGAL,
                advice = "封厚必须大于零，请复核面料厚度",
                stage = InlayblankStage.Empty,
                reason = "封厚非法",
            )
        }
        if (query.glueMg == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                glueZeroCount = stats.glueZeroCount + 1,
            )
            return BlankReport(
                kind = BlankKind.GlueZero,
                copyKey = KEY_GLUE_ZERO,
                advice = "胶量为零，请补注粘接胶量",
                stage = InlayblankStage.Empty,
                reason = "胶量为零",
            )
        }
        if (query.glueMg < LOW_GLUE) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            return BlankReport(
                kind = BlankKind.None,
                copyKey = "",
                advice = "胶量偏少，建议补足到五十以上",
                stage = InlayblankStage.Degraded,
                reason = "胶量偏少",
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return BlankReport(
            kind = BlankKind.None,
            copyKey = "",
            advice = "",
            stage = InlayblankStage.Ready,
            reason = "三项齐备",
        )
    }
}
