# A 段验收卡（V 卡 · git 事实自动生成，禁手改）

> 由 `data_scripts/gen-acceptance-cards.py` 从 `docs/台账-写码期质量债.md` 的 commit 反查真实改动生成；
> 手改会被下次重写覆盖。旧手写版 `docs/验收卡.md` 保留作历史留档，不作依据。
> B 段验收代理的用法：先按本单卡号定位本卡 → 只读卡上的文件域 → 逐条核判据 → 在证据槽写 `文件:行号` 或 CI run id。
> 卡片失效判定：路径不存在、@Test 少于卡上数、出现 android/ui 反向依赖，任一即本卡判不过。

统计：49 张卡（台账 49 行，0 行无有效 commit 跳过）

## V-W02 ｜ 配对写码：写码-campaign-DEFEND失守（W02）

- 卡号：`V-W02`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`05157904`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/DefendHoldContract.kt`（271 行；符号 DefendHoldContract@27、DefendHoldAdvisor@258）
  - `core/src/test/java/io/legado/app/core/campaign/DefendHoldContractTest.kt`（216 行；12 个 @Test）
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（7）：DefendSnapshot / Holding / Withdrawn / Routed / TimeoutUnencircled / Unspecified / DefendHoldAdvisor
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 12
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `05157904` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W06 ｜ 配对写码：写码-bubble-同场与出场（W06）

- 卡号：`V-W06`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`3872ebdf`
- 域：`help/bubble`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/bubble/AppearIndexProvider.kt`（225 行；符号 AppearIndexProvider@25、AppearIndexResult@200）
  - `app/src/main/java/io/legado/app/help/bubble/CoPresenceProvider.kt`（220 行；符号 CoPresenceProvider@23、CoPresenceResult@194、CoPresentPerson@215）
  - `app/src/test/java/io/legado/app/help/bubble/AppearIndexProviderTest.kt`（197 行；7 个 @Test）
  - `app/src/test/java/io/legado/app/help/bubble/CoPresenceProviderTest.kt`（156 行；6 个 @Test）
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（13）：AppearIndexProvider / Hit / BookNotIndexed / PositionMissing / AmbiguousCrossBook / UnknownPerson / CoPresenceProvider / Hit / Ambiguous / InsufficientRoster / EmptyRoster / UnknownPerson / CoPresentPerson
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 13
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `3872ebdf` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W07 ｜ 配对写码：写码-bubble-常见词前缀（W07）

- 卡号：`V-W07`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5b46d7af`
- 域：`help/bubble`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/bubble/CommonPrefixProvider.kt`（223 行；符号 CommonPrefixProvider@19、PrefixEntry@149、DeicticPrefix@161、NotFoundReason@164）
  - `app/src/test/java/io/legado/app/help/bubble/CommonPrefixProviderTest.kt`（167 行；10 个 @Test）
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（6）：PrefixEntry / DeicticPrefix / Matched / Ambiguous / NotFound / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 10
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5b46d7af` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W08 ｜ 配对写码：写码-名物库十七类（W08）

- 卡号：`V-W08`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5b46d7af`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/ArtifactTaxonomy.kt`（472 行；符号 ArtifactTaxonomy@39、CategoryAssignment@279、MatchVia@432、TaxonomyLookup@435）
  - `app/src/main/java/io/legado/app/help/bubble/CommonPrefixProvider.kt`（223 行；符号 CommonPrefixProvider@19、PrefixEntry@149、DeicticPrefix@161、NotFoundReason@164）
  - `app/src/test/java/io/legado/app/help/artifact/ArtifactTaxonomyTest.kt`（171 行；13 个 @Test）
  - `app/src/test/java/io/legado/app/help/bubble/CommonPrefixProviderTest.kt`（167 行；10 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：4 个
- 结果态候选（14）：ArtifactTaxonomy / Mapped / Split / OutOfScope / Extension / Unmapped / Hit / Ambiguous / PrefixEntry / DeicticPrefix / Matched / Ambiguous / NotFound / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 23
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5b46d7af` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W23 ｜ 配对写码：W23 卡片模型归一

- 卡号：`V-W23`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`c26caf89`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt`（377 行；符号 CitationField@27、ArtifactCitation@54、ArtifactCitationSource@68、ArtifactCitationLibrary@76）
  - `core/src/main/java/io/legado/app/core/compute/ChapterSplitContract.kt`（372 行；符号 ChapterSplitContract@22）
  - `app/src/test/java/io/legado/app/help/artifact/ArtifactCitationCheckTest.kt`（197 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/compute/ChapterSplitContractTest.kt`（187 行；14 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：4 个
- 结果态候选（14）：CitationField / ArtifactCitation / ArtifactCitationSource / ArtifactCitationLibrary / CitationDiff / Verified / Mismatch / MissingField / ChapterEntry / SplitProbe / Keep / MergeInto / SplitAt / Unresolvable
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 29
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `c26caf89` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W25 ｜ 配对写码：W25 出处校验

- 卡号：`V-W25`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`ee435a7d`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/RelationForceLayout.kt`（373 行；符号 RelationForceLayout@25、RelationNodeInput@247、RelationEdgeInput@254、RelationPoint@260）
  - `core/src/test/java/io/legado/app/core/globe/RelationForceLayoutTest.kt`（238 行；14 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（8）：RelationNodeInput / RelationEdgeInput / RelationPoint / RelationFrame / RelationForceConfig / Converged / StepLimit / Degraded
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 14
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `ee435a7d` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W26 ｜ 配对写码：W26 章节切分归并

- 卡号：`V-W26`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`ee435a7d`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/RelationForceLayout.kt`（373 行；符号 RelationForceLayout@25、RelationNodeInput@247、RelationEdgeInput@254、RelationPoint@260）
  - `core/src/test/java/io/legado/app/core/globe/RelationForceLayoutTest.kt`（238 行；14 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（8）：RelationNodeInput / RelationEdgeInput / RelationPoint / RelationFrame / RelationForceConfig / Converged / StepLimit / Degraded
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 14
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `ee435a7d` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W16 ｜ 配对写码：W16 力导向布局

- 卡号：`V-W16`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`ee435a7d`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/RelationForceLayout.kt`（373 行；符号 RelationForceLayout@25、RelationNodeInput@247、RelationEdgeInput@254、RelationPoint@260）
  - `core/src/test/java/io/legado/app/core/globe/RelationForceLayoutTest.kt`（238 行；14 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（8）：RelationNodeInput / RelationEdgeInput / RelationPoint / RelationFrame / RelationForceConfig / Converged / StepLimit / Degraded
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 14
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `ee435a7d` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W21 ｜ 配对写码：W21 翻章预取决策

- 卡号：`V-W21`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`04cf5db7`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/ChapterPrefetchPolicy.kt`（247 行；符号 ChapterPrefetchPolicy@20）
  - `core/src/test/java/io/legado/app/core/compute/ChapterPrefetchPolicyTest.kt`（182 行；16 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：2 个
- 结果态候选（7）：NetworkSnapshot / PrefetchInput / PrefetchNext / PrefetchAfter / Skip / InsufficientData / VerdictGate
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `04cf5db7` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W28 ｜ 配对写码：W28 地形隆起高度场

- 卡号：`V-W28`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5a29c7e9`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LineBreakPolicy.kt`（511 行；符号 LineBreakPolicy@19、LineSlice@453、SqueezeKind@460、SqueezeRecord@475）
  - `core/src/main/java/io/legado/app/core/globe/TerrainElevationField.kt`（415 行；符号 ReliefPeak@38、TerrainSample@48、FieldBuildResult@78、DisplacementResult@95）
  - `core/src/main/java/io/legado/app/core/host/interact/CardInteractionContract.kt`（423 行；符号 CardInteractionContract@27）
  - `core/src/main/java/io/legado/app/core/render/FrostedGlassContract.kt`（375 行；符号 FrostedGlassContract@30、FrostedGlassResolver@353）
  - `core/src/main/java/io/legado/app/core/render/InkBurstParticleSystem.kt`（431 行；符号 InkBurstParticleSystem@30、InkBurstSpec@303、InkBurstConfig@322、EvictionPolicy@350）
  - `core/src/test/java/io/legado/app/core/compute/LineBreakPolicyTest.kt`（184 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/globe/TerrainElevationFieldTest.kt`（274 行；16 个 @Test）
  - `core/src/test/java/io/legado/app/core/host/interact/CardInteractionContractTest.kt`（305 行；19 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/FrostedGlassContractTest.kt`（199 行；14 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/InkBurstParticleSystemTest.kt`（240 行；15 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：10 个
- 结果态候选（39）：Unit / Fitted / Unbreakable / LineSlice / SqueezeRecord / Broken / Squeezed / InsufficientData / ReliefPeak / Sampled / OutOfBounds / EmptyField / InsufficientData / Built / Ok / InteractionSnapshot / Tap / LongPress / Expand / Collapse / DragStart / DragEnd / Cancel / RgbaColor / WarmGlow / FrostedParams / Resolved / Clamped / Unsupported / InsufficientData / TierProfile / InkBurstParticleSystem / Particle / InkBurstSpec / InkBurstConfig / ParticleSnapshot / InkBurstSnapshot / Advanced / Saturated
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 79
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5a29c7e9` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W29 ｜ 配对写码：W29 横排断行禁则

- 卡号：`V-W29`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5a29c7e9`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LineBreakPolicy.kt`（511 行；符号 LineBreakPolicy@19、LineSlice@453、SqueezeKind@460、SqueezeRecord@475）
  - `core/src/main/java/io/legado/app/core/globe/TerrainElevationField.kt`（415 行；符号 ReliefPeak@38、TerrainSample@48、FieldBuildResult@78、DisplacementResult@95）
  - `core/src/main/java/io/legado/app/core/host/interact/CardInteractionContract.kt`（423 行；符号 CardInteractionContract@27）
  - `core/src/main/java/io/legado/app/core/render/FrostedGlassContract.kt`（375 行；符号 FrostedGlassContract@30、FrostedGlassResolver@353）
  - `core/src/main/java/io/legado/app/core/render/InkBurstParticleSystem.kt`（431 行；符号 InkBurstParticleSystem@30、InkBurstSpec@303、InkBurstConfig@322、EvictionPolicy@350）
  - `core/src/test/java/io/legado/app/core/compute/LineBreakPolicyTest.kt`（184 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/globe/TerrainElevationFieldTest.kt`（274 行；16 个 @Test）
  - `core/src/test/java/io/legado/app/core/host/interact/CardInteractionContractTest.kt`（305 行；19 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/FrostedGlassContractTest.kt`（199 行；14 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/InkBurstParticleSystemTest.kt`（240 行；15 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：10 个
- 结果态候选（39）：Unit / Fitted / Unbreakable / LineSlice / SqueezeRecord / Broken / Squeezed / InsufficientData / ReliefPeak / Sampled / OutOfBounds / EmptyField / InsufficientData / Built / Ok / InteractionSnapshot / Tap / LongPress / Expand / Collapse / DragStart / DragEnd / Cancel / RgbaColor / WarmGlow / FrostedParams / Resolved / Clamped / Unsupported / InsufficientData / TierProfile / InkBurstParticleSystem / Particle / InkBurstSpec / InkBurstConfig / ParticleSnapshot / InkBurstSnapshot / Advanced / Saturated
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 79
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5a29c7e9` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W31 ｜ 配对写码：W31 磨砂层合成

- 卡号：`V-W31`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5a29c7e9`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LineBreakPolicy.kt`（511 行；符号 LineBreakPolicy@19、LineSlice@453、SqueezeKind@460、SqueezeRecord@475）
  - `core/src/main/java/io/legado/app/core/globe/TerrainElevationField.kt`（415 行；符号 ReliefPeak@38、TerrainSample@48、FieldBuildResult@78、DisplacementResult@95）
  - `core/src/main/java/io/legado/app/core/host/interact/CardInteractionContract.kt`（423 行；符号 CardInteractionContract@27）
  - `core/src/main/java/io/legado/app/core/render/FrostedGlassContract.kt`（375 行；符号 FrostedGlassContract@30、FrostedGlassResolver@353）
  - `core/src/main/java/io/legado/app/core/render/InkBurstParticleSystem.kt`（431 行；符号 InkBurstParticleSystem@30、InkBurstSpec@303、InkBurstConfig@322、EvictionPolicy@350）
  - `core/src/test/java/io/legado/app/core/compute/LineBreakPolicyTest.kt`（184 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/globe/TerrainElevationFieldTest.kt`（274 行；16 个 @Test）
  - `core/src/test/java/io/legado/app/core/host/interact/CardInteractionContractTest.kt`（305 行；19 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/FrostedGlassContractTest.kt`（199 行；14 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/InkBurstParticleSystemTest.kt`（240 行；15 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：10 个
- 结果态候选（39）：Unit / Fitted / Unbreakable / LineSlice / SqueezeRecord / Broken / Squeezed / InsufficientData / ReliefPeak / Sampled / OutOfBounds / EmptyField / InsufficientData / Built / Ok / InteractionSnapshot / Tap / LongPress / Expand / Collapse / DragStart / DragEnd / Cancel / RgbaColor / WarmGlow / FrostedParams / Resolved / Clamped / Unsupported / InsufficientData / TierProfile / InkBurstParticleSystem / Particle / InkBurstSpec / InkBurstConfig / ParticleSnapshot / InkBurstSnapshot / Advanced / Saturated
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 79
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5a29c7e9` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W27 ｜ 配对写码：W27 墨爆粒子核

- 卡号：`V-W27`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5a29c7e9`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LineBreakPolicy.kt`（511 行；符号 LineBreakPolicy@19、LineSlice@453、SqueezeKind@460、SqueezeRecord@475）
  - `core/src/main/java/io/legado/app/core/globe/TerrainElevationField.kt`（415 行；符号 ReliefPeak@38、TerrainSample@48、FieldBuildResult@78、DisplacementResult@95）
  - `core/src/main/java/io/legado/app/core/host/interact/CardInteractionContract.kt`（423 行；符号 CardInteractionContract@27）
  - `core/src/main/java/io/legado/app/core/render/FrostedGlassContract.kt`（375 行；符号 FrostedGlassContract@30、FrostedGlassResolver@353）
  - `core/src/main/java/io/legado/app/core/render/InkBurstParticleSystem.kt`（431 行；符号 InkBurstParticleSystem@30、InkBurstSpec@303、InkBurstConfig@322、EvictionPolicy@350）
  - `core/src/test/java/io/legado/app/core/compute/LineBreakPolicyTest.kt`（184 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/globe/TerrainElevationFieldTest.kt`（274 行；16 个 @Test）
  - `core/src/test/java/io/legado/app/core/host/interact/CardInteractionContractTest.kt`（305 行；19 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/FrostedGlassContractTest.kt`（199 行；14 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/InkBurstParticleSystemTest.kt`（240 行；15 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：10 个
- 结果态候选（39）：Unit / Fitted / Unbreakable / LineSlice / SqueezeRecord / Broken / Squeezed / InsufficientData / ReliefPeak / Sampled / OutOfBounds / EmptyField / InsufficientData / Built / Ok / InteractionSnapshot / Tap / LongPress / Expand / Collapse / DragStart / DragEnd / Cancel / RgbaColor / WarmGlow / FrostedParams / Resolved / Clamped / Unsupported / InsufficientData / TierProfile / InkBurstParticleSystem / Particle / InkBurstSpec / InkBurstConfig / ParticleSnapshot / InkBurstSnapshot / Advanced / Saturated
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 79
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5a29c7e9` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W30 ｜ 配对写码：W30 卡片交互状态机

- 卡号：`V-W30`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5a29c7e9`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LineBreakPolicy.kt`（511 行；符号 LineBreakPolicy@19、LineSlice@453、SqueezeKind@460、SqueezeRecord@475）
  - `core/src/main/java/io/legado/app/core/globe/TerrainElevationField.kt`（415 行；符号 ReliefPeak@38、TerrainSample@48、FieldBuildResult@78、DisplacementResult@95）
  - `core/src/main/java/io/legado/app/core/host/interact/CardInteractionContract.kt`（423 行；符号 CardInteractionContract@27）
  - `core/src/main/java/io/legado/app/core/render/FrostedGlassContract.kt`（375 行；符号 FrostedGlassContract@30、FrostedGlassResolver@353）
  - `core/src/main/java/io/legado/app/core/render/InkBurstParticleSystem.kt`（431 行；符号 InkBurstParticleSystem@30、InkBurstSpec@303、InkBurstConfig@322、EvictionPolicy@350）
  - `core/src/test/java/io/legado/app/core/compute/LineBreakPolicyTest.kt`（184 行；15 个 @Test）
  - `core/src/test/java/io/legado/app/core/globe/TerrainElevationFieldTest.kt`（274 行；16 个 @Test）
  - `core/src/test/java/io/legado/app/core/host/interact/CardInteractionContractTest.kt`（305 行；19 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/FrostedGlassContractTest.kt`（199 行；14 个 @Test）
  - `core/src/test/java/io/legado/app/core/render/InkBurstParticleSystemTest.kt`（240 行；15 个 @Test）
- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判
- 同批它单文件（非本卡判据，勿据以判本单）：10 个
- 结果态候选（39）：Unit / Fitted / Unbreakable / LineSlice / SqueezeRecord / Broken / Squeezed / InsufficientData / ReliefPeak / Sampled / OutOfBounds / EmptyField / InsufficientData / Built / Ok / InteractionSnapshot / Tap / LongPress / Expand / Collapse / DragStart / DragEnd / Cancel / RgbaColor / WarmGlow / FrostedParams / Resolved / Clamped / Unsupported / InsufficientData / TierProfile / InkBurstParticleSystem / Particle / InkBurstSpec / InkBurstConfig / ParticleSnapshot / InkBurstSnapshot / Advanced / Saturated
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 79
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5a29c7e9` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W34 ｜ 配对写码：W34 行军路线决策

- 卡号：`V-W34`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`6bdf905f`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/MarchRouteContract.kt`（352 行；符号 MarchRouteContract@31、MarchRouteAdvisor@346）
  - `core/src/test/java/io/legado/app/core/campaign/MarchRouteContractTest.kt`（327 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 地图渲染接线另单：路线层箭头、宿营点图标、3D 地形隆起与粒子挂接均属视觉侧，本内核只出封闭结论；`MarchRouteAdvisor` 当前无 app/main 调用方，待接线单接入。
- 结果态候选（8）：CampKind / RouteSegment / CampSite / MarchRequest / Marched / Encamped / Blocked / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `6bdf905f` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W32 ｜ 配对写码：W32 地形三角化

- 卡号：`V-W32`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`23b03952`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/TerrainMeshTiling.kt`（333 行；符号 MeshWindow@36、TerrainMeshResult@46、TerrainMeshTiling@81）
  - `core/src/test/java/io/legado/app/core/globe/TerrainMeshTilingTest.kt`（247 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 着色器 / 材质接线另单：本层顶点只给单位平面归一化坐标 `(x=u, y=v, z=位移)`，未做球面展开、未传法线 / 坡度、未接 GL 缓冲与背面剔除朝向确认；球面投影、光照贴图、材质配色归渲染层切片。
- 结果态候选（6）：MeshWindow / MeshBuilt / Clipped / EmptyField / InsufficientData / WindowClamp
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `23b03952` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W33 ｜ 配对写码：W33 竖排分页预算

- 卡号：`V-W33`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`3b820d0b`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/VerticalPaginationBudget.kt`（321 行；符号 VerticalPaginationBudget@27、VerticalPageSpec@262、VerticalPaginationResult@277）
  - `core/src/test/java/io/legado/app/core/compute/VerticalPaginationBudgetTest.kt`（175 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 与 W14 竖排标点衔接点：悬挂 / 压缩省下的格数应由 `VerticalPunctuationPolicy.plan` 产出的 `CharDecision.Suspended`（`inlineCells=0`）与 `Compres…
  - 渲染接线另单：列序（右起左行）、插图绕排与图旁注、注音小字位、每列每字 x/y 坐标与测量缓存、挤压后行距实际取值、悬挂偏移量，均归分页引擎·竖排模式接线层；本件只出格数与切点决策，不出坐标、不出视觉样式。
  - 阈值口径待 B 段回源：`REF_BODY_FONT_SIZE_PX=18`、`MIN_LINE_SPACING_RATIO=0.85` 为核心默认档；规格切片-09 给的是 18sp、行距 1.8×，sp→px 换算与生产行距档位由…
- 结果态候选（5）：VerticalPageSpec / Paged / Squeezed / Unresolvable / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `3b820d0b` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W35 ｜ 配对写码：W35 卷首题解排版

- 卡号：`V-W35`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`9818983a`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/PrefaceLayoutContract.kt`（580 行；符号 PrefaceLayoutContract@16、PageBlock@435、SealAnchor@442、Seal@455）
  - `core/src/test/java/io/legado/app/core/compute/PrefaceLayoutContractTest.kt`（259 行；16 个 @Test）
- 同批它单文件（非本卡判据，勿据以判本单）：3 个
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染接线另单：本件只出决策数据（块种类 / 矩形 / 页内关系 / 微缩比例 / 页序号 / 非空原因），实际字形渲染、墨色、字距行距、印章朱色、微缩后字号取值均归皮肤层与分页接线层。
- 结果态候选（8）：Fitted / Unresolvable / Placed / Conflict / Shortage / PageBlock / Seal / PrefaceBlockInput
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `9818983a` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W36 ｜ 配对写码：W36 关系图投影聚合

- 卡号：`V-W36`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`e37d3e7a`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/RelationGraphProjection.kt`（524 行；符号 RelationGraphProjection@24、RelationGraphNode@326、RelationGraphEdge@335、ProjectedScreenNode@344）
  - `core/src/test/java/io/legado/app/core/globe/RelationGraphProjectionTest.kt`（260 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 3. `docs/写码-关系图投影-20261201.md`（本报告，三节：§交付 / §自检 / §未验证项与交接）。
  - Compose 绘制（节点 / 簇 / 标签 / 边的画布渲染、配色、字号）与手势（拖拽、捏合缩放、点击拾取）属视觉交互层，另单实现；本内核只产出屏幕坐标与决策数据，不持有任何绘制状态。
  - 本件目前无 app/main 调用方，属新增内核层待接线；app 侧接线另单，本单未碰 `app/src/main`。
- 结果态候选（8）：LabelPlacementResult / LabelRect / RelationGraphNode / RelationGraphEdge / ProjectedScreenNode / ProjectedScreenEdge / ScreenCluster / ScreenLabel
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `e37d3e7a` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W37 ｜ 配对写码：W37 注音夹注排版

- 卡号：`V-W37`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`39bcfefb`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/AnnotationRubyLayout.kt`（484 行；符号 AnnotationRubyLayout@23、RubyUnit@382、NotePlacement@398、RubyPlacement@420）
  - `core/src/test/java/io/legado/app/core/compute/AnnotationRubyLayoutTest.kt`（270 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染接线另单：注音小字 x/y 坐标、第二注音行落点、后缀标注随文尾随位置、无衬线字体取号、
  - 列序绕排归分页引擎 / 接线层；本件只出格数与档位决策，不出坐标、不出视觉样式。
- 结果态候选（7）：RubyUnit / NotePlacement / RubyPlacement / Laid / Compressed / Degraded / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `39bcfefb` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W38 ｜ 配对写码：W38 战果统计

- 卡号：`V-W38`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`d20806bf`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/BattleOutcomeSummary.kt`（595 行；符号 BattleOutcomeSummaryContract@20、BattleOutcomeSummaryAdvisor@586）
  - `core/src/test/java/io/legado/app/core/campaign/BattleOutcomeSummaryTest.kt`（308 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - UI 战报卡接线另单：本内核只出封闭结论与偏差表，战报卡排版、偏差高亮、回放入口归上层视觉侧；`BattleOutcomeSummaryAdvisor` 当前无 app/main 调用方，待接线单接入。
- 结果态候选（8）：SideTurnSnapshot / CityChange / TurnEvent / CasualtyBaseline / HistoricalBaseline / BattleSummary / Deviation / Summarized
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `d20806bf` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W41 ｜ 配对写码：W41 灯火明暗

- 卡号：`V-W41`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`e567e338`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/AmbientToneContract.kt`（363 行；符号 AmbientToneContract@15、AmbientToneResolver@343）
  - `core/src/test/java/io/legado/app/core/render/AmbientToneContractTest.kt`（282 行；20 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 系统传感器读取（环境亮度监听、本地时钟归时段）与 Compose / View 层接线另单；本契约
- 结果态候选（8）：WarmGlow / AmbientTone / Resolved / Clamped / Unsupported / InsufficientData / ToneProfile / AmbientToneResolver
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 20
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `e567e338` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W40 ｜ 配对写码：W40 竖排翻页动画

- 卡号：`V-W40`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`5ed4aedb`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/PageTurnMotionContract.kt`（450 行；符号 PageTurnMotionContract@23、PageTurnMotionResolver@411）
  - `core/src/test/java/io/legado/app/core/render/PageTurnMotionContractTest.kt`（265 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - Compose 绘制（掀角 / 卷轴 / 翻纸视觉、墨爆粒子衔接）与手势采集接线另单；本内核只出相位 / 进度 / 速度决策数据，不出坐标、不出绘制对象。
  - 弹簧刚度 / 阻尼比默认值未接设计 token；默认剖面（刚度 220、阻尼比 0.75）为测试口径，机型档位映射与 token 取值得接线层按端口灌入。
  - 过阻尼支在 ζ 远大于 1 时的整定时长未做帧预算校核；帧率掉线下的抽帧 / 插值策略归视觉层另单。
- 结果态候选（8）：SpringParams / MotionFrame / Advanced / Settled / Rebounded / Rejected / SpringState / PageTurnMotionResolver
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `5ed4aedb` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W39 ｜ 配对写码：W39 墨线笔锋

- 卡号：`V-W39`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`0f2ed3dd`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/InkStrokeProfile.kt`（484 行；符号 InkStrokeProfile@25、StrokePointInput@353、StrokeProfilePoint@365、StrokeProfileSegment@378）
  - `core/src/test/java/io/legado/app/core/render/InkStrokeProfileTest.kt`（218 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 交接（本单边界外，另单接手）
  - Canvas 描边与动画接线另单：本内核只出几何剖面（位置 / 法向 / 宽度 / 折线），不上屏；描边路径构建、墨色 / 暖金辉光 / 飞白渲染、翻页动画挂接归视觉侧另单。
  - 本单当前无 app/main 调用方，待接线单接入。
- 结果态候选（8）：UnitDir / DeterministicRng / StrokePointInput / StrokeProfilePoint / StrokeProfileSegment / InkStrokeProfile / InkStrokeProfileConfig / Sampled
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `0f2ed3dd` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W42 ｜ 配对写码：W42 典籍检索排序

- 卡号：`V-W42`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`3d47b32b`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt`（428 行；符号 SearchHitRanker@20、WeightProfile@279、SearchHit@312、HitField@341）
  - `core/src/test/java/io/legado/app/core/compute/SearchHitRankerTest.kt`（236 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 检索索引召回（分词、倒排、密度预算）另单：本件只消费上层给出的 `SearchHit` 列表，不建索引、不读存储。
  - 结果列表接线与高亮样式另单：本件只出排序行与高亮切片数据；列表分页、点击跳转、高亮墨色与段间距均归后置接线层与皮肤层。
- 结果态候选（8）：RankedEntry / WeightProfile / SearchHit / HighlightSegment / FieldHighlight / HighlightBundle / RankedHit / Ranked
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `3d47b32b` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W44 ｜ 配对写码：W44 书法笔顺动画

- 卡号：`V-W44`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`7e043cea`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/BrushWritingTimeline.kt`（390 行；符号 BrushWritingTimeline@22、BuiltTimeline@273）
  - `core/src/test/java/io/legado/app/core/render/BrushWritingTimelineTest.kt`（251 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - Canvas 描边（墨线落笔、笔锋宽剖面落宽、墨色辉光 / 飞白分层）与 Compose 动画驱动（帧时钟采集、帧率节流、spring 衔接、手势接线）另单；本内核只出时刻 / 已显笔画 / 内进度决策数据，不出坐标、不出绘制对象。
  - 笔锋宽剖面引用 `profile` 允许暂缺（null）：剖面由 `InkStrokeProfile.profile(...)` 推演后回填；时间轴只读引用、不读几何，剖面缺失不阻断编排，接线层须在描边前补齐。
  - 显式起 / 止时刻由上层按笔顺给定；按点数 × 每点步长反推单笔时长、自动笔间停顿的调度策略归接线层 / 另单，本件只校验时刻合法性与推算停顿回显。
  - 倒放时已显笔画口径未做视觉反转约定（倒放是否逐笔擦除归视觉层）；本件倒放只镜像时间与笔画内进度，擦除动画策略另单定。
- 结果态候选（8）：BrushStrokeInput / ScheduledStroke / Frame / Paused / Rejected / InsufficientData / Ready / BrushTimelineConfig
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `7e043cea` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W43 ｜ 配对写码：W43 名物关联推理

- 卡号：`V-W43`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`3e0a23f7`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/ArtifactRelationInference.kt`（461 行；符号 RelationKind@14、RelationDirection@40、ArtifactSourceRef@45、ArtifactRelationEntry@63）
  - `app/src/test/java/io/legado/app/help/artifact/ArtifactRelationInferenceTest.kt`（236 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 图谱可视化另单：本层只出封闭结论与证据清单，关系图渲染、节点布局、3D 地形隆起与粒子挂接均属视觉侧，不在本单范围。
  - app 接线另单：`infer` / `disambiguate` 当前无 app/main 调用方，条目快照如何从条目表 / 共现段落索引 / 引证挂点折形传入，归后续接线单。
- 结果态候选（8）：RelationKind / ArtifactSourceRef / ArtifactRelationEntry / RelationEvidence / InferredRelation / DisambiguationCandidate / Inferred / Ambiguous
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `3e0a23f7` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W45 ｜ 配对写码：W45 绢帛纹理平铺

- 卡号：`V-W45`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`9440af5b`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/SilkTextureContract.kt`（420 行；符号 SilkTextureContract@23、SilkTextureResolver@396）
  - `core/src/test/java/io/legado/app/core/render/SilkTextureContractTest.kt`（232 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 3. 本报告：`docs/写码-绢帛底纹-20261201.md`（仅 §交付 / §自检 / §未验证项与交接 三节）。
  - Canvas 平铺绘制另单：本内核不含任何着色、位图、墨色与辉光；`Speckle` 相对坐标与比例仅供上层摆放，上屏绘制、资源位图生成与平铺消费归渲染接线单。
  - 坐标系语义未定：`Speckle.x/y` 为单元内 [0,1) 相对比例，物理像素换算与朝向由接线层约定，内核不解释坐标方向。
- 结果态候选（8）：SilkTile / Speckle / InkNoiseProfile / Resolved / Clamped / Unsupported / InsufficientData / TierProfile
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `9440af5b` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W47 ｜ 配对写码：W47 竖排注音带

- 卡号：`V-W47`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`f7d7378f`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/VerticalRubyBandContract.kt`（387 行；符号 VerticalRubyBandContract@20、ColumnBandRequest@271、BandLayoutPage@287、ColumnBandAllocation@302）
  - `core/src/test/java/io/legado/app/core/compute/VerticalRubyBandContractTest.kt`（315 行；15 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染接线另单：本件只出栏位宽 / 让位 / 降级批次与非空原因；注音带内小字纵排坐标、旁批栏边框与条目换行、让位旁批与降级注音的下一页回排归皮肤层与分页接线层。
- 结果态候选（8）：ColumnBandRequest / BandLayoutPage / ColumnBandAllocation / MarginBarAllocation / MarginRubyBatch / Allocated / Compressed / Degraded
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 15
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `f7d7378f` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W46 ｜ 配对写码：W46 典籍目录树

- 卡号：`V-W46`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`8d1679fb`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/CatalogTreeContract.kt`（439 行；符号 CatalogTreeContract@17）
  - `core/src/test/java/io/legado/app/core/compute/CatalogTreeContractTest.kt`（265 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 3. `docs/写码-典籍目录树-20261201.md`（本报告，三节：§交付 / §自检 / §未验证项与交接）。
  - 目录树控件渲染（缩进、虚实节点置灰 / 虚线、折叠箭头、点击拾取）与翻页手势属视觉交互层，另单实现；本内核只产出树快照、可见行序列与窗口决策数据，不持有任何绘制状态。
  - 本件目前无 app/main 调用方，属新增内核层待接线；app 侧接线另单，本单未碰 `app/src/main`。
- 结果态候选（8）：CatalogRow / TreeNode / RepairRecord / AllExpanded / AllCollapsed / ExpandedFirstLevel / ByIds / TreeRowView
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `8d1679fb` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W48 ｜ 配对写码：W48 暖金扫光时序

- 卡号：`V-W48`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`423c4bc7`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/GlowSweepContract.kt`（397 行；符号 GlowSweepContract@28、GlowSweepResolver@367）
  - `core/src/test/java/io/legado/app/core/render/GlowSweepContractTest.kt`（244 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - Compose 绘制（扫光带遮罩 / 辉光 RenderEffect / 着色）与动画时钟驱动、帧采集另单；本内核只出时序参数，不做任何绘制、不持可变池。
- 结果态候选（7）：ElementSize / GlowFrame / Sampled / Throttled / Rejected / InsufficientData / GlowSweepResolver
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `423c4bc7` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W49 ｜ 配对写码：W49 书签重定位

- 卡号：`V-W49`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`2c818f2c`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/BookmarkRelocator.kt`（487 行；符号 BookmarkRelocator@31）
  - `core/src/test/java/io/legado/app/core/compute/BookmarkRelocatorTest.kt`（251 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 3. 本报告 `docs/写码-书签重定位-20261201.md`（三节：交付 / 自检 / 未验证项与交接）。
  - 书签存储接线另单：本件只出纯规则与封闭结果，书签的持久化读写、旧库数据迁移、目录 / 正文数据源接入归后续接线单。
  - UI 接线另单：失效书签回显、近似落点提示、人工找回入口属阅读页 / 书签页接线，不在本单范围。
- 结果态候选（8）：BookmarkRecord / ChapterTarget / RelocationEntry / RelocationCounts / Relocated / PartiallyRelocated / NoBookmarks / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `2c818f2c` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W50 ｜ 配对写码：W50 补给调度

- 卡号：`V-W50`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`07d5dc6e`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/SupplyDispatchContract.kt`（346 行；符号 SupplyDispatchContract@26、SupplyDispatchAdvisor@337）
  - `core/src/test/java/io/legado/app/core/campaign/SupplyDispatchContractTest.kt`（335 行；19 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 交接（本单未接的后续事项，另单处理）
  - 地图 / 战报接线另单：派发计划上地图路线层、战报条目与缺口汇报均属视觉 / 战报侧，本内核只出封闭结论；`SupplyDispatchAdvisor` 当前无 app/main 调用方，待接线单接入。
  - 回合调度接线：运力台账、断粮倒计时按回合接续、推迟路下回合优先队列的持久化归上层决策链，core 不持有回合状态。
- 结果态候选（8）：SupplyRequest / DispatchPlan / DeferredRequest / Dispatched / Overstretched / NoDemand / InsufficientData / MergedEntry
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 19
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `07d5dc6e` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W52 ｜ 配对写码：W52 地图标注避让

- 卡号：`V-W52`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`d74ee2de`
- 域：`core/globe`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/globe/MapLabelPlacement.kt`（465 行；符号 MapLabelPlacement@24、GeoPoint@222、LabelKind@228、MapLabelCandidate@259）
  - `core/src/test/java/io/legado/app/core/globe/MapLabelPlacementTest.kt`（315 行；20 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 地图渲染接线（标注位 → 画布绘制、文字实测尺寸回填、遮挡端口接地形隆起网格）另单交接；本内核只出落位决策数据快照，不持有画布 / 文字测量 / 手势命中。
  - 交接观察：工作区另有其他槽位未跟踪产出（`core/.../compute/LayoutCacheContract.kt` 及对应测试），非本单所改，未触碰，留对应槽位收口。
- 结果态候选（8）：GeoPoint / LabelKind / MapLabelCandidate / PlacedLabel / Placed / Degraded / Empty / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 20
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `d74ee2de` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W51 ｜ 配对写码：W51 排版缓存失效

- 卡号：`V-W51`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`be86caad`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/LayoutCacheContract.kt`（371 行；符号 LayoutCacheContract@18、TextDirection@243、LayoutCacheSpec@264、LayoutCacheKey@283）
  - `core/src/test/java/io/legado/app/core/compute/LayoutCacheContractTest.kt`（281 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 缓存落地另单：本件只出决策数据，真实缓存表、LRU 链表 / 访问戳维护、条目回填与排版结果序列化不在本单。
  - UI 接线另单：阅读页调用本契约、未命中后触发重排、淘汰后清理条目等接线归后续单。
- 结果态候选（8）：LayoutCacheSpec / LayoutCacheKey / LayoutCacheEntry / CacheSnapshot / Hit / Miss / Evicted / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `be86caad` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W56 ｜ 配对写码：W56 阅读手势判定

- 卡号：`V-W56`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`458be44c`
- 域：`core/host`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/host/interact/ReadingGestureContract.kt`（579 行；符号 ReadingGestureContract@30）
  - `core/src/test/java/io/legado/app/core/host/interact/ReadingGestureContractTest.kt`（321 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 97 行：`TurnDirection` 翻页中性方向（FORWARD / BACKWARD / NEUTRAL）；109 行：`ScrollDirection` 滚动中性方向（UP / DOWN / NEUTRAL），左右上下镜像归…
  - Compose 手势采集接线另单：平台 `PointerEvent` → `PointerSample` 翻译、视口坐标换算、长按计时挂载、采样节流、识别结果到翻页 / 菜单 / 注音 / 选中 / 缩放 / 返回动作的落位，归视觉层…
  - 区带口径假设：菜单带 / 页缘比例 / 边缘带宽 / 缩放阈值均由本契约常数定义；接线层按实际版面覆写 `ViewportSpec` 即可，注音命中区未登记时 `TapPronunciation` 分支不启用。
- 结果态候选（8）：PointerSample / ViewportSpec / RectZone / TapPageTurn / TapMenu / TapPronunciation / LongPressSelect / DragTurn
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `458be44c` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W54 ｜ 配对写码：W54 渲染预算降档

- 卡号：`V-W54`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`fcc422ea`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/RenderBudgetContract.kt`（424 行；符号 RenderBudgetContract@21、RenderBudgetTracker@368）
  - `core/src/test/java/io/legado/app/core/render/RenderBudgetContractTest.kt`（226 行；15 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 真机帧耗时采集（vsync / 帧绘制埋点）与渲染层接线（按预算调粒子场、磨砂、扫光、噪点层数）另单；本单为纯 JVM 内核，不接触 Canvas / RenderEffect。
  - 中性带（中位数介于健康余量与慢帧余量之间）当前保持防抖计数原状、不推进也不重置；该口径是否需要在接线层暴露为独立信号，待渲染接线单定夺。
- 结果态候选（8）：EffectLoad / FrameBudget / Budgeted / Degraded / Stable / InsufficientData / TierProfile / Transition
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 15
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `fcc422ea` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W53 ｜ 配对写码：W53 战报文案装配

- 卡号：`V-W53`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`d242e64a`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/BattleReportComposer.kt`（389 行；符号 BattleReportComposerContract@19、BattleReportComposerAdvisor@374）
  - `core/src/test/java/io/legado/app/core/campaign/BattleReportComposerTest.kt`（261 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 战报卡 UI 接线另单：`ComposerResult` 四态到排版层、偏差高亮、卡面槽位渲染均未接线；core 不持有视图状态，由 app 侧战报卡接续。
- 结果态候选（8）：ReportSlot / ReportRequest / Composed / PartialComposed / Rejected / InsufficientData / BuiltinTemplate / BattleReportComposerAdvisor
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `d242e64a` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W55 ｜ 配对写码：W55 横排分页预算

- 卡号：`V-W55`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`d81646b6`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/HorizontalPaginationBudget.kt`（468 行；符号 HorizontalPaginationBudget@21、ImageWrap@352、InlineImage@370、ContentBlock@380）
  - `core/src/test/java/io/legado/app/core/compute/HorizontalPaginationBudgetTest.kt`（224 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染接线另单：左右页序、插图框 x/y 坐标、绕排文字基线、西文窄体字宽度量、3D 地形隆起与墨爆粒子位均归接线层；本件只出页级 / 块级决策数据，不出坐标与字形度量。
  - 边界留口：绕排窄栏内长段超出图高后恢复全宽续排，窄栏内是否再分栏归接线层；插图跨页切分本件不支持，超整页图走缩放或不可解分支。
- 结果态候选（8）：Resolved / Rejected / ResolvedFigure / InlineImage / Paragraph / Figure / HorizontalPageSpec / Paged
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `d81646b6` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W57 ｜ 配对写码：W57 人物档案聚合

- 卡号：`V-W57`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`25e6c3af`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/PersonProfileMerge.kt`（448 行；符号 PersonField@23、PersonSourceKind@56、PersonSource@87、PersonFieldCandidate@101）
  - `app/src/test/java/io/legado/app/help/artifact/PersonProfileMergeTest.kt`（273 行；15 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 人物卡 UI 接线另单：本层为纯内核契约与纯函数，当前无 app/main 调用方；人物卡展示、冲突徽标、缺项降级视图由后续接线单接入。
  - 籍贯矛盾目前以归一后逐字相左为判据；同地异名（如「琅琊」与「琅琊阳都」）不做地名层级放宽，留地名词典接线后补强。
- 结果态候选（8）：PersonField / PersonSourceKind / PersonSource / PersonFieldCandidate / PersonFieldConflict / MergedPersonProfile / Merged / Ambiguous
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 15
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `25e6c3af` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W59 ｜ 配对写码：W59 书页阴影层

- 卡号：`V-W59`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`9049d435`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/PageShadowContract.kt`（308 行；符号 PageShadowContract@28、PageShadowResolver@288）
  - `core/src/test/java/io/legado/app/core/render/PageShadowContractTest.kt`（277 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - > 本段为 A 段（写码期）：不派验收、不跑 CI、不做门禁与问题发现；质量靠单测 + 纯函数 + sealed 边界钉在代码结构里。本单只做书页厚度与投影阴影参数求解（纯 JVM，无绘制），不碰 Canvas / Compose 接…
  - L34 `enum class ShadowDirection`：`FORWARD` / `BACKWARD` / `UNKNOWN`；方向只决定横向偏移符号，镜像归接线层解释。
  - 3. `docs/写码-书页阴影-20261201.md`（本报告，三节：§交付 / §自检 / §未验证项与交接）。
  - 绘制接线（阴影层合成、厚度条 / 暗角的 Canvas 或 Compose 渲染、方向镜像解释）属视觉交互层，另单实现；本内核只产出参数数据，不持有任何绘制状态。
- 结果态候选（6）：PageShadowParams / Resolved / Clamped / Unsupported / InsufficientData / PageShadowResolver
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `9049d435` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W58 ｜ 配对写码：W58 名物检索建议

- 卡号：`V-W58`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`4c7b959c`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/ArtifactSuggestContract.kt`（437 行；符号 SuggestMatchKind@29、SuggestEntry@58、SuggestionItem@76、ArtifactSuggestResult@88）
  - `app/src/test/java/io/legado/app/help/artifact/ArtifactSuggestContractTest.kt`（265 行；18 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 搜索框 UI 接线另单：本层只出封闭结论与建议项，输入框挂接、候选列表渲染、纠错气泡与别名标记样式均归后置接线 / 视觉层，不在本单范围。
- 结果态候选（7）：SuggestMatchKind / SuggestEntry / SuggestionItem / Suggested / CorrectedOnly / None / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 18
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `4c7b959c` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W60 ｜ 配对写码：W60 战局回放时间轴

- 卡号：`V-W60`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`c5300cb3`
- 域：`core/campaign`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/campaign/BattleReplayTimeline.kt`（488 行；符号 BattleReplayTimelineContract@22、BattleReplayTimelineAdvisor@466）
  - `core/src/test/java/io/legado/app/core/campaign/BattleReplayTimelineTest.kt`（372 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - `docs/写码-战局回放-20261201.md`（本件）——三节交付 / 自检 / 未验证项与交接。
  - 回放 UI 与地图联动另单：滑条拖动手势、刻度文案、配色、墨爆粒子、地图镜头跟随与关键帧高亮均不在本单；本内核只提供帧表 / 关键帧 / 时点状态纯数据与定位纯函数。
  - 终局胜负归属未拆解：`ReplayTurnFrame.terminal` 只记终局标志，胜败方 / 终局类型复用 `TurnAdvanceContract.EndType` 的裁决口径由上层接线单接入，本单不二次拆解。
- 结果态候选（8）：ReplaySideSnapshot / ReplayTurnFrame / Keyframe / SideStrengthSummary / ReplayState / Timeline / SparseTimeline / Empty
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `c5300cb3` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W63 ｜ 配对写码：W63 批注锚点重锚

- 卡号：`V-W63`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`16fbc866`
- 域：`core/annotate`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/annotate/AnnotationAnchor.kt`（403 行；符号 AnnotationAnchor@30）
  - `core/src/test/java/io/legado/app/core/annotate/AnnotationAnchorTest.kt`（213 行；15 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 3. 本报告 `docs/写码-批注锚定-20261201.md`（三节：交付 / 自检 / 未验证项与交接）。
  - 批注 UI 接线另单：划线高亮回显、歧义候选选择列表、孤儿批注提示与人工找回入口属阅读页 / 批注页接线，不在本单范围；本件只出纯规则与封闭结果。
  - 持久化接线另单：批注记录的落库读写、旧库数据迁移、正文数据源接入归后续接线单；本件不持有存储状态。
  - 与 W49 书签重定位的分工差异：`core/compute/BookmarkRelocator.kt` 面向多书签批量重定位，三级回退为锚文本 → 旧百分比 → 章节标题，出近似标记与成功 / 近似 / 失效批量计数；本件面向单条批…
- 结果态候选（8）：TextRange / ChapterBody / AnnotationRecord / AnchorCandidate / Anchored / Reanchored / Ambiguous / Orphaned
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 15
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `16fbc866` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W64 ｜ 配对写码：W64 引文出处校核

- 卡号：`V-W64`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`2bc4621f`
- 域：`help/artifact`
- 只读文件域（验收代理只读，禁写）：
  - `app/src/main/java/io/legado/app/help/artifact/QuotationProvenance.kt`（319 行；符号 ProvenanceQuery@41、ProvenanceSource@59、MatchedSpan@74、VariantCharDiff@86）
  - `app/src/test/java/io/legado/app/help/artifact/QuotationProvenanceTest.kt`（268 行；14 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 出处卡 UI 接线另单：本层未接任何界面 / 视图模型；`Ambiguous` 并列清单如何在出处卡上展示、`Variant` 异文如何逐字高亮，交后续接线片。
- 结果态候选（8）：ProvenanceQuery / ProvenanceSource / MatchedSpan / VariantCharDiff / Verified / Variant / Ambiguous / NotFound
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 14
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `2bc4621f` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W61 ｜ 配对写码：W61 竖排标点悬挂

- 卡号：`V-W61`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`2892d18d`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/VerticalPunctuationHang.kt`（427 行；符号 VerticalPunctuationHang@27、MutableColumnLayout@263、PunctuationKinsoku@304、HangRequest@335）
  - `core/src/test/java/io/legado/app/core/compute/VerticalPunctuationHangTest.kt`（260 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染接线另单：列序（右起左行）、突出版心外的实际像素偏移、叠用错排距离、与 W33 分页预算 / W47 注音带契约的装配，归接线层消费布局表后另单处理。
- 结果态候选（8）：MutableColumnLayout / PunctuationKinsoku / HangRequest / CellEntry / ColumnLayout / Laid / Squeezed / Rejected
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `2892d18d` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W65 ｜ 配对写码：W65 夜读护眼调光

- 卡号：`V-W65`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`24c37b5f`
- 域：`core/render`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/render/NightShadeContract.kt`（404 行；符号 NightShadeContract@21、NightShadeResolver@387）
  - `core/src/test/java/io/legado/app/core/render/NightShadeContractTest.kt`（267 行；15 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - > 本段为 A 段（写码期）：不派验收、不跑 CI、不做门禁与问题发现；质量靠单测 + 纯函数 + sealed 边界钉在代码结构里。本单只做夜读护眼调光参数求解（纯 JVM，不接触真实屏幕），不碰蒙层绘制、系统亮度 / 色温接线与时…
  - 3. `docs/写码-夜读调光-20261201.md`（本报告，三节：§交付 / §自检 / §未验证项与交接）。
  - 蒙层绘制（暖色蒙层合成、蓝光削减的画面解释）与系统亮度 / 屏幕色温接线属视觉交互层，另单实现；本内核只产出参数数据，不持有任何绘制状态、不接触真实屏幕。
  - 时刻与日出 / 日落分钟数由上层时钟与天文计算端口注入，本件不读系统真实时间；时钟读取与日出日落推算另单。
- 结果态候选（8）：ManualOverride / NightShade / Resolved / Overridden / Clamped / InsufficientData / Profile / NightShadeResolver
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 15
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `24c37b5f` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W62 ｜ 配对写码：W62 断句与韵律标注

- 卡号：`V-W62`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`a3dbf2d7`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt`（506 行；符号 ProsodySentenceSplitter@27、ProsoLevel@412、ProsoSource@418、UnresolvedKind@421）
  - `core/src/test/java/io/legado/app/core/compute/ProsodySentenceSplitterTest.kt`（183 行；16 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - 渲染高亮接线另单：本件只出断点层级、配对区间与韵簇决策；停顿宽度、墨色、韵律高亮、
  - 句读符号补绘归渲染接线层，本件不出坐标、不出视觉样式。
- 结果态候选（8）：Clause / ProsoMark / CoupletPair / RhymeFinal / RhymeCluster / UnresolvedUnit / Split / PartialSplit
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 16
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `a3dbf2d7` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证

## V-W66 ｜ 配对写码：W66 章节锚点索引

- 卡号：`V-W66`（B 段按此号取卡，按卡上文件域找码）
- 配对提交：`54da48bd`
- 域：`core/compute`
- 只读文件域（验收代理只读，禁写）：
  - `core/src/main/java/io/legado/app/core/compute/ChapterAnchorIndex.kt`（434 行；符号 ChapterAnchorIndex@28）
  - `core/src/test/java/io/legado/app/core/compute/ChapterAnchorIndexTest.kt`（268 行；17 个 @Test）
- 交接项（B 段据此防悬空依赖，最多列 4 条）：
  - > 本段为 A 段（写码期）：不派验收、不跑 CI、不做门禁与问题发现；质量靠单测 + 纯函数 + sealed 边界钉在代码结构里。本单只做「章节标题 → 卷次 → 序号 → 稳定锚」索引：标题精确 / 前缀模糊查、按锚反查、跨版本…
  - 与 W46 职责边界：W46 目录树服务「层级展示」（父子层级、折叠、祖先链、分页窗口）；本件服务「检索索引与锚对齐」（标题查章、锚反查位置、跨版本对齐），不组织层级、不做折叠分页；两套 id 前缀显式分开，接线层各自挂载。
  - 3. `docs/写码-章节锚点-20261201.md`（本报告，三节：§交付 / §自检 / §未验证项与交接）。
  - 目录树控件渲染、目录抓取与标题正则识别（卷一 / 篇 / 章 / 节切分）归前置解析与视觉交互层，另单实现；本内核只消费已摘平的 `ChapterRecord` 列表。
- 结果态候选（8）：ChapterRecord / CatalogRevision / AnchorEntry / MissingEntry / Indexed / PartiallyIndexed / Ambiguous / InsufficientData
- 判据（B 段逐条机械核，禁「我看过了」）：
  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）
  2. 测试文件 @Test 合计 ≥ 17
  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`
  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛
  5. 云端 CI 在 `54da48bd` 上绿；红则本卡判不过并起 `-R1` 修复单
- 状态：待验（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）
- 证据槽：—
- 失败归因槽：—
- 车道：验证
