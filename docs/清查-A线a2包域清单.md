# 清查 · core/a2 已写包域清单（机器扫描生成，勿手改）

> 来源：`git ls-tree HEAD` 下的 `core/src/main/java/io/legado/app/core/a2` 实盘，扫描时间 2026-12-04。用途：派单前查重，禁止在同域重复建包。

## 一、已写包（目录 / 主件数 / 代表性符号）

- `annotate2`：3 件；符号 AnnotateStats, AnnotateStatsRecorder, SpanRelation, AnnotationSpan, SpanRelationResult, SpanRelations
- `anomaly2`：3 件；符号 AnomalyStats, AnomalyStatsRecorder, DetectResult, OutlierDetect, ZScoreResult, RobustZ
- `audio2`：3 件；符号 AudioStats, Segment, Timeline
- `bagua2`：3 件；符号 BaguaStats, BaguaStatsRecorder, Relation, HexagramResult, HexagramBuilder, TrigramResult
- `bak2`：3 件；符号 BakStats, BakStatsRecorder, BackupKind, TableEntry, BackupPlan, BackupPlanner
- `banner2`：3 件；符号 FormationType, ArraySlot, ArrayResult, ArrayPlanner, BannerStats, BannerStatsRecorder
- `bearing2`：3 件；符号 ArrowVector, ArrowMapper, BearingStats, BearingStatsRecorder, RhumbResult, ArcResult
- `bidi`：4 件；符号 BidiStats, BidiStatsSnap, Direction, Classified, DirectionClassifier, DisplaySegment
- `binding2`：3 件；符号 BindingStats, BindingStatsBuilder, FishTail, MouthType, LayoutResult, Layout
- `bleed2`：3 件；符号 BleedStats, BleedStatsRecorder, SpreadResult, Spread, BleedLayer, StackResult
- `bookmark2`：3 件；符号 BookmarkStats, BookmarkStatsRecorder, ClusterPoint, ClusterGroup, Cluster, BookmarkMark
- `brush2`：3 件；符号 BrushStats, BrushStatsRecorder, StrokePoint, SmoothResult, Stroke, TipWidth
- `bubble2`：3 件；符号 AnchorSide, BalloonPlacement, Balloon, BubbleStats, BubbleStatsRecorder, TailDirection
- `budget2`：3 件；符号 BudgetStats, CapEntry, CapResult, Cap, FieldType, Field
- `burst2`：3 件；符号 BurstStats, BurstStatsRecorder, LifeParticle, LifeStep, LifeResult, Life
- `cache2`：3 件；符号 CacheStats, CacheKey, Eviction, LruCache
- `candle2`：3 件；符号 CandleStats, CandleStatsBuilder, FlickerResult, Flicker, ShadowResult, Shadow
- `cardx2`：3 件；符号 CardStats, CardStatsRecorder, ZoneHeights, LayoutResult, Layout, TruncateResult
- `chapter2`：3 件；符号 ChapterStats, ChapterStatsRecorder, TitleStyle, RawChapter, ContractChapter, SplitOutcome
- `charset`：4 件；符号 Bom, CharsetStats, Decide, Score
- `clip2`：3 件；符号 ClipStats, ClipStatsRecorder, MergeResult, Dirty, ClipRect, IntersectResult
- `contour2`：3 件；符号 ContourStats, ContourStatsRecorder, LevelAssignment, Level, Segment, Trace
- `cover2`：3 件；符号 CoverStats, Fit, CoverKey
- `csvx2`：3 件；符号 CsvStats, CsvStatsRecorder, EscapedField, CsvQuote, CsvLine, CsvSplit
- `daynight2`：3 件；符号 BlendResult, Blend, DayNightStats, DayNightStatsRecorder, Phase, PhaseResult
- `dedupe2`：3 件；符号 DedupeStats, DedupeStatsRecorder, CandidateBook, GroupedBook, GroupResult, Group
- `dictx2`：3 件；符号 DictDedup, DedupReport, DictStats, DictStatsRecorder, DictSense, MergeOutcome
- `edges2`：3 件；符号 CoverageResult, Coverage, EdgesStats, EdgesStatsRecorder, StrokeAlign, StrokeResult
- `err2`：3 件；符号 ErrStats, ErrStatsRecorder, Explanation, ErrorExplain, ErrorCategory, ClassifiedError
- `export2`：3 件；符号 ExportStats, ExportStatsRecorder, ExportFormat, ResolvedFormat, FormatResolver, BookMeta
- `field2`：3 件；符号 FieldStats, FieldStatsRecorder, GradResult, FieldGradient, SampleResult, BilinearSampler
- `font2`：3 件；符号 Fallback, FontStats, Metrics
- `fontsize2`：3 件；符号 FontSizeStats, Ladder, Scale
- `fontuse2`：3 件；符号 FontChoice, Fallback, FontUseStats, FontUseStatsRecorder, WidthEstimate, LineHeightEstimate
- `frost2`：3 件；符号 BlurKernel, Blur, FrostStats, FrostStatsRecorder, TintResult, Tint
- `frustum2`：3 件；符号 Visibility, CullResult, FrustumCull, FrustumStats, FrustumStatsRecorder, Plane3
- `gesture2`：3 件；符号 GestureStats, GestureStatsRecorder, GestureType, GestureEvent, Recognition, Recognize
- `gilt2`：3 件；符号 GiltStats, GiltStatsRecorder, Leaf, LeafOps, SheenResult, Sheen
- `glow2`：3 件；符号 Light, AccumResult, Accum, FalloffResult, Falloff, GlowStats
- `glyph2`：3 件；符号 GlyphKey, GlyphEviction, GlyphCache, GlyphStats, GlyphStatsRecorder, isValidCodePoint
- `habit2`：3 件；符号 HabitStats, HabitStatsBuilder, DayActivity, StreakResult, Streak, TrendVerdict
- `highlight2`：3 件；符号 HighlightStats, HighlightStatsRecorder, Hit, Highlighter, HighlightTerm, TermStatus
- `hillshade2`：3 件；符号 ShadeResult, Shade, ShadeStats, ShadeStatsRecorder, SlopeResult, Slope
- `host2`：3 件；符号 AllowOutcome, RuleKind, Rule, AllowList, HostStats, HostStatsRecorder
- `ink2`：3 件；符号 InkStats, InkStatsRecorder, InkTier, TierResult, Tier, WetResult
- `interline2`：3 件；符号 Fit, InterlineStats, Ratio
- `inverted2`：3 件；符号 SetResult, PostingSet, InvertedStats, InvertedStatsRecorder, DocTerms, PostingEntry
- `jsonfix2`：3 件；符号 JsonStats, JsonStatsRecorder, PathResult, JsonPath, JsonRepair, JsonRepairOps
- `lang2`：3 件；符号 LangStats, LangProfiler, MatchTier, MatchResult, Matcher, TagStatus
- `layer2`：3 件；符号 BlendMode, BlendResult, Blend, LayerStats, LayerStatsRecorder, Layer
- `layers2`：3 件；符号 HitNode, HitResult, Hit, LayersStats, LayersStatsBuilder, LayerNode
- `lexindex`：4 件；符号 LexBucket, EntryFlag, LexEntry, LexStats, LookupRoute, LookupHit
- `lock2`：3 件；符号 AttemptBookkeeper, LockStats, PinKind, PinVerdict, Pin
- `lodb2`：3 件；符号 FadePair, CrossFade, LodStats, LodStatsRecorder, LevelChoice, LevelSelector
- `luojing2`：3 件；符号 LuojingStats, LuojingStatsRecorder, MountTable, MountHit, MountLocator, SectorHit
- `mansion2`：3 件；符号 GroupEntry, GroupResult, Symbol, Group, MansionStats, MansionStatsRecorder
- `march2`：3 件；符号 MarchStats, MarchStatsRecorder, PaceDay, PaceResult, PaceMarcher, Waypoint
- `margin2`：3 件；符号 Edge, MarginStats, Safe
- `mesh2`：3 件；符号 NeighborMode, AdjResult, DedupedEdges, MeshAdjacency, MeshPoint, GridResult
- `meta2`：3 件；符号 FieldStatus, BookField, Book, BookSourceEntry, FieldCandidate, MergedField
- `migrate2`：3 件；符号 MigrateStats, MigrateStatsRecorder, OrderStep, OrderStatus, OrderResult, StepOrderer
- `motion2`：3 件；符号 EaseType, EaseEvaluation, Eases, MotionStats, MotionStatsRecorder, SamplePoint
- `net2`：3 件；符号 BudgetOutcome, BudgetDecision, ConcurrencyBudget, NetStats, NetStatsRecorder, RetryOutcome
- `normalize2`：3 件；符号 KanaScript, KanaOutcome, Syllable, KanaConverter, NormStats, NormStatsRecorder
- `notex2`：3 件；符号 NoteAnchor, AnchorResolution, Anchor, NoteKind, ParsedKind, Note
- `packx2`：3 件；符号 Chunk, PackingResult, Chunker, PackStats, PackStatsRecorder, BlockVerification
- `palette2`：3 件；符号 PaletteStats, PaletteStatsRecorder, QuantizedColor, PickResult, Pick, QuantizeResult
- `paper2`：3 件；符号 AgeResult, Age, Segment, FibreResult, Fibre, PaperStats
- `pattern2`：3 件；符号 MotifType, GridPoint, MotifGrid, Motif, PatternStats, PatternStatsRecorder
- `perf2`：3 件；符号 FrameSampler, PerfStats, VerdictResult, Verdict
- `pinyin2`：3 件；符号 CharPinyin, ConvertResult, PinyinConverter, PinyinStats, PinyinStatsRecorder, SyllableOutcome
- `port2`：3 件；符号 BindResult, ReleaseResult, Binder, MapResult, Mapping, PortStats
- `prefetch2`：3 件；符号 PrefetchStats, PrefetchStatsRecorder, PreferSide, PrizeEntry, PrizeResult, Prize
- `progress2`：3 件；符号 Locator, Resolution, Percent, ProgressStats, ProgressStatsRecorder
- `quad2`：3 件；符号 QuadStats, QuadStatsRecorder, QueryResult, QuadQuery, QPoint, QBounds
- `quotex2`：3 件；符号 Attach, ExcerptSplit, Excerpt, QuoteStats, QuoteStatsRecorder
- `rank2`：3 件；符号 BoostChannel, BoostResult, RankBoost, RankStats, RankStatsRecorder, ScoreResult
- `ratelimit2`：3 件；符号 GuardResult, Guard, RateStats, Grant, TokenBucket
- `recall2`：3 件；符号 RecallItem, FilterResult, RecallFilter, RecallStats, RecallStatsRecorder, ScoreFactors
- `refresh2`：3 件；符号 ChapterStatus, LocalChapter, MergedChapter, MergeResult, Merge, RefreshStats
- `replace2`：3 件；符号 ApplyOutcome, Replacer, ReplaceStats, ReplaceStatsRecorder, RuleScope, ReplaceRule
- `rhyme2`：3 件；符号 RhymeGroupReport, RhymeGroup, RhymeFoot, RhymeExtractor, RhymeStats, RhymeStatsRecorder
- `rubbing2`：3 件；符号 InkType, InkResult, Ink, RubbingStats, RubbingStatsBuilder, StoneResult
- `rubyx2`：3 件；符号 AlignedRuby, RubyAlign, RubySlot, RubyRow, RubyLayoutResult, RubyLayout
- `sandtable2`：3 件；符号 GridCell, GridSpec, GridMapper, ReliefSample, ReliefCell, ReliefResult
- `schedule2`：3 件；符号 RepeatKind, RepeatStatus, RepeatRule, RepeatResult, Repeat, ScheduleStats
- `scrollroll2`：3 件；符号 AxisDirection, AxisResult, Axis, RollResult, Roll, RollStats
- `scrollx2`：3 件；符号 FlingOutcome, Fling, PageOutcome, Page, ScrollStats, ScrollStatsRecorder
- `seal2`：3 件；符号 SealStats, SealStatsBuilder, SealShape, StampResult, Stamp, EdgeChip
- `searchidx2`：3 件；符号 IdxStats, IdxStatsRecorder, TermPosting, DocBuildResult, InvertedIndex, DecodeOutcome
- `select2`：3 件；符号 RangeResult, RangeSelector, SelectStats, SelectStatsRecorder, CharKind, WordRange
- `session2`：3 件；符号 Credential, RotateResult, Rotator, SessionStats, SessionStatsRecorder, SessionState
- `settings2`：3 件；符号 KeyStatus, KeyResult, KeyRegistry, MigrateStatus, MigrationMapping, MigratedEntry
- `shelf2`：3 件；符号 GroupAssignment, GroupResult, BookGrouping, SortMode, BookEntry, OrderResult
- `silk2`：3 件；符号 FoldResult, Fold, SilkStats, SilkStatsBuilder, WeaveResult, Weave
- `simhash2`：3 件；符号 FingerprintResult, Fingerprinter, SimStats, SimStatsRecorder, SimilarityResult, Similar
- `solarcolor2`：3 件；符号 JieqiColor, Jieqi, NamedColor, Named, SolarColorStats, SolarColorStatsRecorder
- `solver2`：3 件；符号 HeatResult, HeatDiffusion, RelaxResult, JacobiRelax, SolverStats, SolverStatsRecorder
- `sortx2`：3 件；符号 CompareMode, CompareOutcome, StabilityReport, ChineseCompare, SortValue, SortRecord
- `speech2`：3 件；符号 SpeechUnit, SpeechChunk, ChunkOutcome, SpeechChunker, SpeechMark, SpeechMarks
- `sphere2`：3 件；符号 NeighborEntry, NeighborGrid, SphereStats, SphereStatsRecorder, TileResult, TileMapper
- `srcrule2`：3 件；符号 ExprKind, RuleExpr, ExprParser, PickMode, PickResult, Picker
- `starchart2`：3 件；符号 ChartStats, ChartStatsRecorder, Asterism, Polyline, SharedStar, Link
- `starmag2`：3 件；符号 Mag, MagStats, MagStatsRecorder, Size
- `stat2`：3 件；符号 Granularity, Bucket, AggregateResult, SessionAggregate, Session, SessionReport
- `statx2`：3 件；符号 HistogramResult, Histogram, QuantileValue, Quantile, StatxStats, StatxStatsRecorder
- `strokes2`：3 件；符号 StrokeOutcome, StrokeCounter, StrokeEntry, SortedStroke, StrokeSortResult, StrokeSorter
- `syncx2`：3 件；符号 SyncItem, MergeOutcome, MergeResult, Merger, SyncStats, SyncStatsRecorder
- `tablex2`：3 件；符号 AlignMode, AlignedTable, Align, GridTable, Grid, TableStats
- `tagtree2`：3 件；符号 TagNode, NodeRecord, LinkResult, NodeLinker, RollupNode, RollupResult
- `tagx2`：3 件；符号 MatchQuery, TagHit, MatchOutcome, TagMatcher, RuleType, TagRule
- `tapzone2`：3 件；符号 HitOutcome, Hit, TapStats, TapStatsRecorder, TapZone, ZonePlan
- `terrainup2`：3 件；符号 HeightSample, Height, SmoothResult, Smooth, TerrainStats, TerrainStatsRecorder
- `textutil`：3 件；符号 CjkResult, CjkBatch, Cjk, NormalizeResult, Normalize, UtilStats
- `theme2`：3 件；符号 Contrast, ContrastCheck, PaletteSlot, SlotColor, Palette, ThemeStats
- `themeuse2`：3 件；符号 Dark, DarkCheck, Role, RoleColor, Roles, ThemeUseStats
- `timeline2`：3 件；符号 SlotType, RawSlot, TimelineSlot, SlotPlan, TimelineSlots, SnapOutcome
- `tocx2`：3 件；符号 DriftItem, RelocatedItem, Drift, TocStats, TocStatsRecorder, TocEntry
- `transform2`：3 件；符号 AffineTransform, PolarPoint, CartesianPoint, PolarMapper, TransformStats, TransformStatsRecorder
- `urix2`：3 件；符号 NormalizeFlag, NormalizedUrl, UrlNormalizer, UriFlag, UriParts, UriParser
- `verse2`：3 件；符号 MeterKind, MeterReport, MeterDetector, ToneKind, ToneOutcome, ToneTeller
- `voiceuse2`：3 件；符号 MarkKind, PauseResult, Pause, VoiceParams, Pitch, VoiceUseStats
- `wire2`：3 件；符号 DecodedText, WireCodec, FrameOutcome, FrameResult, FrameCodec, WireStats
- `wuxing2`：3 件；符号 CycleStep, Cycle, Element, RelationKind, ElementColor, RelationResult
- `zipx2`：3 件；符号 Method, ZipEntry, EntryFactory, MagicSignature, MagicRegistry, PickedEntry
- `zone2`：3 件；符号 ReadRecord, ZoneAssignment, ZoneAssigner, Zone, ZoneRegion, DivisionResult

## 二、同域对照速查（派单前必查这一张）

- 卡片尺寸/分区 → 已有 `cardx2`（CardStats / ZoneHeights / LayoutResult），**禁再建 card2**
- 注疏锚 → 已有 `notex2`（NoteAnchor / Anchor / NoteKind），**禁再建 note2**
- 备份 → 已有 `bak2`（BackupKind / TableEntry）
- 打包分块 → 已有 `packx2`（Chunker / PackingResult）
- 同步合并 → 已有 `syncx2`（Merger / MergeOutcome）
- 字典去重 → 已有 `dictx2`（DictDedup / DedupReport）
- 词库检索 → 已有 `lexindex`（LexEntry / LexBucket）
- 语种识别 → 已有 `lang2`（LangProfiler / MatchTier）
- 地形隆起 → 已有 `terrainup2`（HeightSample / Smooth）、`sandtable2`（GridMapper / ReliefSample）
- 字号尺度 → 已有 `fontsize2`（Ladder / Scale）
- 手势 → 已有 `gesture2`（GestureType / GestureEvent）
- 滚动/惯性 → 已有 `scrollx2`（Fling / Page）
- 毛玻璃 → 已有 `frost2`（Blur / BlurKernel）
- 摘句 → 已有 `quotex2`（Excerpt / QuoteStats）
- 压缩包 → 已有 `zipx2`（ZipEntry / MagicSignature）
- 统计聚合 → 已有 `stat2` / `statx2`
- 倒排索引 → 已有 `searchidx2`

---

## 附二 符号级占用（2026-12-04 二次清扫）

目录名相近不算撞车，符号撞车才算。扫 126 个包的 `class/object/enum class/interface/sealed class` 声明名，按候选词根匹配：

| 词根 | 已占用情况 | 结论 |
|---|---|---|
| rule / srcrule | `srcrule2/`：`ExprKind(CSS/XPATH/REGEX/INVALID)`、`PickMode(FIRST_NON_EMPTY/ALL)`、`RuleStats` | 任何「规则引擎/条件求值/表达式解析」包必撞，禁派 |
| link | `Link` / `LinkResult` / `NodeLinker` 已存在 | 禁派 |
| index | `lexindex/`：`LexIndex`、`InvertedIndex` | 禁派 |
| relation | `Relation` / `RelationKind` / `RelationResult` / `SpanRelation(s)` | 禁派 |
| book | `bookmark2/`：`BookEntry` / `BookField` / `BookGrouping` / `BookMeta` | 书域已厚，禁派 |
| rate | `ratelimit2/`：`RateDecision` / `RateOutcome`；`migrate2/` | 禁派 |
| voice | `voiceuse2/`：`VoiceParams` / `VoiceUseStats` | 禁派 |
| stat | `stat2` + `statx2` 同根并列（主树唯一同根组） | 禁再加第三份 |
| share / preset / health / badge / notify / observer / importer / data / sky / relativity / chronicle / bootstrap / campaign / caption / compute / globe / reading / recommend / render / sandbox / sheet / thumb / topic | 目录与符号命中均为 0 | 可派 |

### 同根并列检测（目录名归一后）
主树 126 包仅 `stat` 一组同根（`stat2`/`statx2`）。注意：**未提交包只存在于 wt-* 工作树，主树扫描看不见它们**——查重必须同时扫五个工作树（本次实证：`card2`/`note2` 只在 wt-w344，`backup2`/`pack2`/`sync2` 只在 wt-w347，主树 `ls` 均查不到）。

### 本轮已判死并令删（7 个）
- `card2`（撞 `cardx2`）、`note2`（撞 `notex2`）— wt-w344
- `backup2`（撞 `bak2`）、`pack2`（撞 `packx2`）、`sync2`（撞 `syncx2`）— wt-w347
- `terrain2`（撞 `terrainup2` + `sandtable2`）、`zoom2`（撞 `fontsize2` + `gesture2`）— wt-w346
- 追加：`rule2`（撞 `srcrule2`）— wt-w347，改派 `chronicle2`

### 保留判定（非重复）
`dict2`（撞 `dictx2` 但 dictx2 只做去重，dict2 是解析+四路查询）、`lexicon2`（`lexindex` 是检索支路，lexicon2 是构建+双序）、`i18n2`（`lang2` 是语种判定，i18n2 是文案包+回退链）、`astro2`（`solarcolor2` 节气配色、`starchart2` 星官连星，astro2 是儒略日/定气/月相）。
