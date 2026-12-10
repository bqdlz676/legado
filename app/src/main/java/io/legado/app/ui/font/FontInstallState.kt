package io.legado.app.ui.font

/**
 * 字体文件安装失败分类状态模型（WB134）：失败输入、原因封闭集、建议动作、sealed 状态与事件。
 *
 * 职责边界：本文件只声明类型与集中阈值；分类规则、聚合去重、重试累计收口在
 * [FontInstallClassifier] 的纯函数内，本层不持有可变状态、不读时钟 / 随机源 / 存储。
 * 纯 Kotlin，平台无关，可在普通 JVM 单测跑通；不 import `android.*`、`androidx.*`
 * 与 `io.legado.app.ui.*`（同包类型可直接引用）。
 */

/**
 * 安装失败原因封闭集：五类可定位原因。
 * 未知 / 无法映射的原因不进本枚举，由 [FontInstallRejectReason.UNKNOWN_REASON] 拒绝分支留痕。
 */
enum class FontInstallReason {
    /** 文件不是合法字体格式（扩展名 / 魔数 / 解析头与 ttf / otf 不符）。 */
    NOT_A_FONT_FORMAT,

    /** 字体缺少必要字形表（如 cmap / glyf / CFF 表缺失，字形无法落盘）。 */
    MISSING_TABLE,

    /** 文件体积超过首屏子集红线（≤200KB，锚 `docs/落文-规格切片/切片-14-字体系统.md:7`）。 */
    OVERSIZE,

    /** 读取 / 写入存储被权限拒绝，属临时类，授权后可重试。 */
    PERMISSION_DENIED,

    /** 目标文件名已被占用且内容不一致，形成同名冲突。 */
    NAME_CONFLICT,
}

/**
 * 可恢复动作建议：分类器按原因封闭集映射，View 层只取建议动作，不自行推断原因。
 */
enum class FontInstallAction {
    /** 临时失败：前置条件解除后重新发起安装。 */
    RETRY,

    /** 文件本身不可用：更换另一个合法字体文件再安装。 */
    REPLACE_FILE,

    /** 同名占用：先清理已存在的同名字体，再安装当前文件。 */
    CLEAR_DUPLICATE_NAME,

    /** 权限不足：前往系统权限设置授予存储读写权限。 */
    OPEN_PERMISSION_SETTINGS,
}

/** 拒绝分支原因：输入本身不构成可分类的安装失败，结构化留痕，禁 null 兜底。 */
enum class FontInstallRejectReason {
    /** 文件路径为空或全空白。 */
    EMPTY_PATH,

    /** 原因未知 / 无法映射到 [FontInstallReason] 封闭集。 */
    UNKNOWN_REASON,

    /** 文件大小非正（0 或负数）。 */
    NON_POSITIVE_SIZE,
}

/**
 * 待分类的安装失败输入事实。
 *
 * @param path 待安装字体文件路径；空白由分类器落 [FontInstallRejectReason.EMPTY_PATH]。
 * @param sizeBytes 文件字节数；非正由分类器落 [FontInstallRejectReason.NON_POSITIVE_SIZE]。
 * @param reason 探测到的失败原因；null 表示未知，落 [FontInstallRejectReason.UNKNOWN_REASON]。
 */
data class FontInstallFailure(
    val path: String,
    val sizeBytes: Long,
    val reason: FontInstallReason?,
)

/**
 * 分类结果状态机四态。所有可失败分支都携带结构化原因与定位信息，不出现静默空白态。
 */
sealed interface FontInstallState {

    /**
     * 已分类：原因确定、给出建议动作；属永久原因，不在本会话内自愈。
     */
    data class Classified(
        /** 已定位的失败原因。 */
        val reason: FontInstallReason,
        /** 映射出的可恢复动作建议。 */
        val action: FontInstallAction,
        /** 失败文件路径。 */
        val path: String,
        /** 失败文件字节数。 */
        val sizeBytes: Long,
    ) : FontInstallState

    /**
     * 可重试：原因属临时类，已记录累计重试次数；未达上限前允许再次安装。
     */
    data class Retriable(
        /** 已定位的临时失败原因。 */
        val reason: FontInstallReason,
        /** 重试前需先完成的前置动作（如先去授权）。 */
        val prerequisiteAction: FontInstallAction,
        /** 前置动作完成后建议执行的重试动作。 */
        val retryAction: FontInstallAction,
        /** 失败文件路径。 */
        val path: String,
        /** 失败文件字节数。 */
        val sizeBytes: Long,
        /** 累计重试次数（从 1 起计，首次上报为 1）。 */
        val retryCount: Int,
    ) : FontInstallState

    /**
     * 不可恢复：可重试原因累计达到上限，或永久原因终局；不再建议重试。
     */
    data class Unrecoverable(
        /** 终局失败原因。 */
        val reason: FontInstallReason,
        /** 终局建议动作（永久处置，不再重试）。 */
        val action: FontInstallAction,
        /** 失败文件路径。 */
        val path: String,
        /** 失败文件字节数。 */
        val sizeBytes: Long,
    ) : FontInstallState

    /**
     * 拒绝：输入非法，原因结构化留痕；不静默降级为默认分类，也不抛异常。
     */
    data class Rejected(
        /** 拒绝分支原因。 */
        val rejectReason: FontInstallRejectReason,
        /** 失败文件路径（可能为空串，原样留痕）。 */
        val path: String,
        /** 失败文件字节数（可能非正，原样留痕）。 */
        val sizeBytes: Long,
        /** 人读补充说明，便于定位非法输入。 */
        val detail: String,
    ) : FontInstallState
}

/**
 * 状态机事件：安装失败上报 / 重试一次 / 重置批次。
 * 事件为纯数据，分类器按事件产出新状态，不回写事件本身。
 */
sealed interface FontInstallEvent {

    /** 上报一条安装失败，携带输入事实。 */
    data class FailureReported(val failure: FontInstallFailure) : FontInstallEvent

    /** 对同一可重试原因发起一次重试，累计次数 +1。 */
    data class RetryAttempted(
        val reason: FontInstallReason,
        val path: String,
    ) : FontInstallEvent

    /** 重置当前累计重试计数（开启新的安装批次）。 */
    object Reset : FontInstallEvent
}

/**
 * 分类器集中阈值：体积上限与重试次数上限只在此处定义，禁在分类分支里散落魔法数。
 */
object FontInstallThresholds {

    /**
     * 字体文件体积上限（字节）：≤200KB。
     * 锚 `docs/落文-规格切片/切片-14-字体系统.md:7`（正文 / CJK 子集两处「≤ 200KB」原文）。
     */
    const val MAX_FILE_SIZE_BYTES: Long = 200L * 1024

    /**
     * 可重试原因累计次数上限（兜底常量，规格未给数值）。
     * 取值 2：临时失败（权限拒绝）授权后允许在本上限内重试；累计次数超过上限转不可恢复，
     * 避免无限重试堆积。
     */
    const val MAX_RETRY_COUNT: Int = 2
}
