package io.legado.app.core.sourcedeepen.version

/**
 * 版本解析 / 比较留痕一条。
 *
 * @param side 出错侧标记（"a" / "b"），定位是哪条标签触发兜底
 * @param state 该侧解析状态，见 [ParseState]
 * @param raw 触发留痕的原始版本串
 * @param note 人类可读说明（中文，可回源展示）
 */
data class VersionTrace(
    val side: String,
    val state: ParseState,
    val raw: String,
    val note: String,
)

/**
 * 单对版本比较回执：双侧解析结果、判定结论与兜底留痕并列。
 */
data class VersionReport(
    val a: VersionTag,
    val b: VersionTag,
    val parsedA: SemVersion,
    val parsedB: SemVersion,
    val verdict: CompareVerdict,
    val traces: List<VersionTrace>,
)

/**
 * 比较封闭结果：成功 / 参数非法，二态互斥禁 `null`。
 *
 * 为什么不单列空表态：版本比较恒为一对标签，空表场景在上层入参处拦；
 * 本层只回成功回执或结构性非法回执。
 */
sealed interface VersionPlan {

    /** 成功：双侧已解析并出判定结论。 */
    data class Success(val report: VersionReport) : VersionPlan

    /**
     * 参数非法：存在空白 ruleId，无法确定性回查。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     * @param badIds 坏 id 清单，去重升序留痕
     */
    data class InvalidParameter(
        val reason: String,
        val badIds: List<String>,
    ) : VersionPlan
}
