package io.legado.app.core.library.validate

import io.legado.app.core.library.model.BookSourceRef

/**
 * 书源校验封闭结论：通过 / 驳回（带逐条理由）。
 *
 * 为什么不用抛异常表达驳回：校验是「批量过清单」场景，一条坏源不应中断整批；
 * 结论落成 sealed 分支，接线层按类型取 [Ok] 或 [Reject.reasons]，理由可直接回源展示。
 */
sealed interface SourceVerdict {

    /** 全部规则通过；无附加信息。 */
    object Ok : SourceVerdict

    /**
     * 驳回结论。
     *
     * @param reasons 违例理由逐条列出，顺序与规则清单一致；空表不会落成本态
     */
    data class Reject(val reasons: List<String>) : SourceVerdict
}

/**
 * 校验书源引用：协议前缀、身份字段非空、权重区间。
 *
 * 规则清单（任一违例即进 [SourceVerdict.Reject]，全部通过才落 [SourceVerdict.Ok]）：
 * - [BookSourceRef.id] 去空白后非空；
 * - [BookSourceRef.name] 去空白后非空；
 * - [BookSourceRef.baseUrl] 以 `http://` 或 `https://` 开头（先去首尾空白再判前缀）；
 * - [BookSourceRef.priority] 落在闭区间 0..99。
 *
 * 为什么逐条收集理由而不是首错即返：管理清单需要一次性向用户展示全部问题，
 * 首错即返会逼用户改一条、再看一条；纯函数，同输入两次结论逐序一致。
 */
fun validate(ref: BookSourceRef): SourceVerdict {
    val reasons = mutableListOf<String>()

    if (ref.id.isBlank()) {
        reasons += "书源 id 不可为空"
    }
    if (ref.name.isBlank()) {
        reasons += "书源名称不可为空"
    }

    val url = ref.baseUrl.trim()
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
        reasons += "书源地址必须以 http:// 或 https:// 开头"
    }

    if (ref.priority !in PRIORITY_MIN..PRIORITY_MAX) {
        reasons += "书源权重须在 $PRIORITY_MIN..$PRIORITY_MAX 区间"
    }

    return if (reasons.isEmpty()) SourceVerdict.Ok else SourceVerdict.Reject(reasons)
}

/** 权重合法下界（含）。 */
private const val PRIORITY_MIN: Int = 0

/** 权重合法上界（含）。 */
private const val PRIORITY_MAX: Int = 99
