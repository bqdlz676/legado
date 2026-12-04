package io.legado.app.core.text.layout.folded

/**
 * 爬移（装订侧内边补偿）结果。
 *
 * @property compensation 该叶装订侧内边横向补偿量（px），只动横向，不改纵向
 * @property capped 线性增长后的原始补偿已触到 creepPx 上限，被压回上限
 * @property gatherStart 该叶是本帖首页，补偿归 0，跨帖重新起算
 * @property gatherPos 帖内叶序（0 起）
 */
data class CreepResult(
    val compensation: Double,
    val capped: Boolean,
    val gatherStart: Boolean,
    val gatherPos: Int,
)

/**
 * 爬移补偿：对折成帖后纸张有厚度，帖内越靠折口的叶内边越要让一点；
 * 补偿量随帖内叶序线性增长，封顶 creepPx；每帖首页归 0，避免越装越偏。
 *
 * 〔帖内起算口径〕pos = leafIndex mod perGather；pos 0 即帖首页，补偿归零并标
 * [gatherStart]，下一帖从 0 重新爬。线性斜率按帖内末叶触顶取，末叶补偿即上限。
 *
 * 〔只动横向口径〕补偿是横向内边距增量，不改变版心 y、宽、高；纵向等高由 [Spread] 守。
 */
object Creep {

    fun creep(spec: FoldSpec, leafIndex: Int): CreepResult {
        if (spec.invalid) {
            return CreepResult(compensation = 0.0, capped = false, gatherStart = true, gatherPos = 0)
        }

        val safeIndex = if (leafIndex < 0) 0 else leafIndex
        val pos = safeIndex % spec.perGather

        if (pos == 0) {
            return CreepResult(compensation = 0.0, capped = false, gatherStart = true, gatherPos = pos)
        }

        val span = (spec.perGather - 1).coerceAtLeast(1).toDouble()
        val raw = spec.creepPx * pos / span
        val capped = spec.creepPx > 0.0 && raw >= spec.creepPx
        val compensation = raw.coerceAtMost(spec.creepPx)

        return CreepResult(
            compensation = compensation,
            capped = capped,
            gatherStart = false,
            gatherPos = pos,
        )
    }

    /** 只沿横向平移版心内边距；y、宽、高原样保留，爬移不得改动两页高度。 */
    fun shift(rect: PageRect, amount: Double): PageRect =
        rect.copy(x = rect.x + amount)
}
