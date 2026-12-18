package io.legado.app.ui.map.chapter

/**
 * 章节剧本包登记册：内置包台账与查询。
 *
 * Host 的回滚闸只从这里取同 id 的内置版本；外置包不进登记册，
 * 避免把一次临时挂载混进出厂兜底清单。登记册与 Host 分持：台账不可变口径归这里，
 * 活动 / 失败状态归 Host。
 */
class ChapterPackRegistry {

    private val builtins = LinkedHashMap<ChapterPackId, ChapterPackDescriptor>()

    /** 登记一个内置兜底包；同 id 重复登记覆盖旧条目。 */
    fun register(descriptor: ChapterPackDescriptor) {
        builtins[descriptor.id] = descriptor
    }

    /** 按 id 取内置版本；无内置返回 null。 */
    fun builtinOf(id: ChapterPackId): ChapterPackDescriptor? = builtins[id]

    /** 登记册是否含该 id 的内置版本。 */
    fun has(id: ChapterPackId): Boolean = builtins.containsKey(id)

    /** 全部内置包，按登记顺序返回。 */
    fun allBuiltins(): List<ChapterPackDescriptor> = builtins.values.toList()
}
