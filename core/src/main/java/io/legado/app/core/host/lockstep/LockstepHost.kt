package io.legado.app.core.host.lockstep

/**
 * 回字锁纹·环序主机。
 *
 * 由环数与单环宽测算总宽、各环偏移，并判断是否需限层。
 *
 * 排版约定：
 * 1. 限层判据：ringCount > 5；偏移自零起，逐环累加一个环宽。
 * 2. 总宽 = ringCount * ringWidth；环宽为零先归空态，不参与乘法。
 * 3. 负数先于空态拦截；环数为零、环宽为零归入空态。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class LockstepHost {

    /** 依据模型输入测算环序排布，返回四态之一。 */
    fun resolve(model: LockstepModel): LockstepState {
        if (model.ringCount < 0) {
            return LockstepState.Failed("环数不能为负：ringCount=${model.ringCount}")
        }
        if (model.ringWidth < 0) {
            return LockstepState.Failed("环宽不能为负：ringWidth=${model.ringWidth}")
        }
        if (model.ringCount == 0) {
            return LockstepState.Empty("环数为零，回字环序无可排：ringCount=0")
        }
        if (model.ringWidth == 0) {
            return LockstepState.Empty("环宽为零，环道无边可落：ringWidth=0")
        }

        val ringCount = model.ringCount
        val ringWidth = model.ringWidth
        val totalWidth = ringCount * ringWidth
        val offsets = buildList(ringCount) { index -> index * ringWidth }
        val needsLimit = ringCount > 5
        val maxRings = if (needsLimit) 5 else ringCount

        val stats = LockstepStats(
            totalWidth = totalWidth,
            offsets = offsets,
            needsLimit = needsLimit,
            maxRings = maxRings
        )

        if (needsLimit) {
            return LockstepState.Degraded(
                stats,
                "环数 $ringCount 逾五道上限，建议限层至 $maxRings 道"
            )
        }
        return LockstepState.Ready(stats)
    }

    private fun buildList(size: Int, seed: (Int) -> Int): List<Int> {
        val out = ArrayList<Int>(size)
        var index = 0
        while (index < size) {
            out.add(seed(index))
            index += 1
        }
        return out
    }
}
