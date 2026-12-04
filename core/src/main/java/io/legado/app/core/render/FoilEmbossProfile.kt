package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import io.legado.app.core.render.FoilEmbossProfileContract.BaseMaterial
import io.legado.app.core.render.FoilEmbossProfileContract.LightDirection
import io.legado.app.core.render.FoilEmbossProfileContract.ReliefForm

/**
 * 封面烫金压印光效内核契约（功能侧冻结项，规则收口在 core，纯 JVM 无绘制）。
 *
 * 本契约只做「烫金材质与压印明暗参数求解」：输入入射光平面方向、视角倾角、表面粗糙度、
 * 色偏调制系数、底材（暗底 / 绢底）、压印形态（凸起 / 凹陷）与扫光采样点数，输出烫金层
 * 镜面高光位置与强度、高光扩散半径、压印明暗分界与两侧增益、金箔在两种底材上的三通道
 * 色偏、扫光通过时的时间序列采样点；Compose / Canvas 着色、金箔贴图、法线贴图与实际
 * 帧采集归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W68 题签分工〕[BookPlateLayout]（W68 题签）管封面签框 / 脊签的版式几何：签框
 * 位置宽高、字号档位、作者 / 卷次行位、印章预留位；本件不算任何落格几何，只在给定一块
 * 已排好版的烫金面上推演材质反光与压印明暗，签框在哪、字多大归 W68，金箔怎么亮、压痕
 * 哪边明哪边暗归本件。
 *
 * 〔与 W48 扫光分工〕[GlowSweepContract]（W48 暖金扫光）管光效扫过的时序包络：触发
 * 类型、节流间隔、缓动曲线、扫光带轴向长度与呼吸辉光周期；本件不接管触发 / 节流 / 缓动，
 * 只出烫金层在扫光通过时逐拍的材质采样（高光位置推进、镜面强度包络、扩散半径），扫光
 * 事件何时起、何时止、节奏快慢由 W48 口径决定。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [FoilEmbossOutcome.InsufficientData]；
 * 光方向为零向量（无有效入射方向）落 [FoilEmbossOutcome.InsufficientData]；视角倾角
 * 越界、粗糙度越界、色偏系数为负、采样点数 ≤ 0、底材 / 压印形态未知落
 * [FoilEmbossOutcome.Unsupported]，带可读理由，不猜默认值、不就近截断、不抛运行时异常；
 * 粗糙度高到压印对比被抹平落 [FoilEmbossOutcome.Flattened]，仍回传可算的基础材质参数，
 * 不静默删除压印层。本函数纯：不读时钟、不读平台状态、不持有可变池、不分配绘制对象；
 * 同输入两次求解逐位相等。
 */
interface FoilEmbossProfileContract {

    /**
     * 压印形态：凸起（阳文）与凹陷（阴文）；两者明暗左右相反，合并成单一「压印」会把
     * 凹陷的受光侧判反，故分立两式。
     */
    enum class ReliefForm {
        /** 凸起阳文：迎光侧（左）亮、背光侧（右）暗，边缘有抬升高光。 */
        RAISED,

        /** 凹陷阴文：与凸起相反，背光侧（右）亮、迎光侧（左）暗，凹槽内侧收暗。 */
        RECESSED,
    }

    /**
     * 底材种类：金箔压在深色封皮上还是绢帛底上；两种底材对金箔的反衬与漫反射不同，
     * 色偏通道增益分表取值，不共用一套金色色值。
     */
    enum class BaseMaterial {
        /** 暗底：深色封皮衬托，金箔暖金加深、蓝通道压低，对比强。 */
        DARK_BACKING,

        /** 绢底：绢面漫反射柔化金箔，向中性暖收敛，对比弱、观感温润。 */
        SILK_BACKING,
    }

    /** 明暗侧方位：以封面自身左右为准，不随竖排 / 横排镜像翻转，镜像归接线层解释。 */
    enum class Side {
        /** 左侧（x 较小一侧）。 */ LEFT,

        /** 右侧（x 较大一侧）。 */ RIGHT,
    }

    /**
     * 入射光平面方向（纯二维向量，不绑定平台 Vector 类型）。
     *
     * @param x 平面投影横向分量；x < 0 表示光自左侧入射，x > 0 表示自右侧入射
     * @param y 平面投影纵向分量；y < 0 表示光自上方入射，y > 0 表示自下方入射
     */
    data class LightDirection(val x: Double, val y: Double)

    /**
     * 金箔三通道色偏增益（不可变纯数据；通道增益为乘数口径，供接线层与基色相乘）。
     *
     * @param red 红通道增益；闭区间 [0, 1]
     * @param green 绿通道增益；闭区间 [0, 1]
     * @param blue 蓝通道增益；闭区间 [0, 1]
     */
    data class TintShift(val red: Double, val green: Double, val blue: Double)

    /**
     * 烫金镜面材质快照（不可变；上层渲染层逐帧读取，拿不到内核可变状态）。
     *
     * @param specularPeak 镜面高光峰值强度，闭区间 [0, 1]；0 表示无镜面反射
     * @param highlightX 高光中心归一化横向位置，闭区间 [0, 1]；0.5 为水平居中
     * @param highlightY 高光中心归一化纵向位置，闭区间 [0, 1]；0.5 为垂直居中
     * @param spread 高光扩散半径（归一化口径）；随粗糙度增大而扩散，越小越聚成亮斑
     * @param roughness 回传的表面粗糙度，闭区间 [0, 1]；0 为镜面金箔，1 为哑金
     * @param base 底材种类；决定色偏分表
     * @param tint 金箔在该底材上的三通道色偏增益
     */
    data class FoilSurface(
        val specularPeak: Double,
        val highlightX: Double,
        val highlightY: Double,
        val spread: Double,
        val roughness: Double,
        val base: BaseMaterial,
        val tint: TintShift,
    )

    /**
     * 压印明暗分界快照（不可变；凸起 / 凹陷的左右明暗与分界位置）。
     *
     * @param form 压印形态（凸起 / 凹陷）
     * @param litSide 亮侧方位；凸起为左、凹陷反转为右
     * @param shadowSide 暗侧方位；与 [litSide] 相对
     * @param litRatio 亮侧受光增益，闭区间 [0, 1]；越高亮侧越抬亮
     * @param shadowRatio 暗侧压暗增益，闭区间 [0, 1]；越低暗侧越沉
     * @param boundaryX 明暗分界归一化横向位置，闭区间 [0, 1]；随入射光方向左右偏移
     */
    data class ReliefShadowing(
        val form: ReliefForm,
        val litSide: Side,
        val shadowSide: Side,
        val litRatio: Double,
        val shadowRatio: Double,
        val boundaryX: Double,
    )

    /**
     * 烫金材质 + 压印明暗合一的剖面快照（不可变）。
     *
     * @param surface 镜面材质与色偏
     * @param relief 压印明暗分界；压平态下两侧增益差归零
     */
    data class FoilProfile(val surface: FoilSurface, val relief: ReliefShadowing)

    /**
     * 扫光通过时的单拍材质采样点（不可变纯数据；core 不绑定帧时钟，进度由上层对齐 W48）。
     *
     * @param progress 扫光进度，闭区间 [0, 1]；0 = 扫光起点，1 = 扫光结束
     * @param highlightX 该拍高光中心归一化横向位置，闭区间 [0, 1]
     * @param highlightY 该拍高光中心归一化纵向位置，闭区间 [0, 1]
     * @param strength 该拍镜面强度，闭区间 [0, 1]；半正弦包络起 / 收为 0、中段达峰
     * @param spread 该拍高光扩散半径（归一化口径）；与材质快照同口径
     */
    data class SweepSample(
        val progress: Double,
        val highlightX: Double,
        val highlightY: Double,
        val strength: Double,
        val spread: Double,
    )

    /**
     * 烫金压印求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Profiled] 求解成功；[Flattened] 粗糙度高到压印对比被抹平；[Unsupported] 规格外
     * 输入 / 非法参数；[InsufficientData] 输入含非有限值或方向信息量不足。
     */
    sealed interface FoilEmbossOutcome {

        /**
         * 求解成功：材质参数与压印明暗落可达区间，[samples] 为扫光序列采样点。
         *
         * @param foil 烫金材质 + 压印剖面快照
         * @param samples 扫光时间序列采样点；点数等于入口采样点数，位置单调推进
         */
        data class Profiled(
            val foil: FoilProfile,
            val samples: List<SweepSample>,
        ) : FoilEmbossOutcome

        /**
         * 压印被抹平：粗糙度高于压平阈值，凸起 / 凹陷的明暗对比在观感上不可辨；仍回传
         * 可算的基础镜面材质（[foil] 非空），压印两侧增益差归零，上层据此关闭压印描边
         * 但不得把本态解释为烫金层不可用。
         *
         * @param foil 基础材质快照；压印对比已抹平
         * @param reason 抹平原因与阈值口径
         */
        data class Flattened(val foil: FoilProfile?, val reason: String) : FoilEmbossOutcome

        /** 不可受理：倾角 / 粗糙度 / 色偏系数 / 采样点数越界、底材或形态未知；[reason] 带数值与处置方向。 */
        data class Unsupported(val reason: String) : FoilEmbossOutcome

        /** 数据不足：输入含 NaN / ±Infinity，或光方向为零向量无有效入射方向；[reason] 说明缺哪一项。 */
        data class InsufficientData(val reason: String) : FoilEmbossOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 视角倾角下限（弧度）：−60°；超出即侧到压印几何不可按平面推演，落 Unsupported。 */
        const val MIN_VIEW_TILT_RAD: Double = -PI / 3.0

        /** 视角倾角上限（弧度）：+60°；与下限对称，越界不就近夹取到 ±60°。 */
        const val MAX_VIEW_TILT_RAD: Double = PI / 3.0

        /** 粗糙度下限：0.0 为镜面金箔；低于 0 属物理无意义，落 Unsupported。 */
        const val MIN_ROUGHNESS: Double = 0.0

        /** 粗糙度上限：1.0 为哑金；高于 1 超出材质模型口径，落 Unsupported。 */
        const val MAX_ROUGHNESS: Double = 1.0

        /** 色偏调制系数下限：0.0 表示不叠加额外色偏；负值会把通道增益反向压暗，落 Unsupported。 */
        const val MIN_TINT_COEFFICIENT: Double = 0.0

        /** 扫光采样点数下限：至少 1 拍；0 拍无法构成序列，落 Unsupported。 */
        const val MIN_SAMPLE_COUNT: Int = 1

        /** 压平粗糙度阈值：≥ 此值压印明暗对比被表面漫反射抹平，落 Flattened。 */
        const val FLATTEN_ROUGHNESS: Double = 0.85

        /** 镜面高光基准峰值：粗糙度 0、正面视角时的金箔镜面强度基调。 */
        const val SPECULAR_BASE_PEAK: Double = 0.92

        /** 视角衰减系数：侧视时镜面峰值按 cos(倾角) 衰减，越侧越弱；正面 cos(0)=1 不衰减。 */
        const val VIEW_ATTENUATION: Double = 1.0

        /** 粗糙度镜面损失：粗糙度每升高 1，镜面峰值被扣减的比例；哑金不聚镜面亮斑。 */
        const val MIRROR_ROUGHNESS_LOSS: Double = 0.55

        /** 高光扩散半径基线：粗糙度 0 时的聚光半径（归一化口径）。 */
        const val SPREAD_BASE: Double = 0.06

        /** 高光扩散半径增益：粗糙度每升高 1，扩散半径增大的量；越糙高光越散。 */
        const val SPREAD_GAIN: Double = 0.22

        /** 高光位置随视角偏移的增益：偏移量 = sin(倾角) × 方向分量 × 本系数。 */
        const val HIGHLIGHT_SHIFT_GAIN: Double = 0.25

        /** 明暗分界随入射方向偏移的增益：分界 x = 0.5 + 光向 x 分量 × 本系数。 */
        const val BOUNDARY_SHIFT_GAIN: Double = 0.12

        /** 亮侧受光增益（基准）：凸起 / 凹陷亮侧的抬亮幅度，闭区间上沿。 */
        const val LIT_SIDE_GAIN: Double = 0.85

        /** 暗侧压暗增益（基准）：背光侧保留的底光幅度，越低暗侧越沉。 */
        const val SHADOW_SIDE_GAIN: Double = 0.25

        /** 压平态两侧增益：抹平后亮暗两侧取同一中性值，对比差归零。 */
        const val FLATTENED_SIDE_GAIN: Double = 0.5

        /** 色偏调制强度：色偏系数叠加到基准通道增益上的缩放比例，防系数过大冲出 [0,1]。 */
        const val TINT_MODULATION: Double = 0.35

        /** 暗底金箔基准三通道增益：暖金加深、蓝通道压低，强对比衬在深色封皮上。 */
        private val DARK_TINT: TintShift = TintShift(red = 1.08, green = 1.00, blue = 0.72)

        /** 绢底金箔基准三通道增益：低对比向中性暖收敛，绢面漫反射柔化金箔。 */
        private val SILK_TINT: TintShift = TintShift(red = 1.02, green = 0.99, blue = 0.90)

        /**
         * 求解烫金材质与压印明暗参数。
         *
         * 校验顺序：非有限闸 → 底材 / 形态未知闸 → 零向量闸 → 倾角闸 → 粗糙度闸 →
         * 色偏系数闸 → 采样点数闸 → 压平闸；任一不合法直接返回对应边界态，不猜默认参数。
         *
         * @param light 入射光平面方向；零向量落 [FoilEmbossOutcome.InsufficientData]
         * @param viewTiltRad 视角倾角（弧度）；闭区间 [−60°, +60°]，越界落 Unsupported
         * @param roughness 表面粗糙度，闭区间 [0, 1]；越界落 Unsupported
         * @param tintCoefficient 色偏调制系数，须 ≥ 0；为负落 Unsupported
         * @param base 底材种类；null 表示未知，落 Unsupported
         * @param relief 压印形态；null 表示未知，落 Unsupported
         * @param sampleCount 扫光序列采样点数；≤ 0 落 Unsupported
         */
        fun profile(
            light: LightDirection,
            viewTiltRad: Double,
            roughness: Double,
            tintCoefficient: Double,
            base: BaseMaterial?,
            relief: ReliefForm?,
            sampleCount: Int,
        ): FoilEmbossOutcome {
            // ① 非有限闸：NaN / ±Infinity 参与几何与反射推演无意义，先于一切数值比较拦截。
            if (!light.x.isFinite() || !light.y.isFinite() ||
                !viewTiltRad.isFinite() || !roughness.isFinite() || !tintCoefficient.isFinite()
            ) {
                return FoilEmbossOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：光向 ${light.x},${light.y} " +
                        "倾角 $viewTiltRad 粗糙度 $roughness 色偏系数 $tintCoefficient；" +
                        "须上层补有效数值后重算",
                )
            }
            if (base == null) {
                return FoilEmbossOutcome.Unsupported(
                    "底材未知：null；不猜暗底 / 绢底兜底，须上层显式传入底材枚举",
                )
            }
            if (relief == null) {
                return FoilEmbossOutcome.Unsupported(
                    "压印形态未知：null；不就近取凸起兜底，须上层显式传入凸起 / 凹陷枚举",
                )
            }
            // ② 零向量闸：方向长度为 0 时归一化会除零，且无入射方向可推高光偏移，按数据不足处理。
            val lightLen = sqrt(light.x * light.x + light.y * light.y)
            if (lightLen == 0.0) {
                return FoilEmbossOutcome.InsufficientData(
                    "入射光方向为零向量：(${light.x}, ${light.y})；无有效入射方向，" +
                        "高光偏移与明暗分界无从推演，须上层回传非零方向后重算",
                )
            }
            if (viewTiltRad < MIN_VIEW_TILT_RAD || viewTiltRad > MAX_VIEW_TILT_RAD) {
                return FoilEmbossOutcome.Unsupported(
                    "视角倾角越界：$viewTiltRad rad（须 ∈ [${MIN_VIEW_TILT_RAD}, " +
                        "${MAX_VIEW_TILT_RAD}]，即 ±60°）；不就近夹取到端点",
                )
            }
            if (roughness < MIN_ROUGHNESS || roughness > MAX_ROUGHNESS) {
                return FoilEmbossOutcome.Unsupported(
                    "粗糙度越界：$roughness（须 ∈ [0, 1]）；负值 / 超 1 超出材质模型口径，不夹取",
                )
            }
            if (tintCoefficient < MIN_TINT_COEFFICIENT) {
                return FoilEmbossOutcome.Unsupported(
                    "色偏系数为负：$tintCoefficient（须 ≥ 0）；负系数会反向压暗通道，不按 0 兜底",
                )
            }
            if (sampleCount < MIN_SAMPLE_COUNT) {
                return FoilEmbossOutcome.Unsupported(
                    "采样点数为 $sampleCount（须 ≥ $MIN_SAMPLE_COUNT）；0 拍无法构成扫光序列，" +
                        "不静默按单点兜底",
                )
            }

            // 方向归一化：平面投影单位向量，供高光与分界偏移按方向分量取用。
            val lx = light.x / lightLen
            val ly = light.y / lightLen

            val flattened = roughness >= FLATTEN_ROUGHNESS
            val foil = buildFoil(lx, ly, viewTiltRad, roughness, tintCoefficient, base, relief, flattened)
            val samples = buildSamples(foil.surface, sampleCount)

            return if (flattened) {
                FoilEmbossOutcome.Flattened(
                    foil = foil,
                    reason = "粗糙度 $roughness ≥ 压平阈值 $FLATTEN_ROUGHNESS，表面漫反射抹平" +
                        "凸起 / 凹陷明暗对比；压印两侧增益差归零，基础镜面材质仍回传",
                )
            } else {
                FoilEmbossOutcome.Profiled(foil = foil, samples = samples)
            }
        }

        /** 组装材质 + 压印剖面；压平态两侧增益取同一中性值，对比差归零。 */
        private fun buildFoil(
            lx: Double,
            ly: Double,
            viewTiltRad: Double,
            roughness: Double,
            tintCoefficient: Double,
            base: BaseMaterial,
            relief: ReliefForm,
            flattened: Boolean,
        ): FoilProfile {
            // 镜面峰值：正面 cos(0)=1 不衰减，侧视按 cos 衰减；粗糙度越高镜面聚光损失越大。
            val viewFactor = cos(viewTiltRad) * VIEW_ATTENUATION
            val peak = (SPECULAR_BASE_PEAK * viewFactor * (1.0 - roughness * MIRROR_ROUGHNESS_LOSS))
                .coerceIn(0.0, 1.0)

            // 高光位置：正面居中；侧视沿光向单位分量偏移，偏移随 sin(倾角) 增大，夹回 [0,1]。
            val shift = sin(viewTiltRad) * HIGHLIGHT_SHIFT_GAIN
            val highlightX = (0.5 + lx * shift).coerceIn(0.0, 1.0)
            val highlightY = (0.5 + ly * shift).coerceIn(0.0, 1.0)

            // 扩散半径：基线 + 粗糙度增益；越糙高光越散，峰值随之摊薄。
            val spread = (SPREAD_BASE + roughness * SPREAD_GAIN).coerceIn(0.0, 1.0)

            val tint = applyTint(base, tintCoefficient)
            val shadowing = buildRelief(relief, lx, roughness, flattened)

            return FoilProfile(
                surface = FoilSurface(
                    specularPeak = peak,
                    highlightX = highlightX,
                    highlightY = highlightY,
                    spread = spread,
                    roughness = roughness,
                    base = base,
                    tint = tint,
                ),
                relief = shadowing,
            )
        }

        /** 压印明暗：凸起左亮右暗、凹陷反转为右亮左暗；压平态两侧取中性同值。 */
        private fun buildRelief(
            relief: ReliefForm,
            lx: Double,
            roughness: Double,
            flattened: Boolean,
        ): ReliefShadowing {
            val litSide: Side
            val shadowSide: Side
            when (relief) {
                ReliefForm.RAISED -> {
                    // 凸起阳文：抬升面迎光一侧（左）亮，背光侧（右）沉。
                    litSide = Side.LEFT
                    shadowSide = Side.RIGHT
                }
                ReliefForm.RECESSED -> {
                    // 凹陷阴文：与凸起相反，凹槽背光侧（右）反亮亮，迎光侧（左）收暗。
                    litSide = Side.RIGHT
                    shadowSide = Side.LEFT
                }
            }
            // 粗糙度升高压暗对比；压平态直接取中性同值，亮暗差为 0。
            val contrast = (1.0 - roughness).coerceIn(0.0, 1.0)
            val litRatio: Double
            val shadowRatio: Double
            if (flattened) {
                litRatio = FLATTENED_SIDE_GAIN
                shadowRatio = FLATTENED_SIDE_GAIN
            } else {
                litRatio = (FLATTENED_SIDE_GAIN + (LIT_SIDE_GAIN - FLATTENED_SIDE_GAIN) * contrast)
                    .coerceIn(0.0, 1.0)
                shadowRatio = (FLATTENED_SIDE_GAIN - (FLATTENED_SIDE_GAIN - SHADOW_SIDE_GAIN) * contrast)
                    .coerceIn(0.0, 1.0)
            }
            val boundaryX = (0.5 + lx * BOUNDARY_SHIFT_GAIN).coerceIn(0.0, 1.0)
            return ReliefShadowing(
                form = relief,
                litSide = litSide,
                shadowSide = shadowSide,
                litRatio = litRatio,
                shadowRatio = shadowRatio,
                boundaryX = boundaryX,
            )
        }

        /** 底材分表取基准色偏，再按色偏系数调制；通道增益夹回 [0,1]，防冲出色域。 */
        private fun applyTint(base: BaseMaterial, tintCoefficient: Double): TintShift {
            val baseTint = when (base) {
                BaseMaterial.DARK_BACKING -> DARK_TINT
                BaseMaterial.SILK_BACKING -> SILK_TINT
            }
            val modulation = 1.0 + tintCoefficient * TINT_MODULATION
            return TintShift(
                red = (baseTint.red * modulation).coerceIn(0.0, 1.0),
                green = (baseTint.green * modulation).coerceIn(0.0, 1.0),
                blue = (baseTint.blue * modulation).coerceIn(0.0, 1.0),
            )
        }

        /**
         * 扫光序列：n 拍线性进度 0 → 1，高光沿横向单调推进，强度走半正弦包络
         * （起 / 收为 0、中段达峰）；单点序列进度取 0.5，退化为单拍材质采样。
         */
        private fun buildSamples(surface: FoilSurface, sampleCount: Int): List<SweepSample> =
            List(sampleCount) { i ->
                val progress = if (sampleCount == 1) 0.5 else i.toDouble() / (sampleCount - 1)
                // 高光横向随进度从左缘推到右缘；纵向保持材质快照高度，不做上下扫动。
                val highlightX = progress.coerceIn(0.0, 1.0)
                val highlightY = surface.highlightY
                val strength = (surface.specularPeak * sin(PI * progress)).coerceIn(0.0, 1.0)
                SweepSample(
                    progress = progress,
                    highlightX = highlightX,
                    highlightY = highlightY,
                    strength = strength,
                    spread = surface.spread,
                )
            }
    }
}

/**
 * 烫金压印光效纯函数门面（归功能侧）：规则全部收口在
 * [FoilEmbossProfileContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [FoilEmbossProfileContract.FoilEmbossOutcome]，不裸写嵌套类型。
 */
object FoilEmbossProfile : FoilEmbossProfileContract {

    /** 求解门面：委托 [FoilEmbossProfileContract.Contract.profile]，纯函数无附加状态。 */
    fun profile(
        light: FoilEmbossProfileContract.LightDirection,
        viewTiltRad: Double,
        roughness: Double,
        tintCoefficient: Double,
        base: FoilEmbossProfileContract.BaseMaterial?,
        relief: FoilEmbossProfileContract.ReliefForm?,
        sampleCount: Int,
    ): FoilEmbossProfileContract.FoilEmbossOutcome =
        FoilEmbossProfileContract.Contract.profile(
            light,
            viewTiltRad,
            roughness,
            tintCoefficient,
            base,
            relief,
            sampleCount,
        )
}
