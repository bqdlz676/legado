// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard05 {
    val entries: List<HostEntry> = listOf(
        HostEntry(
            pkg = "io.legado.app.core.host.statsheet",
            domain = "misc",
            displayName = "statsheet",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statspan",
            domain = "misc",
            displayName = "Statspan",
            modelFqcn = "io.legado.app.core.host.statspan.SpanDay",
            hostFqcn = "io.legado.app.core.host.statspan.StatspanHost",
            statsFqcn = "io.legado.app.core.host.statspan.StatspanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statstreak",
            domain = "misc",
            displayName = "Statstreak",
            modelFqcn = "io.legado.app.core.host.statstreak.StreakDay",
            hostFqcn = "io.legado.app.core.host.statstreak.StatstreakHost",
            statsFqcn = "io.legado.app.core.host.statstreak.StatstreakStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statusbatt",
            domain = "misc",
            displayName = "Status Batt",
            modelFqcn = "io.legado.app.core.host.statusbatt.BattOutcome",
            hostFqcn = "io.legado.app.core.host.statusbatt.StatusBattHost",
            statsFqcn = "io.legado.app.core.host.statusbatt.StatusBattStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statusblank",
            domain = "blank",
            displayName = "Status Blank",
            modelFqcn = "io.legado.app.core.host.statusblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.statusblank.StatusBlankHost",
            statsFqcn = "io.legado.app.core.host.statusblank.StatusBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statusclock",
            domain = "misc",
            displayName = "Status Clock",
            modelFqcn = "io.legado.app.core.host.statusclock.ClockOutcome",
            hostFqcn = "io.legado.app.core.host.statusclock.StatusClockHost",
            statsFqcn = "io.legado.app.core.host.statusclock.StatusClockStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statustip",
            domain = "misc",
            displayName = "Status Tip",
            modelFqcn = "io.legado.app.core.host.statustip.TipOutcome",
            hostFqcn = "io.legado.app.core.host.statustip.StatusTipHost",
            statsFqcn = "io.legado.app.core.host.statustip.StatusTipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.staveleakblank",
            domain = "blank",
            displayName = "Stave Leak Blank",
            modelFqcn = "io.legado.app.core.host.staveleakblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.staveleakblank.StaveLeakBlankHost",
            statsFqcn = "io.legado.app.core.host.staveleakblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.steamer",
            domain = "misc",
            displayName = "Steamer",
            modelFqcn = "io.legado.app.core.host.steamer.SteamerModel",
            hostFqcn = "io.legado.app.core.host.steamer.SteamerHost",
            statsFqcn = "io.legado.app.core.host.steamer.SteamerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.steamerbasketform",
            domain = "form",
            displayName = "Steamerbasketform",
            modelFqcn = "io.legado.app.core.host.steamerbasketform.FormBounds",
            hostFqcn = "io.legado.app.core.host.steamerbasketform.SteamerbasketformHost",
            statsFqcn = "io.legado.app.core.host.steamerbasketform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.steamventweight",
            domain = "weight",
            displayName = "Steamventweight",
            modelFqcn = "io.legado.app.core.host.steamventweight.WeightBounds",
            hostFqcn = "io.legado.app.core.host.steamventweight.SteamventweightHost",
            statsFqcn = "io.legado.app.core.host.steamventweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.steelyardform",
            domain = "form",
            displayName = "Steelyard Form",
            modelFqcn = "io.legado.app.core.host.steelyardform.SteelyardFormCode",
            hostFqcn = "io.legado.app.core.host.steelyardform.SteelyardFormHost",
            statsFqcn = "io.legado.app.core.host.steelyardform.SteelyardFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.steepagestep",
            domain = "step",
            displayName = "Steepagestep",
            modelFqcn = "io.legado.app.core.host.steepagestep.SteepStage",
            hostFqcn = "io.legado.app.core.host.steepagestep.SteepagestepHost",
            statsFqcn = "io.legado.app.core.host.steepagestep.SteepagestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stelaform",
            domain = "form",
            displayName = "Stela Form",
            modelFqcn = "io.legado.app.core.host.stelaform.StelaFormCode",
            hostFqcn = "io.legado.app.core.host.stelaform.StelaFormHost",
            statsFqcn = "io.legado.app.core.host.stelaform.StelaFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stemcrackblank",
            domain = "blank",
            displayName = "Stem Crack Blank",
            modelFqcn = "io.legado.app.core.host.stemcrackblank.BlankAction",
            hostFqcn = "io.legado.app.core.host.stemcrackblank.StemCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.stemcrackblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stemsocketblank",
            domain = "blank",
            displayName = "Stemsocketblank",
            modelFqcn = "io.legado.app.core.host.stemsocketblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.stemsocketblank.StemsocketblankHost",
            statsFqcn = "io.legado.app.core.host.stemsocketblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stickpairstep",
            domain = "step",
            displayName = "Stick Pair Step",
            modelFqcn = "io.legado.app.core.host.stickpairstep.StickPairStepModel",
            hostFqcn = "io.legado.app.core.host.stickpairstep.StickPairStepHost",
            statsFqcn = "io.legado.app.core.host.stickpairstep.StickPairStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stockpilestep",
            domain = "step",
            displayName = "Stockpilestep",
            modelFqcn = "io.legado.app.core.host.stockpilestep.StepLevel",
            hostFqcn = "io.legado.app.core.host.stockpilestep.StockpilestepHost",
            statsFqcn = "io.legado.app.core.host.stockpilestep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stonechimestep",
            domain = "step",
            displayName = "Stonechime Step",
            modelFqcn = "io.legado.app.core.host.stonechimestep.StonechimeStepModel",
            hostFqcn = "io.legado.app.core.host.stonechimestep.StonechimeStepHost",
            statsFqcn = "io.legado.app.core.host.stonechimestep.StonechimeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strapwear",
            domain = "misc",
            displayName = "Strap Wear",
            modelFqcn = "io.legado.app.core.host.strapwear.WeightScheme",
            hostFqcn = "io.legado.app.core.host.strapwear.StrapWearHost",
            statsFqcn = "io.legado.app.core.host.strapwear.StrapWearStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strawbreakblank",
            domain = "blank",
            displayName = "Strawbreakblank",
            modelFqcn = "io.legado.app.core.host.strawbreakblank.StrawbreakblankModel",
            hostFqcn = "io.legado.app.core.host.strawbreakblank.StrawbreakblankHost",
            statsFqcn = "io.legado.app.core.host.strawbreakblank.StrawbreakblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strawcushionform",
            domain = "form",
            displayName = "Straw Cushion",
            modelFqcn = "io.legado.app.core.host.strawcushionform.StrawCushionFormInput",
            hostFqcn = "io.legado.app.core.host.strawcushionform.StrawCushionHost",
            statsFqcn = "io.legado.app.core.host.strawcushionform.StrawCushionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strawknitstep",
            domain = "step",
            displayName = "Strawknitstep",
            modelFqcn = "io.legado.app.core.host.strawknitstep.StrawknitstepModel",
            hostFqcn = "io.legado.app.core.host.strawknitstep.StrawknitstepHost",
            statsFqcn = "io.legado.app.core.host.strawknitstep.StrawknitstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strawmatform",
            domain = "form",
            displayName = "Strawmat Form",
            modelFqcn = "io.legado.app.core.host.strawmatform.StrawmatFormConst",
            hostFqcn = "io.legado.app.core.host.strawmatform.StrawmatFormHost",
            statsFqcn = "io.legado.app.core.host.strawmatform.StrawmatFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.streetblockweight",
            domain = "weight",
            displayName = "Streetblockweight",
            modelFqcn = "io.legado.app.core.host.streetblockweight.BlockProfile",
            hostFqcn = "io.legado.app.core.host.streetblockweight.StreetblockweightHost",
            statsFqcn = "io.legado.app.core.host.streetblockweight.StreetblockweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.strikeweight",
            domain = "weight",
            displayName = "Strike Weight",
            modelFqcn = "io.legado.app.core.host.strikeweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.strikeweight.StrikeWeightHost",
            statsFqcn = "io.legado.app.core.host.strikeweight.StrikeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stringblank",
            domain = "blank",
            displayName = "Stringblank",
            modelFqcn = "io.legado.app.core.host.stringblank.StringblankModel",
            hostFqcn = "io.legado.app.core.host.stringblank.StringblankHost",
            statsFqcn = "io.legado.app.core.host.stringblank.StringblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.stripgaugeweight",
            domain = "weight",
            displayName = "Stripgauge Weight",
            modelFqcn = "io.legado.app.core.host.stripgaugeweight.StripgaugeWeightConst",
            hostFqcn = "io.legado.app.core.host.stripgaugeweight.StripgaugeWeightHost",
            statsFqcn = "io.legado.app.core.host.stripgaugeweight.GaugeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sugarcaneform",
            domain = "form",
            displayName = "Sugarcane Form",
            modelFqcn = "io.legado.app.core.host.sugarcaneform.SugarcaneFormModel",
            hostFqcn = "io.legado.app.core.host.sugarcaneform.SugarcaneFormHost",
            statsFqcn = "io.legado.app.core.host.sugarcaneform.SugarcaneFormBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sugarmillstep",
            domain = "step",
            displayName = "Sugarmill Step",
            modelFqcn = "io.legado.app.core.host.sugarmillstep.SugarmillStepModel",
            hostFqcn = "io.legado.app.core.host.sugarmillstep.SugarmillStepHost",
            statsFqcn = "io.legado.app.core.host.sugarmillstep.SugarmillStepBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sundialstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.sundialstep.StepRank",
            hostFqcn = "io.legado.app.core.host.sundialstep.StepHost",
            statsFqcn = "io.legado.app.core.host.sundialstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.swallowstep",
            domain = "step",
            displayName = "Swallow Step",
            modelFqcn = "io.legado.app.core.host.swallowstep.TrackPoint",
            hostFqcn = "io.legado.app.core.host.swallowstep.SwallowStepHost",
            statsFqcn = "io.legado.app.core.host.swallowstep.SwallowStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.swiperule",
            domain = "misc",
            displayName = "Swiperule",
            modelFqcn = "io.legado.app.core.host.swiperule.RuleDir",
            hostFqcn = "io.legado.app.core.host.swiperule.SwiperuleHost",
            statsFqcn = "io.legado.app.core.host.swiperule.SwiperuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.swordbladeform",
            domain = "form",
            displayName = "Blade Form",
            modelFqcn = "io.legado.app.core.host.swordbladeform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.swordbladeform.BladeFormHost",
            statsFqcn = "io.legado.app.core.host.swordbladeform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syncclock",
            domain = "misc",
            displayName = "Syncclock",
            modelFqcn = "io.legado.app.core.host.syncclock.ClockState",
            hostFqcn = "io.legado.app.core.host.syncclock.SyncclockHost",
            statsFqcn = "io.legado.app.core.host.syncclock.ClockStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syncconflict",
            domain = "misc",
            displayName = "Syncconflict",
            modelFqcn = "io.legado.app.core.host.syncconflict.ConflictEntry",
            hostFqcn = "io.legado.app.core.host.syncconflict.SyncconflictHost",
            statsFqcn = "io.legado.app.core.host.syncconflict.ConflictStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syncmark",
            domain = "misc",
            displayName = "Sync Mark",
            modelFqcn = "io.legado.app.core.host.syncmark.MarkKind",
            hostFqcn = "io.legado.app.core.host.syncmark.SyncMarkHost",
            statsFqcn = "io.legado.app.core.host.syncmark.SyncMarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syncpull",
            domain = "misc",
            displayName = "Syncpull",
            modelFqcn = "io.legado.app.core.host.syncpull.PullEntry",
            hostFqcn = "io.legado.app.core.host.syncpull.SyncpullHost",
            statsFqcn = "io.legado.app.core.host.syncpull.PullStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syncpush",
            domain = "misc",
            displayName = "Syncpush",
            modelFqcn = "io.legado.app.core.host.syncpush.PushEntry",
            hostFqcn = "io.legado.app.core.host.syncpush.SyncpushHost",
            statsFqcn = "io.legado.app.core.host.syncpush.PushStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syrupboilweight",
            domain = "weight",
            displayName = "Syrupboil Weight",
            modelFqcn = "io.legado.app.core.host.syrupboilweight.SyrupboilScheme",
            hostFqcn = "io.legado.app.core.host.syrupboilweight.SyrupboilWeightHost",
            statsFqcn = "io.legado.app.core.host.syrupboilweight.SyrupboilCohortStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.syrupcook",
            domain = "misc",
            displayName = "Syrup Cook",
            modelFqcn = "io.legado.app.core.host.syrupcook.CookReason",
            hostFqcn = "io.legado.app.core.host.syrupcook.SyrupCookHost",
            statsFqcn = "io.legado.app.core.host.syrupcook.SyrupCookStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabbar",
            domain = "misc",
            displayName = "Tabbar",
            modelFqcn = "io.legado.app.core.host.tabbar.TabSlot",
            hostFqcn = "io.legado.app.core.host.tabbar.TabbarHost",
            statsFqcn = "io.legado.app.core.host.tabbar.TabbarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabblank",
            domain = "blank",
            displayName = "Tabblank",
            modelFqcn = "io.legado.app.core.host.tabblank.TabblankPresentation",
            hostFqcn = "io.legado.app.core.host.tabblank.TabblankHost",
            statsFqcn = "io.legado.app.core.host.tabblank.TabblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabblank2",
            domain = "misc",
            displayName = "Tabblank2",
            modelFqcn = "io.legado.app.core.host.tabblank2.Tabblank2Resolution",
            hostFqcn = "io.legado.app.core.host.tabblank2.Tabblank2Host",
            statsFqcn = "io.legado.app.core.host.tabblank2.Tabblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabindex",
            domain = "misc",
            displayName = "Tabindex",
            modelFqcn = "io.legado.app.core.host.tabindex.TabSlot",
            hostFqcn = "io.legado.app.core.host.tabindex.TabindexHost",
            statsFqcn = "io.legado.app.core.host.tabindex.TabindexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablecite",
            domain = "misc",
            displayName = "Tablecite",
            modelFqcn = "io.legado.app.core.host.tablecite.CellRef",
            hostFqcn = "io.legado.app.core.host.tablecite.TableciteHost",
            statsFqcn = "io.legado.app.core.host.tablecite.TableciteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablefold",
            domain = "misc",
            displayName = "Tablefold",
            modelFqcn = "io.legado.app.core.host.tablefold.FoldedCell",
            hostFqcn = "io.legado.app.core.host.tablefold.TablefoldHost",
            statsFqcn = "io.legado.app.core.host.tablefold.TablefoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablegloss",
            domain = "misc",
            displayName = "Tablegloss",
            modelFqcn = "io.legado.app.core.host.tablegloss.GlossPlacement",
            hostFqcn = "io.legado.app.core.host.tablegloss.TableglossHost",
            statsFqcn = "io.legado.app.core.host.tablegloss.TableglossStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablepin",
            domain = "pin",
            displayName = "Tablepin",
            modelFqcn = "io.legado.app.core.host.tablepin.PinnedColumn",
            hostFqcn = "io.legado.app.core.host.tablepin.TablepinHost",
            statsFqcn = "io.legado.app.core.host.tablepin.TablepinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablerank",
            domain = "rank",
            displayName = "Tablerank",
            modelFqcn = "io.legado.app.core.host.tablerank.TableFrame",
            hostFqcn = "io.legado.app.core.host.tablerank.TablerankHost",
            statsFqcn = "io.legado.app.core.host.tablerank.TablerankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tableread",
            domain = "misc",
            displayName = "Tableread",
            modelFqcn = "io.legado.app.core.host.tableread.RawRow",
            hostFqcn = "io.legado.app.core.host.tableread.TablereadHost",
            statsFqcn = "io.legado.app.core.host.tableread.TablereadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablespan",
            domain = "misc",
            displayName = "Tablespan",
            modelFqcn = "io.legado.app.core.host.tablespan.SpanInput",
            hostFqcn = "io.legado.app.core.host.tablespan.TablespanHost",
            statsFqcn = "io.legado.app.core.host.tablespan.TablespanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablewrap",
            domain = "misc",
            displayName = "Tablewrap",
            modelFqcn = "io.legado.app.core.host.tablewrap.WrapLine",
            hostFqcn = "io.legado.app.core.host.tablewrap.TablewrapHost",
            statsFqcn = "io.legado.app.core.host.tablewrap.TablewrapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tablift",
            domain = "misc",
            displayName = "Tablift",
            modelFqcn = "io.legado.app.core.host.tablift.TabliftState",
            hostFqcn = "io.legado.app.core.host.tablift.TabliftHost",
            statsFqcn = "io.legado.app.core.host.tablift.TabliftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabroute",
            domain = "misc",
            displayName = "Tabroute",
            modelFqcn = "io.legado.app.core.host.tabroute.TabrouteMark",
            hostFqcn = "io.legado.app.core.host.tabroute.TabrouteHost",
            statsFqcn = "io.legado.app.core.host.tabroute.TabrouteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabsearch",
            domain = "search",
            displayName = "Tabsearch",
            modelFqcn = "io.legado.app.core.host.tabsearch.TabsearchDecision",
            hostFqcn = "io.legado.app.core.host.tabsearch.TabsearchHost",
            statsFqcn = "io.legado.app.core.host.tabsearch.TabsearchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tabstack2",
            domain = "misc",
            displayName = "Tabstack2",
            modelFqcn = "io.legado.app.core.host.tabstack2.StackSlot",
            hostFqcn = "io.legado.app.core.host.tabstack2.Tabstack2Host",
            statsFqcn = "io.legado.app.core.host.tabstack2.Tabstack2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tagblank",
            domain = "blank",
            displayName = "Tagblank",
            modelFqcn = "io.legado.app.core.host.tagblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.tagblank.TagblankHost",
            statsFqcn = "io.legado.app.core.host.tagblank.TagblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tagfold",
            domain = "misc",
            displayName = "Tagfold",
            modelFqcn = "io.legado.app.core.host.tagfold.FoldResult",
            hostFqcn = "io.legado.app.core.host.tagfold.TagfoldHost",
            statsFqcn = "io.legado.app.core.host.tagfold.TagfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tagpeel",
            domain = "misc",
            displayName = "Tagpeel",
            modelFqcn = "io.legado.app.core.host.tagpeel.PeelResult",
            hostFqcn = "io.legado.app.core.host.tagpeel.TagpeelHost",
            statsFqcn = "io.legado.app.core.host.tagpeel.TagpeelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tagstrip",
            domain = "misc",
            displayName = "Tagstrip",
            modelFqcn = "io.legado.app.core.host.tagstrip.StripResult",
            hostFqcn = "io.legado.app.core.host.tagstrip.TagstripHost",
            statsFqcn = "io.legado.app.core.host.tagstrip.TagstripStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tallowblank",
            domain = "blank",
            displayName = "Tallow Blank",
            modelFqcn = "io.legado.app.core.host.tallowblank.TallowBlankModel",
            hostFqcn = "io.legado.app.core.host.tallowblank.TallowBlankHost",
            statsFqcn = "io.legado.app.core.host.tallowblank.TallowBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tallyblank",
            domain = "blank",
            displayName = "Tallyblank",
            modelFqcn = "io.legado.app.core.host.tallyblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.tallyblank.TallyblankHost",
            statsFqcn = "io.legado.app.core.host.tallyblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tanninstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.tanninstep.StepModel",
            hostFqcn = "io.legado.app.core.host.tanninstep.StepHost",
            statsFqcn = "io.legado.app.core.host.tanninstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tapgrid",
            domain = "misc",
            displayName = "Tapgrid",
            modelFqcn = "io.legado.app.core.host.tapgrid.TapgridCol",
            hostFqcn = "io.legado.app.core.host.tapgrid.TapgridHost",
            statsFqcn = "io.legado.app.core.host.tapgrid.TapgridStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tapzone",
            domain = "misc",
            displayName = "Tap Zone",
            modelFqcn = "io.legado.app.core.host.tapzone.Zone",
            hostFqcn = "io.legado.app.core.host.tapzone.TapZoneHost",
            statsFqcn = "io.legado.app.core.host.tapzone.TapZoneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.targetweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.targetweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.targetweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.targetweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tautweight",
            domain = "weight",
            displayName = "Taut Weight",
            modelFqcn = "io.legado.app.core.host.tautweight.ScoreRange",
            hostFqcn = "io.legado.app.core.host.tautweight.TautWeightHost",
            statsFqcn = "io.legado.app.core.host.tautweight.TautWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.teacakeform",
            domain = "form",
            displayName = "Teacakeform",
            modelFqcn = "io.legado.app.core.host.teacakeform.FormKind",
            hostFqcn = "io.legado.app.core.host.teacakeform.TeacakeformHost",
            statsFqcn = "io.legado.app.core.host.teacakeform.TeacakeformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.teacupblank",
            domain = "blank",
            displayName = "Teacupblank",
            modelFqcn = "io.legado.app.core.host.teacupblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.teacupblank.TeacupblankHost",
            statsFqcn = "io.legado.app.core.host.teacupblank.TeacupblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.teahorseform",
            domain = "form",
            displayName = "Teahorse Form",
            modelFqcn = "io.legado.app.core.host.teahorseform.FormMark",
            hostFqcn = "io.legado.app.core.host.teahorseform.TeahorseFormHost",
            statsFqcn = "io.legado.app.core.host.teahorseform.TeahorseFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tearoastform",
            domain = "form",
            displayName = "Tearoastform",
            modelFqcn = "io.legado.app.core.host.tearoastform.TearoastformInput",
            hostFqcn = "io.legado.app.core.host.tearoastform.TearoastformHost",
            statsFqcn = "io.legado.app.core.host.tearoastform.TearoastformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tengblank",
            domain = "blank",
            displayName = "Tengblank",
            modelFqcn = "io.legado.app.core.host.tengblank.BlankRing",
            hostFqcn = "io.legado.app.core.host.tengblank.TengblankHost",
            statsFqcn = "io.legado.app.core.host.tengblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tengstep",
            domain = "step",
            displayName = "Tengstep",
            modelFqcn = "io.legado.app.core.host.tengstep.ConcentrationSample",
            hostFqcn = "io.legado.app.core.host.tengstep.TengstepHost",
            statsFqcn = "io.legado.app.core.host.tengstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tengweight",
            domain = "weight",
            displayName = "Fiber Weight",
            modelFqcn = "io.legado.app.core.host.tengweight.WeightErrorCode",
            hostFqcn = "io.legado.app.core.host.tengweight.FiberWeightHost",
            statsFqcn = "io.legado.app.core.host.tengweight.FiberWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tenonfitstep",
            domain = "step",
            displayName = "Tenonfitstep",
            modelFqcn = "io.legado.app.core.host.tenonfitstep.FitStep",
            hostFqcn = "io.legado.app.core.host.tenonfitstep.TenonfitstepHost",
            statsFqcn = "io.legado.app.core.host.tenonfitstep.TenonfitstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.terraceweight",
            domain = "weight",
            displayName = "Terrace Weight",
            modelFqcn = "io.legado.app.core.host.terraceweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.terraceweight.TerraceWeightHost",
            statsFqcn = "io.legado.app.core.host.terraceweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.terraincontour",
            domain = "misc",
            displayName = "Terrain Contour",
            modelFqcn = "io.legado.app.core.host.terraincontour.ContourLevel",
            hostFqcn = "io.legado.app.core.host.terraincontour.TerrainContourHost",
            statsFqcn = "io.legado.app.core.host.terraincontour.TerrainContourStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.terrainrelief",
            domain = "misc",
            displayName = "Terrain Relief",
            modelFqcn = "io.legado.app.core.host.terrainrelief.ReliefSpec",
            hostFqcn = "io.legado.app.core.host.terrainrelief.TerrainReliefHost",
            statsFqcn = "io.legado.app.core.host.terrainrelief.TerrainReliefStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.texttransform",
            domain = "form",
            displayName = "Text Transform",
            modelFqcn = "io.legado.app.core.host.texttransform.TransformKind",
            hostFqcn = "io.legado.app.core.host.texttransform.TextTransformHost",
            statsFqcn = "io.legado.app.core.host.texttransform.TextTransformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.themeblank",
            domain = "blank",
            displayName = "Themeblank",
            modelFqcn = "io.legado.app.core.host.themeblank.BkReason",
            hostFqcn = "io.legado.app.core.host.themeblank.ThemeblankHost",
            statsFqcn = "io.legado.app.core.host.themeblank.ThemeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.themecontrast",
            domain = "misc",
            displayName = "Themecontrast",
            modelFqcn = "io.legado.app.core.host.themecontrast.TcSpec",
            hostFqcn = "io.legado.app.core.host.themecontrast.ThemecontrastHost",
            statsFqcn = "io.legado.app.core.host.themecontrast.ThemecontrastStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.themedye",
            domain = "misc",
            displayName = "Themedye",
            modelFqcn = "io.legado.app.core.host.themedye.DyeSpec",
            hostFqcn = "io.legado.app.core.host.themedye.ThemedyeHost",
            statsFqcn = "io.legado.app.core.host.themedye.ThemedyeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.themepal",
            domain = "misc",
            displayName = "Themepal",
            modelFqcn = "io.legado.app.core.host.themepal.PalSpec",
            hostFqcn = "io.legado.app.core.host.themepal.ThemepalHost",
            statsFqcn = "io.legado.app.core.host.themepal.ThemepalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.themepresets",
            domain = "misc",
            displayName = "Theme Presets",
            modelFqcn = "io.legado.app.core.host.themepresets.PresetItem",
            hostFqcn = "io.legado.app.core.host.themepresets.ThemePresetsHost",
            statsFqcn = "io.legado.app.core.host.themepresets.ThemePresetsStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.threshfloorform",
            domain = "form",
            displayName = "Threshfloor Form",
            modelFqcn = "io.legado.app.core.host.threshfloorform.YardInput",
            hostFqcn = "io.legado.app.core.host.threshfloorform.ThreshfloorFormHost",
            statsFqcn = "io.legado.app.core.host.threshfloorform.ThreshfloorFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.throwingstep",
            domain = "step",
            displayName = "Throwing Step",
            modelFqcn = "io.legado.app.core.host.throwingstep.ThrowingStepModel",
            hostFqcn = "io.legado.app.core.host.throwingstep.ThrowingStepHost",
            statsFqcn = "io.legado.app.core.host.throwingstep.ThrowingStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.throwshapestep",
            domain = "step",
            displayName = "Throwshape Step",
            modelFqcn = "io.legado.app.core.host.throwshapestep.StepStage",
            hostFqcn = "io.legado.app.core.host.throwshapestep.ThrowshapeStepHost",
            statsFqcn = "io.legado.app.core.host.throwshapestep.ThrowshapeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.thumb",
            domain = "misc",
            displayName = "thumb",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.thumbblank",
            domain = "blank",
            displayName = "Thumbblank",
            modelFqcn = "io.legado.app.core.host.thumbblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.thumbblank.ThumbblankHost",
            statsFqcn = "io.legado.app.core.host.thumbblank.ThumbblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.thumbgap",
            domain = "misc",
            displayName = "Thumbgap",
            modelFqcn = "io.legado.app.core.host.thumbgap.GapConfig",
            hostFqcn = "io.legado.app.core.host.thumbgap.ThumbgapHost",
            statsFqcn = "io.legado.app.core.host.thumbgap.ThumbgapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.thumbgrip",
            domain = "misc",
            displayName = "Thumbgrip",
            modelFqcn = "io.legado.app.core.host.thumbgrip.GripConfig",
            hostFqcn = "io.legado.app.core.host.thumbgrip.ThumbgripHost",
            statsFqcn = "io.legado.app.core.host.thumbgrip.ThumbgripStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.thumbslide",
            domain = "misc",
            displayName = "Thumbslide",
            modelFqcn = "io.legado.app.core.host.thumbslide.SlideTrackConfig",
            hostFqcn = "io.legado.app.core.host.thumbslide.ThumbslideHost",
            statsFqcn = "io.legado.app.core.host.thumbslide.ThumbslideStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tideform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.tideform.WaterLevelSample",
            hostFqcn = "io.legado.app.core.host.tideform.FormHost",
            statsFqcn = "io.legado.app.core.host.tideform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tiecord",
            domain = "cord",
            displayName = "Tiecord",
            modelFqcn = "io.legado.app.core.host.tiecord.TiecordModel",
            hostFqcn = "io.legado.app.core.host.tiecord.TiecordHost",
            statsFqcn = "io.legado.app.core.host.tiecord.TiecordStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tilebreakblank",
            domain = "blank",
            displayName = "Tilebreak",
            modelFqcn = "io.legado.app.core.host.tilebreakblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.tilebreakblank.TilebreakHost",
            statsFqcn = "io.legado.app.core.host.tilebreakblank.TilebreakStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tilemoldweight",
            domain = "weight",
            displayName = "Tilemold Weight",
            modelFqcn = "io.legado.app.core.host.tilemoldweight.KilnSlot",
            hostFqcn = "io.legado.app.core.host.tilemoldweight.TilemoldWeightHost",
            statsFqcn = "io.legado.app.core.host.tilemoldweight.WeightComparison",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.timeblank",
            domain = "blank",
            displayName = "Timeblank",
            modelFqcn = "io.legado.app.core.host.timeblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.timeblank.TimeblankHost",
            statsFqcn = "io.legado.app.core.host.timeblank.TimeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.timeestimate",
            domain = "misc",
            displayName = "Timeestimate",
            modelFqcn = "io.legado.app.core.host.timeestimate.EstimateRule",
            hostFqcn = "io.legado.app.core.host.timeestimate.TimeestimateHost",
            statsFqcn = "io.legado.app.core.host.timeestimate.TimeestimateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.timefmt",
            domain = "misc",
            displayName = "Timefmt",
            modelFqcn = "io.legado.app.core.host.timefmt.FmtRule",
            hostFqcn = "io.legado.app.core.host.timefmt.TimefmtHost",
            statsFqcn = "io.legado.app.core.host.timefmt.TimefmtStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.timelinelegend",
            domain = "misc",
            displayName = "Timeline Legend",
            modelFqcn = "io.legado.app.core.host.timelinelegend.LegendBand",
            hostFqcn = "io.legado.app.core.host.timelinelegend.TimelineLegendHost",
            statsFqcn = "io.legado.app.core.host.timelinelegend.TimelineLegendStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.timeread",
            domain = "misc",
            displayName = "Timeread",
            modelFqcn = "io.legado.app.core.host.timeread.ReadRule",
            hostFqcn = "io.legado.app.core.host.timeread.TimereadHost",
            statsFqcn = "io.legado.app.core.host.timeread.TimereadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tipcrackblank",
            domain = "blank",
            displayName = "Tip Crack Blank",
            modelFqcn = "io.legado.app.core.host.tipcrackblank.TipCrackBounds",
            hostFqcn = "io.legado.app.core.host.tipcrackblank.TipCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.tipcrackblank.TipCrackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.titleplate",
            domain = "misc",
            displayName = "Titleplate",
            modelFqcn = "io.legado.app.core.host.titleplate.PlateSpec",
            hostFqcn = "io.legado.app.core.host.titleplate.TitleplateHost",
            statsFqcn = "io.legado.app.core.host.titleplate.TitleplateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocbadge",
            domain = "misc",
            displayName = "Toc Badge",
            modelFqcn = "io.legado.app.core.host.tocbadge.BadgeVolume",
            hostFqcn = "io.legado.app.core.host.tocbadge.TocBadgeHost",
            statsFqcn = "io.legado.app.core.host.tocbadge.TocBadgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocblank2",
            domain = "misc",
            displayName = "Toc Blank2",
            modelFqcn = "io.legado.app.core.host.tocblank2.Blank2Row",
            hostFqcn = "io.legado.app.core.host.tocblank2.TocBlank2Host",
            statsFqcn = "io.legado.app.core.host.tocblank2.TocBlank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.toccurrent",
            domain = "misc",
            displayName = "Toc Current",
            modelFqcn = "io.legado.app.core.host.toccurrent.ChapterRef",
            hostFqcn = "io.legado.app.core.host.toccurrent.TocCurrentHost",
            statsFqcn = "io.legado.app.core.host.toccurrent.TocCurrentStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocdepth",
            domain = "misc",
            displayName = "Toc Depth",
            modelFqcn = "io.legado.app.core.host.tocdepth.DepthScheme",
            hostFqcn = "io.legado.app.core.host.tocdepth.TocDepthHost",
            statsFqcn = "io.legado.app.core.host.tocdepth.TocDepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocdepth2",
            domain = "misc",
            displayName = "Toc Depth2",
            modelFqcn = "io.legado.app.core.host.tocdepth2.Depth2Row",
            hostFqcn = "io.legado.app.core.host.tocdepth2.TocDepth2Host",
            statsFqcn = "io.legado.app.core.host.tocdepth2.TocDepth2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocfloat",
            domain = "misc",
            displayName = "Tocfloat",
            modelFqcn = "io.legado.app.core.host.tocfloat.FloatEntry",
            hostFqcn = "io.legado.app.core.host.tocfloat.TocfloatHost",
            statsFqcn = "io.legado.app.core.host.tocfloat.TocfloatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocfold",
            domain = "misc",
            displayName = "Toc Fold",
            modelFqcn = "io.legado.app.core.host.tocfold.TocNode",
            hostFqcn = "io.legado.app.core.host.tocfold.TocFoldHost",
            statsFqcn = "io.legado.app.core.host.tocfold.TocFoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocfold2",
            domain = "misc",
            displayName = "Toc Fold2",
            modelFqcn = "io.legado.app.core.host.tocfold2.TocFold2Row",
            hostFqcn = "io.legado.app.core.host.tocfold2.TocFold2Host",
            statsFqcn = "io.legado.app.core.host.tocfold2.TocFold2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tochit",
            domain = "misc",
            displayName = "Toc Hit",
            modelFqcn = "io.legado.app.core.host.tochit.TocHitEntry",
            hostFqcn = "io.legado.app.core.host.tochit.TocHitHost",
            statsFqcn = "io.legado.app.core.host.tochit.TocHitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocmark2",
            domain = "misc",
            displayName = "Toc Mark2",
            modelFqcn = "io.legado.app.core.host.tocmark2.Mark2Row",
            hostFqcn = "io.legado.app.core.host.tocmark2.TocMark2Host",
            statsFqcn = "io.legado.app.core.host.tocmark2.TocMark2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocsearch",
            domain = "search",
            displayName = "Toc Search",
            modelFqcn = "io.legado.app.core.host.tocsearch.TocRow",
            hostFqcn = "io.legado.app.core.host.tocsearch.TocSearchHost",
            statsFqcn = "io.legado.app.core.host.tocsearch.TocSearchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tocshut",
            domain = "misc",
            displayName = "Toc Shut",
            modelFqcn = "io.legado.app.core.host.tocshut.ShutKind",
            hostFqcn = "io.legado.app.core.host.tocshut.TocShutHost",
            statsFqcn = "io.legado.app.core.host.tocshut.TocShutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.toeboxblank",
            domain = "blank",
            displayName = "Toeboxblank",
            modelFqcn = "io.legado.app.core.host.toeboxblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.toeboxblank.ToeboxblankHost",
            statsFqcn = "io.legado.app.core.host.toeboxblank.ToeboxblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tofublockform",
            domain = "form",
            displayName = "Tofublock",
            modelFqcn = "io.legado.app.core.host.tofublockform.TofublockCode",
            hostFqcn = "io.legado.app.core.host.tofublockform.TofublockHost",
            statsFqcn = "io.legado.app.core.host.tofublockform.TofublockStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.toneweight",
            domain = "weight",
            displayName = "Tone Weight",
            modelFqcn = "io.legado.app.core.host.toneweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.toneweight.ToneWeightHost",
            statsFqcn = "io.legado.app.core.host.toneweight.ToneWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.torquewweight",
            domain = "weight",
            displayName = "Torquewweight",
            modelFqcn = "io.legado.app.core.host.torquewweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.torquewweight.TorquewweightHost",
            statsFqcn = "io.legado.app.core.host.torquewweight.TorquewweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.torrentstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.torrentstep.WaterLevelGrade",
            hostFqcn = "io.legado.app.core.host.torrentstep.StepHost",
            statsFqcn = "io.legado.app.core.host.torrentstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tortoiseblank",
            domain = "blank",
            displayName = "Tortoise Blank",
            modelFqcn = "io.legado.app.core.host.tortoiseblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.tortoiseblank.TortoiseBlankHost",
            statsFqcn = "io.legado.app.core.host.tortoiseblank.TortoiseBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.touranchor",
            domain = "misc",
            displayName = "Touranchor",
            modelFqcn = "io.legado.app.core.host.touranchor.TouranchorRect",
            hostFqcn = "io.legado.app.core.host.touranchor.TouranchorHost",
            statsFqcn = "io.legado.app.core.host.touranchor.TouranchorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tourblank",
            domain = "blank",
            displayName = "Tourblank",
            modelFqcn = "io.legado.app.core.host.tourblank.TourblankKind",
            hostFqcn = "io.legado.app.core.host.tourblank.TourblankHost",
            statsFqcn = "io.legado.app.core.host.tourblank.TourblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tourmask",
            domain = "misc",
            displayName = "Tourmask",
            modelFqcn = "io.legado.app.core.host.tourmask.TourmaskRect",
            hostFqcn = "io.legado.app.core.host.tourmask.TourmaskHost",
            statsFqcn = "io.legado.app.core.host.tourmask.TourmaskStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tourstep",
            domain = "step",
            displayName = "Tourstep",
            modelFqcn = "io.legado.app.core.host.tourstep.TourstepSpec",
            hostFqcn = "io.legado.app.core.host.tourstep.TourstepHost",
            statsFqcn = "io.legado.app.core.host.tourstep.TourstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.towerblank",
            domain = "blank",
            displayName = "Tower Blank",
            modelFqcn = "io.legado.app.core.host.towerblank.TowerBlankPoint",
            hostFqcn = "io.legado.app.core.host.towerblank.TowerBlankHost",
            statsFqcn = "io.legado.app.core.host.towerblank.TowerBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.toysound",
            domain = "misc",
            displayName = "Toy Sound",
            modelFqcn = "io.legado.app.core.host.toysound.FallbackKind",
            hostFqcn = "io.legado.app.core.host.toysound.ToySoundHost",
            statsFqcn = "io.legado.app.core.host.toysound.ToySoundStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.transblankz",
            domain = "misc",
            displayName = "Transblankz",
            modelFqcn = "io.legado.app.core.host.transblankz.BlankKind",
            hostFqcn = "io.legado.app.core.host.transblankz.TransblankzHost",
            statsFqcn = "io.legado.app.core.host.transblankz.TransblankzStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.translayer",
            domain = "misc",
            displayName = "Translayer",
            modelFqcn = "io.legado.app.core.host.translayer.LayerRow",
            hostFqcn = "io.legado.app.core.host.translayer.TranslayerHost",
            statsFqcn = "io.legado.app.core.host.translayer.TranslayerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.transpair",
            domain = "misc",
            displayName = "Transpair",
            modelFqcn = "io.legado.app.core.host.transpair.SentencePair",
            hostFqcn = "io.legado.app.core.host.transpair.TranspairHost",
            statsFqcn = "io.legado.app.core.host.transpair.TranspairStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.transstack",
            domain = "stack",
            displayName = "Transstack",
            modelFqcn = "io.legado.app.core.host.transstack.EngineEntry",
            hostFqcn = "io.legado.app.core.host.transstack.TransstackHost",
            statsFqcn = "io.legado.app.core.host.transstack.TransstackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.trimblank",
            domain = "blank",
            displayName = "Trimblank",
            modelFqcn = "io.legado.app.core.host.trimblank.TrimBlankOut",
            hostFqcn = "io.legado.app.core.host.trimblank.TrimblankHost",
            statsFqcn = "io.legado.app.core.host.trimblank.TrimblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.trimcorner",
            domain = "misc",
            displayName = "Trimcorner",
            modelFqcn = "io.legado.app.core.host.trimcorner.CornerArc",
            hostFqcn = "io.legado.app.core.host.trimcorner.TrimcornerHost",
            statsFqcn = "io.legado.app.core.host.trimcorner.TrimcornerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.trimedge",
            domain = "misc",
            displayName = "Trimedge",
            modelFqcn = "io.legado.app.core.host.trimedge.TrimEdgeRect",
            hostFqcn = "io.legado.app.core.host.trimedge.TrimedgeHost",
            statsFqcn = "io.legado.app.core.host.trimedge.TrimedgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.trimshadow",
            domain = "misc",
            displayName = "Trimshadow",
            modelFqcn = "io.legado.app.core.host.trimshadow.ShadowLayer",
            hostFqcn = "io.legado.app.core.host.trimshadow.TrimshadowHost",
            statsFqcn = "io.legado.app.core.host.trimshadow.TrimshadowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.triphammerform",
            domain = "form",
            displayName = "Triphammer Form",
            modelFqcn = "io.legado.app.core.host.triphammerform.TriphammerFormCode",
            hostFqcn = "io.legado.app.core.host.triphammerform.TriphammerFormHost",
            statsFqcn = "io.legado.app.core.host.triphammerform.TriphammerFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.trysquareblank",
            domain = "blank",
            displayName = "Trysquareblank",
            modelFqcn = "io.legado.app.core.host.trysquareblank.TrysquareblankArchetype",
            hostFqcn = "io.legado.app.core.host.trysquareblank.TrysquareblankHost",
            statsFqcn = "io.legado.app.core.host.trysquareblank.TrysquareblankBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsblank",
            domain = "blank",
            displayName = "Ttsblank",
            modelFqcn = "io.legado.app.core.host.ttsblank.BlankCause",
            hostFqcn = "io.legado.app.core.host.ttsblank.TtsblankHost",
            statsFqcn = "io.legado.app.core.host.ttsblank.TtsblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttspara",
            domain = "misc",
            displayName = "Ttspara",
            modelFqcn = "io.legado.app.core.host.ttspara.ParaSentence",
            hostFqcn = "io.legado.app.core.host.ttspara.TtsparaHost",
            statsFqcn = "io.legado.app.core.host.ttspara.TtsparaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsqueue",
            domain = "misc",
            displayName = "Ttsqueue",
            modelFqcn = "io.legado.app.core.host.ttsqueue.QueueItem",
            hostFqcn = "io.legado.app.core.host.ttsqueue.TtsqueueHost",
            statsFqcn = "io.legado.app.core.host.ttsqueue.TtsqueueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsrate",
            domain = "misc",
            displayName = "Ttsrate",
            modelFqcn = "io.legado.app.core.host.ttsrate.RateContext",
            hostFqcn = "io.legado.app.core.host.ttsrate.TtsrateHost",
            statsFqcn = "io.legado.app.core.host.ttsrate.TtsrateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsseek",
            domain = "misc",
            displayName = "Ttsseek",
            modelFqcn = "io.legado.app.core.host.ttsseek.SeekRange",
            hostFqcn = "io.legado.app.core.host.ttsseek.TtsseekHost",
            statsFqcn = "io.legado.app.core.host.ttsseek.TtsseekStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttssplit",
            domain = "misc",
            displayName = "Ttssplit",
            modelFqcn = "io.legado.app.core.host.ttssplit.SplitChunk",
            hostFqcn = "io.legado.app.core.host.ttssplit.TtssplitHost",
            statsFqcn = "io.legado.app.core.host.ttssplit.TtssplitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsvoice",
            domain = "misc",
            displayName = "Ttsvoice",
            modelFqcn = "io.legado.app.core.host.ttsvoice.VoiceCandidate",
            hostFqcn = "io.legado.app.core.host.ttsvoice.TtsvoiceHost",
            statsFqcn = "io.legado.app.core.host.ttsvoice.TtsvoiceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ttsword",
            domain = "word",
            displayName = "Ttsword",
            modelFqcn = "io.legado.app.core.host.ttsword.WordSegment",
            hostFqcn = "io.legado.app.core.host.ttsword.TtswordHost",
            statsFqcn = "io.legado.app.core.host.ttsword.TtswordStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tuftstep",
            domain = "step",
            displayName = "Tuft Step",
            modelFqcn = "io.legado.app.core.host.tuftstep.TuftStepInput",
            hostFqcn = "io.legado.app.core.host.tuftstep.TuftStepHost",
            statsFqcn = "io.legado.app.core.host.tuftstep.TuftStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tumbledrumblank",
            domain = "blank",
            displayName = "Tumbledrumblank",
            modelFqcn = "io.legado.app.core.host.tumbledrumblank.TumbledrumblankLimits",
            hostFqcn = "io.legado.app.core.host.tumbledrumblank.TumbledrumblankHost",
            statsFqcn = "io.legado.app.core.host.tumbledrumblank.TumbledrumblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tunebore",
            domain = "misc",
            displayName = "Tune Bore",
            modelFqcn = "io.legado.app.core.host.tunebore.Stage",
            hostFqcn = "io.legado.app.core.host.tunebore.TuneBoreHost",
            statsFqcn = "io.legado.app.core.host.tunebore.TuneBoreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tunepitchweight",
            domain = "weight",
            displayName = "Tunepitch Weight",
            modelFqcn = "io.legado.app.core.host.tunepitchweight.TunepitchWeightItem",
            hostFqcn = "io.legado.app.core.host.tunepitchweight.TunepitchWeightHost",
            statsFqcn = "io.legado.app.core.host.tunepitchweight.TunepitchWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.tuningpegblank",
            domain = "blank",
            displayName = "Tuningpeg Blank",
            modelFqcn = "io.legado.app.core.host.tuningpegblank.TuningpegBlankKind",
            hostFqcn = "io.legado.app.core.host.tuningpegblank.TuningpegBlankHost",
            statsFqcn = "io.legado.app.core.host.tuningpegblank.TuningpegBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.typeblank2",
            domain = "misc",
            displayName = "Typeblank2",
            modelFqcn = "io.legado.app.core.host.typeblank2.Typeblank2Scene",
            hostFqcn = "io.legado.app.core.host.typeblank2.Typeblank2Host",
            statsFqcn = "io.legado.app.core.host.typeblank2.Typeblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.typeline2",
            domain = "misc",
            displayName = "Typeline2",
            modelFqcn = "io.legado.app.core.host.typeline2.Typeline2HostState",
            hostFqcn = "io.legado.app.core.host.typeline2.Typeline2Host",
            statsFqcn = "io.legado.app.core.host.typeline2.Typeline2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.typescale",
            domain = "misc",
            displayName = "Typescale",
            modelFqcn = "io.legado.app.core.host.typescale.TypescaleHostState",
            hostFqcn = "io.legado.app.core.host.typescale.TypescaleHost",
            statsFqcn = "io.legado.app.core.host.typescale.TypescaleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.typetrack",
            domain = "misc",
            displayName = "Typetrack",
            modelFqcn = "io.legado.app.core.host.typetrack.TrackMode",
            hostFqcn = "io.legado.app.core.host.typetrack.TypetrackHost",
            statsFqcn = "io.legado.app.core.host.typetrack.TypetrackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.umbribarchordstep",
            domain = "step",
            displayName = "Umbribarchordstep",
            modelFqcn = "io.legado.app.core.host.umbribarchordstep.StepErrorCode",
            hostFqcn = "io.legado.app.core.host.umbribarchordstep.UmbribarchordstepHost",
            statsFqcn = "io.legado.app.core.host.umbribarchordstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.vatchamberblank",
            domain = "blank",
            displayName = "Vat Chamber Blank",
            modelFqcn = "io.legado.app.core.host.vatchamberblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.vatchamberblank.VatChamberBlankHost",
            statsFqcn = "io.legado.app.core.host.vatchamberblank.VatChamberBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.vatform",
            domain = "form",
            displayName = "Vat Form",
            modelFqcn = "io.legado.app.core.host.vatform.VatFormModel",
            hostFqcn = "io.legado.app.core.host.vatform.VatFormHost",
            statsFqcn = "io.legado.app.core.host.vatform.VatFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.vatscoopstep",
            domain = "step",
            displayName = "Vatscoopstep",
            modelFqcn = "io.legado.app.core.host.vatscoopstep.StepReason",
            hostFqcn = "io.legado.app.core.host.vatscoopstep.VatscoopstepHost",
            statsFqcn = "io.legado.app.core.host.vatscoopstep.VatscoopstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.vinegarform",
            domain = "form",
            displayName = "Vinegar Form",
            modelFqcn = "io.legado.app.core.host.vinegarform.FormSpec",
            hostFqcn = "io.legado.app.core.host.vinegarform.VinegarFormHost",
            statsFqcn = "io.legado.app.core.host.vinegarform.VinegarFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.voiceread",
            domain = "misc",
            displayName = "Voice Read",
            modelFqcn = "io.legado.app.core.host.voiceread.SpeakPhase",
            hostFqcn = "io.legado.app.core.host.voiceread.VoiceReadHost",
            statsFqcn = "io.legado.app.core.host.voiceread.VoiceReadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.volumetristate",
            domain = "misc",
            displayName = "Volume Tri State",
            modelFqcn = "io.legado.app.core.host.volumetristate.VolumeMode",
            hostFqcn = "io.legado.app.core.host.volumetristate.VolumeTriStateHost",
            statsFqcn = "io.legado.app.core.host.volumetristate.VolumeTriStateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.walkstaffform",
            domain = "form",
            displayName = "Walkstaff Form",
            modelFqcn = "io.legado.app.core.host.walkstaffform.WalkstaffFormLimits",
            hostFqcn = "io.legado.app.core.host.walkstaffform.WalkstaffFormHost",
            statsFqcn = "io.legado.app.core.host.walkstaffform.WalkstaffFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wanblank",
            domain = "blank",
            displayName = "Wanblank",
            modelFqcn = "io.legado.app.core.host.wanblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.wanblank.WanblankHost",
            statsFqcn = "io.legado.app.core.host.wanblank.WanblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wanjoin",
            domain = "misc",
            displayName = "Wanjoin",
            modelFqcn = "io.legado.app.core.host.wanjoin.JoinReason",
            hostFqcn = "io.legado.app.core.host.wanjoin.WanjoinHost",
            statsFqcn = "io.legado.app.core.host.wanjoin.WanjoinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wanloop",
            domain = "misc",
            displayName = "Wanloop",
            modelFqcn = "io.legado.app.core.host.wanloop.LoopReason",
            hostFqcn = "io.legado.app.core.host.wanloop.WanloopHost",
            statsFqcn = "io.legado.app.core.host.wanloop.WanloopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wanstep",
            domain = "step",
            displayName = "Wanstep",
            modelFqcn = "io.legado.app.core.host.wanstep.StepReason",
            hostFqcn = "io.legado.app.core.host.wanstep.WanstepHost",
            statsFqcn = "io.legado.app.core.host.wanstep.WanstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warfireblank",
            domain = "blank",
            displayName = "Warfire Blank",
            modelFqcn = "io.legado.app.core.host.warfireblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.warfireblank.WarfireBlankHost",
            statsFqcn = "io.legado.app.core.host.warfireblank.WarfireBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warmblank",
            domain = "blank",
            displayName = "Warmblank",
            modelFqcn = "io.legado.app.core.host.warmblank.WarmblankKind",
            hostFqcn = "io.legado.app.core.host.warmblank.WarmblankHost",
            statsFqcn = "io.legado.app.core.host.warmblank.WarmblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warmqueue",
            domain = "misc",
            displayName = "Warmqueue",
            modelFqcn = "io.legado.app.core.host.warmqueue.WarmqueueState",
            hostFqcn = "io.legado.app.core.host.warmqueue.WarmqueueHost",
            statsFqcn = "io.legado.app.core.host.warmqueue.WarmqueueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warmstat",
            domain = "misc",
            displayName = "Warmstat",
            modelFqcn = "io.legado.app.core.host.warmstat.WarmstatState",
            hostFqcn = "io.legado.app.core.host.warmstat.WarmstatHost",
            statsFqcn = "io.legado.app.core.host.warmstat.WarmstatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warmwin",
            domain = "misc",
            displayName = "Warmwin",
            modelFqcn = "io.legado.app.core.host.warmwin.WarmwinState",
            hostFqcn = "io.legado.app.core.host.warmwin.WarmwinHost",
            statsFqcn = "io.legado.app.core.host.warmwin.WarmwinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warpblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.warpblank.BlankModel",
            hostFqcn = "io.legado.app.core.host.warpblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.warpblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.warpcheckblank",
            domain = "blank",
            displayName = "Warpcheckblank",
            modelFqcn = "io.legado.app.core.host.warpcheckblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.warpcheckblank.WarpcheckblankHost",
            statsFqcn = "io.legado.app.core.host.warpcheckblank.WarpcheckblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.watchpostweight",
            domain = "weight",
            displayName = "Watchpost Weight",
            modelFqcn = "io.legado.app.core.host.watchpostweight.WeightRoute",
            hostFqcn = "io.legado.app.core.host.watchpostweight.WatchpostWeightHost",
            statsFqcn = "io.legado.app.core.host.watchpostweight.WatchpostWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.watchtowerstep",
            domain = "step",
            displayName = "Watchtower Step",
            modelFqcn = "io.legado.app.core.host.watchtowerstep.StepSpec",
            hostFqcn = "io.legado.app.core.host.watchtowerstep.WatchtowerStepHost",
            statsFqcn = "io.legado.app.core.host.watchtowerstep.WatchtowerStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.waterdropblank",
            domain = "blank",
            displayName = "Waterdropblank",
            modelFqcn = "io.legado.app.core.host.waterdropblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.waterdropblank.WaterdropblankHost",
            statsFqcn = "io.legado.app.core.host.waterdropblank.WaterdropblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.watermillform",
            domain = "form",
            displayName = "Watermillform",
            modelFqcn = "io.legado.app.core.host.watermillform.FormBound",
            hostFqcn = "io.legado.app.core.host.watermillform.WatermillformHost",
            statsFqcn = "io.legado.app.core.host.watermillform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.waterrunweight",
            domain = "weight",
            displayName = "Waterrun",
            modelFqcn = "io.legado.app.core.host.waterrunweight.WaterrunConst",
            hostFqcn = "io.legado.app.core.host.waterrunweight.WaterrunHost",
            statsFqcn = "io.legado.app.core.host.waterrunweight.WaterrunStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.waveblank",
            domain = "blank",
            displayName = "Waveblank",
            modelFqcn = "io.legado.app.core.host.waveblank.WaveblankMark",
            hostFqcn = "io.legado.app.core.host.waveblank.WaveblankHost",
            statsFqcn = "io.legado.app.core.host.waveblank.WaveblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavecrest",
            domain = "misc",
            displayName = "Wavecrest",
            modelFqcn = "io.legado.app.core.host.wavecrest.WavecrestMark",
            hostFqcn = "io.legado.app.core.host.wavecrest.WavecrestHost",
            statsFqcn = "io.legado.app.core.host.wavecrest.WavecrestStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavedamp",
            domain = "misc",
            displayName = "Wavedamp",
            modelFqcn = "io.legado.app.core.host.wavedamp.WavedampMark",
            hostFqcn = "io.legado.app.core.host.wavedamp.WavedampHost",
            statsFqcn = "io.legado.app.core.host.wavedamp.WavedampStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.waveform",
            domain = "form",
            displayName = "Waveform",
            modelFqcn = "io.legado.app.core.host.waveform.WaveMode",
            hostFqcn = "io.legado.app.core.host.waveform.WaveformHost",
            statsFqcn = "io.legado.app.core.host.waveform.WaveformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavefreq",
            domain = "misc",
            displayName = "Wavefreq",
            modelFqcn = "io.legado.app.core.host.wavefreq.WavefreqMark",
            hostFqcn = "io.legado.app.core.host.wavefreq.WavefreqHost",
            statsFqcn = "io.legado.app.core.host.wavefreq.WavefreqStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavemeter",
            domain = "misc",
            displayName = "Wavemeter",
            modelFqcn = "io.legado.app.core.host.wavemeter.MeterState",
            hostFqcn = "io.legado.app.core.host.wavemeter.WavemeterHost",
            statsFqcn = "io.legado.app.core.host.wavemeter.WavemeterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavemix",
            domain = "misc",
            displayName = "Wavemix",
            modelFqcn = "io.legado.app.core.host.wavemix.MixSegment",
            hostFqcn = "io.legado.app.core.host.wavemix.WavemixHost",
            statsFqcn = "io.legado.app.core.host.wavemix.WavemixStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wavetrace",
            domain = "misc",
            displayName = "Wavetrace",
            modelFqcn = "io.legado.app.core.host.wavetrace.TracePoint",
            hostFqcn = "io.legado.app.core.host.wavetrace.WavetraceHost",
            statsFqcn = "io.legado.app.core.host.wavetrace.WavetraceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weaveblank",
            domain = "blank",
            displayName = "Weave Blank",
            modelFqcn = "io.legado.app.core.host.weaveblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.weaveblank.WeaveBlankHost",
            statsFqcn = "io.legado.app.core.host.weaveblank.WeaveBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weavestage",
            domain = "misc",
            displayName = "Weavestage",
            modelFqcn = "io.legado.app.core.host.weavestage.WeaveStage",
            hostFqcn = "io.legado.app.core.host.weavestage.WeavestageHost",
            statsFqcn = "io.legado.app.core.host.weavestage.WeavestageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wedgeblockweight",
            domain = "weight",
            displayName = "Wedgeblockweight",
            modelFqcn = "io.legado.app.core.host.wedgeblockweight.WorkshopEntry",
            hostFqcn = "io.legado.app.core.host.wedgeblockweight.WedgeblockweightHost",
            statsFqcn = "io.legado.app.core.host.wedgeblockweight.WedgeblockweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weftinsertstep",
            domain = "step",
            displayName = "Weft Insert Step",
            modelFqcn = "io.legado.app.core.host.weftinsertstep.StepCode",
            hostFqcn = "io.legado.app.core.host.weftinsertstep.WeftInsertStepHost",
            statsFqcn = "io.legado.app.core.host.weftinsertstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weftweight",
            domain = "weight",
            displayName = "Weft Weight",
            modelFqcn = "io.legado.app.core.host.weftweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.weftweight.WeftWeightHost",
            statsFqcn = "io.legado.app.core.host.weftweight.WeftWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weighbeamstep",
            domain = "step",
            displayName = "Weigh Beam Step",
            modelFqcn = "io.legado.app.core.host.weighbeamstep.WeighBeamStepModel",
            hostFqcn = "io.legado.app.core.host.weighbeamstep.WeighBeamStepHost",
            statsFqcn = "io.legado.app.core.host.weighbeamstep.WeighBeamStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.weirstep",
            domain = "step",
            displayName = "Weirstep",
            modelFqcn = "io.legado.app.core.host.weirstep.WeirStepReason",
            hostFqcn = "io.legado.app.core.host.weirstep.WeirstepHost",
            statsFqcn = "io.legado.app.core.host.weirstep.WeirstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wellcurbform",
            domain = "form",
            displayName = "Wellcurbform",
            modelFqcn = "io.legado.app.core.host.wellcurbform.WellcurbformSpec",
            hostFqcn = "io.legado.app.core.host.wellcurbform.WellcurbformHost",
            statsFqcn = "io.legado.app.core.host.wellcurbform.WellcurbformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wheelsetform",
            domain = "form",
            displayName = "Wheelset Form",
            modelFqcn = "io.legado.app.core.host.wheelsetform.WheelsetFormInput",
            hostFqcn = "io.legado.app.core.host.wheelsetform.WheelsetFormHost",
            statsFqcn = "io.legado.app.core.host.wheelsetform.WheelsetFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wheelthrowstep",
            domain = "step",
            displayName = "Wheelthrowstep",
            modelFqcn = "io.legado.app.core.host.wheelthrowstep.WheelthrowStage",
            hostFqcn = "io.legado.app.core.host.wheelthrowstep.WheelthrowstepHost",
            statsFqcn = "io.legado.app.core.host.wheelthrowstep.WheelthrowstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.whetstoneform",
            domain = "form",
            displayName = "Whetstoneform",
            modelFqcn = "io.legado.app.core.host.whetstoneform.FormInput",
            hostFqcn = "io.legado.app.core.host.whetstoneform.WhetstoneformHost",
            statsFqcn = "io.legado.app.core.host.whetstoneform.WhetstoneformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.whistlerank",
            domain = "rank",
            displayName = "Whistle Rank",
            modelFqcn = "io.legado.app.core.host.whistlerank.RankEntry",
            hostFqcn = "io.legado.app.core.host.whistlerank.WhistleRankHost",
            statsFqcn = "io.legado.app.core.host.whistlerank.WhistleRankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.whitenessweight",
            domain = "weight",
            displayName = "Whiteness Weight",
            modelFqcn = "io.legado.app.core.host.whitenessweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.whitenessweight.WhitenessWeightHost",
            statsFqcn = "io.legado.app.core.host.whitenessweight.WhitenessWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wickweight",
            domain = "weight",
            displayName = "Wick Weight",
            modelFqcn = "io.legado.app.core.host.wickweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.wickweight.WickWeightHost",
            statsFqcn = "io.legado.app.core.host.wickweight.WickWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.willowweight",
            domain = "weight",
            displayName = "Willowweight",
            modelFqcn = "io.legado.app.core.host.willowweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.willowweight.WillowweightHost",
            statsFqcn = "io.legado.app.core.host.willowweight.WillowweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.winchform",
            domain = "form",
            displayName = "Winchform",
            modelFqcn = "io.legado.app.core.host.winchform.WinchformConstants",
            hostFqcn = "io.legado.app.core.host.winchform.WinchformHost",
            statsFqcn = "io.legado.app.core.host.winchform.WinchformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.windfanform",
            domain = "form",
            displayName = "Windfanform",
            modelFqcn = "io.legado.app.core.host.windfanform.FormError",
            hostFqcn = "io.legado.app.core.host.windfanform.WindfanformHost",
            statsFqcn = "io.legado.app.core.host.windfanform.WindfanformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.windflowweight",
            domain = "weight",
            displayName = "Windflowweight",
            modelFqcn = "io.legado.app.core.host.windflowweight.WindflowweightModel",
            hostFqcn = "io.legado.app.core.host.windflowweight.WindflowweightHost",
            statsFqcn = "io.legado.app.core.host.windflowweight.WindflowweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.windlassblank",
            domain = "blank",
            displayName = "Windlassblank",
            modelFqcn = "io.legado.app.core.host.windlassblank.BlankOutcome",
            hostFqcn = "io.legado.app.core.host.windlassblank.WindlassblankHost",
            statsFqcn = "io.legado.app.core.host.windlassblank.WindlassblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.windowlattice",
            domain = "misc",
            displayName = "Window Lattice",
            modelFqcn = "io.legado.app.core.host.windowlattice.LatticeCell",
            hostFqcn = "io.legado.app.core.host.windowlattice.WindowLatticeHost",
            statsFqcn = "io.legado.app.core.host.windowlattice.WindowLatticeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.windowpaperblank",
            domain = "blank",
            displayName = "Window Paper Blank",
            modelFqcn = "io.legado.app.core.host.windowpaperblank.WindowPaperBlankKind",
            hostFqcn = "io.legado.app.core.host.windowpaperblank.WindowPaperBlankHost",
            statsFqcn = "io.legado.app.core.host.windowpaperblank.WindowPaperBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.winecupform",
            domain = "form",
            displayName = "Winecup Form",
            modelFqcn = "io.legado.app.core.host.winecupform.WinecupFormModel",
            hostFqcn = "io.legado.app.core.host.winecupform.WinecupFormHost",
            statsFqcn = "io.legado.app.core.host.winecupform.WinecupFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.winnowerform",
            domain = "form",
            displayName = "Winnower Form",
            modelFqcn = "io.legado.app.core.host.winnowerform.WinnowerFormConst",
            hostFqcn = "io.legado.app.core.host.winnowerform.WinnowerFormHost",
            statsFqcn = "io.legado.app.core.host.winnowerform.WinnowerFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.winnowingstep",
            domain = "step",
            displayName = "Winnowing Step",
            modelFqcn = "io.legado.app.core.host.winnowingstep.StepGrade",
            hostFqcn = "io.legado.app.core.host.winnowingstep.WinnowingStepHost",
            statsFqcn = "io.legado.app.core.host.winnowingstep.WinnowingStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wisterblank",
            domain = "blank",
            displayName = "Wisterblank",
            modelFqcn = "io.legado.app.core.host.wisterblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.wisterblank.WisterblankHost",
            statsFqcn = "io.legado.app.core.host.wisterblank.WisterblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wisterform",
            domain = "form",
            displayName = "Wisterform",
            modelFqcn = "io.legado.app.core.host.wisterform.FormReason",
            hostFqcn = "io.legado.app.core.host.wisterform.WisterformHost",
            statsFqcn = "io.legado.app.core.host.wisterform.WisterformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wisterstep",
            domain = "step",
            displayName = "Wisterstep",
            modelFqcn = "io.legado.app.core.host.wisterstep.StepReason",
            hostFqcn = "io.legado.app.core.host.wisterstep.WisterstepHost",
            statsFqcn = "io.legado.app.core.host.wisterstep.WisterstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wisterweight",
            domain = "weight",
            displayName = "Wisterweight",
            modelFqcn = "io.legado.app.core.host.wisterweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.wisterweight.WisterweightHost",
            statsFqcn = "io.legado.app.core.host.wisterweight.WisterweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wmarkblank",
            domain = "blank",
            displayName = "Wmarkblank",
            modelFqcn = "io.legado.app.core.host.wmarkblank.BlankPresentation",
            hostFqcn = "io.legado.app.core.host.wmarkblank.WmarkblankHost",
            statsFqcn = "io.legado.app.core.host.wmarkblank.WmarkblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wmarkfade",
            domain = "misc",
            displayName = "Wmarkfade",
            modelFqcn = "io.legado.app.core.host.wmarkfade.FadeSpec",
            hostFqcn = "io.legado.app.core.host.wmarkfade.WmarkfadeHost",
            statsFqcn = "io.legado.app.core.host.wmarkfade.WmarkfadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wmarkpos",
            domain = "misc",
            displayName = "Wmarkpos",
            modelFqcn = "io.legado.app.core.host.wmarkpos.PosSpec",
            hostFqcn = "io.legado.app.core.host.wmarkpos.WmarkposHost",
            statsFqcn = "io.legado.app.core.host.wmarkpos.WmarkposStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.wmarktile",
            domain = "misc",
            displayName = "Wmarktile",
            modelFqcn = "io.legado.app.core.host.wmarktile.TileSpec",
            hostFqcn = "io.legado.app.core.host.wmarktile.WmarktileHost",
            statsFqcn = "io.legado.app.core.host.wmarktile.WmarktileStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodblank",
            domain = "blank",
            displayName = "Woodblank",
            modelFqcn = "io.legado.app.core.host.woodblank.WoodblankMark",
            hostFqcn = "io.legado.app.core.host.woodblank.WoodblankHost",
            statsFqcn = "io.legado.app.core.host.woodblank.WoodblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodblockform",
            domain = "form",
            displayName = "Woodblock Form",
            modelFqcn = "io.legado.app.core.host.woodblockform.WoodblockFormCode",
            hostFqcn = "io.legado.app.core.host.woodblockform.WoodblockFormHost",
            statsFqcn = "io.legado.app.core.host.woodblockform.WoodblockFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodfishform",
            domain = "form",
            displayName = "Woodfish Form",
            modelFqcn = "io.legado.app.core.host.woodfishform.WoodfishFormModel",
            hostFqcn = "io.legado.app.core.host.woodfishform.WoodfishFormHost",
            statsFqcn = "io.legado.app.core.host.woodfishform.WoodfishFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodgrain",
            domain = "grain",
            displayName = "Woodgrain",
            modelFqcn = "io.legado.app.core.host.woodgrain.WoodgrainMark",
            hostFqcn = "io.legado.app.core.host.woodgrain.WoodgrainHost",
            statsFqcn = "io.legado.app.core.host.woodgrain.WoodgrainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodhang",
            domain = "misc",
            displayName = "Woodhang",
            modelFqcn = "io.legado.app.core.host.woodhang.WoodhangMark",
            hostFqcn = "io.legado.app.core.host.woodhang.WoodhangHost",
            statsFqcn = "io.legado.app.core.host.woodhang.WoodhangStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.woodtag",
            domain = "tag",
            displayName = "Woodtag",
            modelFqcn = "io.legado.app.core.host.woodtag.WoodtagMark",
            hostFqcn = "io.legado.app.core.host.woodtag.WoodtagHost",
            statsFqcn = "io.legado.app.core.host.woodtag.WoodtagStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.xiaoblank",
            domain = "blank",
            displayName = "Xiao Blank",
            modelFqcn = "io.legado.app.core.host.xiaoblank.BlankSample",
            hostFqcn = "io.legado.app.core.host.xiaoblank.XiaoBlankHost",
            statsFqcn = "io.legado.app.core.host.xiaoblank.XiaoBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.xuanblank",
            domain = "blank",
            displayName = "xuanblank",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.xuanform",
            domain = "form",
            displayName = "Xuanform",
            modelFqcn = "io.legado.app.core.host.xuanform.FormReason",
            hostFqcn = "io.legado.app.core.host.xuanform.XuanformHost",
            statsFqcn = "io.legado.app.core.host.xuanform.XuanformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.xuanstep",
            domain = "step",
            displayName = "xuanstep",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.xuanweight",
            domain = "weight",
            displayName = "xuanweight",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.yanform",
            domain = "form",
            displayName = "Sample Ring",
            modelFqcn = "io.legado.app.core.host.yanform.RingErrorCode",
            hostFqcn = "io.legado.app.core.host.yanform.SampleRingHost",
            statsFqcn = "io.legado.app.core.host.yanform.SampleRingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.yarrowstalkform",
            domain = "form",
            displayName = "Yarrowstalk Form",
            modelFqcn = "io.legado.app.core.host.yarrowstalkform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.yarrowstalkform.YarrowstalkFormHost",
            statsFqcn = "io.legado.app.core.host.yarrowstalkform.YarrowstalkFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.yieldspringweight",
            domain = "weight",
            displayName = "Yield Spring",
            modelFqcn = "io.legado.app.core.host.yieldspringweight.YieldSpringWeightItem",
            hostFqcn = "io.legado.app.core.host.yieldspringweight.YieldSpringHost",
            statsFqcn = "io.legado.app.core.host.yieldspringweight.YieldSpringStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.yokeweight",
            domain = "weight",
            displayName = "Yoke Weight",
            modelFqcn = "io.legado.app.core.host.yokeweight.YokeWeightEntry",
            hostFqcn = "io.legado.app.core.host.yokeweight.YokeWeightHost",
            statsFqcn = "io.legado.app.core.host.yokeweight.YokeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.zhushablank",
            domain = "blank",
            displayName = "Blank Sample",
            modelFqcn = "io.legado.app.core.host.zhushablank.BlankKind",
            hostFqcn = "io.legado.app.core.host.zhushablank.BlankSampleHost",
            statsFqcn = "io.legado.app.core.host.zhushablank.BlankSampleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.zhushaform",
            domain = "form",
            displayName = "Zhushaform",
            modelFqcn = "io.legado.app.core.host.zhushaform.InkRingSample",
            hostFqcn = "io.legado.app.core.host.zhushaform.ZhushaformHost",
            statsFqcn = "io.legado.app.core.host.zhushaform.FormStats",
            dependsOnAndroid = false
        )
    )
}
