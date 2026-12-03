package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.text.glossary.GlossaryKind
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * 装配前体检：逐源三查——文件在场 / 表头列数达标 / 前三行可解析。
 *
 * 为什么独立成件：表头漂移、缺件、半截坏行若留到 Catalog 装载期才暴露，只能在坏行计数里
 * 留痕，整源词条仍混进索引；体检在装配前把不合格源整源剔出 bundle，其余源照常装配。
 *
 * 〔列位来源〕期望列位取自 [GlossaryWiring.BINDINGS] 常量表；表头改动先同步该表与
 * `GlossaryCatalog.sources`，本件不另立列序。
 */
class GlossaryWiringCheck(
    private val source: AssetSource,
    private val degradationLog: DegradationLog,
) {

    /** 体检不通过的阶段；同一源只记最先命中的一条，避免问题清单重复刷屏。 */
    enum class Stage { FILE_MISSING, HEADER_COLUMNS, ROW_PARSE }

    /** 单源问题：[stage] 阶段，[detail] 可读原因，回查路径用 [relPath]。 */
    data class WiringIssue(
        val sourceId: String,
        val relPath: String,
        val stage: Stage,
        val detail: String,
    )

    /**
     * 体检汇总：[ok] 为真表示全部目标源通过；[excludedPaths] 为须从装配 bundle 剔除的
     * 台账路径；[issues] 逐条留痕；[checkedCount] 为本轮体检的目标源数。
     */
    data class WiringReport(
        val ok: Boolean,
        val issues: List<WiringIssue>,
        val excludedPaths: Set<String>,
        val checkedCount: Int,
    ) {
        /** 有问题源被剔除；bundle 仍可由其余合格源装配。 */
        val hasExclusions: Boolean get() = excludedPaths.isNotEmpty()
    }

    /** 体检探测的表头行数。 */
    private val headerProbe: Int = 1

    /** 体检前 3 条数据行；表头一行不计入这三行。 */
    private val parseProbeRows: Int = 3

    /** 按类别清单取绑定；[kinds] 为空集等同全量。 */
    fun bindings(kinds: Set<GlossaryKind> = emptySet()): List<GlossaryWiring.SourceBinding> {
        val wanted = if (kinds.isEmpty()) GlossaryKind.entries.toSet() else kinds
        return GlossaryWiring.BINDINGS.filter { it.kind in wanted }
    }

    /**
     * 按类别清单体检；方法本身不抛：开流 / 读行异常归为缺件或坏行问题，记进报告，
     * 交装配层降级。
     */
    fun verify(kinds: Set<GlossaryKind> = emptySet()): WiringReport {
        val targets = bindings(kinds)
        val issues = mutableListOf<WiringIssue>()
        val excluded = mutableSetOf<String>()

        for (binding in targets) {
            inspect(binding)?.let { issue ->
                issues.add(issue)
                excluded.add(binding.relPath)
            }
        }

        return WiringReport(
            ok = issues.isEmpty(),
            issues = issues.toList(),
            excludedPaths = excluded.toSet(),
            checkedCount = targets.size,
        )
    }

    /** 单源三查；通过返回 null，未通过返回首条问题。 */
    private fun inspect(target: GlossaryWiring.SourceBinding): WiringIssue? {
        if (!source.exists(target.relPath)) {
            degradationLog.record(target.relPath, "missing")
            return WiringIssue(
                sourceId = target.sourceId,
                relPath = target.relPath,
                stage = Stage.FILE_MISSING,
                detail = "文件不在场，整源不装配",
            )
        }

        val lines = peekLines(target.relPath, headerProbe + parseProbeRows) ?: run {
            degradationLog.record(target.relPath, "missing")
            return WiringIssue(
                sourceId = target.sourceId,
                relPath = target.relPath,
                stage = Stage.FILE_MISSING,
                detail = "文件在场但开流失败，按缺件处理",
            )
        }

        val header = lines.firstOrNull { it.isNotBlank() } ?: return WiringIssue(
            sourceId = target.sourceId,
            relPath = target.relPath,
            stage = Stage.HEADER_COLUMNS,
            detail = "表头为空，无法核对列位",
        )
        val headerColumns = header.split("\t").size
        if (headerColumns < target.minColumns) {
            return WiringIssue(
                sourceId = target.sourceId,
                relPath = target.relPath,
                stage = Stage.HEADER_COLUMNS,
                detail = "表头列数 $headerColumns 少于期望 ${target.minColumns}，列位漂移",
            )
        }

        val dataRows = lines.drop(1)
            .filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
            .take(parseProbeRows)
        dataRows.forEachIndexed { index, row ->
            val columns = row.split("\t")
            val hasTerm = columns.size > target.termColumn
            val hasId = target.idColumn == null || columns.size > target.idColumn
            if (!hasTerm || !hasId) {
                return WiringIssue(
                    sourceId = target.sourceId,
                    relPath = target.relPath,
                    stage = Stage.ROW_PARSE,
                    detail = "第 ${index + 1} 条数据行列数不足（实测 ${columns.size} 列），坏行",
                )
            }
        }
        return null
    }

    /** 只读前若干行做体检，不整表入内存；开流 / 读行异常返 null。 */
    private fun peekLines(path: String, limit: Int): List<String>? {
        val stream = source.open(path) ?: return null
        return runCatching {
            stream.use { s ->
                val reader = BufferedReader(InputStreamReader(s, StandardCharsets.UTF_8))
                val out = ArrayList<String>(limit)
                while (out.size < limit) {
                    val line = reader.readLine() ?: break
                    out.add(line)
                }
                out
            }
        }.getOrNull()
    }
}
