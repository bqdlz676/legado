package io.legado.app.ui.local

/**
 * 本地书籍扫描去重与空目录剪枝纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 ui/local：给定接线层摘出的扁平条目表与扫描配置，身份归一、大小写不敏感去重、
 * 同名不同目录保留、隐藏剔除、深度闸、符号链接环判定、空目录剪枝都是封闭规则判定；本件不
 * 遍历文件系统、不读时钟、不读写存储、不起线程，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。目录枚举、隐藏位识别、符号链接解析归接线层，本件只出「保留 /
 * 剔除 / 整次拒绝」的确定结论。
 *
 * 〔判定顺序，固定不变〕
 * 1. 配置闸：深度上限为负 → 整次拒绝 [ScanRejectReason.INVALID_CONFIG]。
 * 2. 路径闸：条目路径裁空白后为空 → 整次拒绝 [ScanRejectReason.BLANK_PATH]。
 * 3. 隐藏 / 空名闸：名以 `.` 起首（配置开启）或名为纯空白 → 逐条剔除并留痕。
 * 4. 深度闸：条目深度超过上限 → 逐条剔除并留痕。
 * 5. 环闸：符号链接折叠路径重复出现 → 整次拒绝 [ScanRejectReason.SYMLINK_CYCLE]。
 * 6. 身份去重：折叠路径已在身份键集合 → 剔除后者；未见过 → 入候选。
 * 7. 同名歧义：同名不同父目录两条都保留，发 [LocalScanEvent.SameNameDiffDir] 留痕。
 * 8. 空目录剪枝：候选目录下无任何保留文件 → 列入剪枝清单，不进计划。
 *
 * 〔纯函数约束〕不就地改动入参表；同输入两次调用结论逐字段一致（幂等）；不抛运行时异常，
 * 非法输入一律落封闭 [LocalScanResult] 分支。
 */
object LocalScanPlanner {

    /** 路径分隔符（String 口径，避免单字符 Char 字面量）；前缀判定统一带本分隔符。 */
    private const val SEPARATOR: String = "/"

    /**
     * 批量计划：条目表经配置闸、各剔除闸、身份去重与空目录剪枝后返回封闭态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出条目均为不可变数据，由接线层决定如何回显。
     */
    fun plan(entries: List<ScannedEntry>, config: ScanConfig): LocalScanResult {
        val events = mutableListOf<LocalScanEvent>()

        // 闸一：配置非法（深度上限为负）→ 整次拒绝；规则前提不成立，不逐条判条目。
        if (config.maxDepth < 0) {
            events += LocalScanEvent.PlanRejected(ScanRejectReason.INVALID_CONFIG, "")
            return LocalScanResult.Rejected(
                reason = ScanRejectReason.INVALID_CONFIG,
                message = "扫描配置非法：深度上限不能为负",
                rawPath = "",
                events = events.toList(),
            )
        }

        // 入参清单本身为空 → 合法空态；条目被各闸全部剔除后仍落空计划，不回退空态。
        if (entries.isEmpty()) {
            return LocalScanResult.Empty(events.toList())
        }

        val kept = mutableListOf<ScannedEntry>()
        val identityKeys = mutableSetOf<String>()
        val firstPathByKey = mutableMapOf<String, String>()
        val symlinkSeen = mutableSetOf<String>()

        entries.forEach { entry ->
            val rawPath = entry.path

            // 闸二：路径裁空白后为空 → 整次拒绝，不留半成品候选表。
            if (rawPath.trim().isEmpty()) {
                events += LocalScanEvent.PlanRejected(ScanRejectReason.BLANK_PATH, rawPath)
                return LocalScanResult.Rejected(
                    reason = ScanRejectReason.BLANK_PATH,
                    message = "条目路径为空白，无合法身份键可建",
                    rawPath = rawPath,
                    events = events.toList(),
                )
            }

            val folded = normalizePath(rawPath)

            // 闸三：隐藏条目 / 空名条目逐条剔除，不进候选。
            if (config.skipHidden && entry.name.trimStart().startsWith(".")) {
                events += LocalScanEvent.HiddenEntrySkipped(rawPath, entry.name)
                return@forEach
            }
            if (entry.name.trim().isEmpty()) {
                events += LocalScanEvent.NameBlankSkipped(rawPath)
                return@forEach
            }

            // 闸四：深度超上限逐条剔除。
            if (entry.depth > config.maxDepth) {
                events += LocalScanEvent.DepthExceeded(rawPath, entry.depth, config.maxDepth)
                return@forEach
            }

            // 闸五：符号链接环嫌疑：同一折叠路径的链接重复出现 → 整次拒绝。
            if (entry.isSymlink) {
                if (folded in symlinkSeen) {
                    events += LocalScanEvent.PlanRejected(ScanRejectReason.SYMLINK_CYCLE, rawPath)
                    return LocalScanResult.Rejected(
                        reason = ScanRejectReason.SYMLINK_CYCLE,
                        message = "符号链接路径重复出现，判为环嫌疑，停止展开",
                        rawPath = rawPath,
                        events = events.toList(),
                    )
                }
                symlinkSeen += folded
            }

            // 闸六：折叠身份键已见 → 重复条目剔除，保留首现路径。
            if (folded in identityKeys) {
                events += LocalScanEvent.CaseFoldedDuplicate(
                    keptPath = firstPathByKey.getValue(folded),
                    droppedPath = rawPath,
                )
                return@forEach
            }

            // 闸七：同名不同父目录 → 两条都保留，逐条对先现候选发歧义留痕。
            val foldedName = normalizeName(entry.name)
            kept.forEach { earlier ->
                if (normalizeName(earlier.name) == foldedName &&
                    parentOf(earlier.path) != parentOf(entry.path)
                ) {
                    events += LocalScanEvent.SameNameDiffDir(
                        name = entry.name,
                        firstPath = earlier.path,
                        secondPath = rawPath,
                    )
                }
            }

            identityKeys += folded
            firstPathByKey[folded] = rawPath
            kept += entry
            events += LocalScanEvent.EntryKept(rawPath, entry.name, entry.isDir)
        }

        // 候选为空（条目全被剔除闸剪除）→ 空计划而非空态；剔除事件仍随计划回传。
        if (kept.isEmpty()) {
            return LocalScanResult.Planned(
                entries = emptyList(),
                prunedDirs = emptyList(),
                events = events.toList(),
            )
        }

        // 闸八：空目录剪枝；目录下无任何保留书籍文件即剪枝，前缀判定带分隔符防串扰。
        val files = kept.filter { !it.isDir }
        val dirs = kept.filter { it.isDir }
        val prunedDirs = mutableListOf<String>()
        val plannedDirKeys = mutableSetOf<String>()
        dirs.forEach { dir ->
            if (hasDescendantFile(dir.path, files)) {
                plannedDirKeys += dir.path
            } else {
                prunedDirs += dir.path
                events += LocalScanEvent.EmptyDirPruned(dir.path)
            }
        }

        val plannedEntries = kept
            .filter { !it.isDir || plannedDirKeys.contains(it.path) }
            .map { it.toPlanned() }

        return LocalScanResult.Planned(
            entries = plannedEntries,
            prunedDirs = prunedDirs.toList(),
            events = events.toList(),
        )
    }

    /** 目录下是否存在保留书籍文件；前缀带分隔符，避免 `/books/foo` 命中 `/books/foobar`。 */
    private fun hasDescendantFile(dirPath: String, files: List<ScannedEntry>): Boolean {
        val prefix = dirPath + SEPARATOR
        return files.any { file -> file.path == dirPath || file.path.startsWith(prefix) }
    }

    /** 取父目录路径；无分隔符时父级为空串（根级条目）。 */
    private fun parentOf(path: String): String {
        val index = path.lastIndexOf(SEPARATOR)
        return if (index < 0) "" else path.substring(0, index)
    }

    /** 身份键归一：裁首尾空白 + 默认大小写折叠；确定性口径，不走区域性特殊折叠规则。 */
    private fun normalizePath(raw: String): String = raw.trim().lowercase()

    /** 条目名归一：裁首尾空白 + 默认大小写折叠，供同名歧义比较。 */
    private fun normalizeName(raw: String): String = raw.trim().lowercase()

    /** 候选条目转计划条目（不可变拷贝，不改入参）。 */
    private fun ScannedEntry.toPlanned(): PlannedEntry = PlannedEntry(
        path = path,
        name = name,
        isDir = isDir,
        depth = depth,
    )
}
