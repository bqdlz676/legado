package io.legado.app.core.audio.ttsplan.queue

/**
 * 朗读播放队列（纯 JVM，零平台依赖）。
 *
 * 干什么：维护朗读项队列——入队按 id 去重；当前项被删后按模式选下一项；支持顺序 /
 * 单曲 / 列表循环三态；空队列给明确空态结论，不崩溃。
 *
 * 〔划界〕本件只做队列状态与选择裁决，不发声、不读播放器 / 设备 / 时钟；addedAtMs
 * 由调用方入参，当前时间不取自系统钟。
 *
 * 〔边界口径〕空 id 拒绝；重复 id 跳过并留痕；删当前项后：顺序 / 单曲取下一同下标项，
 * 列表循环回绕；队列清空回 [QueueVerdict.EmptyQueue]；导航到边界 next 为 null 并写明原因。
 */
class PlaybackQueue(private var mode: QueueMode = QueueMode.SEQUENTIAL) {

    private val items = mutableListOf<QueueItem>()
    private var currentIndex: Int = -1

    /** 切换循环模式；枚举取值封闭，无非法模式可传。 */
    fun setMode(mode: QueueMode) {
        this.mode = mode
    }

    /** 当前模式快照。 */
    fun currentMode(): QueueMode = mode

    /** 队列全量快照；供接线层渲染与测试对照。 */
    fun snapshot(): List<QueueItem> = items.toList()

    /** 当前在播项；无在播为 null。 */
    fun current(): QueueItem? = items.getOrNull(currentIndex)

    /**
     * 入队：按 id 去重，已存在的 id 跳过并记入 duplicatesSkipped。
     * @param addedAtMs 调用方传入的毫秒时间戳；本件不读系统钟。
     */
    fun enqueue(requests: List<QueueItem>, addedAtMs: Long): QueueVerdict {
        val rejected = requests.firstOrNull { it.id.isBlank() }
        if (rejected != null) {
            return QueueVerdict.Rejected("入队项 id 为空：title=${rejected.title}")
        }
        val added = mutableListOf<QueueItem>()
        val skipped = mutableListOf<String>()
        val existing = items.map { it.id }.toMutableSet()
        for (req in requests) {
            if (req.id in existing) {
                // 为什么：同 id 视为同一段朗读，重复入队不占队列位，只留痕跳过。
                skipped.add(req.id)
                continue
            }
            existing.add(req.id)
            val stamped = req.copy(addedAtMs = addedAtMs)
            items.add(stamped)
            added.add(stamped)
        }
        if (currentIndex < 0 && items.isNotEmpty()) currentIndex = 0
        return QueueVerdict.Enqueued(items.toList(), added.toList(), skipped.toList())
    }

    /**
     * 按 id 删除项；若删的是当前项，按模式选下一项：
     * 顺序 / 单曲 → 同下标项（原下一项）；列表循环 → 按下标回绕。
     */
    fun remove(id: String): QueueVerdict {
        if (items.isEmpty()) return QueueVerdict.EmptyQueue("队列为空：无可删除项")
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return QueueVerdict.Rejected("队列中不存在项：id=$id")
        val removed = items.removeAt(idx)
        if (items.isEmpty()) {
            currentIndex = -1
            return QueueVerdict.Removed(emptyList(), removed, null, "删除后队列已空")
        }
        // 当前项被删：选中下标按模式口径落到剩余队列；非当前项被删时，其后下标整体前移一位。
        if (idx == currentIndex) {
            currentIndex = when (mode) {
                QueueMode.LIST_LOOP -> idx % items.size
                QueueMode.SEQUENTIAL, QueueMode.SINGLE_LOOP -> idx.coerceAtMost(items.size - 1)
            }
        } else if (idx < currentIndex) {
            currentIndex -= 1
        }
        val next = items.getOrNull(currentIndex)
        return QueueVerdict.Removed(items.toList(), removed, next, "已删除 ${removed.title}")
    }

    /**
     * 导航到下一项：
     * 单曲循环 → 重复当前项；顺序 → 推进到队尾为止；列表循环 → 队尾回队首。
     * 空队列回空态；顺序播完无下一项时 next 为 null 并写明原因。
     */
    fun next(): QueueVerdict {
        if (items.isEmpty()) return QueueVerdict.EmptyQueue("队列为空：无可播放项")
        when (mode) {
            QueueMode.SINGLE_LOOP -> {
                if (currentIndex < 0) currentIndex = 0
                val cur = items[currentIndex]
                return QueueVerdict.Navigated(cur, cur, mode, "单曲循环：重复当前项")
            }
            QueueMode.SEQUENTIAL -> {
                val nextIdx = currentIndex + 1
                if (nextIdx >= items.size) {
                    return QueueVerdict.Navigated(
                        items.getOrNull(currentIndex), null, mode, "顺序播放：已到队尾，无下一项",
                    )
                }
                currentIndex = nextIdx
                return QueueVerdict.Navigated(items[currentIndex], items[currentIndex], mode, "顺序播放：推进下一项")
            }
            QueueMode.LIST_LOOP -> {
                currentIndex = (currentIndex + 1) % items.size
                return QueueVerdict.Navigated(items[currentIndex], items[currentIndex], mode, "列表循环：队尾回绕队首")
            }
        }
    }

    /** 导航到上一项；顺序口径队首不回绕，列表循环模式下队首回队尾。 */
    fun previous(): QueueVerdict {
        if (items.isEmpty()) return QueueVerdict.EmptyQueue("队列为空：无可播放项")
        val prevIdx = when (mode) {
            QueueMode.LIST_LOOP -> (currentIndex - 1 + items.size) % items.size
            else -> currentIndex - 1
        }
        if (prevIdx < 0) {
            return QueueVerdict.Navigated(
                items.getOrNull(currentIndex), null, mode, "顺序播放：已到队首，无上一项",
            )
        }
        currentIndex = prevIdx
        return QueueVerdict.Navigated(items[currentIndex], items[currentIndex], mode, "回退上一项")
    }
}
