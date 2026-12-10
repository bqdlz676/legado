package io.legado.app.ui.video

/**
 * 播放队列纯函数推进器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「队列 × 当前下标 × 循环模式 × 方向 → 推进结果」的裁决收口在 [next] /
 * [previous]：不循环到边界即停、列表循环跨边界绕回、单集循环保持原位、空队列 / 越界 / 重复 id
 * 一律拒绝带原因。接线层只翻译事件与执行结果，不得自改下标。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一 `(queue, index, mode, direction)`
 * 多次裁决必得同一结果，结果顺序只由列表本身顺序决定，不依赖 hash 序。非法输入不抛异常，
 * 返回 [PlayQueueState.Rejected] 且队列与下标原样不动。
 */
object PlayQueueMachine {

    /** 下一集：按 [mode] 裁决；非法输入返回 [PlayQueueState.Rejected]，不抛异常。 */
    fun next(
        queue: List<QueueEpisode>,
        currentIndex: Int,
        mode: LoopMode,
    ): PlayQueueState = advance(queue, currentIndex, mode, Direction.Next)

    /** 上一集：按 [mode] 裁决；非法输入返回 [PlayQueueState.Rejected]，不抛异常。 */
    fun previous(
        queue: List<QueueEpisode>,
        currentIndex: Int,
        mode: LoopMode,
    ): PlayQueueState = advance(queue, currentIndex, mode, Direction.Previous)

    /** 方向枚举：下一集 / 上一集，私有仅用于内部分支分发。 */
    private enum class Direction { Next, Previous }

    /**
     * 统一推进入口：先做合法性校验（空队列 → 下标越界 → 重复 id），校验通过后按模式与方向裁决。
     * 单集队列上下集均落已到边界（下标 0），不进入绕回或原位循环分支。
     */
    private fun advance(
        queue: List<QueueEpisode>,
        currentIndex: Int,
        mode: LoopMode,
        direction: Direction,
    ): PlayQueueState {
        validate(queue, currentIndex)?.let { return it }

        if (queue.size == PlayQueuePolicy.SINGLE_ITEM_SIZE) {
            return PlayQueueState.AtBoundary(PlayQueuePolicy.INVALID_INDEX + 1)
        }

        val lastIndex = queue.lastIndex
        return when (mode) {
            LoopMode.NO_LOOP -> resolveNoLoop(currentIndex, lastIndex, direction)
            LoopMode.LIST_LOOP -> resolveListLoop(currentIndex, lastIndex, direction)
            LoopMode.SINGLE_LOOP ->
                PlayQueueState.Advanced(newIndex = currentIndex, originalIndex = currentIndex)
        }
    }

    /**
     * 合法性校验；通过返回 null，不通过返回带原因的 [PlayQueueState.Rejected]。
     * 校验顺序固定：空队列 → 下标越界 → 重复 id；重复 id 按列表顺序定位首个重复项，不依赖 hash 序。
     */
    private fun validate(
        queue: List<QueueEpisode>,
        currentIndex: Int,
    ): PlayQueueState.Rejected? {
        if (queue.size == PlayQueuePolicy.EMPTY_QUEUE_SIZE) {
            return PlayQueueState.Rejected(QueueRejectReason.EmptyQueue)
        }
        if (currentIndex < 0 || currentIndex > queue.lastIndex) {
            return PlayQueueState.Rejected(
                QueueRejectReason.IndexOutOfBounds(index = currentIndex, size = queue.size),
            )
        }
        val seenIds = mutableListOf<String>()
        for (episode in queue) {
            if (episode.id in seenIds) {
                return PlayQueueState.Rejected(
                    QueueRejectReason.DuplicateEpisodeId(duplicateId = episode.id),
                )
            }
            seenIds.add(episode.id)
        }
        return null
    }

    /** 不循环：到首项 / 末项边界即停，返回已到边界并携带边界下标，不绕回。 */
    private fun resolveNoLoop(
        index: Int,
        lastIndex: Int,
        direction: Direction,
    ): PlayQueueState = when (direction) {
        Direction.Next ->
            if (index == lastIndex) {
                PlayQueueState.AtBoundary(boundaryIndex = lastIndex)
            } else {
                PlayQueueState.Advanced(newIndex = index + 1, originalIndex = index)
            }

        Direction.Previous ->
            if (index == 0) {
                PlayQueueState.AtBoundary(boundaryIndex = 0)
            } else {
                PlayQueueState.Advanced(newIndex = index - 1, originalIndex = index)
            }
    }

    /** 列表循环：跨边界绕回对端（末项下一集回 0，首项上一集回末项），绕回态回报原下标。 */
    private fun resolveListLoop(
        index: Int,
        lastIndex: Int,
        direction: Direction,
    ): PlayQueueState = when (direction) {
        Direction.Next ->
            if (index == lastIndex) {
                PlayQueueState.Wrapped(newIndex = 0, originalIndex = index)
            } else {
                PlayQueueState.Advanced(newIndex = index + 1, originalIndex = index)
            }

        Direction.Previous ->
            if (index == 0) {
                PlayQueueState.Wrapped(newIndex = lastIndex, originalIndex = index)
            } else {
                PlayQueueState.Advanced(newIndex = index - 1, originalIndex = index)
            }
    }
}
