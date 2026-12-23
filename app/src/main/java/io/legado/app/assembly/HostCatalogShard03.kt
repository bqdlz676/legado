// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard03 {
    val entries: List<HostEntry> = listOf(
        HostEntry(
            pkg = "io.legado.app.core.host.mandashblank",
            domain = "blank",
            displayName = "Dashblank",
            modelFqcn = "io.legado.app.core.host.mandashblank.DashblankReason",
            hostFqcn = "io.legado.app.core.host.mandashblank.DashblankHost",
            statsFqcn = "io.legado.app.core.host.mandashblank.DashblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mandashgap",
            domain = "misc",
            displayName = "Dashgap",
            modelFqcn = "io.legado.app.core.host.mandashgap.DashgapInput",
            hostFqcn = "io.legado.app.core.host.mandashgap.DashgapHost",
            statsFqcn = "io.legado.app.core.host.mandashgap.DashgapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mandashlift",
            domain = "misc",
            displayName = "Dashlift",
            modelFqcn = "io.legado.app.core.host.mandashlift.DashliftInput",
            hostFqcn = "io.legado.app.core.host.mandashlift.DashliftHost",
            statsFqcn = "io.legado.app.core.host.mandashlift.DashliftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mandashline",
            domain = "misc",
            displayName = "Dashline",
            modelFqcn = "io.legado.app.core.host.mandashline.DashlineInput",
            hostFqcn = "io.legado.app.core.host.mandashline.DashlineHost",
            statsFqcn = "io.legado.app.core.host.mandashline.DashlineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mapbanner",
            domain = "misc",
            displayName = "Map Banner",
            modelFqcn = "io.legado.app.core.host.mapbanner.Banner",
            hostFqcn = "io.legado.app.core.host.mapbanner.MapBannerHost",
            statsFqcn = "io.legado.app.core.host.mapbanner.MapBannerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mapparchment",
            domain = "misc",
            displayName = "Map Parchment",
            modelFqcn = "io.legado.app.core.host.mapparchment.InkAge",
            hostFqcn = "io.legado.app.core.host.mapparchment.MapParchmentHost",
            statsFqcn = "io.legado.app.core.host.mapparchment.MapParchmentStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.maproute",
            domain = "misc",
            displayName = "Map Route",
            modelFqcn = "io.legado.app.core.host.maproute.Waypoint",
            hostFqcn = "io.legado.app.core.host.maproute.MapRouteHost",
            statsFqcn = "io.legado.app.core.host.maproute.MapRouteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mapzoom",
            domain = "misc",
            displayName = "Map Zoom",
            modelFqcn = "io.legado.app.core.host.mapzoom.ZoomState",
            hostFqcn = "io.legado.app.core.host.mapzoom.MapZoomHost",
            statsFqcn = "io.legado.app.core.host.mapzoom.MapZoomStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.marginblank",
            domain = "blank",
            displayName = "Marginblank",
            modelFqcn = "io.legado.app.core.host.marginblank.MarginblankInput",
            hostFqcn = "io.legado.app.core.host.marginblank.MarginblankHost",
            statsFqcn = "io.legado.app.core.host.marginblank.MarginblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.marginclash",
            domain = "misc",
            displayName = "Marginclash",
            modelFqcn = "io.legado.app.core.host.marginclash.MarginclashNote",
            hostFqcn = "io.legado.app.core.host.marginclash.MarginclashHost",
            statsFqcn = "io.legado.app.core.host.marginclash.MarginclashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.marginlink",
            domain = "ink",
            displayName = "Marginlink",
            modelFqcn = "io.legado.app.core.host.marginlink.MarginlinkInput",
            hostFqcn = "io.legado.app.core.host.marginlink.MarginlinkHost",
            statsFqcn = "io.legado.app.core.host.marginlink.MarginlinkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.marginnote",
            domain = "note",
            displayName = "Marginnote",
            modelFqcn = "io.legado.app.core.host.marginnote.MarginnoteInput",
            hostFqcn = "io.legado.app.core.host.marginnote.MarginnoteHost",
            statsFqcn = "io.legado.app.core.host.marginnote.MarginnoteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.markbatch",
            domain = "misc",
            displayName = "Mark Batch",
            modelFqcn = "io.legado.app.core.host.markbatch.BatchItem",
            hostFqcn = "io.legado.app.core.host.markbatch.MarkBatchHost",
            statsFqcn = "io.legado.app.core.host.markbatch.MarkBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.marketstallform",
            domain = "form",
            displayName = "Marketstallform",
            modelFqcn = "io.legado.app.core.host.marketstallform.FormInput",
            hostFqcn = "io.legado.app.core.host.marketstallform.MarketstallformHost",
            statsFqcn = "io.legado.app.core.host.marketstallform.MarketstallformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.markweight",
            domain = "weight",
            displayName = "Mark Weight",
            modelFqcn = "io.legado.app.core.host.markweight.MarkWeightModel",
            hostFqcn = "io.legado.app.core.host.markweight.MarkWeightHost",
            statsFqcn = "io.legado.app.core.host.markweight.MarkWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.maskfaceform",
            domain = "form",
            displayName = "Maskface Form",
            modelFqcn = "io.legado.app.core.host.maskfaceform.MaskfaceFormCode",
            hostFqcn = "io.legado.app.core.host.maskfaceform.MaskfaceFormHost",
            statsFqcn = "io.legado.app.core.host.maskfaceform.MaskfaceFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mastpoleform",
            domain = "form",
            displayName = "Mastpole Form",
            modelFqcn = "io.legado.app.core.host.mastpoleform.MastpoleFormModel",
            hostFqcn = "io.legado.app.core.host.mastpoleform.MastpoleFormHost",
            statsFqcn = "io.legado.app.core.host.mastpoleform.MastpoleFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meanderblank",
            domain = "blank",
            displayName = "Meander Blank",
            modelFqcn = "io.legado.app.core.host.meanderblank.MeanderBlankModel",
            hostFqcn = "io.legado.app.core.host.meanderblank.MeanderBlankHost",
            statsFqcn = "io.legado.app.core.host.meanderblank.MeanderBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meandergap",
            domain = "misc",
            displayName = "Meander Gap",
            modelFqcn = "io.legado.app.core.host.meandergap.MeanderGapModel",
            hostFqcn = "io.legado.app.core.host.meandergap.MeanderGapHost",
            statsFqcn = "io.legado.app.core.host.meandergap.MeanderGapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meanderjoin",
            domain = "misc",
            displayName = "Meander Join",
            modelFqcn = "io.legado.app.core.host.meanderjoin.MeanderJoinModel",
            hostFqcn = "io.legado.app.core.host.meanderjoin.MeanderJoinHost",
            statsFqcn = "io.legado.app.core.host.meanderjoin.MeanderJoinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meanderline",
            domain = "misc",
            displayName = "Meander Line",
            modelFqcn = "io.legado.app.core.host.meanderline.MeanderLineModel",
            hostFqcn = "io.legado.app.core.host.meanderline.MeanderLineHost",
            statsFqcn = "io.legado.app.core.host.meanderline.MeanderLineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.medgeblank",
            domain = "blank",
            displayName = "Medgeblank",
            modelFqcn = "io.legado.app.core.host.medgeblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.medgeblank.MedgeblankHost",
            statsFqcn = "io.legado.app.core.host.medgeblank.MedgeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.medgecut",
            domain = "misc",
            displayName = "Medgecut",
            modelFqcn = "io.legado.app.core.host.medgecut.CutStyle",
            hostFqcn = "io.legado.app.core.host.medgecut.MedgecutHost",
            statsFqcn = "io.legado.app.core.host.medgecut.MedgecutStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.medgepierce",
            domain = "misc",
            displayName = "Medgepierce",
            modelFqcn = "io.legado.app.core.host.medgepierce.MedgepierceOut",
            hostFqcn = "io.legado.app.core.host.medgepierce.MedgepierceHost",
            statsFqcn = "io.legado.app.core.host.medgepierce.MedgepierceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.medgeseal",
            domain = "seal",
            displayName = "Medgeseal",
            modelFqcn = "io.legado.app.core.host.medgeseal.MedgesealOut",
            hostFqcn = "io.legado.app.core.host.medgeseal.MedgesealHost",
            statsFqcn = "io.legado.app.core.host.medgeseal.MedgesealStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.memorialarchform",
            domain = "form",
            displayName = "Arch Form",
            modelFqcn = "io.legado.app.core.host.memorialarchform.ArchFormModel",
            hostFqcn = "io.legado.app.core.host.memorialarchform.ArchFormHost",
            statsFqcn = "io.legado.app.core.host.memorialarchform.ArchFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.menublank",
            domain = "blank",
            displayName = "Menublank",
            modelFqcn = "io.legado.app.core.host.menublank.BlankKind",
            hostFqcn = "io.legado.app.core.host.menublank.MenublankHost",
            statsFqcn = "io.legado.app.core.host.menublank.MenublankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.menugroup",
            domain = "misc",
            displayName = "Menugroup",
            modelFqcn = "io.legado.app.core.host.menugroup.GroupDomain",
            hostFqcn = "io.legado.app.core.host.menugroup.MenugroupHost",
            statsFqcn = "io.legado.app.core.host.menugroup.MenugroupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.menupick",
            domain = "misc",
            displayName = "Menupick",
            modelFqcn = "io.legado.app.core.host.menupick.PickItem",
            hostFqcn = "io.legado.app.core.host.menupick.MenupickHost",
            statsFqcn = "io.legado.app.core.host.menupick.MenupickStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.menuplace",
            domain = "misc",
            displayName = "Menuplace",
            modelFqcn = "io.legado.app.core.host.menuplace.PlaceRect",
            hostFqcn = "io.legado.app.core.host.menuplace.MenuplaceHost",
            statsFqcn = "io.legado.app.core.host.menuplace.MenuplaceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mercblank",
            domain = "blank",
            displayName = "Mercblank",
            modelFqcn = "io.legado.app.core.host.mercblank.MercblankInput",
            hostFqcn = "io.legado.app.core.host.mercblank.MercblankHost",
            statsFqcn = "io.legado.app.core.host.mercblank.MercblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mercproj",
            domain = "misc",
            displayName = "Mercproj",
            modelFqcn = "io.legado.app.core.host.mercproj.MercprojFwdInput",
            hostFqcn = "io.legado.app.core.host.mercproj.MercprojHost",
            statsFqcn = "io.legado.app.core.host.mercproj.MercprojStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mercscale",
            domain = "misc",
            displayName = "Mercscale",
            modelFqcn = "io.legado.app.core.host.mercscale.MercscaleInput",
            hostFqcn = "io.legado.app.core.host.mercscale.MercscaleHost",
            statsFqcn = "io.legado.app.core.host.mercscale.MercscaleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.merctile",
            domain = "misc",
            displayName = "Merctile",
            modelFqcn = "io.legado.app.core.host.merctile.MerctileInput",
            hostFqcn = "io.legado.app.core.host.merctile.MerctileHost",
            statsFqcn = "io.legado.app.core.host.merctile.MerctileStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meshholeblank",
            domain = "blank",
            displayName = "Mesh Hole",
            modelFqcn = "io.legado.app.core.host.meshholeblank.MeshHoleInput",
            hostFqcn = "io.legado.app.core.host.meshholeblank.MeshHoleHost",
            statsFqcn = "io.legado.app.core.host.meshholeblank.MeshHoleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meshweavestep",
            domain = "step",
            displayName = "Mesh Weave",
            modelFqcn = "io.legado.app.core.host.meshweavestep.MeshWeaveInput",
            hostFqcn = "io.legado.app.core.host.meshweavestep.MeshWeaveHost",
            statsFqcn = "io.legado.app.core.host.meshweavestep.MeshWeaveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.meteorstep",
            domain = "step",
            displayName = "Meteor Step",
            modelFqcn = "io.legado.app.core.host.meteorstep.MeteorStepLevel",
            hostFqcn = "io.legado.app.core.host.meteorstep.MeteorStepHost",
            statsFqcn = "io.legado.app.core.host.meteorstep.MeteorStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.michelblank",
            domain = "blank",
            displayName = "Michelblank",
            modelFqcn = "io.legado.app.core.host.michelblank.MichelblankModel",
            hostFqcn = "io.legado.app.core.host.michelblank.MichelblankHost",
            statsFqcn = "io.legado.app.core.host.michelblank.MichelblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.michelform",
            domain = "form",
            displayName = "Michelform",
            modelFqcn = "io.legado.app.core.host.michelform.MichelformModel",
            hostFqcn = "io.legado.app.core.host.michelform.MichelformHost",
            statsFqcn = "io.legado.app.core.host.michelform.MichelformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.michelstep",
            domain = "step",
            displayName = "Michelstep",
            modelFqcn = "io.legado.app.core.host.michelstep.MichelstepModel",
            hostFqcn = "io.legado.app.core.host.michelstep.MichelstepHost",
            statsFqcn = "io.legado.app.core.host.michelstep.MichelstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.michelweight",
            domain = "weight",
            displayName = "Michelweight",
            modelFqcn = "io.legado.app.core.host.michelweight.MichelweightModel",
            hostFqcn = "io.legado.app.core.host.michelweight.MichelweightHost",
            statsFqcn = "io.legado.app.core.host.michelweight.MichelweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.midnightblank",
            domain = "blank",
            displayName = "Midnightblank",
            modelFqcn = "io.legado.app.core.host.midnightblank.BlankSample",
            hostFqcn = "io.legado.app.core.host.midnightblank.MidnightblankHost",
            statsFqcn = "io.legado.app.core.host.midnightblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.midnightweight",
            domain = "weight",
            displayName = "Solar Weight",
            modelFqcn = "io.legado.app.core.host.midnightweight.WeightSegment",
            hostFqcn = "io.legado.app.core.host.midnightweight.SolarWeightHost",
            statsFqcn = "io.legado.app.core.host.midnightweight.SolarWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.milestonestep",
            domain = "step",
            displayName = "Milestone Step",
            modelFqcn = "io.legado.app.core.host.milestonestep.MilestoneStepModel",
            hostFqcn = "io.legado.app.core.host.milestonestep.MilestoneStepHost",
            statsFqcn = "io.legado.app.core.host.milestonestep.MilestoneStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.millroundstep",
            domain = "step",
            displayName = "Mill Round Step",
            modelFqcn = "io.legado.app.core.host.millroundstep.StepError",
            hostFqcn = "io.legado.app.core.host.millroundstep.MillRoundStepHost",
            statsFqcn = "io.legado.app.core.host.millroundstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.millstoneform",
            domain = "form",
            displayName = "Millstone Form",
            modelFqcn = "io.legado.app.core.host.millstoneform.FormError",
            hostFqcn = "io.legado.app.core.host.millstoneform.MillstoneFormHost",
            statsFqcn = "io.legado.app.core.host.millstoneform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.millstonepairblank",
            domain = "blank",
            displayName = "Millstonepairblank",
            modelFqcn = "io.legado.app.core.host.millstonepairblank.BlankBound",
            hostFqcn = "io.legado.app.core.host.millstonepairblank.MillstonepairblankHost",
            statsFqcn = "io.legado.app.core.host.millstonepairblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.millweight",
            domain = "weight",
            displayName = "Mill Weight",
            modelFqcn = "io.legado.app.core.host.millweight.MillWeightError",
            hostFqcn = "io.legado.app.core.host.millweight.MillWeightHost",
            statsFqcn = "io.legado.app.core.host.millweight.MillWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mineshaftform",
            domain = "form",
            displayName = "Mineshaftform",
            modelFqcn = "io.legado.app.core.host.mineshaftform.FormIssues",
            hostFqcn = "io.legado.app.core.host.mineshaftform.MineshaftformHost",
            statsFqcn = "io.legado.app.core.host.mineshaftform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mintstep",
            domain = "step",
            displayName = "Mint Step",
            modelFqcn = "io.legado.app.core.host.mintstep.MintStepGrade",
            hostFqcn = "io.legado.app.core.host.mintstep.MintStepHost",
            statsFqcn = "io.legado.app.core.host.mintstep.MintStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mirrorboxstep",
            domain = "step",
            displayName = "Mirrorboxstep",
            modelFqcn = "io.legado.app.core.host.mirrorboxstep.MirrorboxstepModel",
            hostFqcn = "io.legado.app.core.host.mirrorboxstep.MirrorboxstepHost",
            statsFqcn = "io.legado.app.core.host.mirrorboxstep.MirrorboxstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.moatstep",
            domain = "step",
            displayName = "Moat Step",
            modelFqcn = "io.legado.app.core.host.moatstep.DefenseStage",
            hostFqcn = "io.legado.app.core.host.moatstep.MoatStepHost",
            statsFqcn = "io.legado.app.core.host.moatstep.MoatStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.molasscaskblank",
            domain = "blank",
            displayName = "Molasscask Blank",
            modelFqcn = "io.legado.app.core.host.molasscaskblank.MolasscaskBlankModel",
            hostFqcn = "io.legado.app.core.host.molasscaskblank.MolasscaskBlankHost",
            statsFqcn = "io.legado.app.core.host.molasscaskblank.MolasscaskBlankBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.moldbreakblank",
            domain = "blank",
            displayName = "Mold Break Blank",
            modelFqcn = "io.legado.app.core.host.moldbreakblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.moldbreakblank.MoldBreakBlankHost",
            statsFqcn = "io.legado.app.core.host.moldbreakblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.moldcrackblank",
            domain = "blank",
            displayName = "Mold Crack Blank",
            modelFqcn = "io.legado.app.core.host.moldcrackblank.BlankStickInput",
            hostFqcn = "io.legado.app.core.host.moldcrackblank.MoldCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.moldcrackblank.MoldCrackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.moldpress",
            domain = "misc",
            displayName = "Moldpress",
            modelFqcn = "io.legado.app.core.host.moldpress.MoldpressModel",
            hostFqcn = "io.legado.app.core.host.moldpress.MoldpressHost",
            statsFqcn = "io.legado.app.core.host.moldpress.MoldpressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.moonphase",
            domain = "misc",
            displayName = "Moonphase",
            modelFqcn = "io.legado.app.core.host.moonphase.MoonSpec",
            hostFqcn = "io.legado.app.core.host.moonphase.MoonphaseHost",
            statsFqcn = "io.legado.app.core.host.moonphase.MoonphaseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mortarjointstep",
            domain = "step",
            displayName = "Mortarjoint Step",
            modelFqcn = "io.legado.app.core.host.mortarjointstep.MortarjointStepStage",
            hostFqcn = "io.legado.app.core.host.mortarjointstep.MortarjointStepHost",
            statsFqcn = "io.legado.app.core.host.mortarjointstep.MortarjointStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mortarstonestep",
            domain = "step",
            displayName = "Mortarstonestep",
            modelFqcn = "io.legado.app.core.host.mortarstonestep.PressStage",
            hostFqcn = "io.legado.app.core.host.mortarstonestep.MortarstonestepHost",
            statsFqcn = "io.legado.app.core.host.mortarstonestep.MortarstonestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mortarwearblank",
            domain = "blank",
            displayName = "Mortar Wear Blank",
            modelFqcn = "io.legado.app.core.host.mortarwearblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.mortarwearblank.MortarWearBlankHost",
            statsFqcn = "io.legado.app.core.host.mortarwearblank.MortarWearBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.mumeblank",
            domain = "blank",
            displayName = "Mumeblank",
            modelFqcn = "io.legado.app.core.host.mumeblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.mumeblank.MumeblankHost",
            statsFqcn = "io.legado.app.core.host.mumeblank.MumeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.narcissusblank",
            domain = "blank",
            displayName = "Narcissusblank",
            modelFqcn = "io.legado.app.core.host.narcissusblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.narcissusblank.NarcissusblankHost",
            statsFqcn = "io.legado.app.core.host.narcissusblank.NarcissusblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.narcissusform",
            domain = "form",
            displayName = "Narcissusform",
            modelFqcn = "io.legado.app.core.host.narcissusform.FormReason",
            hostFqcn = "io.legado.app.core.host.narcissusform.NarcissusformHost",
            statsFqcn = "io.legado.app.core.host.narcissusform.NarcissusformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.narcissusstep",
            domain = "step",
            displayName = "Narcissusstep",
            modelFqcn = "io.legado.app.core.host.narcissusstep.StepReason",
            hostFqcn = "io.legado.app.core.host.narcissusstep.NarcissusstepHost",
            statsFqcn = "io.legado.app.core.host.narcissusstep.NarcissusstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.narcissusweight",
            domain = "weight",
            displayName = "Narcissusweight",
            modelFqcn = "io.legado.app.core.host.narcissusweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.narcissusweight.NarcissusweightHost",
            statsFqcn = "io.legado.app.core.host.narcissusweight.NarcissusweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.nebulaweight",
            domain = "weight",
            displayName = "Nebula Weight",
            modelFqcn = "io.legado.app.core.host.nebulaweight.NebulaEventRaw",
            hostFqcn = "io.legado.app.core.host.nebulaweight.NebulaWeightHost",
            statsFqcn = "io.legado.app.core.host.nebulaweight.NebulaWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.needlemagnetstep",
            domain = "step",
            displayName = "Needle Magnet Step",
            modelFqcn = "io.legado.app.core.host.needlemagnetstep.NeedleMagnetStepStage",
            hostFqcn = "io.legado.app.core.host.needlemagnetstep.NeedleMagnetStepHost",
            statsFqcn = "io.legado.app.core.host.needlemagnetstep.NeedleMagnetStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.needlestitchstep",
            domain = "step",
            displayName = "Needlestitchstep",
            modelFqcn = "io.legado.app.core.host.needlestitchstep.StepReason",
            hostFqcn = "io.legado.app.core.host.needlestitchstep.NeedlestitchstepHost",
            statsFqcn = "io.legado.app.core.host.needlestitchstep.NeedlestitchstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.netmeshstep",
            domain = "step",
            displayName = "Netmesh Step",
            modelFqcn = "io.legado.app.core.host.netmeshstep.StepSpec",
            hostFqcn = "io.legado.app.core.host.netmeshstep.NetmeshStepHost",
            statsFqcn = "io.legado.app.core.host.netmeshstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.nibblank",
            domain = "blank",
            displayName = "Nibblank",
            modelFqcn = "io.legado.app.core.host.nibblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.nibblank.NibblankHost",
            statsFqcn = "io.legado.app.core.host.nibblank.NibblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.nodejointblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.nodejointblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.nodejointblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.nodejointblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.noonstep",
            domain = "step",
            displayName = "Solar Step",
            modelFqcn = "io.legado.app.core.host.noonstep.SolarSegment",
            hostFqcn = "io.legado.app.core.host.noonstep.SolarStepHost",
            statsFqcn = "io.legado.app.core.host.noonstep.SolarStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.noonweight",
            domain = "weight",
            displayName = "Noonweight",
            modelFqcn = "io.legado.app.core.host.noonweight.WeightEntry",
            hostFqcn = "io.legado.app.core.host.noonweight.NoonweightHost",
            statsFqcn = "io.legado.app.core.host.noonweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notchrestblank",
            domain = "blank",
            displayName = "Notchrestblank",
            modelFqcn = "io.legado.app.core.host.notchrestblank.NotchrestblankCode",
            hostFqcn = "io.legado.app.core.host.notchrestblank.NotchrestblankHost",
            statsFqcn = "io.legado.app.core.host.notchrestblank.NotchrestblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.noteanchor2",
            domain = "misc",
            displayName = "Note Anchor2",
            modelFqcn = "io.legado.app.core.host.noteanchor2.Anchor2Span",
            hostFqcn = "io.legado.app.core.host.noteanchor2.NoteAnchor2Host",
            statsFqcn = "io.legado.app.core.host.noteanchor2.NoteAnchor2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.noteblank",
            domain = "blank",
            displayName = "Note Blank",
            modelFqcn = "io.legado.app.core.host.noteblank.BlankCause",
            hostFqcn = "io.legado.app.core.host.noteblank.NoteBlankHost",
            statsFqcn = "io.legado.app.core.host.noteblank.NoteBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notecommonplace",
            domain = "misc",
            displayName = "Notecommonplace",
            modelFqcn = "io.legado.app.core.host.notecommonplace.CommonplaceEntry",
            hostFqcn = "io.legado.app.core.host.notecommonplace.NotecommonplaceHost",
            statsFqcn = "io.legado.app.core.host.notecommonplace.NotecommonplaceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notefilter",
            domain = "misc",
            displayName = "Note Filter",
            modelFqcn = "io.legado.app.core.host.notefilter.NoteFilterKind",
            hostFqcn = "io.legado.app.core.host.notefilter.NoteFilterHost",
            statsFqcn = "io.legado.app.core.host.notefilter.NoteFilterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.noteflorilegium",
            domain = "misc",
            displayName = "Noteflorilegium",
            modelFqcn = "io.legado.app.core.host.noteflorilegium.FlorilegiumEntry",
            hostFqcn = "io.legado.app.core.host.noteflorilegium.NoteflorilegiumHost",
            statsFqcn = "io.legado.app.core.host.noteflorilegium.NoteflorilegiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notepanel",
            domain = "misc",
            displayName = "Note Panel",
            modelFqcn = "io.legado.app.core.host.notepanel.NoteEntry",
            hostFqcn = "io.legado.app.core.host.notepanel.NotePanelHost",
            statsFqcn = "io.legado.app.core.host.notepanel.NotePanelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notepanel2",
            domain = "misc",
            displayName = "Note Panel2",
            modelFqcn = "io.legado.app.core.host.notepanel2.Panel2Entry",
            hostFqcn = "io.legado.app.core.host.notepanel2.NotePanel2Host",
            statsFqcn = "io.legado.app.core.host.notepanel2.NotePanel2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notezibaldone",
            domain = "misc",
            displayName = "Notezibaldone",
            modelFqcn = "io.legado.app.core.host.notezibaldone.PileSpec",
            hostFqcn = "io.legado.app.core.host.notezibaldone.NotezibaldoneHost",
            statsFqcn = "io.legado.app.core.host.notezibaldone.NotezibaldoneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.notifybadge",
            domain = "misc",
            displayName = "Notify Badge",
            modelFqcn = "io.legado.app.core.host.notifybadge.BadgeKind",
            hostFqcn = "io.legado.app.core.host.notifybadge.NotifyBadgeHost",
            statsFqcn = "io.legado.app.core.host.notifybadge.NotifyBadgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.numbatch",
            domain = "misc",
            displayName = "Numbatch",
            modelFqcn = "io.legado.app.core.host.numbatch.BatchState",
            hostFqcn = "io.legado.app.core.host.numbatch.NumbatchHost",
            statsFqcn = "io.legado.app.core.host.numbatch.NumbatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.numblank",
            domain = "blank",
            displayName = "Numblank",
            modelFqcn = "io.legado.app.core.host.numblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.numblank.NumblankHost",
            statsFqcn = "io.legado.app.core.host.numblank.NumblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.numborder",
            domain = "misc",
            displayName = "Numborder",
            modelFqcn = "io.legado.app.core.host.numborder.BorderEntry",
            hostFqcn = "io.legado.app.core.host.numborder.NumborderHost",
            statsFqcn = "io.legado.app.core.host.numborder.NumborderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.numbrand",
            domain = "misc",
            displayName = "Numbrand",
            modelFqcn = "io.legado.app.core.host.numbrand.BrandState",
            hostFqcn = "io.legado.app.core.host.numbrand.NumbrandHost",
            statsFqcn = "io.legado.app.core.host.numbrand.NumbrandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.oasisstep",
            domain = "step",
            displayName = "Oasis Step",
            modelFqcn = "io.legado.app.core.host.oasisstep.OasisStepLevel",
            hostFqcn = "io.legado.app.core.host.oasisstep.OasisStepHost",
            statsFqcn = "io.legado.app.core.host.oasisstep.OasisStepStatsHost",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ocarinaform",
            domain = "form",
            displayName = "Ocarina Form",
            modelFqcn = "io.legado.app.core.host.ocarinaform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.ocarinaform.OcarinaFormHost",
            statsFqcn = "io.legado.app.core.host.ocarinaform.OcarinaFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.offeringweight",
            domain = "weight",
            displayName = "Offeringweight",
            modelFqcn = "io.legado.app.core.host.offeringweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.offeringweight.OfferingweightHost",
            statsFqcn = "io.legado.app.core.host.offeringweight.OfferingweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.oiljarblank",
            domain = "blank",
            displayName = "Oiljarblank",
            modelFqcn = "io.legado.app.core.host.oiljarblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.oiljarblank.OiljarblankHost",
            statsFqcn = "io.legado.app.core.host.oiljarblank.OiljarblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.oilpaperumbrellaform",
            domain = "form",
            displayName = "Oilpaperumbrellaform",
            modelFqcn = "io.legado.app.core.host.oilpaperumbrellaform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.oilpaperumbrellaform.OilpaperumbrellaformHost",
            statsFqcn = "io.legado.app.core.host.oilpaperumbrellaform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.oilpressform",
            domain = "form",
            displayName = "Oilpressform",
            modelFqcn = "io.legado.app.core.host.oilpressform.FormSpec",
            hostFqcn = "io.legado.app.core.host.oilpressform.OilpressformHost",
            statsFqcn = "io.legado.app.core.host.oilpressform.OilpressformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.omenchain",
            domain = "misc",
            displayName = "Omenchain",
            modelFqcn = "io.legado.app.core.host.omenchain.ChainSegment",
            hostFqcn = "io.legado.app.core.host.omenchain.OmenchainHost",
            statsFqcn = "io.legado.app.core.host.omenchain.OmenchainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.omenmark",
            domain = "misc",
            displayName = "Omenmark",
            modelFqcn = "io.legado.app.core.host.omenmark.SkyMark",
            hostFqcn = "io.legado.app.core.host.omenmark.OmenmarkHost",
            statsFqcn = "io.legado.app.core.host.omenmark.OmenmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.omennote",
            domain = "note",
            displayName = "Omennote",
            modelFqcn = "io.legado.app.core.host.omennote.NoteItem",
            hostFqcn = "io.legado.app.core.host.omennote.OmennoteHost",
            statsFqcn = "io.legado.app.core.host.omennote.OmennoteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.omenread",
            domain = "misc",
            displayName = "Omenread",
            modelFqcn = "io.legado.app.core.host.omenread.OmenWord",
            hostFqcn = "io.legado.app.core.host.omenread.OmenreadHost",
            statsFqcn = "io.legado.app.core.host.omenread.OmenreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.oracleboneweight",
            domain = "weight",
            displayName = "Oraclebone Weight",
            modelFqcn = "io.legado.app.core.host.oracleboneweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.oracleboneweight.OracleboneWeightHost",
            statsFqcn = "io.legado.app.core.host.oracleboneweight.OracleboneWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchidblank",
            domain = "blank",
            displayName = "Orchid Blank",
            modelFqcn = "io.legado.app.core.host.orchidblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.orchidblank.OrchidBlankHost",
            statsFqcn = "io.legado.app.core.host.orchidblank.OrchidBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchidleaf",
            domain = "misc",
            displayName = "Orchid Leaf",
            modelFqcn = "io.legado.app.core.host.orchidleaf.LeafResult",
            hostFqcn = "io.legado.app.core.host.orchidleaf.OrchidLeafHost",
            statsFqcn = "io.legado.app.core.host.orchidleaf.OrchidLeafStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchidstep",
            domain = "step",
            displayName = "Orchid Step",
            modelFqcn = "io.legado.app.core.host.orchidstep.StepResult",
            hostFqcn = "io.legado.app.core.host.orchidstep.OrchidStepHost",
            statsFqcn = "io.legado.app.core.host.orchidstep.OrchidStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchidweight",
            domain = "weight",
            displayName = "Orchid Weight",
            modelFqcn = "io.legado.app.core.host.orchidweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.orchidweight.OrchidWeightHost",
            statsFqcn = "io.legado.app.core.host.orchidweight.OrchidWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchisblank",
            domain = "blank",
            displayName = "Orchis Blank",
            modelFqcn = "io.legado.app.core.host.orchisblank.BlankModel",
            hostFqcn = "io.legado.app.core.host.orchisblank.OrchisBlankHost",
            statsFqcn = "io.legado.app.core.host.orchisblank.OrchisBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchisform",
            domain = "form",
            displayName = "Orchis Form",
            modelFqcn = "io.legado.app.core.host.orchisform.FormModel",
            hostFqcn = "io.legado.app.core.host.orchisform.OrchisFormHost",
            statsFqcn = "io.legado.app.core.host.orchisform.OrchisFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchisstep",
            domain = "step",
            displayName = "Orchis Step",
            modelFqcn = "io.legado.app.core.host.orchisstep.StepModel",
            hostFqcn = "io.legado.app.core.host.orchisstep.OrchisStepHost",
            statsFqcn = "io.legado.app.core.host.orchisstep.OrchisStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orchisweight",
            domain = "weight",
            displayName = "Orchis Weight",
            modelFqcn = "io.legado.app.core.host.orchisweight.WeightModel",
            hostFqcn = "io.legado.app.core.host.orchisweight.OrchisWeightHost",
            statsFqcn = "io.legado.app.core.host.orchisweight.OrchisWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.orecartweight",
            domain = "weight",
            displayName = "Orecartweight",
            modelFqcn = "io.legado.app.core.host.orecartweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.orecartweight.OrecartweightHost",
            statsFqcn = "io.legado.app.core.host.orecartweight.OrecartweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.osmanthblank",
            domain = "blank",
            displayName = "Osmanthblank",
            modelFqcn = "io.legado.app.core.host.osmanthblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.osmanthblank.OsmanthblankHost",
            statsFqcn = "io.legado.app.core.host.osmanthblank.OsmanthblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.osmanthform",
            domain = "form",
            displayName = "Osmanthform",
            modelFqcn = "io.legado.app.core.host.osmanthform.FormReason",
            hostFqcn = "io.legado.app.core.host.osmanthform.OsmanthformHost",
            statsFqcn = "io.legado.app.core.host.osmanthform.OsmanthformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.osmanthstep",
            domain = "step",
            displayName = "Osmanthstep",
            modelFqcn = "io.legado.app.core.host.osmanthstep.StepReason",
            hostFqcn = "io.legado.app.core.host.osmanthstep.OsmanthstepHost",
            statsFqcn = "io.legado.app.core.host.osmanthstep.OsmanthstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.osmanthweight",
            domain = "weight",
            displayName = "Osmanthweight",
            modelFqcn = "io.legado.app.core.host.osmanthweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.osmanthweight.OsmanthweightHost",
            statsFqcn = "io.legado.app.core.host.osmanthweight.OsmanthweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.overlaystack",
            domain = "stack",
            displayName = "Overlay Stack",
            modelFqcn = "io.legado.app.core.host.overlaystack.OverlayKind",
            hostFqcn = "io.legado.app.core.host.overlaystack.OverlayStackHost",
            statsFqcn = "io.legado.app.core.host.overlaystack.OverlayStackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.padlockform",
            domain = "form",
            displayName = "Padlockform",
            modelFqcn = "io.legado.app.core.host.padlockform.FormReason",
            hostFqcn = "io.legado.app.core.host.padlockform.PadlockformHost",
            statsFqcn = "io.legado.app.core.host.padlockform.PadlockformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageblank2",
            domain = "misc",
            displayName = "Pageblank2",
            modelFqcn = "io.legado.app.core.host.pageblank2.BlankKind",
            hostFqcn = "io.legado.app.core.host.pageblank2.Pageblank2Host",
            statsFqcn = "io.legado.app.core.host.pageblank2.Pageblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageblankx",
            domain = "misc",
            displayName = "Pageblankx",
            modelFqcn = "io.legado.app.core.host.pageblankx.BlankKind",
            hostFqcn = "io.legado.app.core.host.pageblankx.PageblankxHost",
            statsFqcn = "io.legado.app.core.host.pageblankx.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagefold2",
            domain = "misc",
            displayName = "Pagefold2",
            modelFqcn = "io.legado.app.core.host.pagefold2.FoldInput",
            hostFqcn = "io.legado.app.core.host.pagefold2.Pagefold2Host",
            statsFqcn = "io.legado.app.core.host.pagefold2.Pagefold2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagefooter",
            domain = "misc",
            displayName = "Pagefooter",
            modelFqcn = "io.legado.app.core.host.pagefooter.FooterSegment",
            hostFqcn = "io.legado.app.core.host.pagefooter.PagefooterHost",
            statsFqcn = "io.legado.app.core.host.pagefooter.FooterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageheader",
            domain = "misc",
            displayName = "Pageheader",
            modelFqcn = "io.legado.app.core.host.pageheader.HeaderSegment",
            hostFqcn = "io.legado.app.core.host.pageheader.PageheaderHost",
            statsFqcn = "io.legado.app.core.host.pageheader.HeaderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagemini",
            domain = "misc",
            displayName = "Pagemini",
            modelFqcn = "io.legado.app.core.host.pagemini.MiniState",
            hostFqcn = "io.legado.app.core.host.pagemini.PageminiHost",
            statsFqcn = "io.legado.app.core.host.pagemini.MiniStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageruler",
            domain = "misc",
            displayName = "Pageruler",
            modelFqcn = "io.legado.app.core.host.pageruler.RulerSpec",
            hostFqcn = "io.legado.app.core.host.pageruler.PagerulerHost",
            statsFqcn = "io.legado.app.core.host.pageruler.RulerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageshow",
            domain = "misc",
            displayName = "Pageshow",
            modelFqcn = "io.legado.app.core.host.pageshow.ShowMode",
            hostFqcn = "io.legado.app.core.host.pageshow.PageshowHost",
            statsFqcn = "io.legado.app.core.host.pageshow.ShowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageslap",
            domain = "misc",
            displayName = "Pageslap",
            modelFqcn = "io.legado.app.core.host.pageslap.SlapInput",
            hostFqcn = "io.legado.app.core.host.pageslap.PageslapHost",
            statsFqcn = "io.legado.app.core.host.pageslap.PageslapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageslider",
            domain = "misc",
            displayName = "Page Slider",
            modelFqcn = "io.legado.app.core.host.pageslider.SliderState",
            hostFqcn = "io.legado.app.core.host.pageslider.PageSliderHost",
            statsFqcn = "io.legado.app.core.host.pageslider.PageSliderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagesound",
            domain = "misc",
            displayName = "Pagesound",
            modelFqcn = "io.legado.app.core.host.pagesound.SoundInput",
            hostFqcn = "io.legado.app.core.host.pagesound.PagesoundHost",
            statsFqcn = "io.legado.app.core.host.pagesound.PagesoundStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagestack",
            domain = "stack",
            displayName = "Pagestack",
            modelFqcn = "io.legado.app.core.host.pagestack.StackPage",
            hostFqcn = "io.legado.app.core.host.pagestack.PagestackHost",
            statsFqcn = "io.legado.app.core.host.pagestack.PagestackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagetheme",
            domain = "misc",
            displayName = "Pagetheme",
            modelFqcn = "io.legado.app.core.host.pagetheme.ThemeState",
            hostFqcn = "io.legado.app.core.host.pagetheme.PagethemeHost",
            statsFqcn = "io.legado.app.core.host.pagetheme.ThemeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pagethumb",
            domain = "misc",
            displayName = "Pagethumb",
            modelFqcn = "io.legado.app.core.host.pagethumb.ThumbMark",
            hostFqcn = "io.legado.app.core.host.pagethumb.PagethumbHost",
            statsFqcn = "io.legado.app.core.host.pagethumb.PagethumbStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageturn",
            domain = "misc",
            displayName = "Pageturn",
            modelFqcn = "io.legado.app.core.host.pageturn.TurnState",
            hostFqcn = "io.legado.app.core.host.pageturn.PageturnHost",
            statsFqcn = "io.legado.app.core.host.pageturn.TurnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pageturneffect",
            domain = "misc",
            displayName = "Page Turn Effect",
            modelFqcn = "io.legado.app.core.host.pageturneffect.TurnKind",
            hostFqcn = "io.legado.app.core.host.pageturneffect.PageTurnEffectHost",
            statsFqcn = "io.legado.app.core.host.pageturneffect.PageTurnEffectStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.paibanblank",
            domain = "blank",
            displayName = "Paiban Blank",
            modelFqcn = "io.legado.app.core.host.paibanblank.PaibanBlankKind",
            hostFqcn = "io.legado.app.core.host.paibanblank.PaibanBlankHost",
            statsFqcn = "io.legado.app.core.host.paibanblank.PaibanBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.palmfanform",
            domain = "form",
            displayName = "Palmfanform",
            modelFqcn = "io.legado.app.core.host.palmfanform.PalmfanformModel",
            hostFqcn = "io.legado.app.core.host.palmfanform.PalmfanformHost",
            statsFqcn = "io.legado.app.core.host.palmfanform.PalmfanformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.panblank",
            domain = "blank",
            displayName = "Pan Blank",
            modelFqcn = "io.legado.app.core.host.panblank.PanBlankModel",
            hostFqcn = "io.legado.app.core.host.panblank.PanBlankHost",
            statsFqcn = "io.legado.app.core.host.panblank.PanBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.papercutform",
            domain = "form",
            displayName = "Papercut Form",
            modelFqcn = "io.legado.app.core.host.papercutform.FormSpec",
            hostFqcn = "io.legado.app.core.host.papercutform.PapercutFormHost",
            statsFqcn = "io.legado.app.core.host.papercutform.PapercutFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.paperfibreweight",
            domain = "weight",
            displayName = "Paperfibreweight",
            modelFqcn = "io.legado.app.core.host.paperfibreweight.PaperfibreSample",
            hostFqcn = "io.legado.app.core.host.paperfibreweight.PaperfibreweightHost",
            statsFqcn = "io.legado.app.core.host.paperfibreweight.PaperfibreweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.papergrain",
            domain = "grain",
            displayName = "Paper Grain",
            modelFqcn = "io.legado.app.core.host.papergrain.GrainSpec",
            hostFqcn = "io.legado.app.core.host.papergrain.PaperGrainHost",
            statsFqcn = "io.legado.app.core.host.papergrain.PaperGrainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.papermouldform",
            domain = "form",
            displayName = "Papermouldform",
            modelFqcn = "io.legado.app.core.host.papermouldform.FormReason",
            hostFqcn = "io.legado.app.core.host.papermouldform.PapermouldformHost",
            statsFqcn = "io.legado.app.core.host.papermouldform.PapermouldformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.paperpastestep",
            domain = "step",
            displayName = "Paper Paste Step",
            modelFqcn = "io.legado.app.core.host.paperpastestep.PasteStep",
            hostFqcn = "io.legado.app.core.host.paperpastestep.PaperPasteStepHost",
            statsFqcn = "io.legado.app.core.host.paperpastestep.PaperPasteStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.paperweightform",
            domain = "form",
            displayName = "Paperweight Form",
            modelFqcn = "io.legado.app.core.host.paperweightform.PaperweightFormModel",
            hostFqcn = "io.legado.app.core.host.paperweightform.PaperweightFormHost",
            statsFqcn = "io.legado.app.core.host.paperweightform.PaperweightFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.passcheckblank",
            domain = "blank",
            displayName = "Passcheck Blank",
            modelFqcn = "io.legado.app.core.host.passcheckblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.passcheckblank.PasscheckBlankHost",
            statsFqcn = "io.legado.app.core.host.passcheckblank.PasscheckBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.patinawearweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.patinawearweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.patinawearweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.patinawearweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.patinaweight",
            domain = "weight",
            displayName = "Sample Weight",
            modelFqcn = "io.legado.app.core.host.patinaweight.SampleWeightModel",
            hostFqcn = "io.legado.app.core.host.patinaweight.SampleWeightHost",
            statsFqcn = "io.legado.app.core.host.patinaweight.SampleWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.patterncardform",
            domain = "form",
            displayName = "Patterncard Form",
            modelFqcn = "io.legado.app.core.host.patterncardform.PatterncardFormInput",
            hostFqcn = "io.legado.app.core.host.patterncardform.PatterncardFormHost",
            statsFqcn = "io.legado.app.core.host.patterncardform.PatterncardFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.patternrepeatweight",
            domain = "weight",
            displayName = "Pattern Repeat Weight",
            modelFqcn = "io.legado.app.core.host.patternrepeatweight.WeightCode",
            hostFqcn = "io.legado.app.core.host.patternrepeatweight.PatternRepeatWeightHost",
            statsFqcn = "io.legado.app.core.host.patternrepeatweight.RankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pavilionstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.pavilionstep.StepCode",
            hostFqcn = "io.legado.app.core.host.pavilionstep.StepHost",
            statsFqcn = "io.legado.app.core.host.pavilionstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peachblank",
            domain = "blank",
            displayName = "Peachblank",
            modelFqcn = "io.legado.app.core.host.peachblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.peachblank.PeachblankHost",
            statsFqcn = "io.legado.app.core.host.peachblank.PeachblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peachform",
            domain = "form",
            displayName = "Peachform",
            modelFqcn = "io.legado.app.core.host.peachform.FormReason",
            hostFqcn = "io.legado.app.core.host.peachform.PeachformHost",
            statsFqcn = "io.legado.app.core.host.peachform.PeachformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peachstep",
            domain = "step",
            displayName = "Peachstep",
            modelFqcn = "io.legado.app.core.host.peachstep.StepReason",
            hostFqcn = "io.legado.app.core.host.peachstep.PeachstepHost",
            statsFqcn = "io.legado.app.core.host.peachstep.PeachstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peachweight",
            domain = "weight",
            displayName = "Peachweight",
            modelFqcn = "io.legado.app.core.host.peachweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.peachweight.PeachweightHost",
            statsFqcn = "io.legado.app.core.host.peachweight.PeachweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peakform",
            domain = "form",
            displayName = "Peak Form",
            modelFqcn = "io.legado.app.core.host.peakform.FormCell",
            hostFqcn = "io.legado.app.core.host.peakform.PeakFormHost",
            statsFqcn = "io.legado.app.core.host.peakform.PeakFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peaktierweight",
            domain = "weight",
            displayName = "Peaktierweight",
            modelFqcn = "io.legado.app.core.host.peaktierweight.PeaktierweightScheme",
            hostFqcn = "io.legado.app.core.host.peaktierweight.PeaktierweightHost",
            statsFqcn = "io.legado.app.core.host.peaktierweight.PeaktierweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pearblank",
            domain = "blank",
            displayName = "Pearblank",
            modelFqcn = "io.legado.app.core.host.pearblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.pearblank.PearblankHost",
            statsFqcn = "io.legado.app.core.host.pearblank.PearblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pearform",
            domain = "form",
            displayName = "Pearform",
            modelFqcn = "io.legado.app.core.host.pearform.FormReason",
            hostFqcn = "io.legado.app.core.host.pearform.PearformHost",
            statsFqcn = "io.legado.app.core.host.pearform.PearformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pearstep",
            domain = "step",
            displayName = "Pearstep",
            modelFqcn = "io.legado.app.core.host.pearstep.StepReason",
            hostFqcn = "io.legado.app.core.host.pearstep.PearstepHost",
            statsFqcn = "io.legado.app.core.host.pearstep.PearstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pearweight",
            domain = "weight",
            displayName = "Pearweight",
            modelFqcn = "io.legado.app.core.host.pearweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.pearweight.PearweightHost",
            statsFqcn = "io.legado.app.core.host.pearweight.PearweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.penrackform",
            domain = "form",
            displayName = "Penrackform",
            modelFqcn = "io.legado.app.core.host.penrackform.PenrackformCode",
            hostFqcn = "io.legado.app.core.host.penrackform.PenrackformHost",
            statsFqcn = "io.legado.app.core.host.penrackform.PenrackformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peonyblank",
            domain = "blank",
            displayName = "Peonyblank",
            modelFqcn = "io.legado.app.core.host.peonyblank.BlankResult",
            hostFqcn = "io.legado.app.core.host.peonyblank.PeonyblankHost",
            statsFqcn = "io.legado.app.core.host.peonyblank.PeonyblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peonyform",
            domain = "form",
            displayName = "Peonyform",
            modelFqcn = "io.legado.app.core.host.peonyform.FormResult",
            hostFqcn = "io.legado.app.core.host.peonyform.PeonyformHost",
            statsFqcn = "io.legado.app.core.host.peonyform.PeonyformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peonystep",
            domain = "step",
            displayName = "Peonystep",
            modelFqcn = "io.legado.app.core.host.peonystep.StepResult",
            hostFqcn = "io.legado.app.core.host.peonystep.PeonystepHost",
            statsFqcn = "io.legado.app.core.host.peonystep.PeonystepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.peonyweight",
            domain = "weight",
            displayName = "Peonyweight",
            modelFqcn = "io.legado.app.core.host.peonyweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.peonyweight.PeonyweightHost",
            statsFqcn = "io.legado.app.core.host.peonyweight.PeonyweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.perchringweight",
            domain = "weight",
            displayName = "Perchringweight",
            modelFqcn = "io.legado.app.core.host.perchringweight.PerchringweightScheme",
            hostFqcn = "io.legado.app.core.host.perchringweight.PerchringweightHost",
            statsFqcn = "io.legado.app.core.host.perchringweight.PerchringweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.permplan",
            domain = "misc",
            displayName = "permplan",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.personpanel",
            domain = "misc",
            displayName = "Person Panel",
            modelFqcn = "io.legado.app.core.host.personpanel.PersonRef",
            hostFqcn = "io.legado.app.core.host.personpanel.PersonPanelHost",
            statsFqcn = "io.legado.app.core.host.personpanel.PersonPanelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.petalblank",
            domain = "blank",
            displayName = "Petalblank",
            modelFqcn = "io.legado.app.core.host.petalblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.petalblank.PetalblankHost",
            statsFqcn = "io.legado.app.core.host.petalblank.PetalblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.petalfoldstep",
            domain = "step",
            displayName = "Petalfoldstep",
            modelFqcn = "io.legado.app.core.host.petalfoldstep.FoldStage",
            hostFqcn = "io.legado.app.core.host.petalfoldstep.PetalfoldstepHost",
            statsFqcn = "io.legado.app.core.host.petalfoldstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.petalloop",
            domain = "misc",
            displayName = "Petalloop",
            modelFqcn = "io.legado.app.core.host.petalloop.LoopFlower",
            hostFqcn = "io.legado.app.core.host.petalloop.PetalloopHost",
            statsFqcn = "io.legado.app.core.host.petalloop.PetalloopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.petalstep",
            domain = "step",
            displayName = "Petalstep",
            modelFqcn = "io.legado.app.core.host.petalstep.StepResult",
            hostFqcn = "io.legado.app.core.host.petalstep.PetalstepHost",
            statsFqcn = "io.legado.app.core.host.petalstep.PetalstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.petalweight",
            domain = "weight",
            displayName = "Petalweight",
            modelFqcn = "io.legado.app.core.host.petalweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.petalweight.PetalweightHost",
            statsFqcn = "io.legado.app.core.host.petalweight.PetalweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pierweight",
            domain = "weight",
            displayName = "Pier Weight",
            modelFqcn = "io.legado.app.core.host.pierweight.PierWeightItem",
            hostFqcn = "io.legado.app.core.host.pierweight.PierWeightHost",
            statsFqcn = "io.legado.app.core.host.pierweight.PierWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pileweight",
            domain = "weight",
            displayName = "Pile Weight",
            modelFqcn = "io.legado.app.core.host.pileweight.PileWeightSample",
            hostFqcn = "io.legado.app.core.host.pileweight.PileWeightHost",
            statsFqcn = "io.legado.app.core.host.pileweight.PileWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pillweight",
            domain = "weight",
            displayName = "Pillweight",
            modelFqcn = "io.legado.app.core.host.pillweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.pillweight.PillweightHost",
            statsFqcn = "io.legado.app.core.host.pillweight.PillweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinestep",
            domain = "step",
            displayName = "Pinestep",
            modelFqcn = "io.legado.app.core.host.pinestep.StepReason",
            hostFqcn = "io.legado.app.core.host.pinestep.PinestepHost",
            statsFqcn = "io.legado.app.core.host.pinestep.PinestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinholeblank",
            domain = "blank",
            displayName = "Pin Hole Blank",
            modelFqcn = "io.legado.app.core.host.pinholeblank.PinHoleBlankModel",
            hostFqcn = "io.legado.app.core.host.pinholeblank.PinHoleBlankHost",
            statsFqcn = "io.legado.app.core.host.pinholeblank.PinHoleBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinyinblank",
            domain = "blank",
            displayName = "Pinyin Blank",
            modelFqcn = "io.legado.app.core.host.pinyinblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.pinyinblank.PinyinBlankHost",
            statsFqcn = "io.legado.app.core.host.pinyinblank.PinyinBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinyingroup",
            domain = "misc",
            displayName = "Pinyin Group",
            modelFqcn = "io.legado.app.core.host.pinyingroup.PinyinGroup",
            hostFqcn = "io.legado.app.core.host.pinyingroup.PinyinGroupHost",
            statsFqcn = "io.legado.app.core.host.pinyingroup.PinyinGroupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinyinindex",
            domain = "misc",
            displayName = "Pinyin Index",
            modelFqcn = "io.legado.app.core.host.pinyinindex.PinyinIndexState",
            hostFqcn = "io.legado.app.core.host.pinyinindex.PinyinIndexHost",
            statsFqcn = "io.legado.app.core.host.pinyinindex.PinyinIndexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pinyinmatch",
            domain = "misc",
            displayName = "Pinyin Match",
            modelFqcn = "io.legado.app.core.host.pinyinmatch.PinyinMatchState",
            hostFqcn = "io.legado.app.core.host.pinyinmatch.PinyinMatchHost",
            statsFqcn = "io.legado.app.core.host.pinyinmatch.PinyinMatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pipebowlform",
            domain = "form",
            displayName = "Pipe Bowl Form",
            modelFqcn = "io.legado.app.core.host.pipebowlform.FormInput",
            hostFqcn = "io.legado.app.core.host.pipebowlform.PipeBowlFormHost",
            statsFqcn = "io.legado.app.core.host.pipebowlform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pitchpipeweight",
            domain = "weight",
            displayName = "Pitchpipe Weight",
            modelFqcn = "io.legado.app.core.host.pitchpipeweight.PitchpipeWeightItem",
            hostFqcn = "io.legado.app.core.host.pitchpipeweight.PitchpipeWeightHost",
            statsFqcn = "io.legado.app.core.host.pitchpipeweight.PitchpipeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plainwareblank",
            domain = "blank",
            displayName = "Plain Ware Blank",
            modelFqcn = "io.legado.app.core.host.plainwareblank.PlainWareBlankModel",
            hostFqcn = "io.legado.app.core.host.plainwareblank.PlainWareBlankHost",
            statsFqcn = "io.legado.app.core.host.plainwareblank.PlainWareBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plaitweavestep",
            domain = "step",
            displayName = "Plaitweave Step",
            modelFqcn = "io.legado.app.core.host.plaitweavestep.PlaitweaveStepConst",
            hostFqcn = "io.legado.app.core.host.plaitweavestep.PlaitweaveStepHost",
            statsFqcn = "io.legado.app.core.host.plaitweavestep.PlaitweaveStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plaquehangform",
            domain = "form",
            displayName = "Plaquehang Form",
            modelFqcn = "io.legado.app.core.host.plaquehangform.PlaquehangFormModel",
            hostFqcn = "io.legado.app.core.host.plaquehangform.PlaquehangFormHost",
            statsFqcn = "io.legado.app.core.host.plaquehangform.PlaquehangFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plinthstonestep",
            domain = "step",
            displayName = "Plinth Stone Step",
            modelFqcn = "io.legado.app.core.host.plinthstonestep.StepModel",
            hostFqcn = "io.legado.app.core.host.plinthstonestep.PlinthStoneStepHost",
            statsFqcn = "io.legado.app.core.host.plinthstonestep.PlinthStoneStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plinthweight",
            domain = "weight",
            displayName = "Plinth Weight",
            modelFqcn = "io.legado.app.core.host.plinthweight.WeightModel",
            hostFqcn = "io.legado.app.core.host.plinthweight.PlinthWeightHost",
            statsFqcn = "io.legado.app.core.host.plinthweight.PlinthWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plowform",
            domain = "form",
            displayName = "Plow Form",
            modelFqcn = "io.legado.app.core.host.plowform.PlowFormError",
            hostFqcn = "io.legado.app.core.host.plowform.PlowFormHost",
            statsFqcn = "io.legado.app.core.host.plowform.PlowFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plumbdropweight",
            domain = "weight",
            displayName = "Plumbdropweight",
            modelFqcn = "io.legado.app.core.host.plumbdropweight.PlumbdropweightItem",
            hostFqcn = "io.legado.app.core.host.plumbdropweight.PlumbdropweightHost",
            statsFqcn = "io.legado.app.core.host.plumbdropweight.PlumbdropweightBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plumblank",
            domain = "blank",
            displayName = "Plumblank",
            modelFqcn = "io.legado.app.core.host.plumblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.plumblank.PlumblankHost",
            statsFqcn = "io.legado.app.core.host.plumblank.PlumblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plumbloom",
            domain = "loom",
            displayName = "Plumbloom",
            modelFqcn = "io.legado.app.core.host.plumbloom.BloomReason",
            hostFqcn = "io.legado.app.core.host.plumbloom.PlumbloomHost",
            statsFqcn = "io.legado.app.core.host.plumbloom.PlumbloomStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plumstem",
            domain = "misc",
            displayName = "Plumstem",
            modelFqcn = "io.legado.app.core.host.plumstem.StemReason",
            hostFqcn = "io.legado.app.core.host.plumstem.PlumstemHost",
            statsFqcn = "io.legado.app.core.host.plumstem.PlumstemStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.plumweight",
            domain = "weight",
            displayName = "Plumweight",
            modelFqcn = "io.legado.app.core.host.plumweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.plumweight.PlumweightHost",
            statsFqcn = "io.legado.app.core.host.plumweight.PlumweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.polebreakblank",
            domain = "blank",
            displayName = "Pole Break Blank",
            modelFqcn = "io.legado.app.core.host.polebreakblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.polebreakblank.PoleBreakBlankHost",
            statsFqcn = "io.legado.app.core.host.polebreakblank.PoleBreakBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.polishyieldweight",
            domain = "weight",
            displayName = "Polishyield Weight",
            modelFqcn = "io.legado.app.core.host.polishyieldweight.PolishyieldBatch",
            hostFqcn = "io.legado.app.core.host.polishyieldweight.PolishyieldWeightHost",
            statsFqcn = "io.legado.app.core.host.polishyieldweight.PolishyieldWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pomeblank",
            domain = "blank",
            displayName = "Pomeblank",
            modelFqcn = "io.legado.app.core.host.pomeblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.pomeblank.PomeblankHost",
            statsFqcn = "io.legado.app.core.host.pomeblank.PomeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pomecount",
            domain = "misc",
            displayName = "Pomecount",
            modelFqcn = "io.legado.app.core.host.pomecount.CountReason",
            hostFqcn = "io.legado.app.core.host.pomecount.PomecountHost",
            statsFqcn = "io.legado.app.core.host.pomecount.PomecountStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pomefruit",
            domain = "fruit",
            displayName = "Pomefruit",
            modelFqcn = "io.legado.app.core.host.pomefruit.FruitReason",
            hostFqcn = "io.legado.app.core.host.pomefruit.PomefruitHost",
            statsFqcn = "io.legado.app.core.host.pomefruit.PomefruitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pomeweight",
            domain = "weight",
            displayName = "Pomeweight",
            modelFqcn = "io.legado.app.core.host.pomeweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.pomeweight.PomeweightHost",
            statsFqcn = "io.legado.app.core.host.pomeweight.PomeweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pondblank",
            domain = "blank",
            displayName = "Pondblank",
            modelFqcn = "io.legado.app.core.host.pondblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.pondblank.PondblankHost",
            statsFqcn = "io.legado.app.core.host.pondblank.PondblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pondcourtblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.pondcourtblank.BlankCode",
            hostFqcn = "io.legado.app.core.host.pondcourtblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.pondcourtblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pontoonform",
            domain = "form",
            displayName = "Pontoon Form",
            modelFqcn = "io.legado.app.core.host.pontoonform.PontoonFormInput",
            hostFqcn = "io.legado.app.core.host.pontoonform.PontoonFormHost",
            statsFqcn = "io.legado.app.core.host.pontoonform.PontoonFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.porcelainpillowform",
            domain = "form",
            displayName = "Porcelainpillowform",
            modelFqcn = "io.legado.app.core.host.porcelainpillowform.PillowFormInput",
            hostFqcn = "io.legado.app.core.host.porcelainpillowform.PorcelainpillowformHost",
            statsFqcn = "io.legado.app.core.host.porcelainpillowform.PillowFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.postblank",
            domain = "blank",
            displayName = "Post Blank",
            modelFqcn = "io.legado.app.core.host.postblank.BlankStop",
            hostFqcn = "io.legado.app.core.host.postblank.PostBlankHost",
            statsFqcn = "io.legado.app.core.host.postblank.BlankBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.posthorseform",
            domain = "form",
            displayName = "Posthorseform",
            modelFqcn = "io.legado.app.core.host.posthorseform.FormCode",
            hostFqcn = "io.legado.app.core.host.posthorseform.PosthorseformHost",
            statsFqcn = "io.legado.app.core.host.posthorseform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.potfigureform",
            domain = "form",
            displayName = "Potfigure Form",
            modelFqcn = "io.legado.app.core.host.potfigureform.PotfigureBounds",
            hostFqcn = "io.legado.app.core.host.potfigureform.PotfigureFormHost",
            statsFqcn = "io.legado.app.core.host.potfigureform.PotfigureFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.potplanterform",
            domain = "form",
            displayName = "Potplanter Form",
            modelFqcn = "io.legado.app.core.host.potplanterform.PotplanterFormInput",
            hostFqcn = "io.legado.app.core.host.potplanterform.PotplanterFormHost",
            statsFqcn = "io.legado.app.core.host.potplanterform.PotplanterFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.potterybowlform",
            domain = "form",
            displayName = "Potterybowlform",
            modelFqcn = "io.legado.app.core.host.potterybowlform.PotterybowlformSpec",
            hostFqcn = "io.legado.app.core.host.potterybowlform.PotterybowlformHost",
            statsFqcn = "io.legado.app.core.host.potterybowlform.PotterybowlformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.poundrateweight",
            domain = "weight",
            displayName = "Pound Rate Weight",
            modelFqcn = "io.legado.app.core.host.poundrateweight.PoundRateScheme",
            hostFqcn = "io.legado.app.core.host.poundrateweight.PoundRateWeightHost",
            statsFqcn = "io.legado.app.core.host.poundrateweight.PoundRateWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.powderfineweight",
            domain = "weight",
            displayName = "Powderfineweight",
            modelFqcn = "io.legado.app.core.host.powderfineweight.WeightBatch",
            hostFqcn = "io.legado.app.core.host.powderfineweight.PowderfineweightHost",
            statsFqcn = "io.legado.app.core.host.powderfineweight.PowderfineweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.prefetchblank",
            domain = "blank",
            displayName = "Prefetchblank",
            modelFqcn = "io.legado.app.core.host.prefetchblank.PfbKind",
            hostFqcn = "io.legado.app.core.host.prefetchblank.PrefetchblankHost",
            statsFqcn = "io.legado.app.core.host.prefetchblank.PrefetchblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.prefetchbudget",
            domain = "misc",
            displayName = "Prefetchbudget",
            modelFqcn = "io.legado.app.core.host.prefetchbudget.MemTier",
            hostFqcn = "io.legado.app.core.host.prefetchbudget.PrefetchbudgetHost",
            statsFqcn = "io.legado.app.core.host.prefetchbudget.PrefetchbudgetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.prefetchcalc",
            domain = "misc",
            displayName = "Prefetchcalc",
            modelFqcn = "io.legado.app.core.host.prefetchcalc.EstimateRule",
            hostFqcn = "io.legado.app.core.host.prefetchcalc.PrefetchcalcHost",
            statsFqcn = "io.legado.app.core.host.prefetchcalc.PrefetchcalcStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.prefetchwin",
            domain = "misc",
            displayName = "Prefetchwin",
            modelFqcn = "io.legado.app.core.host.prefetchwin.WinDirection",
            hostFqcn = "io.legado.app.core.host.prefetchwin.PrefetchwinHost",
            statsFqcn = "io.legado.app.core.host.prefetchwin.PrefetchwinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.preserveform",
            domain = "form",
            displayName = "Preserve Form",
            modelFqcn = "io.legado.app.core.host.preserveform.FormReason",
            hostFqcn = "io.legado.app.core.host.preserveform.PreserveFormHost",
            statsFqcn = "io.legado.app.core.host.preserveform.PreserveFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pressblank",
            domain = "blank",
            displayName = "Pressblank",
            modelFqcn = "io.legado.app.core.host.pressblank.PressblankZone",
            hostFqcn = "io.legado.app.core.host.pressblank.PressblankHost",
            statsFqcn = "io.legado.app.core.host.pressblank.PressblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pressboardblank",
            domain = "blank",
            displayName = "Pressboardblank",
            modelFqcn = "io.legado.app.core.host.pressboardblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.pressboardblank.PressboardblankHost",
            statsFqcn = "io.legado.app.core.host.pressboardblank.PressboardblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pressgridweight",
            domain = "weight",
            displayName = "Pressgrid Weight",
            modelFqcn = "io.legado.app.core.host.pressgridweight.PressgridWeightModel",
            hostFqcn = "io.legado.app.core.host.pressgridweight.PressgridWeightHost",
            statsFqcn = "io.legado.app.core.host.pressgridweight.PressgridWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pressmoldblank",
            domain = "blank",
            displayName = "Pressmold",
            modelFqcn = "io.legado.app.core.host.pressmoldblank.PressmoldCase",
            hostFqcn = "io.legado.app.core.host.pressmoldblank.PressmoldHost",
            statsFqcn = "io.legado.app.core.host.pressmoldblank.PressmoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.presspowderstep",
            domain = "step",
            displayName = "Press Powder Step",
            modelFqcn = "io.legado.app.core.host.presspowderstep.StepError",
            hostFqcn = "io.legado.app.core.host.presspowderstep.PressPowderStepHost",
            statsFqcn = "io.legado.app.core.host.presspowderstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.progressguard",
            domain = "misc",
            displayName = "Progress Guard",
            modelFqcn = "io.legado.app.core.host.progressguard.ReadingProgress",
            hostFqcn = "io.legado.app.core.host.progressguard.ProgressGuardHost",
            statsFqcn = "io.legado.app.core.host.progressguard.ProgressGuardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.progressmerge",
            domain = "misc",
            displayName = "progressmerge",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.progressrepair",
            domain = "misc",
            displayName = "progressrepair",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.proofsheetblank",
            domain = "blank",
            displayName = "Proofsheet Blank",
            modelFqcn = "io.legado.app.core.host.proofsheetblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.proofsheetblank.ProofsheetBlankHost",
            statsFqcn = "io.legado.app.core.host.proofsheetblank.ProofsheetBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pugmillstep",
            domain = "step",
            displayName = "Pugmill Step",
            modelFqcn = "io.legado.app.core.host.pugmillstep.StepCode",
            hostFqcn = "io.legado.app.core.host.pugmillstep.PugmillStepHost",
            statsFqcn = "io.legado.app.core.host.pugmillstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pulleyweight",
            domain = "weight",
            displayName = "Pulleyweight",
            modelFqcn = "io.legado.app.core.host.pulleyweight.PulleyweightItem",
            hostFqcn = "io.legado.app.core.host.pulleyweight.PulleyweightHost",
            statsFqcn = "io.legado.app.core.host.pulleyweight.PulleyweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.pulseform",
            domain = "form",
            displayName = "Pulseform",
            modelFqcn = "io.legado.app.core.host.pulseform.PulseSite",
            hostFqcn = "io.legado.app.core.host.pulseform.PulseformHost",
            statsFqcn = "io.legado.app.core.host.pulseform.PulseformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.puppetstep",
            domain = "step",
            displayName = "Puppet Step",
            modelFqcn = "io.legado.app.core.host.puppetstep.PuppetStepCode",
            hostFqcn = "io.legado.app.core.host.puppetstep.PuppetStepHost",
            statsFqcn = "io.legado.app.core.host.puppetstep.PuppetStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.quenchtankstep",
            domain = "step",
            displayName = "Quench Stage",
            modelFqcn = "io.legado.app.core.host.quenchtankstep.QuenchStage",
            hostFqcn = "io.legado.app.core.host.quenchtankstep.QuenchStageHost",
            statsFqcn = "io.legado.app.core.host.quenchtankstep.StageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.quetiweight",
            domain = "weight",
            displayName = "Queti Weight",
            modelFqcn = "io.legado.app.core.host.quetiweight.QuetiComponent",
            hostFqcn = "io.legado.app.core.host.quetiweight.QuetiWeightHost",
            statsFqcn = "io.legado.app.core.host.quetiweight.QuetiWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.quiverblank",
            domain = "blank",
            displayName = "Quiver Blank",
            modelFqcn = "io.legado.app.core.host.quiverblank.BlankBucket",
            hostFqcn = "io.legado.app.core.host.quiverblank.QuiverBlankHost",
            statsFqcn = "io.legado.app.core.host.quiverblank.QuiverBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.quotecopy",
            domain = "misc",
            displayName = "Quotecopy",
            modelFqcn = "io.legado.app.core.host.quotecopy.QuoteInput",
            hostFqcn = "io.legado.app.core.host.quotecopy.QuotecopyHost",
            statsFqcn = "io.legado.app.core.host.quotecopy.QuotecopyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.quoteshelf",
            domain = "shelf",
            displayName = "Quote Shelf",
            modelFqcn = "io.legado.app.core.host.quoteshelf.Quote",
            hostFqcn = "io.legado.app.core.host.quoteshelf.QuoteShelfHost",
            statsFqcn = "io.legado.app.core.host.quoteshelf.QuoteShelfStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rackcarvestep",
            domain = "step",
            displayName = "Rackcarvestep",
            modelFqcn = "io.legado.app.core.host.rackcarvestep.RackcarvestepCode",
            hostFqcn = "io.legado.app.core.host.rackcarvestep.RackcarvestepHost",
            statsFqcn = "io.legado.app.core.host.rackcarvestep.RackcarvestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rafterblank",
            domain = "blank",
            displayName = "Rafter Blank",
            modelFqcn = "io.legado.app.core.host.rafterblank.BlankModel",
            hostFqcn = "io.legado.app.core.host.rafterblank.RafterBlankHost",
            statsFqcn = "io.legado.app.core.host.rafterblank.BlankSample",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.raincapeweight",
            domain = "weight",
            displayName = "Raincapeweight",
            modelFqcn = "io.legado.app.core.host.raincapeweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.raincapeweight.RaincapeweightHost",
            statsFqcn = "io.legado.app.core.host.raincapeweight.RaincapeweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.raincloakform",
            domain = "form",
            displayName = "Raincloakform",
            modelFqcn = "io.legado.app.core.host.raincloakform.RaincloakformModel",
            hostFqcn = "io.legado.app.core.host.raincloakform.RaincloakformHost",
            statsFqcn = "io.legado.app.core.host.raincloakform.RaincloakformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ravineweight",
            domain = "weight",
            displayName = "Ravine Weight",
            modelFqcn = "io.legado.app.core.host.ravineweight.PeakBody",
            hostFqcn = "io.legado.app.core.host.ravineweight.RavineWeightHost",
            statsFqcn = "io.legado.app.core.host.ravineweight.RavineWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rawlatex",
            domain = "misc",
            displayName = "Rawlatex",
            modelFqcn = "io.legado.app.core.host.rawlatex.RawlatexStatus",
            hostFqcn = "io.legado.app.core.host.rawlatex.RawlatexHost",
            statsFqcn = "io.legado.app.core.host.rawlatex.RawlatexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rawwhideform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.rawwhideform.FormModel",
            hostFqcn = "io.legado.app.core.host.rawwhideform.FormHost",
            statsFqcn = "io.legado.app.core.host.rawwhideform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readerchrome",
            domain = "misc",
            displayName = "Reader Chrome",
            modelFqcn = "io.legado.app.core.host.readerchrome.ChromeState",
            hostFqcn = "io.legado.app.core.host.readerchrome.ReaderChromeHost",
            statsFqcn = "io.legado.app.core.host.readerchrome.ReaderChromeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readerscrollbar",
            domain = "misc",
            displayName = "Reader Scrollbar",
            modelFqcn = "io.legado.app.core.host.readerscrollbar.ScrollbarState",
            hostFqcn = "io.legado.app.core.host.readerscrollbar.ReaderScrollbarHost",
            statsFqcn = "io.legado.app.core.host.readerscrollbar.ReaderScrollbarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingaedicula",
            domain = "misc",
            displayName = "Readingaedicula",
            modelFqcn = "io.legado.app.core.host.readingaedicula.AediculaSpec",
            hostFqcn = "io.legado.app.core.host.readingaedicula.ReadingaediculaHost",
            statsFqcn = "io.legado.app.core.host.readingaedicula.ReadingaediculaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingalcove",
            domain = "misc",
            displayName = "Readingalcove",
            modelFqcn = "io.legado.app.core.host.readingalcove.AlcoveSpec",
            hostFqcn = "io.legado.app.core.host.readingalcove.ReadingalcoveHost",
            statsFqcn = "io.legado.app.core.host.readingalcove.ReadingalcoveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingalipterion",
            domain = "misc",
            displayName = "Readingalipterion",
            modelFqcn = "io.legado.app.core.host.readingalipterion.AlipterionSpec",
            hostFqcn = "io.legado.app.core.host.readingalipterion.ReadingalipterionHost",
            statsFqcn = "io.legado.app.core.host.readingalipterion.ReadingalipterionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingambulacrum",
            domain = "misc",
            displayName = "Readingambulacrum",
            modelFqcn = "io.legado.app.core.host.readingambulacrum.AmbulacrumSpec",
            hostFqcn = "io.legado.app.core.host.readingambulacrum.ReadingambulacrumHost",
            statsFqcn = "io.legado.app.core.host.readingambulacrum.ReadingambulacrumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingambulatio",
            domain = "misc",
            displayName = "Readingambulatio",
            modelFqcn = "io.legado.app.core.host.readingambulatio.AmbulatioSpec",
            hostFqcn = "io.legado.app.core.host.readingambulatio.ReadingambulatioHost",
            statsFqcn = "io.legado.app.core.host.readingambulatio.ReadingambulatioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingambulatory",
            domain = "misc",
            displayName = "Readingambulatory",
            modelFqcn = "io.legado.app.core.host.readingambulatory.AmbulatorySpec",
            hostFqcn = "io.legado.app.core.host.readingambulatory.ReadingambulatoryHost",
            statsFqcn = "io.legado.app.core.host.readingambulatory.ReadingambulatoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingandron",
            domain = "misc",
            displayName = "Readingandron",
            modelFqcn = "io.legado.app.core.host.readingandron.AndronSpec",
            hostFqcn = "io.legado.app.core.host.readingandron.ReadingandronHost",
            statsFqcn = "io.legado.app.core.host.readingandron.ReadingandronStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingandron2",
            domain = "misc",
            displayName = "Reading Andron2",
            modelFqcn = "io.legado.app.core.host.readingandron2.Andron2Spec",
            hostFqcn = "io.legado.app.core.host.readingandron2.ReadingAndron2Host",
            statsFqcn = "io.legado.app.core.host.readingandron2.ReadingAndron2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingapodyterium",
            domain = "misc",
            displayName = "Readingapodyterium",
            modelFqcn = "io.legado.app.core.host.readingapodyterium.ApodyteriumSpec",
            hostFqcn = "io.legado.app.core.host.readingapodyterium.ReadingapodyteriumHost",
            statsFqcn = "io.legado.app.core.host.readingapodyterium.ReadingapodyteriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingapotheca",
            domain = "misc",
            displayName = "Readingapotheca",
            modelFqcn = "io.legado.app.core.host.readingapotheca.ApothecaSpec",
            hostFqcn = "io.legado.app.core.host.readingapotheca.ReadingapothecaHost",
            statsFqcn = "io.legado.app.core.host.readingapotheca.ReadingapothecaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingapron",
            domain = "misc",
            displayName = "Readingapron",
            modelFqcn = "io.legado.app.core.host.readingapron.ApronSpec",
            hostFqcn = "io.legado.app.core.host.readingapron.ReadingapronHost",
            statsFqcn = "io.legado.app.core.host.readingapron.ReadingapronStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingapse",
            domain = "misc",
            displayName = "Readingapse",
            modelFqcn = "io.legado.app.core.host.readingapse.ApseSpec",
            hostFqcn = "io.legado.app.core.host.readingapse.ReadingapseHost",
            statsFqcn = "io.legado.app.core.host.readingapse.ReadingapseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingarcade",
            domain = "misc",
            displayName = "Readingarcade",
            modelFqcn = "io.legado.app.core.host.readingarcade.ArcadeSpec",
            hostFqcn = "io.legado.app.core.host.readingarcade.ReadingarcadeHost",
            statsFqcn = "io.legado.app.core.host.readingarcade.ReadingarcadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingarmarium",
            domain = "misc",
            displayName = "Readingarmarium",
            modelFqcn = "io.legado.app.core.host.readingarmarium.ArmariumSpec",
            hostFqcn = "io.legado.app.core.host.readingarmarium.ReadingarmariumHost",
            statsFqcn = "io.legado.app.core.host.readingarmarium.ReadingarmariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingatrium",
            domain = "atrium",
            displayName = "Readingatrium",
            modelFqcn = "io.legado.app.core.host.readingatrium.AtriumSpec",
            hostFqcn = "io.legado.app.core.host.readingatrium.ReadingatriumHost",
            statsFqcn = "io.legado.app.core.host.readingatrium.ReadingatriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingatrium2",
            domain = "misc",
            displayName = "Readingatrium2",
            modelFqcn = "io.legado.app.core.host.readingatrium2.AtriumSpec",
            hostFqcn = "io.legado.app.core.host.readingatrium2.Readingatrium2Host",
            statsFqcn = "io.legado.app.core.host.readingatrium2.Readingatrium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingatrium3",
            domain = "misc",
            displayName = "Readingatrium3",
            modelFqcn = "io.legado.app.core.host.readingatrium3.Atrium3Spec",
            hostFqcn = "io.legado.app.core.host.readingatrium3.Readingatrium3Host",
            statsFqcn = "io.legado.app.core.host.readingatrium3.Readingatrium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingatrium4",
            domain = "misc",
            displayName = "Atrium",
            modelFqcn = "io.legado.app.core.host.readingatrium4.AtriumModel",
            hostFqcn = "io.legado.app.core.host.readingatrium4.AtriumHost",
            statsFqcn = "io.legado.app.core.host.readingatrium4.AtriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingatrium5",
            domain = "misc",
            displayName = "Column",
            modelFqcn = "io.legado.app.core.host.readingatrium5.ColumnModel",
            hostFqcn = "io.legado.app.core.host.readingatrium5.ColumnHost",
            statsFqcn = "io.legado.app.core.host.readingatrium5.ColumnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingauditorium",
            domain = "misc",
            displayName = "Readingauditorium",
            modelFqcn = "io.legado.app.core.host.readingauditorium.AuditoriumSpec",
            hostFqcn = "io.legado.app.core.host.readingauditorium.ReadingauditoriumHost",
            statsFqcn = "io.legado.app.core.host.readingauditorium.ReadingauditoriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingauditorium3",
            domain = "misc",
            displayName = "Reading Auditorium3",
            modelFqcn = "io.legado.app.core.host.readingauditorium3.Auditorium3Spec",
            hostFqcn = "io.legado.app.core.host.readingauditorium3.ReadingAuditorium3Host",
            statsFqcn = "io.legado.app.core.host.readingauditorium3.ReadingAuditorium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbalcony",
            domain = "misc",
            displayName = "Readingbalcony",
            modelFqcn = "io.legado.app.core.host.readingbalcony.BalconySpec",
            hostFqcn = "io.legado.app.core.host.readingbalcony.ReadingbalconyHost",
            statsFqcn = "io.legado.app.core.host.readingbalcony.ReadingbalconyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbarrow",
            domain = "arrow",
            displayName = "Readingbarrow",
            modelFqcn = "io.legado.app.core.host.readingbarrow.BarrowSpec",
            hostFqcn = "io.legado.app.core.host.readingbarrow.ReadingbarrowHost",
            statsFqcn = "io.legado.app.core.host.readingbarrow.ReadingbarrowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbartizan",
            domain = "misc",
            displayName = "Readingbartizan",
            modelFqcn = "io.legado.app.core.host.readingbartizan.BartizanSpec",
            hostFqcn = "io.legado.app.core.host.readingbartizan.ReadingbartizanHost",
            statsFqcn = "io.legado.app.core.host.readingbartizan.ReadingbartizanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbasilica",
            domain = "misc",
            displayName = "Readingbasilica",
            modelFqcn = "io.legado.app.core.host.readingbasilica.BasilicaSpec",
            hostFqcn = "io.legado.app.core.host.readingbasilica.ReadingbasilicaHost",
            statsFqcn = "io.legado.app.core.host.readingbasilica.ReadingbasilicaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbasilica2",
            domain = "misc",
            displayName = "Reading Basilica2",
            modelFqcn = "io.legado.app.core.host.readingbasilica2.Basilica2Spec",
            hostFqcn = "io.legado.app.core.host.readingbasilica2.ReadingBasilica2Host",
            statsFqcn = "io.legado.app.core.host.readingbasilica2.Readingbasilica2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbasilica3",
            domain = "misc",
            displayName = "Reading Basilica3",
            modelFqcn = "io.legado.app.core.host.readingbasilica3.Basilica3Spec",
            hostFqcn = "io.legado.app.core.host.readingbasilica3.ReadingBasilica3Host",
            statsFqcn = "io.legado.app.core.host.readingbasilica3.ReadingBasilica3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbasis",
            domain = "misc",
            displayName = "Readingbasis",
            modelFqcn = "io.legado.app.core.host.readingbasis.BasisSpec",
            hostFqcn = "io.legado.app.core.host.readingbasis.ReadingbasisHost",
            statsFqcn = "io.legado.app.core.host.readingbasis.ReadingbasisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbell",
            domain = "misc",
            displayName = "Readingbell",
            modelFqcn = "io.legado.app.core.host.readingbell.BellSpec",
            hostFqcn = "io.legado.app.core.host.readingbell.ReadingbellHost",
            statsFqcn = "io.legado.app.core.host.readingbell.ReadingbellStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbelvedere",
            domain = "misc",
            displayName = "Readingbelvedere",
            modelFqcn = "io.legado.app.core.host.readingbelvedere.BelvedereSpec",
            hostFqcn = "io.legado.app.core.host.readingbelvedere.ReadingbelvedereHost",
            statsFqcn = "io.legado.app.core.host.readingbelvedere.ReadingbelvedereStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbibliotheca",
            domain = "bibliotheca",
            displayName = "Readingbibliotheca",
            modelFqcn = "io.legado.app.core.host.readingbibliotheca.BibliothecaSpec",
            hostFqcn = "io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaHost",
            statsFqcn = "io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbibliotheca2",
            domain = "misc",
            displayName = "Readingbibliotheca2",
            modelFqcn = "io.legado.app.core.host.readingbibliotheca2.BibliothecaSpec",
            hostFqcn = "io.legado.app.core.host.readingbibliotheca2.Readingbibliotheca2Host",
            statsFqcn = "io.legado.app.core.host.readingbibliotheca2.Readingbibliotheca2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbouleuterion",
            domain = "misc",
            displayName = "Readingbouleuterion",
            modelFqcn = "io.legado.app.core.host.readingbouleuterion.BouleuterionSpec",
            hostFqcn = "io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionHost",
            statsFqcn = "io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingbower",
            domain = "misc",
            displayName = "Readingbower",
            modelFqcn = "io.legado.app.core.host.readingbower.BowerSpec",
            hostFqcn = "io.legado.app.core.host.readingbower.ReadingbowerHost",
            statsFqcn = "io.legado.app.core.host.readingbower.ReadingbowerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcalefactory",
            domain = "misc",
            displayName = "Readingcalefactory",
            modelFqcn = "io.legado.app.core.host.readingcalefactory.CalefactorySpec",
            hostFqcn = "io.legado.app.core.host.readingcalefactory.ReadingcalefactoryHost",
            statsFqcn = "io.legado.app.core.host.readingcalefactory.ReadingcalefactoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcancellus",
            domain = "misc",
            displayName = "Readingcancellus",
            modelFqcn = "io.legado.app.core.host.readingcancellus.CancellusSpec",
            hostFqcn = "io.legado.app.core.host.readingcancellus.ReadingcancellusHost",
            statsFqcn = "io.legado.app.core.host.readingcancellus.ReadingcancellusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcancellus3",
            domain = "misc",
            displayName = "Reading Cancellus3",
            modelFqcn = "io.legado.app.core.host.readingcancellus3.Cancellus3Spec",
            hostFqcn = "io.legado.app.core.host.readingcancellus3.ReadingCancellus3Host",
            statsFqcn = "io.legado.app.core.host.readingcancellus3.Readingcancellus3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcandle",
            domain = "misc",
            displayName = "Readingcandle",
            modelFqcn = "io.legado.app.core.host.readingcandle.CandleSpec",
            hostFqcn = "io.legado.app.core.host.readingcandle.ReadingcandleHost",
            statsFqcn = "io.legado.app.core.host.readingcandle.ReadingcandleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcapitulum",
            domain = "misc",
            displayName = "Readingcapitulum",
            modelFqcn = "io.legado.app.core.host.readingcapitulum.CapitulumSpec",
            hostFqcn = "io.legado.app.core.host.readingcapitulum.ReadingcapitulumHost",
            statsFqcn = "io.legado.app.core.host.readingcapitulum.ReadingcapitulumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcarrel",
            domain = "misc",
            displayName = "Readingcarrel",
            modelFqcn = "io.legado.app.core.host.readingcarrel.CarrelSpec",
            hostFqcn = "io.legado.app.core.host.readingcarrel.ReadingcarrelHost",
            statsFqcn = "io.legado.app.core.host.readingcarrel.ReadingcarrelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcartularium",
            domain = "misc",
            displayName = "Readingcartularium",
            modelFqcn = "io.legado.app.core.host.readingcartularium.CartulariumSpec",
            hostFqcn = "io.legado.app.core.host.readingcartularium.ReadingcartulariumHost",
            statsFqcn = "io.legado.app.core.host.readingcartularium.ReadingcartulariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcartularium3",
            domain = "misc",
            displayName = "Reading Cartularium3",
            modelFqcn = "io.legado.app.core.host.readingcartularium3.Cartularium3Spec",
            hostFqcn = "io.legado.app.core.host.readingcartularium3.ReadingCartularium3Host",
            statsFqcn = "io.legado.app.core.host.readingcartularium3.ReadingCartularium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcartulary",
            domain = "misc",
            displayName = "Readingcartulary",
            modelFqcn = "io.legado.app.core.host.readingcartulary.CartularySpec",
            hostFqcn = "io.legado.app.core.host.readingcartulary.ReadingcartularyHost",
            statsFqcn = "io.legado.app.core.host.readingcartulary.ReadingcartularyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcasement",
            domain = "misc",
            displayName = "Readingcasement",
            modelFqcn = "io.legado.app.core.host.readingcasement.CasementSpec",
            hostFqcn = "io.legado.app.core.host.readingcasement.ReadingcasementHost",
            statsFqcn = "io.legado.app.core.host.readingcasement.ReadingcasementStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcavaedium",
            domain = "misc",
            displayName = "Readingcavaedium",
            modelFqcn = "io.legado.app.core.host.readingcavaedium.CavaediumSpec",
            hostFqcn = "io.legado.app.core.host.readingcavaedium.ReadingcavaediumHost",
            statsFqcn = "io.legado.app.core.host.readingcavaedium.ReadingcavaediumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcavaedium2",
            domain = "misc",
            displayName = "Reading Cavaedium2",
            modelFqcn = "io.legado.app.core.host.readingcavaedium2.Cavaedium2Spec",
            hostFqcn = "io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Host",
            statsFqcn = "io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcella",
            domain = "misc",
            displayName = "Readingcella",
            modelFqcn = "io.legado.app.core.host.readingcella.CellaSpec",
            hostFqcn = "io.legado.app.core.host.readingcella.ReadingcellaHost",
            statsFqcn = "io.legado.app.core.host.readingcella.ReadingcellaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcellarium",
            domain = "misc",
            displayName = "Readingcellarium",
            modelFqcn = "io.legado.app.core.host.readingcellarium.CellariumSpec",
            hostFqcn = "io.legado.app.core.host.readingcellarium.ReadingcellariumHost",
            statsFqcn = "io.legado.app.core.host.readingcellarium.ReadingcellariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchapel",
            domain = "misc",
            displayName = "Readingchapel",
            modelFqcn = "io.legado.app.core.host.readingchapel.ChapelSpec",
            hostFqcn = "io.legado.app.core.host.readingchapel.ReadingchapelHost",
            statsFqcn = "io.legado.app.core.host.readingchapel.ReadingchapelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchapterhouse",
            domain = "misc",
            displayName = "Readingchapterhouse",
            modelFqcn = "io.legado.app.core.host.readingchapterhouse.ChapterhouseSpec",
            hostFqcn = "io.legado.app.core.host.readingchapterhouse.ReadingchapterhouseHost",
            statsFqcn = "io.legado.app.core.host.readingchapterhouse.ReadingchapterhouseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcharta",
            domain = "misc",
            displayName = "Readingcharta",
            modelFqcn = "io.legado.app.core.host.readingcharta.ChartaSpec",
            hostFqcn = "io.legado.app.core.host.readingcharta.ReadingchartaHost",
            statsFqcn = "io.legado.app.core.host.readingcharta.ReadingchartaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium",
            domain = "misc",
            displayName = "Readingchartarium",
            modelFqcn = "io.legado.app.core.host.readingchartarium.ChartariumStage",
            hostFqcn = "io.legado.app.core.host.readingchartarium.ReadingchartariumHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium.ReadingchartariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium10",
            domain = "misc",
            displayName = "Sheet Arbitration",
            modelFqcn = "io.legado.app.core.host.readingchartarium10.SheetArbitrationModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium10.SheetArbitrationHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium10.SheetArbitrationStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium11",
            domain = "misc",
            displayName = "Sheet Hold",
            modelFqcn = "io.legado.app.core.host.readingchartarium11.SheetHoldModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium11.SheetHoldHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium11.SheetHoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium12",
            domain = "misc",
            displayName = "Sheet Ring",
            modelFqcn = "io.legado.app.core.host.readingchartarium12.SheetRingModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium12.SheetRingHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium12.SheetRingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium13",
            domain = "misc",
            displayName = "Sheet Saturation",
            modelFqcn = "io.legado.app.core.host.readingchartarium13.SheetSaturationModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium13.SheetSaturationHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium13.SheetSaturationStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium14",
            domain = "misc",
            displayName = "Sheet Curvature",
            modelFqcn = "io.legado.app.core.host.readingchartarium14.SheetCurvatureModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium14.SheetCurvatureHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium14.SheetCurvatureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium15",
            domain = "misc",
            displayName = "Sheet Dual Window",
            modelFqcn = "io.legado.app.core.host.readingchartarium15.SheetDualWindowModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium15.SheetDualWindowHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium15.SheetDualWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium16",
            domain = "misc",
            displayName = "Sheet Saturate Curve",
            modelFqcn = "io.legado.app.core.host.readingchartarium16.SheetSaturateCurveModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium16.SheetSaturateCurveHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium16.SheetSaturateCurveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium17",
            domain = "misc",
            displayName = "readingchartarium17",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium2",
            domain = "misc",
            displayName = "Chartarium",
            modelFqcn = "io.legado.app.core.host.readingchartarium2.ChartariumModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium2.ChartariumHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium2.ChartariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium3",
            domain = "misc",
            displayName = "Sheet",
            modelFqcn = "io.legado.app.core.host.readingchartarium3.SheetModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium3.SheetHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium3.SheetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium4",
            domain = "misc",
            displayName = "Sheet Seal",
            modelFqcn = "io.legado.app.core.host.readingchartarium4.SheetSealModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium4.SheetSealHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium4.SheetSealStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium5",
            domain = "misc",
            displayName = "Sheet Density",
            modelFqcn = "io.legado.app.core.host.readingchartarium5.SheetDensityModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium5.SheetDensityHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium5.SheetDensityStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium6",
            domain = "misc",
            displayName = "Sheet Margin Hysteresis",
            modelFqcn = "io.legado.app.core.host.readingchartarium6.SheetMarginHysteresisModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium6.SheetMarginHysteresisHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium6.SheetMarginHysteresisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium7",
            domain = "misc",
            displayName = "Sheet Bucket Histogram",
            modelFqcn = "io.legado.app.core.host.readingchartarium7.SheetBucketHistogramModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium7.SheetBucketHistogramHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium7.SheetBucketHistogramStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium8",
            domain = "misc",
            displayName = "Sheet Band Ratio",
            modelFqcn = "io.legado.app.core.host.readingchartarium8.SheetBandRatioModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium8.SheetBandRatioHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium8.SheetBandRatioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartarium9",
            domain = "misc",
            displayName = "Sheet Deadband",
            modelFqcn = "io.legado.app.core.host.readingchartarium9.SheetDeadbandModel",
            hostFqcn = "io.legado.app.core.host.readingchartarium9.SheetDeadbandHost",
            statsFqcn = "io.legado.app.core.host.readingchartarium9.SheetDeadbandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartophylacium",
            domain = "misc",
            displayName = "Readingchartophylacium",
            modelFqcn = "io.legado.app.core.host.readingchartophylacium.ChartophylaciumSpec",
            hostFqcn = "io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumHost",
            statsFqcn = "io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingchartophylax",
            domain = "misc",
            displayName = "Readingchartophylax",
            modelFqcn = "io.legado.app.core.host.readingchartophylax.ChartophylaxSpec",
            hostFqcn = "io.legado.app.core.host.readingchartophylax.ReadingchartophylaxHost",
            statsFqcn = "io.legado.app.core.host.readingchartophylax.ReadingchartophylaxStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcimeliarchium",
            domain = "misc",
            displayName = "Readingcimeliarchium",
            modelFqcn = "io.legado.app.core.host.readingcimeliarchium.CimeliarchiumSpec",
            hostFqcn = "io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumHost",
            statsFqcn = "io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcist",
            domain = "misc",
            displayName = "Readingcist",
            modelFqcn = "io.legado.app.core.host.readingcist.CistSpec",
            hostFqcn = "io.legado.app.core.host.readingcist.ReadingcistHost",
            statsFqcn = "io.legado.app.core.host.readingcist.ReadingcistStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingclerestory",
            domain = "misc",
            displayName = "Readingclerestory",
            modelFqcn = "io.legado.app.core.host.readingclerestory.ClerestorySpec",
            hostFqcn = "io.legado.app.core.host.readingclerestory.ReadingclerestoryHost",
            statsFqcn = "io.legado.app.core.host.readingclerestory.ReadingclerestoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcloister",
            domain = "misc",
            displayName = "Readingcloister",
            modelFqcn = "io.legado.app.core.host.readingcloister.CloisterSpec",
            hostFqcn = "io.legado.app.core.host.readingcloister.ReadingcloisterHost",
            statsFqcn = "io.legado.app.core.host.readingcloister.ReadingcloisterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcloister2",
            domain = "misc",
            displayName = "Readingcloister2",
            modelFqcn = "io.legado.app.core.host.readingcloister2.Cloister2Spec",
            hostFqcn = "io.legado.app.core.host.readingcloister2.Readingcloister2Host",
            statsFqcn = "io.legado.app.core.host.readingcloister2.Readingcloister2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcoenaculum",
            domain = "misc",
            displayName = "Readingcoenaculum",
            modelFqcn = "io.legado.app.core.host.readingcoenaculum.CoenaculumSpec",
            hostFqcn = "io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumHost",
            statsFqcn = "io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcoenatio",
            domain = "misc",
            displayName = "Readingcoenatio",
            modelFqcn = "io.legado.app.core.host.readingcoenatio.CoenatioStage",
            hostFqcn = "io.legado.app.core.host.readingcoenatio.ReadingcoenatioHost",
            statsFqcn = "io.legado.app.core.host.readingcoenatio.ReadingcoenatioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcoenatio2",
            domain = "misc",
            displayName = "Reading Coenatio2",
            modelFqcn = "io.legado.app.core.host.readingcoenatio2.Coenatio2Spec",
            hostFqcn = "io.legado.app.core.host.readingcoenatio2.ReadingCoenatio2Host",
            statsFqcn = "io.legado.app.core.host.readingcoenatio2.ReadingCoenatio2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcoffer",
            domain = "misc",
            displayName = "Readingcoffer",
            modelFqcn = "io.legado.app.core.host.readingcoffer.CofferSpec",
            hostFqcn = "io.legado.app.core.host.readingcoffer.ReadingcofferHost",
            statsFqcn = "io.legado.app.core.host.readingcoffer.ReadingcofferStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcollegium",
            domain = "collegium",
            displayName = "Readingcollegium",
            modelFqcn = "io.legado.app.core.host.readingcollegium.CollegiumSpec",
            hostFqcn = "io.legado.app.core.host.readingcollegium.ReadingcollegiumHost",
            statsFqcn = "io.legado.app.core.host.readingcollegium.ReadingcollegiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcollegium2",
            domain = "misc",
            displayName = "Readingcollegium",
            modelFqcn = "io.legado.app.core.host.readingcollegium2.CollegiumSpec",
            hostFqcn = "io.legado.app.core.host.readingcollegium2.ReadingcollegiumHost",
            statsFqcn = "io.legado.app.core.host.readingcollegium2.ReadingcollegiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcolophon",
            domain = "misc",
            displayName = "Readingcolophon",
            modelFqcn = "io.legado.app.core.host.readingcolophon.ColophonEntry",
            hostFqcn = "io.legado.app.core.host.readingcolophon.ReadingcolophonHost",
            statsFqcn = "io.legado.app.core.host.readingcolophon.ReadingcolophonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcortile",
            domain = "misc",
            displayName = "Readingcortile",
            modelFqcn = "io.legado.app.core.host.readingcortile.CortileSpec",
            hostFqcn = "io.legado.app.core.host.readingcortile.ReadingcortileHost",
            statsFqcn = "io.legado.app.core.host.readingcortile.ReadingcortileStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcrypt",
            domain = "misc",
            displayName = "Readingcrypt",
            modelFqcn = "io.legado.app.core.host.readingcrypt.CryptSpec",
            hostFqcn = "io.legado.app.core.host.readingcrypt.ReadingcryptHost",
            statsFqcn = "io.legado.app.core.host.readingcrypt.ReadingcryptStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcrypta",
            domain = "misc",
            displayName = "Readingcrypta",
            modelFqcn = "io.legado.app.core.host.readingcrypta.CryptaSpec",
            hostFqcn = "io.legado.app.core.host.readingcrypta.ReadingcryptaHost",
            statsFqcn = "io.legado.app.core.host.readingcrypta.ReadingcryptaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcryptoporticus",
            domain = "cryptoporticus",
            displayName = "Readingcryptoporticus",
            modelFqcn = "io.legado.app.core.host.readingcryptoporticus.CryptoporticusSpec",
            hostFqcn = "io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusHost",
            statsFqcn = "io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcryptoporticus2",
            domain = "misc",
            displayName = "Readingcryptoporticus2",
            modelFqcn = "io.legado.app.core.host.readingcryptoporticus2.CryptoporticusSpec",
            hostFqcn = "io.legado.app.core.host.readingcryptoporticus2.Readingcryptoporticus2Host",
            statsFqcn = "io.legado.app.core.host.readingcryptoporticus2.Readingcryptoporticus2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcubicularium",
            domain = "misc",
            displayName = "Readingcubicularium",
            modelFqcn = "io.legado.app.core.host.readingcubicularium.CubiculariumSpec",
            hostFqcn = "io.legado.app.core.host.readingcubicularium.ReadingcubiculariumHost",
            statsFqcn = "io.legado.app.core.host.readingcubicularium.ReadingcubiculariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcubiculum",
            domain = "cubiculum",
            displayName = "Readingcubiculum",
            modelFqcn = "io.legado.app.core.host.readingcubiculum.CubiculumSpec",
            hostFqcn = "io.legado.app.core.host.readingcubiculum.ReadingcubiculumHost",
            statsFqcn = "io.legado.app.core.host.readingcubiculum.ReadingcubiculumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcubiculum2",
            domain = "misc",
            displayName = "Readingcubiculum2",
            modelFqcn = "io.legado.app.core.host.readingcubiculum2.CubiculumSpec",
            hostFqcn = "io.legado.app.core.host.readingcubiculum2.Readingcubiculum2Host",
            statsFqcn = "io.legado.app.core.host.readingcubiculum2.Readingcubiculum2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingcurio",
            domain = "misc",
            displayName = "Readingcurio",
            modelFqcn = "io.legado.app.core.host.readingcurio.CurioSpec",
            hostFqcn = "io.legado.app.core.host.readingcurio.ReadingcurioHost",
            statsFqcn = "io.legado.app.core.host.readingcurio.ReadingcurioStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdawn",
            domain = "misc",
            displayName = "Readingdawn",
            modelFqcn = "io.legado.app.core.host.readingdawn.DawnSpec",
            hostFqcn = "io.legado.app.core.host.readingdawn.ReadingdawnHost",
            statsFqcn = "io.legado.app.core.host.readingdawn.ReadingdawnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdiaeta",
            domain = "misc",
            displayName = "Readingdiaeta",
            modelFqcn = "io.legado.app.core.host.readingdiaeta.DiaetaSpec",
            hostFqcn = "io.legado.app.core.host.readingdiaeta.ReadingdiaetaHost",
            statsFqcn = "io.legado.app.core.host.readingdiaeta.ReadingdiaetaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdiaeta3",
            domain = "misc",
            displayName = "Reading Diaeta3",
            modelFqcn = "io.legado.app.core.host.readingdiaeta3.Diaeta3Spec",
            hostFqcn = "io.legado.app.core.host.readingdiaeta3.ReadingDiaeta3Host",
            statsFqcn = "io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdiarium",
            domain = "misc",
            displayName = "Readingdiarium",
            modelFqcn = "io.legado.app.core.host.readingdiarium.DiariumSpec",
            hostFqcn = "io.legado.app.core.host.readingdiarium.ReadingdiariumHost",
            statsFqcn = "io.legado.app.core.host.readingdiarium.ReadingdiariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdiplinthius",
            domain = "misc",
            displayName = "Readingdiplinthius",
            modelFqcn = "io.legado.app.core.host.readingdiplinthius.DiplinthiusSpec",
            hostFqcn = "io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusHost",
            statsFqcn = "io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdiplois",
            domain = "misc",
            displayName = "Readingdiplois",
            modelFqcn = "io.legado.app.core.host.readingdiplois.DiploisSpec",
            hostFqcn = "io.legado.app.core.host.readingdiplois.ReadingdiploisHost",
            statsFqcn = "io.legado.app.core.host.readingdiplois.ReadingdiploisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdormitorium",
            domain = "misc",
            displayName = "Readingdormitorium",
            modelFqcn = "io.legado.app.core.host.readingdormitorium.DormitoriumSpec",
            hostFqcn = "io.legado.app.core.host.readingdormitorium.ReadingdormitoriumHost",
            statsFqcn = "io.legado.app.core.host.readingdormitorium.ReadingdormitoriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingdusk",
            domain = "misc",
            displayName = "Readingdusk",
            modelFqcn = "io.legado.app.core.host.readingdusk.DuskSpec",
            hostFqcn = "io.legado.app.core.host.readingdusk.ReadingduskHost",
            statsFqcn = "io.legado.app.core.host.readingdusk.ReadingduskStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingephebeum",
            domain = "misc",
            displayName = "Readingephebeum",
            modelFqcn = "io.legado.app.core.host.readingephebeum.EphebeumSpec",
            hostFqcn = "io.legado.app.core.host.readingephebeum.ReadingephebeumHost",
            statsFqcn = "io.legado.app.core.host.readingephebeum.ReadingephebeumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingexedra",
            domain = "misc",
            displayName = "Readingexedra",
            modelFqcn = "io.legado.app.core.host.readingexedra.ExedraSpec",
            hostFqcn = "io.legado.app.core.host.readingexedra.ReadingexedraHost",
            statsFqcn = "io.legado.app.core.host.readingexedra.ReadingexedraStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingexhedra",
            domain = "misc",
            displayName = "Readingexhedra",
            modelFqcn = "io.legado.app.core.host.readingexhedra.ExhedraSpec",
            hostFqcn = "io.legado.app.core.host.readingexhedra.ReadingexhedraHost",
            statsFqcn = "io.legado.app.core.host.readingexhedra.ReadingexhedraStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingfauces",
            domain = "misc",
            displayName = "Readingfauces",
            modelFqcn = "io.legado.app.core.host.readingfauces.FaucesSpec",
            hostFqcn = "io.legado.app.core.host.readingfauces.ReadingfaucesHost",
            statsFqcn = "io.legado.app.core.host.readingfauces.ReadingfaucesStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingfold",
            domain = "misc",
            displayName = "Readingfold",
            modelFqcn = "io.legado.app.core.host.readingfold.FoldSpec",
            hostFqcn = "io.legado.app.core.host.readingfold.ReadingfoldHost",
            statsFqcn = "io.legado.app.core.host.readingfold.ReadingfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingfontwizard",
            domain = "misc",
            displayName = "Reading Font Wizard",
            modelFqcn = "io.legado.app.core.host.readingfontwizard.WizardStep",
            hostFqcn = "io.legado.app.core.host.readingfontwizard.ReadingFontWizardHost",
            statsFqcn = "io.legado.app.core.host.readingfontwizard.ReadingFontWizardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggable",
            domain = "misc",
            displayName = "Readinggable",
            modelFqcn = "io.legado.app.core.host.readinggable.GableSpec",
            hostFqcn = "io.legado.app.core.host.readinggable.ReadinggableHost",
            statsFqcn = "io.legado.app.core.host.readinggable.ReadinggableStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggallery",
            domain = "misc",
            displayName = "Readinggallery",
            modelFqcn = "io.legado.app.core.host.readinggallery.GallerySpec",
            hostFqcn = "io.legado.app.core.host.readinggallery.ReadinggalleryHost",
            statsFqcn = "io.legado.app.core.host.readinggallery.ReadinggalleryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggarderobe",
            domain = "misc",
            displayName = "Readinggarderobe",
            modelFqcn = "io.legado.app.core.host.readinggarderobe.GarderobeSpec",
            hostFqcn = "io.legado.app.core.host.readinggarderobe.ReadinggarderobeHost",
            statsFqcn = "io.legado.app.core.host.readinggarderobe.ReadinggarderobeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggarth",
            domain = "misc",
            displayName = "Readinggarth",
            modelFqcn = "io.legado.app.core.host.readinggarth.GarthSpec",
            hostFqcn = "io.legado.app.core.host.readinggarth.ReadinggarthHost",
            statsFqcn = "io.legado.app.core.host.readinggarth.ReadinggarthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggazebo",
            domain = "misc",
            displayName = "Readinggazebo",
            modelFqcn = "io.legado.app.core.host.readinggazebo.GazeboSpec",
            hostFqcn = "io.legado.app.core.host.readinggazebo.ReadinggazeboHost",
            statsFqcn = "io.legado.app.core.host.readinggazebo.ReadinggazeboStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggazophylacium",
            domain = "misc",
            displayName = "Readinggazophylacium",
            modelFqcn = "io.legado.app.core.host.readinggazophylacium.GazophylaciumSpec",
            hostFqcn = "io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumHost",
            statsFqcn = "io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggazophylacium2",
            domain = "misc",
            displayName = "Reading Gazophylacium2",
            modelFqcn = "io.legado.app.core.host.readinggazophylacium2.Gazophylacium2Spec",
            hostFqcn = "io.legado.app.core.host.readinggazophylacium2.ReadingGazophylacium2Host",
            statsFqcn = "io.legado.app.core.host.readinggazophylacium2.ReadingGazophylacium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingglebe",
            domain = "misc",
            displayName = "Readingglebe",
            modelFqcn = "io.legado.app.core.host.readingglebe.GlebeSpec",
            hostFqcn = "io.legado.app.core.host.readingglebe.ReadingglebeHost",
            statsFqcn = "io.legado.app.core.host.readingglebe.ReadingglebeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinggoal",
            domain = "misc",
            displayName = "Reading Goal",
            modelFqcn = "io.legado.app.core.host.readinggoal.GoalTarget",
            hostFqcn = "io.legado.app.core.host.readinggoal.ReadingGoalHost",
            statsFqcn = "io.legado.app.core.host.readinggoal.ReadingGoalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingherbarium",
            domain = "misc",
            displayName = "Readingherbarium",
            modelFqcn = "io.legado.app.core.host.readingherbarium.HerbariumSpec",
            hostFqcn = "io.legado.app.core.host.readingherbarium.ReadingherbariumHost",
            statsFqcn = "io.legado.app.core.host.readingherbarium.ReadingherbariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinghorreum",
            domain = "misc",
            displayName = "Readinghorreum",
            modelFqcn = "io.legado.app.core.host.readinghorreum.HorreumSpec",
            hostFqcn = "io.legado.app.core.host.readinghorreum.ReadinghorreumHost",
            statsFqcn = "io.legado.app.core.host.readinghorreum.ReadinghorreumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinghourglass",
            domain = "misc",
            displayName = "Readinghourglass",
            modelFqcn = "io.legado.app.core.host.readinghourglass.HourglassSpec",
            hostFqcn = "io.legado.app.core.host.readinghourglass.ReadinghourglassHost",
            statsFqcn = "io.legado.app.core.host.readinghourglass.ReadinghourglassStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinghud",
            domain = "misc",
            displayName = "Reading Hud",
            modelFqcn = "io.legado.app.core.host.readinghud.HudInfo",
            hostFqcn = "io.legado.app.core.host.readinghud.ReadingHudHost",
            statsFqcn = "io.legado.app.core.host.readinghud.ReadingHudStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingimpluvium",
            domain = "misc",
            displayName = "Readingimpluvium",
            modelFqcn = "io.legado.app.core.host.readingimpluvium.ImpluviumSpec",
            hostFqcn = "io.legado.app.core.host.readingimpluvium.ReadingimpluviumHost",
            statsFqcn = "io.legado.app.core.host.readingimpluvium.ReadingimpluviumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinginfirmary",
            domain = "infirmary",
            displayName = "Readinginfirmary",
            modelFqcn = "io.legado.app.core.host.readinginfirmary.InfirmarySpec",
            hostFqcn = "io.legado.app.core.host.readinginfirmary.ReadinginfirmaryHost",
            statsFqcn = "io.legado.app.core.host.readinginfirmary.ReadinginfirmaryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglaconicum",
            domain = "misc",
            displayName = "Readinglaconicum",
            modelFqcn = "io.legado.app.core.host.readinglaconicum.LaconicumSpec",
            hostFqcn = "io.legado.app.core.host.readinglaconicum.ReadinglaconicumHost",
            statsFqcn = "io.legado.app.core.host.readinglaconicum.ReadinglaconicumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglantern",
            domain = "misc",
            displayName = "Readinglantern",
            modelFqcn = "io.legado.app.core.host.readinglantern.LanternSpec",
            hostFqcn = "io.legado.app.core.host.readinglantern.ReadinglanternHost",
            statsFqcn = "io.legado.app.core.host.readinglantern.ReadinglanternStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglavabo",
            domain = "misc",
            displayName = "Readinglavabo",
            modelFqcn = "io.legado.app.core.host.readinglavabo.LavaboSpec",
            hostFqcn = "io.legado.app.core.host.readinglavabo.ReadinglavaboHost",
            statsFqcn = "io.legado.app.core.host.readinglavabo.ReadinglavaboStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingleaflet",
            domain = "misc",
            displayName = "Readingleaflet",
            modelFqcn = "io.legado.app.core.host.readingleaflet.LeafStyle",
            hostFqcn = "io.legado.app.core.host.readingleaflet.ReadingleafletHost",
            statsFqcn = "io.legado.app.core.host.readingleaflet.ReadingleafletStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglectern",
            domain = "misc",
            displayName = "Readinglectern",
            modelFqcn = "io.legado.app.core.host.readinglectern.LecternSpec",
            hostFqcn = "io.legado.app.core.host.readinglectern.ReadinglecternHost",
            statsFqcn = "io.legado.app.core.host.readinglectern.ReadinglecternStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingledge",
            domain = "misc",
            displayName = "Readingledge",
            modelFqcn = "io.legado.app.core.host.readingledge.LedgeSpec",
            hostFqcn = "io.legado.app.core.host.readingledge.ReadingledgeHost",
            statsFqcn = "io.legado.app.core.host.readingledge.ReadingledgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglibrarium",
            domain = "misc",
            displayName = "Librarium",
            modelFqcn = "io.legado.app.core.host.readinglibrarium.LibrariumStage",
            hostFqcn = "io.legado.app.core.host.readinglibrarium.LibrariumHost",
            statsFqcn = "io.legado.app.core.host.readinglibrarium.LibrariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglibrarium3",
            domain = "misc",
            displayName = "Reading Librarium3",
            modelFqcn = "io.legado.app.core.host.readinglibrarium3.Librarium3Spec",
            hostFqcn = "io.legado.app.core.host.readinglibrarium3.ReadingLibrarium3Host",
            statsFqcn = "io.legado.app.core.host.readinglibrarium3.ReadingLibrarium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglintel",
            domain = "misc",
            displayName = "Readinglintel",
            modelFqcn = "io.legado.app.core.host.readinglintel.LintelSpec",
            hostFqcn = "io.legado.app.core.host.readinglintel.ReadinglintelHost",
            statsFqcn = "io.legado.app.core.host.readinglintel.ReadinglintelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readinglocutory",
            domain = "misc",
            displayName = "Readinglocutory",
            modelFqcn = "io.legado.app.core.host.readinglocutory.LocutorySpec",
            hostFqcn = "io.legado.app.core.host.readinglocutory.ReadinglocutoryHost",
            statsFqcn = "io.legado.app.core.host.readinglocutory.ReadinglocutoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingloft",
            domain = "misc",
            displayName = "Readingloft",
            modelFqcn = "io.legado.app.core.host.readingloft.LoftSpec",
            hostFqcn = "io.legado.app.core.host.readingloft.ReadingloftHost",
            statsFqcn = "io.legado.app.core.host.readingloft.ReadingloftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingloggia",
            domain = "misc",
            displayName = "Readingloggia",
            modelFqcn = "io.legado.app.core.host.readingloggia.LoggiaSpec",
            hostFqcn = "io.legado.app.core.host.readingloggia.ReadingloggiaHost",
            statsFqcn = "io.legado.app.core.host.readingloggia.ReadingloggiaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingloggia2",
            domain = "misc",
            displayName = "Readingloggia2",
            modelFqcn = "io.legado.app.core.host.readingloggia2.Loggia2Spec",
            hostFqcn = "io.legado.app.core.host.readingloggia2.Readingloggia2Host",
            statsFqcn = "io.legado.app.core.host.readingloggia2.Readingloggia2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmeridian",
            domain = "misc",
            displayName = "Readingmeridian",
            modelFqcn = "io.legado.app.core.host.readingmeridian.MeridianSpec",
            hostFqcn = "io.legado.app.core.host.readingmeridian.ReadingmeridianHost",
            statsFqcn = "io.legado.app.core.host.readingmeridian.ReadingmeridianStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmews",
            domain = "misc",
            displayName = "Readingmews",
            modelFqcn = "io.legado.app.core.host.readingmews.MewsSpec",
            hostFqcn = "io.legado.app.core.host.readingmews.ReadingmewsHost",
            statsFqcn = "io.legado.app.core.host.readingmews.ReadingmewsStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmirror",
            domain = "misc",
            displayName = "Readingmirror",
            modelFqcn = "io.legado.app.core.host.readingmirror.MirrorSpec",
            hostFqcn = "io.legado.app.core.host.readingmirror.ReadingmirrorHost",
            statsFqcn = "io.legado.app.core.host.readingmirror.ReadingmirrorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmisericord",
            domain = "cord",
            displayName = "Readingmisericord",
            modelFqcn = "io.legado.app.core.host.readingmisericord.MisericordSpec",
            hostFqcn = "io.legado.app.core.host.readingmisericord.ReadingmisericordHost",
            statsFqcn = "io.legado.app.core.host.readingmisericord.ReadingmisericordStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmodius",
            domain = "misc",
            displayName = "Readingmodius",
            modelFqcn = "io.legado.app.core.host.readingmodius.ModiusSpec",
            hostFqcn = "io.legado.app.core.host.readingmodius.ReadingmodiusHost",
            statsFqcn = "io.legado.app.core.host.readingmodius.ReadingmodiusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingmuniment",
            domain = "misc",
            displayName = "Readingmuniment",
            modelFqcn = "io.legado.app.core.host.readingmuniment.MunimentSpec",
            hostFqcn = "io.legado.app.core.host.readingmuniment.ReadingmunimentHost",
            statsFqcn = "io.legado.app.core.host.readingmuniment.ReadingmunimentStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingnarthex",
            domain = "misc",
            displayName = "Readingnarthex",
            modelFqcn = "io.legado.app.core.host.readingnarthex.NarthexSpec",
            hostFqcn = "io.legado.app.core.host.readingnarthex.ReadingnarthexHost",
            statsFqcn = "io.legado.app.core.host.readingnarthex.ReadingnarthexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingnook",
            domain = "misc",
            displayName = "Readingnook",
            modelFqcn = "io.legado.app.core.host.readingnook.NookSpec",
            hostFqcn = "io.legado.app.core.host.readingnook.ReadingnookHost",
            statsFqcn = "io.legado.app.core.host.readingnook.ReadingnookStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingodeon",
            domain = "misc",
            displayName = "Readingodeon",
            modelFqcn = "io.legado.app.core.host.readingodeon.OdeonSpec",
            hostFqcn = "io.legado.app.core.host.readingodeon.ReadingodeonHost",
            statsFqcn = "io.legado.app.core.host.readingodeon.ReadingodeonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingorangery",
            domain = "misc",
            displayName = "Readingorangery",
            modelFqcn = "io.legado.app.core.host.readingorangery.OrangerySpec",
            hostFqcn = "io.legado.app.core.host.readingorangery.ReadingorangeryHost",
            statsFqcn = "io.legado.app.core.host.readingorangery.ReadingorangeryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingoratory",
            domain = "misc",
            displayName = "Readingoratory",
            modelFqcn = "io.legado.app.core.host.readingoratory.OratorySpec",
            hostFqcn = "io.legado.app.core.host.readingoratory.ReadingoratoryHost",
            statsFqcn = "io.legado.app.core.host.readingoratory.ReadingoratoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingoriel",
            domain = "misc",
            displayName = "Readingoriel",
            modelFqcn = "io.legado.app.core.host.readingoriel.OrielSpec",
            hostFqcn = "io.legado.app.core.host.readingoriel.ReadingorielHost",
            statsFqcn = "io.legado.app.core.host.readingoriel.ReadingorielStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpalaestra",
            domain = "misc",
            displayName = "Readingpalaestra",
            modelFqcn = "io.legado.app.core.host.readingpalaestra.PalaestraSpec",
            hostFqcn = "io.legado.app.core.host.readingpalaestra.ReadingpalaestraHost",
            statsFqcn = "io.legado.app.core.host.readingpalaestra.ReadingpalaestraStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpantheon",
            domain = "misc",
            displayName = "Readingpantheon",
            modelFqcn = "io.legado.app.core.host.readingpantheon.PantheonSpec",
            hostFqcn = "io.legado.app.core.host.readingpantheon.ReadingpantheonHost",
            statsFqcn = "io.legado.app.core.host.readingpantheon.ReadingpantheonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingparlor",
            domain = "misc",
            displayName = "Readingparlor",
            modelFqcn = "io.legado.app.core.host.readingparlor.ParlorSpec",
            hostFqcn = "io.legado.app.core.host.readingparlor.ReadingparlorHost",
            statsFqcn = "io.legado.app.core.host.readingparlor.ReadingparlorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingparlour",
            domain = "misc",
            displayName = "Readingparlour",
            modelFqcn = "io.legado.app.core.host.readingparlour.ParlourSpec",
            hostFqcn = "io.legado.app.core.host.readingparlour.ReadingparlourHost",
            statsFqcn = "io.legado.app.core.host.readingparlour.ReadingparlourStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpavement",
            domain = "misc",
            displayName = "Readingpavement",
            modelFqcn = "io.legado.app.core.host.readingpavement.PavementSpec",
            hostFqcn = "io.legado.app.core.host.readingpavement.ReadingpavementHost",
            statsFqcn = "io.legado.app.core.host.readingpavement.ReadingpavementStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpavilion",
            domain = "misc",
            displayName = "Readingpavilion",
            modelFqcn = "io.legado.app.core.host.readingpavilion.PavilionSpec",
            hostFqcn = "io.legado.app.core.host.readingpavilion.ReadingpavilionHost",
            statsFqcn = "io.legado.app.core.host.readingpavilion.ReadingpavilionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpergola",
            domain = "misc",
            displayName = "Readingpergola",
            modelFqcn = "io.legado.app.core.host.readingpergola.PergolaSpec",
            hostFqcn = "io.legado.app.core.host.readingpergola.ReadingpergolaHost",
            statsFqcn = "io.legado.app.core.host.readingpergola.ReadingpergolaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpergula",
            domain = "misc",
            displayName = "Readingpergula",
            modelFqcn = "io.legado.app.core.host.readingpergula.PergulaSpec",
            hostFqcn = "io.legado.app.core.host.readingpergula.ReadingpergulaHost",
            statsFqcn = "io.legado.app.core.host.readingpergula.ReadingpergulaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpergula2",
            domain = "misc",
            displayName = "Readingpergula2",
            modelFqcn = "io.legado.app.core.host.readingpergula2.Pergula2Spec",
            hostFqcn = "io.legado.app.core.host.readingpergula2.Readingpergula2Host",
            statsFqcn = "io.legado.app.core.host.readingpergula2.Readingpergula2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingperipteros",
            domain = "misc",
            displayName = "Readingperipteros",
            modelFqcn = "io.legado.app.core.host.readingperipteros.PeripterosSpec",
            hostFqcn = "io.legado.app.core.host.readingperipteros.ReadingperipterosHost",
            statsFqcn = "io.legado.app.core.host.readingperipteros.ReadingperipterosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingperistyle",
            domain = "peristyle",
            displayName = "Readingperistyle",
            modelFqcn = "io.legado.app.core.host.readingperistyle.PeristyleSpec",
            hostFqcn = "io.legado.app.core.host.readingperistyle.ReadingperistyleHost",
            statsFqcn = "io.legado.app.core.host.readingperistyle.ReadingperistyleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingperistyle2",
            domain = "misc",
            displayName = "Readingperistyle2",
            modelFqcn = "io.legado.app.core.host.readingperistyle2.PeristyleSpec",
            hostFqcn = "io.legado.app.core.host.readingperistyle2.Readingperistyle2Host",
            statsFqcn = "io.legado.app.core.host.readingperistyle2.Readingperistyle2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingperistylium",
            domain = "misc",
            displayName = "Readingperistylium",
            modelFqcn = "io.legado.app.core.host.readingperistylium.PeristyliumSpec",
            hostFqcn = "io.legado.app.core.host.readingperistylium.ReadingperistyliumHost",
            statsFqcn = "io.legado.app.core.host.readingperistylium.ReadingperistyliumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingperistylium3",
            domain = "misc",
            displayName = "Readingperistylium3",
            modelFqcn = "io.legado.app.core.host.readingperistylium3.Peristylium3Spec",
            hostFqcn = "io.legado.app.core.host.readingperistylium3.Readingperistylium3Host",
            statsFqcn = "io.legado.app.core.host.readingperistylium3.Readingperistylium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingphrontisterion",
            domain = "misc",
            displayName = "Readingphrontisterion",
            modelFqcn = "io.legado.app.core.host.readingphrontisterion.PhrontisterionSpec",
            hostFqcn = "io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionHost",
            statsFqcn = "io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingphrontisterion2",
            domain = "misc",
            displayName = "Reading Phrontisterion2",
            modelFqcn = "io.legado.app.core.host.readingphrontisterion2.Phrontisterion2Spec",
            hostFqcn = "io.legado.app.core.host.readingphrontisterion2.ReadingPhrontisterion2Host",
            statsFqcn = "io.legado.app.core.host.readingphrontisterion2.ReadingPhrontisterion2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinacotheca",
            domain = "pinacotheca",
            displayName = "Readingpinacotheca",
            modelFqcn = "io.legado.app.core.host.readingpinacotheca.PinacothecaSpec",
            hostFqcn = "io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaHost",
            statsFqcn = "io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinacotheca2",
            domain = "misc",
            displayName = "Readingpinacotheca",
            modelFqcn = "io.legado.app.core.host.readingpinacotheca2.PinacothecaSpec",
            hostFqcn = "io.legado.app.core.host.readingpinacotheca2.ReadingpinacothecaHost",
            statsFqcn = "io.legado.app.core.host.readingpinacotheca2.ReadingpinacothecaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax10",
            domain = "misc",
            displayName = "Slip Accumulate",
            modelFqcn = "io.legado.app.core.host.readingpinax10.SlipAccumulateModel",
            hostFqcn = "io.legado.app.core.host.readingpinax10.SlipAccumulateHost",
            statsFqcn = "io.legado.app.core.host.readingpinax10.SlipAccumulateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax11",
            domain = "misc",
            displayName = "Slip Median",
            modelFqcn = "io.legado.app.core.host.readingpinax11.SlipMedianModel",
            hostFqcn = "io.legado.app.core.host.readingpinax11.SlipMedianHost",
            statsFqcn = "io.legado.app.core.host.readingpinax11.SlipMedianStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax12",
            domain = "misc",
            displayName = "Slip Jitter",
            modelFqcn = "io.legado.app.core.host.readingpinax12.SlipJitterModel",
            hostFqcn = "io.legado.app.core.host.readingpinax12.SlipJitterHost",
            statsFqcn = "io.legado.app.core.host.readingpinax12.SlipJitterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax13",
            domain = "misc",
            displayName = "Slip Bimodal",
            modelFqcn = "io.legado.app.core.host.readingpinax13.SlipBimodalModel",
            hostFqcn = "io.legado.app.core.host.readingpinax13.SlipBimodalHost",
            statsFqcn = "io.legado.app.core.host.readingpinax13.SlipBimodalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax14",
            domain = "misc",
            displayName = "Slip Monotonic",
            modelFqcn = "io.legado.app.core.host.readingpinax14.SlipMonotonicModel",
            hostFqcn = "io.legado.app.core.host.readingpinax14.SlipMonotonicHost",
            statsFqcn = "io.legado.app.core.host.readingpinax14.SlipMonotonicStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax15",
            domain = "misc",
            displayName = "Slip Gap Product",
            modelFqcn = "io.legado.app.core.host.readingpinax15.SlipGapProductModel",
            hostFqcn = "io.legado.app.core.host.readingpinax15.SlipGapProductHost",
            statsFqcn = "io.legado.app.core.host.readingpinax15.SlipGapProductStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax16",
            domain = "misc",
            displayName = "Slip Weighted Window",
            modelFqcn = "io.legado.app.core.host.readingpinax16.SlipWeightedWindowModel",
            hostFqcn = "io.legado.app.core.host.readingpinax16.SlipWeightedWindowHost",
            statsFqcn = "io.legado.app.core.host.readingpinax16.SlipWeightedWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax2",
            domain = "misc",
            displayName = "Readingpinax2",
            modelFqcn = "io.legado.app.core.host.readingpinax2.Pinax2Spec",
            hostFqcn = "io.legado.app.core.host.readingpinax2.Readingpinax2Host",
            statsFqcn = "io.legado.app.core.host.readingpinax2.Readingpinax2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax3",
            domain = "misc",
            displayName = "Pinax",
            modelFqcn = "io.legado.app.core.host.readingpinax3.PinaxModel",
            hostFqcn = "io.legado.app.core.host.readingpinax3.PinaxHost",
            statsFqcn = "io.legado.app.core.host.readingpinax3.PinaxStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax4",
            domain = "misc",
            displayName = "Slip",
            modelFqcn = "io.legado.app.core.host.readingpinax4.SlipModel",
            hostFqcn = "io.legado.app.core.host.readingpinax4.SlipHost",
            statsFqcn = "io.legado.app.core.host.readingpinax4.SlipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax5",
            domain = "misc",
            displayName = "Slip Gap",
            modelFqcn = "io.legado.app.core.host.readingpinax5.SlipGapModel",
            hostFqcn = "io.legado.app.core.host.readingpinax5.SlipGapHost",
            statsFqcn = "io.legado.app.core.host.readingpinax5.SlipGapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax6",
            domain = "misc",
            displayName = "Slip Step",
            modelFqcn = "io.legado.app.core.host.readingpinax6.SlipStepModel",
            hostFqcn = "io.legado.app.core.host.readingpinax6.SlipStepHost",
            statsFqcn = "io.legado.app.core.host.readingpinax6.SlipStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax7",
            domain = "misc",
            displayName = "Slip Margin Window",
            modelFqcn = "io.legado.app.core.host.readingpinax7.SlipMarginWindowModel",
            hostFqcn = "io.legado.app.core.host.readingpinax7.SlipMarginWindowHost",
            statsFqcn = "io.legado.app.core.host.readingpinax7.SlipMarginWindowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax8",
            domain = "misc",
            displayName = "Slip Band Ema",
            modelFqcn = "io.legado.app.core.host.readingpinax8.SlipBandEmaModel",
            hostFqcn = "io.legado.app.core.host.readingpinax8.SlipBandEmaHost",
            statsFqcn = "io.legado.app.core.host.readingpinax8.SlipBandEmaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpinax9",
            domain = "misc",
            displayName = "Slip Gate Stage",
            modelFqcn = "io.legado.app.core.host.readingpinax9.SlipGateStageModel",
            hostFqcn = "io.legado.app.core.host.readingpinax9.SlipGateStageHost",
            statsFqcn = "io.legado.app.core.host.readingpinax9.SlipGateStageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingplatea",
            domain = "misc",
            displayName = "Reading Platea",
            modelFqcn = "io.legado.app.core.host.readingplatea.PlateaSpec",
            hostFqcn = "io.legado.app.core.host.readingplatea.ReadingPlateaHost",
            statsFqcn = "io.legado.app.core.host.readingplatea.ReadingPlateaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingplinth",
            domain = "misc",
            displayName = "Readingplinth",
            modelFqcn = "io.legado.app.core.host.readingplinth.PlinthSpec",
            hostFqcn = "io.legado.app.core.host.readingplinth.ReadingplinthHost",
            statsFqcn = "io.legado.app.core.host.readingplinth.ReadingplinthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpluteum",
            domain = "misc",
            displayName = "Readingpluteum",
            modelFqcn = "io.legado.app.core.host.readingpluteum.PluteumSpec",
            hostFqcn = "io.legado.app.core.host.readingpluteum.ReadingpluteumHost",
            statsFqcn = "io.legado.app.core.host.readingpluteum.ReadingpluteumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingporch",
            domain = "misc",
            displayName = "Readingporch",
            modelFqcn = "io.legado.app.core.host.readingporch.PorchSpec",
            hostFqcn = "io.legado.app.core.host.readingporch.ReadingporchHost",
            statsFqcn = "io.legado.app.core.host.readingporch.ReadingporchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingporticus",
            domain = "misc",
            displayName = "Readingporticus",
            modelFqcn = "io.legado.app.core.host.readingporticus.PorticusSpec",
            hostFqcn = "io.legado.app.core.host.readingporticus.ReadingporticusHost",
            statsFqcn = "io.legado.app.core.host.readingporticus.ReadingporticusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpronaos",
            domain = "misc",
            displayName = "Readingpronaos",
            modelFqcn = "io.legado.app.core.host.readingpronaos.PronaosSpec",
            hostFqcn = "io.legado.app.core.host.readingpronaos.ReadingpronaosHost",
            statsFqcn = "io.legado.app.core.host.readingpronaos.ReadingpronaosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpropylaeum",
            domain = "misc",
            displayName = "Readingpropylaeum",
            modelFqcn = "io.legado.app.core.host.readingpropylaeum.PropylaeumSpec",
            hostFqcn = "io.legado.app.core.host.readingpropylaeum.ReadingpropylaeumHost",
            statsFqcn = "io.legado.app.core.host.readingpropylaeum.ReadingpropylaeumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpulpit",
            domain = "pit",
            displayName = "Readingpulpit",
            modelFqcn = "io.legado.app.core.host.readingpulpit.PulpitSpec",
            hostFqcn = "io.legado.app.core.host.readingpulpit.ReadingpulpitHost",
            statsFqcn = "io.legado.app.core.host.readingpulpit.ReadingpulpitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpulpitum",
            domain = "misc",
            displayName = "Readingpulpitum",
            modelFqcn = "io.legado.app.core.host.readingpulpitum.PulpitumSpec",
            hostFqcn = "io.legado.app.core.host.readingpulpitum.ReadingpulpitumHost",
            statsFqcn = "io.legado.app.core.host.readingpulpitum.ReadingpulpitumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpulpitum3",
            domain = "misc",
            displayName = "Readingpulpitum3",
            modelFqcn = "io.legado.app.core.host.readingpulpitum3.Pulpitum3Spec",
            hostFqcn = "io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Host",
            statsFqcn = "io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingpyx",
            domain = "misc",
            displayName = "Readingpyx",
            modelFqcn = "io.legado.app.core.host.readingpyx.PyxSpec",
            hostFqcn = "io.legado.app.core.host.readingpyx.ReadingpyxHost",
            statsFqcn = "io.legado.app.core.host.readingpyx.ReadingpyxStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingquires",
            domain = "misc",
            displayName = "Readingquires",
            modelFqcn = "io.legado.app.core.host.readingquires.QuiresParagraph",
            hostFqcn = "io.legado.app.core.host.readingquires.ReadingquiresHost",
            statsFqcn = "io.legado.app.core.host.readingquires.ReadingquiresStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingrefectorium",
            domain = "misc",
            displayName = "Readingrefectorium",
            modelFqcn = "io.legado.app.core.host.readingrefectorium.RefectoriumSpec",
            hostFqcn = "io.legado.app.core.host.readingrefectorium.ReadingrefectoriumHost",
            statsFqcn = "io.legado.app.core.host.readingrefectorium.ReadingrefectoriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingrefectory",
            domain = "misc",
            displayName = "Readingrefectory",
            modelFqcn = "io.legado.app.core.host.readingrefectory.RefectorySpec",
            hostFqcn = "io.legado.app.core.host.readingrefectory.ReadingrefectoryHost",
            statsFqcn = "io.legado.app.core.host.readingrefectory.ReadingrefectoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingribbon",
            domain = "misc",
            displayName = "Readingribbon",
            modelFqcn = "io.legado.app.core.host.readingribbon.RibbonSpec",
            hostFqcn = "io.legado.app.core.host.readingribbon.ReadingribbonHost",
            statsFqcn = "io.legado.app.core.host.readingribbon.ReadingribbonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscalae2",
            domain = "misc",
            displayName = "Readingscalae2",
            modelFqcn = "io.legado.app.core.host.readingscalae2.Scalae2Spec",
            hostFqcn = "io.legado.app.core.host.readingscalae2.Readingscalae2Host",
            statsFqcn = "io.legado.app.core.host.readingscalae2.Readingscalae2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingschola",
            domain = "misc",
            displayName = "Readingschola",
            modelFqcn = "io.legado.app.core.host.readingschola.ScholaSpec",
            hostFqcn = "io.legado.app.core.host.readingschola.ReadingscholaHost",
            statsFqcn = "io.legado.app.core.host.readingschola.ReadingscholaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscriniolum",
            domain = "misc",
            displayName = "Readingscriniolum",
            modelFqcn = "io.legado.app.core.host.readingscriniolum.ScriniolumSpec",
            hostFqcn = "io.legado.app.core.host.readingscriniolum.ReadingscriniolumHost",
            statsFqcn = "io.legado.app.core.host.readingscriniolum.ReadingscriniolumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscrinium",
            domain = "scrinium",
            displayName = "Readingscrinium",
            modelFqcn = "io.legado.app.core.host.readingscrinium.ScriniumSpec",
            hostFqcn = "io.legado.app.core.host.readingscrinium.ReadingscriniumHost",
            statsFqcn = "io.legado.app.core.host.readingscrinium.ReadingscriniumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscrinium2",
            domain = "misc",
            displayName = "Readingscrinium2",
            modelFqcn = "io.legado.app.core.host.readingscrinium2.ScriniumSpec",
            hostFqcn = "io.legado.app.core.host.readingscrinium2.Readingscrinium2Host",
            statsFqcn = "io.legado.app.core.host.readingscrinium2.Readingscrinium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscriptorium",
            domain = "scriptorium",
            displayName = "Readingscriptorium",
            modelFqcn = "io.legado.app.core.host.readingscriptorium.ScriptoriumSpec",
            hostFqcn = "io.legado.app.core.host.readingscriptorium.ReadingscriptoriumHost",
            statsFqcn = "io.legado.app.core.host.readingscriptorium.ReadingscriptoriumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscriptorium2",
            domain = "misc",
            displayName = "Readingscriptorium2",
            modelFqcn = "io.legado.app.core.host.readingscriptorium2.Scriptorium2Spec",
            hostFqcn = "io.legado.app.core.host.readingscriptorium2.Readingscriptorium2Host",
            statsFqcn = "io.legado.app.core.host.readingscriptorium2.Readingscriptorium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingscriptorium3",
            domain = "misc",
            displayName = "Reading Scriptorium3",
            modelFqcn = "io.legado.app.core.host.readingscriptorium3.Scriptorium3Spec",
            hostFqcn = "io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Host",
            statsFqcn = "io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingsession",
            domain = "misc",
            displayName = "Reading Session",
            modelFqcn = "io.legado.app.core.host.readingsession.SessionState",
            hostFqcn = "io.legado.app.core.host.readingsession.ReadingSessionHost",
            statsFqcn = "io.legado.app.core.host.readingsession.ReadingSessionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingshadow",
            domain = "misc",
            displayName = "Readingshadow",
            modelFqcn = "io.legado.app.core.host.readingshadow.ShadowSpec",
            hostFqcn = "io.legado.app.core.host.readingshadow.ReadingshadowHost",
            statsFqcn = "io.legado.app.core.host.readingshadow.ReadingshadowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingsignature",
            domain = "misc",
            displayName = "Readingsignature",
            modelFqcn = "io.legado.app.core.host.readingsignature.PageMark",
            hostFqcn = "io.legado.app.core.host.readingsignature.ReadingsignatureHost",
            statsFqcn = "io.legado.app.core.host.readingsignature.ReadingsignatureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingsolarium",
            domain = "solarium",
            displayName = "Readingsolarium",
            modelFqcn = "io.legado.app.core.host.readingsolarium.SolariumSpec",
            hostFqcn = "io.legado.app.core.host.readingsolarium.ReadingsolariumHost",
            statsFqcn = "io.legado.app.core.host.readingsolarium.ReadingsolariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingspeed",
            domain = "misc",
            displayName = "Reading Speed",
            modelFqcn = "io.legado.app.core.host.readingspeed.SpeedSample",
            hostFqcn = "io.legado.app.core.host.readingspeed.ReadingSpeedHost",
            statsFqcn = "io.legado.app.core.host.readingspeed.ReadingSpeedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingsprint",
            domain = "misc",
            displayName = "Reading Sprint",
            modelFqcn = "io.legado.app.core.host.readingsprint.SprintGoal",
            hostFqcn = "io.legado.app.core.host.readingsprint.ReadingSprintHost",
            statsFqcn = "io.legado.app.core.host.readingsprint.ReadingSprintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingstair",
            domain = "misc",
            displayName = "Readingstair",
            modelFqcn = "io.legado.app.core.host.readingstair.StairSpec",
            hostFqcn = "io.legado.app.core.host.readingstair.ReadingstairHost",
            statsFqcn = "io.legado.app.core.host.readingstair.ReadingstairStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingstatschart",
            domain = "chart",
            displayName = "Reading Stats Chart",
            modelFqcn = "io.legado.app.core.host.readingstatschart.RangeKind",
            hostFqcn = "io.legado.app.core.host.readingstatschart.ReadingStatsChartHost",
            statsFqcn = "io.legado.app.core.host.readingstatschart.ReadingStatsChartStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingstele",
            domain = "misc",
            displayName = "Readingstele",
            modelFqcn = "io.legado.app.core.host.readingstele.SteleSpec",
            hostFqcn = "io.legado.app.core.host.readingstele.ReadingsteleHost",
            statsFqcn = "io.legado.app.core.host.readingstele.ReadingsteleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingstoa",
            domain = "misc",
            displayName = "Readingstoa",
            modelFqcn = "io.legado.app.core.host.readingstoa.StoaSpec",
            hostFqcn = "io.legado.app.core.host.readingstoa.ReadingstoaHost",
            statsFqcn = "io.legado.app.core.host.readingstoa.ReadingstoaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingstudy",
            domain = "misc",
            displayName = "Readingstudy",
            modelFqcn = "io.legado.app.core.host.readingstudy.StudySpec",
            hostFqcn = "io.legado.app.core.host.readingstudy.ReadingstudyHost",
            statsFqcn = "io.legado.app.core.host.readingstudy.ReadingstudyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtaberna",
            domain = "misc",
            displayName = "Readingtaberna",
            modelFqcn = "io.legado.app.core.host.readingtaberna.TabernaSpec",
            hostFqcn = "io.legado.app.core.host.readingtaberna.ReadingtabernaHost",
            statsFqcn = "io.legado.app.core.host.readingtaberna.ReadingtabernaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtablinum",
            domain = "tablinum",
            displayName = "Readingtablinum",
            modelFqcn = "io.legado.app.core.host.readingtablinum.TablinumSpec",
            hostFqcn = "io.legado.app.core.host.readingtablinum.ReadingtablinumHost",
            statsFqcn = "io.legado.app.core.host.readingtablinum.ReadingtablinumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtablinum2",
            domain = "misc",
            displayName = "Readingtablinum2",
            modelFqcn = "io.legado.app.core.host.readingtablinum2.TablinumSpec",
            hostFqcn = "io.legado.app.core.host.readingtablinum2.Readingtablinum2Host",
            statsFqcn = "io.legado.app.core.host.readingtablinum2.Readingtablinum2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtabularium",
            domain = "misc",
            displayName = "Readingtabularium",
            modelFqcn = "io.legado.app.core.host.readingtabularium.TabulariumSpec",
            hostFqcn = "io.legado.app.core.host.readingtabularium.ReadingtabulariumHost",
            statsFqcn = "io.legado.app.core.host.readingtabularium.ReadingtabulariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtabularium3",
            domain = "misc",
            displayName = "Reading Tabularium3",
            modelFqcn = "io.legado.app.core.host.readingtabularium3.Tabularium3Spec",
            hostFqcn = "io.legado.app.core.host.readingtabularium3.ReadingTabularium3Host",
            statsFqcn = "io.legado.app.core.host.readingtabularium3.Readingtabularium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingterrace",
            domain = "misc",
            displayName = "Readingterrace",
            modelFqcn = "io.legado.app.core.host.readingterrace.TerraceSpec",
            hostFqcn = "io.legado.app.core.host.readingterrace.ReadingterraceHost",
            statsFqcn = "io.legado.app.core.host.readingterrace.ReadingterraceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtheme",
            domain = "misc",
            displayName = "Reading Theme",
            modelFqcn = "io.legado.app.core.host.readingtheme.ReadingThemeModel",
            hostFqcn = "io.legado.app.core.host.readingtheme.ReadingThemeHost",
            statsFqcn = "io.legado.app.core.host.readingtheme.ReadingThemeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingthermae",
            domain = "misc",
            displayName = "Readingthermae",
            modelFqcn = "io.legado.app.core.host.readingthermae.ThermaeStage",
            hostFqcn = "io.legado.app.core.host.readingthermae.ReadingthermaeHost",
            statsFqcn = "io.legado.app.core.host.readingthermae.ReadingthermaeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingthermae2",
            domain = "misc",
            displayName = "Reading Thermae2",
            modelFqcn = "io.legado.app.core.host.readingthermae2.Thermae2Spec",
            hostFqcn = "io.legado.app.core.host.readingthermae2.ReadingThermae2Host",
            statsFqcn = "io.legado.app.core.host.readingthermae2.ReadingThermae2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingthermopolium",
            domain = "misc",
            displayName = "Readingthermopolium",
            modelFqcn = "io.legado.app.core.host.readingthermopolium.ThermopoliumSpec",
            hostFqcn = "io.legado.app.core.host.readingthermopolium.ReadingthermopoliumHost",
            statsFqcn = "io.legado.app.core.host.readingthermopolium.ReadingthermopoliumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtholos",
            domain = "misc",
            displayName = "Readingtholos",
            modelFqcn = "io.legado.app.core.host.readingtholos.TholosSpec",
            hostFqcn = "io.legado.app.core.host.readingtholos.ReadingtholosHost",
            statsFqcn = "io.legado.app.core.host.readingtholos.ReadingtholosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtimer",
            domain = "misc",
            displayName = "Reading Timer",
            modelFqcn = "io.legado.app.core.host.readingtimer.TimerState",
            hostFqcn = "io.legado.app.core.host.readingtimer.ReadingTimerHost",
            statsFqcn = "io.legado.app.core.host.readingtimer.ReadingTimerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtransom",
            domain = "misc",
            displayName = "Readingtransom",
            modelFqcn = "io.legado.app.core.host.readingtransom.TransomSpec",
            hostFqcn = "io.legado.app.core.host.readingtransom.ReadingtransomHost",
            statsFqcn = "io.legado.app.core.host.readingtransom.ReadingtransomStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingtriclinium",
            domain = "misc",
            displayName = "Readingtriclinium",
            modelFqcn = "io.legado.app.core.host.readingtriclinium.TricliniumSpec",
            hostFqcn = "io.legado.app.core.host.readingtriclinium.ReadingtricliniumHost",
            statsFqcn = "io.legado.app.core.host.readingtriclinium.ReadingtricliniumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingveranda",
            domain = "veranda",
            displayName = "Readingveranda",
            modelFqcn = "io.legado.app.core.host.readingveranda.VerandaSpec",
            hostFqcn = "io.legado.app.core.host.readingveranda.ReadingverandaHost",
            statsFqcn = "io.legado.app.core.host.readingveranda.ReadingverandaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingverge",
            domain = "misc",
            displayName = "Readingverge",
            modelFqcn = "io.legado.app.core.host.readingverge.VergeSpec",
            hostFqcn = "io.legado.app.core.host.readingverge.ReadingvergeHost",
            statsFqcn = "io.legado.app.core.host.readingverge.ReadingvergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestiarium",
            domain = "misc",
            displayName = "Readingvestiarium",
            modelFqcn = "io.legado.app.core.host.readingvestiarium.VestiariumSpec",
            hostFqcn = "io.legado.app.core.host.readingvestiarium.ReadingvestiariumHost",
            statsFqcn = "io.legado.app.core.host.readingvestiarium.ReadingvestiariumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestiarium2",
            domain = "misc",
            displayName = "Reading Vestiarium2",
            modelFqcn = "io.legado.app.core.host.readingvestiarium2.Vestiarium2Spec",
            hostFqcn = "io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Host",
            statsFqcn = "io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestibule",
            domain = "misc",
            displayName = "Readingvestibule",
            modelFqcn = "io.legado.app.core.host.readingvestibule.VestibuleSpec",
            hostFqcn = "io.legado.app.core.host.readingvestibule.ReadingvestibuleHost",
            statsFqcn = "io.legado.app.core.host.readingvestibule.ReadingvestibuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestibulum",
            domain = "misc",
            displayName = "Readingvestibulum",
            modelFqcn = "io.legado.app.core.host.readingvestibulum.VestibulumSpec",
            hostFqcn = "io.legado.app.core.host.readingvestibulum.ReadingvestibulumHost",
            statsFqcn = "io.legado.app.core.host.readingvestibulum.ReadingvestibulumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestibulum2",
            domain = "misc",
            displayName = "Readingvestibulum2",
            modelFqcn = "io.legado.app.core.host.readingvestibulum2.Vestibulum2Spec",
            hostFqcn = "io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Host",
            statsFqcn = "io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingvestry",
            domain = "misc",
            displayName = "Readingvestry",
            modelFqcn = "io.legado.app.core.host.readingvestry.VestrySpec",
            hostFqcn = "io.legado.app.core.host.readingvestry.ReadingvestryHost",
            statsFqcn = "io.legado.app.core.host.readingvestry.ReadingvestryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingxystus",
            domain = "misc",
            displayName = "Readingxystus",
            modelFqcn = "io.legado.app.core.host.readingxystus.XystusSpec",
            hostFqcn = "io.legado.app.core.host.readingxystus.ReadingxystusHost",
            statsFqcn = "io.legado.app.core.host.readingxystus.ReadingxystusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readingxystus3",
            domain = "misc",
            displayName = "Reading Xystus3",
            modelFqcn = "io.legado.app.core.host.readingxystus3.Xystus3Spec",
            hostFqcn = "io.legado.app.core.host.readingxystus3.ReadingXystus3Host",
            statsFqcn = "io.legado.app.core.host.readingxystus3.Readingxystus3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readpos",
            domain = "misc",
            displayName = "Read Pos",
            modelFqcn = "io.legado.app.core.host.readpos.PosState",
            hostFqcn = "io.legado.app.core.host.readpos.ReadPosHost",
            statsFqcn = "io.legado.app.core.host.readpos.ReadPosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readprogress",
            domain = "misc",
            displayName = "Read Progress",
            modelFqcn = "io.legado.app.core.host.readprogress.VolumePlan",
            hostFqcn = "io.legado.app.core.host.readprogress.ReadProgressHost",
            statsFqcn = "io.legado.app.core.host.readprogress.ReadProgressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readrestore",
            domain = "misc",
            displayName = "Read Restore",
            modelFqcn = "io.legado.app.core.host.readrestore.Snapshot",
            hostFqcn = "io.legado.app.core.host.readrestore.ReadRestoreHost",
            statsFqcn = "io.legado.app.core.host.readrestore.ReadRestoreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readseal",
            domain = "seal",
            displayName = "Readseal",
            modelFqcn = "io.legado.app.core.host.readseal.SealDot",
            hostFqcn = "io.legado.app.core.host.readseal.ReadsealHost",
            statsFqcn = "io.legado.app.core.host.readseal.ReadsealStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readstats",
            domain = "misc",
            displayName = "readstats",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.readtimer",
            domain = "misc",
            displayName = "Read Timer",
            modelFqcn = "io.legado.app.core.host.readtimer.ReadTimerBounds",
            hostFqcn = "io.legado.app.core.host.readtimer.ReadTimerHost",
            statsFqcn = "io.legado.app.core.host.readtimer.ReadTimerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.recycle2",
            domain = "misc",
            displayName = "recycle2",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = "io.legado.app.core.host.recycle2.RecycleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.redpasteweight",
            domain = "weight",
            displayName = "Redpaste Weight",
            modelFqcn = "io.legado.app.core.host.redpasteweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.redpasteweight.RedpasteWeightHost",
            statsFqcn = "io.legado.app.core.host.redpasteweight.RedpasteWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reedbundleblank",
            domain = "blank",
            displayName = "Reedbundle Blank",
            modelFqcn = "io.legado.app.core.host.reedbundleblank.ReedbundleBlankConst",
            hostFqcn = "io.legado.app.core.host.reedbundleblank.ReedbundleBlankHost",
            statsFqcn = "io.legado.app.core.host.reedbundleblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reedmouthblank",
            domain = "blank",
            displayName = "Reedmouth Blank",
            modelFqcn = "io.legado.app.core.host.reedmouthblank.ReedmouthBlankStatus",
            hostFqcn = "io.legado.app.core.host.reedmouthblank.ReedmouthBlankHost",
            statsFqcn = "io.legado.app.core.host.reedmouthblank.ReedmouthBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reflectblank",
            domain = "blank",
            displayName = "Blank Guard",
            modelFqcn = "io.legado.app.core.host.reflectblank.BlankGuardModel",
            hostFqcn = "io.legado.app.core.host.reflectblank.BlankGuardHost",
            statsFqcn = "io.legado.app.core.host.reflectblank.BlankGuardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.regexblank",
            domain = "blank",
            displayName = "Regexblank",
            modelFqcn = "io.legado.app.core.host.regexblank.BlankCause",
            hostFqcn = "io.legado.app.core.host.regexblank.RegexblankHost",
            statsFqcn = "io.legado.app.core.host.regexblank.RegexblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.regexdebug",
            domain = "misc",
            displayName = "Regexdebug",
            modelFqcn = "io.legado.app.core.host.regexdebug.DebugSpan",
            hostFqcn = "io.legado.app.core.host.regexdebug.RegexdebugHost",
            statsFqcn = "io.legado.app.core.host.regexdebug.RegexdebugStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.regexpick",
            domain = "misc",
            displayName = "Regexpick",
            modelFqcn = "io.legado.app.core.host.regexpick.PickRule",
            hostFqcn = "io.legado.app.core.host.regexpick.RegexpickHost",
            statsFqcn = "io.legado.app.core.host.regexpick.RegexpickStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.regextest",
            domain = "misc",
            displayName = "Regextest",
            modelFqcn = "io.legado.app.core.host.regextest.TestSpan",
            hostFqcn = "io.legado.app.core.host.regextest.RegextestHost",
            statsFqcn = "io.legado.app.core.host.regextest.RegextestStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relativitylab",
            domain = "misc",
            displayName = "Relativity Lab",
            modelFqcn = "io.legado.app.core.host.relativitylab.LabStep",
            hostFqcn = "io.legado.app.core.host.relativitylab.RelativityLabHost",
            statsFqcn = "io.legado.app.core.host.relativitylab.RelativityLabStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relaystep",
            domain = "step",
            displayName = "Relay Step",
            modelFqcn = "io.legado.app.core.host.relaystep.RelayTier",
            hostFqcn = "io.legado.app.core.host.relaystep.RelayStepHost",
            statsFqcn = "io.legado.app.core.host.relaystep.StepBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relichunt",
            domain = "misc",
            displayName = "Relichunt",
            modelFqcn = "io.legado.app.core.host.relichunt.ClueSpec",
            hostFqcn = "io.legado.app.core.host.relichunt.RelichuntHost",
            statsFqcn = "io.legado.app.core.host.relichunt.RelichuntStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relicmerge",
            domain = "misc",
            displayName = "Relicmerge",
            modelFqcn = "io.legado.app.core.host.relicmerge.MergeRecord",
            hostFqcn = "io.legado.app.core.host.relicmerge.RelicmergeHost",
            statsFqcn = "io.legado.app.core.host.relicmerge.RelicmergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relicnote",
            domain = "note",
            displayName = "Relicnote",
            modelFqcn = "io.legado.app.core.host.relicnote.SourceRef",
            hostFqcn = "io.legado.app.core.host.relicnote.RelicnoteHost",
            statsFqcn = "io.legado.app.core.host.relicnote.RelicnoteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.relicscan",
            domain = "misc",
            displayName = "Relicscan",
            modelFqcn = "io.legado.app.core.host.relicscan.ScanEntry",
            hostFqcn = "io.legado.app.core.host.relicscan.RelicscanHost",
            statsFqcn = "io.legado.app.core.host.relicscan.RelicscanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reliefblank",
            domain = "blank",
            displayName = "Reliefblank",
            modelFqcn = "io.legado.app.core.host.reliefblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.reliefblank.ReliefblankHost",
            statsFqcn = "io.legado.app.core.host.reliefblank.ReliefblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reliefdepthweight",
            domain = "weight",
            displayName = "Reliefdepth Weight",
            modelFqcn = "io.legado.app.core.host.reliefdepthweight.ReliefdepthWeightPiece",
            hostFqcn = "io.legado.app.core.host.reliefdepthweight.ReliefdepthWeightHost",
            statsFqcn = "io.legado.app.core.host.reliefdepthweight.ReliefdepthWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reliefdot",
            domain = "misc",
            displayName = "Reliefdot",
            modelFqcn = "io.legado.app.core.host.reliefdot.DotKind",
            hostFqcn = "io.legado.app.core.host.reliefdot.ReliefdotHost",
            statsFqcn = "io.legado.app.core.host.reliefdot.ReliefdotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reliefline",
            domain = "misc",
            displayName = "Reliefline",
            modelFqcn = "io.legado.app.core.host.reliefline.LineKind",
            hostFqcn = "io.legado.app.core.host.reliefline.RelieflineHost",
            statsFqcn = "io.legado.app.core.host.reliefline.RelieflineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reliefpress",
            domain = "misc",
            displayName = "Reliefpress",
            modelFqcn = "io.legado.app.core.host.reliefpress.PressKind",
            hostFqcn = "io.legado.app.core.host.reliefpress.ReliefpressHost",
            statsFqcn = "io.legado.app.core.host.reliefpress.ReliefpressStats",
            dependsOnAndroid = false
        )
    )
}
