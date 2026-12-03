package io.legado.app.core.text.layout.layer

/** 共存裁决结果：保留哪一条，或两者共存。 */
enum class PolicyDecision {

    /** 保留先入栈的 a，b 让位。 */
    KEEP_A,

    /** 保留后入栈的 b，a 让位。 */
    KEEP_B,

    /** 两者共存，不互斥。 */
    KEEP_BOTH,

    /** 同级内容择新：按 stamp 比新旧，旧者让位。 */
    KEEP_NEWER,
}

/**
 * 共存规则表：回答「两条小字层能不能同时出现」。
 *
 * 〔为什么做成可注入〕默认规则只覆盖已知互斥对；书目 / 注家可能有自定义取舍，
 * 上层注入实现即可覆盖默认，解析器不把规则写死在错开算法里。
 */
fun interface LayerPolicy {

    /**
     * 裁决一对层。[a] 先入栈，[b] 后入栈；返回去留。
     * 纯判定，不改层本身；让位动作由解析器执行。
     */
    fun decide(a: OverlayLayer, b: OverlayLayer): PolicyDecision
}

/**
 * 默认共存规则：
 * - 校记与批语同级，不同时显示，择新（stamp 大者留）。
 * - 圈点与着重号互斥，取着重号，圈点让位。
 * - 其余组合默认共存。
 */
object DefaultLayerPolicy : LayerPolicy {

    override fun decide(a: OverlayLayer, b: OverlayLayer): PolicyDecision {
        val pair = setOf(a.kind, b.kind)
        if (pair == setOf(LayerKind.COLLATION_NOTE, LayerKind.COMMENT)) {
            return PolicyDecision.KEEP_NEWER
        }
        if (pair == setOf(LayerKind.EMPHASIS, LayerKind.CIRCLE_MARK)) {
            return if (a.kind == LayerKind.EMPHASIS) PolicyDecision.KEEP_A else PolicyDecision.KEEP_B
        }
        return PolicyDecision.KEEP_BOTH
    }
}
