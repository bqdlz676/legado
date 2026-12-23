package io.legado.app.ui.map.garden.module

/**
 * 连接件协议纯函数：两件能否拼接、候选件在已放置集合上是否合法。
 *
 * 连通规则：两相邻件只在「双方都有同类型连接口」且口互为对边时才算连通；
 * 入口口（ENTRANCE_PORT）只开向园外，不与任何室内件连通。
 * 合法规则：占用格不得越界、不得与已放置件重叠；入口件必须且只能落在边界 / 入口侧。
 */
object ModuleConnector {

    /** 一条已连通的共享格边。 */
    data class SharedLink(
        val edgeKey: String,
        val portType: PortType,
    )

    /** 两件拼接结果：links 为连通边，reasons 为未连通原因（仅记录，不抛异常）。 */
    data class JoinResult(
        val links: List<SharedLink>,
        val reasons: List<String>,
    ) {
        val connected: Boolean get() = links.isNotEmpty()
    }

    /** 候选件校验结果：legal 为 false 时 errors 非空；warnings 记录可放置但对位不理想的情况。 */
    data class ValidationResult(
        val legal: Boolean,
        val errors: List<String>,
        val warnings: List<String>,
    )

    /**
     * 判定两件能否拼接。
     * 遍历 a 的每个世界口，找到 b 中落在邻格、互为对边、类型相同的口即记一条连通边。
     * 入口口不参与室内连通匹配。
     */
    fun canJoin(a: PlacedModule, b: PlacedModule): JoinResult {
        val links = mutableListOf<SharedLink>()
        val reasons = mutableListOf<String>()
        val bPorts = b.ports
        for (pa in a.ports) {
            if (pa.type == PortType.ENTRANCE_PORT) {
                reasons.add("入口口不与室内件连通: ${pa.cell} ${pa.edge}")
                continue
            }
            val neighborCell = ModuleLayout.neighbor(pa.cell, pa.edge)
            val matched = bPorts.firstOrNull { pb ->
                pb.cell == neighborCell &&
                    pb.edge == ModuleLayout.opposite(pa.edge) &&
                    pb.type == pa.type
            }
            if (matched != null) {
                links.add(SharedLink(sharedEdgeKey(pa.cell, neighborCell), pa.type))
            } else {
                reasons.add(
                    "口类型或对边不匹配: ${pa.cell} ${pa.edge} ${pa.type}",
                )
            }
        }
        return JoinResult(links, reasons)
    }

    /**
     * 校验一个候选件在已放置集合上是否合法。
     *
     * @param placed 已放置件；候选件不在其中
     * @param bounds 网格边界；null 表示不设边界，但入口件必须有边界
     */
    fun validateCandidate(
        spec: ModuleSpec,
        anchor: GridCell,
        orientation: Orientation,
        placed: List<PlacedModule>,
        bounds: GridBounds?,
    ): ValidationResult {
        val candidate = PlacedModule(spec, anchor, orientation)
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. 越界检查：所有占用格必须落在闭区间边界内。
        if (bounds != null) {
            val outside = candidate.occupied.filterNot { bounds.contains(it) }
            if (outside.isNotEmpty()) {
                errors.add("占用格越界: $outside")
            }
        }

        // 2. 重叠检查：与任一已放置件的占用格不得相交。
        for (existing in placed) {
            val overlap = candidate.occupied intersect existing.occupied
            if (overlap.isNotEmpty()) {
                errors.add("与已放置件 ${existing.spec.id} 重叠: $overlap")
            }
        }

        // 3. 入口规则：入口件 / 入口口必须有边界，且口开向边界之外，不得朝向已放置件或园内地格。
        val entrancePorts = candidate.ports.filter { it.type == PortType.ENTRANCE_PORT }
        if (entrancePorts.isNotEmpty()) {
            if (bounds == null) {
                errors.add("入口件必须置于有边界的网格内")
            } else {
                for (port in entrancePorts) {
                    val outsideCell = ModuleLayout.neighbor(port.cell, port.edge)
                    if (bounds.contains(outsideCell)) {
                        errors.add("入口口朝向园内: ${port.cell} ${port.edge} -> $outsideCell")
                    }
                    val hit = placed.any { outsideCell in it.occupied }
                    if (hit) {
                        errors.add("入口口朝向已放置件: ${port.cell} ${port.edge} -> $outsideCell")
                    }
                }
            }
        }

        // 4. 对位提示：与已放置件相邻但口类型不匹配时记警告，不阻断放置。
        for (existing in placed) {
            val adjacency = adjacentButMismatched(candidate, existing)
            warnings.addAll(adjacency)
        }

        return ValidationResult(errors.isEmpty(), errors, warnings)
    }

    /** 相邻但未连通的边，输出警告文案。 */
    private fun adjacentButMismatched(a: PlacedModule, b: PlacedModule): List<String> {
        val warnings = mutableListOf<String>()
        for (pa in a.ports) {
            if (pa.type == PortType.ENTRANCE_PORT) continue
            val neighborCell = ModuleLayout.neighbor(pa.cell, pa.edge)
            val touchesB = neighborCell in b.occupied
            if (!touchesB) continue
            val matched = b.ports.any { pb ->
                pb.cell == neighborCell &&
                    pb.edge == ModuleLayout.opposite(pa.edge) &&
                    pb.type == pa.type
            }
            if (!matched) {
                warnings.add(
                    "相邻但口不匹配: ${a.spec.id} ${pa.cell} ${pa.edge} ${pa.type} " +
                        "对 ${b.spec.id}",
                )
            }
        }
        return warnings
    }

    /** 共享格边的规范化键：两端格无序，便于两侧对称比较。 */
    private fun sharedEdgeKey(a: GridCell, b: GridCell): String {
        val first = if (a.x < b.x || (a.x == b.x && a.y < b.y)) a else b
        val second = if (first === a) b else a
        return "${first.x},${first.y}|${second.x},${second.y}"
    }
}
