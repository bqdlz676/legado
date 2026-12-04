# 生成 A 线布局件 ↔ B 线实现 的逐组对照，供 B 段验收代理二选一。
# 为什么脚本化：156 组人工抄写必错，路径存在性必须机检；本脚本只读，不写代码。
import os, re, sys
ROOT='/home/user/Doubao/chats/38454122521460994'
A=os.path.join(ROOT,'legado/core/src/main/java/io/legado/app/core/text/layout')
AT=os.path.join(ROOT,'legado/core/src/test/java/io/legado/app/core/text/layout')
B=os.path.join(ROOT,'legado-b/core/src/main/java/io/legado/app/core')

MAP = r"""
annotate|R|annotate/AnnotationAnchor.kt,annotate/AnnotationExport.kt,note/HighlightIntervalResolver.kt
arbiter|P|backup/BackupRestoreArbiter.kt,layers/PlanetLayerStackArbiter.kt,globe/PickAndSelectionArbiter.kt
assembly|R|compute/LinePageAssembler.kt,compute/LayoutPipelineDirector.kt
atlas|R|globe/TileCoordinateContract.kt,globe/TileLodContract.kt,globe/MapLabelLayout.kt,globe/RoutePolyline.kt
atlaspack|N|
atlasview|R|globe/CameraFocusContract.kt,globe/GlobeCameraContract.kt,compute/ViewportTurnArbiter.kt
autofit|R|compute/LineBreakPolicy.kt
axle|P|compute/ScrollMountLayout.kt,compute/ScrollZoomContract.kt
baseline|R|compute/TypographicRhythm.kt,render/LineHeightResolver.kt,compute/GlyphMetricsCache.kt
baselinegrid|R|compute/TypographicRhythm.kt,compute/GridLayoutBudget.kt,render/LineHeightResolver.kt
batch|P|batch/BatchImpactEstimator.kt,importer/ImportChunkPlanner.kt
bleed2|R|render/InkBleedProfile.kt
blend|P|render/MaterialComposite.kt,layers/PlanetLayerStackArbiter.kt
bookear|N|
bookmark|P|compute/BookmarkRelocator.kt,annotate/BookmarkCluster.kt
breath|R|compute/TypographicRhythm.kt
budget|R|perf/FrameBudgetAllocator.kt,render/RenderBudgetContract.kt,compute/GridLayoutBudget.kt
cache|R|cache/ChapterCacheEvictor.kt,cache/PrefetchWindowPlanner.kt,compute/LayoutCacheContract.kt
colcap|R|compute/GridLayoutBudget.kt,compute/PaginationBudget.kt,compute/ColumnFlowBalance.kt
colophon|R|compute/ColophonLayout.kt
column|R|compute/ColumnFlowBalance.kt,compute/DualColumnSync.kt
columnindex|N|
columnsweep|R|compute/ColumnFlowBalance.kt
compose|R|compute/LayoutPipelineDirector.kt,compute/LinePageAssembler.kt
cooccur|N|
coordinate|P|compute/ChapterAnchorIndex.kt,compute/CrossVersionLocator.kt
dirtyrange|R|compute/LayoutReflowAdjudicator.kt,compute/LayoutCacheContract.kt
dither|N|
dropcap|R|render/DropCapPlanner.kt,render/DropCapState.kt
dualline|R|compute/VerticalInterlinearNote.kt,compute/FootnoteFlow.kt
duotone|P|theme/InkPaletteContract.kt,render/MaterialComposite.kt
excerpt|R|annotate/AnnotationExport.kt,compute/ExcerptCardLayout.kt
excerptstyle|R|compute/IndentHierarchy.kt,compute/ExcerptCardLayout.kt
figure|R|caption/FigureCaptionResolver.kt,compute/PlateTextFlowArbiter.kt
fling|P|gesture/PageTurnGestureClassifier.kt,compute/ViewportTurnArbiter.kt,motion/MotionTierPolicy.kt
floatbox|R|render/FloatWrapPlanner.kt,render/FloatWrapState.kt
fold|P|render/SpineBendGeometry.kt,render/StitchBindingLayout.kt
folded|N|
footnote|R|compute/FootnoteFlow.kt
frame2|N|
frost|R|render/FrostedBlurSpec.kt,render/FrostedGlassContract.kt
furniture|R|render/PageHeaderPlanner.kt,render/PageNumberComposer.kt
geo|P|globe/PlaceNameHistory.kt,globe/MapLabelPlacement.kt,port/ArtifactQueryPort.kt
gesture|R|gesture/PageTurnGestureClassifier.kt,host/interact/ReadingGestureContract.kt
gloss|P|compute/AnnotationRubyLayout.kt,compute/FootnoteFlow.kt,dict/DictSenseRanker.kt
glow|R|render/GlowHaloProfile.kt,render/GlowSweepContract.kt
glyph|R|compute/GlyphMetricsCache.kt,compute/FontFallbackChain.kt,font/FontFallbackResolver.kt
glyphrun|R|compute/GlyphMetricsCache.kt,compute/LineBreakPolicy.kt
goldbar|P|compute/ViewportTurnArbiter.kt
graph|R|globe/RelationForceLayout.kt,globe/RelationGraphProjection.kt,relation/ForceLayoutStepper.kt
grid|R|compute/GridLayoutBudget.kt,compute/PageTrimBleed.kt
hairline|N|
heading|P|compute/ChapterNumbering.kt,render/PageHeaderPlanner.kt
headmargin|R|compute/ScrollMountLayout.kt,compute/MarginNoteLayout.kt
hitarea|P|host/interact/ReadingGestureContract.kt,gesture/PageTurnGestureClassifier.kt
hyphen|R|compute/LineBreakPolicy.kt
index|R|compute/VolumeIndexBuilder.kt,index/BodyIndexPlanner.kt
indexflow|R|compute/VolumeIndexBuilder.kt
indexrow|R|compute/VolumeIndexBuilder.kt
inkbleed|R|render/InkBleedProfile.kt
inkburst|R|render/InkBurstParticleSystem.kt,render/InkBurstParticles.kt
inkpath|R|render/InkStrokeProfile.kt,ink/StrokeSmoother.kt
inkripple|P|render/InkBurstParticles.kt
inline|R|render/InlineImagePlacer.kt,link/InlineRefResolver.kt
inspect|P|health/LibraryHealthScan.kt,render/PageResidualMeasurer.kt
interline|R|compute/VerticalInterlinearNote.kt
justify|P|compute/LineBreakPolicy.kt
kerning|P|compute/TypographicRhythm.kt,compute/GlyphMetricsCache.kt
ladder|P|motion/MotionTierPolicy.kt,perf/SkyDegradeLadder.kt
ladder2|R|compute/ChapterNumbering.kt
layer|P|annotate/HighlightLayerGrouping.kt,layers/PlanetLayerStackArbiter.kt
linebreak|R|compute/LineBreakPolicy.kt
linemap|P|compute/ChapterAnchorIndex.kt,compute/CrossVersionLocator.kt
loupe|P|compute/ScrollZoomContract.kt
luma|P|theme/ContrastAudit.kt,render/NightShadeContract.kt
marginalia|R|compute/MarginNoteLayout.kt
marginnote|R|compute/MarginNoteLayout.kt
mark|N|
measure|R|compute/TextMetricsPort.kt,compute/GlyphMetricsCache.kt
metal|R|render/MetalSheenProfile.kt
metric|R|compute/TextMetricsPort.kt,compute/NumericAggregates.kt
motion|R|motion/MotionTierPolicy.kt,render/PageTurnMotionContract.kt
navstack|N|
notefall|R|compute/FootnoteFlow.kt
noteref|R|link/InlineRefResolver.kt
numbering2|R|caption/FigureCaptionResolver.kt,compute/ChapterNumbering.kt
orient|P|compute/HorizontalLayoutPolicy.kt,compute/VerticalPunctuationPolicy.kt
orphan|R|compute/HorizontalPaginationBudget.kt
outline|R|compute/CatalogTreeContract.kt,index/TocFlattener.kt
overlay|R|layers/PlanetLayerStackArbiter.kt,render/MaterialComposite.kt
pagecheck|P|health/LibraryHealthScan.kt,render/PageResidualMeasurer.kt
pagenum|R|render/PageNumberComposer.kt
paginate|R|compute/PaginationBudget.kt,compute/HorizontalPaginationBudget.kt,compute/VerticalPaginationBudget.kt
palette|R|theme/InkPaletteContract.kt,theme/ThemeTokenDerive.kt
paraspacing|R|compute/IndentHierarchy.kt,compute/ParagraphSegmenter.kt
piece|P|compute/PrefaceLayoutContract.kt
plate|P|compute/BookPlateLayout.kt,render/PageHeaderPlanner.kt
plateref|R|compute/PlateTextFlowArbiter.kt,render/InlineImagePlacer.kt
prefetch|R|cache/PrefetchWindowPlanner.kt,compute/ChapterPrefetchPolicy.kt
progress|R|compute/ReadingProgressMemo.kt,compute/ProgressNormalizeContract.kt
punctpress|R|compute/PunctuationPacing.kt,compute/VerticalPunctuationCompress.kt
qa|P|health/LibraryHealthScan.kt
quote|P|quote/QuoteCardLayout.kt,compute/IndentHierarchy.kt
range|P|note/HighlightIntervalResolver.kt,compute/NumericAggregates.kt
readpos|R|compute/ReadingProgressMemo.kt,compute/CrossVersionLocator.kt
readtime|R|compute/ReadingPaceEstimator.kt
rebalance|R|compute/LinePageAssembler.kt,compute/PaginationBudget.kt
reflow|R|compute/LayoutReflowAdjudicator.kt,compute/LayoutPipelineDirector.kt
register|N|
reposition|R|annotate/AnchorRelocator.kt,compute/CrossVersionLocator.kt
rhythm|R|compute/TypographicRhythm.kt
ribbon|N|
ruby|R|compute/AnnotationRubyLayout.kt,compute/VerticalRubyBandContract.kt
ruling|N|
running|R|render/PageHeaderPlanner.kt,render/PageNumberComposer.kt
scroll|R|compute/VisibleWindowMount.kt,compute/ScrollMountLayout.kt
scrolledge|R|render/PageCurlGeometry.kt,render/PageTurnMotionContract.kt
seal|R|compute/SealStampLayout.kt
searchhit|R|compute/SearchHitRanker.kt,compute/SearchSnippetBuilder.kt
selection|P|note/HighlightIntervalResolver.kt,host/interact/ReadingGestureContract.kt
sentbreak|R|compute/ProsodySentenceSplitter.kt
shadow|R|render/PageShadowContract.kt
sharecard|R|compute/ExcerptCardLayout.kt,quote/QuoteCardLayout.kt
sidenote|R|compute/MarginNoteLayout.kt
silk|R|render/SilkTextureContract.kt,render/SilkWeavePattern.kt,render/SilkVeilTransition.kt
splitpoint|R|compute/ChapterSplitContract.kt,export/ExportPlanner.kt
spread|R|render/PageCurlGeometry.kt,compute/DualColumnSync.kt
spring|N|
squeeze|R|compute/TypographicRhythm.kt,compute/VerticalPunctuationCompress.kt
style|R|preset/TypesetPresetResolver.kt,theme/ThemeTokenDerive.kt
symmetry|P|render/PageHeaderPlanner.kt
table|R|compute/TableGridLayout.kt,render/TableLayoutPlanner.kt,render/TablePageSplitter.kt
tapzone|P|host/interact/ReadingGestureContract.kt,host/interact/CardInteractionContract.kt
tatter|P|render/PaperAgingMark.kt
terrain|R|globe/TerrainElevationField.kt,globe/TerrainHillshade.kt,globe/TerrainMeshTiling.kt,sandbox/TerrainHeightSampler.kt
texture|R|render/PaperNoiseTexture.kt
theme|R|theme/ThemeTokenDerive.kt,theme/ContrastAudit.kt
thinout|R|globe/GraticuleDensityResolver.kt
thumb|P|thumb/CoverThumbPlanner.kt
timeline|R|campaign/BattleReplayTimeline.kt,campaign/TimelineTheaterArbiter.kt
titleblock|P|compute/PrefaceLayoutContract.kt,compute/BookPlateLayout.kt
toc|R|index/TocFlattener.kt,index/TocPositionTracker.kt,index/TocDriftRepairer.kt
topo|N|
transition|R|motion/MotionTierPolicy.kt,render/SilkVeilTransition.kt
tree|R|compute/CatalogTreeContract.kt,index/TocFlattener.kt
upright|R|compute/VerticalPunctuationPolicy.kt,compute/HorizontalLayoutPolicy.kt
verse|P|compute/ProsodySentenceSplitter.kt
vertical|R|compute/VerticalPaginationBudget.kt,compute/VerticalRubyBandContract.kt,compute/VerticalPunctuationPolicy.kt
warmap|R|globe/TerritoryLayerContract.kt|globe/RiverArrowGeometry.kt,globe/RoutePolyline.kt
waterprint|P|render/PaperNoiseTexture.kt
western|P|compute/LineBreakPolicy.kt
whitespace|P|compute/GridLayoutBudget.kt,compute/ColumnFlowBalance.kt
wordcount|R|compute/SearchSnippetBuilder.kt,compute/ReadingStatsAggregator.kt
xref|R|link/InlineRefResolver.kt,compute/ChapterAnchorIndex.kt
xrefit|R|link/InlineRefResolver.kt,compute/CrossVersionLocator.kt
zone|N|
"""

def kt(d):
    if not os.path.isdir(d): return []
    return sorted(f for f in os.listdir(d) if f.endswith('.kt'))

def lines(p):
    try: return sum(1 for _ in open(p,encoding='utf-8'))
    except: return -1

groups=[]; bad=[]
for raw in MAP.strip().splitlines():
    raw=raw.strip()
    if not raw: continue
    parts=raw.split('|')
    pkg, kind = parts[0], parts[1]
    bs = [x for x in (parts[2].split(',') if len(parts)>2 else []) if x]
    for b in bs:
        if not os.path.exists(os.path.join(B,b)): bad.append(f'{pkg} -> {b}')
    ap=os.path.join(A,pkg)
    af=kt(ap)
    alines=sum(lines(os.path.join(ap,f)) for f in af)
    at=kt(os.path.join(AT,pkg))
    atests=sum(open(os.path.join(AT,pkg,f),encoding='utf-8').read().count('@Test') for f in at)
    blines=sum(lines(os.path.join(B,b)) for b in bs)
    groups.append(dict(pkg=pkg,kind=kind,bs=bs,af=len(af),alines=alines,at=len(at),atests=atests,blines=blines))

print('组数',len(groups),'缺路径',len(bad))
for x in bad: print(' MISSING',x)
import json
json.dump(groups,open(os.path.join(os.path.dirname(__file__),'groups.json'),'w'),ensure_ascii=False,indent=1)
for k in 'RPN':
    g=[x for x in groups if x['kind']==k]
    print(k,'组',len(g),'A 件',sum(x['af'] for x in g),'A 行',sum(x['alines'] for x in g),'B 件',sum(len(x['bs']) for x in g),'B 行',sum(x['blines'] for x in g),'A断言',sum(x['atests'] for x in g))
