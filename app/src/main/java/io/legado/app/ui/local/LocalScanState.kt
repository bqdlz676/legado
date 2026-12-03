package io.legado.app.ui.local

/**
 * 本地书籍扫描「去重 + 空目录剪枝」判定的输入模型、事件留痕与封闭结果态
 * （纯 JVM 规则内核，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 ui/local：本件只承接接线层（既有 `ui/book/import/local/ImportBookViewModel`
 * 的文件系统遍历）摘出来的扁平条目表，做身份归一、同名保留、隐藏剔除、深度闸与空目录
 * 剪枝的封闭规则判定；本件不遍历目录、不读 MediaStore、不读时钟、不起线程，不持有任何
 * 视图类型，也不 import `android.*` / `androidx.*`。文件系统枚举与隐藏位识别归接线层，
 * 本件只对入参条目出「保留 / 剔除 / 整次拒绝」的确定结论。
 *
 * 〔口径冻结〕
 * - 身份键：条目路径裁首尾空白后按默认大小写折叠（`lowercase()`）；折叠后相等即同一身份，
 *   保留首现条目，后者剔除并留痕。同名但父目录不同的两条不算重复，两条都保留。
 * - 隐藏条目：条目名以 `.` 起首（配置开启时）整条剔除；纯空白名条目整条剔除。
 * - 深度闸：条目深度超过配置上限整条剔除；配置上限本身为负属非法配置，整次拒绝。
 * - 符号链接环：纯函数无法回遍历文件系统，环嫌疑按「同一折叠路径的符号链接条目重复出现」
 *   判定，命中即整次拒绝，不静默展开、不猜落点。
 * - 空目录：目录条目下无任何保留书籍文件（按路径前缀 + 分隔符判定，避免 `/books/foo`
 *   串扰 `/books/foobar`）时不进最终计划，列入剪枝清单。
 * - 任何残缺 / 非法输入一律落封闭 [LocalScanResult.Rejected] 分支；禁 `null` 兜底、
 *   禁抛运行时异常、禁静默降级、禁空白态。
 */

/**
 * 扫描配置（不可变纯数据；阈值集中在此件，分支内不散落魔法数）。
 *
 * @param skipHidden 是否跳过以 `.` 起首的隐藏文件 / 目录。
 * @param maxDepth 允许保留的最大目录深度（0 起计）；小于 0 属非法配置。
 */
data class ScanConfig(
    val skipHidden: Boolean,
    val maxDepth: Int,
)

/**
 * 接线层摘出的单条已扫条目（不可变纯数据；路径 / 名称均为已归一展示前的原始串）。
 *
 * @param path 条目路径串；身份判定以折叠后的本字段为准。
 * @param name 条目名（文件名或目录名）；隐藏判定与同名保留按本字段。
 * @param isDir 是否目录；书籍文件为 `false`，目录为 `true`。
 * @param depth 目录深度，0 起计；与 [ScanConfig.maxDepth] 同口径比较。
 * @param isSymlink 是否符号链接；环嫌疑判定按本标记位 + 折叠路径重复。
 */
data class ScannedEntry(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val depth: Int,
    val isSymlink: Boolean,
)

/**
 * 去重 / 剪枝后进入计划的单条条目（不可变纯数据；接线层据此回显或导入）。
 *
 * @param path 条目路径串（首现原始路径，不做折叠改写）。
 * @param name 条目名。
 * @param isDir 是否目录。
 * @param depth 目录深度。
 */
data class PlannedEntry(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val depth: Int,
)

/**
 * 拒绝原因码：每条整次拒绝必须带本码与中文说明，禁止只给一句自由文本。
 */
enum class ScanRejectReason {

    /** 条目路径裁空白后为空串或纯空白；无合法身份键可建。 */
    BLANK_PATH,

    /** 扫描配置非法（如深度上限为负）；规则前提不成立。 */
    INVALID_CONFIG,

    /** 符号链接折叠路径重复出现，判为环嫌疑；不静默展开。 */
    SYMLINK_CYCLE,
}

/**
 * 判定事件：每条剔除 / 保留 / 歧义 / 拒绝都发一条事件留痕，供接线层回查与 B 段对账；
 * 事件只记录发生了什么，不携带可被静默吞掉的结论。
 */
sealed interface LocalScanEvent {

    /** 条目 [path] 经各闸后保留进候选表；[isDir] 标识目录或文件。 */
    data class EntryKept(
        val path: String,
        val name: String,
        val isDir: Boolean,
    ) : LocalScanEvent

    /** 折叠身份键与首现条目 [keptPath] 相同，重复条目 [droppedPath] 被剔除。 */
    data class CaseFoldedDuplicate(
        val keptPath: String,
        val droppedPath: String,
    ) : LocalScanEvent

    /** 同名 [name] 分属不同父目录：[firstPath] 先现、[secondPath] 后现，两条均保留。 */
    data class SameNameDiffDir(
        val name: String,
        val firstPath: String,
        val secondPath: String,
    ) : LocalScanEvent

    /** 隐藏条目 [path]（名 [name] 以 `.` 起首）按配置剔除。 */
    data class HiddenEntrySkipped(
        val path: String,
        val name: String,
    ) : LocalScanEvent

    /** 条目名裁空白后为空，无可展示名，条目 [path] 剔除。 */
    data class NameBlankSkipped(
        val path: String,
    ) : LocalScanEvent

    /** 条目 [path] 深度 [depth] 超过上限 [maxDepth]，整条剔除。 */
    data class DepthExceeded(
        val path: String,
        val depth: Int,
        val maxDepth: Int,
    ) : LocalScanEvent

    /** 目录 [dirPath] 下无任何保留书籍文件，列入空目录剪枝清单。 */
    data class EmptyDirPruned(
        val dirPath: String,
    ) : LocalScanEvent

    /** 整次计划被拒绝：[reason] 为原因码，[rawPath] 留触发拒绝的原始路径（配置拒绝时为空串）。 */
    data class PlanRejected(
        val reason: ScanRejectReason,
        val rawPath: String,
    ) : LocalScanEvent
}

/**
 * 计划封闭三态：空 / 已计划 / 拒绝；互斥，禁 `null` 兜底。
 * 各态都带 [events] 事件留痕；空是合法的空白内容形态，拒绝是非法输入，二者不混。
 */
sealed interface LocalScanResult {

    /** 本次判定发出的全部事件（保序），供接线层回查每条边界判定。 */
    val events: List<LocalScanEvent>

    /**
     * 空：归一后无任何可保留条目（合法空白形态，不按拒绝处理）；与 [Rejected] 区分。
     */
    data class Empty(
        override val events: List<LocalScanEvent>,
    ) : LocalScanResult

    /**
     * 已计划：[entries] 为去重、剪枝后的保留条目（保首现序）；[prunedDirs] 为被剪枝的
     * 空目录路径清单（保序）。
     */
    data class Planned(
        val entries: List<PlannedEntry>,
        val prunedDirs: List<String>,
        override val events: List<LocalScanEvent>,
    ) : LocalScanResult

    /**
     * 拒绝：[reason] 为原因码，[message] 为可回源的中文说明；[rawPath] 留触发拒绝的
     * 原始路径（配置非法时为空串）。
     */
    data class Rejected(
        val reason: ScanRejectReason,
        val message: String,
        val rawPath: String,
        override val events: List<LocalScanEvent>,
    ) : LocalScanResult
}
