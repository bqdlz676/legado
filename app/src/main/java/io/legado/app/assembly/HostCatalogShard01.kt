// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard01 {
    val entries: List<HostEntry> = listOf(
        HostEntry(
            pkg = "io.legado.app.core.host.abacusweight",
            domain = "weight",
            displayName = "Abacus Weight",
            modelFqcn = "io.legado.app.core.host.abacusweight.AbacusWeightScheme",
            hostFqcn = "io.legado.app.core.host.abacusweight.AbacusWeightHost",
            statsFqcn = "io.legado.app.core.host.abacusweight.AbacusWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.abrasivestep",
            domain = "step",
            displayName = "Abrasivestep",
            modelFqcn = "io.legado.app.core.host.abrasivestep.AbrasivestepError",
            hostFqcn = "io.legado.app.core.host.abrasivestep.AbrasivestepHost",
            statsFqcn = "io.legado.app.core.host.abrasivestep.AbrasivestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.academyhallform",
            domain = "form",
            displayName = "Academyhallform",
            modelFqcn = "io.legado.app.core.host.academyhallform.AcademyhallformModel",
            hostFqcn = "io.legado.app.core.host.academyhallform.AcademyhallformHost",
            statsFqcn = "io.legado.app.core.host.academyhallform.AcademyhallformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.acupointblank",
            domain = "blank",
            displayName = "Acupointblank",
            modelFqcn = "io.legado.app.core.host.acupointblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.acupointblank.AcupointblankHost",
            statsFqcn = "io.legado.app.core.host.acupointblank.AcupointblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.aditstep",
            domain = "step",
            displayName = "Aditstep",
            modelFqcn = "io.legado.app.core.host.aditstep.MineStep",
            hostFqcn = "io.legado.app.core.host.aditstep.AditstepHost",
            statsFqcn = "io.legado.app.core.host.aditstep.AditstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ancestralhallstep",
            domain = "step",
            displayName = "Ancestralhallstep",
            modelFqcn = "io.legado.app.core.host.ancestralhallstep.StepRank",
            hostFqcn = "io.legado.app.core.host.ancestralhallstep.AncestralhallstepHost",
            statsFqcn = "io.legado.app.core.host.ancestralhallstep.AncestralhallstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.anchorstockblank",
            domain = "blank",
            displayName = "Anchorstock Blank",
            modelFqcn = "io.legado.app.core.host.anchorstockblank.AnchorstockBlankKind",
            hostFqcn = "io.legado.app.core.host.anchorstockblank.AnchorstockBlankHost",
            statsFqcn = "io.legado.app.core.host.anchorstockblank.AnchorstockBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.anneallehrblank",
            domain = "blank",
            displayName = "Anneallehrblank",
            modelFqcn = "io.legado.app.core.host.anneallehrblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.anneallehrblank.AnneallehrblankHost",
            statsFqcn = "io.legado.app.core.host.anneallehrblank.AnneallehrblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.annotatepin",
            domain = "pin",
            displayName = "Annotatepin",
            modelFqcn = "io.legado.app.core.host.annotatepin.PinPoint",
            hostFqcn = "io.legado.app.core.host.annotatepin.AnnotatepinHost",
            statsFqcn = "io.legado.app.core.host.annotatepin.AnnotatepinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.annotationsearch",
            domain = "search",
            displayName = "Annotation Search",
            modelFqcn = "io.legado.app.core.host.annotationsearch.SearchField",
            hostFqcn = "io.legado.app.core.host.annotationsearch.AnnotationSearchHost",
            statsFqcn = "io.legado.app.core.host.annotationsearch.AnnotationSearchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.annotlist",
            domain = "list",
            displayName = "Annot List",
            modelFqcn = "io.legado.app.core.host.annotlist.AnnotKind",
            hostFqcn = "io.legado.app.core.host.annotlist.AnnotListHost",
            statsFqcn = "io.legado.app.core.host.annotlist.AnnotListStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.anvilblockweight",
            domain = "weight",
            displayName = "Anvilblockweight",
            modelFqcn = "io.legado.app.core.host.anvilblockweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.anvilblockweight.AnvilblockweightHost",
            statsFqcn = "io.legado.app.core.host.anvilblockweight.AnvilblockweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.anvilweight",
            domain = "weight",
            displayName = "Anvil Weight",
            modelFqcn = "io.legado.app.core.host.anvilweight.AnvilWeightModel",
            hostFqcn = "io.legado.app.core.host.anvilweight.AnvilWeightHost",
            statsFqcn = "io.legado.app.core.host.anvilweight.AnvilWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.apricotblank",
            domain = "blank",
            displayName = "Apricotblank",
            modelFqcn = "io.legado.app.core.host.apricotblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.apricotblank.ApricotblankHost",
            statsFqcn = "io.legado.app.core.host.apricotblank.ApricotblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.apricotform",
            domain = "form",
            displayName = "Apricotform",
            modelFqcn = "io.legado.app.core.host.apricotform.FormReason",
            hostFqcn = "io.legado.app.core.host.apricotform.ApricotformHost",
            statsFqcn = "io.legado.app.core.host.apricotform.ApricotformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.apricotstep",
            domain = "step",
            displayName = "Apricotstep",
            modelFqcn = "io.legado.app.core.host.apricotstep.StepReason",
            hostFqcn = "io.legado.app.core.host.apricotstep.ApricotstepHost",
            statsFqcn = "io.legado.app.core.host.apricotstep.ApricotstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.apricotweight",
            domain = "weight",
            displayName = "Apricotweight",
            modelFqcn = "io.legado.app.core.host.apricotweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.apricotweight.ApricotweightHost",
            statsFqcn = "io.legado.app.core.host.apricotweight.ApricotweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.aqueductblank",
            domain = "blank",
            displayName = "Aqueductblank",
            modelFqcn = "io.legado.app.core.host.aqueductblank.AqueductblankSpec",
            hostFqcn = "io.legado.app.core.host.aqueductblank.AqueductblankHost",
            statsFqcn = "io.legado.app.core.host.aqueductblank.AqueductblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.archbridgestep",
            domain = "step",
            displayName = "Archbridge Step",
            modelFqcn = "io.legado.app.core.host.archbridgestep.ArchbridgeStepInput",
            hostFqcn = "io.legado.app.core.host.archbridgestep.ArchbridgeStepHost",
            statsFqcn = "io.legado.app.core.host.archbridgestep.ArchbridgeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.armorform",
            domain = "form",
            displayName = "Armor Form",
            modelFqcn = "io.legado.app.core.host.armorform.ArmorFormErrorCode",
            hostFqcn = "io.legado.app.core.host.armorform.ArmorFormHost",
            statsFqcn = "io.legado.app.core.host.armorform.ArmorFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.aromakeepweight",
            domain = "weight",
            displayName = "Aromakeepweight",
            modelFqcn = "io.legado.app.core.host.aromakeepweight.AromakeepweightBatch",
            hostFqcn = "io.legado.app.core.host.aromakeepweight.AromakeepweightHost",
            statsFqcn = "io.legado.app.core.host.aromakeepweight.AromakeepweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.arrowfletchblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.arrowfletchblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.arrowfletchblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.arrowfletchblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ashblank",
            domain = "blank",
            displayName = "Ash Blank",
            modelFqcn = "io.legado.app.core.host.ashblank.AshBlankKind",
            hostFqcn = "io.legado.app.core.host.ashblank.AshBlankHost",
            statsFqcn = "io.legado.app.core.host.ashblank.AshBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ashglazeweight",
            domain = "weight",
            displayName = "Ash Glaze Weight",
            modelFqcn = "io.legado.app.core.host.ashglazeweight.AshGlazeWeightSample",
            hostFqcn = "io.legado.app.core.host.ashglazeweight.AshGlazeWeightHost",
            statsFqcn = "io.legado.app.core.host.ashglazeweight.AshGlazeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ashpitblank",
            domain = "blank",
            displayName = "Ashpit Blank",
            modelFqcn = "io.legado.app.core.host.ashpitblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.ashpitblank.AshpitBlankHost",
            statsFqcn = "io.legado.app.core.host.ashpitblank.AshpitBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.astroband",
            domain = "misc",
            displayName = "Astroband",
            modelFqcn = "io.legado.app.core.host.astroband.DayPoint",
            hostFqcn = "io.legado.app.core.host.astroband.AstrobandHost",
            statsFqcn = "io.legado.app.core.host.astroband.AstrobandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.astrocalc",
            domain = "misc",
            displayName = "Astrocalc",
            modelFqcn = "io.legado.app.core.host.astrocalc.CalcSource",
            hostFqcn = "io.legado.app.core.host.astrocalc.AstrocalcHost",
            statsFqcn = "io.legado.app.core.host.astrocalc.AstrocalcStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.astromark",
            domain = "misc",
            displayName = "Astromark",
            modelFqcn = "io.legado.app.core.host.astromark.StarSource",
            hostFqcn = "io.legado.app.core.host.astromark.AstromarkHost",
            statsFqcn = "io.legado.app.core.host.astromark.AstromarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.astroscan",
            domain = "misc",
            displayName = "Astroscan",
            modelFqcn = "io.legado.app.core.host.astroscan.SkyPoint",
            hostFqcn = "io.legado.app.core.host.astroscan.AstroscanHost",
            statsFqcn = "io.legado.app.core.host.astroscan.AstroscanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.audiobar",
            domain = "misc",
            displayName = "Audio Bar",
            modelFqcn = "io.legado.app.core.host.audiobar.TrackStage",
            hostFqcn = "io.legado.app.core.host.audiobar.AudioBarHost",
            statsFqcn = "io.legado.app.core.host.audiobar.AudioBarStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.audiobookmark",
            domain = "misc",
            displayName = "Audiobookmark",
            modelFqcn = "io.legado.app.core.host.audiobookmark.AudioBookmark",
            hostFqcn = "io.legado.app.core.host.audiobookmark.AudiobookmarkHost",
            statsFqcn = "io.legado.app.core.host.audiobookmark.AudiobookmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.audiochapter",
            domain = "misc",
            displayName = "Audiochapter",
            modelFqcn = "io.legado.app.core.host.audiochapter.ChapterSpan",
            hostFqcn = "io.legado.app.core.host.audiochapter.AudiochapterHost",
            statsFqcn = "io.legado.app.core.host.audiochapter.AudiochapterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.audiofade",
            domain = "misc",
            displayName = "Audiofade",
            modelFqcn = "io.legado.app.core.host.audiofade.FadeEnvelope",
            hostFqcn = "io.legado.app.core.host.audiofade.AudiofadeHost",
            statsFqcn = "io.legado.app.core.host.audiofade.AudiofadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.audioresume",
            domain = "misc",
            displayName = "Audioresume",
            modelFqcn = "io.legado.app.core.host.audioresume.ResumeContext",
            hostFqcn = "io.legado.app.core.host.audioresume.AudioresumeHost",
            statsFqcn = "io.legado.app.core.host.audioresume.AudioresumeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.authorpage",
            domain = "page",
            displayName = "Author Page",
            modelFqcn = "io.legado.app.core.host.authorpage.AuthorInfo",
            hostFqcn = "io.legado.app.core.host.authorpage.AuthorPageHost",
            statsFqcn = "io.legado.app.core.host.authorpage.AuthorPageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.axlestep",
            domain = "step",
            displayName = "Axle Step",
            modelFqcn = "io.legado.app.core.host.axlestep.StepLevel",
            hostFqcn = "io.legado.app.core.host.axlestep.AxleStepHost",
            statsFqcn = "io.legado.app.core.host.axlestep.AxleStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.azaleastep",
            domain = "step",
            displayName = "Azaleastep",
            modelFqcn = "io.legado.app.core.host.azaleastep.StepReason",
            hostFqcn = "io.legado.app.core.host.azaleastep.AzaleastepHost",
            statsFqcn = "io.legado.app.core.host.azaleastep.AzaleastepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backupdiff",
            domain = "misc",
            displayName = "Backupdiff",
            modelFqcn = "io.legado.app.core.host.backupdiff.DiffKind",
            hostFqcn = "io.legado.app.core.host.backupdiff.BackupdiffHost",
            statsFqcn = "io.legado.app.core.host.backupdiff.BackupdiffStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backuppanel",
            domain = "misc",
            displayName = "Backuppanel",
            modelFqcn = "io.legado.app.core.host.backuppanel.BackupCategory",
            hostFqcn = "io.legado.app.core.host.backuppanel.BackuppanelHost",
            statsFqcn = "io.legado.app.core.host.backuppanel.BackuppanelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backupprogress",
            domain = "misc",
            displayName = "Backupprogress",
            modelFqcn = "io.legado.app.core.host.backupprogress.ProgressItem",
            hostFqcn = "io.legado.app.core.host.backupprogress.BackupprogressHost",
            statsFqcn = "io.legado.app.core.host.backupprogress.BackupprogressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backupselect",
            domain = "misc",
            displayName = "Backupselect",
            modelFqcn = "io.legado.app.core.host.backupselect.SelectItem",
            hostFqcn = "io.legado.app.core.host.backupselect.BackupselectHost",
            statsFqcn = "io.legado.app.core.host.backupselect.BackupselectStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backupsync",
            domain = "misc",
            displayName = "Backup Sync",
            modelFqcn = "io.legado.app.core.host.backupsync.SyncPhase",
            hostFqcn = "io.legado.app.core.host.backupsync.BackupSyncHost",
            statsFqcn = "io.legado.app.core.host.backupsync.BackupSyncStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.backupworker",
            domain = "misc",
            displayName = "Backup Worker",
            modelFqcn = "io.legado.app.core.host.backupworker.WorkPhase",
            hostFqcn = "io.legado.app.core.host.backupworker.BackupWorkerHost",
            statsFqcn = "io.legado.app.core.host.backupworker.BackupWorkerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bahnblank",
            domain = "blank",
            displayName = "Bahn Blank",
            modelFqcn = "io.legado.app.core.host.bahnblank.BahnVariant",
            hostFqcn = "io.legado.app.core.host.bahnblank.BahnBlankHost",
            statsFqcn = "io.legado.app.core.host.bahnblank.BahnBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bakebed",
            domain = "misc",
            displayName = "Bakebed",
            modelFqcn = "io.legado.app.core.host.bakebed.BakebedModel",
            hostFqcn = "io.legado.app.core.host.bakebed.BakebedHost",
            statsFqcn = "io.legado.app.core.host.bakebed.BakebedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambblank",
            domain = "blank",
            displayName = "Bambblank",
            modelFqcn = "io.legado.app.core.host.bambblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.bambblank.BambblankHost",
            statsFqcn = "io.legado.app.core.host.bambblank.BambblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambloop",
            domain = "misc",
            displayName = "Bambloop",
            modelFqcn = "io.legado.app.core.host.bambloop.LoopReason",
            hostFqcn = "io.legado.app.core.host.bambloop.BambloopHost",
            statsFqcn = "io.legado.app.core.host.bambloop.BambloopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboocarveform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.bamboocarveform.FormCode",
            hostFqcn = "io.legado.app.core.host.bamboocarveform.FormHost",
            statsFqcn = "io.legado.app.core.host.bamboocarveform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboodigitweight",
            domain = "weight",
            displayName = "Bamboodigitweight",
            modelFqcn = "io.legado.app.core.host.bamboodigitweight.PlanCandidate",
            hostFqcn = "io.legado.app.core.host.bamboodigitweight.BamboodigitweightHost",
            statsFqcn = "io.legado.app.core.host.bamboodigitweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboofluteform",
            domain = "form",
            displayName = "Bambooflute Form",
            modelFqcn = "io.legado.app.core.host.bamboofluteform.BamboofluteFormInput",
            hostFqcn = "io.legado.app.core.host.bamboofluteform.BamboofluteFormHost",
            statsFqcn = "io.legado.app.core.host.bamboofluteform.BamboofluteFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambooform",
            domain = "form",
            displayName = "Bambooform",
            modelFqcn = "io.legado.app.core.host.bambooform.FormReason",
            hostFqcn = "io.legado.app.core.host.bambooform.BambooformHost",
            statsFqcn = "io.legado.app.core.host.bambooform.BambooformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboohateform",
            domain = "form",
            displayName = "Bamboohateform",
            modelFqcn = "io.legado.app.core.host.bamboohateform.FormInput",
            hostFqcn = "io.legado.app.core.host.bamboohateform.BamboohateformHost",
            statsFqcn = "io.legado.app.core.host.bamboohateform.BamboohateformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboojarblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.bamboojarblank.BlankFault",
            hostFqcn = "io.legado.app.core.host.bamboojarblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.bamboojarblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambooladderform",
            domain = "form",
            displayName = "Bamboo Ladder Form",
            modelFqcn = "io.legado.app.core.host.bambooladderform.FormCraft",
            hostFqcn = "io.legado.app.core.host.bambooladderform.BambooLadderFormHost",
            statsFqcn = "io.legado.app.core.host.bambooladderform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboolatticestep",
            domain = "step",
            displayName = "Bamboolatticestep",
            modelFqcn = "io.legado.app.core.host.bamboolatticestep.StepBounds",
            hostFqcn = "io.legado.app.core.host.bamboolatticestep.BamboolatticestepHost",
            statsFqcn = "io.legado.app.core.host.bamboolatticestep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambooraftform",
            domain = "form",
            displayName = "Bamboo Raft Form",
            modelFqcn = "io.legado.app.core.host.bambooraftform.BambooRaftFormModel",
            hostFqcn = "io.legado.app.core.host.bambooraftform.BambooRaftFormHost",
            statsFqcn = "io.legado.app.core.host.bambooraftform.BambooRaftFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambooslipform",
            domain = "form",
            displayName = "Bamboo Slip Form",
            modelFqcn = "io.legado.app.core.host.bambooslipform.SlipFormCode",
            hostFqcn = "io.legado.app.core.host.bambooslipform.BambooSlipFormHost",
            statsFqcn = "io.legado.app.core.host.bambooslipform.BambooSlipFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bamboowareform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.bamboowareform.FormInput",
            hostFqcn = "io.legado.app.core.host.bamboowareform.FormHost",
            statsFqcn = "io.legado.app.core.host.bamboowareform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambooweavestep",
            domain = "step",
            displayName = "Bamboo Weave Step",
            modelFqcn = "io.legado.app.core.host.bambooweavestep.WeaveStage",
            hostFqcn = "io.legado.app.core.host.bambooweavestep.BambooWeaveStepHost",
            statsFqcn = "io.legado.app.core.host.bambooweavestep.BambooWeaveStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambstep",
            domain = "step",
            displayName = "Bambstep",
            modelFqcn = "io.legado.app.core.host.bambstep.StepReason",
            hostFqcn = "io.legado.app.core.host.bambstep.BambstepHost",
            statsFqcn = "io.legado.app.core.host.bambstep.BambstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bambweight",
            domain = "weight",
            displayName = "Bambweight",
            modelFqcn = "io.legado.app.core.host.bambweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.bambweight.BambweightHost",
            statsFqcn = "io.legado.app.core.host.bambweight.BambweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.barfitstep",
            domain = "step",
            displayName = "Barfitstep",
            modelFqcn = "io.legado.app.core.host.barfitstep.BarfitstepStage",
            hostFqcn = "io.legado.app.core.host.barfitstep.BarfitstepHost",
            statsFqcn = "io.legado.app.core.host.barfitstep.BarfitstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bargeweight",
            domain = "weight",
            displayName = "Barge Weight",
            modelFqcn = "io.legado.app.core.host.bargeweight.BargeVessel",
            hostFqcn = "io.legado.app.core.host.bargeweight.BargeWeightHost",
            statsFqcn = "io.legado.app.core.host.bargeweight.BargeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.basketbodyform",
            domain = "form",
            displayName = "Basketbodyform",
            modelFqcn = "io.legado.app.core.host.basketbodyform.BasketBodyFormBound",
            hostFqcn = "io.legado.app.core.host.basketbodyform.BasketbodyformHost",
            statsFqcn = "io.legado.app.core.host.basketbodyform.BasketbodyformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.basketweaveweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.basketweaveweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.basketweaveweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.basketweaveweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.batblank",
            domain = "blank",
            displayName = "Batblank",
            modelFqcn = "io.legado.app.core.host.batblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.batblank.BatblankHost",
            statsFqcn = "io.legado.app.core.host.batblank.BatblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.batstep",
            domain = "step",
            displayName = "Batstep",
            modelFqcn = "io.legado.app.core.host.batstep.StepResult",
            hostFqcn = "io.legado.app.core.host.batstep.BatstepHost",
            statsFqcn = "io.legado.app.core.host.batstep.BatstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.battleloss",
            domain = "misc",
            displayName = "Battleloss",
            modelFqcn = "io.legado.app.core.host.battleloss.Verdict",
            hostFqcn = "io.legado.app.core.host.battleloss.BattlelossHost",
            statsFqcn = "io.legado.app.core.host.battleloss.BattlelossStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.battlemap",
            domain = "map",
            displayName = "Battlemap",
            modelFqcn = "io.legado.app.core.host.battlemap.Waypoint",
            hostFqcn = "io.legado.app.core.host.battlemap.BattlemapHost",
            statsFqcn = "io.legado.app.core.host.battlemap.BattlemapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.battlerank",
            domain = "rank",
            displayName = "Battlerank",
            modelFqcn = "io.legado.app.core.host.battlerank.RankEntry",
            hostFqcn = "io.legado.app.core.host.battlerank.BattlerankHost",
            statsFqcn = "io.legado.app.core.host.battlerank.BattlerankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.battlescan",
            domain = "misc",
            displayName = "Battlescan",
            modelFqcn = "io.legado.app.core.host.battlescan.UnitSide",
            hostFqcn = "io.legado.app.core.host.battlescan.BattlescanHost",
            statsFqcn = "io.legado.app.core.host.battlescan.BattlescanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.batweight",
            domain = "weight",
            displayName = "Batweight",
            modelFqcn = "io.legado.app.core.host.batweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.batweight.BatweightHost",
            statsFqcn = "io.legado.app.core.host.batweight.BatweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.batwing",
            domain = "misc",
            displayName = "Batwing",
            modelFqcn = "io.legado.app.core.host.batwing.WingResult",
            hostFqcn = "io.legado.app.core.host.batwing.BatwingHost",
            statsFqcn = "io.legado.app.core.host.batwing.BatwingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.beacontowerform",
            domain = "form",
            displayName = "Beacon Form",
            modelFqcn = "io.legado.app.core.host.beacontowerform.BeaconFormInput",
            hostFqcn = "io.legado.app.core.host.beacontowerform.BeaconFormHost",
            statsFqcn = "io.legado.app.core.host.beacontowerform.BeaconFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.beadcurtainform",
            domain = "form",
            displayName = "Beadcurtain Form",
            modelFqcn = "io.legado.app.core.host.beadcurtainform.BeadcurtainFormErr",
            hostFqcn = "io.legado.app.core.host.beadcurtainform.BeadcurtainFormHost",
            statsFqcn = "io.legado.app.core.host.beadcurtainform.BeadcurtainFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.beamdropstep",
            domain = "step",
            displayName = "Beam Drop Step",
            modelFqcn = "io.legado.app.core.host.beamdropstep.BeamDropStepModel",
            hostFqcn = "io.legado.app.core.host.beamdropstep.BeamDropStepHost",
            statsFqcn = "io.legado.app.core.host.beamdropstep.BeamDropStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bearingplateweight",
            domain = "weight",
            displayName = "Bearing Plate Weight",
            modelFqcn = "io.legado.app.core.host.bearingplateweight.BearingPlateWeightScheme",
            hostFqcn = "io.legado.app.core.host.bearingplateweight.BearingPlateWeightHost",
            statsFqcn = "io.legado.app.core.host.bearingplateweight.BearingPlateWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.beaterweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.beaterweight.WeightSpec",
            hostFqcn = "io.legado.app.core.host.beaterweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.beaterweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.begoniablank",
            domain = "blank",
            displayName = "Begoniablank",
            modelFqcn = "io.legado.app.core.host.begoniablank.BlankModel",
            hostFqcn = "io.legado.app.core.host.begoniablank.BegoniablankHost",
            statsFqcn = "io.legado.app.core.host.begoniablank.BegoniablankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.begoniaform",
            domain = "form",
            displayName = "Begoniaform",
            modelFqcn = "io.legado.app.core.host.begoniaform.FormModel",
            hostFqcn = "io.legado.app.core.host.begoniaform.BegoniaformHost",
            statsFqcn = "io.legado.app.core.host.begoniaform.BegoniaformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.begoniastep",
            domain = "step",
            displayName = "Begoniastep",
            modelFqcn = "io.legado.app.core.host.begoniastep.StepModel",
            hostFqcn = "io.legado.app.core.host.begoniastep.BegoniastepHost",
            statsFqcn = "io.legado.app.core.host.begoniastep.BegoniastepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.begoniaweight",
            domain = "weight",
            displayName = "Begoniaweight",
            modelFqcn = "io.legado.app.core.host.begoniaweight.WeightModel",
            hostFqcn = "io.legado.app.core.host.begoniaweight.BegoniaweightHost",
            statsFqcn = "io.legado.app.core.host.begoniaweight.BegoniaweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bellclockblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.bellclockblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.bellclockblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.bellclockblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bellform",
            domain = "form",
            displayName = "Bellform",
            modelFqcn = "io.legado.app.core.host.bellform.RimSample",
            hostFqcn = "io.legado.app.core.host.bellform.BellformHost",
            statsFqcn = "io.legado.app.core.host.bellform.BellformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bellowsstep",
            domain = "step",
            displayName = "Bellowsstep",
            modelFqcn = "io.legado.app.core.host.bellowsstep.StepTier",
            hostFqcn = "io.legado.app.core.host.bellowsstep.BellowsstepHost",
            statsFqcn = "io.legado.app.core.host.bellowsstep.BellowsstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bellsstep",
            domain = "step",
            displayName = "Bells Step",
            modelFqcn = "io.legado.app.core.host.bellsstep.BellsStepTier",
            hostFqcn = "io.legado.app.core.host.bellsstep.BellsStepHost",
            statsFqcn = "io.legado.app.core.host.bellsstep.BellsStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindblank",
            domain = "blank",
            displayName = "Bindblank",
            modelFqcn = "io.legado.app.core.host.bindblank.BindblankInput",
            hostFqcn = "io.legado.app.core.host.bindblank.BindblankHost",
            statsFqcn = "io.legado.app.core.host.bindblank.BindblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindframestep",
            domain = "step",
            displayName = "Bindframestep",
            modelFqcn = "io.legado.app.core.host.bindframestep.BindframestepModel",
            hostFqcn = "io.legado.app.core.host.bindframestep.BindframestepHost",
            statsFqcn = "io.legado.app.core.host.bindframestep.BindframestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindgap",
            domain = "misc",
            displayName = "Bindgap",
            modelFqcn = "io.legado.app.core.host.bindgap.BindgapInput",
            hostFqcn = "io.legado.app.core.host.bindgap.BindgapHost",
            statsFqcn = "io.legado.app.core.host.bindgap.BindgapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindingthread",
            domain = "misc",
            displayName = "Binding Thread",
            modelFqcn = "io.legado.app.core.host.bindingthread.Hole",
            hostFqcn = "io.legado.app.core.host.bindingthread.BindingThreadHost",
            statsFqcn = "io.legado.app.core.host.bindingthread.BindingThreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindstitch",
            domain = "misc",
            displayName = "Bindstitch",
            modelFqcn = "io.legado.app.core.host.bindstitch.BindstitchInput",
            hostFqcn = "io.legado.app.core.host.bindstitch.BindstitchHost",
            statsFqcn = "io.legado.app.core.host.bindstitch.BindstitchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bindthread",
            domain = "misc",
            displayName = "Bindthread",
            modelFqcn = "io.legado.app.core.host.bindthread.BindthreadInput",
            hostFqcn = "io.legado.app.core.host.bindthread.BindthreadHost",
            statsFqcn = "io.legado.app.core.host.bindthread.BindthreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.birdcageform",
            domain = "form",
            displayName = "Birdcageform",
            modelFqcn = "io.legado.app.core.host.birdcageform.BirdcageformInput",
            hostFqcn = "io.legado.app.core.host.birdcageform.BirdcageformHost",
            statsFqcn = "io.legado.app.core.host.birdcageform.BirdcageformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bleedblank",
            domain = "blank",
            displayName = "Bleedblank",
            modelFqcn = "io.legado.app.core.host.bleedblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.bleedblank.BleedblankHost",
            statsFqcn = "io.legado.app.core.host.bleedblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bleedhalo",
            domain = "misc",
            displayName = "Bleedhalo",
            modelFqcn = "io.legado.app.core.host.bleedhalo.HaloSpec",
            hostFqcn = "io.legado.app.core.host.bleedhalo.BleedhaloHost",
            statsFqcn = "io.legado.app.core.host.bleedhalo.HaloStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bleedspread",
            domain = "misc",
            displayName = "Bleedspread",
            modelFqcn = "io.legado.app.core.host.bleedspread.SpreadSpec",
            hostFqcn = "io.legado.app.core.host.bleedspread.BleedspreadHost",
            statsFqcn = "io.legado.app.core.host.bleedspread.SpreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bleedstop",
            domain = "misc",
            displayName = "Bleedstop",
            modelFqcn = "io.legado.app.core.host.bleedstop.StopSpec",
            hostFqcn = "io.legado.app.core.host.bleedstop.BleedstopHost",
            statsFqcn = "io.legado.app.core.host.bleedstop.StopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.blendcinnabarstep",
            domain = "step",
            displayName = "Blend Cinnabar Step",
            modelFqcn = "io.legado.app.core.host.blendcinnabarstep.BlendCinnabarStepModel",
            hostFqcn = "io.legado.app.core.host.blendcinnabarstep.BlendCinnabarStepHost",
            statsFqcn = "io.legado.app.core.host.blendcinnabarstep.BlendCinnabarStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.blowpipestep",
            domain = "step",
            displayName = "Blowpipestep",
            modelFqcn = "io.legado.app.core.host.blowpipestep.StepInput",
            hostFqcn = "io.legado.app.core.host.blowpipestep.BlowpipestepHost",
            statsFqcn = "io.legado.app.core.host.blowpipestep.BlowpipestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkblank",
            domain = "blank",
            displayName = "Bmkblank",
            modelFqcn = "io.legado.app.core.host.bmkblank.BmkblankInput",
            hostFqcn = "io.legado.app.core.host.bmkblank.BmkblankHost",
            statsFqcn = "io.legado.app.core.host.bmkblank.BmkblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkblank2",
            domain = "misc",
            displayName = "Bmkblank2",
            modelFqcn = "io.legado.app.core.host.bmkblank2.Bmkblank2Scene",
            hostFqcn = "io.legado.app.core.host.bmkblank2.Bmkblank2Host",
            statsFqcn = "io.legado.app.core.host.bmkblank2.Bmkblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkdrag",
            domain = "misc",
            displayName = "Bmkdrag",
            modelFqcn = "io.legado.app.core.host.bmkdrag.BmkdragInput",
            hostFqcn = "io.legado.app.core.host.bmkdrag.BmkdragHost",
            statsFqcn = "io.legado.app.core.host.bmkdrag.BmkdragStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkexport",
            domain = "misc",
            displayName = "Bmkexport",
            modelFqcn = "io.legado.app.core.host.bmkexport.BmkexportBookmark",
            hostFqcn = "io.legado.app.core.host.bmkexport.BmkexportHost",
            statsFqcn = "io.legado.app.core.host.bmkexport.BmkexportStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkfile",
            domain = "misc",
            displayName = "Bmkfile",
            modelFqcn = "io.legado.app.core.host.bmkfile.BmkfileRule",
            hostFqcn = "io.legado.app.core.host.bmkfile.BmkfileHost",
            statsFqcn = "io.legado.app.core.host.bmkfile.BmkfileStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkgap",
            domain = "misc",
            displayName = "Bmkgap",
            modelFqcn = "io.legado.app.core.host.bmkgap.BmkgapInput",
            hostFqcn = "io.legado.app.core.host.bmkgap.BmkgapHost",
            statsFqcn = "io.legado.app.core.host.bmkgap.BmkgapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmkimport",
            domain = "misc",
            displayName = "Bmkimport",
            modelFqcn = "io.legado.app.core.host.bmkimport.BmkimportEntry",
            hostFqcn = "io.legado.app.core.host.bmkimport.BmkimportHost",
            statsFqcn = "io.legado.app.core.host.bmkimport.BmkimportStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bmksort",
            domain = "misc",
            displayName = "Bmksort",
            modelFqcn = "io.legado.app.core.host.bmksort.BmksortEntry",
            hostFqcn = "io.legado.app.core.host.bmksort.BmksortHost",
            statsFqcn = "io.legado.app.core.host.bmksort.BmksortStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bodycrackblank",
            domain = "blank",
            displayName = "Body Crack Blank",
            modelFqcn = "io.legado.app.core.host.bodycrackblank.BodyCrackBlankModel",
            hostFqcn = "io.legado.app.core.host.bodycrackblank.BodyCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.bodycrackblank.BodyCrackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.boltstep",
            domain = "step",
            displayName = "Boltstep",
            modelFqcn = "io.legado.app.core.host.boltstep.StepTier",
            hostFqcn = "io.legado.app.core.host.boltstep.BoltstepHost",
            statsFqcn = "io.legado.app.core.host.boltstep.BoltstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bonecarveform",
            domain = "form",
            displayName = "Bonecarve Form",
            modelFqcn = "io.legado.app.core.host.bonecarveform.BonecarveFormInput",
            hostFqcn = "io.legado.app.core.host.bonecarveform.BonecarveFormHost",
            statsFqcn = "io.legado.app.core.host.bonecarveform.BonecarveFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookcardgrid",
            domain = "misc",
            displayName = "Book Card Grid",
            modelFqcn = "io.legado.app.core.host.bookcardgrid.CardSize",
            hostFqcn = "io.legado.app.core.host.bookcardgrid.BookCardGridHost",
            statsFqcn = "io.legado.app.core.host.bookcardgrid.BookCardGridStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookclasp",
            domain = "misc",
            displayName = "Bookclasp",
            modelFqcn = "io.legado.app.core.host.bookclasp.ClaspSpec",
            hostFqcn = "io.legado.app.core.host.bookclasp.BookclaspHost",
            statsFqcn = "io.legado.app.core.host.bookclasp.BookclaspStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookcorner",
            domain = "misc",
            displayName = "Bookcorner",
            modelFqcn = "io.legado.app.core.host.bookcorner.CornerSpec",
            hostFqcn = "io.legado.app.core.host.bookcorner.BookcornerHost",
            statsFqcn = "io.legado.app.core.host.bookcorner.BookcornerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookcovermosaic",
            domain = "misc",
            displayName = "Book Cover Mosaic",
            modelFqcn = "io.legado.app.core.host.bookcovermosaic.CoverCell",
            hostFqcn = "io.legado.app.core.host.bookcovermosaic.BookCoverMosaicHost",
            statsFqcn = "io.legado.app.core.host.bookcovermosaic.BookCoverMosaicStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookdetail",
            domain = "misc",
            displayName = "bookdetail",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookdetailpane",
            domain = "misc",
            displayName = "Book Detail Pane",
            modelFqcn = "io.legado.app.core.host.bookdetailpane.DetailField",
            hostFqcn = "io.legado.app.core.host.bookdetailpane.BookDetailPaneHost",
            statsFqcn = "io.legado.app.core.host.bookdetailpane.BookDetailPaneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookemboss",
            domain = "misc",
            displayName = "Bookemboss",
            modelFqcn = "io.legado.app.core.host.bookemboss.EmbossSpec",
            hostFqcn = "io.legado.app.core.host.bookemboss.BookembossHost",
            statsFqcn = "io.legado.app.core.host.bookemboss.BookembossStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookendshade",
            domain = "misc",
            displayName = "Bookendshade",
            modelFqcn = "io.legado.app.core.host.bookendshade.ShadeSpec",
            hostFqcn = "io.legado.app.core.host.bookendshade.BookendshadeHost",
            statsFqcn = "io.legado.app.core.host.bookendshade.BookendshadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookinlay",
            domain = "misc",
            displayName = "Bookinlay",
            modelFqcn = "io.legado.app.core.host.bookinlay.InlaySpec",
            hostFqcn = "io.legado.app.core.host.bookinlay.BookinlayHost",
            statsFqcn = "io.legado.app.core.host.bookinlay.BookinlayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookloancard",
            domain = "card",
            displayName = "Book Loan Card",
            modelFqcn = "io.legado.app.core.host.bookloancard.LoanRecord",
            hostFqcn = "io.legado.app.core.host.bookloancard.BookLoanCardHost",
            statsFqcn = "io.legado.app.core.host.bookloancard.BookLoanCardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookmarkfold",
            domain = "misc",
            displayName = "Bookmarkfold",
            modelFqcn = "io.legado.app.core.host.bookmarkfold.FoldMark",
            hostFqcn = "io.legado.app.core.host.bookmarkfold.BookmarkfoldHost",
            statsFqcn = "io.legado.app.core.host.bookmarkfold.BookmarkfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookmarkmark",
            domain = "misc",
            displayName = "Bookmark Mark",
            modelFqcn = "io.legado.app.core.host.bookmarkmark.Bookmark",
            hostFqcn = "io.legado.app.core.host.bookmarkmark.BookmarkMarkHost",
            statsFqcn = "io.legado.app.core.host.bookmarkmark.BookmarkMarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookplateframe",
            domain = "misc",
            displayName = "Bookplateframe",
            modelFqcn = "io.legado.app.core.host.bookplateframe.FrameSpec",
            hostFqcn = "io.legado.app.core.host.bookplateframe.BookplateframeHost",
            statsFqcn = "io.legado.app.core.host.bookplateframe.BookplateframeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookridge",
            domain = "misc",
            displayName = "Bookridge",
            modelFqcn = "io.legado.app.core.host.bookridge.BookridgeSpec",
            hostFqcn = "io.legado.app.core.host.bookridge.BookridgeHost",
            statsFqcn = "io.legado.app.core.host.bookridge.BookridgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookseal",
            domain = "seal",
            displayName = "Bookseal",
            modelFqcn = "io.legado.app.core.host.bookseal.SealImpression",
            hostFqcn = "io.legado.app.core.host.bookseal.BooksealHost",
            statsFqcn = "io.legado.app.core.host.bookseal.BooksealStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookshelfedit",
            domain = "misc",
            displayName = "Bookshelf Edit",
            modelFqcn = "io.legado.app.core.host.bookshelfedit.EditMode",
            hostFqcn = "io.legado.app.core.host.bookshelfedit.BookshelfEditHost",
            statsFqcn = "io.legado.app.core.host.bookshelfedit.BookshelfEditStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookstackweight",
            domain = "weight",
            displayName = "Bookstackweight",
            modelFqcn = "io.legado.app.core.host.bookstackweight.BookstackweightEntry",
            hostFqcn = "io.legado.app.core.host.bookstackweight.BookstackweightHost",
            statsFqcn = "io.legado.app.core.host.bookstackweight.BookstackweightScore",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bookstrap",
            domain = "misc",
            displayName = "Bookstrap",
            modelFqcn = "io.legado.app.core.host.bookstrap.BandSpec",
            hostFqcn = "io.legado.app.core.host.bookstrap.BookstrapHost",
            statsFqcn = "io.legado.app.core.host.bookstrap.BookstrapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.booksummary",
            domain = "misc",
            displayName = "Book Summary",
            modelFqcn = "io.legado.app.core.host.booksummary.SummaryMeta",
            hostFqcn = "io.legado.app.core.host.booksummary.BookSummaryHost",
            statsFqcn = "io.legado.app.core.host.booksummary.BookSummaryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.booktassel",
            domain = "misc",
            displayName = "Booktassel",
            modelFqcn = "io.legado.app.core.host.booktassel.TasselSpec",
            hostFqcn = "io.legado.app.core.host.booktassel.BooktasselHost",
            statsFqcn = "io.legado.app.core.host.booktassel.BooktasselStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.boreholestep",
            domain = "step",
            displayName = "Borehole Step",
            modelFqcn = "io.legado.app.core.host.boreholestep.BoreholeStepStage",
            hostFqcn = "io.legado.app.core.host.boreholestep.BoreholeStepHost",
            statsFqcn = "io.legado.app.core.host.boreholestep.BoreholeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.borestemstep",
            domain = "step",
            displayName = "Bore Stem Step",
            modelFqcn = "io.legado.app.core.host.borestemstep.StepTier",
            hostFqcn = "io.legado.app.core.host.borestemstep.BoreStemStepHost",
            statsFqcn = "io.legado.app.core.host.borestemstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.borestep",
            domain = "step",
            displayName = "Bore Step",
            modelFqcn = "io.legado.app.core.host.borestep.BoreStepBounds",
            hostFqcn = "io.legado.app.core.host.borestep.BoreStepHost",
            statsFqcn = "io.legado.app.core.host.borestep.BoreStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.boulderblank",
            domain = "blank",
            displayName = "Boulder Blank",
            modelFqcn = "io.legado.app.core.host.boulderblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.boulderblank.BoulderBlankHost",
            statsFqcn = "io.legado.app.core.host.boulderblank.BoulderBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bowlimbform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.bowlimbform.FormCode",
            hostFqcn = "io.legado.app.core.host.bowlimbform.FormHost",
            statsFqcn = "io.legado.app.core.host.bowlimbform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bowstringstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.bowstringstep.StepTier",
            hostFqcn = "io.legado.app.core.host.bowstringstep.StepHost",
            statsFqcn = "io.legado.app.core.host.bowstringstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracingpoststep",
            domain = "step",
            displayName = "Bracingpost Step",
            modelFqcn = "io.legado.app.core.host.bracingpoststep.BracingStep",
            hostFqcn = "io.legado.app.core.host.bracingpoststep.BracingpostStepHost",
            statsFqcn = "io.legado.app.core.host.bracingpoststep.BracingpostStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracketangle",
            domain = "misc",
            displayName = "Angle",
            modelFqcn = "io.legado.app.core.host.bracketangle.AngleIssue",
            hostFqcn = "io.legado.app.core.host.bracketangle.AngleHost",
            statsFqcn = "io.legado.app.core.host.bracketangle.AngleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracketarmblank",
            domain = "blank",
            displayName = "Bracket Arm Blank",
            modelFqcn = "io.legado.app.core.host.bracketarmblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.bracketarmblank.BracketArmBlankHost",
            statsFqcn = "io.legado.app.core.host.bracketarmblank.BracketArmBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracketblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.bracketblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.bracketblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.bracketblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracketfit",
            domain = "misc",
            displayName = "Fit",
            modelFqcn = "io.legado.app.core.host.bracketfit.FitIssue",
            hostFqcn = "io.legado.app.core.host.bracketfit.FitHost",
            statsFqcn = "io.legado.app.core.host.bracketfit.FitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bracketslide",
            domain = "misc",
            displayName = "Slide",
            modelFqcn = "io.legado.app.core.host.bracketslide.SlideIssue",
            hostFqcn = "io.legado.app.core.host.bracketslide.SlideHost",
            statsFqcn = "io.legado.app.core.host.bracketslide.SlideStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brewvatblank",
            domain = "blank",
            displayName = "Brewvat Blank",
            modelFqcn = "io.legado.app.core.host.brewvatblank.BrewvatBlankSource",
            hostFqcn = "io.legado.app.core.host.brewvatblank.BrewvatBlankHost",
            statsFqcn = "io.legado.app.core.host.brewvatblank.BrewvatBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brickcarveform",
            domain = "form",
            displayName = "Brickcarve Form",
            modelFqcn = "io.legado.app.core.host.brickcarveform.BrickcarveFormSpec",
            hostFqcn = "io.legado.app.core.host.brickcarveform.BrickcarveFormHost",
            statsFqcn = "io.legado.app.core.host.brickcarveform.BrickcarveFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brickteastep",
            domain = "step",
            displayName = "Bricktea Step",
            modelFqcn = "io.legado.app.core.host.brickteastep.StepMark",
            hostFqcn = "io.legado.app.core.host.brickteastep.BrickteaStepHost",
            statsFqcn = "io.legado.app.core.host.brickteastep.BrickteaStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bridleweight",
            domain = "weight",
            displayName = "Bridleweight",
            modelFqcn = "io.legado.app.core.host.bridleweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.bridleweight.BridleweightHost",
            statsFqcn = "io.legado.app.core.host.bridleweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brightauto",
            domain = "misc",
            displayName = "Brightauto",
            modelFqcn = "io.legado.app.core.host.brightauto.AutoState",
            hostFqcn = "io.legado.app.core.host.brightauto.BrightautoHost",
            statsFqcn = "io.legado.app.core.host.brightauto.BrightautoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brightblank",
            domain = "blank",
            displayName = "Brightblank",
            modelFqcn = "io.legado.app.core.host.brightblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.brightblank.BrightblankHost",
            statsFqcn = "io.legado.app.core.host.brightblank.BrightblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brightcurve",
            domain = "misc",
            displayName = "Brightcurve",
            modelFqcn = "io.legado.app.core.host.brightcurve.CurveParams",
            hostFqcn = "io.legado.app.core.host.brightcurve.BrightcurveHost",
            statsFqcn = "io.legado.app.core.host.brightcurve.BrightcurveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brightstep",
            domain = "step",
            displayName = "Brightstep",
            modelFqcn = "io.legado.app.core.host.brightstep.StepState",
            hostFqcn = "io.legado.app.core.host.brightstep.BrightstepHost",
            statsFqcn = "io.legado.app.core.host.brightstep.BrightstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brimringblank",
            domain = "blank",
            displayName = "Brimringblank",
            modelFqcn = "io.legado.app.core.host.brimringblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.brimringblank.BrimringblankHost",
            statsFqcn = "io.legado.app.core.host.brimringblank.BrimringblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brineblank",
            domain = "blank",
            displayName = "Brine Blank",
            modelFqcn = "io.legado.app.core.host.brineblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.brineblank.BrineBlankHost",
            statsFqcn = "io.legado.app.core.host.brineblank.BrineBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bristleform",
            domain = "form",
            displayName = "Bristleform",
            modelFqcn = "io.legado.app.core.host.bristleform.BristleformInput",
            hostFqcn = "io.legado.app.core.host.bristleform.BristleformHost",
            statsFqcn = "io.legado.app.core.host.bristleform.BristleformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadeblank",
            domain = "blank",
            displayName = "Brocadeblank",
            modelFqcn = "io.legado.app.core.host.brocadeblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.brocadeblank.BrocadeblankHost",
            statsFqcn = "io.legado.app.core.host.brocadeblank.BrocadeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadeform",
            domain = "form",
            displayName = "Brocade Form",
            modelFqcn = "io.legado.app.core.host.brocadeform.BrocadeFormModel",
            hostFqcn = "io.legado.app.core.host.brocadeform.BrocadeFormHost",
            statsFqcn = "io.legado.app.core.host.brocadeform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadegrid",
            domain = "misc",
            displayName = "Brocadegrid",
            modelFqcn = "io.legado.app.core.host.brocadegrid.GridReason",
            hostFqcn = "io.legado.app.core.host.brocadegrid.BrocadegridHost",
            statsFqcn = "io.legado.app.core.host.brocadegrid.BrocadegridStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadejoin",
            domain = "misc",
            displayName = "Brocadejoin",
            modelFqcn = "io.legado.app.core.host.brocadejoin.JoinReason",
            hostFqcn = "io.legado.app.core.host.brocadejoin.BrocadejoinHost",
            statsFqcn = "io.legado.app.core.host.brocadejoin.BrocadejoinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadestep",
            domain = "step",
            displayName = "Brocadestep",
            modelFqcn = "io.legado.app.core.host.brocadestep.StepReason",
            hostFqcn = "io.legado.app.core.host.brocadestep.BrocadestepHost",
            statsFqcn = "io.legado.app.core.host.brocadestep.BrocadestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brocadeweight",
            domain = "weight",
            displayName = "Brocade Weight",
            modelFqcn = "io.legado.app.core.host.brocadeweight.WeightMode",
            hostFqcn = "io.legado.app.core.host.brocadeweight.BrocadeWeightHost",
            statsFqcn = "io.legado.app.core.host.brocadeweight.BrocadeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bronzeblank",
            domain = "blank",
            displayName = "Bronzeblank",
            modelFqcn = "io.legado.app.core.host.bronzeblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.bronzeblank.BronzeblankHost",
            statsFqcn = "io.legado.app.core.host.bronzeblank.BronzeblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bronzemirrorform",
            domain = "form",
            displayName = "Mirror Form",
            modelFqcn = "io.legado.app.core.host.bronzemirrorform.MirrorFormModel",
            hostFqcn = "io.legado.app.core.host.bronzemirrorform.MirrorFormHost",
            statsFqcn = "io.legado.app.core.host.bronzemirrorform.MirrorFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bronzetripodform",
            domain = "form",
            displayName = "Bronze Tripod Form",
            modelFqcn = "io.legado.app.core.host.bronzetripodform.BronzeTripodFormModel",
            hostFqcn = "io.legado.app.core.host.bronzetripodform.BronzeTripodFormHost",
            statsFqcn = "io.legado.app.core.host.bronzetripodform.BronzeTripodFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brushshaftform",
            domain = "form",
            displayName = "Brushshaftform",
            modelFqcn = "io.legado.app.core.host.brushshaftform.FormReason",
            hostFqcn = "io.legado.app.core.host.brushshaftform.BrushshaftformHost",
            statsFqcn = "io.legado.app.core.host.brushshaftform.BrushshaftformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brushtip",
            domain = "misc",
            displayName = "Brushtip",
            modelFqcn = "io.legado.app.core.host.brushtip.StrokeSample",
            hostFqcn = "io.legado.app.core.host.brushtip.BrushtipHost",
            statsFqcn = "io.legado.app.core.host.brushtip.BrushtipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.brushwasherform",
            domain = "form",
            displayName = "Brush Washer",
            modelFqcn = "io.legado.app.core.host.brushwasherform.WasherErrorCode",
            hostFqcn = "io.legado.app.core.host.brushwasherform.BrushWasherHost",
            statsFqcn = "io.legado.app.core.host.brushwasherform.BrushWasherStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bucketstaveform",
            domain = "form",
            displayName = "Bucket Form",
            modelFqcn = "io.legado.app.core.host.bucketstaveform.BucketFormInput",
            hostFqcn = "io.legado.app.core.host.bucketstaveform.BucketFormHost",
            statsFqcn = "io.legado.app.core.host.bucketstaveform.BucketFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bucketstep",
            domain = "step",
            displayName = "Bucketstep",
            modelFqcn = "io.legado.app.core.host.bucketstep.BucketstepSpec",
            hostFqcn = "io.legado.app.core.host.bucketstep.BucketstepHost",
            statsFqcn = "io.legado.app.core.host.bucketstep.BucketstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.buoyancyweight",
            domain = "weight",
            displayName = "Buoyancy Weight",
            modelFqcn = "io.legado.app.core.host.buoyancyweight.BuoyancyWeightItem",
            hostFqcn = "io.legado.app.core.host.buoyancyweight.BuoyancyWeightHost",
            statsFqcn = "io.legado.app.core.host.buoyancyweight.BuoyancyWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.bushelstep",
            domain = "step",
            displayName = "Bushel Step",
            modelFqcn = "io.legado.app.core.host.bushelstep.BushelStepTier",
            hostFqcn = "io.legado.app.core.host.bushelstep.BushelStepHost",
            statsFqcn = "io.legado.app.core.host.bushelstep.BushelStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.butterblank",
            domain = "blank",
            displayName = "Butterblank",
            modelFqcn = "io.legado.app.core.host.butterblank.BlankResult",
            hostFqcn = "io.legado.app.core.host.butterblank.ButterblankHost",
            statsFqcn = "io.legado.app.core.host.butterblank.ButterblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.butterflyblank",
            domain = "blank",
            displayName = "Butterfly Blank",
            modelFqcn = "io.legado.app.core.host.butterflyblank.BlankPoint",
            hostFqcn = "io.legado.app.core.host.butterflyblank.ButterflyBlankHost",
            statsFqcn = "io.legado.app.core.host.butterflyblank.ButterflyBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.butterstep",
            domain = "step",
            displayName = "Butterstep",
            modelFqcn = "io.legado.app.core.host.butterstep.StepResult",
            hostFqcn = "io.legado.app.core.host.butterstep.ButterstepHost",
            statsFqcn = "io.legado.app.core.host.butterstep.ButterstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.butterweight",
            domain = "weight",
            displayName = "Butterweight",
            modelFqcn = "io.legado.app.core.host.butterweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.butterweight.ButterweightHost",
            statsFqcn = "io.legado.app.core.host.butterweight.ButterweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.butterwing",
            domain = "misc",
            displayName = "Butterwing",
            modelFqcn = "io.legado.app.core.host.butterwing.WingResult",
            hostFqcn = "io.legado.app.core.host.butterwing.ButterwingHost",
            statsFqcn = "io.legado.app.core.host.butterwing.ButterwingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cacheclean",
            domain = "misc",
            displayName = "Cache Clean",
            modelFqcn = "io.legado.app.core.host.cacheclean.CleanPhase",
            hostFqcn = "io.legado.app.core.host.cacheclean.CacheCleanHost",
            statsFqcn = "io.legado.app.core.host.cacheclean.CacheCleanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cacheevict",
            domain = "misc",
            displayName = "Cacheevict",
            modelFqcn = "io.legado.app.core.host.cacheevict.EvictReadState",
            hostFqcn = "io.legado.app.core.host.cacheevict.CacheevictHost",
            statsFqcn = "io.legado.app.core.host.cacheevict.EvictStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cacheledger",
            domain = "misc",
            displayName = "Cacheledger",
            modelFqcn = "io.legado.app.core.host.cacheledger.LedgerState",
            hostFqcn = "io.legado.app.core.host.cacheledger.CacheledgerHost",
            statsFqcn = "io.legado.app.core.host.cacheledger.LedgerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cachequota",
            domain = "misc",
            displayName = "Cachequota",
            modelFqcn = "io.legado.app.core.host.cachequota.QuotaBook",
            hostFqcn = "io.legado.app.core.host.cachequota.CachequotaHost",
            statsFqcn = "io.legado.app.core.host.cachequota.QuotaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cachewarm",
            domain = "misc",
            displayName = "Cachewarm",
            modelFqcn = "io.legado.app.core.host.cachewarm.WarmDirection",
            hostFqcn = "io.legado.app.core.host.cachewarm.CachewarmHost",
            statsFqcn = "io.legado.app.core.host.cachewarm.WarmStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cagedoorblank",
            domain = "blank",
            displayName = "Cagedoorblank",
            modelFqcn = "io.legado.app.core.host.cagedoorblank.CagedoorblankCase",
            hostFqcn = "io.legado.app.core.host.cagedoorblank.CagedoorblankHost",
            statsFqcn = "io.legado.app.core.host.cagedoorblank.CagedoorblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.caissonstep",
            domain = "step",
            displayName = "Caisson Step",
            modelFqcn = "io.legado.app.core.host.caissonstep.CaissonStepModel",
            hostFqcn = "io.legado.app.core.host.caissonstep.CaissonStepHost",
            statsFqcn = "io.legado.app.core.host.caissonstep.CaissonStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cakeform",
            domain = "form",
            displayName = "Cakeform",
            modelFqcn = "io.legado.app.core.host.cakeform.CakeformModel",
            hostFqcn = "io.legado.app.core.host.cakeform.CakeformHost",
            statsFqcn = "io.legado.app.core.host.cakeform.CakeformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.callusstep",
            domain = "step",
            displayName = "Callusstep",
            modelFqcn = "io.legado.app.core.host.callusstep.CallusStepStage",
            hostFqcn = "io.legado.app.core.host.callusstep.CallusstepHost",
            statsFqcn = "io.legado.app.core.host.callusstep.CallusstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.camdrivestep",
            domain = "step",
            displayName = "Cam Drive Step",
            modelFqcn = "io.legado.app.core.host.camdrivestep.CamDriveStep",
            hostFqcn = "io.legado.app.core.host.camdrivestep.CamDriveStepHost",
            statsFqcn = "io.legado.app.core.host.camdrivestep.CamDriveStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.camelliaform",
            domain = "form",
            displayName = "Camelliaform",
            modelFqcn = "io.legado.app.core.host.camelliaform.FormReason",
            hostFqcn = "io.legado.app.core.host.camelliaform.CamelliaformHost",
            statsFqcn = "io.legado.app.core.host.camelliaform.CamelliaformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.camphorboxform",
            domain = "form",
            displayName = "Camphor Box Form",
            modelFqcn = "io.legado.app.core.host.camphorboxform.CamphorBoxFace",
            hostFqcn = "io.legado.app.core.host.camphorboxform.CamphorBoxFormHost",
            statsFqcn = "io.legado.app.core.host.camphorboxform.CamphorBoxFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.canalform",
            domain = "form",
            displayName = "Canalform",
            modelFqcn = "io.legado.app.core.host.canalform.CanalFormReason",
            hostFqcn = "io.legado.app.core.host.canalform.CanalformHost",
            statsFqcn = "io.legado.app.core.host.canalform.CanalformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.candlestep",
            domain = "step",
            displayName = "Candle Step",
            modelFqcn = "io.legado.app.core.host.candlestep.CandleStepModel",
            hostFqcn = "io.legado.app.core.host.candlestep.CandleStepHost",
            statsFqcn = "io.legado.app.core.host.candlestep.CandleStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.candlestickform",
            domain = "form",
            displayName = "Candlestickform",
            modelFqcn = "io.legado.app.core.host.candlestickform.FormCode",
            hostFqcn = "io.legado.app.core.host.candlestickform.CandlestickformHost",
            statsFqcn = "io.legado.app.core.host.candlestickform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.canopytopblank",
            domain = "blank",
            displayName = "Canopytopblank",
            modelFqcn = "io.legado.app.core.host.canopytopblank.BlankDefect",
            hostFqcn = "io.legado.app.core.host.canopytopblank.CanopytopblankHost",
            statsFqcn = "io.legado.app.core.host.canopytopblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.capacweight",
            domain = "weight",
            displayName = "Capac Weight",
            modelFqcn = "io.legado.app.core.host.capacweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.capacweight.CapacWeightHost",
            statsFqcn = "io.legado.app.core.host.capacweight.CapacWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.caravanweight",
            domain = "weight",
            displayName = "Caravan Weight",
            modelFqcn = "io.legado.app.core.host.caravanweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.caravanweight.CaravanWeightHost",
            statsFqcn = "io.legado.app.core.host.caravanweight.CaravanWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.card",
            domain = "card",
            displayName = "card",
            modelFqcn = null,
            hostFqcn = null,
            statsFqcn = null,
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cardchainstep",
            domain = "step",
            displayName = "Cardchain Step",
            modelFqcn = "io.legado.app.core.host.cardchainstep.CardchainStage",
            hostFqcn = "io.legado.app.core.host.cardchainstep.CardchainStepHost",
            statsFqcn = "io.legado.app.core.host.cardchainstep.CardchainStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.carpetloomform",
            domain = "form",
            displayName = "Carpet Loom Form",
            modelFqcn = "io.legado.app.core.host.carpetloomform.CarpetLoomFormInput",
            hostFqcn = "io.legado.app.core.host.carpetloomform.CarpetLoomFormHost",
            statsFqcn = "io.legado.app.core.host.carpetloomform.CarpetLoomFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.carriageboxblank",
            domain = "blank",
            displayName = "Carriage Box Blank",
            modelFqcn = "io.legado.app.core.host.carriageboxblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.carriageboxblank.CarriageBoxBlankHost",
            statsFqcn = "io.legado.app.core.host.carriageboxblank.CarriageBoxBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cashweight",
            domain = "weight",
            displayName = "Cash Weight",
            modelFqcn = "io.legado.app.core.host.cashweight.CashWeightScheme",
            hostFqcn = "io.legado.app.core.host.cashweight.CashWeightHost",
            statsFqcn = "io.legado.app.core.host.cashweight.CashWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cassiablank",
            domain = "blank",
            displayName = "Cassiablank",
            modelFqcn = "io.legado.app.core.host.cassiablank.BlankReason",
            hostFqcn = "io.legado.app.core.host.cassiablank.CassiablankHost",
            statsFqcn = "io.legado.app.core.host.cassiablank.CassiablankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cassiaform",
            domain = "form",
            displayName = "Cassiaform",
            modelFqcn = "io.legado.app.core.host.cassiaform.FormReason",
            hostFqcn = "io.legado.app.core.host.cassiaform.CassiaformHost",
            statsFqcn = "io.legado.app.core.host.cassiaform.CassiaformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cassiastep",
            domain = "step",
            displayName = "Cassiastep",
            modelFqcn = "io.legado.app.core.host.cassiastep.StepReason",
            hostFqcn = "io.legado.app.core.host.cassiastep.CassiastepHost",
            statsFqcn = "io.legado.app.core.host.cassiastep.CassiastepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cassiaweight",
            domain = "weight",
            displayName = "Cassiaweight",
            modelFqcn = "io.legado.app.core.host.cassiaweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.cassiaweight.CassiaweightHost",
            statsFqcn = "io.legado.app.core.host.cassiaweight.CassiaweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.castmoldstep",
            domain = "step",
            displayName = "Cast Mold Step",
            modelFqcn = "io.legado.app.core.host.castmoldstep.CastMoldStepModel",
            hostFqcn = "io.legado.app.core.host.castmoldstep.CastMoldStepHost",
            statsFqcn = "io.legado.app.core.host.castmoldstep.CastMoldStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cauldronform",
            domain = "form",
            displayName = "Cauldron Form",
            modelFqcn = "io.legado.app.core.host.cauldronform.CauldronFormModel",
            hostFqcn = "io.legado.app.core.host.cauldronform.CauldronFormHost",
            statsFqcn = "io.legado.app.core.host.cauldronform.CauldronFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.causewayblank",
            domain = "blank",
            displayName = "Causeway Blank",
            modelFqcn = "io.legado.app.core.host.causewayblank.CausewayBlankModel",
            hostFqcn = "io.legado.app.core.host.causewayblank.CausewayBlankHost",
            statsFqcn = "io.legado.app.core.host.causewayblank.CausewayBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.censerform",
            domain = "form",
            displayName = "Censer Form",
            modelFqcn = "io.legado.app.core.host.censerform.CenserFormError",
            hostFqcn = "io.legado.app.core.host.censerform.CenserFormHost",
            statsFqcn = "io.legado.app.core.host.censerform.CenserFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chaffgateweight",
            domain = "weight",
            displayName = "Chaffgateweight",
            modelFqcn = "io.legado.app.core.host.chaffgateweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.chaffgateweight.ChaffgateweightHost",
            statsFqcn = "io.legado.app.core.host.chaffgateweight.ChaffgateweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapblank",
            domain = "blank",
            displayName = "Chapblank",
            modelFqcn = "io.legado.app.core.host.chapblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.chapblank.ChapblankHost",
            statsFqcn = "io.legado.app.core.host.chapblank.ChapblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapcurl",
            domain = "misc",
            displayName = "Chapcurl",
            modelFqcn = "io.legado.app.core.host.chapcurl.CurlDirection",
            hostFqcn = "io.legado.app.core.host.chapcurl.ChapcurlHost",
            statsFqcn = "io.legado.app.core.host.chapcurl.ChapcurlStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapfade",
            domain = "misc",
            displayName = "Chapfade",
            modelFqcn = "io.legado.app.core.host.chapfade.FadeEase",
            hostFqcn = "io.legado.app.core.host.chapfade.ChapfadeHost",
            statsFqcn = "io.legado.app.core.host.chapfade.ChapfadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapslide",
            domain = "misc",
            displayName = "Chapslide",
            modelFqcn = "io.legado.app.core.host.chapslide.SlideDirection",
            hostFqcn = "io.legado.app.core.host.chapslide.ChapslideHost",
            statsFqcn = "io.legado.app.core.host.chapslide.ChapslideStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapterbadge",
            domain = "misc",
            displayName = "Chapterbadge",
            modelFqcn = "io.legado.app.core.host.chapterbadge.BadgeStateBadge",
            hostFqcn = "io.legado.app.core.host.chapterbadge.ChapterbadgeHost",
            statsFqcn = "io.legado.app.core.host.chapterbadge.ChapterbadgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapterlistpane",
            domain = "misc",
            displayName = "Chapter List Pane",
            modelFqcn = "io.legado.app.core.host.chapterlistpane.ChapterMark",
            hostFqcn = "io.legado.app.core.host.chapterlistpane.ChapterListPaneHost",
            statsFqcn = "io.legado.app.core.host.chapterlistpane.ChapterListPaneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapterprefetch",
            domain = "misc",
            displayName = "Chapter Prefetch",
            modelFqcn = "io.legado.app.core.host.chapterprefetch.PrefetchState",
            hostFqcn = "io.legado.app.core.host.chapterprefetch.ChapterPrefetchHost",
            statsFqcn = "io.legado.app.core.host.chapterprefetch.ChapterPrefetchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapterpreview",
            domain = "misc",
            displayName = "Chapter Preview",
            modelFqcn = "io.legado.app.core.host.chapterpreview.PreviewEntry",
            hostFqcn = "io.legado.app.core.host.chapterpreview.ChapterPreviewHost",
            statsFqcn = "io.legado.app.core.host.chapterpreview.ChapterPreviewStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chapterrule",
            domain = "misc",
            displayName = "Chapterrule",
            modelFqcn = "io.legado.app.core.host.chapterrule.ChapterRuleStyle",
            hostFqcn = "io.legado.app.core.host.chapterrule.ChapterruleHost",
            statsFqcn = "io.legado.app.core.host.chapterrule.ChapterruleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.charcoalkilnform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.charcoalkilnform.FormCode",
            hostFqcn = "io.legado.app.core.host.charcoalkilnform.FormHost",
            statsFqcn = "io.legado.app.core.host.charcoalkilnform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.charcoalwweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.charcoalwweight.WeightCode",
            hostFqcn = "io.legado.app.core.host.charcoalwweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.charcoalwweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chimeframeform",
            domain = "form",
            displayName = "Chimeframe Form",
            modelFqcn = "io.legado.app.core.host.chimeframeform.ChimeframeFormModel",
            hostFqcn = "io.legado.app.core.host.chimeframeform.ChimeframeFormHost",
            statsFqcn = "io.legado.app.core.host.chimeframeform.ChimeframeFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chipspotblank",
            domain = "blank",
            displayName = "Chipspot Blank",
            modelFqcn = "io.legado.app.core.host.chipspotblank.ChipspotBlankModel",
            hostFqcn = "io.legado.app.core.host.chipspotblank.ChipspotBlankHost",
            statsFqcn = "io.legado.app.core.host.chipspotblank.ChipspotBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chiseltipblank",
            domain = "blank",
            displayName = "Chiseltip Blank",
            modelFqcn = "io.legado.app.core.host.chiseltipblank.ChiseltipBlankKind",
            hostFqcn = "io.legado.app.core.host.chiseltipblank.ChiseltipBlankHost",
            statsFqcn = "io.legado.app.core.host.chiseltipblank.ChiseltipBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chopcaseblank",
            domain = "blank",
            displayName = "Chop Case Blank",
            modelFqcn = "io.legado.app.core.host.chopcaseblank.ChopCaseBlankModel",
            hostFqcn = "io.legado.app.core.host.chopcaseblank.ChopCaseBlankHost",
            statsFqcn = "io.legado.app.core.host.chopcaseblank.ChopCaseBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chopstickform",
            domain = "form",
            displayName = "Chopstick Form",
            modelFqcn = "io.legado.app.core.host.chopstickform.ChopstickFormModel",
            hostFqcn = "io.legado.app.core.host.chopstickform.ChopstickFormHost",
            statsFqcn = "io.legado.app.core.host.chopstickform.ChopstickFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chronoband",
            domain = "misc",
            displayName = "Chronoband",
            modelFqcn = "io.legado.app.core.host.chronoband.BandRange",
            hostFqcn = "io.legado.app.core.host.chronoband.ChronobandHost",
            statsFqcn = "io.legado.app.core.host.chronoband.ChronobandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chronomap",
            domain = "map",
            displayName = "Chronomap",
            modelFqcn = "io.legado.app.core.host.chronomap.MapEvent",
            hostFqcn = "io.legado.app.core.host.chronomap.ChronomapHost",
            statsFqcn = "io.legado.app.core.host.chronomap.ChronomapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chronomark",
            domain = "misc",
            displayName = "Chronomark",
            modelFqcn = "io.legado.app.core.host.chronomark.EraSegment",
            hostFqcn = "io.legado.app.core.host.chronomark.ChronomarkHost",
            statsFqcn = "io.legado.app.core.host.chronomark.ChronomarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chronoscan",
            domain = "misc",
            displayName = "Chronoscan",
            modelFqcn = "io.legado.app.core.host.chronoscan.ScanEvent",
            hostFqcn = "io.legado.app.core.host.chronoscan.ChronoscanHost",
            statsFqcn = "io.legado.app.core.host.chronoscan.ChronoscanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chrysanthblank",
            domain = "blank",
            displayName = "Chrysanthblank",
            modelFqcn = "io.legado.app.core.host.chrysanthblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.chrysanthblank.ChrysanthblankHost",
            statsFqcn = "io.legado.app.core.host.chrysanthblank.ChrysanthblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chrysoblank",
            domain = "blank",
            displayName = "Chrysoblank",
            modelFqcn = "io.legado.app.core.host.chrysoblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.chrysoblank.ChrysoblankHost",
            statsFqcn = "io.legado.app.core.host.chrysoblank.ChrysoblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chrysopetal",
            domain = "misc",
            displayName = "Chrysopetal",
            modelFqcn = "io.legado.app.core.host.chrysopetal.PetalReason",
            hostFqcn = "io.legado.app.core.host.chrysopetal.ChrysopetalHost",
            statsFqcn = "io.legado.app.core.host.chrysopetal.ChrysopetalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chrysostep",
            domain = "step",
            displayName = "Chrysostep",
            modelFqcn = "io.legado.app.core.host.chrysostep.RingReason",
            hostFqcn = "io.legado.app.core.host.chrysostep.ChrysostepHost",
            statsFqcn = "io.legado.app.core.host.chrysostep.ChrysostepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.chrysoweight",
            domain = "weight",
            displayName = "Chrysoweight",
            modelFqcn = "io.legado.app.core.host.chrysoweight.PressReason",
            hostFqcn = "io.legado.app.core.host.chrysoweight.ChrysoweightHost",
            statsFqcn = "io.legado.app.core.host.chrysoweight.ChrysoweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.citywallform",
            domain = "form",
            displayName = "Citywall Form",
            modelFqcn = "io.legado.app.core.host.citywallform.CitywallFormPoint",
            hostFqcn = "io.legado.app.core.host.citywallform.CitywallFormHost",
            statsFqcn = "io.legado.app.core.host.citywallform.CitywallFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.claritysortweight",
            domain = "weight",
            displayName = "Claritysortweight",
            modelFqcn = "io.legado.app.core.host.claritysortweight.WeightItem",
            hostFqcn = "io.legado.app.core.host.claritysortweight.ClaritysortweightHost",
            statsFqcn = "io.legado.app.core.host.claritysortweight.ClaritysortweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.claymodelstep",
            domain = "step",
            displayName = "Claymodel Step",
            modelFqcn = "io.legado.app.core.host.claymodelstep.ClaystepBounds",
            hostFqcn = "io.legado.app.core.host.claymodelstep.ClaymodelStepHost",
            statsFqcn = "io.legado.app.core.host.claymodelstep.ClaymodelStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.claystampblank",
            domain = "blank",
            displayName = "Claystamp Blank",
            modelFqcn = "io.legado.app.core.host.claystampblank.BlankBounds",
            hostFqcn = "io.legado.app.core.host.claystampblank.ClaystampBlankHost",
            statsFqcn = "io.legado.app.core.host.claystampblank.ClaystampBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cleanweight",
            domain = "weight",
            displayName = "Clean Weight",
            modelFqcn = "io.legado.app.core.host.cleanweight.CleanItem",
            hostFqcn = "io.legado.app.core.host.cleanweight.CleanWeightHost",
            statsFqcn = "io.legado.app.core.host.cleanweight.CleanWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clepsydraform",
            domain = "form",
            displayName = "Form",
            modelFqcn = "io.legado.app.core.host.clepsydraform.FormCode",
            hostFqcn = "io.legado.app.core.host.clepsydraform.FormHost",
            statsFqcn = "io.legado.app.core.host.clepsydraform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cliffstep",
            domain = "step",
            displayName = "Cliff Step",
            modelFqcn = "io.legado.app.core.host.cliffstep.StepLevel",
            hostFqcn = "io.legado.app.core.host.cliffstep.CliffStepHost",
            statsFqcn = "io.legado.app.core.host.cliffstep.CliffStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.climbloadweight",
            domain = "weight",
            displayName = "Climb Load Weight",
            modelFqcn = "io.legado.app.core.host.climbloadweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.climbloadweight.ClimbLoadWeightHost",
            statsFqcn = "io.legado.app.core.host.climbloadweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clipblank",
            domain = "blank",
            displayName = "Clipblank",
            modelFqcn = "io.legado.app.core.host.clipblank.BlankOut",
            hostFqcn = "io.legado.app.core.host.clipblank.ClipblankHost",
            statsFqcn = "io.legado.app.core.host.clipblank.ClipblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clipfmt",
            domain = "misc",
            displayName = "Clipfmt",
            modelFqcn = "io.legado.app.core.host.clipfmt.FormatInput",
            hostFqcn = "io.legado.app.core.host.clipfmt.ClipfmtHost",
            statsFqcn = "io.legado.app.core.host.clipfmt.ClipfmtStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clipslot",
            domain = "misc",
            displayName = "Clipslot",
            modelFqcn = "io.legado.app.core.host.clipslot.SlotPiece",
            hostFqcn = "io.legado.app.core.host.clipslot.ClipslotHost",
            statsFqcn = "io.legado.app.core.host.clipslot.ClipslotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cliptrunc",
            domain = "misc",
            displayName = "Cliptrunc",
            modelFqcn = "io.legado.app.core.host.cliptrunc.TruncOut",
            hostFqcn = "io.legado.app.core.host.cliptrunc.CliptruncHost",
            statsFqcn = "io.legado.app.core.host.cliptrunc.CliptruncStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clogform",
            domain = "form",
            displayName = "Clog Form",
            modelFqcn = "io.legado.app.core.host.clogform.FormCode",
            hostFqcn = "io.legado.app.core.host.clogform.ClogFormHost",
            statsFqcn = "io.legado.app.core.host.clogform.ClogFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.clothshoeform",
            domain = "form",
            displayName = "Clothshoeform",
            modelFqcn = "io.legado.app.core.host.clothshoeform.ClothshoeformInput",
            hostFqcn = "io.legado.app.core.host.clothshoeform.ClothshoeformHost",
            statsFqcn = "io.legado.app.core.host.clothshoeform.ClothshoeformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cloudblank",
            domain = "blank",
            displayName = "Cloud Blank",
            modelFqcn = "io.legado.app.core.host.cloudblank.CloudBlankModel",
            hostFqcn = "io.legado.app.core.host.cloudblank.CloudBlankHost",
            statsFqcn = "io.legado.app.core.host.cloudblank.CloudBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cloudloop",
            domain = "misc",
            displayName = "Cloud Loop",
            modelFqcn = "io.legado.app.core.host.cloudloop.CloudLoopModel",
            hostFqcn = "io.legado.app.core.host.cloudloop.CloudLoopHost",
            statsFqcn = "io.legado.app.core.host.cloudloop.CloudLoopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cloudstep",
            domain = "step",
            displayName = "Cloud Step",
            modelFqcn = "io.legado.app.core.host.cloudstep.CloudStepModel",
            hostFqcn = "io.legado.app.core.host.cloudstep.CloudStepHost",
            statsFqcn = "io.legado.app.core.host.cloudstep.CloudStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cloudweight",
            domain = "weight",
            displayName = "Cloud Weight",
            modelFqcn = "io.legado.app.core.host.cloudweight.CloudWeightModel",
            hostFqcn = "io.legado.app.core.host.cloudweight.CloudWeightHost",
            statsFqcn = "io.legado.app.core.host.cloudweight.CloudWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cocoonboilstep",
            domain = "step",
            displayName = "Cocoon Boil",
            modelFqcn = "io.legado.app.core.host.cocoonboilstep.CocoonBoilModel",
            hostFqcn = "io.legado.app.core.host.cocoonboilstep.CocoonBoilHost",
            statsFqcn = "io.legado.app.core.host.cocoonboilstep.CocoonBoilStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.coilbindstep",
            domain = "step",
            displayName = "Coil Bind",
            modelFqcn = "io.legado.app.core.host.coilbindstep.CoilBindStepInput",
            hostFqcn = "io.legado.app.core.host.coilbindstep.CoilBindHost",
            statsFqcn = "io.legado.app.core.host.coilbindstep.CoilBindStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.coinageform",
            domain = "form",
            displayName = "Coinage Form",
            modelFqcn = "io.legado.app.core.host.coinageform.CoinageMaterial",
            hostFqcn = "io.legado.app.core.host.coinageform.CoinageFormHost",
            statsFqcn = "io.legado.app.core.host.coinageform.CoinageFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.colonnadeform",
            domain = "form",
            displayName = "Colonnade Form",
            modelFqcn = "io.legado.app.core.host.colonnadeform.FormCode",
            hostFqcn = "io.legado.app.core.host.colonnadeform.ColonnadeFormHost",
            statsFqcn = "io.legado.app.core.host.colonnadeform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.colorfastweight",
            domain = "weight",
            displayName = "Colorfastweight",
            modelFqcn = "io.legado.app.core.host.colorfastweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.colorfastweight.ColorfastweightHost",
            statsFqcn = "io.legado.app.core.host.colorfastweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.combweight",
            domain = "weight",
            displayName = "Combweight",
            modelFqcn = "io.legado.app.core.host.combweight.CombweightModel",
            hostFqcn = "io.legado.app.core.host.combweight.CombweightHost",
            statsFqcn = "io.legado.app.core.host.combweight.CombweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cometform",
            domain = "form",
            displayName = "Comet Form",
            modelFqcn = "io.legado.app.core.host.cometform.CometObservation",
            hostFqcn = "io.legado.app.core.host.cometform.CometFormHost",
            statsFqcn = "io.legado.app.core.host.cometform.CometFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.compassdialform",
            domain = "form",
            displayName = "Compass Dial Form",
            modelFqcn = "io.legado.app.core.host.compassdialform.CompassDialFormSpec",
            hostFqcn = "io.legado.app.core.host.compassdialform.CompassDialFormHost",
            statsFqcn = "io.legado.app.core.host.compassdialform.CompassDialFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.copperredstep",
            domain = "step",
            displayName = "Copper Red Step",
            modelFqcn = "io.legado.app.core.host.copperredstep.CopperRedStep",
            hostFqcn = "io.legado.app.core.host.copperredstep.CopperRedStepHost",
            statsFqcn = "io.legado.app.core.host.copperredstep.CopperRedStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cordbundleweight",
            domain = "weight",
            displayName = "Cord Bundle Weight",
            modelFqcn = "io.legado.app.core.host.cordbundleweight.Preservation",
            hostFqcn = "io.legado.app.core.host.cordbundleweight.CordBundleWeightHost",
            statsFqcn = "io.legado.app.core.host.cordbundleweight.CordBundleWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cornerblank",
            domain = "blank",
            displayName = "Cornerblank",
            modelFqcn = "io.legado.app.core.host.cornerblank.CornerblankInput",
            hostFqcn = "io.legado.app.core.host.cornerblank.CornerblankHost",
            statsFqcn = "io.legado.app.core.host.cornerblank.CornerblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cornerfold",
            domain = "misc",
            displayName = "Cornerfold",
            modelFqcn = "io.legado.app.core.host.cornerfold.CornerfoldInput",
            hostFqcn = "io.legado.app.core.host.cornerfold.CornerfoldHost",
            statsFqcn = "io.legado.app.core.host.cornerfold.CornerfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cornerguard",
            domain = "misc",
            displayName = "Cornerguard",
            modelFqcn = "io.legado.app.core.host.cornerguard.CornerguardInput",
            hostFqcn = "io.legado.app.core.host.cornerguard.CornerguardHost",
            statsFqcn = "io.legado.app.core.host.cornerguard.CornerguardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cornerwear",
            domain = "misc",
            displayName = "Cornerwear",
            modelFqcn = "io.legado.app.core.host.cornerwear.CornerwearInput",
            hostFqcn = "io.legado.app.core.host.cornerwear.CornerwearHost",
            statsFqcn = "io.legado.app.core.host.cornerwear.CornerwearStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.corridorweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.corridorweight.WeightCode",
            hostFqcn = "io.legado.app.core.host.corridorweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.corridorweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.countingrodform",
            domain = "form",
            displayName = "Countingrodform",
            modelFqcn = "io.legado.app.core.host.countingrodform.FormLimits",
            hostFqcn = "io.legado.app.core.host.countingrodform.CountingrodformHost",
            statsFqcn = "io.legado.app.core.host.countingrodform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.courierform",
            domain = "form",
            displayName = "Courier Form",
            modelFqcn = "io.legado.app.core.host.courierform.FormRoute",
            hostFqcn = "io.legado.app.core.host.courierform.CourierFormHost",
            statsFqcn = "io.legado.app.core.host.courierform.CourierFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.courtwallform",
            domain = "form",
            displayName = "Courtwall Form",
            modelFqcn = "io.legado.app.core.host.courtwallform.FormSpec",
            hostFqcn = "io.legado.app.core.host.courtwallform.CourtwallFormHost",
            statsFqcn = "io.legado.app.core.host.courtwallform.CourtwallFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.courtyardblank",
            domain = "blank",
            displayName = "Courtyard Blank",
            modelFqcn = "io.legado.app.core.host.courtyardblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.courtyardblank.CourtyardBlankHost",
            statsFqcn = "io.legado.app.core.host.courtyardblank.CourtyardBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.coverblank",
            domain = "blank",
            displayName = "Coverblank",
            modelFqcn = "io.legado.app.core.host.coverblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.coverblank.CoverblankHost",
            statsFqcn = "io.legado.app.core.host.coverblank.CoverblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.covercache",
            domain = "misc",
            displayName = "Covercache",
            modelFqcn = "io.legado.app.core.host.covercache.CoverKey",
            hostFqcn = "io.legado.app.core.host.covercache.CovercacheHost",
            statsFqcn = "io.legado.app.core.host.covercache.CovercacheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.coverfallback",
            domain = "misc",
            displayName = "Coverfallback",
            modelFqcn = "io.legado.app.core.host.coverfallback.GlyphShape",
            hostFqcn = "io.legado.app.core.host.coverfallback.CoverfallbackHost",
            statsFqcn = "io.legado.app.core.host.coverfallback.CoverfallbackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.coverfit",
            domain = "misc",
            displayName = "Coverfit",
            modelFqcn = "io.legado.app.core.host.coverfit.FitMode",
            hostFqcn = "io.legado.app.core.host.coverfit.CoverfitHost",
            statsFqcn = "io.legado.app.core.host.coverfit.CoverfitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cpcaxis",
            domain = "misc",
            displayName = "Cpcaxis",
            modelFqcn = "io.legado.app.core.host.cpcaxis.AxisQuery",
            hostFqcn = "io.legado.app.core.host.cpcaxis.CpcaxisHost",
            statsFqcn = "io.legado.app.core.host.cpcaxis.CpcaxisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cpcbase",
            domain = "misc",
            displayName = "Cpcbase",
            modelFqcn = "io.legado.app.core.host.cpcbase.BasePolygon",
            hostFqcn = "io.legado.app.core.host.cpcbase.CpcbaseHost",
            statsFqcn = "io.legado.app.core.host.cpcbase.CpcbaseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cpcblank",
            domain = "blank",
            displayName = "Cpcblank",
            modelFqcn = "io.legado.app.core.host.cpcblank.BlankQuery",
            hostFqcn = "io.legado.app.core.host.cpcblank.CpcblankHost",
            statsFqcn = "io.legado.app.core.host.cpcblank.CpcblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cpcsection",
            domain = "misc",
            displayName = "Cpcsection",
            modelFqcn = "io.legado.app.core.host.cpcsection.SectionQuery",
            hostFqcn = "io.legado.app.core.host.cpcsection.CpcsectionHost",
            statsFqcn = "io.legado.app.core.host.cpcsection.CpcsectionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crackblank",
            domain = "blank",
            displayName = "Crackblank",
            modelFqcn = "io.legado.app.core.host.crackblank.CrackblankResult",
            hostFqcn = "io.legado.app.core.host.crackblank.CrackblankHost",
            statsFqcn = "io.legado.app.core.host.crackblank.CrackblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crackfill",
            domain = "misc",
            displayName = "Crackfill",
            modelFqcn = "io.legado.app.core.host.crackfill.CrackfillResult",
            hostFqcn = "io.legado.app.core.host.crackfill.CrackfillHost",
            statsFqcn = "io.legado.app.core.host.crackfill.CrackfillStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crackfork",
            domain = "misc",
            displayName = "Crackfork",
            modelFqcn = "io.legado.app.core.host.crackfork.CrackforkResult",
            hostFqcn = "io.legado.app.core.host.crackfork.CrackforkHost",
            statsFqcn = "io.legado.app.core.host.crackfork.CrackforkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crackleblank",
            domain = "blank",
            displayName = "Crackle Blank",
            modelFqcn = "io.legado.app.core.host.crackleblank.CrackleBlankKind",
            hostFqcn = "io.legado.app.core.host.crackleblank.CrackleBlankHost",
            statsFqcn = "io.legado.app.core.host.crackleblank.CrackleBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crackwidth",
            domain = "misc",
            displayName = "Crackwidth",
            modelFqcn = "io.legado.app.core.host.crackwidth.CrackwidthResult",
            hostFqcn = "io.legado.app.core.host.crackwidth.CrackwidthHost",
            statsFqcn = "io.legado.app.core.host.crackwidth.CrackwidthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.craneblank",
            domain = "blank",
            displayName = "Crane Blank",
            modelFqcn = "io.legado.app.core.host.craneblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.craneblank.CraneBlankHost",
            statsFqcn = "io.legado.app.core.host.craneblank.CraneBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.craneform",
            domain = "form",
            displayName = "Crane Form",
            modelFqcn = "io.legado.app.core.host.craneform.PoseSample",
            hostFqcn = "io.legado.app.core.host.craneform.CraneFormHost",
            statsFqcn = "io.legado.app.core.host.craneform.CraneFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cranestep",
            domain = "step",
            displayName = "Crane Step",
            modelFqcn = "io.legado.app.core.host.cranestep.CraneStepResult",
            hostFqcn = "io.legado.app.core.host.cranestep.CraneStepHost",
            statsFqcn = "io.legado.app.core.host.cranestep.CraneStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.craneweight",
            domain = "weight",
            displayName = "Crane Weight",
            modelFqcn = "io.legado.app.core.host.craneweight.CraneWeightResult",
            hostFqcn = "io.legado.app.core.host.craneweight.CraneWeightHost",
            statsFqcn = "io.legado.app.core.host.craneweight.CraneWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cranewing",
            domain = "misc",
            displayName = "Crane Wing",
            modelFqcn = "io.legado.app.core.host.cranewing.CraneWingResult",
            hostFqcn = "io.legado.app.core.host.cranewing.CraneWingHost",
            statsFqcn = "io.legado.app.core.host.cranewing.CraneWingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crazingblank",
            domain = "blank",
            displayName = "Crazingblank",
            modelFqcn = "io.legado.app.core.host.crazingblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.crazingblank.CrazingblankHost",
            statsFqcn = "io.legado.app.core.host.crazingblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.creaseblank",
            domain = "blank",
            displayName = "Creaseblank",
            modelFqcn = "io.legado.app.core.host.creaseblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.creaseblank.CreaseblankHost",
            statsFqcn = "io.legado.app.core.host.creaseblank.CreaseblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.creasedepth",
            domain = "misc",
            displayName = "Creasedepth",
            modelFqcn = "io.legado.app.core.host.creasedepth.DepthInput",
            hostFqcn = "io.legado.app.core.host.creasedepth.CreasedepthHost",
            statsFqcn = "io.legado.app.core.host.creasedepth.CreasedepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.creasefade",
            domain = "misc",
            displayName = "Creasefade",
            modelFqcn = "io.legado.app.core.host.creasefade.FadeResult",
            hostFqcn = "io.legado.app.core.host.creasefade.CreasefadeHost",
            statsFqcn = "io.legado.app.core.host.creasefade.CreasefadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.creasemap",
            domain = "map",
            displayName = "Creasemap",
            modelFqcn = "io.legado.app.core.host.creasemap.MapCanvas",
            hostFqcn = "io.legado.app.core.host.creasemap.CreasemapHost",
            statsFqcn = "io.legado.app.core.host.creasemap.CreasemapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crossbowform",
            domain = "form",
            displayName = "Crossbowform",
            modelFqcn = "io.legado.app.core.host.crossbowform.CrossbowformModel",
            hostFqcn = "io.legado.app.core.host.crossbowform.CrossbowformHost",
            statsFqcn = "io.legado.app.core.host.crossbowform.CrossbowformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.crucibleform",
            domain = "form",
            displayName = "Crucibleform",
            modelFqcn = "io.legado.app.core.host.crucibleform.FormErrorCode",
            hostFqcn = "io.legado.app.core.host.crucibleform.CrucibleformHost",
            statsFqcn = "io.legado.app.core.host.crucibleform.CrucibleformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cuppastep",
            domain = "step",
            displayName = "Cuppastep",
            modelFqcn = "io.legado.app.core.host.cuppastep.StepCode",
            hostFqcn = "io.legado.app.core.host.cuppastep.CuppastepHost",
            statsFqcn = "io.legado.app.core.host.cuppastep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.curdlewweight",
            domain = "weight",
            displayName = "Curdlew",
            modelFqcn = "io.legado.app.core.host.curdlewweight.CurdlewScheme",
            hostFqcn = "io.legado.app.core.host.curdlewweight.CurdlewHost",
            statsFqcn = "io.legado.app.core.host.curdlewweight.CurdlewStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.curlblank",
            domain = "blank",
            displayName = "Curlblank",
            modelFqcn = "io.legado.app.core.host.curlblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.curlblank.CurlblankHost",
            statsFqcn = "io.legado.app.core.host.curlblank.CurlblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.curlbody",
            domain = "misc",
            displayName = "Curlbody",
            modelFqcn = "io.legado.app.core.host.curlbody.BodyReason",
            hostFqcn = "io.legado.app.core.host.curlbody.CurlbodyHost",
            statsFqcn = "io.legado.app.core.host.curlbody.CurlbodyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.curlstep",
            domain = "step",
            displayName = "Curlstep",
            modelFqcn = "io.legado.app.core.host.curlstep.StepReason",
            hostFqcn = "io.legado.app.core.host.curlstep.CurlstepHost",
            statsFqcn = "io.legado.app.core.host.curlstep.CurlstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.curlweight",
            domain = "weight",
            displayName = "Curlweight",
            modelFqcn = "io.legado.app.core.host.curlweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.curlweight.CurlweightHost",
            statsFqcn = "io.legado.app.core.host.curlweight.CurlweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cutblank",
            domain = "blank",
            displayName = "Cutblank",
            modelFqcn = "io.legado.app.core.host.cutblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.cutblank.CutblankHost",
            statsFqcn = "io.legado.app.core.host.cutblank.CutblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cutlabel",
            domain = "misc",
            displayName = "Cutlabel",
            modelFqcn = "io.legado.app.core.host.cutlabel.LabelSlot",
            hostFqcn = "io.legado.app.core.host.cutlabel.CutlabelHost",
            statsFqcn = "io.legado.app.core.host.cutlabel.CutlabelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cutreach",
            domain = "misc",
            displayName = "Cutreach",
            modelFqcn = "io.legado.app.core.host.cutreach.ReachSlot",
            hostFqcn = "io.legado.app.core.host.cutreach.CutreachHost",
            statsFqcn = "io.legado.app.core.host.cutreach.CutreachStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.cutstep",
            domain = "step",
            displayName = "Cutstep",
            modelFqcn = "io.legado.app.core.host.cutstep.StepTier",
            hostFqcn = "io.legado.app.core.host.cutstep.CutstepHost",
            statsFqcn = "io.legado.app.core.host.cutstep.CutstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dancesleeveform",
            domain = "form",
            displayName = "Dance Sleeve Form",
            modelFqcn = "io.legado.app.core.host.dancesleeveform.DanceSleeveFormInput",
            hostFqcn = "io.legado.app.core.host.dancesleeveform.DanceSleeveFormHost",
            statsFqcn = "io.legado.app.core.host.dancesleeveform.DanceSleeveFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daphneblank",
            domain = "blank",
            displayName = "Daphneblank",
            modelFqcn = "io.legado.app.core.host.daphneblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.daphneblank.DaphneblankHost",
            statsFqcn = "io.legado.app.core.host.daphneblank.DaphneblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daphneform",
            domain = "form",
            displayName = "Daphneform",
            modelFqcn = "io.legado.app.core.host.daphneform.FormReason",
            hostFqcn = "io.legado.app.core.host.daphneform.DaphneformHost",
            statsFqcn = "io.legado.app.core.host.daphneform.DaphneformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daphnestep",
            domain = "step",
            displayName = "Daphnestep",
            modelFqcn = "io.legado.app.core.host.daphnestep.StepReason",
            hostFqcn = "io.legado.app.core.host.daphnestep.DaphnestepHost",
            statsFqcn = "io.legado.app.core.host.daphnestep.DaphnestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daphneweight",
            domain = "weight",
            displayName = "Daphneweight",
            modelFqcn = "io.legado.app.core.host.daphneweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.daphneweight.DaphneweightHost",
            statsFqcn = "io.legado.app.core.host.daphneweight.DaphneweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dawnblank",
            domain = "blank",
            displayName = "Solar Blank",
            modelFqcn = "io.legado.app.core.host.dawnblank.BlankCategory",
            hostFqcn = "io.legado.app.core.host.dawnblank.SolarBlankHost",
            statsFqcn = "io.legado.app.core.host.dawnblank.SolarBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dawnform",
            domain = "form",
            displayName = "Dawnform",
            modelFqcn = "io.legado.app.core.host.dawnform.SolarSample",
            hostFqcn = "io.legado.app.core.host.dawnform.DawnformHost",
            statsFqcn = "io.legado.app.core.host.dawnform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daylilyblank",
            domain = "blank",
            displayName = "Daylilyblank",
            modelFqcn = "io.legado.app.core.host.daylilyblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.daylilyblank.DaylilyblankHost",
            statsFqcn = "io.legado.app.core.host.daylilyblank.DaylilyblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daylilyform",
            domain = "form",
            displayName = "Daylilyform",
            modelFqcn = "io.legado.app.core.host.daylilyform.FormReason",
            hostFqcn = "io.legado.app.core.host.daylilyform.DaylilyformHost",
            statsFqcn = "io.legado.app.core.host.daylilyform.DaylilyformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daylilystem",
            domain = "misc",
            displayName = "Daylilystem",
            modelFqcn = "io.legado.app.core.host.daylilystem.StemReason",
            hostFqcn = "io.legado.app.core.host.daylilystem.DaylilystemHost",
            statsFqcn = "io.legado.app.core.host.daylilystem.DaylilystemStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.daylilyweight",
            domain = "weight",
            displayName = "Daylilyweight",
            modelFqcn = "io.legado.app.core.host.daylilyweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.daylilyweight.DaylilyweightHost",
            statsFqcn = "io.legado.app.core.host.daylilyweight.DaylilyweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.deckleblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.deckleblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.deckleblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.deckleblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.deckleedge",
            domain = "misc",
            displayName = "Edge",
            modelFqcn = "io.legado.app.core.host.deckleedge.EdgeState",
            hostFqcn = "io.legado.app.core.host.deckleedge.EdgeHost",
            statsFqcn = "io.legado.app.core.host.deckleedge.EdgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.decklerough",
            domain = "misc",
            displayName = "Rough",
            modelFqcn = "io.legado.app.core.host.decklerough.RoughState",
            hostFqcn = "io.legado.app.core.host.decklerough.RoughHost",
            statsFqcn = "io.legado.app.core.host.decklerough.RoughStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.decklewash",
            domain = "misc",
            displayName = "Wash",
            modelFqcn = "io.legado.app.core.host.decklewash.WashState",
            hostFqcn = "io.legado.app.core.host.decklewash.WashHost",
            statsFqcn = "io.legado.app.core.host.decklewash.WashStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.deltaform",
            domain = "form",
            displayName = "Delta Form",
            modelFqcn = "io.legado.app.core.host.deltaform.DeltaGeoPoint",
            hostFqcn = "io.legado.app.core.host.deltaform.DeltaFormHost",
            statsFqcn = "io.legado.app.core.host.deltaform.DeltaFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dengsteelyform",
            domain = "form",
            displayName = "Deng Steely",
            modelFqcn = "io.legado.app.core.host.dengsteelyform.DengSteelyModel",
            hostFqcn = "io.legado.app.core.host.dengsteelyform.DengSteelyHost",
            statsFqcn = "io.legado.app.core.host.dengsteelyform.DengSteelyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.depthweight",
            domain = "weight",
            displayName = "Depth Weight",
            modelFqcn = "io.legado.app.core.host.depthweight.DepthWeightItem",
            hostFqcn = "io.legado.app.core.host.depthweight.DepthWeightHost",
            statsFqcn = "io.legado.app.core.host.depthweight.DepthWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.deskstoneblank",
            domain = "blank",
            displayName = "Deskstoneblank",
            modelFqcn = "io.legado.app.core.host.deskstoneblank.DeskstoneblankModel",
            hostFqcn = "io.legado.app.core.host.deskstoneblank.DeskstoneblankHost",
            statsFqcn = "io.legado.app.core.host.deskstoneblank.DeskstoneblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.detailanchor",
            domain = "misc",
            displayName = "Detailanchor",
            modelFqcn = "io.legado.app.core.host.detailanchor.AnchorSnapshot",
            hostFqcn = "io.legado.app.core.host.detailanchor.DetailanchorHost",
            statsFqcn = "io.legado.app.core.host.detailanchor.DetailanchorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.detailfeed",
            domain = "misc",
            displayName = "Detailfeed",
            modelFqcn = "io.legado.app.core.host.detailfeed.FeedKind",
            hostFqcn = "io.legado.app.core.host.detailfeed.DetailfeedHost",
            statsFqcn = "io.legado.app.core.host.detailfeed.DetailfeedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.detailfold",
            domain = "misc",
            displayName = "Detailfold",
            modelFqcn = "io.legado.app.core.host.detailfold.FoldSnapshot",
            hostFqcn = "io.legado.app.core.host.detailfold.DetailfoldHost",
            statsFqcn = "io.legado.app.core.host.detailfold.DetailfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.detailstage",
            domain = "misc",
            displayName = "Detailstage",
            modelFqcn = "io.legado.app.core.host.detailstage.DetailstageStage",
            hostFqcn = "io.legado.app.core.host.detailstage.DetailstageHost",
            statsFqcn = "io.legado.app.core.host.detailstage.DetailstageStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dianstep",
            domain = "step",
            displayName = "Ink Grade",
            modelFqcn = "io.legado.app.core.host.dianstep.StepErrorCode",
            hostFqcn = "io.legado.app.core.host.dianstep.InkGradeHost",
            statsFqcn = "io.legado.app.core.host.dianstep.InkGradeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dianweight",
            domain = "weight",
            displayName = "Dianweight",
            modelFqcn = "io.legado.app.core.host.dianweight.PaperFiber",
            hostFqcn = "io.legado.app.core.host.dianweight.DianweightHost",
            statsFqcn = "io.legado.app.core.host.dianweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dicfuzzy",
            domain = "misc",
            displayName = "Dicfuzzy",
            modelFqcn = "io.legado.app.core.host.dicfuzzy.FuzzyEntry",
            hostFqcn = "io.legado.app.core.host.dicfuzzy.DicfuzzyHost",
            statsFqcn = "io.legado.app.core.host.dicfuzzy.DicfuzzyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dicnote",
            domain = "note",
            displayName = "Dicnote",
            modelFqcn = "io.legado.app.core.host.dicnote.NoteEntry",
            hostFqcn = "io.legado.app.core.host.dicnote.DicnoteHost",
            statsFqcn = "io.legado.app.core.host.dicnote.DicnoteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dicrank",
            domain = "rank",
            displayName = "Dicrank",
            modelFqcn = "io.legado.app.core.host.dicrank.PosTag",
            hostFqcn = "io.legado.app.core.host.dicrank.DicrankHost",
            statsFqcn = "io.legado.app.core.host.dicrank.DicrankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dicscan",
            domain = "misc",
            displayName = "Dicscan",
            modelFqcn = "io.legado.app.core.host.dicscan.ScanSide",
            hostFqcn = "io.legado.app.core.host.dicscan.DicscanHost",
            statsFqcn = "io.legado.app.core.host.dicscan.DicscanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictblank",
            domain = "blank",
            displayName = "Dictblank",
            modelFqcn = "io.legado.app.core.host.dictblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.dictblank.DictblankHost",
            statsFqcn = "io.legado.app.core.host.dictblank.DictblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictblank2",
            domain = "misc",
            displayName = "Dictblank2",
            modelFqcn = "io.legado.app.core.host.dictblank2.Blank2Kind",
            hostFqcn = "io.legado.app.core.host.dictblank2.Dictblank2Host",
            statsFqcn = "io.legado.app.core.host.dictblank2.Dictblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictcache",
            domain = "misc",
            displayName = "Dict Cache",
            modelFqcn = "io.legado.app.core.host.dictcache.DictCacheEntry",
            hostFqcn = "io.legado.app.core.host.dictcache.DictCacheHost",
            statsFqcn = "io.legado.app.core.host.dictcache.DictCacheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictcard",
            domain = "card",
            displayName = "Dictcard",
            modelFqcn = "io.legado.app.core.host.dictcard.CardLayout",
            hostFqcn = "io.legado.app.core.host.dictcard.DictcardHost",
            statsFqcn = "io.legado.app.core.host.dictcard.DictcardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictetymon",
            domain = "misc",
            displayName = "Dictetymon",
            modelFqcn = "io.legado.app.core.host.dictetymon.EtymonStep",
            hostFqcn = "io.legado.app.core.host.dictetymon.DictetymonHost",
            statsFqcn = "io.legado.app.core.host.dictetymon.DictetymonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictionarypopup",
            domain = "misc",
            displayName = "Dictionary Popup",
            modelFqcn = "io.legado.app.core.host.dictionarypopup.PopupPhase",
            hostFqcn = "io.legado.app.core.host.dictionarypopup.DictionaryPopupHost",
            statsFqcn = "io.legado.app.core.host.dictionarypopup.DictionaryPopupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictlayer",
            domain = "misc",
            displayName = "Dictlayer",
            modelFqcn = "io.legado.app.core.host.dictlayer.SelRect",
            hostFqcn = "io.legado.app.core.host.dictlayer.DictlayerHost",
            statsFqcn = "io.legado.app.core.host.dictlayer.DictlayerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictlookup",
            domain = "misc",
            displayName = "Dict Lookup",
            modelFqcn = "io.legado.app.core.host.dictlookup.LookupEntry",
            hostFqcn = "io.legado.app.core.host.dictlookup.DictLookupHost",
            statsFqcn = "io.legado.app.core.host.dictlookup.DictLookupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictmerge",
            domain = "misc",
            displayName = "Dictmerge",
            modelFqcn = "io.legado.app.core.host.dictmerge.SourceSense",
            hostFqcn = "io.legado.app.core.host.dictmerge.DictmergeHost",
            statsFqcn = "io.legado.app.core.host.dictmerge.DictmergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictpick",
            domain = "misc",
            displayName = "Dictpick",
            modelFqcn = "io.legado.app.core.host.dictpick.PickSpan",
            hostFqcn = "io.legado.app.core.host.dictpick.DictpickHost",
            statsFqcn = "io.legado.app.core.host.dictpick.DictpickStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictpick2",
            domain = "misc",
            displayName = "Dictpick2",
            modelFqcn = "io.legado.app.core.host.dictpick2.Pick2Span",
            hostFqcn = "io.legado.app.core.host.dictpick2.Dictpick2Host",
            statsFqcn = "io.legado.app.core.host.dictpick2.Dictpick2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictstack",
            domain = "stack",
            displayName = "Dictstack",
            modelFqcn = "io.legado.app.core.host.dictstack.DictStackEntry",
            hostFqcn = "io.legado.app.core.host.dictstack.DictstackHost",
            statsFqcn = "io.legado.app.core.host.dictstack.DictstackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dictwordcard",
            domain = "card",
            displayName = "Dict Word Card",
            modelFqcn = "io.legado.app.core.host.dictwordcard.WordSense",
            hostFqcn = "io.legado.app.core.host.dictwordcard.DictWordCardHost",
            statsFqcn = "io.legado.app.core.host.dictwordcard.DictWordCardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dimauto",
            domain = "misc",
            displayName = "Dimauto",
            modelFqcn = "io.legado.app.core.host.dimauto.AutoGrade",
            hostFqcn = "io.legado.app.core.host.dimauto.DimautoHost",
            statsFqcn = "io.legado.app.core.host.dimauto.DimautoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dimcurve",
            domain = "misc",
            displayName = "Dimcurve",
            modelFqcn = "io.legado.app.core.host.dimcurve.CurveShape",
            hostFqcn = "io.legado.app.core.host.dimcurve.DimcurveHost",
            statsFqcn = "io.legado.app.core.host.dimcurve.DimcurveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dimgamma",
            domain = "misc",
            displayName = "Dimgamma",
            modelFqcn = "io.legado.app.core.host.dimgamma.GammaGrade",
            hostFqcn = "io.legado.app.core.host.dimgamma.DimgammaHost",
            statsFqcn = "io.legado.app.core.host.dimgamma.DimgammaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dimmask",
            domain = "misc",
            displayName = "Dimmask",
            modelFqcn = "io.legado.app.core.host.dimmask.MaskState",
            hostFqcn = "io.legado.app.core.host.dimmask.DimmaskHost",
            statsFqcn = "io.legado.app.core.host.dimmask.DimmaskStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dingstep",
            domain = "step",
            displayName = "Dingstep",
            modelFqcn = "io.legado.app.core.host.dingstep.StepTier",
            hostFqcn = "io.legado.app.core.host.dingstep.DingstepHost",
            statsFqcn = "io.legado.app.core.host.dingstep.DingstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.discoverfeed",
            domain = "misc",
            displayName = "Discover Feed",
            modelFqcn = "io.legado.app.core.host.discoverfeed.CardKind",
            hostFqcn = "io.legado.app.core.host.discoverfeed.DiscoverFeedHost",
            statsFqcn = "io.legado.app.core.host.discoverfeed.DiscoverFeedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.diziweight",
            domain = "weight",
            displayName = "Dizi Weight",
            modelFqcn = "io.legado.app.core.host.diziweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.diziweight.DiziWeightHost",
            statsFqcn = "io.legado.app.core.host.diziweight.DiziWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.doorknockerform",
            domain = "form",
            displayName = "Doorknocker Form",
            modelFqcn = "io.legado.app.core.host.doorknockerform.DoorknockerFormInput",
            hostFqcn = "io.legado.app.core.host.doorknockerform.DoorknockerFormHost",
            statsFqcn = "io.legado.app.core.host.doorknockerform.DoorknockerFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dotblank",
            domain = "blank",
            displayName = "Dotblank",
            modelFqcn = "io.legado.app.core.host.dotblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.dotblank.DotblankHost",
            statsFqcn = "io.legado.app.core.host.dotblank.DotblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dotdepth",
            domain = "misc",
            displayName = "Dotdepth",
            modelFqcn = "io.legado.app.core.host.dotdepth.DepthKind",
            hostFqcn = "io.legado.app.core.host.dotdepth.DotdepthHost",
            statsFqcn = "io.legado.app.core.host.dotdepth.DotdepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dotfield",
            domain = "misc",
            displayName = "Dotfield",
            modelFqcn = "io.legado.app.core.host.dotfield.FieldKind",
            hostFqcn = "io.legado.app.core.host.dotfield.DotfieldHost",
            statsFqcn = "io.legado.app.core.host.dotfield.DotfieldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dotstep",
            domain = "step",
            displayName = "Dotstep",
            modelFqcn = "io.legado.app.core.host.dotstep.StepKind",
            hostFqcn = "io.legado.app.core.host.dotstep.DotstepHost",
            statsFqcn = "io.legado.app.core.host.dotstep.DotstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.doublank",
            domain = "blank",
            displayName = "Doublank",
            modelFqcn = "io.legado.app.core.host.doublank.DoublankInput",
            hostFqcn = "io.legado.app.core.host.doublank.DoublankHost",
            statsFqcn = "io.legado.app.core.host.doublank.DoublankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dougongform",
            domain = "form",
            displayName = "Dougong Form",
            modelFqcn = "io.legado.app.core.host.dougongform.DougongFormModel",
            hostFqcn = "io.legado.app.core.host.dougongform.DougongFormHost",
            statsFqcn = "io.legado.app.core.host.dougongform.DougongFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.doumark",
            domain = "misc",
            displayName = "Doumark",
            modelFqcn = "io.legado.app.core.host.doumark.DoumarkInput",
            hostFqcn = "io.legado.app.core.host.doumark.DoumarkHost",
            statsFqcn = "io.legado.app.core.host.doumark.DoumarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dousplit",
            domain = "misc",
            displayName = "Dousplit",
            modelFqcn = "io.legado.app.core.host.dousplit.DousplitInput",
            hostFqcn = "io.legado.app.core.host.dousplit.DousplitHost",
            statsFqcn = "io.legado.app.core.host.dousplit.DousplitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.doutext",
            domain = "text",
            displayName = "Doutext",
            modelFqcn = "io.legado.app.core.host.doutext.DoutextSentence",
            hostFqcn = "io.legado.app.core.host.doutext.DoutextHost",
            statsFqcn = "io.legado.app.core.host.doutext.DoutextStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.draftratioweight",
            domain = "weight",
            displayName = "Draft Ratio Weight",
            modelFqcn = "io.legado.app.core.host.draftratioweight.YarnBatch",
            hostFqcn = "io.legado.app.core.host.draftratioweight.DraftRatioWeightHost",
            statsFqcn = "io.legado.app.core.host.draftratioweight.DraftRatioWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drainholeweight",
            domain = "weight",
            displayName = "Drainhole Weight",
            modelFqcn = "io.legado.app.core.host.drainholeweight.DrainholeWeightItem",
            hostFqcn = "io.legado.app.core.host.drainholeweight.DrainholeWeightHost",
            statsFqcn = "io.legado.app.core.host.drainholeweight.DrainholeWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drawpullweight",
            domain = "weight",
            displayName = "Draw Pull Weight",
            modelFqcn = "io.legado.app.core.host.drawpullweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.drawpullweight.DrawPullWeightHost",
            statsFqcn = "io.legado.app.core.host.drawpullweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drawspanweight",
            domain = "weight",
            displayName = "Drawspanweight",
            modelFqcn = "io.legado.app.core.host.drawspanweight.DrawspanweightModel",
            hostFqcn = "io.legado.app.core.host.drawspanweight.DrawspanweightHost",
            statsFqcn = "io.legado.app.core.host.drawspanweight.DrawspanweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.driftblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.driftblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.driftblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.driftblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.driftdamp",
            domain = "misc",
            displayName = "Damp",
            modelFqcn = "io.legado.app.core.host.driftdamp.DampPoint",
            hostFqcn = "io.legado.app.core.host.driftdamp.DampHost",
            statsFqcn = "io.legado.app.core.host.driftdamp.DampStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.driftlock",
            domain = "misc",
            displayName = "Lock",
            modelFqcn = "io.legado.app.core.host.driftlock.LockState",
            hostFqcn = "io.legado.app.core.host.driftlock.LockHost",
            statsFqcn = "io.legado.app.core.host.driftlock.LockStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.driftvec",
            domain = "misc",
            displayName = "Driftvec",
            modelFqcn = "io.legado.app.core.host.driftvec.VecPoint",
            hostFqcn = "io.legado.app.core.host.driftvec.DriftvecHost",
            statsFqcn = "io.legado.app.core.host.driftvec.DriftvecStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drillheadweight",
            domain = "weight",
            displayName = "Drillheadweight",
            modelFqcn = "io.legado.app.core.host.drillheadweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.drillheadweight.DrillheadweightHost",
            statsFqcn = "io.legado.app.core.host.drillheadweight.DrillheadweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dripweight",
            domain = "weight",
            displayName = "Dripweight",
            modelFqcn = "io.legado.app.core.host.dripweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.dripweight.DripweightHost",
            statsFqcn = "io.legado.app.core.host.dripweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drumblank",
            domain = "blank",
            displayName = "Drumblank",
            modelFqcn = "io.legado.app.core.host.drumblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.drumblank.DrumblankHost",
            statsFqcn = "io.legado.app.core.host.drumblank.DrumblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drumheadweight",
            domain = "weight",
            displayName = "Drumhead Weight",
            modelFqcn = "io.legado.app.core.host.drumheadweight.DrumheadWeightMember",
            hostFqcn = "io.legado.app.core.host.drumheadweight.DrumheadWeightHost",
            statsFqcn = "io.legado.app.core.host.drumheadweight.DrumheadWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.drumrackblank",
            domain = "blank",
            displayName = "Drumrack Blank",
            modelFqcn = "io.legado.app.core.host.drumrackblank.DrumrackBlankModel",
            hostFqcn = "io.legado.app.core.host.drumrackblank.DrumrackBlankHost",
            statsFqcn = "io.legado.app.core.host.drumrackblank.DrumrackBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dryingrackweight",
            domain = "weight",
            displayName = "Dryingrackweight",
            modelFqcn = "io.legado.app.core.host.dryingrackweight.WeightErr",
            hostFqcn = "io.legado.app.core.host.dryingrackweight.DryingrackweightHost",
            statsFqcn = "io.legado.app.core.host.dryingrackweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dryrack",
            domain = "misc",
            displayName = "Dry Rack",
            modelFqcn = "io.legado.app.core.host.dryrack.RankScheme",
            hostFqcn = "io.legado.app.core.host.dryrack.DryRackHost",
            statsFqcn = "io.legado.app.core.host.dryrack.DryRackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.duneblank",
            domain = "blank",
            displayName = "Dune Blank",
            modelFqcn = "io.legado.app.core.host.duneblank.DuneBlankCase",
            hostFqcn = "io.legado.app.core.host.duneblank.DuneBlankHost",
            statsFqcn = "io.legado.app.core.host.duneblank.DuneBlankStatsHost",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.duskform",
            domain = "form",
            displayName = "Solar Form",
            modelFqcn = "io.legado.app.core.host.duskform.SolarFormConst",
            hostFqcn = "io.legado.app.core.host.duskform.SolarFormHost",
            statsFqcn = "io.legado.app.core.host.duskform.SolarFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.duskstep",
            domain = "step",
            displayName = "Duskstep",
            modelFqcn = "io.legado.app.core.host.duskstep.StepBoundaries",
            hostFqcn = "io.legado.app.core.host.duskstep.DuskstepHost",
            statsFqcn = "io.legado.app.core.host.duskstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dyebathstep",
            domain = "step",
            displayName = "Dyebathstep",
            modelFqcn = "io.legado.app.core.host.dyebathstep.DyeStage",
            hostFqcn = "io.legado.app.core.host.dyebathstep.DyebathstepHost",
            statsFqcn = "io.legado.app.core.host.dyebathstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dyestep",
            domain = "step",
            displayName = "Dye Step",
            modelFqcn = "io.legado.app.core.host.dyestep.DyeStepLevel",
            hostFqcn = "io.legado.app.core.host.dyestep.DyeStepHost",
            statsFqcn = "io.legado.app.core.host.dyestep.DyeStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.dynastyslider",
            domain = "misc",
            displayName = "Dynasty Slider",
            modelFqcn = "io.legado.app.core.host.dynastyslider.DynastyBand",
            hostFqcn = "io.legado.app.core.host.dynastyslider.DynastySliderHost",
            statsFqcn = "io.legado.app.core.host.dynastyslider.DynastySliderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.earblank",
            domain = "blank",
            displayName = "Earblank",
            modelFqcn = "io.legado.app.core.host.earblank.EarblankKind",
            hostFqcn = "io.legado.app.core.host.earblank.EarblankHost",
            statsFqcn = "io.legado.app.core.host.earblank.EarblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.earfold",
            domain = "misc",
            displayName = "Earfold",
            modelFqcn = "io.legado.app.core.host.earfold.EarfoldResult",
            hostFqcn = "io.legado.app.core.host.earfold.EarfoldHost",
            statsFqcn = "io.legado.app.core.host.earfold.EarfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.earprint",
            domain = "misc",
            displayName = "Earprint",
            modelFqcn = "io.legado.app.core.host.earprint.EarprintResult",
            hostFqcn = "io.legado.app.core.host.earprint.EarprintHost",
            statsFqcn = "io.legado.app.core.host.earprint.EarprintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.earthenjarstep",
            domain = "step",
            displayName = "Earthenjar Step",
            modelFqcn = "io.legado.app.core.host.earthenjarstep.EarthenjarStepModel",
            hostFqcn = "io.legado.app.core.host.earthenjarstep.EarthenjarStepHost",
            statsFqcn = "io.legado.app.core.host.earthenjarstep.EarthenjarStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.earwidth",
            domain = "misc",
            displayName = "Earwidth",
            modelFqcn = "io.legado.app.core.host.earwidth.EarwidthResult",
            hostFqcn = "io.legado.app.core.host.earwidth.EarwidthHost",
            statsFqcn = "io.legado.app.core.host.earwidth.EarwidthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.eaveform",
            domain = "form",
            displayName = "Eave Form",
            modelFqcn = "io.legado.app.core.host.eaveform.EaveModel",
            hostFqcn = "io.legado.app.core.host.eaveform.EaveFormHost",
            statsFqcn = "io.legado.app.core.host.eaveform.EaveFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.eavescornerweight",
            domain = "weight",
            displayName = "Eaves Corner Weight",
            modelFqcn = "io.legado.app.core.host.eavescornerweight.DecorGrade",
            hostFqcn = "io.legado.app.core.host.eavescornerweight.EavesCornerWeightHost",
            statsFqcn = "io.legado.app.core.host.eavescornerweight.EavesCornerWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.eclipseblank",
            domain = "blank",
            displayName = "Eclipse Blank",
            modelFqcn = "io.legado.app.core.host.eclipseblank.EclipseBlankCase",
            hostFqcn = "io.legado.app.core.host.eclipseblank.EclipseBlankHost",
            statsFqcn = "io.legado.app.core.host.eclipseblank.EclipseBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.eddyweight",
            domain = "weight",
            displayName = "Weight",
            modelFqcn = "io.legado.app.core.host.eddyweight.Reach",
            hostFqcn = "io.legado.app.core.host.eddyweight.WeightHost",
            statsFqcn = "io.legado.app.core.host.eddyweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.edgeapexweight",
            domain = "weight",
            displayName = "Edgeapexweight",
            modelFqcn = "io.legado.app.core.host.edgeapexweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.edgeapexweight.EdgeapexweightHost",
            statsFqcn = "io.legado.app.core.host.edgeapexweight.EdgeapexweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embossblank",
            domain = "blank",
            displayName = "Embossblank",
            modelFqcn = "io.legado.app.core.host.embossblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.embossblank.EmbossblankHost",
            statsFqcn = "io.legado.app.core.host.embossblank.EmbossblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embossblank2",
            domain = "misc",
            displayName = "Embossblank2",
            modelFqcn = "io.legado.app.core.host.embossblank2.Embossblank2Stage",
            hostFqcn = "io.legado.app.core.host.embossblank2.Embossblank2Host",
            statsFqcn = "io.legado.app.core.host.embossblank2.Blank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embosschar",
            domain = "char",
            displayName = "Embosschar",
            modelFqcn = "io.legado.app.core.host.embosschar.EmbosscharStage",
            hostFqcn = "io.legado.app.core.host.embosschar.EmbosscharHost",
            statsFqcn = "io.legado.app.core.host.embosschar.CharStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embossdepth",
            domain = "misc",
            displayName = "Embossdepth",
            modelFqcn = "io.legado.app.core.host.embossdepth.DepthInput",
            hostFqcn = "io.legado.app.core.host.embossdepth.EmbossdepthHost",
            statsFqcn = "io.legado.app.core.host.embossdepth.EmbossdepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embossink",
            domain = "ink",
            displayName = "Embossink",
            modelFqcn = "io.legado.app.core.host.embossink.EmbossinkStage",
            hostFqcn = "io.legado.app.core.host.embossink.EmbossinkHost",
            statsFqcn = "io.legado.app.core.host.embossink.InkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embosslight",
            domain = "misc",
            displayName = "Embosslight",
            modelFqcn = "io.legado.app.core.host.embosslight.LightInput",
            hostFqcn = "io.legado.app.core.host.embosslight.EmbosslightHost",
            statsFqcn = "io.legado.app.core.host.embosslight.EmbosslightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embosspat",
            domain = "misc",
            displayName = "Embosspat",
            modelFqcn = "io.legado.app.core.host.embosspat.PatternInput",
            hostFqcn = "io.legado.app.core.host.embosspat.EmbosspatHost",
            statsFqcn = "io.legado.app.core.host.embosspat.EmbosspatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embossstroke",
            domain = "misc",
            displayName = "Embossstroke",
            modelFqcn = "io.legado.app.core.host.embossstroke.EmbossstrokeStage",
            hostFqcn = "io.legado.app.core.host.embossstroke.EmbossstrokeHost",
            statsFqcn = "io.legado.app.core.host.embossstroke.StrokeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.embroideryform",
            domain = "form",
            displayName = "Embroideryform",
            modelFqcn = "io.legado.app.core.host.embroideryform.FormReason",
            hostFqcn = "io.legado.app.core.host.embroideryform.EmbroideryformHost",
            statsFqcn = "io.legado.app.core.host.embroideryform.EmbroideryformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.engravestep",
            domain = "step",
            displayName = "Engrave Step",
            modelFqcn = "io.legado.app.core.host.engravestep.EngraveStep",
            hostFqcn = "io.legado.app.core.host.engravestep.EngraveStepHost",
            statsFqcn = "io.legado.app.core.host.engravestep.EngraveStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.errorblanky",
            domain = "misc",
            displayName = "Errorblanky",
            modelFqcn = "io.legado.app.core.host.errorblanky.BlankCase",
            hostFqcn = "io.legado.app.core.host.errorblanky.ErrorblankyHost",
            statsFqcn = "io.legado.app.core.host.errorblanky.ErrorblankyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.errorclass",
            domain = "misc",
            displayName = "Errorclass",
            modelFqcn = "io.legado.app.core.host.errorclass.FaultKind",
            hostFqcn = "io.legado.app.core.host.errorclass.ErrorclassHost",
            statsFqcn = "io.legado.app.core.host.errorclass.ErrorclassStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.errorcopy",
            domain = "misc",
            displayName = "Errorcopy",
            modelFqcn = "io.legado.app.core.host.errorcopy.CopyKind",
            hostFqcn = "io.legado.app.core.host.errorcopy.ErrorcopyHost",
            statsFqcn = "io.legado.app.core.host.errorcopy.ErrorcopyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.errorretry",
            domain = "misc",
            displayName = "Errorretry",
            modelFqcn = "io.legado.app.core.host.errorretry.RetryKind",
            hostFqcn = "io.legado.app.core.host.errorretry.ErrorretryHost",
            statsFqcn = "io.legado.app.core.host.errorretry.ErrorretryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.evapstep",
            domain = "step",
            displayName = "Evap Step",
            modelFqcn = "io.legado.app.core.host.evapstep.CrystallStage",
            hostFqcn = "io.legado.app.core.host.evapstep.EvapStepHost",
            statsFqcn = "io.legado.app.core.host.evapstep.EvapStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.excerptblankk",
            domain = "misc",
            displayName = "Excerptblankk",
            modelFqcn = "io.legado.app.core.host.excerptblankk.BlankCause",
            hostFqcn = "io.legado.app.core.host.excerptblankk.ExcerptblankkHost",
            statsFqcn = "io.legado.app.core.host.excerptblankk.ExcerptblankkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.excerptcard",
            domain = "card",
            displayName = "Excerpt Card",
            modelFqcn = "io.legado.app.core.host.excerptcard.ExcerptCard",
            hostFqcn = "io.legado.app.core.host.excerptcard.ExcerptCardHost",
            statsFqcn = "io.legado.app.core.host.excerptcard.ExcerptCardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.excerptcard2",
            domain = "misc",
            displayName = "Excerptcard2",
            modelFqcn = "io.legado.app.core.host.excerptcard2.CardBlock",
            hostFqcn = "io.legado.app.core.host.excerptcard2.Excerptcard2Host",
            statsFqcn = "io.legado.app.core.host.excerptcard2.Excerptcard2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.excerpttag",
            domain = "tag",
            displayName = "Excerpttag",
            modelFqcn = "io.legado.app.core.host.excerpttag.TagItem",
            hostFqcn = "io.legado.app.core.host.excerpttag.ExcerpttagHost",
            statsFqcn = "io.legado.app.core.host.excerpttag.ExcerpttagStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.excerpttrim",
            domain = "misc",
            displayName = "Excerpttrim",
            modelFqcn = "io.legado.app.core.host.excerpttrim.TrimmedState",
            hostFqcn = "io.legado.app.core.host.excerpttrim.ExcerpttrimHost",
            statsFqcn = "io.legado.app.core.host.excerpttrim.ExcerpttrimStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exlibblank",
            domain = "blank",
            displayName = "Exlibblank",
            modelFqcn = "io.legado.app.core.host.exlibblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.exlibblank.ExlibblankHost",
            statsFqcn = "io.legado.app.core.host.exlibblank.ExlibblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exlibpos",
            domain = "misc",
            displayName = "Exlibpos",
            modelFqcn = "io.legado.app.core.host.exlibpos.PosSlot",
            hostFqcn = "io.legado.app.core.host.exlibpos.ExlibposHost",
            statsFqcn = "io.legado.app.core.host.exlibpos.ExlibposStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exlibris",
            domain = "misc",
            displayName = "Exlibris",
            modelFqcn = "io.legado.app.core.host.exlibris.PlateRect",
            hostFqcn = "io.legado.app.core.host.exlibris.ExlibrisHost",
            statsFqcn = "io.legado.app.core.host.exlibris.ExlibrisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exlibsign",
            domain = "misc",
            displayName = "Exlibsign",
            modelFqcn = "io.legado.app.core.host.exlibsign.StrokePoint",
            hostFqcn = "io.legado.app.core.host.exlibsign.ExlibsignHost",
            statsFqcn = "io.legado.app.core.host.exlibsign.ExlibsignStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exploreblank",
            domain = "blank",
            displayName = "Exploreblank",
            modelFqcn = "io.legado.app.core.host.exploreblank.ExploreCause",
            hostFqcn = "io.legado.app.core.host.exploreblank.ExploreblankHost",
            statsFqcn = "io.legado.app.core.host.exploreblank.ExploreblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.explorefade",
            domain = "misc",
            displayName = "Explorefade",
            modelFqcn = "io.legado.app.core.host.explorefade.FadeReason",
            hostFqcn = "io.legado.app.core.host.explorefade.ExplorefadeHost",
            statsFqcn = "io.legado.app.core.host.explorefade.ExplorefadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exploreform",
            domain = "form",
            displayName = "Exploreform",
            modelFqcn = "io.legado.app.core.host.exploreform.FormReason",
            hostFqcn = "io.legado.app.core.host.exploreform.ExploreformHost",
            statsFqcn = "io.legado.app.core.host.exploreform.ExploreformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.explorestep",
            domain = "step",
            displayName = "Explorestep",
            modelFqcn = "io.legado.app.core.host.explorestep.StepReason",
            hostFqcn = "io.legado.app.core.host.explorestep.ExplorestepHost",
            statsFqcn = "io.legado.app.core.host.explorestep.ExplorestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exportblank",
            domain = "blank",
            displayName = "Exportblank",
            modelFqcn = "io.legado.app.core.host.exportblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.exportblank.ExportblankHost",
            statsFqcn = "io.legado.app.core.host.exportblank.ExportblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exportmark",
            domain = "misc",
            displayName = "Exportmark",
            modelFqcn = "io.legado.app.core.host.exportmark.MarkEntry",
            hostFqcn = "io.legado.app.core.host.exportmark.ExportmarkHost",
            statsFqcn = "io.legado.app.core.host.exportmark.ExportmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exportname",
            domain = "misc",
            displayName = "Exportname",
            modelFqcn = "io.legado.app.core.host.exportname.NameRequest",
            hostFqcn = "io.legado.app.core.host.exportname.ExportnameHost",
            statsFqcn = "io.legado.app.core.host.exportname.ExportnameStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exportrange",
            domain = "misc",
            displayName = "Exportrange",
            modelFqcn = "io.legado.app.core.host.exportrange.RangeEntry",
            hostFqcn = "io.legado.app.core.host.exportrange.ExportrangeHost",
            statsFqcn = "io.legado.app.core.host.exportrange.ExportrangeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.exportshelf",
            domain = "shelf",
            displayName = "Export Shelf",
            modelFqcn = "io.legado.app.core.host.exportshelf.ExportFormat",
            hostFqcn = "io.legado.app.core.host.exportshelf.ExportShelfHost",
            statsFqcn = "io.legado.app.core.host.exportshelf.ExportShelfStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fanbladestep",
            domain = "step",
            displayName = "Fanbladestep",
            modelFqcn = "io.legado.app.core.host.fanbladestep.StepStage",
            hostFqcn = "io.legado.app.core.host.fanbladestep.FanbladestepHost",
            statsFqcn = "io.legado.app.core.host.fanbladestep.FanbladestepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fanleafblank",
            domain = "blank",
            displayName = "Fanleafblank",
            modelFqcn = "io.legado.app.core.host.fanleafblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.fanleafblank.FanleafblankHost",
            statsFqcn = "io.legado.app.core.host.fanleafblank.FanleafblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fanribform",
            domain = "form",
            displayName = "Fanribform",
            modelFqcn = "io.legado.app.core.host.fanribform.FanribformInput",
            hostFqcn = "io.legado.app.core.host.fanribform.FanribformHost",
            statsFqcn = "io.legado.app.core.host.fanribform.FanribformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ferruleblank",
            domain = "blank",
            displayName = "Ferrule Blank",
            modelFqcn = "io.legado.app.core.host.ferruleblank.FerruleBlankLimits",
            hostFqcn = "io.legado.app.core.host.ferruleblank.FerruleBlankHost",
            statsFqcn = "io.legado.app.core.host.ferruleblank.FerruleBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ferryblank",
            domain = "blank",
            displayName = "Ferry Blank",
            modelFqcn = "io.legado.app.core.host.ferryblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.ferryblank.FerryBlankHost",
            statsFqcn = "io.legado.app.core.host.ferryblank.FerryBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fiberwashweight",
            domain = "weight",
            displayName = "Fiberwashweight",
            modelFqcn = "io.legado.app.core.host.fiberwashweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.fiberwashweight.FiberwashweightHost",
            statsFqcn = "io.legado.app.core.host.fiberwashweight.FiberwashweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.figurineweight",
            domain = "weight",
            displayName = "Figurine Weight",
            modelFqcn = "io.legado.app.core.host.figurineweight.WeightBounds",
            hostFqcn = "io.legado.app.core.host.figurineweight.FigurineWeightHost",
            statsFqcn = "io.legado.app.core.host.figurineweight.FigurineWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.filamentdrawweight",
            domain = "weight",
            displayName = "Filament Draw",
            modelFqcn = "io.legado.app.core.host.filamentdrawweight.FilamentDrawEntry",
            hostFqcn = "io.legado.app.core.host.filamentdrawweight.FilamentDrawHost",
            statsFqcn = "io.legado.app.core.host.filamentdrawweight.FilamentDrawStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fillfragrance",
            domain = "misc",
            displayName = "Fillfragrance",
            modelFqcn = "io.legado.app.core.host.fillfragrance.FillfragranceModel",
            hostFqcn = "io.legado.app.core.host.fillfragrance.FillfragranceHost",
            statsFqcn = "io.legado.app.core.host.fillfragrance.FillfragranceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fireroaststep",
            domain = "step",
            displayName = "Fireroaststep",
            modelFqcn = "io.legado.app.core.host.fireroaststep.FireroaststepStage",
            hostFqcn = "io.legado.app.core.host.fireroaststep.FireroaststepHost",
            statsFqcn = "io.legado.app.core.host.fireroaststep.FireroaststepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishblank",
            domain = "blank",
            displayName = "Fishblank",
            modelFqcn = "io.legado.app.core.host.fishblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.fishblank.FishblankHost",
            statsFqcn = "io.legado.app.core.host.fishblank.FishblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishcrackblank",
            domain = "blank",
            displayName = "Fish Crack Blank",
            modelFqcn = "io.legado.app.core.host.fishcrackblank.FishCrackBlankModel",
            hostFqcn = "io.legado.app.core.host.fishcrackblank.FishCrackBlankHost",
            statsFqcn = "io.legado.app.core.host.fishcrackblank.FishCrackBlankBatchStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishnetknotform",
            domain = "form",
            displayName = "Fishnetknot Form",
            modelFqcn = "io.legado.app.core.host.fishnetknotform.FormSpec",
            hostFqcn = "io.legado.app.core.host.fishnetknotform.FishnetknotFormHost",
            statsFqcn = "io.legado.app.core.host.fishnetknotform.FormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishscale",
            domain = "misc",
            displayName = "Fishscale",
            modelFqcn = "io.legado.app.core.host.fishscale.ScaleReason",
            hostFqcn = "io.legado.app.core.host.fishscale.FishscaleHost",
            statsFqcn = "io.legado.app.core.host.fishscale.FishscaleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishstep",
            domain = "step",
            displayName = "Fishstep",
            modelFqcn = "io.legado.app.core.host.fishstep.StepReason",
            hostFqcn = "io.legado.app.core.host.fishstep.FishstepHost",
            statsFqcn = "io.legado.app.core.host.fishstep.FishstepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fishweight",
            domain = "weight",
            displayName = "Fishweight",
            modelFqcn = "io.legado.app.core.host.fishweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.fishweight.FishweightHost",
            statsFqcn = "io.legado.app.core.host.fishweight.FishweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fjordweight",
            domain = "weight",
            displayName = "Fjord Weight",
            modelFqcn = "io.legado.app.core.host.fjordweight.FjordWeightScheme",
            hostFqcn = "io.legado.app.core.host.fjordweight.FjordWeightHost",
            statsFqcn = "io.legado.app.core.host.fjordweight.FjordWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flambeform",
            domain = "form",
            displayName = "Flambe Form",
            modelFqcn = "io.legado.app.core.host.flambeform.FlambeFormInput",
            hostFqcn = "io.legado.app.core.host.flambeform.FlambeFormHost",
            statsFqcn = "io.legado.app.core.host.flambeform.FlambeFormStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flapblank",
            domain = "blank",
            displayName = "Flapblank",
            modelFqcn = "io.legado.app.core.host.flapblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.flapblank.FlapblankHost",
            statsFqcn = "io.legado.app.core.host.flapblank.FlapblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flapfold",
            domain = "misc",
            displayName = "Flapfold",
            modelFqcn = "io.legado.app.core.host.flapfold.FoldResult",
            hostFqcn = "io.legado.app.core.host.flapfold.FlapfoldHost",
            statsFqcn = "io.legado.app.core.host.flapfold.FlapfoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flapwidth",
            domain = "misc",
            displayName = "Flapwidth",
            modelFqcn = "io.legado.app.core.host.flapwidth.WidthResult",
            hostFqcn = "io.legado.app.core.host.flapwidth.FlapwidthHost",
            statsFqcn = "io.legado.app.core.host.flapwidth.FlapwidthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flapwing",
            domain = "misc",
            displayName = "Flapwing",
            modelFqcn = "io.legado.app.core.host.flapwing.WingResult",
            hostFqcn = "io.legado.app.core.host.flapwing.FlapwingHost",
            statsFqcn = "io.legado.app.core.host.flapwing.FlapwingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flattenblank",
            domain = "blank",
            displayName = "Flatten Blank",
            modelFqcn = "io.legado.app.core.host.flattenblank.FlattenBlankModel",
            hostFqcn = "io.legado.app.core.host.flattenblank.FlattenBlankHost",
            statsFqcn = "io.legado.app.core.host.flattenblank.FlattenBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flattenheat",
            domain = "misc",
            displayName = "Flatten Heat",
            modelFqcn = "io.legado.app.core.host.flattenheat.FlattenHeatModel",
            hostFqcn = "io.legado.app.core.host.flattenheat.FlattenHeatHost",
            statsFqcn = "io.legado.app.core.host.flattenheat.FlattenHeatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flattenpress",
            domain = "misc",
            displayName = "Flatten Press",
            modelFqcn = "io.legado.app.core.host.flattenpress.FlattenPressModel",
            hostFqcn = "io.legado.app.core.host.flattenpress.FlattenPressHost",
            statsFqcn = "io.legado.app.core.host.flattenpress.FlattenPressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flattensettle",
            domain = "misc",
            displayName = "Flatten Settle",
            modelFqcn = "io.legado.app.core.host.flattensettle.FlattenSettleModel",
            hostFqcn = "io.legado.app.core.host.flattensettle.FlattenSettleHost",
            statsFqcn = "io.legado.app.core.host.flattensettle.FlattenSettleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fleckblank",
            domain = "blank",
            displayName = "Fleckblank",
            modelFqcn = "io.legado.app.core.host.fleckblank.FleckblankMark",
            hostFqcn = "io.legado.app.core.host.fleckblank.FleckblankHost",
            statsFqcn = "io.legado.app.core.host.fleckblank.FleckblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fleckdens",
            domain = "misc",
            displayName = "Fleckdens",
            modelFqcn = "io.legado.app.core.host.fleckdens.FleckdensMark",
            hostFqcn = "io.legado.app.core.host.fleckdens.FleckdensHost",
            statsFqcn = "io.legado.app.core.host.fleckdens.FleckdensStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fleckglow",
            domain = "misc",
            displayName = "Fleckglow",
            modelFqcn = "io.legado.app.core.host.fleckglow.FleckglowMark",
            hostFqcn = "io.legado.app.core.host.fleckglow.FleckglowHost",
            statsFqcn = "io.legado.app.core.host.fleckglow.FleckglowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fleckseed",
            domain = "misc",
            displayName = "Fleckseed",
            modelFqcn = "io.legado.app.core.host.fleckseed.FleckseedMark",
            hostFqcn = "io.legado.app.core.host.fleckseed.FleckseedHost",
            statsFqcn = "io.legado.app.core.host.fleckseed.FleckseedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flexweight",
            domain = "weight",
            displayName = "Flexweight",
            modelFqcn = "io.legado.app.core.host.flexweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.flexweight.FlexweightHost",
            statsFqcn = "io.legado.app.core.host.flexweight.FlexweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flingblank",
            domain = "blank",
            displayName = "Flingblank",
            modelFqcn = "io.legado.app.core.host.flingblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.flingblank.FlingblankHost",
            statsFqcn = "io.legado.app.core.host.flingblank.FlingblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flingedge",
            domain = "misc",
            displayName = "Flingedge",
            modelFqcn = "io.legado.app.core.host.flingedge.EdgeSpec",
            hostFqcn = "io.legado.app.core.host.flingedge.FlingedgeHost",
            statsFqcn = "io.legado.app.core.host.flingedge.FlingedgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flingspeed",
            domain = "misc",
            displayName = "Flingspeed",
            modelFqcn = "io.legado.app.core.host.flingspeed.SpeedSpec",
            hostFqcn = "io.legado.app.core.host.flingspeed.FlingspeedHost",
            statsFqcn = "io.legado.app.core.host.flingspeed.FlingspeedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flingstop",
            domain = "misc",
            displayName = "Flingstop",
            modelFqcn = "io.legado.app.core.host.flingstop.StopSpec",
            hostFqcn = "io.legado.app.core.host.flingstop.FlingstopHost",
            statsFqcn = "io.legado.app.core.host.flingstop.FlingstopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.floatsinkweight",
            domain = "weight",
            displayName = "Floatsink Weight",
            modelFqcn = "io.legado.app.core.host.floatsinkweight.WeightItem",
            hostFqcn = "io.legado.app.core.host.floatsinkweight.FloatsinkWeightHost",
            statsFqcn = "io.legado.app.core.host.floatsinkweight.WeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.flyerframestep",
            domain = "step",
            displayName = "Flyer Frame Step",
            modelFqcn = "io.legado.app.core.host.flyerframestep.DraftStepModel",
            hostFqcn = "io.legado.app.core.host.flyerframestep.FlyerFrameStepHost",
            statsFqcn = "io.legado.app.core.host.flyerframestep.FlyerFrameStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foldblank",
            domain = "blank",
            displayName = "Foldblank",
            modelFqcn = "io.legado.app.core.host.foldblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.foldblank.FoldblankHost",
            statsFqcn = "io.legado.app.core.host.foldblank.FoldblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foldgeo",
            domain = "misc",
            displayName = "Foldgeo",
            modelFqcn = "io.legado.app.core.host.foldgeo.GeoPoint",
            hostFqcn = "io.legado.app.core.host.foldgeo.FoldgeoHost",
            statsFqcn = "io.legado.app.core.host.foldgeo.FoldgeoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foldlayerstep",
            domain = "step",
            displayName = "Fold Layer Step",
            modelFqcn = "io.legado.app.core.host.foldlayerstep.StepSpec",
            hostFqcn = "io.legado.app.core.host.foldlayerstep.FoldLayerStepHost",
            statsFqcn = "io.legado.app.core.host.foldlayerstep.FoldLayerStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foldshade",
            domain = "misc",
            displayName = "Foldshade",
            modelFqcn = "io.legado.app.core.host.foldshade.ShadeResult",
            hostFqcn = "io.legado.app.core.host.foldshade.FoldshadeHost",
            statsFqcn = "io.legado.app.core.host.foldshade.FoldshadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foldsnap",
            domain = "misc",
            displayName = "Foldsnap",
            modelFqcn = "io.legado.app.core.host.foldsnap.SnapCorner",
            hostFqcn = "io.legado.app.core.host.foldsnap.FoldsnapHost",
            statsFqcn = "io.legado.app.core.host.foldsnap.FoldsnapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foliobind",
            domain = "misc",
            displayName = "Bind",
            modelFqcn = "io.legado.app.core.host.foliobind.BindResult",
            hostFqcn = "io.legado.app.core.host.foliobind.BindHost",
            statsFqcn = "io.legado.app.core.host.foliobind.BindStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.folioblank",
            domain = "blank",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.folioblank.BlankResult",
            hostFqcn = "io.legado.app.core.host.folioblank.BlankHost",
            statsFqcn = "io.legado.app.core.host.folioblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foliocrease",
            domain = "misc",
            displayName = "Crease",
            modelFqcn = "io.legado.app.core.host.foliocrease.CreaseResult",
            hostFqcn = "io.legado.app.core.host.foliocrease.CreaseHost",
            statsFqcn = "io.legado.app.core.host.foliocrease.CreaseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.foliohalve",
            domain = "misc",
            displayName = "Halve",
            modelFqcn = "io.legado.app.core.host.foliohalve.HalveResult",
            hostFqcn = "io.legado.app.core.host.foliohalve.HalveHost",
            statsFqcn = "io.legado.app.core.host.foliohalve.HalveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontblank",
            domain = "blank",
            displayName = "Fontblank",
            modelFqcn = "io.legado.app.core.host.fontblank.FontblankStage",
            hostFqcn = "io.legado.app.core.host.fontblank.FontblankHost",
            statsFqcn = "io.legado.app.core.host.fontblank.FontblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontfallback",
            domain = "misc",
            displayName = "Font Fallback",
            modelFqcn = "io.legado.app.core.host.fontfallback.FontChain",
            hostFqcn = "io.legado.app.core.host.fontfallback.FontFallbackHost",
            statsFqcn = "io.legado.app.core.host.fontfallback.FontFallbackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontlistpane",
            domain = "misc",
            displayName = "Font List Pane",
            modelFqcn = "io.legado.app.core.host.fontlistpane.FontItem",
            hostFqcn = "io.legado.app.core.host.fontlistpane.FontListPaneHost",
            statsFqcn = "io.legado.app.core.host.fontlistpane.FontListPaneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontpreview",
            domain = "misc",
            displayName = "Fontpreview",
            modelFqcn = "io.legado.app.core.host.fontpreview.FontpreviewStage",
            hostFqcn = "io.legado.app.core.host.fontpreview.FontpreviewHost",
            statsFqcn = "io.legado.app.core.host.fontpreview.FontpreviewStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontrule",
            domain = "misc",
            displayName = "Fontrule",
            modelFqcn = "io.legado.app.core.host.fontrule.FontruleStage",
            hostFqcn = "io.legado.app.core.host.fontrule.FontruleHost",
            statsFqcn = "io.legado.app.core.host.fontrule.FontruleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontsize",
            domain = "misc",
            displayName = "Fontsize",
            modelFqcn = "io.legado.app.core.host.fontsize.FontsizeStage",
            hostFqcn = "io.legado.app.core.host.fontsize.FontsizeHost",
            statsFqcn = "io.legado.app.core.host.fontsize.FontsizeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fontsizeplate",
            domain = "misc",
            displayName = "Font Size Plate",
            modelFqcn = "io.legado.app.core.host.fontsizeplate.FontPlate",
            hostFqcn = "io.legado.app.core.host.fontsizeplate.FontSizePlateHost",
            statsFqcn = "io.legado.app.core.host.fontsizeplate.FontSizePlateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.footnotepopup",
            domain = "misc",
            displayName = "Footnote Popup",
            modelFqcn = "io.legado.app.core.host.footnotepopup.Footnote",
            hostFqcn = "io.legado.app.core.host.footnotepopup.FootnotePopupHost",
            statsFqcn = "io.legado.app.core.host.footnotepopup.FootnotePopupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.footringblank",
            domain = "blank",
            displayName = "Footring Blank",
            modelFqcn = "io.legado.app.core.host.footringblank.FootringBlankInput",
            hostFqcn = "io.legado.app.core.host.footringblank.FootringBlankHost",
            statsFqcn = "io.legado.app.core.host.footringblank.FootringBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.forgeblank",
            domain = "blank",
            displayName = "Forge Blank",
            modelFqcn = "io.legado.app.core.host.forgeblank.ForgeBlankModel",
            hostFqcn = "io.legado.app.core.host.forgeblank.ForgeBlankHost",
            statsFqcn = "io.legado.app.core.host.forgeblank.ForgeBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.frameblank",
            domain = "blank",
            displayName = "Frame Blank",
            modelFqcn = "io.legado.app.core.host.frameblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.frameblank.FrameBlankHost",
            statsFqcn = "io.legado.app.core.host.frameblank.FrameBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.framebreakblank",
            domain = "blank",
            displayName = "Frame Break Blank",
            modelFqcn = "io.legado.app.core.host.framebreakblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.framebreakblank.FrameBreakBlankHost",
            statsFqcn = "io.legado.app.core.host.framebreakblank.FrameBreakBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.framecorner",
            domain = "misc",
            displayName = "Frame Corner",
            modelFqcn = "io.legado.app.core.host.framecorner.CornerResult",
            hostFqcn = "io.legado.app.core.host.framecorner.FrameCornerHost",
            statsFqcn = "io.legado.app.core.host.framecorner.FrameCornerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.framejointblank",
            domain = "blank",
            displayName = "Framejoint Blank",
            modelFqcn = "io.legado.app.core.host.framejointblank.FramejointBlankModel",
            hostFqcn = "io.legado.app.core.host.framejointblank.FramejointBlankHost",
            statsFqcn = "io.legado.app.core.host.framejointblank.FramejointBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.frameline",
            domain = "misc",
            displayName = "Frame Line",
            modelFqcn = "io.legado.app.core.host.frameline.LineResult",
            hostFqcn = "io.legado.app.core.host.frameline.FrameLineHost",
            statsFqcn = "io.legado.app.core.host.frameline.FrameLineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.frameweight",
            domain = "weight",
            displayName = "Frame Weight",
            modelFqcn = "io.legado.app.core.host.frameweight.WeightResult",
            hostFqcn = "io.legado.app.core.host.frameweight.FrameWeightHost",
            statsFqcn = "io.legado.app.core.host.frameweight.FrameWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.frayedgeblank",
            domain = "blank",
            displayName = "Fray Edge",
            modelFqcn = "io.legado.app.core.host.frayedgeblank.FrayEdgeBlankResult",
            hostFqcn = "io.legado.app.core.host.frayedgeblank.FrayEdgeHost",
            statsFqcn = "io.legado.app.core.host.frayedgeblank.FrayEdgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.fringeblank",
            domain = "blank",
            displayName = "Fringe Blank",
            modelFqcn = "io.legado.app.core.host.fringeblank.FringeBlankKind",
            hostFqcn = "io.legado.app.core.host.fringeblank.FringeBlankHost",
            statsFqcn = "io.legado.app.core.host.fringeblank.FringeBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.frostglass",
            domain = "misc",
            displayName = "Frost Glass",
            modelFqcn = "io.legado.app.core.host.frostglass.GlassMode",
            hostFqcn = "io.legado.app.core.host.frostglass.FrostGlassHost",
            statsFqcn = "io.legado.app.core.host.frostglass.FrostGlassStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.furrowblank",
            domain = "blank",
            displayName = "Furrow Blank",
            modelFqcn = "io.legado.app.core.host.furrowblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.furrowblank.FurrowBlankHost",
            statsFqcn = "io.legado.app.core.host.furrowblank.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gardeniablank",
            domain = "blank",
            displayName = "Gardeniablank",
            modelFqcn = "io.legado.app.core.host.gardeniablank.BlankReason",
            hostFqcn = "io.legado.app.core.host.gardeniablank.GardeniablankHost",
            statsFqcn = "io.legado.app.core.host.gardeniablank.GardeniablankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gardeniaform",
            domain = "form",
            displayName = "Gardeniaform",
            modelFqcn = "io.legado.app.core.host.gardeniaform.FormReason",
            hostFqcn = "io.legado.app.core.host.gardeniaform.GardeniaformHost",
            statsFqcn = "io.legado.app.core.host.gardeniaform.GardeniaformStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gardeniastep",
            domain = "step",
            displayName = "Gardeniastep",
            modelFqcn = "io.legado.app.core.host.gardeniastep.StepReason",
            hostFqcn = "io.legado.app.core.host.gardeniastep.GardeniastepHost",
            statsFqcn = "io.legado.app.core.host.gardeniastep.GardeniastepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gardeniaweight",
            domain = "weight",
            displayName = "Gardeniaweight",
            modelFqcn = "io.legado.app.core.host.gardeniaweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.gardeniaweight.GardeniaweightHost",
            statsFqcn = "io.legado.app.core.host.gardeniaweight.GardeniaweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gatehouseweight",
            domain = "weight",
            displayName = "Gatehouse Weight",
            modelFqcn = "io.legado.app.core.host.gatehouseweight.WeightScheme",
            hostFqcn = "io.legado.app.core.host.gatehouseweight.GatehouseWeightHost",
            statsFqcn = "io.legado.app.core.host.gatehouseweight.GatehouseWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gateweight",
            domain = "weight",
            displayName = "Gate Weight",
            modelFqcn = "io.legado.app.core.host.gateweight.GateSegment",
            hostFqcn = "io.legado.app.core.host.gateweight.GateWeightHost",
            statsFqcn = "io.legado.app.core.host.gateweight.GateWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gazettebanner",
            domain = "misc",
            displayName = "Gazette Banner",
            modelFqcn = "io.legado.app.core.host.gazettebanner.GazetteIssue",
            hostFqcn = "io.legado.app.core.host.gazettebanner.GazetteBannerHost",
            statsFqcn = "io.legado.app.core.host.gazettebanner.GazetteBannerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.gearwheelstep",
            domain = "step",
            displayName = "Gearwheelstep",
            modelFqcn = "io.legado.app.core.host.gearwheelstep.StepBound",
            hostFqcn = "io.legado.app.core.host.gearwheelstep.GearwheelstepHost",
            statsFqcn = "io.legado.app.core.host.gearwheelstep.StepStats",
            dependsOnAndroid = false
        )
    )
}
