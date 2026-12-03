package io.legado.app.core.data.migrate

/**
 * 一条被丢弃的旧字段：字段名 + 丢弃原因。
 *
 * 为什么丢弃必须带名：跨版本迁移最危险的故障是"静默少列"——旧键被悄悄扔掉，下游按新口径
 * 读到缺列却以为是空数据。故任何丢弃都要在报告里点名字，不允许只留一个总数。
 */
data class DroppedField(
    val field: String,
    val reason: String,
)

/**
 * 单步迁移留痕：从哪个版本到哪个版本、补了哪些字段、丢了哪些字段。
 *
 * @param patched 本步补默认值的字段名（缺域计数一类回填，值由迁移函数定保守默认）。
 * @param dropped 本步丢弃的旧字段；空表表示本步无丢弃。
 */
data class StepReport(
    val from: SchemaVersion,
    val to: SchemaVersion,
    val patched: List<String>,
    val dropped: List<DroppedField>,
)

/**
 * 一轮迁移执行结果：应用了哪几步、哪些字段被补、哪些被丢，全量留痕给日志与体检页。
 *
 * 为什么与判定结论分开：[CompatVerdict] 回答"能不能读"，本件回答"读后改了什么"；
 * 同一份报告可被状态栏提示、降级日志、复盘台账多处消费，模型与执行动作分开。
 *
 * @param startedFrom 链起点版本（无链空跑时为 [SchemaVersion.INVALID]）。
 * @param endedAt 链终点版本；与数据 schema 对齐。
 * @param steps 逐步留痕，顺序与执行顺序一致。
 * @param patchedFields 全链补默认值字段名汇总（去重，保首次出现顺序）。
 * @param droppedFields 全链丢弃字段名汇总（去重）；非空即说明有字段被移出旧清单。
 * @param notes 人读补充说明，如链为空跑、某步无变更。
 */
data class MigrateReport(
    val startedFrom: SchemaVersion,
    val endedAt: SchemaVersion,
    val steps: List<StepReport>,
    val patchedFields: List<String>,
    val droppedFields: List<String>,
    val notes: List<String>,
) {

    /** 是否发生过丢弃；消费方据此决定是否要在界面上提示旧字段被移除。 */
    val dropped: Boolean get() = droppedFields.isNotEmpty()

    /** 是否一步未跑；空链空跑也算合法结果，调用侧不必把它当异常。 */
    val skipped: Boolean get() = steps.isEmpty()
}
