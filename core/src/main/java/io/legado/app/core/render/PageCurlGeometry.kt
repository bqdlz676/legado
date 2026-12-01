package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 书页翻角卷曲几何契约（功能侧冻结项，纯 JVM，只出几何与网格，无绘制）。
 *
 * 本契约只做「翻角曲面几何求解」：给定拖拽点、卷起源角、翻页进度与网格行列，
 * 算出卷曲轴（垂直于拖拽方向）、随进度收窄的卷曲半径、卷起区域网格顶点（圆柱卷曲段
 * + 平展段）、背面相对正面的镜像映射、卷边厚度带、卷曲阴影投在下方页的落点与柔度；
 * 实际 Canvas / Compose 上屏、网格缓冲上传、着色与光照归视觉层另单，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔分工口径〕与 W40 [PageTurnMotionContract] 分工：W40 只管相位推进、进度曲线（弹簧
 * 整定 / 吸附回弹 / 速度求解），本契约只消费它给来的归一化进度，不做曲线、不读帧时钟；
 * 与 W59 [PageShadowContract] 分工：W59 只管整页投影参数（弯曲角、投影偏移、模糊半径、
 * 暗角、不透明度），本契约只给翻角卷边自身投在下方页的局部落点与柔度，不重复整页阴影
 * 配方，整页投影仍由 W59 输出。
 *
 * 〔坐标口径〕页面为 z=0 平面，dp 单位；x 右向、y 下向；拖拽方向 d = 起源角 → 拖拽点，
 * 卷曲轴方向 t = d 逆时针转 90°（与 d 严格垂直）；卷起高度 z ≥ 0。横排 / 竖排左右镜像
 * 归接线层解释，core 不把左右写死。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [CurlOutcome.InsufficientData]；
 * 页面尺寸 / 页厚 / 基准半径 ≤ 0、网格行列 0、顶点数超上限、拖拽向量为零、卷曲角越
 * 90°、求解半径 ≤ 0 落 [CurlOutcome.Unsupported]；拖拽点越出页面、进度越出 [0,1] 有限
 * 值夹取到边界并在 [CurlOutcome.Curled.note] / [CurlOutcome.Flattened.reason] 写明；
 * 进度近 0 落 [CurlOutcome.Flattened]（平展网格）。不抛异常穿透、不返 `null`、不静默
 * 补默认网格、不读时钟与平台状态。
 */
interface PageCurlGeometryContract {

    /**
     * 页面平面二维点（dp）。〔为什么单列〕几何层不绑定 `Offset` / `PointF`，纯双精度
     * 二元组便于单测逐分量核对。
     */
    data class CurlPoint(
        val x: Double,
        val y: Double,
    )

    /**
     * 卷曲轴：过 [anchor]、沿 [direction] 的直线；[direction] 为单位向量，严格垂直于
     * 拖拽方向。〔为什么轴过拖拽点〕翻角接触线随拖拽点滑动，轴锚点取当前拖拽落点，
     * 平展段与圆柱段都挂在这条轴线上。
     */
    data class CurlAxis(
        val anchor: CurlPoint,
        val direction: CurlPoint,
    )

    /**
     * 网格顶点归属面。〔为什么分三面〕圆柱卷边在渲染时正面、背面、厚度带分别贴图 / 着色；
     * 几何层先把面标出来，着色层按面取材质，不在几何层猜颜色。
     */
    enum class CurlSide {
        /** 正面：朝外阅读面。 */
        FRONT,

        /** 背面：卷起后翻出的书页反面。 */
        BACK,

        /** 厚度带：卷边露出的纸叠侧面。 */
        THICKNESS,
    }

    /**
     * 网格顶点（归一化参数 + 平面坐标 + 卷起高度）。
     *
     * @param u 拖拽法向参数，0 = 起源角一侧，1 = 卷曲轴一侧
     * @param v 轴向参数，0 = 轴一端，1 = 轴另一端
     * @param x 平面 x（dp）
     * @param y 平面 y（dp）
     * @param z 卷起高度（dp）；0 = 贴页平面
     * @param side 顶点归属面
     */
    data class CurlVertex(
        val u: Double,
        val v: Double,
        val x: Double,
        val y: Double,
        val z: Double,
        val side: CurlSide,
    )

    /**
     * 背面相对正面的镜像映射记录：卷起纸层翻面后，正面参数坐标 (frontU, frontV) 对应到
     * 背面 (backU, backV)，镜像轴线为 [mirrorAxis]。〔为什么记录规则而非整面副本〕背面
     * 几何由正面镜像推出，逐顶点复刻会翻倍网格；只存映射规则，着色层按规则取反面纹理。
     */
    data class BackMirrorMap(
        val frontU: Double,
        val frontV: Double,
        val backU: Double,
        val backV: Double,
        val mirrorAxis: CurlAxis,
    )

    /**
     * 卷起区域网格（圆柱卷曲段 + 平展段）。
     *
     * @param rows 轴向行数（≥1）
     * @param cols 法向列数（≥1）
     * @param vertices 展平顶点表；数量 = rows × cols
     * @param mirror 正面 → 背面镜像映射规则
     * @param rolledRadiusDp 当前卷曲半径（dp）；平展态为基准半径，不参与成型
     * @param curlAngleDeg 当前卷曲角（度）；0 = 平贴，峰值 [Contract.MAX_CURL_ANGLE_DEG]
     */
    data class CurlMesh(
        val rows: Int,
        val cols: Int,
        val vertices: List<CurlVertex>,
        val mirror: BackMirrorMap,
        val rolledRadiusDp: Double,
        val curlAngleDeg: Double,
    )

    /**
     * 卷边厚度带：沿卷曲轴露出的纸叠侧面条。
     *
     * @param widthDp 厚度带宽度（dp）；按页厚等比折算并封上界
     * @param center 厚度带中线锚点（卷曲轴锚点）
     * @param normal 厚度带外法向（与拖拽方向同向，单位向量）
     */
    data class ThicknessBand(
        val widthDp: Double,
        val center: CurlPoint,
        val normal: CurlPoint,
    )

    /**
     * 卷曲局部投影：卷边投在下方页上的落点与柔度。〔与 W59 边界〕只给翻角局部阴影的
     * 落点 / 柔度；整页投影偏移、模糊半径、暗角强度归 W59，本结构不重复。
     *
     * @param landing 落点（dp，页面平面坐标）
     * @param softnessDp 阴影柔度（dp）；卷曲角越大边缘越虚
     * @param intensity 局部投影强度，闭区间 [0,1]
     */
    data class CurlShadow(
        val landing: CurlPoint,
        val softnessDp: Double,
        val intensity: Double,
    )

    /** 卷曲几何封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface CurlOutcome {

        /**
         * 卷曲成形：曲面网格、卷曲轴、厚度带、局部投影齐备。
         *
         * @param mesh 卷起区域网格（含圆柱段与平展段）
         * @param axis 卷曲轴（垂直拖拽方向）
         * @param band 卷边厚度带
         * @param shadow 卷曲局部投影
         * @param note 夹取 / 降级说明；无夹取时为 null，上层不得把 null 解释成异常
         */
        data class Curled(
            val mesh: CurlMesh,
            val axis: CurlAxis,
            val band: ThicknessBand,
            val shadow: CurlShadow,
            val note: String?,
        ) : CurlOutcome

        /**
         * 平展：进度近 0，书页贴平面；仍给一张全 z=0 的平展网格供视觉层复用，
         * [reason] 说明平展成因。
         */
        data class Flattened(
            val mesh: CurlMesh,
            val reason: String,
        ) : CurlOutcome

        /**
         * 不可受理：尺寸 / 页厚 / 半径 ≤ 0、行列 0、顶点超上限、拖拽向量为零、角越 90°
         * 等规格外输入；[reason] 说明哪一项不合法，core 不就近截断、不猜默认网格。
         */
        data class Unsupported(val reason: String) : CurlOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与几何求解；[reason]
         * 说明缺哪一项，上层应回手势采样源补值后重算。
         */
        data class InsufficientData(val reason: String) : CurlOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 进度合法区间下界（0.0 = 原页平展）。 */
        const val PROGRESS_MIN = 0.0

        /** 进度合法区间上界（1.0 = 翻角卷到完成位）。 */
        const val PROGRESS_MAX = 1.0

        /** 卷曲角峰值（度）：进度 1 时卷边翻起的最大角度；越此值落 Unsupported。 */
        const val MAX_CURL_ANGLE_DEG = 90.0

        /** 平展判据容差：进度小于此值视为未起卷，落 Flattened。 */
        const val FLAT_EPSILON = 1e-4

        /** 角度越界判定容差：浮点比较小于此余量不算越 90°，避免末帧抖动反复拒绝。 */
        private const val ANGLE_EPSILON = 1e-6

        /** 半径下界（dp）：求解半径 ≤ 此值视为卷曲几何无定义，落 Unsupported。 */
        const val MIN_RADIUS_DP = 1.0

        /** 进度 1 时保留的半径占基准半径比例；半径随进度单调收窄但不归零（留纸卷芯）。 */
        const val RADIUS_RETAIN_AT_FULL = 0.35

        /** 网格顶点数硬上限：rows × cols 超过即拒绝，不静默抽稀。 */
        // 为什么设上限：core 不绑 GL，但视觉层最终要把网格灌进索引 / 顶点缓冲；行列失控
        // （如手势采样误传上千行列）会一次性撑爆填充率与内存，故几何侧先封一道闸。
        const val MAX_VERTICES = 4096

        /** 厚度带宽度基准折算系数：厚度带宽 = 页厚 × 此系数。 */
        const val THICKNESS_BAND_SCALE = 1.0

        /** 厚度带宽度上界（dp）：纸叠再厚也不把边条画成实心块。 */
        const val MAX_BAND_WIDTH_DP = 6.0

        /** 局部投影基准落点距离（dp）：卷曲轴背向拖拽方向垂下的基础距离。 */
        const val SHADOW_DROP_DP = 8.0

        /** 局部投影柔度基准（dp）：角近 0 时的边缘虚化量。 */
        const val BASE_SOFTNESS_DP = 2.0

        /** 局部投影柔度上界（dp）：角近 90° 时的最大虚化量。 */
        const val MAX_SOFTNESS_DP = 10.0

        /** 局部投影强度基准峰值：中段卷边投在下方页的最深压黑量。 */
        const val SHADOW_INTENSITY_PEAK = 0.35

        /** 拖拽向量零长判定容差（dp）：小于此值轴方向无定义。 */
        private const val VECTOR_EPSILON = 1e-9

        /**
         * 由拖拽点 / 进度 / 网格行列求解翻角卷曲几何。
         *
         * 校验顺序：非有限 → 尺寸 / 页厚 / 基准半径 ≤ 0 → 行列 0 → 顶点超上限 →
         * 拖拽点夹取 → 进度夹取 → 拖拽向量零长 → 角越 90° → 求解半径 ≤ 0；任一不合法
         * 直接返回对应边界态。合法输入先夹取拖拽点与进度，再按圆柱卷模型铺网格。
         */
        fun resolve(request: PageCurlGeometryContract.CurlRequest): CurlOutcome {
            val finiteCheck = checkFinite(request)
            if (finiteCheck != null) return finiteCheck

            if (request.pageWidthDp <= 0.0 || request.pageHeightDp <= 0.0) {
                return CurlOutcome.Unsupported(
                    "页面尺寸非法：宽 ${request.pageWidthDp} dp、高 ${request.pageHeightDp} dp" +
                        "（须 > 0）；页面为零或负面积时卷曲区域无定义",
                )
            }
            if (request.pageThicknessDp <= 0.0) {
                return CurlOutcome.Unsupported(
                    "页厚非法：${request.pageThicknessDp} dp（须 > 0）；页厚 ≤ 0 时厚度带与纸卷芯无定义",
                )
            }
            if (request.baseRadiusDp <= 0.0) {
                return CurlOutcome.Unsupported(
                    "基准卷曲半径非法：${request.baseRadiusDp} dp（须 > 0）；半径 ≤ 0 时圆柱段退化",
                )
            }
            if (request.rows <= 0 || request.cols <= 0) {
                return CurlOutcome.Unsupported(
                    "网格行列非法：${request.rows} 行 × ${request.cols} 列（须均 ≥ 1）；" +
                        "0 行 / 0 列铺不出可成面的顶点表",
                )
            }
            val vertexCount = request.rows * request.cols
            if (vertexCount > MAX_VERTICES) {
                return CurlOutcome.Unsupported(
                    "网格顶点数 $vertexCount 超过上限 $MAX_VERTICES；请先提高网格步长（减行列），" +
                        "几何层不静默抽稀，避免上屏时撑爆顶点缓冲",
                )
            }

            val notes = mutableListOf<String>()

            // 拖拽点越出页面：夹取到矩形边界内；拖出页缘是手势常态，夹取即边界处置。
            val clampedDrag = CurlPoint(
                x = request.dragPoint.x.coerceIn(0.0, request.pageWidthDp),
                y = request.dragPoint.y.coerceIn(0.0, request.pageHeightDp),
            )
            if (clampedDrag.x != request.dragPoint.x || clampedDrag.y != request.dragPoint.y) {
                notes.add(
                    "拖拽点越界：(${request.dragPoint.x}, ${request.dragPoint.y})，" +
                        "已夹取到页面矩形内 (${clampedDrag.x}, ${clampedDrag.y})",
                )
            }

            // 进度越界：有限值夹取到 [0,1] 端点，并显式标记，不就近猜值。
            val clampedProgress = request.progress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
            if (request.progress < PROGRESS_MIN || request.progress > PROGRESS_MAX) {
                notes.add(
                    "进度越界：${request.progress}，已夹取到 " +
                        "[${PROGRESS_MIN}, ${PROGRESS_MAX}] 端点",
                )
            }

            // 拖拽向量：起源角 → 夹取后拖拽点；零长时轴方向无定义。
            val vx = clampedDrag.x - request.anchor.x
            val vy = clampedDrag.y - request.anchor.y
            val dragLength = sqrt(vx * vx + vy * vy)
            if (dragLength < VECTOR_EPSILON) {
                return CurlOutcome.Unsupported(
                    "拖拽向量为零长：拖拽点与起源角重合，卷曲轴方向无定义；" +
                        "须上层补有效位移采样后再求解",
                )
            }
            val dragDir = CurlPoint(vx / dragLength, vy / dragLength)
            val axisDir = CurlPoint(-dragDir.y, dragDir.x)

            val angleDeg = request.desiredAngleDeg ?: clampedProgress * MAX_CURL_ANGLE_DEG
            if (angleDeg < -ANGLE_EPSILON || angleDeg > MAX_CURL_ANGLE_DEG + ANGLE_EPSILON) {
                return CurlOutcome.Unsupported(
                    "卷曲角非法：$angleDeg 度（须在 [0, $MAX_CURL_ANGLE_DEG] 内）；" +
                        "卷边翻越过 90° 后圆柱卷模型自相交，几何不成立",
                )
            }

            // 半径随进度收窄：进度 0 取基准半径，进度 1 留 RADIUS_RETAIN_AT_FULL 比例的
            // 纸卷芯半径；单调递减但不归零。
            val radius = request.baseRadiusDp *
                (1.0 - (1.0 - RADIUS_RETAIN_AT_FULL) * clampedProgress)
            if (radius <= MIN_RADIUS_DP) {
                return CurlOutcome.Unsupported(
                    "求解卷曲半径非法：$radius dp（须 > $MIN_RADIUS_DP）；半径 ≤ 0 时" +
                        "圆柱段退化成折线，须上层调大基准半径",
                )
            }

            val axis = CurlAxis(anchor = clampedDrag, direction = axisDir)
            val note = notes.joinToString("；").ifEmpty { null }

            // 进度近 0：书页平贴，出全 z=0 平展网格，不建圆柱段。
            if (clampedProgress <= FLAT_EPSILON) {
                val mesh = buildMesh(
                    request = request,
                    axis = axis,
                    dragDir = dragDir,
                    dragLength = dragLength,
                    radius = request.baseRadiusDp,
                    angleDeg = 0.0,
                    flatOnly = true,
                )
                return CurlOutcome.Flattened(
                    mesh = mesh,
                    reason = buildFlatReason(note),
                )
            }

            val mesh = buildMesh(
                request = request,
                axis = axis,
                dragDir = dragDir,
                dragLength = dragLength,
                radius = radius,
                angleDeg = angleDeg,
                flatOnly = false,
            )
            val band = buildBand(request, axis, dragDir)
            val shadow = buildShadow(axis, dragDir, clampedProgress, angleDeg)
            return CurlOutcome.Curled(
                mesh = mesh,
                axis = axis,
                band = band,
                shadow = shadow,
                note = note,
            )
        }

        /** 非有限输入闸：任一参与几何计算的标量 / 坐标为 NaN / ±Infinity 即拒入。 */
        private fun checkFinite(request: PageCurlGeometryContract.CurlRequest):
            CurlOutcome.InsufficientData? {
            val candidates = listOf(
                "页面宽" to request.pageWidthDp,
                "页面高" to request.pageHeightDp,
                "起源角 x" to request.anchor.x,
                "起源角 y" to request.anchor.y,
                "拖拽点 x" to request.dragPoint.x,
                "拖拽点 y" to request.dragPoint.y,
                "进度" to request.progress,
                "页厚" to request.pageThicknessDp,
                "基准半径" to request.baseRadiusDp,
            )
            val bad = candidates.firstOrNull { !it.second.isFinite() }
            if (bad != null) {
                return CurlOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：${bad.first} = ${bad.second}；" +
                        "无法参与半径 / 角度 / 网格计算，须上层补有效采样",
                )
            }
            if (request.desiredAngleDeg != null && !request.desiredAngleDeg.isFinite()) {
                return CurlOutcome.InsufficientData(
                    "指定卷曲角非有限（NaN / ±Infinity）：${request.desiredAngleDeg}；" +
                        "须上层补有效角度采样",
                )
            }
            return null
        }

        /** 平展理由：无夹取时给静止成因，有夹取时把夹取说明附在后面。 */
        private fun buildFlatReason(note: String?): String {
            val base = "进度近 0，书页平贴平面，未起卷"
            return if (note == null) base else "$base；$note"
        }

        /**
         * 铺网格：局部坐标系 n = 拖拽方向、t = 轴向；u 沿 n 从起源角到卷曲轴，v 沿 t。
         * 圆柱段在 u ≤ uSplit：卷在半径 [radius] 的弧上；平展段在 u > uSplit：沿弧端切线
         * 铺平。[flatOnly] 时整表贴 z=0 平面。
         */
        private fun buildMesh(
            request: PageCurlGeometryContract.CurlRequest,
            axis: CurlAxis,
            dragDir: CurlPoint,
            dragLength: Double,
            radius: Double,
            angleDeg: Double,
            flatOnly: Boolean,
        ): CurlMesh {
            val thetaRad = angleDeg * PI / 180.0
            val arcLength = radius * thetaRad
            val uSplit = if (dragLength > VECTOR_EPSILON) {
                min(1.0, arcLength / dragLength)
            } else {
                1.0
            }
            val flatRemain = max(0.0, dragLength - arcLength)
            val vertices = ArrayList<CurlVertex>(request.rows * request.cols)

            for (j in 0 until request.rows) {
                val v = if (request.rows == 1) 0.0 else j.toDouble() / (request.rows - 1)
                val lateral = (v - 0.5) * dragLength
                for (i in 0 until request.cols) {
                    val u = if (request.cols == 1) 0.0 else i.toDouble() / (request.cols - 1)
                    val point = if (flatOnly) {
                        // 平展段：沿 n 从轴回溯到起源角，z 恒 0。
                        val along = u * dragLength
                        CurlPoint(
                            x = axis.anchor.x - dragDir.x * along + axis.direction.x * lateral,
                            y = axis.anchor.y - dragDir.y * along + axis.direction.y * lateral,
                        ).copyWithZ(0.0)
                    } else if (u <= uSplit || uSplit <= 0.0) {
                        // 圆柱卷曲段：弧角 φ 随 u 线性展开，z 为拱起高度。
                        val phi = if (uSplit > 0.0) (u / uSplit) * thetaRad else 0.0
                        val along = radius * sin(phi)
                        val z = radius * (1.0 - cos(phi))
                        CurlPoint(
                            x = axis.anchor.x - dragDir.x * along + axis.direction.x * lateral,
                            y = axis.anchor.y - dragDir.y * along + axis.direction.y * lateral,
                        ).copyWithZ(z)
                    } else {
                        // 平展段：弧端切线向外延伸，高度保持弧端拱起值。
                        val rem = (u - uSplit) / (1.0 - uSplit)
                        val alongEnd = arcLength
                        val advance = rem * flatRemain
                        val zEnd = radius * (1.0 - cos(thetaRad))
                        CurlPoint(
                            x = axis.anchor.x - dragDir.x * (alongEnd + advance) +
                                axis.direction.x * lateral,
                            y = axis.anchor.y - dragDir.y * (alongEnd + advance) +
                                axis.direction.y * lateral,
                        ).copyWithZ(zEnd)
                    }
                    vertices.add(
                        CurlVertex(
                            u = u,
                            v = v,
                            x = point.x,
                            y = point.y,
                            z = point.z,
                            side = CurlSide.FRONT,
                        ),
                    )
                }
            }

            // 镜像规则：翻面后法向参数 u 绕轴翻转（backU = 1 - frontU），轴向 v 不变；
            // 取一个样例对应点记录规则，着色层按同规则推全部背面纹理坐标。
            val sampleFrontU = 0.25
            val sampleFrontV = 0.5
            val mirror = BackMirrorMap(
                frontU = sampleFrontU,
                frontV = sampleFrontV,
                backU = 1.0 - sampleFrontU,
                backV = sampleFrontV,
                mirrorAxis = axis,
            )
            return CurlMesh(
                rows = request.rows,
                cols = request.cols,
                vertices = vertices,
                mirror = mirror,
                rolledRadiusDp = radius,
                curlAngleDeg = angleDeg,
            )
        }

        /** 厚度带：宽度按页厚折算并封上界，外法向取拖拽方向。 */
        private fun buildBand(
            request: PageCurlGeometryContract.CurlRequest,
            axis: CurlAxis,
            dragDir: CurlPoint,
        ): ThicknessBand {
            val rawWidth = request.pageThicknessDp * THICKNESS_BAND_SCALE
            return ThicknessBand(
                widthDp = min(rawWidth, MAX_BAND_WIDTH_DP),
                center = axis.anchor,
                normal = dragDir,
            )
        }

        /**
         * 局部投影：落点在卷曲轴背向拖拽方向 [SHADOW_DROP_DP] 处；柔度随卷曲角在
         * [BASE_SOFTNESS_DP, MAX_SOFTNESS_DP] 之间抬升；强度走 sin(π·p) 抛物线，两端
         * 归零、中段最大（与 W59 整页投影同形曲线，但只服务翻角局部阴影）。
         */
        private fun buildShadow(
            axis: CurlAxis,
            dragDir: CurlPoint,
            progress: Double,
            angleDeg: Double,
        ): CurlShadow {
            val landing = CurlPoint(
                x = axis.anchor.x - dragDir.x * SHADOW_DROP_DP,
                y = axis.anchor.y - dragDir.y * SHADOW_DROP_DP,
            )
            val angleRatio = (angleDeg / MAX_CURL_ANGLE_DEG).coerceIn(0.0, 1.0)
            val softness = BASE_SOFTNESS_DP +
                (MAX_SOFTNESS_DP - BASE_SOFTNESS_DP) * angleRatio
            val intensity = SHADOW_INTENSITY_PEAK * sin(PI * progress)
            return CurlShadow(landing = landing, softnessDp = softness, intensity = intensity)
        }

        /** 平面点附加 z 分量：局部坐标小助手，避免顶点构造时重复排叉积。 */
        private fun CurlPoint.copyWithZ(z: Double): CurlPoint3D = CurlPoint3D(x, y, z)
    }

    /**
     * 求解输入快照（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param pageWidthDp 页面宽（dp），必须 > 0
     * @param pageHeightDp 页面高（dp），必须 > 0
     * @param anchor 卷起源角（页面矩形角点之一）
     * @param dragPoint 当前拖拽点（可越界，夹取到页面矩形内）
     * @param progress 翻页进度，闭区间 [0,1]；越界有限值夹取到端点
     * @param rows 网格轴向行数，必须 ≥ 1
     * @param cols 网格法向列数，必须 ≥ 1
     * @param pageThicknessDp 页厚（dp），必须 > 0；决定厚度带宽度
     * @param baseRadiusDp 基准卷曲半径（dp），必须 > 0；进度 0 时的半径
     * @param desiredAngleDeg 显式指定卷曲角（度）；null 时按进度 × [Contract.MAX_CURL_ANGLE_DEG]
     *   推算；越 [0,90] 落 Unsupported
     */
    data class CurlRequest(
        val pageWidthDp: Double,
        val pageHeightDp: Double,
        val anchor: CurlPoint,
        val dragPoint: CurlPoint,
        val progress: Double,
        val rows: Int,
        val cols: Int,
        val pageThicknessDp: Double,
        val baseRadiusDp: Double,
        val desiredAngleDeg: Double? = null,
    )

    /** 三维局部点：平面 (x,y) + 卷起高度 z；仅几何层内部传递，不上屏。 */
    data class CurlPoint3D(val x: Double, val y: Double, val z: Double)
}

/**
 * 翻角卷曲几何纯函数门面（归功能侧）：规则全部收口在
 * [PageCurlGeometryContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [PageCurlGeometryContract.CurlOutcome]，不裸写嵌套类型。
 */
object PageCurlGeometry : PageCurlGeometryContract {

    /** 求解门面：委托 [PageCurlGeometryContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        request: PageCurlGeometryContract.CurlRequest,
    ): PageCurlGeometryContract.CurlOutcome =
        PageCurlGeometryContract.Contract.resolve(request)
}
