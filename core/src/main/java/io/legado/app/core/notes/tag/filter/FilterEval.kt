package io.legado.app.core.notes.tag.filter

import io.legado.app.core.notes.tag.model.NoteTag
import io.legado.app.core.notes.tag.model.TagSet

/** 求值三态：真 / 假 / 缺标记。缺标记表示笔记上没有该标签可供判定，不当假处理。 */
enum class TriState {
    TRUE,
    FALSE,
    UNKNOWN,
}

/**
 * 单条笔记的求值结果。
 *
 * @property state 三态结论；[TriState.UNKNOWN] 时 [missing] 单列缺的标签。
 * @property missing 判定时笔记上未收录的标签名（原文写法），去重保留首见次序；
 * 缺标记不并入假集合，由折叠层单独归集。
 */
data class EvalResult(
    val state: TriState,
    val missing: List<String>,
) {

    /** 是否命中：仅真态计入命中；假与缺都不算。 */
    val isHit: Boolean get() = state == TriState.TRUE

    /** 是否缺标记：标签在笔记上查不到，交折叠层单列。 */
    val isMissing: Boolean get() = state == TriState.UNKNOWN
}

/**
 * 对一条笔记求值：表达式树只读，标签集合只查不改。
 *
 * 〔三态口径〕与：任一子假即假，全真才真，余者缺；或：任一子真即真，全假才假，
 * 余者缺；非：真翻假、假翻真，缺保持缺。缺标记标签始终进 [EvalResult.missing]。
 */
object FilterEval {

    fun eval(expr: FilterExpr, tags: TagSet): EvalResult = when (expr) {
        is FilterExpr.TagMatch -> evalTag(expr, tags)
        is FilterExpr.And -> evalAnd(expr, tags)
        is FilterExpr.Or -> evalOr(expr, tags)
        is FilterExpr.Not -> evalNot(expr, tags)
        FilterExpr.PassAll -> EvalResult(TriState.TRUE, emptyList())
    }

    private fun evalTag(expr: FilterExpr.TagMatch, tags: TagSet): EvalResult {
        val key = NoteTag.normalize(expr.tag)
        return if (key.isEmpty() || tags.containsKey(key)) {
            EvalResult(TriState.TRUE, emptyList())
        } else {
            EvalResult(TriState.UNKNOWN, listOf(expr.tag.trim()))
        }
    }

    private fun evalAnd(expr: FilterExpr.And, tags: TagSet): EvalResult {
        if (expr.children.isEmpty()) return EvalResult(TriState.TRUE, emptyList())
        val children = expr.children.map { eval(it, tags) }
        val missing = mergeMissing(children)
        val state = when {
            children.any { it.state == TriState.FALSE } -> TriState.FALSE
            children.all { it.state == TriState.TRUE } -> TriState.TRUE
            else -> TriState.UNKNOWN
        }
        return EvalResult(state, missing)
    }

    private fun evalOr(expr: FilterExpr.Or, tags: TagSet): EvalResult {
        // 空或 = 没有任何约束 = 全通过：本层服务筛选界面，用户一个标签都没选时必须看到全部笔记。
        // 这里故意不取布尔代数的「空或为假」——那会让空筛选把整库筛没，直接撞空态。
        if (expr.children.isEmpty()) return EvalResult(TriState.TRUE, emptyList())
        val children = expr.children.map { eval(it, tags) }
        val missing = mergeMissing(children)
        val state = when {
            children.any { it.state == TriState.TRUE } -> TriState.TRUE
            children.all { it.state == TriState.FALSE } -> TriState.FALSE
            else -> TriState.UNKNOWN
        }
        return EvalResult(state, missing)
    }

    private fun evalNot(expr: FilterExpr.Not, tags: TagSet): EvalResult {
        val inner = eval(expr.child, tags)
        val state = when (inner.state) {
            TriState.TRUE -> TriState.FALSE
            TriState.FALSE -> TriState.TRUE
            TriState.UNKNOWN -> TriState.UNKNOWN
        }
        return EvalResult(state, inner.missing)
    }

    /** 汇总各子结果的缺标记标签，去重并保留首见次序。 */
    private fun mergeMissing(children: List<EvalResult>): List<String> {
        val out = mutableListOf<String>()
        children.forEach { result ->
            result.missing.forEach { item ->
                if (out.none { it.equals(item, ignoreCase = true) }) out.add(item)
            }
        }
        return out
    }
}
