package io.legado.app.core.syncmigrate.losscheck

/**
 * 迁移损失问题封闭族：必填缺失、类型不符（纯 JVM 不可变）。
 *
 * 为什么分两型而不是一条问题串带 kind：缺失与不符的处置不同——缺失要补源，不符要换型或
 * 弃用；分型后回执可分别计数、分别出不可迁移清单。
 */
sealed interface LossIssue {

    /** 所属分组；聚合计数按它归组。 */
    val group: String

    /** 问题字段全限定名。 */
    val field: String

    /** 必填字段在快照中缺席（键不存在或值为 null）。 */
    data class MissingRequired(
        override val field: String,
        override val group: String,
    ) : LossIssue

    /** 字段在场但实际类型与规格不符。 */
    data class TypeMismatch(
        override val field: String,
        override val group: String,
        val expected: FieldKind,
        val actual: String,
    ) : LossIssue
}
