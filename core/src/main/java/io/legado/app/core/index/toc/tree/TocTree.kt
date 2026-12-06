package io.legado.app.core.index.toc.tree

/**
 * 扁平章节列表 → 目录树 压缩构建纯规则内核。
 *
 * 为什么归 core/index：给定一份按原书顺序铺开的卷 / 章 / 节条目表，按层级压成父子树，
 * 是纯拓扑规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟 / 网络、不就地改动入参列表，
 * 不引用平台包与视觉层包。树抓取、标题解析、面板渲染归接线层，本件只出树快照与修补痕。
 *
 * 〔层级跳变修补规则，冻结在本件〕
 * 1. 负层级：钳到 [ROOT_LEVEL] 并留修补痕，不抛异常、不猜归属。
 * 2. 跳级（子层级 > 父层级 +1）：降级为父层级 +1（直接挂父），留修补痕；不虚构中间卷节点。
 * 3. 倒退（子层级 ≤ 父层级）：弹祖先栈直到找到 level = 子级 -1 的祖先；找不到则挂根级并钳 0。
 * 4. 空表 → [TocTreeResult.EmptyCatalog]；章序负数 / 章序重复 → [TocTreeResult.Unacceptable]
 *    （章序是回源键，非法即不可受理，不静默重排）。
 */
object TocTree {

    /** 根级层级号：0 = 顶层，与 `TocFlattener.ROOT_LEVEL` 口径一致。 */
    const val ROOT_LEVEL: Int = 0

    /**
     * 扁平章节条目（不可变纯数据快照）。
     *
     * @param chapterNo 章序：0 起始，唯一回源键。
     * @param title 标题原文。
     * @param level 层级；0 = 顶层，越大越靠内。
     * @param charCount 字数；负数在压树时钳到 0。
     */
    data class FlatChapter(
        val chapterNo: Int,
        val title: String,
        val level: Int,
        val charCount: Int,
    )

    /** 层级修补痕：原始层级 → 修补后层级，附原因；供接线层提示「目录层级有残缺已自动归位」。 */
    data class RepairNote(
        val chapterNo: Int,
        val fromLevel: Int,
        val toLevel: Int,
        val reason: String,
    )

    /** 压树封闭结果：建成 / 空目录 / 不可受理 三态互斥，禁 `null`、禁静默丢条目。 */
    sealed interface TocTreeResult {
        /** 建成：[roots] 顶层节点列表；[repairs] 层级修补痕，空表表示层级原样无修补。 */
        data class Built(val roots: List<TocNode>, val repairs: List<RepairNote>) : TocTreeResult

        /** 空目录态：扁平表为空；不猜默认树，上层必须走空态分支。 */
        data class EmptyCatalog(val reason: String) : TocTreeResult

        /** 不可受理态：章序负数或重复；规则下找不到安全归属，上层走提示 / 人工修正分支。 */
        data class Unacceptable(val reason: String) : TocTreeResult
    }

    /** 构建期可变节点：压树时挂子表用，收口时一次性冻结成不可变 [TocNode]。 */
    private class MutableNode(
        val chapterNo: Int,
        val title: String,
        val level: Int,
        val charCount: Int,
        val children: MutableList<MutableNode> = mutableListOf(),
    ) {
        fun freeze(): TocNode = TocNode(
            chapterNo = chapterNo,
            title = title,
            level = level,
            charCount = charCount,
            children = children.map { it.freeze() },
        )
    }

    /**
     * 压树门面：合法性闸 → 逐条目归位（弹栈 / 跳级修补 / 挂根）→ 冻结出树。
     * 本函数纯：同输入两次调用节点顺序、层级、修补痕逐字段一致。
     */
    fun build(flat: List<FlatChapter>): TocTreeResult {
        if (flat.isEmpty()) {
            return TocTreeResult.EmptyCatalog("目录为空：无卷 / 章 / 节条目可压树")
        }
        if (flat.any { it.chapterNo < 0 }) {
            return TocTreeResult.Unacceptable("存在章序 < 0 的条目，章序须 ≥ 0")
        }
        if (flat.map { it.chapterNo }.toSet().size != flat.size) {
            return TocTreeResult.Unacceptable("章序重复：章序是回源键，同一章序不得出现两次")
        }

        val repairs = mutableListOf<RepairNote>()
        val roots = mutableListOf<MutableNode>()
        val stack = mutableListOf<MutableNode>()

        for (item in flat) {
            var level = item.level
            if (level < ROOT_LEVEL) {
                repairs += RepairNote(item.chapterNo, item.level, ROOT_LEVEL, "负层级钳到根级 $ROOT_LEVEL")
                level = ROOT_LEVEL
            }

            // 倒退弹栈：祖先层级不浅于当前层级的一律出栈。
            while (stack.isNotEmpty() && stack.last().level >= level) {
                stack.removeAt(stack.lastIndex)
            }
            val parent = stack.lastOrNull()

            when {
                parent == null -> {
                    if (level > ROOT_LEVEL) {
                        repairs += RepairNote(
                            chapterNo = item.chapterNo,
                            fromLevel = level,
                            toLevel = ROOT_LEVEL,
                            reason = "无 level=${level - 1} 的上级祖先，层级钳到根级 $ROOT_LEVEL",
                        )
                        level = ROOT_LEVEL
                    }
                }
                level > parent.level + 1 -> {
                    repairs += RepairNote(
                        chapterNo = item.chapterNo,
                        fromLevel = level,
                        toLevel = parent.level + 1,
                        reason = "层级跳级降级为父级 +1（父级 ${parent.level}），不虚构中间卷",
                    )
                    level = parent.level + 1
                }
            }

            val node = MutableNode(
                chapterNo = item.chapterNo,
                title = item.title,
                level = level,
                charCount = item.charCount.coerceAtLeast(0),
            )
            if (parent == null) {
                roots += node
            } else {
                parent.children += node
            }
            stack += node
        }

        return TocTreeResult.Built(roots.map { it.freeze() }, repairs.toList())
    }
}
