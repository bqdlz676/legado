package io.legado.app.contrast.craft

/**
 * 可折叠物料规格表。
 *
 * 每一行的阈值 / 常量均可回源到 origin/main 上对应 Host 文件的具体行；
 * 注释格式：出处：<host 文件>:<行号>。
 * 折不动的物料（自定义迁移 / 异态状态机）不进本表，列入 W1-自检.md 白名单候选。
 */
object CraftSpecs {

    /**
     * 茜素红。
     * 出处：core/src/main/java/io/legado/app/core/host/inkalizarin/InkalizarinHost.kt
     * 区间 [0,1]：L28-L29；泛紫闸门 0.75：L30；权重 0.65/0.35：L128；
     * 标记裁决序（泛紫先于钳制）：L139-L143；四态迁移：L132-L137；
     * 计数口径 events/clamped/purpling/idempotent：InkalizarinStats.kt L14-L18；
     * Failed 后不拒收、第二参数未设也不拒收：Host L41-L48（无守卫分支）。
     */
    val Alizarin: CraftSpec = CraftSpec(
        material = "inkalizarin",
        primary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Identity, weight = 0.65f,
        ),
        secondary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Identity, weight = 0.35f,
        ),
        gateSource = CraftGateSource.ParamB,
        checkB = CraftGateCheck(threshold = 0.75f, cmp = CraftCmp.GT),
        markOrder = CraftMarkOrder.FlagFirst,
        idempotentCompare = CraftIdempotentCompare.Clamped,
        rejectAfterFailed = false,
        rejectSecondBeforeFirst = false,
        idempotentEarlyReturn = false,
    )

    /**
     * 锑黄墨。
     * 出处：core/src/main/java/io/legado/app/core/host/inkantimony/InkantimonyHost.kt
     * 矿粉区间 [1,80]：L28-L31；温度区间 [200,1100]：L34-L37；析出闸门 900℃：L43；
     * 折算公式（反向跨度 /79 ×0.5 + 温度/1100 ×0.5）：L177；
     * 标记裁决序（钳制先于析出）：L127-L131；Failed 拒收：L99-L101；
     * 未设矿粉拒收温度事件：L142-L144；温度为整型：Model L41；
     * 计数口径 eventTotal/rejected/failed/clamped/exuded/idempotent/success：InkantimonyStats.kt L15-L21。
     */
    val Antimony: CraftSpec = CraftSpec(
        material = "inkantimony",
        primary = CraftParamSpec(
            min = 1f, max = 80f, norm = CraftNorm.InverseSpan, weight = 0.5f, spread = 79f,
        ),
        secondary = CraftParamSpec(
            min = 200f, max = 1100f, norm = CraftNorm.Ratio, weight = 0.5f,
            base = 1100f, isInteger = true,
        ),
        gateSource = CraftGateSource.ParamB,
        checkB = CraftGateCheck(threshold = 900f, cmp = CraftCmp.GT),
        markOrder = CraftMarkOrder.ClampedFirst,
        idempotentCompare = CraftIdempotentCompare.Clamped,
        rejectAfterFailed = true,
        rejectSecondBeforeFirst = true,
        finiteCheckPrimary = true,
        finiteCheckSecondary = false,
        primaryKnownBeforeIdempotent = false,
        requireBothKnownForIdempotent = false,
    )

    /**
     * 墨杏。
     * 出处：core/src/main/java/io/legado/app/core/host/inkapricot/InkapricotHost.kt
     * 果数区间 [1,12]：L28-L31；墨密区间 [0,1]：L34-L37；理想值 5：L40；离差跨度 7：L43；
     * 权重 0.6/0.4：L46-L49；堆叠闸门 0.85：L58；
     * 标记裁决序（钳制先于堆叠）：L141-L153；Failed 拒收：L120-L122；
     * 未设果数拒收墨密事件：L164-L166；果数为整型：Model L36；墨密非有限检查：L167-L169；
     * 计数口径 eventTotal/rejected/clamped/piled/idempotent/success：InkapricotStats.kt L13-L18。
     */
    val Apricot: CraftSpec = CraftSpec(
        material = "inkapricot",
        primary = CraftParamSpec(
            min = 1f, max = 12f, norm = CraftNorm.IdealGap, weight = 0.6f,
            ideal = 5f, spread = 7f, isInteger = true,
        ),
        secondary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Complement, weight = 0.4f,
        ),
        gateSource = CraftGateSource.ParamB,
        checkB = CraftGateCheck(threshold = 0.85f, cmp = CraftCmp.GT),
        markOrder = CraftMarkOrder.ClampedFirst,
        idempotentCompare = CraftIdempotentCompare.Raw,
        rejectAfterFailed = true,
        rejectSecondBeforeFirst = true,
        finiteCheckPrimary = false,
        finiteCheckSecondary = true,
        primaryKnownBeforeIdempotent = true,
        flagCountWhenClamped = false,
        idempotentRequiresSecondaryUnclamped = true,
        resyncSecondaryRawOnPrimarySuccess = true,
    )

    /**
     * 墨灰。
     * 出处：core/src/main/java/io/legado/app/core/host/inkashen/InkashenHost.kt
     * 覆盖比区间 [0,1]：L27-L30；冷度区间 [0,1]：L33-L36；权重 0.5/0.5：L39-L42；
     * 死灰闸门（读指标值）0.85：L51、L200；跃迁触发口径：L199-L206；
     * 标记裁决序（钳制先于死灰）：L136-L147；Failed 拒收：L113-L115；
     * 未设覆盖比拒收冷度事件：L158-L160；覆盖比非有限检查：L116-L118；
     * 计数口径 eventTotal/rejected/clamped/deadGray/idempotent/success：InkashenStats.kt L13-L18。
     */
    val Ashen: CraftSpec = CraftSpec(
        material = "inkashen",
        primary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Identity, weight = 0.5f,
        ),
        secondary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Identity, weight = 0.5f,
        ),
        gateSource = CraftGateSource.Metric,
        checkA = CraftGateCheck(threshold = 0.85f, cmp = CraftCmp.GT),
        markOrder = CraftMarkOrder.ClampedFirst,
        trigger = CraftTrigger.Edge,
        idempotentCompare = CraftIdempotentCompare.Raw,
        rejectAfterFailed = true,
        rejectSecondBeforeFirst = true,
        finiteCheckPrimary = true,
        finiteCheckSecondary = false,
        primaryKnownBeforeIdempotent = true,
    )

    /**
     * 地沥青。
     * 出处：core/src/main/java/io/legado/app/core/host/inkasphalt/InkasphaltHost.kt
     * 纯度区间 [0,1]：L27-L30；纯度权重 0.7：L33；目数区间 [80,600]：L36-L39；
     * 目数基准 600：L42；目数权重 0.3：L45；起霜闸门 0.9：L54；
     * 标记裁决序（钳制先于起霜）：L143-L155；Failed 拒收：L119-L121；
     * 未设纯度拒收目数事件：L166-L168；起霜计数只落纯度侧：L184-L185；
     * 纯度非有限检查：L122-L124；目数为整型：Model L16；
     * 计数口径 eventTotal/rejected/clamped/bloom/idempotent/success：InkasphaltStats.kt L13-L18。
     */
    val Asphalt: CraftSpec = CraftSpec(
        material = "inkasphalt",
        primary = CraftParamSpec(
            min = 0f, max = 1f, norm = CraftNorm.Identity, weight = 0.7f,
        ),
        secondary = CraftParamSpec(
            min = 80f, max = 600f, norm = CraftNorm.Ratio, weight = 0.3f,
            base = 600f, isInteger = true,
        ),
        gateSource = CraftGateSource.ParamA,
        checkA = CraftGateCheck(threshold = 0.9f, cmp = CraftCmp.GT),
        markOrder = CraftMarkOrder.ClampedFirst,
        countSide = CraftCountSide.PrimaryOnly,
        idempotentCompare = CraftIdempotentCompare.Raw,
        rejectAfterFailed = true,
        rejectSecondBeforeFirst = true,
        finiteCheckPrimary = true,
        finiteCheckSecondary = false,
        primaryKnownBeforeIdempotent = true,
        flagCountWhenClamped = false,
        // 地沥青 onSetPurity 同样带墨杏式小口径：rawMesh == mesh 才算幂等、成功后 rawMesh = mesh。
        idempotentRequiresSecondaryUnclamped = true,
        resyncSecondaryRawOnPrimarySuccess = true,
        // 旧机 mesh 初值与 Reset 后都是 MESH_MIN=80（L36/L85/L206）。
        defaultSecondary = 80f,
    )

    /**
     * 石青墨（v1）。
     * 出处：core/src/main/java/io/legado/app/core/host/inkazurite/InkazuriteHost.kt
     * 粉重区间 [0,80]：L21-L24；粉重基准 80：L27；漂洗区间 [0,9]：L30-L33；
     * 漂洗基准 9：L36；权重 0.5/0.5：L39-L42；返碱双闸门：粉重 >40（L51）且漂洗 ≤2（L54）；
     * 标记裁决序（钳制先于返碱）：L179-L191；Failed 拒收：L119-L121；
     * 未设粉重拒收漂洗事件：L160-L162；返碱计数只落漂洗侧：L141-L142；
     * 粉重非有限检查：L122-L124；漂洗为整型：Model L16；
     * 计数口径 eventTotal/rejected/clamped/efflorescent/idempotent/success：InkazuriteStats.kt L13-L18。
     */
    val Azurite: CraftSpec = CraftSpec(
        material = "inkazurite",
        primary = CraftParamSpec(
            min = 0f, max = 80f, norm = CraftNorm.Ratio, weight = 0.5f, base = 80f,
        ),
        secondary = CraftParamSpec(
            min = 0f, max = 9f, norm = CraftNorm.Ratio, weight = 0.5f,
            base = 9f, isInteger = true,
        ),
        gateSource = CraftGateSource.ParamB,
        checkA = CraftGateCheck(threshold = 40f, cmp = CraftCmp.GT),
        checkB = CraftGateCheck(threshold = 2f, cmp = CraftCmp.LE),
        markOrder = CraftMarkOrder.ClampedFirst,
        countSide = CraftCountSide.SecondaryOnly,
        idempotentCompare = CraftIdempotentCompare.Raw,
        rejectAfterFailed = true,
        rejectSecondBeforeFirst = true,
        finiteCheckPrimary = true,
        finiteCheckSecondary = false,
        primaryKnownBeforeIdempotent = true,
        flagCountWhenClamped = false,
        gateRequiresSecondaryKnown = true,
    )

    /** 本表收录的全部可折叠规格。 */
    val all: List<CraftSpec> = listOf(Alizarin, Antimony, Apricot, Ashen, Asphalt, Azurite)
}
