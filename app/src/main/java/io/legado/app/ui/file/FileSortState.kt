package io.legado.app.ui.file

/**
 * 落文 · 文件列表多键排序状态机（纯 Kotlin，零 android / androidx 依赖）。
 *
 * 为什么独立成件：排序口径（键 / 方向 / 条目模型 / 封闭结论）与执行规划拆开，
 * 状态类型先钉死，规划器只消费本件；后续接 Compose 层或换比较算法都不动类型面。
 *
 * 语义边界（六类，全部在类型层显式表达，禁 `null`、禁静默降级、禁空白态）：
 * 1. 条目数为零 → [FileSortResult.EmptyList]，拒入不造占位条目；
 * 2. 条目数超上限 → [FileSortResult.OverCapacity]，整批拒绝、不截断后排；
 * 3. 键为未知枚举 → [FileSortResult.InvalidKey]，原值保留备查，不静默改默认键；
 * 4. 同名同大小同时间并列 → 确定序：按原输入下标升序，不依赖排序算法稳定性；
 * 5. 大小为负（异常数据）→ [FileSortResult.InvalidSize]，整批拒绝；
 * 6. 时间为未来值（晚于请求参考时刻）→ [FileSortResult.InvalidFutureTime]，整批拒绝。
 */

/**
 * 文件排序键：名称 / 大小 / 修改时间。
 *
 * 三键覆盖既有浏览层「目录扫描出序列表」所能区分的全部条目属性；视觉侧不得自排顺序。
 */
enum class FileSortKey {

    /** 文件名：UTF-16 代码单元字典序；空白名恒排末位。 */
    NAME,

    /** 条目大小（字节）：数值比较，方向由请求决定。 */
    SIZE,

    /** 修改时间（毫秒时间戳）：数值比较，方向由请求决定。 */
    MODIFIED_TIME,
    ;

    companion object {
        /** 解析枚举名；大小写敏感；未知名返回 `null`，由规划器转 [FileSortResult.InvalidKey]。 */
        fun fromName(name: String?): FileSortKey? = values().firstOrNull { it.name == name }
    }
}

/** 排序方向：升序 / 降序；与键解耦，方向枚举复用同一套比较支路。 */
enum class FileSortDirection {

    /** 升序：比较值小者在前。 */
    ASC,

    /** 降序：比较值大者在前。 */
    DESC,
}

/**
 * 文件条目纯数据快照（不持有 `java.io.File`，纯 JVM 可复用、可单测）。
 *
 * @param name 文件名；空白视为缺失，排序时恒排末位
 * @param size 条目大小（字节）；负数属异常数据，规划器拒入
 * @param modifiedAt 修改时间戳（毫秒）；晚于请求参考时刻属未来值，规划器拒入
 * @param isDirectory 是否目录；目录恒居文件之前，与排序键 / 方向无关
 */
data class FileSortEntry(
    val name: String,
    val size: Long,
    val modifiedAt: Long,
    val isDirectory: Boolean,
)

/**
 * 排序请求（主键 + 方向 + 可选次键 + 次键方向 + 参考时刻）。
 *
 * 为什么把请求封成值对象：规划入口要同时校验主键、次键、主次键重复；散参调用容易漏传
 * 次键方向，封对象后校验口径集中在规划器一处。
 *
 * @param primaryKey 主键枚举名（[FileSortKey.fromName] 可解析）
 * @param primaryDirection 主键方向
 * @param secondaryKey 次键枚举名；`null` 表示不设次键，并列交稳定次序兜底
 * @param secondaryDirection 次键方向
 * @param referenceTime 参考时刻（毫秒）；用于判定未来时间，由调用方注入，规划器自身不读时钟
 */
data class FileSortRequest(
    val primaryKey: String,
    val primaryDirection: FileSortDirection = FileSortDirection.ASC,
    val secondaryKey: String? = null,
    val secondaryDirection: FileSortDirection = FileSortDirection.ASC,
    val referenceTime: Long,
)

/**
 * 文件列表排序的封闭结论：成功出序与各类边界态互斥；可空判断在类型层显式表达，
 * 调用方必须穷尽分支，不允许取默认值兜底。
 */
sealed interface FileSortResult {

    /**
     * 排序成功：按「目录优先 → 主键 → 次键 → 原输入下标」排出的新列表。
     *
     * @param entries 排好序的条目；为新列表，入参列表本身不被就地改写
     */
    data class Sorted(val entries: List<FileSortEntry>) : FileSortResult

    /** 条目数为零：无条目可排；不出空组壳、不造占位条目。 */
    data object EmptyList : FileSortResult

    /**
     * 条目数超上限：整批拒绝、不截断后排。
     *
     * @param entryCount 实际条目数
     * @param limit 条目上限（见 [FileSortPlanner.MAX_ENTRIES]）
     */
    data class OverCapacity(val entryCount: Int, val limit: Int) : FileSortResult

    /**
     * 键非法：主键或次键名解析不到三键枚举内；属配置脏数据，待键名修正后可重试。
     *
     * @param keyName 解析失败的原始键名（原值保留备查）
     * @param reason 非法原因（中文短句，可直接展示给上层核对）
     */
    data class InvalidKey(val keyName: String, val reason: String) : FileSortResult

    /**
     * 大小非法：出现负大小条目（异常数据）；整批拒绝，不按零大小兜底。
     *
     * @param entryName 负大小条目的文件名
     * @param size 实际负大小值
     */
    data class InvalidSize(val entryName: String, val size: Long) : FileSortResult

    /**
     * 时间非法：修改时间晚于请求参考时刻（未来值）；整批拒绝，不按参考时刻裁剪。
     *
     * @param entryName 未来值条目的文件名
     * @param modifiedAt 实际修改时间戳
     * @param referenceTime 请求参考时刻
     */
    data class InvalidFutureTime(
        val entryName: String,
        val modifiedAt: Long,
        val referenceTime: Long,
    ) : FileSortResult

    /**
     * 键重复：主键与次键为同一键；同键再比一次不提供区分度，属配置错误，拒入不排。
     *
     * @param primary 主键
     * @param secondary 与主键相同的次键
     */
    data class DuplicateKey(
        val primary: FileSortKey,
        val secondary: FileSortKey,
    ) : FileSortResult
}
