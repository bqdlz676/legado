package io.legado.app.core.text.layout.hitarea

/** 一条进入仲裁的热区：目标与其收束后矩形。 */
data class Hit(
    val target: Target,
    val rect: HitRect,
)

/**
 * 落点仲裁：多个热区叠在同一落点时，按固定全序选出唯一胜出者。
 *
 * 仲裁序（逐级决胜，前级相同才走后级）：
 * 1. 落点距矩形边最近者；
 * 2. 距离相同取面积小者——小目标更难点中，重叠时优先把落点让给它；
 * 3. 再相同按 [HitKind] 序；
 * 4. 最后按 id 字典序。
 *
 * 〔为什么必须全序〕全序才能保证同一份输入无论传入顺序如何，胜出者一致；
 * 否则相邻脚注叠压时，点按结果随热区装配顺序漂移。
 */
object Arbitrate {

    /**
     * 仲裁结果。
     *
     * @param winner 胜出热区；[HitStatus.MISS] 时为 null。
     * @param status SINGLE（唯一命中）/ SMALLER（重叠仲裁胜出）/ MISS（未命中）。
     * @param contenders 落点实际命中的热区；MISS 时为空。
     */
    data class Result(
        val winner: Hit?,
        val status: HitStatus,
        val contenders: List<Hit>,
    )

    /**
     * @param hits 本页参与仲裁的热区；禁用与已丢弃（VANISHED）热区不应在传入前混入。
     * @param x 落点横坐标。
     * @param y 落点纵坐标。
     */
    fun arbitrate(hits: List<Hit>, x: Float, y: Float): Result {
        // 禁用目标不参与仲裁：即便几何上压住落点，也不把它列入候选。
        val contenders = hits.filter { it.target.enabled && it.rect.contains(x, y) }
        if (contenders.isEmpty()) {
            return Result(null, HitStatus.MISS, emptyList())
        }
        if (contenders.size == 1) {
            return Result(contenders.first(), HitStatus.SINGLE, contenders)
        }
        val winner = contenders.minWith(
            compareBy(
                { it.rect.edgeDistance(x, y) },
                { it.rect.area },
                { it.target.kind.ordinal },
                { it.target.id },
            ),
        )
        return Result(winner, HitStatus.SMALLER, contenders)
    }
}
