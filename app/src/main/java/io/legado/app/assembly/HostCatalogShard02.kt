// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard02 {
    val entries: List<HostEntry> = listOf(
        HostEntry(
            pkg = "io.legado.app.core.host.gestureblank",
            domain = "blank",
            displayName = "Gestureblank",
            modelFqcn = "io.legado.app.core.host.gestureblank.Blank2Kind",
            hostFqcn = "io.legado.app.core.host.gestureblank.GestureblankHost",
            statsFqcn = "io.legado.app.core.host.gestureblank.GestureblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gestureedge",
            domain = "misc",
            displayName = "Gestureedge",
            modelFqcn = "io.legado.app.core.host.gestureedge.EdgeState",
            hostFqcn = "io.legado.app.core.host.gestureedge.GestureedgeHost",
            statsFqcn = "io.legado.app.core.host.gestureedge.GestureedgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gestureedge2",
            domain = "misc",
            displayName = "Gestureedge2",
            modelFqcn = "io.legado.app.core.host.gestureedge2.Edge2Side",
            hostFqcn = "io.legado.app.core.host.gestureedge2.Gestureedge2Host",
            statsFqcn = "io.legado.app.core.host.gestureedge2.Gestureedge2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gesturepinch",
            domain = "misc",
            displayName = "Gesturepinch",
            modelFqcn = "io.legado.app.core.host.gesturepinch.PinchState",
            hostFqcn = "io.legado.app.core.host.gesturepinch.GesturepinchHost",
            statsFqcn = "io.legado.app.core.host.gesturepinch.GesturepinchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gestureswipe",
            domain = "misc",
            displayName = "Gestureswipe",
            modelFqcn = "io.legado.app.core.host.gestureswipe.SwipeDirection",
            hostFqcn = "io.legado.app.core.host.gestureswipe.GestureswipeHost",
            statsFqcn = "io.legado.app.core.host.gestureswipe.GestureswipeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gestureswipe2",
            domain = "misc",
            displayName = "Gestureswipe2",
            modelFqcn = "io.legado.app.core.host.gestureswipe2.Swipe2Direction",
            hostFqcn = "io.legado.app.core.host.gestureswipe2.Gestureswipe2Host",
            statsFqcn = "io.legado.app.core.host.gestureswipe2.Gestureswipe2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gesturetap",
            domain = "misc",
            displayName = "Gesturetap",
            modelFqcn = "io.legado.app.core.host.gesturetap.TapDecision",
            hostFqcn = "io.legado.app.core.host.gesturetap.GesturetapHost",
            statsFqcn = "io.legado.app.core.host.gesturetap.GesturetapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gesturetap2",
            domain = "misc",
            displayName = "Gesturetap2",
            modelFqcn = "io.legado.app.core.host.gesturetap2.Tap2Decision",
            hostFqcn = "io.legado.app.core.host.gesturetap2.Gesturetap2Host",
            statsFqcn = "io.legado.app.core.host.gesturetap2.Gesturetap2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gildedglow",
            domain = "misc",
            displayName = "Gilded Glow",
            modelFqcn = "io.legado.app.core.host.gildedglow.GlowMode",
            hostFqcn = "io.legado.app.core.host.gildedglow.GildedGlowHost",
            statsFqcn = "io.legado.app.core.host.gildedglow.GildedGlowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gildfinishstep",
            domain = "step",
            displayName = "Gildfinish Step",
            modelFqcn = "io.legado.app.core.host.gildfinishstep.GildfinishStepModel",
            hostFqcn = "io.legado.app.core.host.gildfinishstep.GildfinishStepHost",
            statsFqcn = "io.legado.app.core.host.gildfinishstep.GildfinishStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.giltblank",
            domain = "blank",
            displayName = "Giltblank",
            modelFqcn = "io.legado.app.core.host.giltblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.giltblank.GiltblankHost",
            statsFqcn = "io.legado.app.core.host.giltblank.GiltblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.giltburnish",
            domain = "misc",
            displayName = "Giltburnish",
            modelFqcn = "io.legado.app.core.host.giltburnish.BurnishInput",
            hostFqcn = "io.legado.app.core.host.giltburnish.GiltburnishHost",
            statsFqcn = "io.legado.app.core.host.giltburnish.GiltburnishStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.giltedge",
            domain = "misc",
            displayName = "Giltedge",
            modelFqcn = "io.legado.app.core.host.giltedge.EdgeInput",
            hostFqcn = "io.legado.app.core.host.giltedge.GiltedgeHost",
            statsFqcn = "io.legado.app.core.host.giltedge.GiltedgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.giltline",
            domain = "misc",
            displayName = "Giltline",
            modelFqcn = "io.legado.app.core.host.giltline.LineInput",
            hostFqcn = "io.legado.app.core.host.giltline.GiltlineHost",
            statsFqcn = "io.legado.app.core.host.giltline.GiltlineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glassbeadform",
            domain = "form",
            displayName = "Glassbeadform",
            modelFqcn = "io.legado.app.core.host.glassbeadform.FormInput",
            hostFqcn = "io.legado.app.core.host.glassbeadform.GlassbeadformHost",
            statsFqcn = "io.legado.app.core.host.glassbeadform.GlassbeadformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glazeinjectstep",
            domain = "step",
            displayName = "Glazeinjectstep",
            modelFqcn = "io.legado.app.core.host.glazeinjectstep.GlazeStage",
            hostFqcn = "io.legado.app.core.host.glazeinjectstep.GlazeinjectstepHost",
            statsFqcn = "io.legado.app.core.host.glazeinjectstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glazewashstep",
            domain = "step",
            displayName = "Glaze Wash Step",
            modelFqcn = "io.legado.app.core.host.glazewashstep.StepErrorCode",
            hostFqcn = "io.legado.app.core.host.glazewashstep.GlazeWashStepHost",
            statsFqcn = "io.legado.app.core.host.glazewashstep.GlazeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glazeweight",
            domain = "weight",
            displayName = "Glaze Weight",
            modelFqcn = "io.legado.app.core.host.glazeweight.GlazeWeightScheme",
            hostFqcn = "io.legado.app.core.host.glazeweight.GlazeWeightHost",
            statsFqcn = "io.legado.app.core.host.glazeweight.GlazeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glossstep",
            domain = "step",
            displayName = "Rust Step",
            modelFqcn = "io.legado.app.core.host.glossstep.RustStepModel",
            hostFqcn = "io.legado.app.core.host.glossstep.RustStepHost",
            statsFqcn = "io.legado.app.core.host.glossstep.RustStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glossweight",
            domain = "weight",
            displayName = "Gloss Weight",
            modelFqcn = "io.legado.app.core.host.glossweight.GlossEntry",
            hostFqcn = "io.legado.app.core.host.glossweight.GlossWeightHost",
            statsFqcn = "io.legado.app.core.host.glossweight.GlossWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glowweight",
            domain = "weight",
            displayName = "Glow Weight",
            modelFqcn = "io.legado.app.core.host.glowweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.glowweight.GlowWeightHost",
            statsFqcn = "io.legado.app.core.host.glowweight.GlowWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gluebed",
            domain = "misc",
            displayName = "Gluebed",
            modelFqcn = "io.legado.app.core.host.gluebed.BedOut",
            hostFqcn = "io.legado.app.core.host.gluebed.GluebedHost",
            statsFqcn = "io.legado.app.core.host.gluebed.GluebedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glueblank",
            domain = "blank",
            displayName = "Glueblank",
            modelFqcn = "io.legado.app.core.host.glueblank.GlueblankOut",
            hostFqcn = "io.legado.app.core.host.glueblank.GlueblankHost",
            statsFqcn = "io.legado.app.core.host.glueblank.GlueblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gluecure",
            domain = "misc",
            displayName = "Gluecure",
            modelFqcn = "io.legado.app.core.host.gluecure.CureOut",
            hostFqcn = "io.legado.app.core.host.gluecure.GluecureHost",
            statsFqcn = "io.legado.app.core.host.gluecure.GluecureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gluegrip",
            domain = "misc",
            displayName = "Gluegrip",
            modelFqcn = "io.legado.app.core.host.gluegrip.GripOut",
            hostFqcn = "io.legado.app.core.host.gluegrip.GluegripHost",
            statsFqcn = "io.legado.app.core.host.gluegrip.GluegripStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glyphfallback",
            domain = "misc",
            displayName = "Glyphfallback",
            modelFqcn = "io.legado.app.core.host.glyphfallback.GlyphSlot",
            hostFqcn = "io.legado.app.core.host.glyphfallback.GlyphfallbackHost",
            statsFqcn = "io.legado.app.core.host.glyphfallback.GlyphfallbackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glyphfit",
            domain = "misc",
            displayName = "Glyphfit",
            modelFqcn = "io.legado.app.core.host.glyphfit.GlyphfitClass",
            hostFqcn = "io.legado.app.core.host.glyphfit.GlyphfitHost",
            statsFqcn = "io.legado.app.core.host.glyphfit.GlyphfitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glyphscale",
            domain = "misc",
            displayName = "Glyphscale",
            modelFqcn = "io.legado.app.core.host.glyphscale.ScaleQuery",
            hostFqcn = "io.legado.app.core.host.glyphscale.GlyphscaleHost",
            statsFqcn = "io.legado.app.core.host.glyphscale.GlyphscaleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.glyphweight",
            domain = "weight",
            displayName = "Glyphweight",
            modelFqcn = "io.legado.app.core.host.glyphweight.WeightGrade",
            hostFqcn = "io.legado.app.core.host.glyphweight.GlyphweightHost",
            statsFqcn = "io.legado.app.core.host.glyphweight.GlyphweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalbadge",
            domain = "misc",
            displayName = "Goalbadge",
            modelFqcn = "io.legado.app.core.host.goalbadge.BadgeId",
            hostFqcn = "io.legado.app.core.host.goalbadge.GoalbadgeHost",
            statsFqcn = "io.legado.app.core.host.goalbadge.GoalbadgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalblank",
            domain = "blank",
            displayName = "Goalblank",
            modelFqcn = "io.legado.app.core.host.goalblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.goalblank.GoalblankHost",
            statsFqcn = "io.legado.app.core.host.goalblank.GoalblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalchain",
            domain = "misc",
            displayName = "Goalchain",
            modelFqcn = "io.legado.app.core.host.goalchain.ChainDay",
            hostFqcn = "io.legado.app.core.host.goalchain.GoalchainHost",
            statsFqcn = "io.legado.app.core.host.goalchain.GoalchainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalday",
            domain = "misc",
            displayName = "Goalday",
            modelFqcn = "io.legado.app.core.host.goalday.DayInput",
            hostFqcn = "io.legado.app.core.host.goalday.GoaldayHost",
            statsFqcn = "io.legado.app.core.host.goalday.GoaldayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalnote",
            domain = "note",
            displayName = "Goalnote",
            modelFqcn = "io.legado.app.core.host.goalnote.WeekData",
            hostFqcn = "io.legado.app.core.host.goalnote.GoalnoteHost",
            statsFqcn = "io.legado.app.core.host.goalnote.GoalnoteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalpace",
            domain = "misc",
            displayName = "Goalpace",
            modelFqcn = "io.legado.app.core.host.goalpace.PaceTarget",
            hostFqcn = "io.legado.app.core.host.goalpace.GoalpaceHost",
            statsFqcn = "io.legado.app.core.host.goalpace.GoalpaceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalstreak",
            domain = "misc",
            displayName = "Goalstreak",
            modelFqcn = "io.legado.app.core.host.goalstreak.StreakEntry",
            hostFqcn = "io.legado.app.core.host.goalstreak.GoalstreakHost",
            statsFqcn = "io.legado.app.core.host.goalstreak.GoalstreakStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goalweek",
            domain = "misc",
            displayName = "Goalweek",
            modelFqcn = "io.legado.app.core.host.goalweek.WeekEntry",
            hostFqcn = "io.legado.app.core.host.goalweek.GoalweekHost",
            statsFqcn = "io.legado.app.core.host.goalweek.GoalweekStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goldleaf",
            domain = "misc",
            displayName = "Goldleaf",
            modelFqcn = "io.legado.app.core.host.goldleaf.LeafPatch",
            hostFqcn = "io.legado.app.core.host.goldleaf.GoldleafHost",
            statsFqcn = "io.legado.app.core.host.goldleaf.GoldleafStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gooseblank",
            domain = "blank",
            displayName = "Gooseblank",
            modelFqcn = "io.legado.app.core.host.gooseblank.BlankResult",
            hostFqcn = "io.legado.app.core.host.gooseblank.GooseblankHost",
            statsFqcn = "io.legado.app.core.host.gooseblank.GooseblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gooseform",
            domain = "form",
            displayName = "Gooseform",
            modelFqcn = "io.legado.app.core.host.gooseform.FormResult",
            hostFqcn = "io.legado.app.core.host.gooseform.GooseformHost",
            statsFqcn = "io.legado.app.core.host.gooseform.GooseformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.goosestep",
            domain = "step",
            displayName = "Goosestep",
            modelFqcn = "io.legado.app.core.host.goosestep.StepResult",
            hostFqcn = "io.legado.app.core.host.goosestep.GoosestepHost",
            statsFqcn = "io.legado.app.core.host.goosestep.GoosestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gooseweight",
            domain = "weight",
            displayName = "Gooseweight",
            modelFqcn = "io.legado.app.core.host.gooseweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.gooseweight.GooseweightHost",
            statsFqcn = "io.legado.app.core.host.gooseweight.GooseweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainblank",
            domain = "blank",
            displayName = "Grainblank",
            modelFqcn = "io.legado.app.core.host.grainblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.grainblank.GrainblankHost",
            statsFqcn = "io.legado.app.core.host.grainblank.GrainblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainbreakblank",
            domain = "blank",
            displayName = "Grainbreak Blank",
            modelFqcn = "io.legado.app.core.host.grainbreakblank.GrainbreakBlankCase",
            hostFqcn = "io.legado.app.core.host.grainbreakblank.GrainbreakBlankHost",
            statsFqcn = "io.legado.app.core.host.grainbreakblank.GrainbreakBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainmatchweight",
            domain = "weight",
            displayName = "Grain Match Weight",
            modelFqcn = "io.legado.app.core.host.grainmatchweight.GrainMatchWeightModel",
            hostFqcn = "io.legado.app.core.host.grainmatchweight.GrainMatchWeightHost",
            statsFqcn = "io.legado.app.core.host.grainmatchweight.GrainMatchWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainpress",
            domain = "misc",
            displayName = "Grainpress",
            modelFqcn = "io.legado.app.core.host.grainpress.GrainpressMark",
            hostFqcn = "io.legado.app.core.host.grainpress.GrainpressHost",
            statsFqcn = "io.legado.app.core.host.grainpress.GrainpressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainseed",
            domain = "misc",
            displayName = "Grainseed",
            modelFqcn = "io.legado.app.core.host.grainseed.GrainseedMark",
            hostFqcn = "io.legado.app.core.host.grainseed.GrainseedHost",
            statsFqcn = "io.legado.app.core.host.grainseed.GrainseedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grainwave",
            domain = "misc",
            displayName = "Grainwave",
            modelFqcn = "io.legado.app.core.host.grainwave.GrainwaveMark",
            hostFqcn = "io.legado.app.core.host.grainwave.GrainwaveHost",
            statsFqcn = "io.legado.app.core.host.grainwave.GrainwaveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.granaryblank",
            domain = "blank",
            displayName = "Granary Blank",
            modelFqcn = "io.legado.app.core.host.granaryblank.GranaryBlankKind",
            hostFqcn = "io.legado.app.core.host.granaryblank.GranaryBlankHost",
            statsFqcn = "io.legado.app.core.host.granaryblank.GranaryBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gridblank",
            domain = "blank",
            displayName = "Gridblank",
            modelFqcn = "io.legado.app.core.host.gridblank.GridblankInput",
            hostFqcn = "io.legado.app.core.host.gridblank.GridblankHost",
            statsFqcn = "io.legado.app.core.host.gridblank.GridblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gridcell",
            domain = "misc",
            displayName = "Gridcell",
            modelFqcn = "io.legado.app.core.host.gridcell.CellSpec",
            hostFqcn = "io.legado.app.core.host.gridcell.GridcellHost",
            statsFqcn = "io.legado.app.core.host.gridcell.GridcellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.griddepth",
            domain = "misc",
            displayName = "Griddepth",
            modelFqcn = "io.legado.app.core.host.griddepth.DepthSpec",
            hostFqcn = "io.legado.app.core.host.griddepth.GriddepthHost",
            statsFqcn = "io.legado.app.core.host.griddepth.GriddepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gridshift",
            domain = "misc",
            displayName = "Gridshift",
            modelFqcn = "io.legado.app.core.host.gridshift.ShiftSpec",
            hostFqcn = "io.legado.app.core.host.gridshift.GridshiftHost",
            statsFqcn = "io.legado.app.core.host.gridshift.GridshiftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grindbevelweight",
            domain = "weight",
            displayName = "Sword Rank",
            modelFqcn = "io.legado.app.core.host.grindbevelweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.grindbevelweight.SwordRankHost",
            statsFqcn = "io.legado.app.core.host.grindbevelweight.RankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.grindstonestep",
            domain = "step",
            displayName = "Grindstonestep",
            modelFqcn = "io.legado.app.core.host.grindstonestep.StepErrorCode",
            hostFqcn = "io.legado.app.core.host.grindstonestep.GrindstonestepHost",
            statsFqcn = "io.legado.app.core.host.grindstonestep.GrindstonestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.griphandleweight",
            domain = "weight",
            displayName = "Griphandle Weight",
            modelFqcn = "io.legado.app.core.host.griphandleweight.GriphandleWeightItem",
            hostFqcn = "io.legado.app.core.host.griphandleweight.GriphandleWeightHost",
            statsFqcn = "io.legado.app.core.host.griphandleweight.GriphandleWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gristflowweight",
            domain = "weight",
            displayName = "Gristflowweight",
            modelFqcn = "io.legado.app.core.host.gristflowweight.WeightBound",
            hostFqcn = "io.legado.app.core.host.gristflowweight.GristflowweightHost",
            statsFqcn = "io.legado.app.core.host.gristflowweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gritcheckblank",
            domain = "blank",
            displayName = "Gritcheckblank",
            modelFqcn = "io.legado.app.core.host.gritcheckblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.gritcheckblank.GritcheckblankHost",
            statsFqcn = "io.legado.app.core.host.gritcheckblank.GritcheckblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gritgradestep",
            domain = "step",
            displayName = "Gritgradestep",
            modelFqcn = "io.legado.app.core.host.gritgradestep.StepTier",
            hostFqcn = "io.legado.app.core.host.gritgradestep.GritgradestepHost",
            statsFqcn = "io.legado.app.core.host.gritgradestep.GritgradestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gritweight",
            domain = "weight",
            displayName = "Grit Weight",
            modelFqcn = "io.legado.app.core.host.gritweight.WeightError",
            hostFqcn = "io.legado.app.core.host.gritweight.GritWeightHost",
            statsFqcn = "io.legado.app.core.host.gritweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.guqinform",
            domain = "form",
            displayName = "Guqin Form",
            modelFqcn = "io.legado.app.core.host.guqinform.StringSample",
            hostFqcn = "io.legado.app.core.host.guqinform.GuqinFormHost",
            statsFqcn = "io.legado.app.core.host.guqinform.GuqinFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.guqinslabform",
            domain = "form",
            displayName = "Guqinslab Form",
            modelFqcn = "io.legado.app.core.host.guqinslabform.GuqinslabFormSpec",
            hostFqcn = "io.legado.app.core.host.guqinslabform.GuqinslabFormHost",
            statsFqcn = "io.legado.app.core.host.guqinslabform.GuqinslabFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gutterauto",
            domain = "misc",
            displayName = "Gutter Auto",
            modelFqcn = "io.legado.app.core.host.gutterauto.GutterAutoModel",
            hostFqcn = "io.legado.app.core.host.gutterauto.GutterAutoHost",
            statsFqcn = "io.legado.app.core.host.gutterauto.GutterAutoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gutterblank",
            domain = "blank",
            displayName = "Gutter Blank",
            modelFqcn = "io.legado.app.core.host.gutterblank.GutterBlankModel",
            hostFqcn = "io.legado.app.core.host.gutterblank.GutterBlankHost",
            statsFqcn = "io.legado.app.core.host.gutterblank.GutterBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gutterline",
            domain = "misc",
            displayName = "Gutter Line",
            modelFqcn = "io.legado.app.core.host.gutterline.GutterLineModel",
            hostFqcn = "io.legado.app.core.host.gutterline.GutterLineHost",
            statsFqcn = "io.legado.app.core.host.gutterline.GutterLineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.guttermargin",
            domain = "misc",
            displayName = "Gutter Margin",
            modelFqcn = "io.legado.app.core.host.guttermargin.GutterMarginModel",
            hostFqcn = "io.legado.app.core.host.guttermargin.GutterMarginHost",
            statsFqcn = "io.legado.app.core.host.guttermargin.GutterMarginStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hairpinblank",
            domain = "blank",
            displayName = "Hairpinblank",
            modelFqcn = "io.legado.app.core.host.hairpinblank.HairpinblankModel",
            hostFqcn = "io.legado.app.core.host.hairpinblank.HairpinblankHost",
            statsFqcn = "io.legado.app.core.host.hairpinblank.HairpinblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hairtipstep",
            domain = "step",
            displayName = "Hairtipstep",
            modelFqcn = "io.legado.app.core.host.hairtipstep.StepReason",
            hostFqcn = "io.legado.app.core.host.hairtipstep.HairtipstepHost",
            statsFqcn = "io.legado.app.core.host.hairtipstep.HairtipstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hammerheadblank",
            domain = "blank",
            displayName = "Hammerheadblank",
            modelFqcn = "io.legado.app.core.host.hammerheadblank.BlankScenario",
            hostFqcn = "io.legado.app.core.host.hammerheadblank.HammerheadblankHost",
            statsFqcn = "io.legado.app.core.host.hammerheadblank.HammerheadblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.handdrumform",
            domain = "form",
            displayName = "Handdrum Form",
            modelFqcn = "io.legado.app.core.host.handdrumform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.handdrumform.HanddrumFormHost",
            statsFqcn = "io.legado.app.core.host.handdrumform.HanddrumFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.handlebreakblank",
            domain = "blank",
            displayName = "Handlebreakblank",
            modelFqcn = "io.legado.app.core.host.handlebreakblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.handlebreakblank.HandlebreakblankHost",
            statsFqcn = "io.legado.app.core.host.handlebreakblank.HandlebreakblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hapticplan",
            domain = "misc",
            displayName = "Haptic Plan",
            modelFqcn = "io.legado.app.core.host.hapticplan.HapticKind",
            hostFqcn = "io.legado.app.core.host.hapticplan.HapticPlanHost",
            statsFqcn = "io.legado.app.core.host.hapticplan.HapticPlanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hatweavestep",
            domain = "step",
            displayName = "Hatweavestep",
            modelFqcn = "io.legado.app.core.host.hatweavestep.StepStage",
            hostFqcn = "io.legado.app.core.host.hatweavestep.HatweavestepHost",
            statsFqcn = "io.legado.app.core.host.hatweavestep.HatweavestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hblank",
            domain = "blank",
            displayName = "Hblank",
            modelFqcn = "io.legado.app.core.host.hblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.hblank.HblankHost",
            statsFqcn = "io.legado.app.core.host.hblank.HblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heatblank",
            domain = "blank",
            displayName = "Heat Blank",
            modelFqcn = "io.legado.app.core.host.heatblank.HeatBlankModel",
            hostFqcn = "io.legado.app.core.host.heatblank.HeatBlankHost",
            statsFqcn = "io.legado.app.core.host.heatblank.HeatBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heatcell",
            domain = "misc",
            displayName = "Heat Cell",
            modelFqcn = "io.legado.app.core.host.heatcell.HeatCellModel",
            hostFqcn = "io.legado.app.core.host.heatcell.HeatCellHost",
            statsFqcn = "io.legado.app.core.host.heatcell.HeatCellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heatday",
            domain = "misc",
            displayName = "Heat Day",
            modelFqcn = "io.legado.app.core.host.heatday.HeatDayModel",
            hostFqcn = "io.legado.app.core.host.heatday.HeatDayHost",
            statsFqcn = "io.legado.app.core.host.heatday.HeatDayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heatgrid",
            domain = "misc",
            displayName = "Heat Grid",
            modelFqcn = "io.legado.app.core.host.heatgrid.HeatGridModel",
            hostFqcn = "io.legado.app.core.host.heatgrid.HeatGridHost",
            statsFqcn = "io.legado.app.core.host.heatgrid.HeatGridStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heatspreadweight",
            domain = "weight",
            displayName = "Heat Spread Weight",
            modelFqcn = "io.legado.app.core.host.heatspreadweight.HeatSpreadWeightItem",
            hostFqcn = "io.legado.app.core.host.heatspreadweight.HeatSpreadWeightHost",
            statsFqcn = "io.legado.app.core.host.heatspreadweight.HeatSpreadWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heddlestep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.heddlestep.StepModel",
            hostFqcn = "io.legado.app.core.host.heddlestep.StepHost",
            statsFqcn = "io.legado.app.core.host.heddlestep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heelwear",
            domain = "misc",
            displayName = "Heel Wear",
            modelFqcn = "io.legado.app.core.host.heelwear.BlankKind",
            hostFqcn = "io.legado.app.core.host.heelwear.HeelWearHost",
            statsFqcn = "io.legado.app.core.host.heelwear.HeelWearStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.heftstonestep",
            domain = "step",
            displayName = "Heftstone Step",
            modelFqcn = "io.legado.app.core.host.heftstonestep.HeftstoneStepModel",
            hostFqcn = "io.legado.app.core.host.heftstonestep.HeftstoneStepHost",
            statsFqcn = "io.legado.app.core.host.heftstonestep.HeftstoneStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.helmetstep",
            domain = "step",
            displayName = "Helmet Step",
            modelFqcn = "io.legado.app.core.host.helmetstep.HelmetStepErrorCode",
            hostFqcn = "io.legado.app.core.host.helmetstep.HelmetStepHost",
            statsFqcn = "io.legado.app.core.host.helmetstep.HelmetStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.herbjarblank",
            domain = "blank",
            displayName = "Herbjarblank",
            modelFqcn = "io.legado.app.core.host.herbjarblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.herbjarblank.HerbjarblankHost",
            statsFqcn = "io.legado.app.core.host.herbjarblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.herbmillform",
            domain = "form",
            displayName = "Herbmillform",
            modelFqcn = "io.legado.app.core.host.herbmillform.HerbmillformInput",
            hostFqcn = "io.legado.app.core.host.herbmillform.HerbmillformHost",
            statsFqcn = "io.legado.app.core.host.herbmillform.HerbmillformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.herbplotform",
            domain = "form",
            displayName = "Herbplotform",
            modelFqcn = "io.legado.app.core.host.herbplotform.PlotErr",
            hostFqcn = "io.legado.app.core.host.herbplotform.HerbplotformHost",
            statsFqcn = "io.legado.app.core.host.herbplotform.PlotFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.herbstep",
            domain = "step",
            displayName = "Herbstep",
            modelFqcn = "io.legado.app.core.host.herbstep.HerbStepTier",
            hostFqcn = "io.legado.app.core.host.herbstep.HerbstepHost",
            statsFqcn = "io.legado.app.core.host.herbstep.HerbStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hexagramstep",
            domain = "step",
            displayName = "Hexagram Step",
            modelFqcn = "io.legado.app.core.host.hexagramstep.HexagramStage",
            hostFqcn = "io.legado.app.core.host.hexagramstep.HexagramStepHost",
            statsFqcn = "io.legado.app.core.host.hexagramstep.HexagramStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.highlightmerge",
            domain = "misc",
            displayName = "Highlightmerge",
            modelFqcn = "io.legado.app.core.host.highlightmerge.HighlightMark",
            hostFqcn = "io.legado.app.core.host.highlightmerge.HighlightmergeHost",
            statsFqcn = "io.legado.app.core.host.highlightmerge.HighlightmergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hiltsocketblank",
            domain = "blank",
            displayName = "Sword Fallback",
            modelFqcn = "io.legado.app.core.host.hiltsocketblank.FallbackKind",
            hostFqcn = "io.legado.app.core.host.hiltsocketblank.SwordFallbackHost",
            statsFqcn = "io.legado.app.core.host.hiltsocketblank.FallbackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hingealign",
            domain = "misc",
            displayName = "Hingealign",
            modelFqcn = "io.legado.app.core.host.hingealign.HingealignInput",
            hostFqcn = "io.legado.app.core.host.hingealign.HingealignHost",
            statsFqcn = "io.legado.app.core.host.hingealign.HingealignStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hingeblank",
            domain = "blank",
            displayName = "Hingeblank",
            modelFqcn = "io.legado.app.core.host.hingeblank.HingeblankInput",
            hostFqcn = "io.legado.app.core.host.hingeblank.HingeblankHost",
            statsFqcn = "io.legado.app.core.host.hingeblank.HingeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hingegroove",
            domain = "misc",
            displayName = "Hingegroove",
            modelFqcn = "io.legado.app.core.host.hingegroove.HingegrooveInput",
            hostFqcn = "io.legado.app.core.host.hingegroove.HingegrooveHost",
            statsFqcn = "io.legado.app.core.host.hingegroove.HingegrooveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hingeleafblank",
            domain = "blank",
            displayName = "Hinge Leaf Blank",
            modelFqcn = "io.legado.app.core.host.hingeleafblank.HingeLeafBlankCategory",
            hostFqcn = "io.legado.app.core.host.hingeleafblank.HingeLeafBlankHost",
            statsFqcn = "io.legado.app.core.host.hingeleafblank.HingeLeafBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hingeswing",
            domain = "misc",
            displayName = "Hingeswing",
            modelFqcn = "io.legado.app.core.host.hingeswing.HingeswingInput",
            hostFqcn = "io.legado.app.core.host.hingeswing.HingeswingHost",
            statsFqcn = "io.legado.app.core.host.hingeswing.HingeswingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hitblank",
            domain = "blank",
            displayName = "Hitblank",
            modelFqcn = "io.legado.app.core.host.hitblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.hitblank.HitblankHost",
            statsFqcn = "io.legado.app.core.host.hitblank.HitblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hitjump",
            domain = "misc",
            displayName = "Hitjump",
            modelFqcn = "io.legado.app.core.host.hitjump.JumpHit",
            hostFqcn = "io.legado.app.core.host.hitjump.HitjumpHost",
            statsFqcn = "io.legado.app.core.host.hitjump.HitjumpStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hitlist",
            domain = "list",
            displayName = "Hitlist",
            modelFqcn = "io.legado.app.core.host.hitlist.ListSpan",
            hostFqcn = "io.legado.app.core.host.hitlist.HitlistHost",
            statsFqcn = "io.legado.app.core.host.hitlist.HitlistStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hitspan",
            domain = "misc",
            displayName = "Hitspan",
            modelFqcn = "io.legado.app.core.host.hitspan.HitSpan",
            hostFqcn = "io.legado.app.core.host.hitspan.HitspanHost",
            statsFqcn = "io.legado.app.core.host.hitspan.HitspanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hmark",
            domain = "misc",
            displayName = "Hmark",
            modelFqcn = "io.legado.app.core.host.hmark.MarkInput",
            hostFqcn = "io.legado.app.core.host.hmark.HmarkHost",
            statsFqcn = "io.legado.app.core.host.hmark.HmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.holdwaterweight",
            domain = "weight",
            displayName = "Hold Water Weight",
            modelFqcn = "io.legado.app.core.host.holdwaterweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.holdwaterweight.HoldWaterWeightHost",
            statsFqcn = "io.legado.app.core.host.holdwaterweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hollowcarvestep",
            domain = "step",
            displayName = "Hollow Carve Step",
            modelFqcn = "io.legado.app.core.host.hollowcarvestep.HollowCarveStepModel",
            hostFqcn = "io.legado.app.core.host.hollowcarvestep.HollowCarveStepHost",
            statsFqcn = "io.legado.app.core.host.hollowcarvestep.HollowCarveStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hollowsole",
            domain = "misc",
            displayName = "Hollow Sole",
            modelFqcn = "io.legado.app.core.host.hollowsole.ToothStage",
            hostFqcn = "io.legado.app.core.host.hollowsole.HollowSoleHost",
            statsFqcn = "io.legado.app.core.host.hollowsole.HollowSoleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hollowspotblank",
            domain = "blank",
            displayName = "Hollowspotblank",
            modelFqcn = "io.legado.app.core.host.hollowspotblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.hollowspotblank.HollowspotblankHost",
            statsFqcn = "io.legado.app.core.host.hollowspotblank.HollowspotblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hoopbindstep",
            domain = "step",
            displayName = "Hoop Bind Step",
            modelFqcn = "io.legado.app.core.host.hoopbindstep.HoopStage",
            hostFqcn = "io.legado.app.core.host.hoopbindstep.HoopBindStepHost",
            statsFqcn = "io.legado.app.core.host.hoopbindstep.HoopStageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hoopframeblank",
            domain = "blank",
            displayName = "Hoopframeblank",
            modelFqcn = "io.legado.app.core.host.hoopframeblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.hoopframeblank.HoopframeblankHost",
            statsFqcn = "io.legado.app.core.host.hoopframeblank.HoopframeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hourglassweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.hourglassweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.hourglassweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.hourglassweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hpreset",
            domain = "misc",
            displayName = "Hpreset",
            modelFqcn = "io.legado.app.core.host.hpreset.PresetInput",
            hostFqcn = "io.legado.app.core.host.hpreset.HpresetHost",
            statsFqcn = "io.legado.app.core.host.hpreset.HpresetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.htheme",
            domain = "misc",
            displayName = "Htheme",
            modelFqcn = "io.legado.app.core.host.htheme.ThemeInput",
            hostFqcn = "io.legado.app.core.host.htheme.HthemeHost",
            statsFqcn = "io.legado.app.core.host.htheme.HthemeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.hucksterblank",
            domain = "blank",
            displayName = "Hucksterblank",
            modelFqcn = "io.legado.app.core.host.hucksterblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.hucksterblank.HucksterblankHost",
            statsFqcn = "io.legado.app.core.host.hucksterblank.HucksterblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.huskpeelstep",
            domain = "step",
            displayName = "Huskpeel Step",
            modelFqcn = "io.legado.app.core.host.huskpeelstep.HuskpeelStage",
            hostFqcn = "io.legado.app.core.host.huskpeelstep.HuskpeelStepHost",
            statsFqcn = "io.legado.app.core.host.huskpeelstep.HuskpeelStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.i18nfallback",
            domain = "misc",
            displayName = "I18nfallback",
            modelFqcn = "io.legado.app.core.host.i18nfallback.LocaleRequest",
            hostFqcn = "io.legado.app.core.host.i18nfallback.I18nfallbackHost",
            statsFqcn = "io.legado.app.core.host.i18nfallback.FallbackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.i18nplurals",
            domain = "misc",
            displayName = "I18nplurals",
            modelFqcn = "io.legado.app.core.host.i18nplurals.PluralRequest",
            hostFqcn = "io.legado.app.core.host.i18nplurals.I18npluralsHost",
            statsFqcn = "io.legado.app.core.host.i18nplurals.PluralStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.i18nterm",
            domain = "misc",
            displayName = "I18nterm",
            modelFqcn = "io.legado.app.core.host.i18nterm.TermEntry",
            hostFqcn = "io.legado.app.core.host.i18nterm.I18ntermHost",
            statsFqcn = "io.legado.app.core.host.i18nterm.TermStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.i18nwrap",
            domain = "misc",
            displayName = "I18nwrap",
            modelFqcn = "io.legado.app.core.host.i18nwrap.WrapRequest",
            hostFqcn = "io.legado.app.core.host.i18nwrap.I18nwrapHost",
            statsFqcn = "io.legado.app.core.host.i18nwrap.WrapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.importcheck",
            domain = "misc",
            displayName = "Importcheck",
            modelFqcn = "io.legado.app.core.host.importcheck.ImportcheckVerdict",
            hostFqcn = "io.legado.app.core.host.importcheck.ImportcheckHost",
            statsFqcn = "io.legado.app.core.host.importcheck.ImportcheckStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.importfail",
            domain = "misc",
            displayName = "Importfail",
            modelFqcn = "io.legado.app.core.host.importfail.FailCategory",
            hostFqcn = "io.legado.app.core.host.importfail.ImportfailHost",
            statsFqcn = "io.legado.app.core.host.importfail.ImportfailStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.importmap",
            domain = "map",
            displayName = "Importmap",
            modelFqcn = "io.legado.app.core.host.importmap.ImportmapVerdict",
            hostFqcn = "io.legado.app.core.host.importmap.ImportmapHost",
            statsFqcn = "io.legado.app.core.host.importmap.ImportmapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.importqueue",
            domain = "misc",
            displayName = "Import Queue",
            modelFqcn = "io.legado.app.core.host.importqueue.ImportStatus",
            hostFqcn = "io.legado.app.core.host.importqueue.ImportQueueHost",
            statsFqcn = "io.legado.app.core.host.importqueue.ImportQueueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.importstage",
            domain = "misc",
            displayName = "Importstage",
            modelFqcn = "io.legado.app.core.host.importstage.ImportstageStage",
            hostFqcn = "io.legado.app.core.host.importstage.ImportstageHost",
            statsFqcn = "io.legado.app.core.host.importstage.ImportstageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.impressionweight",
            domain = "weight",
            displayName = "Impression Weight",
            modelFqcn = "io.legado.app.core.host.impressionweight.ImpressionPlate",
            hostFqcn = "io.legado.app.core.host.impressionweight.ImpressionWeightHost",
            statsFqcn = "io.legado.app.core.host.impressionweight.ImpressionWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.incensemoldform",
            domain = "form",
            displayName = "Incense Mold Form",
            modelFqcn = "io.legado.app.core.host.incensemoldform.MoldFormError",
            hostFqcn = "io.legado.app.core.host.incensemoldform.IncenseMoldFormHost",
            statsFqcn = "io.legado.app.core.host.incensemoldform.MoldFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.incensestep",
            domain = "step",
            displayName = "Incense Step",
            modelFqcn = "io.legado.app.core.host.incensestep.IncenseStepError",
            hostFqcn = "io.legado.app.core.host.incensestep.IncenseStepHost",
            statsFqcn = "io.legado.app.core.host.incensestep.IncenseStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inchruleblank",
            domain = "blank",
            displayName = "Inchrule Blank",
            modelFqcn = "io.legado.app.core.host.inchruleblank.InchruleBlankCase",
            hostFqcn = "io.legado.app.core.host.inchruleblank.InchruleBlankHost",
            statsFqcn = "io.legado.app.core.host.inchruleblank.InchruleBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.incisecraftstep",
            domain = "step",
            displayName = "Incisecraft Step",
            modelFqcn = "io.legado.app.core.host.incisecraftstep.IncisecraftStepCode",
            hostFqcn = "io.legado.app.core.host.incisecraftstep.IncisecraftStepHost",
            statsFqcn = "io.legado.app.core.host.incisecraftstep.IncisecraftStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.indigovatform",
            domain = "form",
            displayName = "Indigovatform",
            modelFqcn = "io.legado.app.core.host.indigovatform.VatFormInput",
            hostFqcn = "io.legado.app.core.host.indigovatform.IndigovatformHost",
            statsFqcn = "io.legado.app.core.host.indigovatform.VatFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ingotblank",
            domain = "blank",
            displayName = "Ingot Blank",
            modelFqcn = "io.legado.app.core.host.ingotblank.IngotBlankKind",
            hostFqcn = "io.legado.app.core.host.ingotblank.IngotBlankHost",
            statsFqcn = "io.legado.app.core.host.ingotblank.IngotBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkalizarin",
            domain = "misc",
            displayName = "Inkalizarin",
            modelFqcn = "io.legado.app.core.host.inkalizarin.AlizarinStage",
            hostFqcn = "io.legado.app.core.host.inkalizarin.InkalizarinHost",
            statsFqcn = "io.legado.app.core.host.inkalizarin.InkalizarinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkantimony",
            domain = "misc",
            displayName = "Inkantimony",
            modelFqcn = "io.legado.app.core.host.inkantimony.AntimonySpec",
            hostFqcn = "io.legado.app.core.host.inkantimony.InkantimonyHost",
            statsFqcn = "io.legado.app.core.host.inkantimony.InkantimonyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkapricot",
            domain = "misc",
            displayName = "Inkapricot",
            modelFqcn = "io.legado.app.core.host.inkapricot.ApricotSpec",
            hostFqcn = "io.legado.app.core.host.inkapricot.InkapricotHost",
            statsFqcn = "io.legado.app.core.host.inkapricot.InkapricotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkarchil",
            domain = "misc",
            displayName = "Inkarchil",
            modelFqcn = "io.legado.app.core.host.inkarchil.FiberSample",
            hostFqcn = "io.legado.app.core.host.inkarchil.InkarchilHost",
            statsFqcn = "io.legado.app.core.host.inkarchil.InkarchilStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkashen",
            domain = "misc",
            displayName = "Inkashen",
            modelFqcn = "io.legado.app.core.host.inkashen.AshenSpec",
            hostFqcn = "io.legado.app.core.host.inkashen.InkashenHost",
            statsFqcn = "io.legado.app.core.host.inkashen.InkashenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkasphalt",
            domain = "misc",
            displayName = "Inkasphalt",
            modelFqcn = "io.legado.app.core.host.inkasphalt.AsphaltSpec",
            hostFqcn = "io.legado.app.core.host.inkasphalt.InkasphaltHost",
            statsFqcn = "io.legado.app.core.host.inkasphalt.InkasphaltStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkazurite",
            domain = "misc",
            displayName = "Inkazurite",
            modelFqcn = "io.legado.app.core.host.inkazurite.AzuriteSpec",
            hostFqcn = "io.legado.app.core.host.inkazurite.InkazuriteHost",
            statsFqcn = "io.legado.app.core.host.inkazurite.InkazuriteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkazurite2",
            domain = "misc",
            displayName = "Inkazurite",
            modelFqcn = "io.legado.app.core.host.inkazurite2.AzuriteSpec",
            hostFqcn = "io.legado.app.core.host.inkazurite2.InkazuriteHost",
            statsFqcn = "io.legado.app.core.host.inkazurite2.InkazuriteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkazurite3",
            domain = "misc",
            displayName = "Inkazurite3",
            modelFqcn = "io.legado.app.core.host.inkazurite3.Azurite3Spec",
            hostFqcn = "io.legado.app.core.host.inkazurite3.Inkazurite3Host",
            statsFqcn = "io.legado.app.core.host.inkazurite3.Inkazurite3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbamboo",
            domain = "misc",
            displayName = "Inkbamboo",
            modelFqcn = "io.legado.app.core.host.inkbamboo.BambooSpec",
            hostFqcn = "io.legado.app.core.host.inkbamboo.InkbambooHost",
            statsFqcn = "io.legado.app.core.host.inkbamboo.InkbambooStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbice",
            domain = "misc",
            displayName = "Inkbice",
            modelFqcn = "io.legado.app.core.host.inkbice.BiceSpec",
            hostFqcn = "io.legado.app.core.host.inkbice.InkbiceHost",
            statsFqcn = "io.legado.app.core.host.inkbice.InkbiceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbice2",
            domain = "misc",
            displayName = "Inkbice2",
            modelFqcn = "io.legado.app.core.host.inkbice2.Bice2Spec",
            hostFqcn = "io.legado.app.core.host.inkbice2.Inkbice2Host",
            statsFqcn = "io.legado.app.core.host.inkbice2.Inkbice2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbice3",
            domain = "misc",
            displayName = "Ink Bice3",
            modelFqcn = "io.legado.app.core.host.inkbice3.Bice3Spec",
            hostFqcn = "io.legado.app.core.host.inkbice3.InkBice3Host",
            statsFqcn = "io.legado.app.core.host.inkbice3.InkBice3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbilberry",
            domain = "misc",
            displayName = "Inkbilberry",
            modelFqcn = "io.legado.app.core.host.inkbilberry.BlotSeed",
            hostFqcn = "io.legado.app.core.host.inkbilberry.InkbilberryHost",
            statsFqcn = "io.legado.app.core.host.inkbilberry.InkbilberryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbistre",
            domain = "misc",
            displayName = "Inkbistre",
            modelFqcn = "io.legado.app.core.host.inkbistre.BistreSpec",
            hostFqcn = "io.legado.app.core.host.inkbistre.InkbistreHost",
            statsFqcn = "io.legado.app.core.host.inkbistre.InkbistreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbitumen",
            domain = "misc",
            displayName = "Inkbitumen",
            modelFqcn = "io.legado.app.core.host.inkbitumen.BitumenSpec",
            hostFqcn = "io.legado.app.core.host.inkbitumen.InkbitumenHost",
            statsFqcn = "io.legado.app.core.host.inkbitumen.InkbitumenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblank",
            domain = "blank",
            displayName = "Inkblank",
            modelFqcn = "io.legado.app.core.host.inkblank.InkblankReason",
            hostFqcn = "io.legado.app.core.host.inkblank.InkblankHost",
            statsFqcn = "io.legado.app.core.host.inkblank.InkblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblossom",
            domain = "misc",
            displayName = "Inkblossom",
            modelFqcn = "io.legado.app.core.host.inkblossom.BlossomSpec",
            hostFqcn = "io.legado.app.core.host.inkblossom.InkblossomHost",
            statsFqcn = "io.legado.app.core.host.inkblossom.InkblossomStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblot",
            domain = "misc",
            displayName = "Inkblot",
            modelFqcn = "io.legado.app.core.host.inkblot.BlotSpec",
            hostFqcn = "io.legado.app.core.host.inkblot.InkblotHost",
            statsFqcn = "io.legado.app.core.host.inkblot.InkblotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblueblack",
            domain = "misc",
            displayName = "Inkblueblack",
            modelFqcn = "io.legado.app.core.host.inkblueblack.BlueblackSpec",
            hostFqcn = "io.legado.app.core.host.inkblueblack.InkblueblackHost",
            statsFqcn = "io.legado.app.core.host.inkblueblack.InkblueblackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblueblack2",
            domain = "misc",
            displayName = "Ink Blueblack2",
            modelFqcn = "io.legado.app.core.host.inkblueblack2.Blueblack2Spec",
            hostFqcn = "io.legado.app.core.host.inkblueblack2.InkBlueblack2Host",
            statsFqcn = "io.legado.app.core.host.inkblueblack2.InkBlueblack2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkblueverditer",
            domain = "misc",
            displayName = "Inkblueverditer",
            modelFqcn = "io.legado.app.core.host.inkblueverditer.BlueverditerSpec",
            hostFqcn = "io.legado.app.core.host.inkblueverditer.InkblueverditerHost",
            statsFqcn = "io.legado.app.core.host.inkblueverditer.InkblueverditerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbole",
            domain = "misc",
            displayName = "Inkbole",
            modelFqcn = "io.legado.app.core.host.inkbole.BoleSpec",
            hostFqcn = "io.legado.app.core.host.inkbole.InkboleHost",
            statsFqcn = "io.legado.app.core.host.inkbole.InkboleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkboneash",
            domain = "misc",
            displayName = "Inkboneash",
            modelFqcn = "io.legado.app.core.host.inkboneash.BoneashSpec",
            hostFqcn = "io.legado.app.core.host.inkboneash.InkboneashHost",
            statsFqcn = "io.legado.app.core.host.inkboneash.InkboneashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkboneblack",
            domain = "misc",
            displayName = "Inkboneblack",
            modelFqcn = "io.legado.app.core.host.inkboneblack.BoneblackSpec",
            hostFqcn = "io.legado.app.core.host.inkboneblack.InkboneblackHost",
            statsFqcn = "io.legado.app.core.host.inkboneblack.InkboneblackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkboneblack2",
            domain = "misc",
            displayName = "Inkboneblack2",
            modelFqcn = "io.legado.app.core.host.inkboneblack2.BoneblackSpec",
            hostFqcn = "io.legado.app.core.host.inkboneblack2.Inkboneblack2Host",
            statsFqcn = "io.legado.app.core.host.inkboneblack2.Inkboneblack2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbonebrown",
            domain = "misc",
            displayName = "Inkbonebrown",
            modelFqcn = "io.legado.app.core.host.inkbonebrown.BonebrownSpec",
            hostFqcn = "io.legado.app.core.host.inkbonebrown.InkbonebrownHost",
            statsFqcn = "io.legado.app.core.host.inkbonebrown.InkbonebrownStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkboneglue",
            domain = "misc",
            displayName = "Inkboneglue",
            modelFqcn = "io.legado.app.core.host.inkboneglue.BoneglueSpec",
            hostFqcn = "io.legado.app.core.host.inkboneglue.InkboneglueHost",
            statsFqcn = "io.legado.app.core.host.inkboneglue.InkboneglueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbonewhite",
            domain = "misc",
            displayName = "Inkbonewhite",
            modelFqcn = "io.legado.app.core.host.inkbonewhite.BonewhiteSpec",
            hostFqcn = "io.legado.app.core.host.inkbonewhite.InkbonewhiteHost",
            statsFqcn = "io.legado.app.core.host.inkbonewhite.InkbonewhiteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbonewhite2",
            domain = "misc",
            displayName = "Inkbonewhite2",
            modelFqcn = "io.legado.app.core.host.inkbonewhite2.Bonewhite2Spec",
            hostFqcn = "io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Host",
            statsFqcn = "io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbrazilwood",
            domain = "wood",
            displayName = "Brazilwood",
            modelFqcn = "io.legado.app.core.host.inkbrazilwood.BrazilwoodStage",
            hostFqcn = "io.legado.app.core.host.inkbrazilwood.BrazilwoodHost",
            statsFqcn = "io.legado.app.core.host.inkbrazilwood.BrazilwoodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkbrocade",
            domain = "misc",
            displayName = "Inkbrocade",
            modelFqcn = "io.legado.app.core.host.inkbrocade.BrocadeSpec",
            hostFqcn = "io.legado.app.core.host.inkbrocade.InkbrocadeHost",
            statsFqcn = "io.legado.app.core.host.inkbrocade.InkbrocadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkburntsienna",
            domain = "misc",
            displayName = "Inkburntsienna",
            modelFqcn = "io.legado.app.core.host.inkburntsienna.BurntsiennaSpec",
            hostFqcn = "io.legado.app.core.host.inkburntsienna.InkburntsiennaHost",
            statsFqcn = "io.legado.app.core.host.inkburntsienna.InkburntsiennaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkburntsienna3",
            domain = "misc",
            displayName = "Ink Burntsienna3",
            modelFqcn = "io.legado.app.core.host.inkburntsienna3.Burntsienna3Spec",
            hostFqcn = "io.legado.app.core.host.inkburntsienna3.InkBurntsienna3Host",
            statsFqcn = "io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkburntumber",
            domain = "misc",
            displayName = "Inkburntumber",
            modelFqcn = "io.legado.app.core.host.inkburntumber.BurntumberSpec",
            hostFqcn = "io.legado.app.core.host.inkburntumber.InkburntumberHost",
            statsFqcn = "io.legado.app.core.host.inkburntumber.InkburntumberStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkburntumber2",
            domain = "misc",
            displayName = "Ink Burntumber2",
            modelFqcn = "io.legado.app.core.host.inkburntumber2.Burntumber2Spec",
            hostFqcn = "io.legado.app.core.host.inkburntumber2.InkBurntumber2Host",
            statsFqcn = "io.legado.app.core.host.inkburntumber2.InkBurntumber2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkburst",
            domain = "misc",
            displayName = "Inkburst",
            modelFqcn = "io.legado.app.core.host.inkburst.BurstSpec",
            hostFqcn = "io.legado.app.core.host.inkburst.InkburstHost",
            statsFqcn = "io.legado.app.core.host.inkburst.InkburstStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcadmiumorange",
            domain = "misc",
            displayName = "Inkcadmiumorange",
            modelFqcn = "io.legado.app.core.host.inkcadmiumorange.CadmiumorangeSpec",
            hostFqcn = "io.legado.app.core.host.inkcadmiumorange.InkcadmiumorangeHost",
            statsFqcn = "io.legado.app.core.host.inkcadmiumorange.InkcadmiumorangeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcadmiumorange2",
            domain = "misc",
            displayName = "Ink Cadmiumorange2",
            modelFqcn = "io.legado.app.core.host.inkcadmiumorange2.Cadmiumorange2Spec",
            hostFqcn = "io.legado.app.core.host.inkcadmiumorange2.InkCadmiumorange2Host",
            statsFqcn = "io.legado.app.core.host.inkcadmiumorange2.InkCadmiumorange2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcakeform",
            domain = "form",
            displayName = "Inkcakeform",
            modelFqcn = "io.legado.app.core.host.inkcakeform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.inkcakeform.InkcakeformHost",
            statsFqcn = "io.legado.app.core.host.inkcakeform.InkcakeformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcarmine",
            domain = "misc",
            displayName = "Inkcarmine",
            modelFqcn = "io.legado.app.core.host.inkcarmine.CarmineSpec",
            hostFqcn = "io.legado.app.core.host.inkcarmine.InkcarmineHost",
            statsFqcn = "io.legado.app.core.host.inkcarmine.InkcarmineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcedar",
            domain = "misc",
            displayName = "Inkcedar",
            modelFqcn = "io.legado.app.core.host.inkcedar.CedarSpec",
            hostFqcn = "io.legado.app.core.host.inkcedar.InkcedarHost",
            statsFqcn = "io.legado.app.core.host.inkcedar.InkcedarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkceladon",
            domain = "misc",
            displayName = "Inkceladon",
            modelFqcn = "io.legado.app.core.host.inkceladon.CeladonSpec",
            hostFqcn = "io.legado.app.core.host.inkceladon.InkceladonHost",
            statsFqcn = "io.legado.app.core.host.inkceladon.InkceladonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcerulean",
            domain = "misc",
            displayName = "Inkcerulean",
            modelFqcn = "io.legado.app.core.host.inkcerulean.CeruleanSpec",
            hostFqcn = "io.legado.app.core.host.inkcerulean.InkceruleanHost",
            statsFqcn = "io.legado.app.core.host.inkcerulean.InkceruleanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchalk",
            domain = "misc",
            displayName = "Inkchalk",
            modelFqcn = "io.legado.app.core.host.inkchalk.ChalkSpec",
            hostFqcn = "io.legado.app.core.host.inkchalk.InkchalkHost",
            statsFqcn = "io.legado.app.core.host.inkchalk.InkchalkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchar",
            domain = "char",
            displayName = "Inkchar",
            modelFqcn = "io.legado.app.core.host.inkchar.CharSpec",
            hostFqcn = "io.legado.app.core.host.inkchar.InkcharHost",
            statsFqcn = "io.legado.app.core.host.inkchar.InkcharStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcharcoal",
            domain = "misc",
            displayName = "Inkcharcoal",
            modelFqcn = "io.legado.app.core.host.inkcharcoal.CharcoalSpec",
            hostFqcn = "io.legado.app.core.host.inkcharcoal.InkcharcoalHost",
            statsFqcn = "io.legado.app.core.host.inkcharcoal.InkcharcoalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchineseink",
            domain = "ink",
            displayName = "Inkchineseink",
            modelFqcn = "io.legado.app.core.host.inkchineseink.ChineseinkSpec",
            hostFqcn = "io.legado.app.core.host.inkchineseink.InkchineseinkHost",
            statsFqcn = "io.legado.app.core.host.inkchineseink.InkchineseinkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromegreen3",
            domain = "misc",
            displayName = "Ink Chromegreen3",
            modelFqcn = "io.legado.app.core.host.inkchromegreen3.Chromegreen3Spec",
            hostFqcn = "io.legado.app.core.host.inkchromegreen3.InkChromegreen3Host",
            statsFqcn = "io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromegreen4",
            domain = "misc",
            displayName = "Ink Chromegreen4",
            modelFqcn = "io.legado.app.core.host.inkchromegreen4.Chromegreen4Spec",
            hostFqcn = "io.legado.app.core.host.inkchromegreen4.InkChromegreen4Host",
            statsFqcn = "io.legado.app.core.host.inkchromegreen4.InkChromegreen4Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide",
            domain = "misc",
            displayName = "Inkchromeoxide",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide.ChromeoxideSpec",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide.InkchromeoxideHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide.InkchromeoxideStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide10",
            domain = "misc",
            displayName = "Chrome Accumulate",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide10.ChromeAccumulateModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide10.ChromeAccumulateHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide10.ChromeAccumulateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide11",
            domain = "misc",
            displayName = "Chrome Median",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide11.ChromeMedianModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide11.ChromeMedianHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide11.ChromeMedianStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide12",
            domain = "misc",
            displayName = "Chrome Jitter",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide12.ChromeJitterModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide12.ChromeJitterHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide12.ChromeJitterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide13",
            domain = "misc",
            displayName = "Chrome Bimodal",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide13.ChromeBimodalModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide13.ChromeBimodalHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide13.ChromeBimodalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide14",
            domain = "misc",
            displayName = "Chrome Monotonic",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide14.ChromeMonotonicModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide14.ChromeMonotonicHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide14.ChromeMonotonicStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide15",
            domain = "misc",
            displayName = "Chrome Body Product",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide15.ChromeBodyProductModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide15.ChromeBodyProductHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide15.ChromeBodyProductStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide17",
            domain = "misc",
            displayName = "Chrome Weighted Window",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide17.ChromeWeightedWindowModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide17.ChromeWeightedWindowHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide17.ChromeWeightedWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide3",
            domain = "misc",
            displayName = "Chromeoxide",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide3.ChromeoxideModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide3.ChromeoxideHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide3.ChromeoxideStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide4",
            domain = "misc",
            displayName = "Chrome",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide4.ChromeModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide4.ChromeHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide4.ChromeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide5",
            domain = "misc",
            displayName = "Chrome Glaze",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide5.ChromeGlazeModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide5.ChromeGlazeHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide5.ChromeGlazeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide6",
            domain = "misc",
            displayName = "Chrome Body",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide6.ChromeBodyModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide6.ChromeBodyHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide6.ChromeBodyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide7",
            domain = "misc",
            displayName = "Chrome Slip Window",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide7.ChromeSlipWindowModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide7.ChromeSlipWindowHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide7.ChromeSlipWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide8",
            domain = "misc",
            displayName = "Chrome Wash Ema",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide8.ChromeWashEmaModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide8.ChromeWashEmaHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide8.ChromeWashEmaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkchromeoxide9",
            domain = "misc",
            displayName = "Chalk Gate Stage",
            modelFqcn = "io.legado.app.core.host.inkchromeoxide9.ChalkGateStageModel",
            hostFqcn = "io.legado.app.core.host.inkchromeoxide9.ChalkGateStageHost",
            statsFqcn = "io.legado.app.core.host.inkchromeoxide9.ChalkGateStageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcicada",
            domain = "misc",
            displayName = "Inkcicada",
            modelFqcn = "io.legado.app.core.host.inkcicada.CicadaSpec",
            hostFqcn = "io.legado.app.core.host.inkcicada.InkcicadaHost",
            statsFqcn = "io.legado.app.core.host.inkcicada.InkcicadaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcinder",
            domain = "misc",
            displayName = "Inkcinder",
            modelFqcn = "io.legado.app.core.host.inkcinder.CinderSpec",
            hostFqcn = "io.legado.app.core.host.inkcinder.InkcinderHost",
            statsFqcn = "io.legado.app.core.host.inkcinder.InkcinderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcinnabar",
            domain = "misc",
            displayName = "Inkcinnabar",
            modelFqcn = "io.legado.app.core.host.inkcinnabar.CinnabarSpec",
            hostFqcn = "io.legado.app.core.host.inkcinnabar.InkcinnabarHost",
            statsFqcn = "io.legado.app.core.host.inkcinnabar.InkcinnabarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcinnabar2",
            domain = "misc",
            displayName = "Inkcinnabar2",
            modelFqcn = "io.legado.app.core.host.inkcinnabar2.CinnabarSpec",
            hostFqcn = "io.legado.app.core.host.inkcinnabar2.Inkcinnabar2Host",
            statsFqcn = "io.legado.app.core.host.inkcinnabar2.Inkcinnabar2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcinnabar4",
            domain = "misc",
            displayName = "Inkcinnabar4",
            modelFqcn = "io.legado.app.core.host.inkcinnabar4.Cinnabar4Spec",
            hostFqcn = "io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Host",
            statsFqcn = "io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcinnabar5",
            domain = "misc",
            displayName = "Inkcinnabar5",
            modelFqcn = "io.legado.app.core.host.inkcinnabar5.Cinnabar5Spec",
            hostFqcn = "io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Host",
            statsFqcn = "io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcite",
            domain = "misc",
            displayName = "Inkcite",
            modelFqcn = "io.legado.app.core.host.inkcite.InkPoint",
            hostFqcn = "io.legado.app.core.host.inkcite.InkciteHost",
            statsFqcn = "io.legado.app.core.host.inkcite.InkciteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcloud",
            domain = "misc",
            displayName = "Inkcloud",
            modelFqcn = "io.legado.app.core.host.inkcloud.CloudLayer",
            hostFqcn = "io.legado.app.core.host.inkcloud.InkcloudHost",
            statsFqcn = "io.legado.app.core.host.inkcloud.InkcloudStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcobalt3",
            domain = "misc",
            displayName = "Inkcobalt3",
            modelFqcn = "io.legado.app.core.host.inkcobalt3.Cobalt3Spec",
            hostFqcn = "io.legado.app.core.host.inkcobalt3.Inkcobalt3Host",
            statsFqcn = "io.legado.app.core.host.inkcobalt3.Inkcobalt3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcochineal",
            domain = "misc",
            displayName = "Inkcochineal",
            modelFqcn = "io.legado.app.core.host.inkcochineal.CochinealSpec",
            hostFqcn = "io.legado.app.core.host.inkcochineal.InkcochinealHost",
            statsFqcn = "io.legado.app.core.host.inkcochineal.InkcochinealStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcochineal2",
            domain = "misc",
            displayName = "Inkcochineal2",
            modelFqcn = "io.legado.app.core.host.inkcochineal2.Cochineal2Spec",
            hostFqcn = "io.legado.app.core.host.inkcochineal2.Inkcochineal2Host",
            statsFqcn = "io.legado.app.core.host.inkcochineal2.Inkcochineal2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcrane",
            domain = "misc",
            displayName = "Inkcrane",
            modelFqcn = "io.legado.app.core.host.inkcrane.CraneSpec",
            hostFqcn = "io.legado.app.core.host.inkcrane.InkcraneHost",
            statsFqcn = "io.legado.app.core.host.inkcrane.InkcraneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcrest",
            domain = "misc",
            displayName = "Inkcrest",
            modelFqcn = "io.legado.app.core.host.inkcrest.CrestSpec",
            hostFqcn = "io.legado.app.core.host.inkcrest.InkcrestHost",
            statsFqcn = "io.legado.app.core.host.inkcrest.InkcrestStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkcudbear",
            domain = "misc",
            displayName = "Inkcudbear",
            modelFqcn = "io.legado.app.core.host.inkcudbear.CudbearSpec",
            hostFqcn = "io.legado.app.core.host.inkcudbear.InkcudbearHost",
            statsFqcn = "io.legado.app.core.host.inkcudbear.InkcudbearStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdag",
            domain = "misc",
            displayName = "Inkdag",
            modelFqcn = "io.legado.app.core.host.inkdag.InkPoint",
            hostFqcn = "io.legado.app.core.host.inkdag.InkdagHost",
            statsFqcn = "io.legado.app.core.host.inkdag.InkdagStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdaub",
            domain = "misc",
            displayName = "Inkdaub",
            modelFqcn = "io.legado.app.core.host.inkdaub.DaubSpec",
            hostFqcn = "io.legado.app.core.host.inkdaub.InkdaubHost",
            statsFqcn = "io.legado.app.core.host.inkdaub.InkdaubStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdragonblood",
            domain = "misc",
            displayName = "Inkdragonblood",
            modelFqcn = "io.legado.app.core.host.inkdragonblood.DragonbloodSpec",
            hostFqcn = "io.legado.app.core.host.inkdragonblood.InkdragonbloodHost",
            statsFqcn = "io.legado.app.core.host.inkdragonblood.InkdragonbloodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdragonblood2",
            domain = "misc",
            displayName = "Inkdragonblood2",
            modelFqcn = "io.legado.app.core.host.inkdragonblood2.Inkdragonblood2Spec",
            hostFqcn = "io.legado.app.core.host.inkdragonblood2.Inkdragonblood2Host",
            statsFqcn = "io.legado.app.core.host.inkdragonblood2.Inkdragonblood2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdragonsblood",
            domain = "misc",
            displayName = "Inkdragonsblood",
            modelFqcn = "io.legado.app.core.host.inkdragonsblood.DragonsbloodSpec",
            hostFqcn = "io.legado.app.core.host.inkdragonsblood.InkdragonsbloodHost",
            statsFqcn = "io.legado.app.core.host.inkdragonsblood.InkdragonsbloodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdropshadow",
            domain = "misc",
            displayName = "Inkdropshadow",
            modelFqcn = "io.legado.app.core.host.inkdropshadow.DropShadow",
            hostFqcn = "io.legado.app.core.host.inkdropshadow.InkdropshadowHost",
            statsFqcn = "io.legado.app.core.host.inkdropshadow.InkdropshadowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdutchpink",
            domain = "ink",
            displayName = "Inkdutchpink",
            modelFqcn = "io.legado.app.core.host.inkdutchpink.DutchpinkStage",
            hostFqcn = "io.legado.app.core.host.inkdutchpink.InkdutchpinkHost",
            statsFqcn = "io.legado.app.core.host.inkdutchpink.InkdutchpinkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkdutchpink2",
            domain = "misc",
            displayName = "Ink Dutchpink2",
            modelFqcn = "io.legado.app.core.host.inkdutchpink2.Dutchpink2Spec",
            hostFqcn = "io.legado.app.core.host.inkdutchpink2.InkDutchpink2Host",
            statsFqcn = "io.legado.app.core.host.inkdutchpink2.InkDutchpink2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfade",
            domain = "misc",
            displayName = "Inkfade",
            modelFqcn = "io.legado.app.core.host.inkfade.FadeSpec",
            hostFqcn = "io.legado.app.core.host.inkfade.InkfadeHost",
            statsFqcn = "io.legado.app.core.host.inkfade.InkfadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfern",
            domain = "misc",
            displayName = "Inkfern",
            modelFqcn = "io.legado.app.core.host.inkfern.FernSpec",
            hostFqcn = "io.legado.app.core.host.inkfern.InkfernHost",
            statsFqcn = "io.legado.app.core.host.inkfern.InkfernStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfiligree",
            domain = "misc",
            displayName = "Inkfiligree",
            modelFqcn = "io.legado.app.core.host.inkfiligree.FiligreeSpec",
            hostFqcn = "io.legado.app.core.host.inkfiligree.InkfiligreeHost",
            statsFqcn = "io.legado.app.core.host.inkfiligree.InkfiligreeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfog",
            domain = "misc",
            displayName = "Inkfog",
            modelFqcn = "io.legado.app.core.host.inkfog.FogSpec",
            hostFqcn = "io.legado.app.core.host.inkfog.InkfogHost",
            statsFqcn = "io.legado.app.core.host.inkfog.InkfogStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfold",
            domain = "misc",
            displayName = "Inkfold",
            modelFqcn = "io.legado.app.core.host.inkfold.Fold",
            hostFqcn = "io.legado.app.core.host.inkfold.InkfoldHost",
            statsFqcn = "io.legado.app.core.host.inkfold.InkfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfresco",
            domain = "misc",
            displayName = "Inkfresco",
            modelFqcn = "io.legado.app.core.host.inkfresco.FrescoSpec",
            hostFqcn = "io.legado.app.core.host.inkfresco.InkfrescoHost",
            statsFqcn = "io.legado.app.core.host.inkfresco.InkfrescoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkfuse",
            domain = "misc",
            displayName = "Inkfuse",
            modelFqcn = "io.legado.app.core.host.inkfuse.InkPoint",
            hostFqcn = "io.legado.app.core.host.inkfuse.InkfuseHost",
            statsFqcn = "io.legado.app.core.host.inkfuse.InkfuseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgallnut",
            domain = "misc",
            displayName = "Inkgallnut",
            modelFqcn = "io.legado.app.core.host.inkgallnut.GallnutSpec",
            hostFqcn = "io.legado.app.core.host.inkgallnut.InkgallnutHost",
            statsFqcn = "io.legado.app.core.host.inkgallnut.InkgallnutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgamboge",
            domain = "misc",
            displayName = "Inkgamboge",
            modelFqcn = "io.legado.app.core.host.inkgamboge.GambogeSpec",
            hostFqcn = "io.legado.app.core.host.inkgamboge.InkgambogeHost",
            statsFqcn = "io.legado.app.core.host.inkgamboge.InkgambogeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgamboge2",
            domain = "misc",
            displayName = "Inkgamboge2",
            modelFqcn = "io.legado.app.core.host.inkgamboge2.Gamboge2Spec",
            hostFqcn = "io.legado.app.core.host.inkgamboge2.Inkgamboge2Host",
            statsFqcn = "io.legado.app.core.host.inkgamboge2.Inkgamboge2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgrain",
            domain = "grain",
            displayName = "Inkgrain",
            modelFqcn = "io.legado.app.core.host.inkgrain.GrainSpec",
            hostFqcn = "io.legado.app.core.host.inkgrain.InkgrainHost",
            statsFqcn = "io.legado.app.core.host.inkgrain.InkgrainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgranite",
            domain = "misc",
            displayName = "Inkgranite",
            modelFqcn = "io.legado.app.core.host.inkgranite.GraniteSpec",
            hostFqcn = "io.legado.app.core.host.inkgranite.InkgraniteHost",
            statsFqcn = "io.legado.app.core.host.inkgranite.InkgraniteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgranule",
            domain = "misc",
            displayName = "Inkgranule",
            modelFqcn = "io.legado.app.core.host.inkgranule.GranuleSpec",
            hostFqcn = "io.legado.app.core.host.inkgranule.InkgranuleHost",
            statsFqcn = "io.legado.app.core.host.inkgranule.InkgranuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgraphite",
            domain = "misc",
            displayName = "Inkgraphite",
            modelFqcn = "io.legado.app.core.host.inkgraphite.GraphiteSpec",
            hostFqcn = "io.legado.app.core.host.inkgraphite.InkgraphiteHost",
            statsFqcn = "io.legado.app.core.host.inkgraphite.InkgraphiteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgraphite2",
            domain = "misc",
            displayName = "Inkgraphite2",
            modelFqcn = "io.legado.app.core.host.inkgraphite2.Graphite2Spec",
            hostFqcn = "io.legado.app.core.host.inkgraphite2.Inkgraphite2Host",
            statsFqcn = "io.legado.app.core.host.inkgraphite2.Inkgraphite2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkgridpaper",
            domain = "misc",
            displayName = "Inkgridpaper",
            modelFqcn = "io.legado.app.core.host.inkgridpaper.GridSpec",
            hostFqcn = "io.legado.app.core.host.inkgridpaper.InkgridpaperHost",
            statsFqcn = "io.legado.app.core.host.inkgridpaper.InkgridpaperStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkheliotrope2",
            domain = "misc",
            displayName = "Ink Heliotrope2",
            modelFqcn = "io.legado.app.core.host.inkheliotrope2.Heliotrope2Spec",
            hostFqcn = "io.legado.app.core.host.inkheliotrope2.InkHeliotrope2Host",
            statsFqcn = "io.legado.app.core.host.inkheliotrope2.InkHeliotrope2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkindianyellow",
            domain = "misc",
            displayName = "Inkindianyellow",
            modelFqcn = "io.legado.app.core.host.inkindianyellow.IndianyellowSpec",
            hostFqcn = "io.legado.app.core.host.inkindianyellow.InkindianyellowHost",
            statsFqcn = "io.legado.app.core.host.inkindianyellow.InkindianyellowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkindigo",
            domain = "misc",
            displayName = "Inkindigo",
            modelFqcn = "io.legado.app.core.host.inkindigo.IndigoSpec",
            hostFqcn = "io.legado.app.core.host.inkindigo.InkindigoHost",
            statsFqcn = "io.legado.app.core.host.inkindigo.InkindigoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkindigo2",
            domain = "misc",
            displayName = "Inkindigo2",
            modelFqcn = "io.legado.app.core.host.inkindigo2.IndigoSpec",
            hostFqcn = "io.legado.app.core.host.inkindigo2.Inkindigo2Host",
            statsFqcn = "io.legado.app.core.host.inkindigo2.Inkindigo2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkindigo3",
            domain = "misc",
            displayName = "Ink Indigo3",
            modelFqcn = "io.legado.app.core.host.inkindigo3.Indigo3Spec",
            hostFqcn = "io.legado.app.core.host.inkindigo3.InkIndigo3Host",
            statsFqcn = "io.legado.app.core.host.inkindigo3.InkIndigo3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkindigotine",
            domain = "misc",
            displayName = "Inkindigotine",
            modelFqcn = "io.legado.app.core.host.inkindigotine.IndigotineSpec",
            hostFqcn = "io.legado.app.core.host.inkindigotine.InkindigotineHost",
            statsFqcn = "io.legado.app.core.host.inkindigotine.InkindigotineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkingstep",
            domain = "step",
            displayName = "Inking Step",
            modelFqcn = "io.legado.app.core.host.inkingstep.InkTier",
            hostFqcn = "io.legado.app.core.host.inkingstep.InkingStepHost",
            statsFqcn = "io.legado.app.core.host.inkingstep.InkingStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkirisblue",
            domain = "misc",
            displayName = "Inkirisblue",
            modelFqcn = "io.legado.app.core.host.inkirisblue.IrisblueSpec",
            hostFqcn = "io.legado.app.core.host.inkirisblue.InkirisblueHost",
            statsFqcn = "io.legado.app.core.host.inkirisblue.InkirisblueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklace",
            domain = "misc",
            displayName = "Inklace",
            modelFqcn = "io.legado.app.core.host.inklace.LacSpec",
            hostFqcn = "io.legado.app.core.host.inklace.InklaceHost",
            statsFqcn = "io.legado.app.core.host.inklace.InklaceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklacquer",
            domain = "misc",
            displayName = "Inklacquer",
            modelFqcn = "io.legado.app.core.host.inklacquer.LacquerSpec",
            hostFqcn = "io.legado.app.core.host.inklacquer.InklacquerHost",
            statsFqcn = "io.legado.app.core.host.inklacquer.InklacquerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklampblack",
            domain = "misc",
            displayName = "Inklampblack",
            modelFqcn = "io.legado.app.core.host.inklampblack.LampblackSpec",
            hostFqcn = "io.legado.app.core.host.inklampblack.InklampblackHost",
            statsFqcn = "io.legado.app.core.host.inklampblack.InklampblackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklampblack2",
            domain = "misc",
            displayName = "Inklampblack2",
            modelFqcn = "io.legado.app.core.host.inklampblack2.Lampblack2Spec",
            hostFqcn = "io.legado.app.core.host.inklampblack2.Inklampblack2Host",
            statsFqcn = "io.legado.app.core.host.inklampblack2.Inklampblack2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklapis",
            domain = "misc",
            displayName = "Inklapis",
            modelFqcn = "io.legado.app.core.host.inklapis.LapisSpec",
            hostFqcn = "io.legado.app.core.host.inklapis.InklapisHost",
            statsFqcn = "io.legado.app.core.host.inklapis.InklapisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkleaf",
            domain = "misc",
            displayName = "Inkleaf",
            modelFqcn = "io.legado.app.core.host.inkleaf.Leaf",
            hostFqcn = "io.legado.app.core.host.inkleaf.InkleafHost",
            statsFqcn = "io.legado.app.core.host.inkleaf.InkleafStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklinespoolform",
            domain = "form",
            displayName = "Inklinespoolform",
            modelFqcn = "io.legado.app.core.host.inklinespoolform.InklinespoolformSpec",
            hostFqcn = "io.legado.app.core.host.inklinespoolform.InklinespoolformHost",
            statsFqcn = "io.legado.app.core.host.inklinespoolform.InklinespoolformBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklogwood",
            domain = "wood",
            displayName = "Inklogwood",
            modelFqcn = "io.legado.app.core.host.inklogwood.LogwoodStage",
            hostFqcn = "io.legado.app.core.host.inklogwood.InklogwoodHost",
            statsFqcn = "io.legado.app.core.host.inklogwood.InklogwoodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklogwood2",
            domain = "misc",
            displayName = "Ink Logwood2",
            modelFqcn = "io.legado.app.core.host.inklogwood2.Logwood2Spec",
            hostFqcn = "io.legado.app.core.host.inklogwood2.InkLogwood2Host",
            statsFqcn = "io.legado.app.core.host.inklogwood2.InkLogwood2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inklotus",
            domain = "misc",
            displayName = "Inklotus",
            modelFqcn = "io.legado.app.core.host.inklotus.LotusSpec",
            hostFqcn = "io.legado.app.core.host.inklotus.InklotusHost",
            statsFqcn = "io.legado.app.core.host.inklotus.InklotusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmadder",
            domain = "misc",
            displayName = "Inkmadder",
            modelFqcn = "io.legado.app.core.host.inkmadder.MadderSpec",
            hostFqcn = "io.legado.app.core.host.inkmadder.InkmadderHost",
            statsFqcn = "io.legado.app.core.host.inkmadder.InkmadderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmalachite",
            domain = "misc",
            displayName = "Inkmalachite",
            modelFqcn = "io.legado.app.core.host.inkmalachite.MalachiteSpec",
            hostFqcn = "io.legado.app.core.host.inkmalachite.InkmalachiteHost",
            statsFqcn = "io.legado.app.core.host.inkmalachite.InkmalachiteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmalachite2",
            domain = "misc",
            displayName = "Inkmalachite2",
            modelFqcn = "io.legado.app.core.host.inkmalachite2.MalachiteSpec",
            hostFqcn = "io.legado.app.core.host.inkmalachite2.Inkmalachite2Host",
            statsFqcn = "io.legado.app.core.host.inkmalachite2.Inkmalachite2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmalachite5",
            domain = "misc",
            displayName = "Inkmalachite5",
            modelFqcn = "io.legado.app.core.host.inkmalachite5.Malachite5Spec",
            hostFqcn = "io.legado.app.core.host.inkmalachite5.Inkmalachite5Host",
            statsFqcn = "io.legado.app.core.host.inkmalachite5.Inkmalachite5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmanganese",
            domain = "misc",
            displayName = "Inkmanganese",
            modelFqcn = "io.legado.app.core.host.inkmanganese.ManganeseSpec",
            hostFqcn = "io.legado.app.core.host.inkmanganese.InkmanganeseHost",
            statsFqcn = "io.legado.app.core.host.inkmanganese.InkmanganeseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmargin",
            domain = "misc",
            displayName = "Ink Margin",
            modelFqcn = "io.legado.app.core.host.inkmargin.MarginSpec",
            hostFqcn = "io.legado.app.core.host.inkmargin.InkMarginHost",
            statsFqcn = "io.legado.app.core.host.inkmargin.InkMarginStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmassicot",
            domain = "misc",
            displayName = "Inkmassicot",
            modelFqcn = "io.legado.app.core.host.inkmassicot.MassicotSpec",
            hostFqcn = "io.legado.app.core.host.inkmassicot.InkmassicotHost",
            statsFqcn = "io.legado.app.core.host.inkmassicot.InkmassicotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmaygreen",
            domain = "misc",
            displayName = "Inkmaygreen",
            modelFqcn = "io.legado.app.core.host.inkmaygreen.MaygreenSpec",
            hostFqcn = "io.legado.app.core.host.inkmaygreen.InkmaygreenHost",
            statsFqcn = "io.legado.app.core.host.inkmaygreen.InkmaygreenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmiltos",
            domain = "misc",
            displayName = "Inkmiltos",
            modelFqcn = "io.legado.app.core.host.inkmiltos.MiltosSpec",
            hostFqcn = "io.legado.app.core.host.inkmiltos.InkmiltosHost",
            statsFqcn = "io.legado.app.core.host.inkmiltos.InkmiltosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkminium",
            domain = "misc",
            displayName = "Inkminium",
            modelFqcn = "io.legado.app.core.host.inkminium.MiniumSpec",
            hostFqcn = "io.legado.app.core.host.inkminium.InkminiumHost",
            statsFqcn = "io.legado.app.core.host.inkminium.InkminiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmist",
            domain = "misc",
            displayName = "Inkmist",
            modelFqcn = "io.legado.app.core.host.inkmist.MistLayer",
            hostFqcn = "io.legado.app.core.host.inkmist.InkmistHost",
            statsFqcn = "io.legado.app.core.host.inkmist.InkmistStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkmummy",
            domain = "misc",
            displayName = "Inkmummy",
            modelFqcn = "io.legado.app.core.host.inkmummy.MummySpec",
            hostFqcn = "io.legado.app.core.host.inkmummy.InkmummyHost",
            statsFqcn = "io.legado.app.core.host.inkmummy.InkmummyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inknaplesyellow",
            domain = "misc",
            displayName = "Inknaplesyellow",
            modelFqcn = "io.legado.app.core.host.inknaplesyellow.NaplesyellowSpec",
            hostFqcn = "io.legado.app.core.host.inknaplesyellow.InknaplesyellowHost",
            statsFqcn = "io.legado.app.core.host.inknaplesyellow.InknaplesyellowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inknutgall",
            domain = "misc",
            displayName = "Inknutgall",
            modelFqcn = "io.legado.app.core.host.inknutgall.GallnutSpec",
            hostFqcn = "io.legado.app.core.host.inknutgall.InknutgallHost",
            statsFqcn = "io.legado.app.core.host.inknutgall.InknutgallStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkochre",
            domain = "misc",
            displayName = "Inkochre",
            modelFqcn = "io.legado.app.core.host.inkochre.OchreSpec",
            hostFqcn = "io.legado.app.core.host.inkochre.InkochreHost",
            statsFqcn = "io.legado.app.core.host.inkochre.InkochreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkorchid",
            domain = "misc",
            displayName = "Inkorchid",
            modelFqcn = "io.legado.app.core.host.inkorchid.OrchidSpec",
            hostFqcn = "io.legado.app.core.host.inkorchid.InkorchidHost",
            statsFqcn = "io.legado.app.core.host.inkorchid.InkorchidStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkorpiment",
            domain = "misc",
            displayName = "Inkorpiment",
            modelFqcn = "io.legado.app.core.host.inkorpiment.OrpimentSpec",
            hostFqcn = "io.legado.app.core.host.inkorpiment.InkorpimentHost",
            statsFqcn = "io.legado.app.core.host.inkorpiment.InkorpimentStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkorpiment2",
            domain = "misc",
            displayName = "Inkorpiment2",
            modelFqcn = "io.legado.app.core.host.inkorpiment2.OrpimentSpec",
            hostFqcn = "io.legado.app.core.host.inkorpiment2.Inkorpiment2Host",
            statsFqcn = "io.legado.app.core.host.inkorpiment2.Inkorpiment2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkorpiment3",
            domain = "misc",
            displayName = "Inkorpiment3",
            modelFqcn = "io.legado.app.core.host.inkorpiment3.Orpiment3Spec",
            hostFqcn = "io.legado.app.core.host.inkorpiment3.Inkorpiment3Host",
            statsFqcn = "io.legado.app.core.host.inkorpiment3.Inkorpiment3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkosmanthus",
            domain = "misc",
            displayName = "Inkosmanthus",
            modelFqcn = "io.legado.app.core.host.inkosmanthus.RingQuery",
            hostFqcn = "io.legado.app.core.host.inkosmanthus.InkosmanthusHost",
            statsFqcn = "io.legado.app.core.host.inkosmanthus.InkosmanthusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpadblank",
            domain = "blank",
            displayName = "Inkpadblank",
            modelFqcn = "io.legado.app.core.host.inkpadblank.InkpadBlankInput",
            hostFqcn = "io.legado.app.core.host.inkpadblank.InkpadblankHost",
            statsFqcn = "io.legado.app.core.host.inkpadblank.InkpadblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalecadmium",
            domain = "misc",
            displayName = "Inkpalecadmium",
            modelFqcn = "io.legado.app.core.host.inkpalecadmium.PalecadmiumSpec",
            hostFqcn = "io.legado.app.core.host.inkpalecadmium.InkpalecadmiumHost",
            statsFqcn = "io.legado.app.core.host.inkpalecadmium.InkpalecadmiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalecadmium3",
            domain = "misc",
            displayName = "Ink Palecadmium3",
            modelFqcn = "io.legado.app.core.host.inkpalecadmium3.Palecadmium3Spec",
            hostFqcn = "io.legado.app.core.host.inkpalecadmium3.InkPalecadmium3Host",
            statsFqcn = "io.legado.app.core.host.inkpalecadmium3.InkPalecadmium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegold",
            domain = "misc",
            displayName = "Inkpalegold",
            modelFqcn = "io.legado.app.core.host.inkpalegold.PalegoldSpec",
            hostFqcn = "io.legado.app.core.host.inkpalegold.InkpalegoldHost",
            statsFqcn = "io.legado.app.core.host.inkpalegold.InkpalegoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen",
            domain = "misc",
            displayName = "Inkpalegreen",
            modelFqcn = "io.legado.app.core.host.inkpalegreen.PalegreenSpec",
            hostFqcn = "io.legado.app.core.host.inkpalegreen.InkpalegreenHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen.InkpalegreenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen10",
            domain = "misc",
            displayName = "Chalk Arbitration",
            modelFqcn = "io.legado.app.core.host.inkpalegreen10.ChalkArbitrationModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen10.ChalkArbitrationHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen10.ChalkArbitrationStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen11",
            domain = "misc",
            displayName = "Chalk Hold",
            modelFqcn = "io.legado.app.core.host.inkpalegreen11.ChalkHoldModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen11.ChalkHoldHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen11.ChalkHoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen12",
            domain = "misc",
            displayName = "Chalk Ring",
            modelFqcn = "io.legado.app.core.host.inkpalegreen12.ChalkRingModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen12.ChalkRingHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen12.ChalkRingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen13",
            domain = "misc",
            displayName = "Chalk Saturation",
            modelFqcn = "io.legado.app.core.host.inkpalegreen13.ChalkSaturationModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen13.ChalkSaturationHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen13.ChalkSaturationStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen14",
            domain = "misc",
            displayName = "Chalk Curvature",
            modelFqcn = "io.legado.app.core.host.inkpalegreen14.ChalkCurvatureModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen14.ChalkCurvatureHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen14.ChalkCurvatureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen15",
            domain = "misc",
            displayName = "Chalk Dual Window",
            modelFqcn = "io.legado.app.core.host.inkpalegreen15.ChalkDualWindowModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen15.ChalkDualWindowHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen15.ChalkDualWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen16",
            domain = "misc",
            displayName = "Chalk Saturate Curve",
            modelFqcn = "io.legado.app.core.host.inkpalegreen16.ChalkSaturateCurveModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen16.ChalkSaturateCurveHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen16.ChalkSaturateCurveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen17",
            domain = "misc",
            displayName = "inkpalegreen17",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen2",
            domain = "misc",
            displayName = "Palegreen",
            modelFqcn = "io.legado.app.core.host.inkpalegreen2.PalegreenModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen2.PalegreenHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen2.PalegreenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen3",
            domain = "misc",
            displayName = "Chalk",
            modelFqcn = "io.legado.app.core.host.inkpalegreen3.ChalkModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen3.ChalkHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen3.ChalkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen4",
            domain = "misc",
            displayName = "Chalk Tint",
            modelFqcn = "io.legado.app.core.host.inkpalegreen4.ChalkTintModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen4.ChalkTintHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen4.ChalkTintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen5",
            domain = "misc",
            displayName = "Chalk Wash",
            modelFqcn = "io.legado.app.core.host.inkpalegreen5.ChalkWashModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen5.ChalkWashHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen5.ChalkWashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen6",
            domain = "misc",
            displayName = "Chalk Wash Hysteresis",
            modelFqcn = "io.legado.app.core.host.inkpalegreen6.ChalkWashHysteresisModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen6.ChalkWashHysteresisHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen6.ChalkWashHysteresisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen7",
            domain = "misc",
            displayName = "Chalk Bucket Histogram",
            modelFqcn = "io.legado.app.core.host.inkpalegreen7.ChalkBucketHistogramModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen7.ChalkBucketHistogramHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen7.ChalkBucketHistogramStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen8",
            domain = "misc",
            displayName = "Chalk Band Ratio",
            modelFqcn = "io.legado.app.core.host.inkpalegreen8.ChalkBandRatioModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen8.ChalkBandRatioHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen8.ChalkBandRatioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalegreen9",
            domain = "misc",
            displayName = "Chalk Deadband",
            modelFqcn = "io.legado.app.core.host.inkpalegreen9.ChalkDeadbandModel",
            hostFqcn = "io.legado.app.core.host.inkpalegreen9.ChalkDeadbandHost",
            statsFqcn = "io.legado.app.core.host.inkpalegreen9.ChalkDeadbandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpalesienna",
            domain = "misc",
            displayName = "Ink Palesienna",
            modelFqcn = "io.legado.app.core.host.inkpalesienna.PalesiennaSpec",
            hostFqcn = "io.legado.app.core.host.inkpalesienna.InkPalesiennaHost",
            statsFqcn = "io.legado.app.core.host.inkpalesienna.InkPalesiennaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpaletteflow",
            domain = "misc",
            displayName = "Ink Palette Flow",
            modelFqcn = "io.legado.app.core.host.inkpaletteflow.InkTone",
            hostFqcn = "io.legado.app.core.host.inkpaletteflow.InkPaletteFlowHost",
            statsFqcn = "io.legado.app.core.host.inkpaletteflow.InkPaletteFlowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpararealgar",
            domain = "misc",
            displayName = "Inkpararealgar",
            modelFqcn = "io.legado.app.core.host.inkpararealgar.PararealgarSpec",
            hostFqcn = "io.legado.app.core.host.inkpararealgar.InkpararealgarHost",
            statsFqcn = "io.legado.app.core.host.inkpararealgar.InkpararealgarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkparticle",
            domain = "misc",
            displayName = "Ink Particle",
            modelFqcn = "io.legado.app.core.host.inkparticle.InkQuality",
            hostFqcn = "io.legado.app.core.host.inkparticle.InkParticleHost",
            statsFqcn = "io.legado.app.core.host.inkparticle.InkParticleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpasteform",
            domain = "form",
            displayName = "Ink Paste Form",
            modelFqcn = "io.legado.app.core.host.inkpasteform.InkPasteFormModel",
            hostFqcn = "io.legado.app.core.host.inkpasteform.InkPasteFormHost",
            statsFqcn = "io.legado.app.core.host.inkpasteform.InkPasteFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpatina",
            domain = "misc",
            displayName = "Inkpatina",
            modelFqcn = "io.legado.app.core.host.inkpatina.PatinaSpec",
            hostFqcn = "io.legado.app.core.host.inkpatina.InkpatinaHost",
            statsFqcn = "io.legado.app.core.host.inkpatina.InkpatinaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpine",
            domain = "misc",
            displayName = "Inkpine",
            modelFqcn = "io.legado.app.core.host.inkpine.PineSpec",
            hostFqcn = "io.legado.app.core.host.inkpine.InkpineHost",
            statsFqcn = "io.legado.app.core.host.inkpine.InkpineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpit",
            domain = "pit",
            displayName = "Inkpit",
            modelFqcn = "io.legado.app.core.host.inkpit.PitSpec",
            hostFqcn = "io.legado.app.core.host.inkpit.InkpitHost",
            statsFqcn = "io.legado.app.core.host.inkpit.InkpitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkplate",
            domain = "misc",
            displayName = "Inkplate",
            modelFqcn = "io.legado.app.core.host.inkplate.PlateSpec",
            hostFqcn = "io.legado.app.core.host.inkplate.InkplateHost",
            statsFqcn = "io.legado.app.core.host.inkplate.InkplateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkplum",
            domain = "misc",
            displayName = "Inkplum",
            modelFqcn = "io.legado.app.core.host.inkplum.PlumSpec",
            hostFqcn = "io.legado.app.core.host.inkplum.InkplumHost",
            statsFqcn = "io.legado.app.core.host.inkplum.InkplumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpounce",
            domain = "misc",
            displayName = "Inkpounce",
            modelFqcn = "io.legado.app.core.host.inkpounce.PounceSpec",
            hostFqcn = "io.legado.app.core.host.inkpounce.InkpounceHost",
            statsFqcn = "io.legado.app.core.host.inkpounce.InkpounceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkprussian",
            domain = "misc",
            displayName = "Inkprussian",
            modelFqcn = "io.legado.app.core.host.inkprussian.PrussianSpec",
            hostFqcn = "io.legado.app.core.host.inkprussian.InkprussianHost",
            statsFqcn = "io.legado.app.core.host.inkprussian.InkprussianStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpuddle",
            domain = "misc",
            displayName = "Inkpuddle",
            modelFqcn = "io.legado.app.core.host.inkpuddle.PuddleSpec",
            hostFqcn = "io.legado.app.core.host.inkpuddle.InkpuddleHost",
            statsFqcn = "io.legado.app.core.host.inkpuddle.InkpuddleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkpyrrole2",
            domain = "misc",
            displayName = "Inkpyrrole2",
            modelFqcn = "io.legado.app.core.host.inkpyrrole2.Pyrrole2Spec",
            hostFqcn = "io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Host",
            statsFqcn = "io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkread",
            domain = "misc",
            displayName = "Inkread",
            modelFqcn = "io.legado.app.core.host.inkread.InkPoint",
            hostFqcn = "io.legado.app.core.host.inkread.InkreadHost",
            statsFqcn = "io.legado.app.core.host.inkread.InkreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkrealgar",
            domain = "misc",
            displayName = "Inkrealgar",
            modelFqcn = "io.legado.app.core.host.inkrealgar.RealgarSpec",
            hostFqcn = "io.legado.app.core.host.inkrealgar.InkrealgarHost",
            statsFqcn = "io.legado.app.core.host.inkrealgar.InkrealgarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkredlead",
            domain = "misc",
            displayName = "Inkredlead",
            modelFqcn = "io.legado.app.core.host.inkredlead.RedleadSpec",
            hostFqcn = "io.legado.app.core.host.inkredlead.InkredleadHost",
            statsFqcn = "io.legado.app.core.host.inkredlead.InkredleadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkredochre",
            domain = "misc",
            displayName = "Inkredochre",
            modelFqcn = "io.legado.app.core.host.inkredochre.RedochreSpec",
            hostFqcn = "io.legado.app.core.host.inkredochre.InkredochreHost",
            statsFqcn = "io.legado.app.core.host.inkredochre.InkredochreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkreed",
            domain = "misc",
            displayName = "Inkreed",
            modelFqcn = "io.legado.app.core.host.inkreed.ReedSpec",
            hostFqcn = "io.legado.app.core.host.inkreed.InkreedHost",
            statsFqcn = "io.legado.app.core.host.inkreed.InkreedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkripple",
            domain = "misc",
            displayName = "Ink Ripple",
            modelFqcn = "io.legado.app.core.host.inkripple.Ripple",
            hostFqcn = "io.legado.app.core.host.inkripple.InkRippleHost",
            statsFqcn = "io.legado.app.core.host.inkripple.InkRippleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkrock",
            domain = "misc",
            displayName = "Inkrock",
            modelFqcn = "io.legado.app.core.host.inkrock.RockSpec",
            hostFqcn = "io.legado.app.core.host.inkrock.InkrockHost",
            statsFqcn = "io.legado.app.core.host.inkrock.InkrockStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkrouge",
            domain = "misc",
            displayName = "Inkrouge",
            modelFqcn = "io.legado.app.core.host.inkrouge.RougeSpec",
            hostFqcn = "io.legado.app.core.host.inkrouge.InkrougeHost",
            statsFqcn = "io.legado.app.core.host.inkrouge.InkrougeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkruddle",
            domain = "misc",
            displayName = "Inkruddle",
            modelFqcn = "io.legado.app.core.host.inkruddle.RuddleSpec",
            hostFqcn = "io.legado.app.core.host.inkruddle.InkruddleHost",
            statsFqcn = "io.legado.app.core.host.inkruddle.InkruddleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkrush",
            domain = "misc",
            displayName = "Inkrush",
            modelFqcn = "io.legado.app.core.host.inkrush.RushSpec",
            hostFqcn = "io.legado.app.core.host.inkrush.InkrushHost",
            statsFqcn = "io.legado.app.core.host.inkrush.InkrushStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksaffron",
            domain = "misc",
            displayName = "Inksaffron",
            modelFqcn = "io.legado.app.core.host.inksaffron.SaffronSpec",
            hostFqcn = "io.legado.app.core.host.inksaffron.InksaffronHost",
            statsFqcn = "io.legado.app.core.host.inksaffron.InksaffronStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksaffron2",
            domain = "misc",
            displayName = "Inksaffron2",
            modelFqcn = "io.legado.app.core.host.inksaffron2.Inksaffron2Spec",
            hostFqcn = "io.legado.app.core.host.inksaffron2.Inksaffron2Host",
            statsFqcn = "io.legado.app.core.host.inksaffron2.Inksaffron2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksapgreen",
            domain = "misc",
            displayName = "Inksapgreen",
            modelFqcn = "io.legado.app.core.host.inksapgreen.SapgreenSpec",
            hostFqcn = "io.legado.app.core.host.inksapgreen.InksapgreenHost",
            statsFqcn = "io.legado.app.core.host.inksapgreen.InksapgreenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksapgreen2",
            domain = "misc",
            displayName = "Inksapgreen2",
            modelFqcn = "io.legado.app.core.host.inksapgreen2.Inksapgreen2Spec",
            hostFqcn = "io.legado.app.core.host.inksapgreen2.Inksapgreen2Host",
            statsFqcn = "io.legado.app.core.host.inksapgreen2.Inksapgreen2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkscarlet",
            domain = "misc",
            displayName = "Inkscarlet",
            modelFqcn = "io.legado.app.core.host.inkscarlet.ScarletSpec",
            hostFqcn = "io.legado.app.core.host.inkscarlet.InkscarletHost",
            statsFqcn = "io.legado.app.core.host.inkscarlet.InkscarletStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksepia",
            domain = "misc",
            displayName = "Inksepia",
            modelFqcn = "io.legado.app.core.host.inksepia.SepiaSpec",
            hostFqcn = "io.legado.app.core.host.inksepia.InksepiaHost",
            statsFqcn = "io.legado.app.core.host.inksepia.InksepiaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksepia2",
            domain = "misc",
            displayName = "Inksepia2",
            modelFqcn = "io.legado.app.core.host.inksepia2.SepiaSpec",
            hostFqcn = "io.legado.app.core.host.inksepia2.Inksepia2Host",
            statsFqcn = "io.legado.app.core.host.inksepia2.Inksepia2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkshade",
            domain = "misc",
            displayName = "Inkshade",
            modelFqcn = "io.legado.app.core.host.inkshade.ShadeSpec",
            hostFqcn = "io.legado.app.core.host.inkshade.InkshadeHost",
            statsFqcn = "io.legado.app.core.host.inkshade.InkshadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksinopia",
            domain = "misc",
            displayName = "Inksinopia",
            modelFqcn = "io.legado.app.core.host.inksinopia.SinopiaSpec",
            hostFqcn = "io.legado.app.core.host.inksinopia.InksinopiaHost",
            statsFqcn = "io.legado.app.core.host.inksinopia.InksinopiaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkslab",
            domain = "misc",
            displayName = "Inkslab",
            modelFqcn = "io.legado.app.core.host.inkslab.SlabSpec",
            hostFqcn = "io.legado.app.core.host.inkslab.InkslabHost",
            statsFqcn = "io.legado.app.core.host.inkslab.InkslabStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkslate2",
            domain = "misc",
            displayName = "Inkslate2",
            modelFqcn = "io.legado.app.core.host.inkslate2.Inkslate2Spec",
            hostFqcn = "io.legado.app.core.host.inkslate2.Inkslate2Host",
            statsFqcn = "io.legado.app.core.host.inkslate2.Inkslate2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksmalt",
            domain = "misc",
            displayName = "Inksmalt",
            modelFqcn = "io.legado.app.core.host.inksmalt.SmaltSpec",
            hostFqcn = "io.legado.app.core.host.inksmalt.InksmaltHost",
            statsFqcn = "io.legado.app.core.host.inksmalt.InksmaltStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksmalt2",
            domain = "misc",
            displayName = "Inksmalt2",
            modelFqcn = "io.legado.app.core.host.inksmalt2.SmaltSpec",
            hostFqcn = "io.legado.app.core.host.inksmalt2.Inksmalt2Host",
            statsFqcn = "io.legado.app.core.host.inksmalt2.Inksmalt2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksmaltblue",
            domain = "misc",
            displayName = "Inksmaltblue",
            modelFqcn = "io.legado.app.core.host.inksmaltblue.SmaltblueSpec",
            hostFqcn = "io.legado.app.core.host.inksmaltblue.InksmaltblueHost",
            statsFqcn = "io.legado.app.core.host.inksmaltblue.InksmaltblueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksmaltblue2",
            domain = "misc",
            displayName = "Ink Smaltblue2",
            modelFqcn = "io.legado.app.core.host.inksmaltblue2.Smaltblue2Spec",
            hostFqcn = "io.legado.app.core.host.inksmaltblue2.InkSmaltblue2Host",
            statsFqcn = "io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksmoke",
            domain = "misc",
            displayName = "Inksmoke",
            modelFqcn = "io.legado.app.core.host.inksmoke.SmokeSpec",
            hostFqcn = "io.legado.app.core.host.inksmoke.InksmokeHost",
            statsFqcn = "io.legado.app.core.host.inksmoke.InksmokeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksoldierred",
            domain = "misc",
            displayName = "Inksoldierred",
            modelFqcn = "io.legado.app.core.host.inksoldierred.SoldierredSpec",
            hostFqcn = "io.legado.app.core.host.inksoldierred.InksoldierredHost",
            statsFqcn = "io.legado.app.core.host.inksoldierred.InksoldierredStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksoot",
            domain = "misc",
            displayName = "Inksoot",
            modelFqcn = "io.legado.app.core.host.inksoot.SootSpec",
            hostFqcn = "io.legado.app.core.host.inksoot.InksootHost",
            statsFqcn = "io.legado.app.core.host.inksoot.InksootStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkspiritblue",
            domain = "misc",
            displayName = "Inkspiritblue",
            modelFqcn = "io.legado.app.core.host.inkspiritblue.SpiritblueSpec",
            hostFqcn = "io.legado.app.core.host.inkspiritblue.InkspiritblueHost",
            statsFqcn = "io.legado.app.core.host.inkspiritblue.InkspiritblueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inksplash",
            domain = "misc",
            displayName = "Inksplash",
            modelFqcn = "io.legado.app.core.host.inksplash.Splotch",
            hostFqcn = "io.legado.app.core.host.inksplash.InksplashHost",
            statsFqcn = "io.legado.app.core.host.inksplash.InksplashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstain",
            domain = "misc",
            displayName = "Inkstain",
            modelFqcn = "io.legado.app.core.host.inkstain.StainSpec",
            hostFqcn = "io.legado.app.core.host.inkstain.InkstainHost",
            statsFqcn = "io.legado.app.core.host.inkstain.InkstainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstibnite2",
            domain = "misc",
            displayName = "Inkstibnite2",
            modelFqcn = "io.legado.app.core.host.inkstibnite2.Stibnite2Spec",
            hostFqcn = "io.legado.app.core.host.inkstibnite2.Inkstibnite2Host",
            statsFqcn = "io.legado.app.core.host.inkstibnite2.Inkstibnite2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstickform",
            domain = "form",
            displayName = "Inkstick Form",
            modelFqcn = "io.legado.app.core.host.inkstickform.InkstickFormModel",
            hostFqcn = "io.legado.app.core.host.inkstickform.InkstickFormHost",
            statsFqcn = "io.legado.app.core.host.inkstickform.InkstickFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstickweight",
            domain = "weight",
            displayName = "Inkstickweight",
            modelFqcn = "io.legado.app.core.host.inkstickweight.WeightErrorCode",
            hostFqcn = "io.legado.app.core.host.inkstickweight.InkstickweightHost",
            statsFqcn = "io.legado.app.core.host.inkstickweight.InkstickweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstippling",
            domain = "misc",
            displayName = "Inkstippling",
            modelFqcn = "io.legado.app.core.host.inkstippling.StippleSpec",
            hostFqcn = "io.legado.app.core.host.inkstippling.InkstipplingHost",
            statsFqcn = "io.legado.app.core.host.inkstippling.InkstipplingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstoneblue",
            domain = "misc",
            displayName = "Inkstoneblue",
            modelFqcn = "io.legado.app.core.host.inkstoneblue.StoneblueSpec",
            hostFqcn = "io.legado.app.core.host.inkstoneblue.InkstoneblueHost",
            statsFqcn = "io.legado.app.core.host.inkstoneblue.InkstoneblueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstoneblue2",
            domain = "misc",
            displayName = "Ink Stoneblue2",
            modelFqcn = "io.legado.app.core.host.inkstoneblue2.Stoneblue2Spec",
            hostFqcn = "io.legado.app.core.host.inkstoneblue2.InkStoneblue2Host",
            statsFqcn = "io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkstrontium2",
            domain = "misc",
            displayName = "Inkstrontium2",
            modelFqcn = "io.legado.app.core.host.inkstrontium2.Inkstrontium2Spec",
            hostFqcn = "io.legado.app.core.host.inkstrontium2.Inkstrontium2Host",
            statsFqcn = "io.legado.app.core.host.inkstrontium2.Inkstrontium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inktable",
            domain = "misc",
            displayName = "Inktable",
            modelFqcn = "io.legado.app.core.host.inktable.TableItem",
            hostFqcn = "io.legado.app.core.host.inktable.InktableHost",
            statsFqcn = "io.legado.app.core.host.inktable.InktableStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inktannin",
            domain = "misc",
            displayName = "Inktannin",
            modelFqcn = "io.legado.app.core.host.inktannin.TanninSpec",
            hostFqcn = "io.legado.app.core.host.inktannin.InktanninHost",
            statsFqcn = "io.legado.app.core.host.inktannin.InktanninStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkterreverte",
            domain = "misc",
            displayName = "Inkterreverte",
            modelFqcn = "io.legado.app.core.host.inkterreverte.TerreverteSpec",
            hostFqcn = "io.legado.app.core.host.inkterreverte.InkterreverteHost",
            statsFqcn = "io.legado.app.core.host.inkterreverte.InkterreverteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkterreverte2",
            domain = "misc",
            displayName = "Inkterreverte2",
            modelFqcn = "io.legado.app.core.host.inkterreverte2.Terreverte2Spec",
            hostFqcn = "io.legado.app.core.host.inkterreverte2.Inkterreverte2Host",
            statsFqcn = "io.legado.app.core.host.inkterreverte2.Inkterreverte2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkthatch",
            domain = "misc",
            displayName = "Inkthatch",
            modelFqcn = "io.legado.app.core.host.inkthatch.ThatchSpec",
            hostFqcn = "io.legado.app.core.host.inkthatch.InkthatchHost",
            statsFqcn = "io.legado.app.core.host.inkthatch.InkthatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inktrace",
            domain = "misc",
            displayName = "Inktrace",
            modelFqcn = "io.legado.app.core.host.inktrace.TraceSpec",
            hostFqcn = "io.legado.app.core.host.inktrace.InktraceHost",
            statsFqcn = "io.legado.app.core.host.inktrace.InktraceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkturquoise",
            domain = "misc",
            displayName = "Inkturquoise",
            modelFqcn = "io.legado.app.core.host.inkturquoise.TurquoiseSpec",
            hostFqcn = "io.legado.app.core.host.inkturquoise.InkturquoiseHost",
            statsFqcn = "io.legado.app.core.host.inkturquoise.InkturquoiseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkultramarine",
            domain = "misc",
            displayName = "Inkultramarine",
            modelFqcn = "io.legado.app.core.host.inkultramarine.UltramarineSpec",
            hostFqcn = "io.legado.app.core.host.inkultramarine.InkultramarineHost",
            statsFqcn = "io.legado.app.core.host.inkultramarine.InkultramarineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkumber",
            domain = "misc",
            displayName = "Inkumber",
            modelFqcn = "io.legado.app.core.host.inkumber.UmberSpec",
            hostFqcn = "io.legado.app.core.host.inkumber.InkumberHost",
            statsFqcn = "io.legado.app.core.host.inkumber.InkumberStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvandyke",
            domain = "misc",
            displayName = "Inkvandyke",
            modelFqcn = "io.legado.app.core.host.inkvandyke.VandykeSpec",
            hostFqcn = "io.legado.app.core.host.inkvandyke.InkvandykeHost",
            statsFqcn = "io.legado.app.core.host.inkvandyke.InkvandykeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvandyke2",
            domain = "misc",
            displayName = "Inkvandyke2",
            modelFqcn = "io.legado.app.core.host.inkvandyke2.Inkvandyke2Spec",
            hostFqcn = "io.legado.app.core.host.inkvandyke2.Inkvandyke2Host",
            statsFqcn = "io.legado.app.core.host.inkvandyke2.Inkvandyke2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvandyke3",
            domain = "misc",
            displayName = "Ink Vandyke3",
            modelFqcn = "io.legado.app.core.host.inkvandyke3.Vandyke3Spec",
            hostFqcn = "io.legado.app.core.host.inkvandyke3.InkVandyke3Host",
            statsFqcn = "io.legado.app.core.host.inkvandyke3.InkVandyke3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvarnish",
            domain = "misc",
            displayName = "Inkvarnish",
            modelFqcn = "io.legado.app.core.host.inkvarnish.VarnishSpec",
            hostFqcn = "io.legado.app.core.host.inkvarnish.InkvarnishHost",
            statsFqcn = "io.legado.app.core.host.inkvarnish.InkvarnishStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvein",
            domain = "misc",
            displayName = "Inkvein",
            modelFqcn = "io.legado.app.core.host.inkvein.Vein",
            hostFqcn = "io.legado.app.core.host.inkvein.InkveinHost",
            statsFqcn = "io.legado.app.core.host.inkvein.InkveinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdaccio",
            domain = "misc",
            displayName = "Inkverdaccio",
            modelFqcn = "io.legado.app.core.host.inkverdaccio.ColorLayer",
            hostFqcn = "io.legado.app.core.host.inkverdaccio.InkverdaccioHost",
            statsFqcn = "io.legado.app.core.host.inkverdaccio.InkverdaccioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdigris",
            domain = "misc",
            displayName = "Inkverdigris",
            modelFqcn = "io.legado.app.core.host.inkverdigris.VerdigrisSpec",
            hostFqcn = "io.legado.app.core.host.inkverdigris.InkverdigrisHost",
            statsFqcn = "io.legado.app.core.host.inkverdigris.InkverdigrisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdigris2",
            domain = "misc",
            displayName = "Inkverdigris",
            modelFqcn = "io.legado.app.core.host.inkverdigris2.VerdigrisSpec",
            hostFqcn = "io.legado.app.core.host.inkverdigris2.InkverdigrisHost",
            statsFqcn = "io.legado.app.core.host.inkverdigris2.InkverdigrisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdigris3",
            domain = "misc",
            displayName = "Inkverdigris3",
            modelFqcn = "io.legado.app.core.host.inkverdigris3.Verdigris3Spec",
            hostFqcn = "io.legado.app.core.host.inkverdigris3.Inkverdigris3Host",
            statsFqcn = "io.legado.app.core.host.inkverdigris3.Inkverdigris3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdigris5",
            domain = "misc",
            displayName = "Verdigris",
            modelFqcn = "io.legado.app.core.host.inkverdigris5.VerdigrisModel",
            hostFqcn = "io.legado.app.core.host.inkverdigris5.VerdigrisHost",
            statsFqcn = "io.legado.app.core.host.inkverdigris5.VerdigrisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverdigris6",
            domain = "misc",
            displayName = "Coat",
            modelFqcn = "io.legado.app.core.host.inkverdigris6.VerdigrisCoatModel",
            hostFqcn = "io.legado.app.core.host.inkverdigris6.CoatHost",
            statsFqcn = "io.legado.app.core.host.inkverdigris6.CoatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkverditer",
            domain = "misc",
            displayName = "Inkverditer",
            modelFqcn = "io.legado.app.core.host.inkverditer.VerditerSpec",
            hostFqcn = "io.legado.app.core.host.inkverditer.InkverditerHost",
            statsFqcn = "io.legado.app.core.host.inkverditer.InkverditerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvermilion",
            domain = "misc",
            displayName = "Inkvermilion",
            modelFqcn = "io.legado.app.core.host.inkvermilion.VermilionSpec",
            hostFqcn = "io.legado.app.core.host.inkvermilion.InkvermilionHost",
            statsFqcn = "io.legado.app.core.host.inkvermilion.InkvermilionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkvine",
            domain = "misc",
            displayName = "Inkvine",
            modelFqcn = "io.legado.app.core.host.inkvine.VineSpec",
            hostFqcn = "io.legado.app.core.host.inkvine.InkvineHost",
            statsFqcn = "io.legado.app.core.host.inkvine.InkvineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkviridian",
            domain = "misc",
            displayName = "Inkviridian",
            modelFqcn = "io.legado.app.core.host.inkviridian.ViridianSpec",
            hostFqcn = "io.legado.app.core.host.inkviridian.InkviridianHost",
            statsFqcn = "io.legado.app.core.host.inkviridian.InkviridianStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwalnut",
            domain = "misc",
            displayName = "Inkwalnut",
            modelFqcn = "io.legado.app.core.host.inkwalnut.WalnutSpec",
            hostFqcn = "io.legado.app.core.host.inkwalnut.InkwalnutHost",
            statsFqcn = "io.legado.app.core.host.inkwalnut.InkwalnutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwash",
            domain = "misc",
            displayName = "Inkwash",
            modelFqcn = "io.legado.app.core.host.inkwash.WashSpec",
            hostFqcn = "io.legado.app.core.host.inkwash.InkwashHost",
            statsFqcn = "io.legado.app.core.host.inkwash.InkwashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwashpan",
            domain = "misc",
            displayName = "Inkwashpan",
            modelFqcn = "io.legado.app.core.host.inkwashpan.WashSpec",
            hostFqcn = "io.legado.app.core.host.inkwashpan.InkwashpanHost",
            statsFqcn = "io.legado.app.core.host.inkwashpan.InkwashpanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwashsky",
            domain = "misc",
            displayName = "Inkwashed Sky",
            modelFqcn = "io.legado.app.core.host.inkwashsky.SkyLayer",
            hostFqcn = "io.legado.app.core.host.inkwashsky.InkwashedSkyHost",
            statsFqcn = "io.legado.app.core.host.inkwashsky.InkwashedSkyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwatchet",
            domain = "misc",
            displayName = "Inkwatchet",
            modelFqcn = "io.legado.app.core.host.inkwatchet.WatchetSpec",
            hostFqcn = "io.legado.app.core.host.inkwatchet.InkwatchetHost",
            statsFqcn = "io.legado.app.core.host.inkwatchet.InkwatchetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkweld",
            domain = "misc",
            displayName = "Inkweld",
            modelFqcn = "io.legado.app.core.host.inkweld.WeldSpec",
            hostFqcn = "io.legado.app.core.host.inkweld.InkweldHost",
            statsFqcn = "io.legado.app.core.host.inkweld.InkweldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkweld2",
            domain = "misc",
            displayName = "Inkweld2",
            modelFqcn = "io.legado.app.core.host.inkweld2.Inkweld2Spec",
            hostFqcn = "io.legado.app.core.host.inkweld2.Inkweld2Host",
            statsFqcn = "io.legado.app.core.host.inkweld2.Inkweld2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwell",
            domain = "misc",
            displayName = "Inkwell",
            modelFqcn = "io.legado.app.core.host.inkwell.WellSpec",
            hostFqcn = "io.legado.app.core.host.inkwell.InkwellHost",
            statsFqcn = "io.legado.app.core.host.inkwell.InkwellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwell2",
            domain = "misc",
            displayName = "Inkwell2",
            modelFqcn = "io.legado.app.core.host.inkwell2.Well2Spec",
            hostFqcn = "io.legado.app.core.host.inkwell2.Inkwell2Host",
            statsFqcn = "io.legado.app.core.host.inkwell2.Inkwell2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwillow",
            domain = "misc",
            displayName = "Inkwillow",
            modelFqcn = "io.legado.app.core.host.inkwillow.WillowSpec",
            hostFqcn = "io.legado.app.core.host.inkwillow.InkwillowHost",
            statsFqcn = "io.legado.app.core.host.inkwillow.InkwillowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkwoad",
            domain = "misc",
            displayName = "Inkwoad",
            modelFqcn = "io.legado.app.core.host.inkwoad.WoadSpec",
            hostFqcn = "io.legado.app.core.host.inkwoad.InkwoadHost",
            statsFqcn = "io.legado.app.core.host.inkwoad.InkwoadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inkzaffre",
            domain = "misc",
            displayName = "Inkzaffre",
            modelFqcn = "io.legado.app.core.host.inkzaffre.ZaffreSpec",
            hostFqcn = "io.legado.app.core.host.inkzaffre.InkzaffreHost",
            statsFqcn = "io.legado.app.core.host.inkzaffre.InkzaffreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inlayblank",
            domain = "blank",
            displayName = "Inlayblank",
            modelFqcn = "io.legado.app.core.host.inlayblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.inlayblank.InlayblankHost",
            statsFqcn = "io.legado.app.core.host.inlayblank.InlayblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inlaycut",
            domain = "misc",
            displayName = "Inlaycut",
            modelFqcn = "io.legado.app.core.host.inlaycut.InlaycutStage",
            hostFqcn = "io.legado.app.core.host.inlaycut.InlaycutHost",
            statsFqcn = "io.legado.app.core.host.inlaycut.InlaycutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inlayfit",
            domain = "misc",
            displayName = "Inlayfit",
            modelFqcn = "io.legado.app.core.host.inlayfit.InlayfitStage",
            hostFqcn = "io.legado.app.core.host.inlayfit.InlayfitHost",
            statsFqcn = "io.legado.app.core.host.inlayfit.InlayfitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inlayglue",
            domain = "misc",
            displayName = "Inlayglue",
            modelFqcn = "io.legado.app.core.host.inlayglue.InlayglueStage",
            hostFqcn = "io.legado.app.core.host.inlayglue.InlayglueHost",
            statsFqcn = "io.legado.app.core.host.inlayglue.InlayglueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inlaygold",
            domain = "misc",
            displayName = "Inlaygold",
            modelFqcn = "io.legado.app.core.host.inlaygold.InlaygoldStatus",
            hostFqcn = "io.legado.app.core.host.inlaygold.InlaygoldHost",
            statsFqcn = "io.legado.app.core.host.inlaygold.InlaygoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.inscribeblank",
            domain = "blank",
            displayName = "Inscribe Blank",
            modelFqcn = "io.legado.app.core.host.inscribeblank.InscribeBlankKind",
            hostFqcn = "io.legado.app.core.host.inscribeblank.InscribeBlankHost",
            statsFqcn = "io.legado.app.core.host.inscribeblank.InscribeBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.insertblank",
            domain = "blank",
            displayName = "Insertblank",
            modelFqcn = "io.legado.app.core.host.insertblank.BlankOut",
            hostFqcn = "io.legado.app.core.host.insertblank.InsertblankHost",
            statsFqcn = "io.legado.app.core.host.insertblank.InsertblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.insertpeek",
            domain = "misc",
            displayName = "Insertpeek",
            modelFqcn = "io.legado.app.core.host.insertpeek.PeekOut",
            hostFqcn = "io.legado.app.core.host.insertpeek.InsertpeekHost",
            statsFqcn = "io.legado.app.core.host.insertpeek.InsertpeekStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.insertsheet",
            domain = "misc",
            displayName = "Insertsheet",
            modelFqcn = "io.legado.app.core.host.insertsheet.SheetOut",
            hostFqcn = "io.legado.app.core.host.insertsheet.InsertsheetHost",
            statsFqcn = "io.legado.app.core.host.insertsheet.InsertsheetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.insertslot",
            domain = "misc",
            displayName = "Insertslot",
            modelFqcn = "io.legado.app.core.host.insertslot.SlotOut",
            hostFqcn = "io.legado.app.core.host.insertslot.InsertslotHost",
            statsFqcn = "io.legado.app.core.host.insertslot.InsertslotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.interact",
            domain = "misc",
            displayName = "interact",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.irisweight",
            domain = "weight",
            displayName = "Irisweight",
            modelFqcn = "io.legado.app.core.host.irisweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.irisweight.IrisweightHost",
            statsFqcn = "io.legado.app.core.host.irisweight.IrisweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ivorypolishblank",
            domain = "blank",
            displayName = "Ivory Polish Blank",
            modelFqcn = "io.legado.app.core.host.ivorypolishblank.IvoryBlankCode",
            hostFqcn = "io.legado.app.core.host.ivorypolishblank.IvoryPolishBlankHost",
            statsFqcn = "io.legado.app.core.host.ivorypolishblank.IvoryPolishBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jacketblank",
            domain = "blank",
            displayName = "Jacketblank",
            modelFqcn = "io.legado.app.core.host.jacketblank.JacketblankInput",
            hostFqcn = "io.legado.app.core.host.jacketblank.JacketblankHost",
            statsFqcn = "io.legado.app.core.host.jacketblank.JacketblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jacketpeak",
            domain = "misc",
            displayName = "Jacketpeak",
            modelFqcn = "io.legado.app.core.host.jacketpeak.JacketpeakInput",
            hostFqcn = "io.legado.app.core.host.jacketpeak.JacketpeakHost",
            statsFqcn = "io.legado.app.core.host.jacketpeak.JacketpeakStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jacketspine",
            domain = "misc",
            displayName = "Jacketspine",
            modelFqcn = "io.legado.app.core.host.jacketspine.JacketspineInput",
            hostFqcn = "io.legado.app.core.host.jacketspine.JacketspineHost",
            statsFqcn = "io.legado.app.core.host.jacketspine.JacketspineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jacketwrap",
            domain = "misc",
            displayName = "Jacketwrap",
            modelFqcn = "io.legado.app.core.host.jacketwrap.JacketwrapInput",
            hostFqcn = "io.legado.app.core.host.jacketwrap.JacketwrapHost",
            statsFqcn = "io.legado.app.core.host.jacketwrap.JacketwrapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jacquardbarblank",
            domain = "blank",
            displayName = "Jacquard Bar Blank",
            modelFqcn = "io.legado.app.core.host.jacquardbarblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.jacquardbarblank.JacquardBarBlankHost",
            statsFqcn = "io.legado.app.core.host.jacquardbarblank.JacquardBarBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jadepolishform",
            domain = "form",
            displayName = "Jadepolishform",
            modelFqcn = "io.legado.app.core.host.jadepolishform.JadepolishformError",
            hostFqcn = "io.legado.app.core.host.jadepolishform.JadepolishformHost",
            statsFqcn = "io.legado.app.core.host.jadepolishform.JadepolishformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jadeweight",
            domain = "weight",
            displayName = "Jadeweight",
            modelFqcn = "io.legado.app.core.host.jadeweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.jadeweight.JadeweightHost",
            statsFqcn = "io.legado.app.core.host.jadeweight.JadeweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jamblowblank",
            domain = "blank",
            displayName = "Jamblowblank",
            modelFqcn = "io.legado.app.core.host.jamblowblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.jamblowblank.JamblowblankHost",
            statsFqcn = "io.legado.app.core.host.jamblowblank.JamblowblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jarkeep",
            domain = "misc",
            displayName = "Jar Keep",
            modelFqcn = "io.legado.app.core.host.jarkeep.GuardReason",
            hostFqcn = "io.legado.app.core.host.jarkeep.JarKeepHost",
            statsFqcn = "io.legado.app.core.host.jarkeep.JarKeepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jasmineblank",
            domain = "blank",
            displayName = "Jasmineblank",
            modelFqcn = "io.legado.app.core.host.jasmineblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.jasmineblank.JasmineblankHost",
            statsFqcn = "io.legado.app.core.host.jasmineblank.JasmineblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jasmineform",
            domain = "form",
            displayName = "Jasmineform",
            modelFqcn = "io.legado.app.core.host.jasmineform.FormReason",
            hostFqcn = "io.legado.app.core.host.jasmineform.JasmineformHost",
            statsFqcn = "io.legado.app.core.host.jasmineform.JasmineformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jasminestep",
            domain = "step",
            displayName = "Jasminestep",
            modelFqcn = "io.legado.app.core.host.jasminestep.StepReason",
            hostFqcn = "io.legado.app.core.host.jasminestep.JasminestepHost",
            statsFqcn = "io.legado.app.core.host.jasminestep.JasminestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jasmineweight",
            domain = "weight",
            displayName = "Jasmineweight",
            modelFqcn = "io.legado.app.core.host.jasmineweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.jasmineweight.JasmineweightHost",
            statsFqcn = "io.legado.app.core.host.jasmineweight.JasmineweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.joinerystep",
            domain = "step",
            displayName = "Joinery Step",
            modelFqcn = "io.legado.app.core.host.joinerystep.JoineryStepInput",
            hostFqcn = "io.legado.app.core.host.joinerystep.JoineryStepHost",
            statsFqcn = "io.legado.app.core.host.joinerystep.JoineryStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jumpblank",
            domain = "blank",
            displayName = "Jumpblank",
            modelFqcn = "io.legado.app.core.host.jumpblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.jumpblank.JumpblankHost",
            statsFqcn = "io.legado.app.core.host.jumpblank.JumpblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jumpcalc",
            domain = "misc",
            displayName = "Jumpcalc",
            modelFqcn = "io.legado.app.core.host.jumpcalc.CalcState",
            hostFqcn = "io.legado.app.core.host.jumpcalc.JumpcalcHost",
            statsFqcn = "io.legado.app.core.host.jumpcalc.JumpcalcStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jumplist",
            domain = "list",
            displayName = "Jumplist",
            modelFqcn = "io.legado.app.core.host.jumplist.JumpEntry",
            hostFqcn = "io.legado.app.core.host.jumplist.JumplistHost",
            statsFqcn = "io.legado.app.core.host.jumplist.JumplistStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.jumpmark",
            domain = "misc",
            displayName = "Jumpmark",
            modelFqcn = "io.legado.app.core.host.jumpmark.MarkState",
            hostFqcn = "io.legado.app.core.host.jumpmark.JumpmarkHost",
            statsFqcn = "io.legado.app.core.host.jumpmark.JumpmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.junkform",
            domain = "form",
            displayName = "Junk Form",
            modelFqcn = "io.legado.app.core.host.junkform.HullSample",
            hostFqcn = "io.legado.app.core.host.junkform.JunkFormHost",
            statsFqcn = "io.legado.app.core.host.junkform.JunkFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.keybitblank",
            domain = "blank",
            displayName = "Keybitblank",
            modelFqcn = "io.legado.app.core.host.keybitblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.keybitblank.KeybitblankHost",
            statsFqcn = "io.legado.app.core.host.keybitblank.KeybitblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kilncrackblank",
            domain = "blank",
            displayName = "Kilncrackblank",
            modelFqcn = "io.legado.app.core.host.kilncrackblank.KilncrackblankSpec",
            hostFqcn = "io.legado.app.core.host.kilncrackblank.KilncrackblankHost",
            statsFqcn = "io.legado.app.core.host.kilncrackblank.KilncrackblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kilnfirestep",
            domain = "step",
            displayName = "Kilnfire Step",
            modelFqcn = "io.legado.app.core.host.kilnfirestep.KilnfireStage",
            hostFqcn = "io.legado.app.core.host.kilnfirestep.KilnfireStepHost",
            statsFqcn = "io.legado.app.core.host.kilnfirestep.KilnfireStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kilnform",
            domain = "form",
            displayName = "Kiln Form",
            modelFqcn = "io.legado.app.core.host.kilnform.KilnFormModel",
            hostFqcn = "io.legado.app.core.host.kilnform.KilnFormHost",
            statsFqcn = "io.legado.app.core.host.kilnform.KilnFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kilnrackblank",
            domain = "blank",
            displayName = "Kilnrack Blank",
            modelFqcn = "io.legado.app.core.host.kilnrackblank.RackCode",
            hostFqcn = "io.legado.app.core.host.kilnrackblank.KilnrackBlankHost",
            statsFqcn = "io.legado.app.core.host.kilnrackblank.RackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kitebalanceweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.kitebalanceweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.kitebalanceweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.kitebalanceweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kiteframeform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.kiteframeform.FormParams",
            hostFqcn = "io.legado.app.core.host.kiteframeform.FormHost",
            statsFqcn = "io.legado.app.core.host.kiteframeform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kitegluestep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.kitegluestep.StepParams",
            hostFqcn = "io.legado.app.core.host.kitegluestep.StepHost",
            statsFqcn = "io.legado.app.core.host.kitegluestep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kitestringblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.kitestringblank.BlankParams",
            hostFqcn = "io.legado.app.core.host.kitestringblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.kitestringblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.klindomeform",
            domain = "form",
            displayName = "Klindome Form",
            modelFqcn = "io.legado.app.core.host.klindomeform.KlindomeFormCode",
            hostFqcn = "io.legado.app.core.host.klindomeform.KlindomeFormHost",
            statsFqcn = "io.legado.app.core.host.klindomeform.KlindomeFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.knotweedblank",
            domain = "blank",
            displayName = "Knotweedblank",
            modelFqcn = "io.legado.app.core.host.knotweedblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.knotweedblank.KnotweedblankHost",
            statsFqcn = "io.legado.app.core.host.knotweedblank.KnotweedblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.knotweedform",
            domain = "form",
            displayName = "Knotweedform",
            modelFqcn = "io.legado.app.core.host.knotweedform.FormReason",
            hostFqcn = "io.legado.app.core.host.knotweedform.KnotweedformHost",
            statsFqcn = "io.legado.app.core.host.knotweedform.KnotweedformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.knotweedstep",
            domain = "step",
            displayName = "Knotweedstep",
            modelFqcn = "io.legado.app.core.host.knotweedstep.StepReason",
            hostFqcn = "io.legado.app.core.host.knotweedstep.KnotweedstepHost",
            statsFqcn = "io.legado.app.core.host.knotweedstep.KnotweedstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.knotweedweight",
            domain = "weight",
            displayName = "Knotweedweight",
            modelFqcn = "io.legado.app.core.host.knotweedweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.knotweedweight.KnotweedweightHost",
            statsFqcn = "io.legado.app.core.host.knotweedweight.KnotweedweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.koiweight",
            domain = "weight",
            displayName = "Koi Weight",
            modelFqcn = "io.legado.app.core.host.koiweight.GroupTraits",
            hostFqcn = "io.legado.app.core.host.koiweight.KoiWeightHost",
            statsFqcn = "io.legado.app.core.host.koiweight.KoiWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.kojiweight",
            domain = "weight",
            displayName = "Koji Weight",
            modelFqcn = "io.legado.app.core.host.kojiweight.BatchRecord",
            hostFqcn = "io.legado.app.core.host.kojiweight.KojiWeightHost",
            statsFqcn = "io.legado.app.core.host.kojiweight.KojiWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lacinghookweight",
            domain = "weight",
            displayName = "Lacinghook Weight",
            modelFqcn = "io.legado.app.core.host.lacinghookweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.lacinghookweight.LacinghookWeightHost",
            statsFqcn = "io.legado.app.core.host.lacinghookweight.LacinghookWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lacquerfilmweight",
            domain = "weight",
            displayName = "Lacquerfilmweight",
            modelFqcn = "io.legado.app.core.host.lacquerfilmweight.WeightErrorCode",
            hostFqcn = "io.legado.app.core.host.lacquerfilmweight.LacquerfilmweightHost",
            statsFqcn = "io.legado.app.core.host.lacquerfilmweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lacquerform",
            domain = "form",
            displayName = "Lacquerform",
            modelFqcn = "io.legado.app.core.host.lacquerform.LacquerformStatus",
            hostFqcn = "io.legado.app.core.host.lacquerform.LacquerformHost",
            statsFqcn = "io.legado.app.core.host.lacquerform.LacquerformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ladleweight",
            domain = "weight",
            displayName = "Ladle Weight",
            modelFqcn = "io.legado.app.core.host.ladleweight.LadleWeightSample",
            hostFqcn = "io.legado.app.core.host.ladleweight.LadleWeightHost",
            statsFqcn = "io.legado.app.core.host.ladleweight.LadleWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lampglow",
            domain = "misc",
            displayName = "Lampglow",
            modelFqcn = "io.legado.app.core.host.lampglow.LampSpec",
            hostFqcn = "io.legado.app.core.host.lampglow.LampglowHost",
            statsFqcn = "io.legado.app.core.host.lampglow.LampglowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lampshadeform",
            domain = "form",
            displayName = "Lampshade Form",
            modelFqcn = "io.legado.app.core.host.lampshadeform.LampshadeFormModel",
            hostFqcn = "io.legado.app.core.host.lampshadeform.LampshadeFormHost",
            statsFqcn = "io.legado.app.core.host.lampshadeform.LampshadeFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lanternform",
            domain = "form",
            displayName = "Lantern Form",
            modelFqcn = "io.legado.app.core.host.lanternform.LanternFormInput",
            hostFqcn = "io.legado.app.core.host.lanternform.LanternFormHost",
            statsFqcn = "io.legado.app.core.host.lanternform.LanternFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lashjointstep",
            domain = "step",
            displayName = "Lash Joint Step",
            modelFqcn = "io.legado.app.core.host.lashjointstep.LashJointStage",
            hostFqcn = "io.legado.app.core.host.lashjointstep.LashJointStepHost",
            statsFqcn = "io.legado.app.core.host.lashjointstep.LashJointStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lastfitstep",
            domain = "step",
            displayName = "Lastfitstep",
            modelFqcn = "io.legado.app.core.host.lastfitstep.LastfitstepStage",
            hostFqcn = "io.legado.app.core.host.lastfitstep.LastfitstepHost",
            statsFqcn = "io.legado.app.core.host.lastfitstep.LastfitstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latchweight",
            domain = "weight",
            displayName = "Latchweight",
            modelFqcn = "io.legado.app.core.host.latchweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.latchweight.LatchweightHost",
            statsFqcn = "io.legado.app.core.host.latchweight.LatchweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latticeangle",
            domain = "misc",
            displayName = "Latticeangle",
            modelFqcn = "io.legado.app.core.host.latticeangle.AngleLayout",
            hostFqcn = "io.legado.app.core.host.latticeangle.LatticeangleHost",
            statsFqcn = "io.legado.app.core.host.latticeangle.LatticeangleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latticeblank",
            domain = "blank",
            displayName = "Latticeblank",
            modelFqcn = "io.legado.app.core.host.latticeblank.BlankLayout",
            hostFqcn = "io.legado.app.core.host.latticeblank.LatticeblankHost",
            statsFqcn = "io.legado.app.core.host.latticeblank.LatticeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latticecell",
            domain = "misc",
            displayName = "Latticecell",
            modelFqcn = "io.legado.app.core.host.latticecell.CellLayout",
            hostFqcn = "io.legado.app.core.host.latticecell.LatticecellHost",
            statsFqcn = "io.legado.app.core.host.latticecell.LatticecellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latticedepth",
            domain = "misc",
            displayName = "Latticedepth",
            modelFqcn = "io.legado.app.core.host.latticedepth.DepthLayout",
            hostFqcn = "io.legado.app.core.host.latticedepth.LatticedepthHost",
            statsFqcn = "io.legado.app.core.host.latticedepth.LatticedepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.latticeweight",
            domain = "weight",
            displayName = "Lattice Weight",
            modelFqcn = "io.legado.app.core.host.latticeweight.LatticeWeightErr",
            hostFqcn = "io.legado.app.core.host.latticeweight.LatticeWeightHost",
            statsFqcn = "io.legado.app.core.host.latticeweight.LatticeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layercarvestep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.layercarvestep.StepGrade",
            hostFqcn = "io.legado.app.core.host.layercarvestep.StepHost",
            statsFqcn = "io.legado.app.core.host.layercarvestep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layercount",
            domain = "misc",
            displayName = "Layercount",
            modelFqcn = "io.legado.app.core.host.layercount.LayerCountScheme",
            hostFqcn = "io.legado.app.core.host.layercount.LayercountHost",
            statsFqcn = "io.legado.app.core.host.layercount.LayercountStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layertoggle",
            domain = "misc",
            displayName = "Layer Toggle",
            modelFqcn = "io.legado.app.core.host.layertoggle.LayerKind",
            hostFqcn = "io.legado.app.core.host.layertoggle.LayerToggleHost",
            statsFqcn = "io.legado.app.core.host.layertoggle.LayerToggleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layout2",
            domain = "misc",
            displayName = "layout2",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = "io.legado.app.core.host.layout2.LayoutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layoutbreak",
            domain = "misc",
            displayName = "Layoutbreak",
            modelFqcn = "io.legado.app.core.host.layoutbreak.BreakSegment",
            hostFqcn = "io.legado.app.core.host.layoutbreak.LayoutbreakHost",
            statsFqcn = "io.legado.app.core.host.layoutbreak.LayoutbreakStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layoutcache",
            domain = "misc",
            displayName = "Layoutcache",
            modelFqcn = "io.legado.app.core.host.layoutcache.CacheEntry",
            hostFqcn = "io.legado.app.core.host.layoutcache.LayoutcacheHost",
            statsFqcn = "io.legado.app.core.host.layoutcache.LayoutcacheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layoutcell",
            domain = "misc",
            displayName = "Layoutcell",
            modelFqcn = "io.legado.app.core.host.layoutcell.CellRow",
            hostFqcn = "io.legado.app.core.host.layoutcell.LayoutcellHost",
            statsFqcn = "io.legado.app.core.host.layoutcell.LayoutcellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.layoutscan",
            domain = "misc",
            displayName = "Layoutscan",
            modelFqcn = "io.legado.app.core.host.layoutscan.BlockKind",
            hostFqcn = "io.legado.app.core.host.layoutscan.LayoutscanHost",
            statsFqcn = "io.legado.app.core.host.layoutscan.LayoutscanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.leafgradeblank",
            domain = "blank",
            displayName = "Leafgradeblank",
            modelFqcn = "io.legado.app.core.host.leafgradeblank.LeafgradeblankFallback",
            hostFqcn = "io.legado.app.core.host.leafgradeblank.LeafgradeblankHost",
            statsFqcn = "io.legado.app.core.host.leafgradeblank.LeafgradeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lecturematstep",
            domain = "step",
            displayName = "Lecturematstep",
            modelFqcn = "io.legado.app.core.host.lecturematstep.LecturematstepModel",
            hostFqcn = "io.legado.app.core.host.lecturematstep.LecturematstepHost",
            statsFqcn = "io.legado.app.core.host.lecturematstep.LecturematstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ledgerweight",
            domain = "weight",
            displayName = "Ledgerweight",
            modelFqcn = "io.legado.app.core.host.ledgerweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.ledgerweight.LedgerweightHost",
            statsFqcn = "io.legado.app.core.host.ledgerweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.letterfitweight",
            domain = "weight",
            displayName = "Letterfit Weight",
            modelFqcn = "io.legado.app.core.host.letterfitweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.letterfitweight.LetterfitWeightHost",
            statsFqcn = "io.legado.app.core.host.letterfitweight.LetterfitWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lidcrackblank",
            domain = "blank",
            displayName = "Lid Crack Blank",
            modelFqcn = "io.legado.app.core.host.lidcrackblank.LidCrackBlankModel",
            hostFqcn = "io.legado.app.core.host.lidcrackblank.LidCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.lidcrackblank.LidCrackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lifecycle2",
            domain = "misc",
            displayName = "lifecycle2",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = "io.legado.app.core.host.lifecycle2.LifeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lilacblank",
            domain = "blank",
            displayName = "Lilacblank",
            modelFqcn = "io.legado.app.core.host.lilacblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.lilacblank.LilacblankHost",
            statsFqcn = "io.legado.app.core.host.lilacblank.LilacblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lilacform",
            domain = "form",
            displayName = "Lilacform",
            modelFqcn = "io.legado.app.core.host.lilacform.FormReason",
            hostFqcn = "io.legado.app.core.host.lilacform.LilacformHost",
            statsFqcn = "io.legado.app.core.host.lilacform.LilacformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lilacstep",
            domain = "step",
            displayName = "Lilacstep",
            modelFqcn = "io.legado.app.core.host.lilacstep.StepReason",
            hostFqcn = "io.legado.app.core.host.lilacstep.LilacstepHost",
            statsFqcn = "io.legado.app.core.host.lilacstep.LilacstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lilacweight",
            domain = "weight",
            displayName = "Lilacweight",
            modelFqcn = "io.legado.app.core.host.lilacweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.lilacweight.LilacweightHost",
            statsFqcn = "io.legado.app.core.host.lilacweight.LilacweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.limbtillerstep",
            domain = "step",
            displayName = "Limbtillerstep",
            modelFqcn = "io.legado.app.core.host.limbtillerstep.LimbtillerstepModel",
            hostFqcn = "io.legado.app.core.host.limbtillerstep.LimbtillerstepHost",
            statsFqcn = "io.legado.app.core.host.limbtillerstep.LimbtillerstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.limekilnform",
            domain = "form",
            displayName = "Limekiln Form",
            modelFqcn = "io.legado.app.core.host.limekilnform.LimekilnFormCode",
            hostFqcn = "io.legado.app.core.host.limekilnform.LimekilnFormHost",
            statsFqcn = "io.legado.app.core.host.limekilnform.LimekilnFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.limepitweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.limepitweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.limepitweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.limepitweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.linegrid",
            domain = "misc",
            displayName = "Linegrid",
            modelFqcn = "io.legado.app.core.host.linegrid.GridRow",
            hostFqcn = "io.legado.app.core.host.linegrid.LinegridHost",
            statsFqcn = "io.legado.app.core.host.linegrid.LinegridStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.linehanging",
            domain = "misc",
            displayName = "Linehanging",
            modelFqcn = "io.legado.app.core.host.linehanging.CharKind",
            hostFqcn = "io.legado.app.core.host.linehanging.LinehangingHost",
            statsFqcn = "io.legado.app.core.host.linehanging.LinehangingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.linekern",
            domain = "misc",
            displayName = "Linekern",
            modelFqcn = "io.legado.app.core.host.linekern.KernGlyph",
            hostFqcn = "io.legado.app.core.host.linekern.LinekernHost",
            statsFqcn = "io.legado.app.core.host.linekern.LinekernStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.linemark",
            domain = "misc",
            displayName = "Linemark",
            modelFqcn = "io.legado.app.core.host.linemark.MarkPlacement",
            hostFqcn = "io.legado.app.core.host.linemark.LinemarkHost",
            statsFqcn = "io.legado.app.core.host.linemark.LinemarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lintelstep",
            domain = "step",
            displayName = "Lintel Step",
            modelFqcn = "io.legado.app.core.host.lintelstep.StepModel",
            hostFqcn = "io.legado.app.core.host.lintelstep.LintelStepHost",
            statsFqcn = "io.legado.app.core.host.lintelstep.LintelStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lipchipblank",
            domain = "blank",
            displayName = "Lip Chip Blank",
            modelFqcn = "io.legado.app.core.host.lipchipblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.lipchipblank.LipChipBlankHost",
            statsFqcn = "io.legado.app.core.host.lipchipblank.LipChipBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.liquorweight",
            domain = "weight",
            displayName = "Liquorweight",
            modelFqcn = "io.legado.app.core.host.liquorweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.liquorweight.LiquorweightHost",
            statsFqcn = "io.legado.app.core.host.liquorweight.LiquorweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loadbearingweight",
            domain = "weight",
            displayName = "Loadbearingweight",
            modelFqcn = "io.legado.app.core.host.loadbearingweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.loadbearingweight.LoadbearingweightHost",
            statsFqcn = "io.legado.app.core.host.loadbearingweight.LoadbearingweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loadspanweight",
            domain = "weight",
            displayName = "Loadspanweight",
            modelFqcn = "io.legado.app.core.host.loadspanweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.loadspanweight.LoadspanweightHost",
            statsFqcn = "io.legado.app.core.host.loadspanweight.LoadspanweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockblank",
            domain = "blank",
            displayName = "Lockblank",
            modelFqcn = "io.legado.app.core.host.lockblank.LockblankModel",
            hostFqcn = "io.legado.app.core.host.lockblank.LockblankHost",
            statsFqcn = "io.legado.app.core.host.lockblank.LockblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockloop",
            domain = "misc",
            displayName = "Lockloop",
            modelFqcn = "io.legado.app.core.host.lockloop.LockloopModel",
            hostFqcn = "io.legado.app.core.host.lockloop.LockloopHost",
            statsFqcn = "io.legado.app.core.host.lockloop.LockloopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockmask",
            domain = "misc",
            displayName = "Lockmask",
            modelFqcn = "io.legado.app.core.host.lockmask.BlockKind",
            hostFqcn = "io.legado.app.core.host.lockmask.LockmaskHost",
            statsFqcn = "io.legado.app.core.host.lockmask.LockmaskStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockpin",
            domain = "pin",
            displayName = "Lockpin",
            modelFqcn = "io.legado.app.core.host.lockpin.PinReason",
            hostFqcn = "io.legado.app.core.host.lockpin.LockpinHost",
            statsFqcn = "io.legado.app.core.host.lockpin.LockpinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockstep",
            domain = "step",
            displayName = "Lockstep",
            modelFqcn = "io.legado.app.core.host.lockstep.LockstepModel",
            hostFqcn = "io.legado.app.core.host.lockstep.LockstepHost",
            statsFqcn = "io.legado.app.core.host.lockstep.LockstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.locktimeout",
            domain = "misc",
            displayName = "Locktimeout",
            modelFqcn = "io.legado.app.core.host.locktimeout.TimeoutReason",
            hostFqcn = "io.legado.app.core.host.locktimeout.LocktimeoutHost",
            statsFqcn = "io.legado.app.core.host.locktimeout.LocktimeoutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockverify",
            domain = "misc",
            displayName = "Lockverify",
            modelFqcn = "io.legado.app.core.host.lockverify.GesturePoint",
            hostFqcn = "io.legado.app.core.host.lockverify.LockverifyHost",
            statsFqcn = "io.legado.app.core.host.lockverify.LockverifyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lockweight",
            domain = "weight",
            displayName = "Lockweight",
            modelFqcn = "io.legado.app.core.host.lockweight.LockweightModel",
            hostFqcn = "io.legado.app.core.host.lockweight.LockweightHost",
            statsFqcn = "io.legado.app.core.host.lockweight.LockweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lodestoneblank",
            domain = "blank",
            displayName = "Lodestone Blank",
            modelFqcn = "io.legado.app.core.host.lodestoneblank.LodestoneBlankInput",
            hostFqcn = "io.legado.app.core.host.lodestoneblank.LodestoneBlankHost",
            statsFqcn = "io.legado.app.core.host.lodestoneblank.LodestoneBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.longpress",
            domain = "misc",
            displayName = "Longpress",
            modelFqcn = "io.legado.app.core.host.longpress.LongpressVerdict",
            hostFqcn = "io.legado.app.core.host.longpress.LongpressHost",
            statsFqcn = "io.legado.app.core.host.longpress.LongpressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.longtableform",
            domain = "form",
            displayName = "Longtableform",
            modelFqcn = "io.legado.app.core.host.longtableform.FormReason",
            hostFqcn = "io.legado.app.core.host.longtableform.LongtableformHost",
            statsFqcn = "io.legado.app.core.host.longtableform.LongtableformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loomshuttleform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.loomshuttleform.FormModel",
            hostFqcn = "io.legado.app.core.host.loomshuttleform.FormHost",
            statsFqcn = "io.legado.app.core.host.loomshuttleform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loomstep",
            domain = "step",
            displayName = "Loom Step",
            modelFqcn = "io.legado.app.core.host.loomstep.LoomStepModel",
            hostFqcn = "io.legado.app.core.host.loomstep.LoomStepHost",
            statsFqcn = "io.legado.app.core.host.loomstep.LoomStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loopholeblank",
            domain = "blank",
            displayName = "Loophole Blank",
            modelFqcn = "io.legado.app.core.host.loopholeblank.LoopholeBlankRequest",
            hostFqcn = "io.legado.app.core.host.loopholeblank.LoopholeBlankHost",
            statsFqcn = "io.legado.app.core.host.loopholeblank.LoopholeBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loreatlas",
            domain = "misc",
            displayName = "Loreatlas",
            modelFqcn = "io.legado.app.core.host.loreatlas.AtlasPerson",
            hostFqcn = "io.legado.app.core.host.loreatlas.LoreatlasHost",
            statsFqcn = "io.legado.app.core.host.loreatlas.LoreatlasStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loreindex",
            domain = "misc",
            displayName = "Loreindex",
            modelFqcn = "io.legado.app.core.host.loreindex.IndexRecord",
            hostFqcn = "io.legado.app.core.host.loreindex.LoreindexHost",
            statsFqcn = "io.legado.app.core.host.loreindex.LoreindexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.loremerge",
            domain = "misc",
            displayName = "Loremerge",
            modelFqcn = "io.legado.app.core.host.loremerge.MergeRecord",
            hostFqcn = "io.legado.app.core.host.loremerge.LoremergeHost",
            statsFqcn = "io.legado.app.core.host.loremerge.LoremergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lorepin",
            domain = "pin",
            displayName = "Lorepin",
            modelFqcn = "io.legado.app.core.host.lorepin.PinEntry",
            hostFqcn = "io.legado.app.core.host.lorepin.LorepinHost",
            statsFqcn = "io.legado.app.core.host.lorepin.LorepinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lotusblank",
            domain = "blank",
            displayName = "Lotusblank",
            modelFqcn = "io.legado.app.core.host.lotusblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.lotusblank.LotusblankHost",
            statsFqcn = "io.legado.app.core.host.lotusblank.LotusblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lotuspod",
            domain = "misc",
            displayName = "Lotuspod",
            modelFqcn = "io.legado.app.core.host.lotuspod.PodReason",
            hostFqcn = "io.legado.app.core.host.lotuspod.LotuspodHost",
            statsFqcn = "io.legado.app.core.host.lotuspod.LotuspodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lotusstep",
            domain = "step",
            displayName = "Lotusstep",
            modelFqcn = "io.legado.app.core.host.lotusstep.StepReason",
            hostFqcn = "io.legado.app.core.host.lotusstep.LotusstepHost",
            statsFqcn = "io.legado.app.core.host.lotusstep.LotusstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.lotusweight",
            domain = "weight",
            displayName = "Lotusweight",
            modelFqcn = "io.legado.app.core.host.lotusweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.lotusweight.LotusweightHost",
            statsFqcn = "io.legado.app.core.host.lotusweight.LotusweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.magnolblank",
            domain = "blank",
            displayName = "Magnolblank",
            modelFqcn = "io.legado.app.core.host.magnolblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.magnolblank.MagnolblankHost",
            statsFqcn = "io.legado.app.core.host.magnolblank.MagnolblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.magnolform",
            domain = "form",
            displayName = "Magnolform",
            modelFqcn = "io.legado.app.core.host.magnolform.FormReason",
            hostFqcn = "io.legado.app.core.host.magnolform.MagnolformHost",
            statsFqcn = "io.legado.app.core.host.magnolform.MagnolformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.magnolstep",
            domain = "step",
            displayName = "Magnolstep",
            modelFqcn = "io.legado.app.core.host.magnolstep.StepReason",
            hostFqcn = "io.legado.app.core.host.magnolstep.MagnolstepHost",
            statsFqcn = "io.legado.app.core.host.magnolstep.MagnolstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.magnolweight",
            domain = "weight",
            displayName = "Magnolweight",
            modelFqcn = "io.legado.app.core.host.magnolweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.magnolweight.MagnolweightHost",
            statsFqcn = "io.legado.app.core.host.magnolweight.MagnolweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mallowblank",
            domain = "blank",
            displayName = "Mallowblank",
            modelFqcn = "io.legado.app.core.host.mallowblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.mallowblank.MallowblankHost",
            statsFqcn = "io.legado.app.core.host.mallowblank.MallowblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mallowform",
            domain = "form",
            displayName = "Mallowform",
            modelFqcn = "io.legado.app.core.host.mallowform.FormReason",
            hostFqcn = "io.legado.app.core.host.mallowform.MallowformHost",
            statsFqcn = "io.legado.app.core.host.mallowform.MallowformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mallowstep",
            domain = "step",
            displayName = "Mallowstep",
            modelFqcn = "io.legado.app.core.host.mallowstep.StepReason",
            hostFqcn = "io.legado.app.core.host.mallowstep.MallowstepHost",
            statsFqcn = "io.legado.app.core.host.mallowstep.MallowstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mallowweight",
            domain = "weight",
            displayName = "Mallowweight",
            modelFqcn = "io.legado.app.core.host.mallowweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.mallowweight.MallowweightHost",
            statsFqcn = "io.legado.app.core.host.mallowweight.MallowweightStats",
            dependsOnAndroid = false
        )
    )
}
