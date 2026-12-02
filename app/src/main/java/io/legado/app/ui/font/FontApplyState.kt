package io.legado.app.ui.font

/**
 * 字体加载与应用状态机 · 状态 / 事件 / 失败原因契约（纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明 sealed 状态、事件、失败原因与回退来源档位；
 * 状态迁移规则收口在 [FontApplyMachine] 的纯函数 reduce 内，本层不持有可变状态、不接平台类型。
 *
 * 回退链口径（补条款 2.1 / 切片-14）：内置资产 → 已导入文件 → 系统字体 → 兜底默认；
 * 任何一步缺资产、超预算、加载失败都落成显式 sealed 分支并携带结构化原因，禁止 null 兜底。
 */

/** 回退链上的来源档位。链序单一口径由 [FontApplyMachine.FALLBACK_CHAIN] 给出，本枚举不另立顺序。 */
enum class FontSourceKind {
    /** 打包进 assets/ 的内置子集字体。 */
    BUILTIN_ASSET,

    /** 用户导入并落盘的字体文件。 */
    IMPORTED_FILE,

    /** 平台系统字体族（按角色 [FontRole.fallback] 回落）。 */
    SYSTEM_FONT,

    /** 回退链末档：系统字体也不可用时的平台默认兜底。 */
    FALLBACK_DEFAULT,
}

/**
 * 状态机失败 / 降级原因。每个分支都携带可定位的结构化信息，
 * 禁止用裸字符串或 null 兜底；上层按 sealed 穷尽处理。
 */
sealed interface FontApplyFailure {

    /** 请求未携带可解析的字体角色（非法 / 空角色）。 */
    data class InvalidRole(val detail: String) : FontApplyFailure

    /** 请求来源路径为空或全空白。 */
    data class EmptyPath(val source: FontSourceKind) : FontApplyFailure

    /** 当前档位候选目录内没有命中任何文件名。 */
    data class MissingAsset(val source: FontSourceKind, val detail: String) : FontApplyFailure

    /** 资产存在但超出该角色体积红线，被拒绝加载。 */
    data class Oversize(
        val source: FontSourceKind,
        val assetName: String,
        val bytes: Long,
        val budgetBytes: Long,
    ) : FontApplyFailure

    /** 资产可读但字体构造失败（损坏 / 非字体格式 / 构造异常）。 */
    data class LoadFailure(
        val source: FontSourceKind,
        val assetName: String,
        val cause: Throwable,
    ) : FontApplyFailure

    /** 回退链已走到末档仍未成功，请求被整体拒绝。 */
    data class ChainExhausted(val source: FontSourceKind, val detail: String) : FontApplyFailure
}

/**
 * 状态机状态。六态覆盖：空闲 / 解析中 / 已应用 / 回退中 / 已降级 / 失败。
 * 所有可失败分支都携带 [FontApplyFailure] 原因，不出现静默空白态。
 */
sealed interface FontApplyState {

    /** 对应字体角色；[Idle] 与角色缺失的 [Failed] 不携带角色。 */
    val role: FontRole?

    /** 空闲：尚未收到任何应用请求。 */
    object Idle : FontApplyState {
        override val role: FontRole? = null
    }

    /** 解析中：已接受请求，正在加载当前档位字体。 */
    data class Parsing(
        override val role: FontRole,
        val source: FontSourceKind,
        val path: String,
    ) : FontApplyState

    /** 已应用：当前档位字体命中并成功注入（自定义子集，非回退档）。 */
    data class Applied(
        override val role: FontRole,
        val source: FontSourceKind,
        val assetName: String,
        val handle: Any,
        val bytes: Long,
    ) : FontApplyState

    /** 回退中：当前档位失败，按回退链迁移到 [nextSource] 重试。 */
    data class FallingBack(
        override val role: FontRole,
        val fromSource: FontSourceKind,
        val nextSource: FontSourceKind,
        val failure: FontApplyFailure,
    ) : FontApplyState

    /** 已降级：回退到系统字体族（或末档默认）后接受降级呈现，沿链不再继续回退。 */
    data class Degraded(
        override val role: FontRole,
        val appliedSource: FontSourceKind,
        val fallback: FontFallbackKind,
        val failure: FontApplyFailure,
    ) : FontApplyState

    /** 失败：请求被拒绝或回退链耗尽；携带结构化原因，不抛异常、不留 null 兜底。 */
    data class Failed(
        override val role: FontRole?,
        val failure: FontApplyFailure,
    ) : FontApplyState
}

/**
 * 状态机事件。加载结果由既有 [FontLoadResult] 翻译为本层事件后喂给
 * [FontApplyMachine.reduce]；本层不直接调注册表 / 加载器，保持纯函数可测。
 */
sealed interface FontApplyEvent {

    /** 关联角色；[ApplyRequested] 允许为空，以承载非法角色边界分支。 */
    val role: FontRole?

    /** 请求应用指定角色字体；[path] 为档位内候选路径（资产名 / 文件路径）。 */
    data class ApplyRequested(
        override val role: FontRole?,
        val source: FontSourceKind,
        val path: String,
    ) : FontApplyEvent

    /** 当前档位加载成功。 */
    data class LoadSucceeded(
        override val role: FontRole,
        val source: FontSourceKind,
        val assetName: String,
        val handle: Any,
        val bytes: Long,
    ) : FontApplyEvent

    /** 当前档位缺资产。 */
    data class AssetMissing(
        override val role: FontRole,
        val source: FontSourceKind,
        val detail: String,
    ) : FontApplyEvent

    /** 当前档位数超体积红线被拒。 */
    data class OversizeRejected(
        override val role: FontRole,
        val source: FontSourceKind,
        val assetName: String,
        val bytes: Long,
        val budgetBytes: Long,
    ) : FontApplyEvent

    /** 当前档位构造字体失败。 */
    data class LoadFailed(
        override val role: FontRole,
        val source: FontSourceKind,
        val assetName: String,
        val cause: Throwable,
    ) : FontApplyEvent
}
