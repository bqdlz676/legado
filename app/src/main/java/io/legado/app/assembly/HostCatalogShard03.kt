// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard03 {
    val entries: List<HostEntry> = listOf(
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
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.remindblank",
            domain = "blank",
            displayName = "Remindblank",
            modelFqcn = "io.legado.app.core.host.remindblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.remindblank.RemindblankHost",
            statsFqcn = "io.legado.app.core.host.remindblank.RemindblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.remindfreq",
            domain = "misc",
            displayName = "Remindfreq",
            modelFqcn = "io.legado.app.core.host.remindfreq.FreqBand",
            hostFqcn = "io.legado.app.core.host.remindfreq.RemindfreqHost",
            statsFqcn = "io.legado.app.core.host.remindfreq.RemindfreqStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.remindpanel",
            domain = "misc",
            displayName = "Remindpanel",
            modelFqcn = "io.legado.app.core.host.remindpanel.PanelPriority",
            hostFqcn = "io.legado.app.core.host.remindpanel.RemindpanelHost",
            statsFqcn = "io.legado.app.core.host.remindpanel.RemindpanelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.remindsched",
            domain = "misc",
            displayName = "Remindsched",
            modelFqcn = "io.legado.app.core.host.remindsched.SchedMark",
            hostFqcn = "io.legado.app.core.host.remindsched.RemindschedHost",
            statsFqcn = "io.legado.app.core.host.remindsched.RemindschedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.restoreprogress",
            domain = "misc",
            displayName = "Restore Progress",
            modelFqcn = "io.legado.app.core.host.restoreprogress.RestoreStep",
            hostFqcn = "io.legado.app.core.host.restoreprogress.RestoreProgressHost",
            statsFqcn = "io.legado.app.core.host.restoreprogress.RestoreProgressStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reviewblank",
            domain = "blank",
            displayName = "Reviewblank",
            modelFqcn = "io.legado.app.core.host.reviewblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.reviewblank.ReviewblankHost",
            statsFqcn = "io.legado.app.core.host.reviewblank.ReviewblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reviewcard",
            domain = "card",
            displayName = "Reviewcard",
            modelFqcn = "io.legado.app.core.host.reviewcard.CardMark",
            hostFqcn = "io.legado.app.core.host.reviewcard.ReviewcardHost",
            statsFqcn = "io.legado.app.core.host.reviewcard.ReviewcardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reviewpanel",
            domain = "misc",
            displayName = "Review Panel",
            modelFqcn = "io.legado.app.core.host.reviewpanel.Sentiment",
            hostFqcn = "io.legado.app.core.host.reviewpanel.ReviewPanelHost",
            statsFqcn = "io.legado.app.core.host.reviewpanel.ReviewPanelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reviewscore",
            domain = "misc",
            displayName = "Reviewscore",
            modelFqcn = "io.legado.app.core.host.reviewscore.ScoreMark",
            hostFqcn = "io.legado.app.core.host.reviewscore.ReviewscoreHost",
            statsFqcn = "io.legado.app.core.host.reviewscore.ReviewscoreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.reviewthread",
            domain = "misc",
            displayName = "Reviewthread",
            modelFqcn = "io.legado.app.core.host.reviewthread.ThreadPost",
            hostFqcn = "io.legado.app.core.host.reviewthread.ReviewthreadHost",
            statsFqcn = "io.legado.app.core.host.reviewthread.ReviewthreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonblank",
            domain = "blank",
            displayName = "Ribbonblank",
            modelFqcn = "io.legado.app.core.host.ribbonblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.ribbonblank.RibbonblankHost",
            statsFqcn = "io.legado.app.core.host.ribbonblank.RibbonblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonblank2",
            domain = "misc",
            displayName = "Ribbonblank2",
            modelFqcn = "io.legado.app.core.host.ribbonblank2.Blank2Kind",
            hostFqcn = "io.legado.app.core.host.ribbonblank2.Ribbonblank2Host",
            statsFqcn = "io.legado.app.core.host.ribbonblank2.Ribbonblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonblank3",
            domain = "misc",
            displayName = "Ribbonblank3",
            modelFqcn = "io.legado.app.core.host.ribbonblank3.Blank3Kind",
            hostFqcn = "io.legado.app.core.host.ribbonblank3.Ribbonblank3Host",
            statsFqcn = "io.legado.app.core.host.ribbonblank3.Ribbonblank3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonclip",
            domain = "misc",
            displayName = "Ribbonclip",
            modelFqcn = "io.legado.app.core.host.ribbonclip.RibbonclipSpec",
            hostFqcn = "io.legado.app.core.host.ribbonclip.RibbonclipHost",
            statsFqcn = "io.legado.app.core.host.ribbonclip.RibbonclipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonknot",
            domain = "misc",
            displayName = "Ribbonknot",
            modelFqcn = "io.legado.app.core.host.ribbonknot.KnotSnapshot",
            hostFqcn = "io.legado.app.core.host.ribbonknot.RibbonknotHost",
            statsFqcn = "io.legado.app.core.host.ribbonknot.RibbonknotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonmark",
            domain = "misc",
            displayName = "Ribbonmark",
            modelFqcn = "io.legado.app.core.host.ribbonmark.IntPoint",
            hostFqcn = "io.legado.app.core.host.ribbonmark.RibbonmarkHost",
            statsFqcn = "io.legado.app.core.host.ribbonmark.RibbonmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonmark2",
            domain = "misc",
            displayName = "Ribbonmark2",
            modelFqcn = "io.legado.app.core.host.ribbonmark2.Ribbonmark2Spec",
            hostFqcn = "io.legado.app.core.host.ribbonmark2.Ribbonmark2Host",
            statsFqcn = "io.legado.app.core.host.ribbonmark2.Ribbonmark2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonplace",
            domain = "misc",
            displayName = "Ribbonplace",
            modelFqcn = "io.legado.app.core.host.ribbonplace.PlaceResult",
            hostFqcn = "io.legado.app.core.host.ribbonplace.RibbonplaceHost",
            statsFqcn = "io.legado.app.core.host.ribbonplace.RibbonplaceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonsheart",
            domain = "misc",
            displayName = "Ribbonsheart",
            modelFqcn = "io.legado.app.core.host.ribbonsheart.RibbonsheartSpec",
            hostFqcn = "io.legado.app.core.host.ribbonsheart.RibbonsheartHost",
            statsFqcn = "io.legado.app.core.host.ribbonsheart.RibbonsheartStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonstack",
            domain = "stack",
            displayName = "Ribbonstack",
            modelFqcn = "io.legado.app.core.host.ribbonstack.StackEntry",
            hostFqcn = "io.legado.app.core.host.ribbonstack.RibbonstackHost",
            statsFqcn = "io.legado.app.core.host.ribbonstack.RibbonstackStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbonsway",
            domain = "misc",
            displayName = "Ribbonsway",
            modelFqcn = "io.legado.app.core.host.ribbonsway.SwaySnapshot",
            hostFqcn = "io.legado.app.core.host.ribbonsway.RibbonswayHost",
            statsFqcn = "io.legado.app.core.host.ribbonsway.RibbonswayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ribbontail",
            domain = "misc",
            displayName = "Ribbontail",
            modelFqcn = "io.legado.app.core.host.ribbontail.TailSnapshot",
            hostFqcn = "io.legado.app.core.host.ribbontail.RibbontailHost",
            statsFqcn = "io.legado.app.core.host.ribbontail.RibbontailStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ridgefold",
            domain = "misc",
            displayName = "Ridgefold",
            modelFqcn = "io.legado.app.core.host.ridgefold.RidgePoint",
            hostFqcn = "io.legado.app.core.host.ridgefold.RidgefoldHost",
            statsFqcn = "io.legado.app.core.host.ridgefold.RidgefoldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringarc",
            domain = "misc",
            displayName = "Ringarc",
            modelFqcn = "io.legado.app.core.host.ringarc.ArcSpec",
            hostFqcn = "io.legado.app.core.host.ringarc.RingarcHost",
            statsFqcn = "io.legado.app.core.host.ringarc.RingarcStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringblank",
            domain = "blank",
            displayName = "Ringblank",
            modelFqcn = "io.legado.app.core.host.ringblank.BlankCause",
            hostFqcn = "io.legado.app.core.host.ringblank.RingblankHost",
            statsFqcn = "io.legado.app.core.host.ringblank.RingblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringblank2",
            domain = "misc",
            displayName = "Blank",
            modelFqcn = "io.legado.app.core.host.ringblank2.BlankInput",
            hostFqcn = "io.legado.app.core.host.ringblank2.BlankHost",
            statsFqcn = "io.legado.app.core.host.ringblank2.BlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringfade",
            domain = "misc",
            displayName = "Fade",
            modelFqcn = "io.legado.app.core.host.ringfade.FadeInput",
            hostFqcn = "io.legado.app.core.host.ringfade.FadeHost",
            statsFqcn = "io.legado.app.core.host.ringfade.FadeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringlabel",
            domain = "misc",
            displayName = "Ringlabel",
            modelFqcn = "io.legado.app.core.host.ringlabel.LabelSpec",
            hostFqcn = "io.legado.app.core.host.ringlabel.RinglabelHost",
            statsFqcn = "io.legado.app.core.host.ringlabel.RinglabelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringspiral",
            domain = "misc",
            displayName = "Spiral",
            modelFqcn = "io.legado.app.core.host.ringspiral.SpiralInput",
            hostFqcn = "io.legado.app.core.host.ringspiral.SpiralHost",
            statsFqcn = "io.legado.app.core.host.ringspiral.SpiralStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringstep",
            domain = "step",
            displayName = "Step",
            modelFqcn = "io.legado.app.core.host.ringstep.StepInput",
            hostFqcn = "io.legado.app.core.host.ringstep.StepHost",
            statsFqcn = "io.legado.app.core.host.ringstep.StepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ringtick",
            domain = "misc",
            displayName = "Ringtick",
            modelFqcn = "io.legado.app.core.host.ringtick.TickSpec",
            hostFqcn = "io.legado.app.core.host.ringtick.RingtickHost",
            statsFqcn = "io.legado.app.core.host.ringtick.RingtickStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubblank",
            domain = "blank",
            displayName = "Rubblank",
            modelFqcn = "io.legado.app.core.host.rubblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.rubblank.RubblankHost",
            statsFqcn = "io.legado.app.core.host.rubblank.RubblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubgrain",
            domain = "grain",
            displayName = "Rubgrain",
            modelFqcn = "io.legado.app.core.host.rubgrain.GrainKind",
            hostFqcn = "io.legado.app.core.host.rubgrain.RubgrainHost",
            statsFqcn = "io.legado.app.core.host.rubgrain.RubgrainStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubinkpad",
            domain = "misc",
            displayName = "Rubinkpad",
            modelFqcn = "io.legado.app.core.host.rubinkpad.PadKind",
            hostFqcn = "io.legado.app.core.host.rubinkpad.RubinkpadHost",
            statsFqcn = "io.legado.app.core.host.rubinkpad.RubinkpadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubspread",
            domain = "misc",
            displayName = "Rubspread",
            modelFqcn = "io.legado.app.core.host.rubspread.SpreadKind",
            hostFqcn = "io.legado.app.core.host.rubspread.RubspreadHost",
            statsFqcn = "io.legado.app.core.host.rubspread.RubspreadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubyblank",
            domain = "blank",
            displayName = "Rubyblank",
            modelFqcn = "io.legado.app.core.host.rubyblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.rubyblank.RubyblankHost",
            statsFqcn = "io.legado.app.core.host.rubyblank.RubyblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubyclip",
            domain = "misc",
            displayName = "Rubyclip",
            modelFqcn = "io.legado.app.core.host.rubyclip.RubyClipState",
            hostFqcn = "io.legado.app.core.host.rubyclip.RubyclipHost",
            statsFqcn = "io.legado.app.core.host.rubyclip.RubyclipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubyline",
            domain = "misc",
            displayName = "Rubyline",
            modelFqcn = "io.legado.app.core.host.rubyline.RubyLineRow",
            hostFqcn = "io.legado.app.core.host.rubyline.RubylineHost",
            statsFqcn = "io.legado.app.core.host.rubyline.RubylineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rubyseg",
            domain = "misc",
            displayName = "Rubyseg",
            modelFqcn = "io.legado.app.core.host.rubyseg.RubySegment",
            hostFqcn = "io.legado.app.core.host.rubyseg.RubysegHost",
            statsFqcn = "io.legado.app.core.host.rubyseg.RubysegStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruleblank",
            domain = "blank",
            displayName = "Rule Blank",
            modelFqcn = "io.legado.app.core.host.ruleblank.RuleBlankModel",
            hostFqcn = "io.legado.app.core.host.ruleblank.RuleBlankHost",
            statsFqcn = "io.legado.app.core.host.ruleblank.RuleBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rulefield",
            domain = "misc",
            displayName = "Rule Field",
            modelFqcn = "io.legado.app.core.host.rulefield.RuleFieldModel",
            hostFqcn = "io.legado.app.core.host.rulefield.RuleFieldHost",
            statsFqcn = "io.legado.app.core.host.rulefield.RuleFieldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.rulestep",
            domain = "step",
            displayName = "Rule Step",
            modelFqcn = "io.legado.app.core.host.rulestep.RuleStepModel",
            hostFqcn = "io.legado.app.core.host.rulestep.RuleStepHost",
            statsFqcn = "io.legado.app.core.host.rulestep.RuleStepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruleweight",
            domain = "weight",
            displayName = "Rule Weight",
            modelFqcn = "io.legado.app.core.host.ruleweight.RuleWeightModel",
            hostFqcn = "io.legado.app.core.host.ruleweight.RuleWeightHost",
            statsFqcn = "io.legado.app.core.host.ruleweight.RuleWeightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruyiblank",
            domain = "blank",
            displayName = "Ruyiblank",
            modelFqcn = "io.legado.app.core.host.ruyiblank.BlankReason",
            hostFqcn = "io.legado.app.core.host.ruyiblank.RuyiblankHost",
            statsFqcn = "io.legado.app.core.host.ruyiblank.RuyiblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruyiloop",
            domain = "misc",
            displayName = "Ruyiloop",
            modelFqcn = "io.legado.app.core.host.ruyiloop.LoopReason",
            hostFqcn = "io.legado.app.core.host.ruyiloop.RuyiloopHost",
            statsFqcn = "io.legado.app.core.host.ruyiloop.RuyiloopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruyistep",
            domain = "step",
            displayName = "Ruyistep",
            modelFqcn = "io.legado.app.core.host.ruyistep.StepReason",
            hostFqcn = "io.legado.app.core.host.ruyistep.RuyistepHost",
            statsFqcn = "io.legado.app.core.host.ruyistep.RuyistepStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.ruyiweight",
            domain = "weight",
            displayName = "Ruyiweight",
            modelFqcn = "io.legado.app.core.host.ruyiweight.WeightReason",
            hostFqcn = "io.legado.app.core.host.ruyiweight.RuyiweightHost",
            statsFqcn = "io.legado.app.core.host.ruyiweight.RuyiweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sandboxturn",
            domain = "misc",
            displayName = "Sandbox Turn",
            modelFqcn = "io.legado.app.core.host.sandboxturn.Faction",
            hostFqcn = "io.legado.app.core.host.sandboxturn.SandboxTurnHost",
            statsFqcn = "io.legado.app.core.host.sandboxturn.SandboxTurnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scaleblank",
            domain = "blank",
            displayName = "Scaleblank",
            modelFqcn = "io.legado.app.core.host.scaleblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.scaleblank.ScaleblankHost",
            statsFqcn = "io.legado.app.core.host.scaleblank.ScaleblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scaledepth",
            domain = "misc",
            displayName = "Scaledepth",
            modelFqcn = "io.legado.app.core.host.scaledepth.DepthResult",
            hostFqcn = "io.legado.app.core.host.scaledepth.ScaledepthHost",
            statsFqcn = "io.legado.app.core.host.scaledepth.ScaledepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scalefield",
            domain = "misc",
            displayName = "Scalefield",
            modelFqcn = "io.legado.app.core.host.scalefield.FieldRow",
            hostFqcn = "io.legado.app.core.host.scalefield.ScalefieldHost",
            statsFqcn = "io.legado.app.core.host.scalefield.ScalefieldStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scaleshift",
            domain = "misc",
            displayName = "Scaleshift",
            modelFqcn = "io.legado.app.core.host.scaleshift.ShiftResult",
            hostFqcn = "io.legado.app.core.host.scaleshift.ScaleshiftHost",
            statsFqcn = "io.legado.app.core.host.scaleshift.ScaleshiftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scribbleblank",
            domain = "blank",
            displayName = "Scribbleblank",
            modelFqcn = "io.legado.app.core.host.scribbleblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.scribbleblank.ScribbleblankHost",
            statsFqcn = "io.legado.app.core.host.scribbleblank.ScribbleblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scribblecolor",
            domain = "misc",
            displayName = "Scribblecolor",
            modelFqcn = "io.legado.app.core.host.scribblecolor.Tone",
            hostFqcn = "io.legado.app.core.host.scribblecolor.ScribblecolorHost",
            statsFqcn = "io.legado.app.core.host.scribblecolor.ScribblecolorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scribblepath",
            domain = "misc",
            displayName = "Scribblepath",
            modelFqcn = "io.legado.app.core.host.scribblepath.PathPoint",
            hostFqcn = "io.legado.app.core.host.scribblepath.ScribblepathHost",
            statsFqcn = "io.legado.app.core.host.scribblepath.ScribblepathStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scribbleundo",
            domain = "misc",
            displayName = "Scribbleundo",
            modelFqcn = "io.legado.app.core.host.scribbleundo.StrokeRecord",
            hostFqcn = "io.legado.app.core.host.scribbleundo.ScribbleundoHost",
            statsFqcn = "io.legado.app.core.host.scribbleundo.ScribbleundoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollbeat",
            domain = "misc",
            displayName = "Scroll Beat",
            modelFqcn = "io.legado.app.core.host.scrollbeat.BeatState",
            hostFqcn = "io.legado.app.core.host.scrollbeat.ScrollBeatHost",
            statsFqcn = "io.legado.app.core.host.scrollbeat.ScrollBeatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollblank",
            domain = "blank",
            displayName = "Scrollblank",
            modelFqcn = "io.legado.app.core.host.scrollblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.scrollblank.ScrollblankHost",
            statsFqcn = "io.legado.app.core.host.scrollblank.ScrollblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollrod",
            domain = "misc",
            displayName = "Scrollrod",
            modelFqcn = "io.legado.app.core.host.scrollrod.RodKind",
            hostFqcn = "io.legado.app.core.host.scrollrod.ScrollrodHost",
            statsFqcn = "io.legado.app.core.host.scrollrod.ScrollrodStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollshadow",
            domain = "misc",
            displayName = "Scroll Shadow",
            modelFqcn = "io.legado.app.core.host.scrollshadow.ShadowEdge",
            hostFqcn = "io.legado.app.core.host.scrollshadow.ScrollShadowHost",
            statsFqcn = "io.legado.app.core.host.scrollshadow.ScrollShadowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollsway",
            domain = "misc",
            displayName = "Scrollsway",
            modelFqcn = "io.legado.app.core.host.scrollsway.SwayKind",
            hostFqcn = "io.legado.app.core.host.scrollsway.ScrollswayHost",
            statsFqcn = "io.legado.app.core.host.scrollsway.ScrollswayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.scrollunroll",
            domain = "misc",
            displayName = "Scrollunroll",
            modelFqcn = "io.legado.app.core.host.scrollunroll.UnrollKind",
            hostFqcn = "io.legado.app.core.host.scrollunroll.ScrollunrollHost",
            statsFqcn = "io.legado.app.core.host.scrollunroll.ScrollunrollStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealblank",
            domain = "blank",
            displayName = "Seal Blank",
            modelFqcn = "io.legado.app.core.host.sealblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.sealblank.SealBlankHost",
            statsFqcn = "io.legado.app.core.host.sealblank.SealBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealcase",
            domain = "misc",
            displayName = "Sealcase",
            modelFqcn = "io.legado.app.core.host.sealcase.SealSlot",
            hostFqcn = "io.legado.app.core.host.sealcase.SealcaseHost",
            statsFqcn = "io.legado.app.core.host.sealcase.SealcaseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealink",
            domain = "ink",
            displayName = "Seal Ink",
            modelFqcn = "io.legado.app.core.host.sealink.InkInput",
            hostFqcn = "io.legado.app.core.host.sealink.SealInkHost",
            statsFqcn = "io.legado.app.core.host.sealink.SealInkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealpulse",
            domain = "misc",
            displayName = "Seal Pulse",
            modelFqcn = "io.legado.app.core.host.sealpulse.SealSpec",
            hostFqcn = "io.legado.app.core.host.sealpulse.SealPulseHost",
            statsFqcn = "io.legado.app.core.host.sealpulse.SealPulseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealribbon",
            domain = "misc",
            displayName = "Sealribbon",
            modelFqcn = "io.legado.app.core.host.sealribbon.RibbonDrop",
            hostFqcn = "io.legado.app.core.host.sealribbon.SealribbonHost",
            statsFqcn = "io.legado.app.core.host.sealribbon.SealribbonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealrot",
            domain = "misc",
            displayName = "Seal Rot",
            modelFqcn = "io.legado.app.core.host.sealrot.RotInput",
            hostFqcn = "io.legado.app.core.host.sealrot.SealRotHost",
            statsFqcn = "io.legado.app.core.host.sealrot.SealRotStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sealstamp",
            domain = "misc",
            displayName = "Seal Stamp",
            modelFqcn = "io.legado.app.core.host.sealstamp.StampInput",
            hostFqcn = "io.legado.app.core.host.sealstamp.SealStampHost",
            statsFqcn = "io.legado.app.core.host.sealstamp.SealStampStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchblank",
            domain = "blank",
            displayName = "Searchblank",
            modelFqcn = "io.legado.app.core.host.searchblank.BlankScenario",
            hostFqcn = "io.legado.app.core.host.searchblank.SearchblankHost",
            statsFqcn = "io.legado.app.core.host.searchblank.SearchblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchenginelist",
            domain = "list",
            displayName = "Search Engine List",
            modelFqcn = "io.legado.app.core.host.searchenginelist.EngineItem",
            hostFqcn = "io.legado.app.core.host.searchenginelist.SearchEngineListHost",
            statsFqcn = "io.legado.app.core.host.searchenginelist.SearchEngineListStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchfacet",
            domain = "misc",
            displayName = "Searchfacet",
            modelFqcn = "io.legado.app.core.host.searchfacet.FacetItem",
            hostFqcn = "io.legado.app.core.host.searchfacet.SearchfacetHost",
            statsFqcn = "io.legado.app.core.host.searchfacet.SearchfacetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchflip",
            domain = "misc",
            displayName = "Searchflip",
            modelFqcn = "io.legado.app.core.host.searchflip.FlipState",
            hostFqcn = "io.legado.app.core.host.searchflip.SearchflipHost",
            statsFqcn = "io.legado.app.core.host.searchflip.SearchflipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchhint",
            domain = "misc",
            displayName = "Searchhint",
            modelFqcn = "io.legado.app.core.host.searchhint.HintTier",
            hostFqcn = "io.legado.app.core.host.searchhint.SearchhintHost",
            statsFqcn = "io.legado.app.core.host.searchhint.SearchhintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchhistory",
            domain = "misc",
            displayName = "Search History",
            modelFqcn = "io.legado.app.core.host.searchhistory.HistoryEntry",
            hostFqcn = "io.legado.app.core.host.searchhistory.SearchHistoryHost",
            statsFqcn = "io.legado.app.core.host.searchhistory.SearchHistoryStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchhitnav",
            domain = "misc",
            displayName = "Search Hit Nav",
            modelFqcn = "io.legado.app.core.host.searchhitnav.Cursor",
            hostFqcn = "io.legado.app.core.host.searchhitnav.SearchHitNavHost",
            statsFqcn = "io.legado.app.core.host.searchhitnav.SearchHitNavStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchinput",
            domain = "misc",
            displayName = "Search Input",
            modelFqcn = "io.legado.app.core.host.searchinput.QueryState",
            hostFqcn = "io.legado.app.core.host.searchinput.SearchInputHost",
            statsFqcn = "io.legado.app.core.host.searchinput.SearchInputStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchmerge",
            domain = "misc",
            displayName = "Searchmerge",
            modelFqcn = "io.legado.app.core.host.searchmerge.MergeEntry",
            hostFqcn = "io.legado.app.core.host.searchmerge.SearchmergeHost",
            statsFqcn = "io.legado.app.core.host.searchmerge.SearchmergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchquotient",
            domain = "misc",
            displayName = "Searchquotient",
            modelFqcn = "io.legado.app.core.host.searchquotient.QuotientInput",
            hostFqcn = "io.legado.app.core.host.searchquotient.SearchquotientHost",
            statsFqcn = "io.legado.app.core.host.searchquotient.SearchquotientStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchrecall",
            domain = "misc",
            displayName = "Searchrecall",
            modelFqcn = "io.legado.app.core.host.searchrecall.RecallField",
            hostFqcn = "io.legado.app.core.host.searchrecall.SearchrecallHost",
            statsFqcn = "io.legado.app.core.host.searchrecall.SearchrecallStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchresult",
            domain = "misc",
            displayName = "Search Result",
            modelFqcn = "io.legado.app.core.host.searchresult.Hit",
            hostFqcn = "io.legado.app.core.host.searchresult.SearchResultHost",
            statsFqcn = "io.legado.app.core.host.searchresult.SearchResultStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchshelf",
            domain = "shelf",
            displayName = "Searchshelf",
            modelFqcn = "io.legado.app.core.host.searchshelf.ShelfPlacement",
            hostFqcn = "io.legado.app.core.host.searchshelf.SearchshelfHost",
            statsFqcn = "io.legado.app.core.host.searchshelf.SearchshelfStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.searchsuggest",
            domain = "misc",
            displayName = "Search Suggest",
            modelFqcn = "io.legado.app.core.host.searchsuggest.SuggestItem",
            hostFqcn = "io.legado.app.core.host.searchsuggest.SearchSuggestHost",
            statsFqcn = "io.legado.app.core.host.searchsuggest.SearchSuggestStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.selectionmenu",
            domain = "misc",
            displayName = "Selection Menu",
            modelFqcn = "io.legado.app.core.host.selectionmenu.MenuAction",
            hostFqcn = "io.legado.app.core.host.selectionmenu.SelectionMenuHost",
            statsFqcn = "io.legado.app.core.host.selectionmenu.SelectionMenuStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.settingblank",
            domain = "blank",
            displayName = "Settingblank",
            modelFqcn = "io.legado.app.core.host.settingblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.settingblank.SettingblankHost",
            statsFqcn = "io.legado.app.core.host.settingblank.SettingblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.settingfind",
            domain = "misc",
            displayName = "Settingfind",
            modelFqcn = "io.legado.app.core.host.settingfind.FindField",
            hostFqcn = "io.legado.app.core.host.settingfind.SettingfindHost",
            statsFqcn = "io.legado.app.core.host.settingfind.SettingfindStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.settinggroup",
            domain = "misc",
            displayName = "Settinggroup",
            modelFqcn = "io.legado.app.core.host.settinggroup.GroupEntry",
            hostFqcn = "io.legado.app.core.host.settinggroup.SettinggroupHost",
            statsFqcn = "io.legado.app.core.host.settinggroup.SettinggroupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.settinghint",
            domain = "misc",
            displayName = "Settinghint",
            modelFqcn = "io.legado.app.core.host.settinghint.HintSource",
            hostFqcn = "io.legado.app.core.host.settinghint.SettinghintHost",
            statsFqcn = "io.legado.app.core.host.settinghint.SettinghintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.settingsrows",
            domain = "misc",
            displayName = "Settings Rows",
            modelFqcn = "io.legado.app.core.host.settingsrows.RowKind",
            hostFqcn = "io.legado.app.core.host.settingsrows.SettingsRowsHost",
            statsFqcn = "io.legado.app.core.host.settingsrows.SettingsRowsStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sfxqueue",
            domain = "misc",
            displayName = "Sfx Queue",
            modelFqcn = "io.legado.app.core.host.sfxqueue.SfxKind",
            hostFqcn = "io.legado.app.core.host.sfxqueue.SfxQueueHost",
            statsFqcn = "io.legado.app.core.host.sfxqueue.SfxQueueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shadowblank",
            domain = "blank",
            displayName = "Shadowblank",
            modelFqcn = "io.legado.app.core.host.shadowblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.shadowblank.ShadowblankHost",
            statsFqcn = "io.legado.app.core.host.shadowblank.ShadowblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shadowdepth",
            domain = "misc",
            displayName = "Shadowdepth",
            modelFqcn = "io.legado.app.core.host.shadowdepth.LightDirection",
            hostFqcn = "io.legado.app.core.host.shadowdepth.ShadowdepthHost",
            statsFqcn = "io.legado.app.core.host.shadowdepth.ShadowdepthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shadowedge",
            domain = "misc",
            displayName = "Shadowedge",
            modelFqcn = "io.legado.app.core.host.shadowedge.Corner",
            hostFqcn = "io.legado.app.core.host.shadowedge.ShadowedgeHost",
            statsFqcn = "io.legado.app.core.host.shadowedge.ShadowedgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shadowwipe",
            domain = "misc",
            displayName = "Shadowwipe",
            modelFqcn = "io.legado.app.core.host.shadowwipe.WipeBand",
            hostFqcn = "io.legado.app.core.host.shadowwipe.ShadowwipeHost",
            statsFqcn = "io.legado.app.core.host.shadowwipe.ShadowwipeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sharecardflow",
            domain = "misc",
            displayName = "Share Card Flow",
            modelFqcn = "io.legado.app.core.host.sharecardflow.ShareTemplate",
            hostFqcn = "io.legado.app.core.host.sharecardflow.ShareCardFlowHost",
            statsFqcn = "io.legado.app.core.host.sharecardflow.ShareCardFlowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus",
            domain = "misc",
            displayName = "Shelfabacus",
            modelFqcn = "io.legado.app.core.host.shelfabacus.AbacusSpec",
            hostFqcn = "io.legado.app.core.host.shelfabacus.ShelfabacusHost",
            statsFqcn = "io.legado.app.core.host.shelfabacus.ShelfabacusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus2",
            domain = "misc",
            displayName = "Shelfabacus2",
            modelFqcn = "io.legado.app.core.host.shelfabacus2.Abacus2Spec",
            hostFqcn = "io.legado.app.core.host.shelfabacus2.Shelfabacus2Host",
            statsFqcn = "io.legado.app.core.host.shelfabacus2.Shelfabacus2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus3",
            domain = "misc",
            displayName = "Shelfabacus3",
            modelFqcn = "io.legado.app.core.host.shelfabacus3.Abacus3Spec",
            hostFqcn = "io.legado.app.core.host.shelfabacus3.Shelfabacus3Host",
            statsFqcn = "io.legado.app.core.host.shelfabacus3.Shelfabacus3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus5",
            domain = "misc",
            displayName = "Shelf Abacus5",
            modelFqcn = "io.legado.app.core.host.shelfabacus5.Abacus5Spec",
            hostFqcn = "io.legado.app.core.host.shelfabacus5.ShelfAbacus5Host",
            statsFqcn = "io.legado.app.core.host.shelfabacus5.Shelfabacus5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus6",
            domain = "misc",
            displayName = "Bead",
            modelFqcn = "io.legado.app.core.host.shelfabacus6.BeadModel",
            hostFqcn = "io.legado.app.core.host.shelfabacus6.BeadHost",
            statsFqcn = "io.legado.app.core.host.shelfabacus6.BeadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfabacus7",
            domain = "misc",
            displayName = "Rail",
            modelFqcn = "io.legado.app.core.host.shelfabacus7.RailModel",
            hostFqcn = "io.legado.app.core.host.shelfabacus7.RailHost",
            statsFqcn = "io.legado.app.core.host.shelfabacus7.RailStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfacanthus",
            domain = "misc",
            displayName = "Shelfacanthus",
            modelFqcn = "io.legado.app.core.host.shelfacanthus.AcanthusSpec",
            hostFqcn = "io.legado.app.core.host.shelfacanthus.ShelfacanthusHost",
            statsFqcn = "io.legado.app.core.host.shelfacanthus.ShelfacanthusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfacroter",
            domain = "misc",
            displayName = "Shelfacroter",
            modelFqcn = "io.legado.app.core.host.shelfacroter.AcroterSpec",
            hostFqcn = "io.legado.app.core.host.shelfacroter.ShelfacroterHost",
            statsFqcn = "io.legado.app.core.host.shelfacroter.ShelfacroterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfacroterion",
            domain = "misc",
            displayName = "Shelfacroterion",
            modelFqcn = "io.legado.app.core.host.shelfacroterion.AcroterionSpec",
            hostFqcn = "io.legado.app.core.host.shelfacroterion.ShelfacroterionHost",
            statsFqcn = "io.legado.app.core.host.shelfacroterion.ShelfacroterionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfact",
            domain = "misc",
            displayName = "Shelfact",
            modelFqcn = "io.legado.app.core.host.shelfact.ShelfActBook",
            hostFqcn = "io.legado.app.core.host.shelfact.ShelfactHost",
            statsFqcn = "io.legado.app.core.host.shelfact.ShelfactStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfalure",
            domain = "misc",
            displayName = "Shelfalure",
            modelFqcn = "io.legado.app.core.host.shelfalure.AlureSpec",
            hostFqcn = "io.legado.app.core.host.shelfalure.ShelfalureHost",
            statsFqcn = "io.legado.app.core.host.shelfalure.ShelfalureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfancon",
            domain = "misc",
            displayName = "Shelfancon",
            modelFqcn = "io.legado.app.core.host.shelfancon.AnconSpec",
            hostFqcn = "io.legado.app.core.host.shelfancon.ShelfanconHost",
            statsFqcn = "io.legado.app.core.host.shelfancon.ShelfanconStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfankon",
            domain = "misc",
            displayName = "Shelfankon",
            modelFqcn = "io.legado.app.core.host.shelfankon.AnkonSpec",
            hostFqcn = "io.legado.app.core.host.shelfankon.ShelfankonHost",
            statsFqcn = "io.legado.app.core.host.shelfankon.ShelfankonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfannex",
            domain = "misc",
            displayName = "Shelfannex",
            modelFqcn = "io.legado.app.core.host.shelfannex.AnnexSpec",
            hostFqcn = "io.legado.app.core.host.shelfannex.ShelfannexHost",
            statsFqcn = "io.legado.app.core.host.shelfannex.ShelfannexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfannulet",
            domain = "misc",
            displayName = "Shelfannulet",
            modelFqcn = "io.legado.app.core.host.shelfannulet.AnnuletSpec",
            hostFqcn = "io.legado.app.core.host.shelfannulet.ShelfannuletHost",
            statsFqcn = "io.legado.app.core.host.shelfannulet.ShelfannuletStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanta",
            domain = "misc",
            displayName = "Shelfanta",
            modelFqcn = "io.legado.app.core.host.shelfanta.AntaSpec",
            hostFqcn = "io.legado.app.core.host.shelfanta.ShelfantaHost",
            statsFqcn = "io.legado.app.core.host.shelfanta.ShelfantaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfantefix",
            domain = "misc",
            displayName = "Shelfantefix",
            modelFqcn = "io.legado.app.core.host.shelfantefix.AntefixSpec",
            hostFqcn = "io.legado.app.core.host.shelfantefix.ShelfantefixHost",
            statsFqcn = "io.legado.app.core.host.shelfantefix.ShelfantefixStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfantefix2",
            domain = "misc",
            displayName = "Shelfantefix2",
            modelFqcn = "io.legado.app.core.host.shelfantefix2.Antefix2Spec",
            hostFqcn = "io.legado.app.core.host.shelfantefix2.Shelfantefix2Host",
            statsFqcn = "io.legado.app.core.host.shelfantefix2.Shelfantefix2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfantefix5",
            domain = "misc",
            displayName = "Shelf Antefix5",
            modelFqcn = "io.legado.app.core.host.shelfantefix5.Antefix5Spec",
            hostFqcn = "io.legado.app.core.host.shelfantefix5.ShelfAntefix5Host",
            statsFqcn = "io.legado.app.core.host.shelfantefix5.ShelfAntefix5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemia",
            domain = "misc",
            displayName = "Shelfanthemia",
            modelFqcn = "io.legado.app.core.host.shelfanthemia.AnthemiaSpec",
            hostFqcn = "io.legado.app.core.host.shelfanthemia.ShelfanthemiaHost",
            statsFqcn = "io.legado.app.core.host.shelfanthemia.ShelfanthemiaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion",
            domain = "misc",
            displayName = "Shelfanthemion",
            modelFqcn = "io.legado.app.core.host.shelfanthemion.AnthemionSpec",
            hostFqcn = "io.legado.app.core.host.shelfanthemion.ShelfanthemionHost",
            statsFqcn = "io.legado.app.core.host.shelfanthemion.ShelfanthemionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion2",
            domain = "misc",
            displayName = "Shelfanthemion2",
            modelFqcn = "io.legado.app.core.host.shelfanthemion2.AnthemionSpec",
            hostFqcn = "io.legado.app.core.host.shelfanthemion2.Shelfanthemion2Host",
            statsFqcn = "io.legado.app.core.host.shelfanthemion2.Shelfanthemion2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion3",
            domain = "misc",
            displayName = "Shelfanthemion3",
            modelFqcn = "io.legado.app.core.host.shelfanthemion3.Anthemion3Spec",
            hostFqcn = "io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Host",
            statsFqcn = "io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion5",
            domain = "misc",
            displayName = "Shelfanthemion5",
            modelFqcn = "io.legado.app.core.host.shelfanthemion5.Anthemion5Spec",
            hostFqcn = "io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Host",
            statsFqcn = "io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion6",
            domain = "misc",
            displayName = "Anthemion",
            modelFqcn = "io.legado.app.core.host.shelfanthemion6.AnthemionModel",
            hostFqcn = "io.legado.app.core.host.shelfanthemion6.AnthemionHost",
            statsFqcn = "io.legado.app.core.host.shelfanthemion6.AnthemionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfanthemion7",
            domain = "misc",
            displayName = "Volute",
            modelFqcn = "io.legado.app.core.host.shelfanthemion7.VoluteModel",
            hostFqcn = "io.legado.app.core.host.shelfanthemion7.VoluteHost",
            statsFqcn = "io.legado.app.core.host.shelfanthemion7.VoluteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfapophyge",
            domain = "misc",
            displayName = "Shelfapophyge",
            modelFqcn = "io.legado.app.core.host.shelfapophyge.ApophygeSpec",
            hostFqcn = "io.legado.app.core.host.shelfapophyge.ShelfapophygeHost",
            statsFqcn = "io.legado.app.core.host.shelfapophyge.ShelfapophygeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfapron",
            domain = "misc",
            displayName = "Shelfapron",
            modelFqcn = "io.legado.app.core.host.shelfapron.ShelfapronSpec",
            hostFqcn = "io.legado.app.core.host.shelfapron.ShelfapronHost",
            statsFqcn = "io.legado.app.core.host.shelfapron.ShelfapronStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarchitrave",
            domain = "misc",
            displayName = "Shelfarchitrave",
            modelFqcn = "io.legado.app.core.host.shelfarchitrave.ArchitraveSpec",
            hostFqcn = "io.legado.app.core.host.shelfarchitrave.ShelfarchitraveHost",
            statsFqcn = "io.legado.app.core.host.shelfarchitrave.ShelfarchitraveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarchivolt",
            domain = "misc",
            displayName = "Shelfarchivolt",
            modelFqcn = "io.legado.app.core.host.shelfarchivolt.ArchivoltSpec",
            hostFqcn = "io.legado.app.core.host.shelfarchivolt.ShelfarchivoltHost",
            statsFqcn = "io.legado.app.core.host.shelfarchivolt.ShelfarchivoltStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarmatura",
            domain = "misc",
            displayName = "Shelfarmatura",
            modelFqcn = "io.legado.app.core.host.shelfarmatura.ArmaturaSpec",
            hostFqcn = "io.legado.app.core.host.shelfarmatura.ShelfarmaturaHost",
            statsFqcn = "io.legado.app.core.host.shelfarmatura.ShelfarmaturaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarmatura2",
            domain = "misc",
            displayName = "Shelf Armatura2",
            modelFqcn = "io.legado.app.core.host.shelfarmatura2.Armatura2Spec",
            hostFqcn = "io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Host",
            statsFqcn = "io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarmilla",
            domain = "misc",
            displayName = "Shelfarmilla",
            modelFqcn = "io.legado.app.core.host.shelfarmilla.ArmillaSpec",
            hostFqcn = "io.legado.app.core.host.shelfarmilla.ShelfarmillaHost",
            statsFqcn = "io.legado.app.core.host.shelfarmilla.ShelfarmillaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfarmilla2",
            domain = "misc",
            displayName = "Shelf Armilla2",
            modelFqcn = "io.legado.app.core.host.shelfarmilla2.Armilla2Spec",
            hostFqcn = "io.legado.app.core.host.shelfarmilla2.ShelfArmilla2Host",
            statsFqcn = "io.legado.app.core.host.shelfarmilla2.ShelfArmilla2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfastragal",
            domain = "misc",
            displayName = "Shelfastragal",
            modelFqcn = "io.legado.app.core.host.shelfastragal.AstragalSpec",
            hostFqcn = "io.legado.app.core.host.shelfastragal.ShelfastragalHost",
            statsFqcn = "io.legado.app.core.host.shelfastragal.ShelfastragalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbackboard",
            domain = "misc",
            displayName = "Shelfbackboard",
            modelFqcn = "io.legado.app.core.host.shelfbackboard.BackboardSpec",
            hostFqcn = "io.legado.app.core.host.shelfbackboard.ShelfbackboardHost",
            statsFqcn = "io.legado.app.core.host.shelfbackboard.ShelfbackboardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbaculus",
            domain = "misc",
            displayName = "Shelfbaculus",
            modelFqcn = "io.legado.app.core.host.shelfbaculus.BaculusSpec",
            hostFqcn = "io.legado.app.core.host.shelfbaculus.ShelfbaculusHost",
            statsFqcn = "io.legado.app.core.host.shelfbaculus.ShelfbaculusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbalteus",
            domain = "misc",
            displayName = "Shelfbalteus",
            modelFqcn = "io.legado.app.core.host.shelfbalteus.BalteusSpec",
            hostFqcn = "io.legado.app.core.host.shelfbalteus.ShelfbalteusHost",
            statsFqcn = "io.legado.app.core.host.shelfbalteus.ShelfbalteusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbead",
            domain = "misc",
            displayName = "Shelfbead",
            modelFqcn = "io.legado.app.core.host.shelfbead.BeadSpec",
            hostFqcn = "io.legado.app.core.host.shelfbead.ShelfbeadHost",
            statsFqcn = "io.legado.app.core.host.shelfbead.ShelfbeadStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbeading",
            domain = "misc",
            displayName = "Shelfbeading",
            modelFqcn = "io.legado.app.core.host.shelfbeading.BeadingSpec",
            hostFqcn = "io.legado.app.core.host.shelfbeading.ShelfbeadingHost",
            statsFqcn = "io.legado.app.core.host.shelfbeading.ShelfbeadingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbeadreel",
            domain = "misc",
            displayName = "Shelfbeadreel",
            modelFqcn = "io.legado.app.core.host.shelfbeadreel.BeadreelSpec",
            hostFqcn = "io.legado.app.core.host.shelfbeadreel.ShelfbeadreelHost",
            statsFqcn = "io.legado.app.core.host.shelfbeadreel.ShelfbeadreelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbevel",
            domain = "misc",
            displayName = "Shelfbevel",
            modelFqcn = "io.legado.app.core.host.shelfbevel.BevelSpec",
            hostFqcn = "io.legado.app.core.host.shelfbevel.ShelfbevelHost",
            statsFqcn = "io.legado.app.core.host.shelfbevel.ShelfbevelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbillet",
            domain = "misc",
            displayName = "Shelfbillet",
            modelFqcn = "io.legado.app.core.host.shelfbillet.BilletSpec",
            hostFqcn = "io.legado.app.core.host.shelfbillet.ShelfbilletHost",
            statsFqcn = "io.legado.app.core.host.shelfbillet.ShelfbilletStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfblank",
            domain = "blank",
            displayName = "Shelfblank",
            modelFqcn = "io.legado.app.core.host.shelfblank.BlankScene",
            hostFqcn = "io.legado.app.core.host.shelfblank.ShelfblankHost",
            statsFqcn = "io.legado.app.core.host.shelfblank.ShelfblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbookend",
            domain = "misc",
            displayName = "Shelfbookend",
            modelFqcn = "io.legado.app.core.host.shelfbookend.BookendSpec",
            hostFqcn = "io.legado.app.core.host.shelfbookend.ShelfbookendHost",
            statsFqcn = "io.legado.app.core.host.shelfbookend.ShelfbookendStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfbroach",
            domain = "misc",
            displayName = "Shelfbroach",
            modelFqcn = "io.legado.app.core.host.shelfbroach.BroachSpec",
            hostFqcn = "io.legado.app.core.host.shelfbroach.ShelfbroachHost",
            statsFqcn = "io.legado.app.core.host.shelfbroach.ShelfbroachStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcarrel",
            domain = "misc",
            displayName = "Shelfcarrel",
            modelFqcn = "io.legado.app.core.host.shelfcarrel.CarrelSpec",
            hostFqcn = "io.legado.app.core.host.shelfcarrel.ShelfcarrelHost",
            statsFqcn = "io.legado.app.core.host.shelfcarrel.ShelfcarrelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcartouche",
            domain = "misc",
            displayName = "Shelfcartouche",
            modelFqcn = "io.legado.app.core.host.shelfcartouche.CartoucheSpec",
            hostFqcn = "io.legado.app.core.host.shelfcartouche.ShelfcartoucheHost",
            statsFqcn = "io.legado.app.core.host.shelfcartouche.ShelfcartoucheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcatena",
            domain = "misc",
            displayName = "Shelfcatena",
            modelFqcn = "io.legado.app.core.host.shelfcatena.CatenaSpec",
            hostFqcn = "io.legado.app.core.host.shelfcatena.ShelfcatenaHost",
            statsFqcn = "io.legado.app.core.host.shelfcatena.ShelfcatenaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcatillus",
            domain = "misc",
            displayName = "Shelfcatillus",
            modelFqcn = "io.legado.app.core.host.shelfcatillus.CatillusSpec",
            hostFqcn = "io.legado.app.core.host.shelfcatillus.ShelfcatillusHost",
            statsFqcn = "io.legado.app.core.host.shelfcatillus.ShelfcatillusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcavetto",
            domain = "misc",
            displayName = "Shelfcavetto",
            modelFqcn = "io.legado.app.core.host.shelfcavetto.CavettoSpec",
            hostFqcn = "io.legado.app.core.host.shelfcavetto.ShelfcavettoHost",
            statsFqcn = "io.legado.app.core.host.shelfcavetto.ShelfcavettoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcavetto3",
            domain = "misc",
            displayName = "Shelfcavetto3",
            modelFqcn = "io.legado.app.core.host.shelfcavetto3.Cavetto3Spec",
            hostFqcn = "io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Host",
            statsFqcn = "io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfchamfer",
            domain = "misc",
            displayName = "Shelfchamfer",
            modelFqcn = "io.legado.app.core.host.shelfchamfer.ChamferSpec",
            hostFqcn = "io.legado.app.core.host.shelfchamfer.ShelfchamferHost",
            statsFqcn = "io.legado.app.core.host.shelfchamfer.ShelfchamferStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcolophon",
            domain = "misc",
            displayName = "Shelfcolophon",
            modelFqcn = "io.legado.app.core.host.shelfcolophon.ColophonSpec",
            hostFqcn = "io.legado.app.core.host.shelfcolophon.ShelfcolophonHost",
            statsFqcn = "io.legado.app.core.host.shelfcolophon.ShelfcolophonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcolumn",
            domain = "misc",
            displayName = "Shelfcolumn",
            modelFqcn = "io.legado.app.core.host.shelfcolumn.ColumnSpec",
            hostFqcn = "io.legado.app.core.host.shelfcolumn.ShelfcolumnHost",
            statsFqcn = "io.legado.app.core.host.shelfcolumn.ShelfcolumnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfconsole",
            domain = "misc",
            displayName = "Shelfconsole",
            modelFqcn = "io.legado.app.core.host.shelfconsole.ConsoleSpec",
            hostFqcn = "io.legado.app.core.host.shelfconsole.ShelfconsoleHost",
            statsFqcn = "io.legado.app.core.host.shelfconsole.ShelfconsoleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfconsole2",
            domain = "misc",
            displayName = "Shelfconsole2",
            modelFqcn = "io.legado.app.core.host.shelfconsole2.Console2Spec",
            hostFqcn = "io.legado.app.core.host.shelfconsole2.Shelfconsole2Host",
            statsFqcn = "io.legado.app.core.host.shelfconsole2.Shelfconsole2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcorbel",
            domain = "misc",
            displayName = "Shelfcorbel",
            modelFqcn = "io.legado.app.core.host.shelfcorbel.CorbelSpec",
            hostFqcn = "io.legado.app.core.host.shelfcorbel.ShelfcorbelHost",
            statsFqcn = "io.legado.app.core.host.shelfcorbel.ShelfcorbelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcorner",
            domain = "misc",
            displayName = "Shelfcorner",
            modelFqcn = "io.legado.app.core.host.shelfcorner.CornerSpec",
            hostFqcn = "io.legado.app.core.host.shelfcorner.ShelfcornerHost",
            statsFqcn = "io.legado.app.core.host.shelfcorner.ShelfcornerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcornice",
            domain = "misc",
            displayName = "Shelfcornice",
            modelFqcn = "io.legado.app.core.host.shelfcornice.CorniceSpec",
            hostFqcn = "io.legado.app.core.host.shelfcornice.ShelfcorniceHost",
            statsFqcn = "io.legado.app.core.host.shelfcornice.ShelfcorniceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcorona",
            domain = "misc",
            displayName = "Shelfcorona",
            modelFqcn = "io.legado.app.core.host.shelfcorona.CoronaSpec",
            hostFqcn = "io.legado.app.core.host.shelfcorona.ShelfcoronaHost",
            statsFqcn = "io.legado.app.core.host.shelfcorona.ShelfcoronaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcorridor",
            domain = "misc",
            displayName = "Shelfcorridor",
            modelFqcn = "io.legado.app.core.host.shelfcorridor.CorridorSpec",
            hostFqcn = "io.legado.app.core.host.shelfcorridor.ShelfcorridorHost",
            statsFqcn = "io.legado.app.core.host.shelfcorridor.ShelfcorridorStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcoverflow",
            domain = "misc",
            displayName = "Shelf Cover Flow",
            modelFqcn = "io.legado.app.core.host.shelfcoverflow.ColumnCount",
            hostFqcn = "io.legado.app.core.host.shelfcoverflow.ShelfCoverFlowHost",
            statsFqcn = "io.legado.app.core.host.shelfcoverflow.ShelfCoverFlowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcrepidoma",
            domain = "misc",
            displayName = "Shelfcrepidoma",
            modelFqcn = "io.legado.app.core.host.shelfcrepidoma.CrepidomaStage",
            hostFqcn = "io.legado.app.core.host.shelfcrepidoma.ShelfcrepidomaHost",
            statsFqcn = "io.legado.app.core.host.shelfcrepidoma.ShelfcrepidomaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcrepidoma2",
            domain = "misc",
            displayName = "Shelf Crepidoma2",
            modelFqcn = "io.legado.app.core.host.shelfcrepidoma2.Crepidoma2Spec",
            hostFqcn = "io.legado.app.core.host.shelfcrepidoma2.ShelfCrepidoma2Host",
            statsFqcn = "io.legado.app.core.host.shelfcrepidoma2.ShelfCrepidoma2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcrepidoma3",
            domain = "misc",
            displayName = "Shelf Crepidoma3",
            modelFqcn = "io.legado.app.core.host.shelfcrepidoma3.Crepidoma3Spec",
            hostFqcn = "io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Host",
            statsFqcn = "io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcrossette",
            domain = "misc",
            displayName = "Shelfcrossette",
            modelFqcn = "io.legado.app.core.host.shelfcrossette.CrossetteSpec",
            hostFqcn = "io.legado.app.core.host.shelfcrossette.ShelfcrossetteHost",
            statsFqcn = "io.legado.app.core.host.shelfcrossette.ShelfcrossetteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcupboard",
            domain = "misc",
            displayName = "Shelfcupboard",
            modelFqcn = "io.legado.app.core.host.shelfcupboard.CupboardSpec",
            hostFqcn = "io.legado.app.core.host.shelfcupboard.ShelfcupboardHost",
            statsFqcn = "io.legado.app.core.host.shelfcupboard.ShelfcupboardStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcyma",
            domain = "misc",
            displayName = "Shelfcyma",
            modelFqcn = "io.legado.app.core.host.shelfcyma.CymaSpec",
            hostFqcn = "io.legado.app.core.host.shelfcyma.ShelfcymaHost",
            statsFqcn = "io.legado.app.core.host.shelfcyma.ShelfcymaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcymatium",
            domain = "misc",
            displayName = "Shelfcymatium",
            modelFqcn = "io.legado.app.core.host.shelfcymatium.CymatiumSpec",
            hostFqcn = "io.legado.app.core.host.shelfcymatium.ShelfcymatiumHost",
            statsFqcn = "io.legado.app.core.host.shelfcymatium.ShelfcymatiumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcymatium2",
            domain = "misc",
            displayName = "Shelfcymatium2",
            modelFqcn = "io.legado.app.core.host.shelfcymatium2.CymatiumSpec",
            hostFqcn = "io.legado.app.core.host.shelfcymatium2.Shelfcymatium2Host",
            statsFqcn = "io.legado.app.core.host.shelfcymatium2.Shelfcymatium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfcymatium5",
            domain = "misc",
            displayName = "Shelfcymatium5",
            modelFqcn = "io.legado.app.core.host.shelfcymatium5.Cymatium5Spec",
            hostFqcn = "io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Host",
            statsFqcn = "io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfdentil",
            domain = "misc",
            displayName = "Shelfdentil",
            modelFqcn = "io.legado.app.core.host.shelfdentil.DentilSpec",
            hostFqcn = "io.legado.app.core.host.shelfdentil.ShelfdentilHost",
            statsFqcn = "io.legado.app.core.host.shelfdentil.ShelfdentilStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfdentil2",
            domain = "misc",
            displayName = "Shelfdentil2",
            modelFqcn = "io.legado.app.core.host.shelfdentil2.DentilSpec",
            hostFqcn = "io.legado.app.core.host.shelfdentil2.Shelfdentil2Host",
            statsFqcn = "io.legado.app.core.host.shelfdentil2.Shelfdentil2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfdivider",
            domain = "misc",
            displayName = "Shelfdivider",
            modelFqcn = "io.legado.app.core.host.shelfdivider.DividerSpec",
            hostFqcn = "io.legado.app.core.host.shelfdivider.ShelfdividerHost",
            statsFqcn = "io.legado.app.core.host.shelfdivider.ShelfdividerStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfdrop",
            domain = "misc",
            displayName = "Shelf Drop",
            modelFqcn = "io.legado.app.core.host.shelfdrop.DropItem",
            hostFqcn = "io.legado.app.core.host.shelfdrop.ShelfDropHost",
            statsFqcn = "io.legado.app.core.host.shelfdrop.ShelfDropStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfechinus",
            domain = "misc",
            displayName = "Shelfechinus",
            modelFqcn = "io.legado.app.core.host.shelfechinus.EchinusSpec",
            hostFqcn = "io.legado.app.core.host.shelfechinus.ShelfechinusHost",
            statsFqcn = "io.legado.app.core.host.shelfechinus.ShelfechinusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfechinus2",
            domain = "misc",
            displayName = "Shelfechinus2",
            modelFqcn = "io.legado.app.core.host.shelfechinus2.Echinus2Spec",
            hostFqcn = "io.legado.app.core.host.shelfechinus2.Shelfechinus2Host",
            statsFqcn = "io.legado.app.core.host.shelfechinus2.Shelfechinus2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfemptyfill",
            domain = "misc",
            displayName = "Shelf Empty Fill",
            modelFqcn = "io.legado.app.core.host.shelfemptyfill.EmptyReason",
            hostFqcn = "io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillHost",
            statsFqcn = "io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfepistyle",
            domain = "misc",
            displayName = "Shelfepistyle",
            modelFqcn = "io.legado.app.core.host.shelfepistyle.EpistyleSpec",
            hostFqcn = "io.legado.app.core.host.shelfepistyle.ShelfepistyleHost",
            statsFqcn = "io.legado.app.core.host.shelfepistyle.ShelfepistyleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfepistyle3",
            domain = "misc",
            displayName = "Shelf Epistyle3",
            modelFqcn = "io.legado.app.core.host.shelfepistyle3.Epistyle3Spec",
            hostFqcn = "io.legado.app.core.host.shelfepistyle3.ShelfEpistyle3Host",
            statsFqcn = "io.legado.app.core.host.shelfepistyle3.ShelfEpistyle3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelffascia",
            domain = "misc",
            displayName = "Shelffascia",
            modelFqcn = "io.legado.app.core.host.shelffascia.FasciaSpec",
            hostFqcn = "io.legado.app.core.host.shelffascia.ShelffasciaHost",
            statsFqcn = "io.legado.app.core.host.shelffascia.ShelffasciaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelffillet",
            domain = "misc",
            displayName = "Shelffillet",
            modelFqcn = "io.legado.app.core.host.shelffillet.FilletSpec",
            hostFqcn = "io.legado.app.core.host.shelffillet.ShelffilletHost",
            statsFqcn = "io.legado.app.core.host.shelffillet.ShelffilletStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelffleuron",
            domain = "misc",
            displayName = "Shelffleuron",
            modelFqcn = "io.legado.app.core.host.shelffleuron.FleuronSpec",
            hostFqcn = "io.legado.app.core.host.shelffleuron.ShelffleuronHost",
            statsFqcn = "io.legado.app.core.host.shelffleuron.ShelffleuronStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelffoot",
            domain = "misc",
            displayName = "Shelffoot",
            modelFqcn = "io.legado.app.core.host.shelffoot.FootSpec",
            hostFqcn = "io.legado.app.core.host.shelffoot.ShelffootHost",
            statsFqcn = "io.legado.app.core.host.shelffoot.ShelffootStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelffrieze",
            domain = "misc",
            displayName = "Shelffrieze",
            modelFqcn = "io.legado.app.core.host.shelffrieze.FriezeSpec",
            hostFqcn = "io.legado.app.core.host.shelffrieze.ShelffriezeHost",
            statsFqcn = "io.legado.app.core.host.shelffrieze.ShelffriezeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfglow",
            domain = "misc",
            displayName = "Shelfglow",
            modelFqcn = "io.legado.app.core.host.shelfglow.GlowSpot",
            hostFqcn = "io.legado.app.core.host.shelfglow.ShelfglowHost",
            statsFqcn = "io.legado.app.core.host.shelfglow.ShelfglowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgorge",
            domain = "misc",
            displayName = "Shelfgorge",
            modelFqcn = "io.legado.app.core.host.shelfgorge.GorgeSpec",
            hostFqcn = "io.legado.app.core.host.shelfgorge.ShelfgorgeHost",
            statsFqcn = "io.legado.app.core.host.shelfgorge.ShelfgorgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgorge2",
            domain = "misc",
            displayName = "Shelf Gorge2",
            modelFqcn = "io.legado.app.core.host.shelfgorge2.Gorge2Spec",
            hostFqcn = "io.legado.app.core.host.shelfgorge2.ShelfGorge2Host",
            statsFqcn = "io.legado.app.core.host.shelfgorge2.Shelfgorge2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgorge3",
            domain = "misc",
            displayName = "Shelf Gorge3",
            modelFqcn = "io.legado.app.core.host.shelfgorge3.Gorge3Spec",
            hostFqcn = "io.legado.app.core.host.shelfgorge3.ShelfGorge3Host",
            statsFqcn = "io.legado.app.core.host.shelfgorge3.Shelfgorge3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgorgerin",
            domain = "misc",
            displayName = "Shelfgorgerin",
            modelFqcn = "io.legado.app.core.host.shelfgorgerin.GorgerinSpec",
            hostFqcn = "io.legado.app.core.host.shelfgorgerin.ShelfgorgerinHost",
            statsFqcn = "io.legado.app.core.host.shelfgorgerin.ShelfgorgerinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgorgoneion",
            domain = "misc",
            displayName = "Shelfgorgoneion",
            modelFqcn = "io.legado.app.core.host.shelfgorgoneion.GorgoneionSpec",
            hostFqcn = "io.legado.app.core.host.shelfgorgoneion.ShelfgorgoneionHost",
            statsFqcn = "io.legado.app.core.host.shelfgorgoneion.ShelfgorgoneionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgroup",
            domain = "misc",
            displayName = "Shelf Group",
            modelFqcn = "io.legado.app.core.host.shelfgroup.GroupKind",
            hostFqcn = "io.legado.app.core.host.shelfgroup.ShelfGroupHost",
            statsFqcn = "io.legado.app.core.host.shelfgroup.ShelfGroupStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfgutta",
            domain = "misc",
            displayName = "Shelfgutta",
            modelFqcn = "io.legado.app.core.host.shelfgutta.GuttaSpec",
            hostFqcn = "io.legado.app.core.host.shelfgutta.ShelfguttaHost",
            statsFqcn = "io.legado.app.core.host.shelfgutta.ShelfguttaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfguttae",
            domain = "misc",
            displayName = "Shelfguttae",
            modelFqcn = "io.legado.app.core.host.shelfguttae.GuttaeSpec",
            hostFqcn = "io.legado.app.core.host.shelfguttae.ShelfguttaeHost",
            statsFqcn = "io.legado.app.core.host.shelfguttae.ShelfguttaeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfhelix",
            domain = "misc",
            displayName = "Shelfhelix",
            modelFqcn = "io.legado.app.core.host.shelfhelix.HelixSpec",
            hostFqcn = "io.legado.app.core.host.shelfhelix.ShelfhelixHost",
            statsFqcn = "io.legado.app.core.host.shelfhelix.ShelfhelixStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfhinge",
            domain = "misc",
            displayName = "Shelfhinge",
            modelFqcn = "io.legado.app.core.host.shelfhinge.HingeSpec",
            hostFqcn = "io.legado.app.core.host.shelfhinge.ShelfhingeHost",
            statsFqcn = "io.legado.app.core.host.shelfhinge.ShelfhingeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfhip",
            domain = "misc",
            displayName = "Shelfhip",
            modelFqcn = "io.legado.app.core.host.shelfhip.HipSpec",
            hostFqcn = "io.legado.app.core.host.shelfhip.ShelfhipHost",
            statsFqcn = "io.legado.app.core.host.shelfhip.ShelfhipStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfhoop",
            domain = "misc",
            displayName = "Shelfhoop",
            modelFqcn = "io.legado.app.core.host.shelfhoop.HoopSpec",
            hostFqcn = "io.legado.app.core.host.shelfhoop.ShelfhoopHost",
            statsFqcn = "io.legado.app.core.host.shelfhoop.ShelfhoopStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfhypotrachelium2",
            domain = "misc",
            displayName = "Shelfhypotrachelium2",
            modelFqcn = "io.legado.app.core.host.shelfhypotrachelium2.Hypotrachelium2Spec",
            hostFqcn = "io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Host",
            statsFqcn = "io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfimpost",
            domain = "misc",
            displayName = "Shelfimpost",
            modelFqcn = "io.legado.app.core.host.shelfimpost.ImpostSpec",
            hostFqcn = "io.legado.app.core.host.shelfimpost.ShelfimpostHost",
            statsFqcn = "io.legado.app.core.host.shelfimpost.ShelfimpostStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfjamb",
            domain = "misc",
            displayName = "Shelfjamb",
            modelFqcn = "io.legado.app.core.host.shelfjamb.JambSpec",
            hostFqcn = "io.legado.app.core.host.shelfjamb.ShelfjambHost",
            statsFqcn = "io.legado.app.core.host.shelfjamb.ShelfjambStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfkerf",
            domain = "misc",
            displayName = "Shelfkerf",
            modelFqcn = "io.legado.app.core.host.shelfkerf.KerfSpec",
            hostFqcn = "io.legado.app.core.host.shelfkerf.ShelfkerfHost",
            statsFqcn = "io.legado.app.core.host.shelfkerf.ShelfkerfStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfkeystone",
            domain = "stone",
            displayName = "Shelfkeystone",
            modelFqcn = "io.legado.app.core.host.shelfkeystone.KeystoneSpec",
            hostFqcn = "io.legado.app.core.host.shelfkeystone.ShelfkeystoneHost",
            statsFqcn = "io.legado.app.core.host.shelfkeystone.ShelfkeystoneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfledge",
            domain = "misc",
            displayName = "Shelfledge",
            modelFqcn = "io.legado.app.core.host.shelfledge.LedgeSpec",
            hostFqcn = "io.legado.app.core.host.shelfledge.ShelfledgeHost",
            statsFqcn = "io.legado.app.core.host.shelfledge.ShelfledgeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfledgebeam",
            domain = "misc",
            displayName = "Shelfledgebeam",
            modelFqcn = "io.legado.app.core.host.shelfledgebeam.LedgeBeamSpec",
            hostFqcn = "io.legado.app.core.host.shelfledgebeam.ShelfledgebeamHost",
            statsFqcn = "io.legado.app.core.host.shelfledgebeam.ShelfledgebeamStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmantel",
            domain = "misc",
            displayName = "Shelfmantel",
            modelFqcn = "io.legado.app.core.host.shelfmantel.MantelSpec",
            hostFqcn = "io.legado.app.core.host.shelfmantel.ShelfmantelHost",
            statsFqcn = "io.legado.app.core.host.shelfmantel.ShelfmantelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmeasure",
            domain = "misc",
            displayName = "Shelfmeasure",
            modelFqcn = "io.legado.app.core.host.shelfmeasure.MeasureSpec",
            hostFqcn = "io.legado.app.core.host.shelfmeasure.ShelfmeasureHost",
            statsFqcn = "io.legado.app.core.host.shelfmeasure.ShelfmeasureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmeniscus2",
            domain = "misc",
            displayName = "Meniscus",
            modelFqcn = "io.legado.app.core.host.shelfmeniscus2.MeniscusModel",
            hostFqcn = "io.legado.app.core.host.shelfmeniscus2.MeniscusHost",
            statsFqcn = "io.legado.app.core.host.shelfmeniscus2.MeniscusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmeniscus3",
            domain = "misc",
            displayName = "Rim",
            modelFqcn = "io.legado.app.core.host.shelfmeniscus3.RimModel",
            hostFqcn = "io.legado.app.core.host.shelfmeniscus3.RimHost",
            statsFqcn = "io.legado.app.core.host.shelfmeniscus3.RimStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmensa3",
            domain = "misc",
            displayName = "Shelf Mensa3",
            modelFqcn = "io.legado.app.core.host.shelfmensa3.Mensa3Spec",
            hostFqcn = "io.legado.app.core.host.shelfmensa3.ShelfMensa3Host",
            statsFqcn = "io.legado.app.core.host.shelfmensa3.ShelfMensa3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmensula",
            domain = "misc",
            displayName = "Shelfmensula",
            modelFqcn = "io.legado.app.core.host.shelfmensula.MensulaSpec",
            hostFqcn = "io.legado.app.core.host.shelfmensula.ShelfmensulaHost",
            statsFqcn = "io.legado.app.core.host.shelfmensula.ShelfmensulaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmetoche",
            domain = "misc",
            displayName = "Shelfmetoche",
            modelFqcn = "io.legado.app.core.host.shelfmetoche.MetocheSpec",
            hostFqcn = "io.legado.app.core.host.shelfmetoche.ShelfmetocheHost",
            statsFqcn = "io.legado.app.core.host.shelfmetoche.ShelfmetocheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmetope",
            domain = "misc",
            displayName = "Shelfmetope",
            modelFqcn = "io.legado.app.core.host.shelfmetope.MetopeSpec",
            hostFqcn = "io.legado.app.core.host.shelfmetope.ShelfmetopeHost",
            statsFqcn = "io.legado.app.core.host.shelfmetope.ShelfmetopeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmitre",
            domain = "misc",
            displayName = "Shelfmitre",
            modelFqcn = "io.legado.app.core.host.shelfmitre.MitreSpec",
            hostFqcn = "io.legado.app.core.host.shelfmitre.ShelfmitreHost",
            statsFqcn = "io.legado.app.core.host.shelfmitre.ShelfmitreStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmodillion",
            domain = "misc",
            displayName = "Shelfmodillion",
            modelFqcn = "io.legado.app.core.host.shelfmodillion.ModillionSpec",
            hostFqcn = "io.legado.app.core.host.shelfmodillion.ShelfmodillionHost",
            statsFqcn = "io.legado.app.core.host.shelfmodillion.ShelfmodillionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmoulding",
            domain = "misc",
            displayName = "Shelfmoulding",
            modelFqcn = "io.legado.app.core.host.shelfmoulding.MouldingSpec",
            hostFqcn = "io.legado.app.core.host.shelfmoulding.ShelfmouldingHost",
            statsFqcn = "io.legado.app.core.host.shelfmoulding.ShelfmouldingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmutule",
            domain = "misc",
            displayName = "Shelfmutule",
            modelFqcn = "io.legado.app.core.host.shelfmutule.MutuleSpec",
            hostFqcn = "io.legado.app.core.host.shelfmutule.ShelfmutuleHost",
            statsFqcn = "io.legado.app.core.host.shelfmutule.ShelfmutuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmutule5",
            domain = "misc",
            displayName = "Shelfmutule5",
            modelFqcn = "io.legado.app.core.host.shelfmutule5.Mutule5Spec",
            hostFqcn = "io.legado.app.core.host.shelfmutule5.Shelfmutule5Host",
            statsFqcn = "io.legado.app.core.host.shelfmutule5.Shelfmutule5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfmutulus",
            domain = "misc",
            displayName = "Shelfmutulus",
            modelFqcn = "io.legado.app.core.host.shelfmutulus.MutulusSpec",
            hostFqcn = "io.legado.app.core.host.shelfmutulus.ShelfmutulusHost",
            statsFqcn = "io.legado.app.core.host.shelfmutulus.ShelfmutulusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnarthex",
            domain = "misc",
            displayName = "Shelfnarthex",
            modelFqcn = "io.legado.app.core.host.shelfnarthex.NarthexSpec",
            hostFqcn = "io.legado.app.core.host.shelfnarthex.ShelfnarthexHost",
            statsFqcn = "io.legado.app.core.host.shelfnarthex.ShelfnarthexStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnebris",
            domain = "misc",
            displayName = "Shelfnebris",
            modelFqcn = "io.legado.app.core.host.shelfnebris.NebrisSpec",
            hostFqcn = "io.legado.app.core.host.shelfnebris.ShelfnebrisHost",
            statsFqcn = "io.legado.app.core.host.shelfnebris.ShelfnebrisStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnebris2",
            domain = "misc",
            displayName = "Shelf Nebris2",
            modelFqcn = "io.legado.app.core.host.shelfnebris2.Nebris2Spec",
            hostFqcn = "io.legado.app.core.host.shelfnebris2.ShelfNebris2Host",
            statsFqcn = "io.legado.app.core.host.shelfnebris2.ShelfNebris2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnebule",
            domain = "misc",
            displayName = "Shelfnebule",
            modelFqcn = "io.legado.app.core.host.shelfnebule.NebuleSpec",
            hostFqcn = "io.legado.app.core.host.shelfnebule.ShelfnebuleHost",
            statsFqcn = "io.legado.app.core.host.shelfnebule.ShelfnebuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnebuly",
            domain = "misc",
            displayName = "Shelfnebuly",
            modelFqcn = "io.legado.app.core.host.shelfnebuly.NebulySpec",
            hostFqcn = "io.legado.app.core.host.shelfnebuly.ShelfnebulyHost",
            statsFqcn = "io.legado.app.core.host.shelfnebuly.ShelfnebulyStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfnecking",
            domain = "misc",
            displayName = "Shelfnecking",
            modelFqcn = "io.legado.app.core.host.shelfnecking.NeckingSpec",
            hostFqcn = "io.legado.app.core.host.shelfnecking.ShelfneckingHost",
            statsFqcn = "io.legado.app.core.host.shelfnecking.ShelfneckingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfniche",
            domain = "misc",
            displayName = "Shelfniche",
            modelFqcn = "io.legado.app.core.host.shelfniche.NicheSpec",
            hostFqcn = "io.legado.app.core.host.shelfniche.ShelfnicheHost",
            statsFqcn = "io.legado.app.core.host.shelfniche.ShelfnicheStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfogee",
            domain = "misc",
            displayName = "Shelfogee",
            modelFqcn = "io.legado.app.core.host.shelfogee.OgeeSpec",
            hostFqcn = "io.legado.app.core.host.shelfogee.ShelfogeeHost",
            statsFqcn = "io.legado.app.core.host.shelfogee.ShelfogeeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfoven",
            domain = "misc",
            displayName = "Shelfoven",
            modelFqcn = "io.legado.app.core.host.shelfoven.OvenSpec",
            hostFqcn = "io.legado.app.core.host.shelfoven.ShelfovenHost",
            statsFqcn = "io.legado.app.core.host.shelfoven.ShelfovenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfovolo",
            domain = "misc",
            displayName = "Shelfovolo",
            modelFqcn = "io.legado.app.core.host.shelfovolo.OvoloSpec",
            hostFqcn = "io.legado.app.core.host.shelfovolo.ShelfovoloHost",
            statsFqcn = "io.legado.app.core.host.shelfovolo.ShelfovoloStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpalmette",
            domain = "misc",
            displayName = "Shelfpalmette",
            modelFqcn = "io.legado.app.core.host.shelfpalmette.PalmetteSpec",
            hostFqcn = "io.legado.app.core.host.shelfpalmette.ShelfpalmetteHost",
            statsFqcn = "io.legado.app.core.host.shelfpalmette.ShelfpalmetteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpedestal",
            domain = "misc",
            displayName = "Shelfpedestal",
            modelFqcn = "io.legado.app.core.host.shelfpedestal.PedestalSpec",
            hostFqcn = "io.legado.app.core.host.shelfpedestal.ShelfpedestalHost",
            statsFqcn = "io.legado.app.core.host.shelfpedestal.ShelfpedestalStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpediment",
            domain = "misc",
            displayName = "Shelfpediment",
            modelFqcn = "io.legado.app.core.host.shelfpediment.PedimentStage",
            hostFqcn = "io.legado.app.core.host.shelfpediment.ShelfpedimentHost",
            statsFqcn = "io.legado.app.core.host.shelfpediment.ShelfpedimentStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfperibolos",
            domain = "misc",
            displayName = "Shelfperibolos",
            modelFqcn = "io.legado.app.core.host.shelfperibolos.PeribolosSpec",
            hostFqcn = "io.legado.app.core.host.shelfperibolos.ShelfperibolosHost",
            statsFqcn = "io.legado.app.core.host.shelfperibolos.ShelfperibolosStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfperibolos2",
            domain = "misc",
            displayName = "Shelf Peribolos2",
            modelFqcn = "io.legado.app.core.host.shelfperibolos2.Peribolos2Spec",
            hostFqcn = "io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Host",
            statsFqcn = "io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfphiale",
            domain = "misc",
            displayName = "Shelfphiale",
            modelFqcn = "io.legado.app.core.host.shelfphiale.PhialeSpec",
            hostFqcn = "io.legado.app.core.host.shelfphiale.ShelfphialeHost",
            statsFqcn = "io.legado.app.core.host.shelfphiale.ShelfphialeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfplaque",
            domain = "misc",
            displayName = "Shelfplaque",
            modelFqcn = "io.legado.app.core.host.shelfplaque.PlaqueSpec",
            hostFqcn = "io.legado.app.core.host.shelfplaque.ShelfplaqueHost",
            statsFqcn = "io.legado.app.core.host.shelfplaque.ShelfplaqueStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfplatband",
            domain = "misc",
            displayName = "Shelfplatband",
            modelFqcn = "io.legado.app.core.host.shelfplatband.PlatbandSpec",
            hostFqcn = "io.legado.app.core.host.shelfplatband.ShelfplatbandHost",
            statsFqcn = "io.legado.app.core.host.shelfplatband.ShelfplatbandStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfplinth",
            domain = "misc",
            displayName = "Shelfplinth",
            modelFqcn = "io.legado.app.core.host.shelfplinth.PlinthSpec",
            hostFqcn = "io.legado.app.core.host.shelfplinth.ShelfplinthHost",
            statsFqcn = "io.legado.app.core.host.shelfplinth.ShelfplinthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfplinth2",
            domain = "misc",
            displayName = "Shelfplinth2",
            modelFqcn = "io.legado.app.core.host.shelfplinth2.PlinthSpec",
            hostFqcn = "io.legado.app.core.host.shelfplinth2.Shelfplinth2Host",
            statsFqcn = "io.legado.app.core.host.shelfplinth2.Shelfplinth2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfplumb",
            domain = "misc",
            displayName = "Shelfplumb",
            modelFqcn = "io.legado.app.core.host.shelfplumb.PlumbSpec",
            hostFqcn = "io.legado.app.core.host.shelfplumb.ShelfplumbHost",
            statsFqcn = "io.legado.app.core.host.shelfplumb.ShelfplumbStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpluteus",
            domain = "misc",
            displayName = "Shelfpluteus",
            modelFqcn = "io.legado.app.core.host.shelfpluteus.PluteusSpec",
            hostFqcn = "io.legado.app.core.host.shelfpluteus.ShelfpluteusHost",
            statsFqcn = "io.legado.app.core.host.shelfpluteus.ShelfpluteusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpolyspaston",
            domain = "misc",
            displayName = "Shelfpolyspaston",
            modelFqcn = "io.legado.app.core.host.shelfpolyspaston.PolyspastonSpec",
            hostFqcn = "io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonHost",
            statsFqcn = "io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpost",
            domain = "misc",
            displayName = "Shelfpost",
            modelFqcn = "io.legado.app.core.host.shelfpost.PostSpec",
            hostFqcn = "io.legado.app.core.host.shelfpost.ShelfpostHost",
            statsFqcn = "io.legado.app.core.host.shelfpost.ShelfpostStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfprogressring",
            domain = "misc",
            displayName = "Shelfprogressring",
            modelFqcn = "io.legado.app.core.host.shelfprogressring.RingSpec",
            hostFqcn = "io.legado.app.core.host.shelfprogressring.ShelfprogressringHost",
            statsFqcn = "io.legado.app.core.host.shelfprogressring.ShelfprogressringStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfproscaenium",
            domain = "misc",
            displayName = "Shelfproscaenium",
            modelFqcn = "io.legado.app.core.host.shelfproscaenium.ProscaeniumSpec",
            hostFqcn = "io.legado.app.core.host.shelfproscaenium.ShelfproscaeniumHost",
            statsFqcn = "io.legado.app.core.host.shelfproscaenium.ShelfproscaeniumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfproscaenium3",
            domain = "misc",
            displayName = "Shelf Proscaenium3",
            modelFqcn = "io.legado.app.core.host.shelfproscaenium3.Proscaenium3Spec",
            hostFqcn = "io.legado.app.core.host.shelfproscaenium3.ShelfProscaenium3Host",
            statsFqcn = "io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfprothyrum",
            domain = "misc",
            displayName = "Shelfprothyrum",
            modelFqcn = "io.legado.app.core.host.shelfprothyrum.ProthyrumSpec",
            hostFqcn = "io.legado.app.core.host.shelfprothyrum.ShelfprothyrumHost",
            statsFqcn = "io.legado.app.core.host.shelfprothyrum.ShelfprothyrumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfprothyrum2",
            domain = "misc",
            displayName = "Shelf Prothyrum2",
            modelFqcn = "io.legado.app.core.host.shelfprothyrum2.Prothyrum2Spec",
            hostFqcn = "io.legado.app.core.host.shelfprothyrum2.ShelfProthyrum2Host",
            statsFqcn = "io.legado.app.core.host.shelfprothyrum2.ShelfProthyrum2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpteroma",
            domain = "misc",
            displayName = "Pteroma",
            modelFqcn = "io.legado.app.core.host.shelfpteroma.PteromaStage",
            hostFqcn = "io.legado.app.core.host.shelfpteroma.PteromaHost",
            statsFqcn = "io.legado.app.core.host.shelfpteroma.PteromaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpulvinus",
            domain = "misc",
            displayName = "Shelfpulvinus",
            modelFqcn = "io.legado.app.core.host.shelfpulvinus.PulvinusSpec",
            hostFqcn = "io.legado.app.core.host.shelfpulvinus.ShelfpulvinusHost",
            statsFqcn = "io.legado.app.core.host.shelfpulvinus.ShelfpulvinusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfpulvinus2",
            domain = "misc",
            displayName = "Shelf Pulvinus2",
            modelFqcn = "io.legado.app.core.host.shelfpulvinus2.Pulvinus2Spec",
            hostFqcn = "io.legado.app.core.host.shelfpulvinus2.ShelfPulvinus2Host",
            statsFqcn = "io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfquirk",
            domain = "misc",
            displayName = "Shelfquirk",
            modelFqcn = "io.legado.app.core.host.shelfquirk.QuirkSpec",
            hostFqcn = "io.legado.app.core.host.shelfquirk.ShelfquirkHost",
            statsFqcn = "io.legado.app.core.host.shelfquirk.ShelfquirkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfquoin",
            domain = "misc",
            displayName = "Shelfquoin",
            modelFqcn = "io.legado.app.core.host.shelfquoin.QuoinSpec",
            hostFqcn = "io.legado.app.core.host.shelfquoin.ShelfquoinHost",
            statsFqcn = "io.legado.app.core.host.shelfquoin.ShelfquoinStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfrail",
            domain = "misc",
            displayName = "Shelfrail",
            modelFqcn = "io.legado.app.core.host.shelfrail.RailSpec",
            hostFqcn = "io.legado.app.core.host.shelfrail.ShelfrailHost",
            statsFqcn = "io.legado.app.core.host.shelfrail.ShelfrailStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfregion",
            domain = "misc",
            displayName = "Shelfregion",
            modelFqcn = "io.legado.app.core.host.shelfregion.RegionGrid",
            hostFqcn = "io.legado.app.core.host.shelfregion.ShelfregionHost",
            statsFqcn = "io.legado.app.core.host.shelfregion.ShelfregionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfregula",
            domain = "misc",
            displayName = "Shelfregula",
            modelFqcn = "io.legado.app.core.host.shelfregula.RegulaSpec",
            hostFqcn = "io.legado.app.core.host.shelfregula.ShelfregulaHost",
            statsFqcn = "io.legado.app.core.host.shelfregula.ShelfregulaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfrelic",
            domain = "misc",
            displayName = "Shelfrelic",
            modelFqcn = "io.legado.app.core.host.shelfrelic.RelicSpec",
            hostFqcn = "io.legado.app.core.host.shelfrelic.ShelfrelicHost",
            statsFqcn = "io.legado.app.core.host.shelfrelic.ShelfrelicStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfrelief",
            domain = "misc",
            displayName = "Shelfrelief",
            modelFqcn = "io.legado.app.core.host.shelfrelief.ReliefSpec",
            hostFqcn = "io.legado.app.core.host.shelfrelief.ShelfreliefHost",
            statsFqcn = "io.legado.app.core.host.shelfrelief.ShelfreliefStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfreturn",
            domain = "misc",
            displayName = "Shelfreturn",
            modelFqcn = "io.legado.app.core.host.shelfreturn.ReturnSpec",
            hostFqcn = "io.legado.app.core.host.shelfreturn.ShelfreturnHost",
            statsFqcn = "io.legado.app.core.host.shelfreturn.ShelfreturnStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfrosette",
            domain = "misc",
            displayName = "Shelfrosette",
            modelFqcn = "io.legado.app.core.host.shelfrosette.RosetteSpec",
            hostFqcn = "io.legado.app.core.host.shelfrosette.ShelfrosetteHost",
            statsFqcn = "io.legado.app.core.host.shelfrosette.ShelfrosetteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfrowlabel",
            domain = "misc",
            displayName = "Shelf Row Label",
            modelFqcn = "io.legado.app.core.host.shelfrowlabel.RowLabel",
            hostFqcn = "io.legado.app.core.host.shelfrowlabel.ShelfRowLabelHost",
            statsFqcn = "io.legado.app.core.host.shelfrowlabel.ShelfRowLabelStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfscamillus",
            domain = "misc",
            displayName = "Shelfscamillus",
            modelFqcn = "io.legado.app.core.host.shelfscamillus.ScamillusSpec",
            hostFqcn = "io.legado.app.core.host.shelfscamillus.ShelfscamillusHost",
            statsFqcn = "io.legado.app.core.host.shelfscamillus.ShelfscamillusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsconce",
            domain = "misc",
            displayName = "Shelfsconce",
            modelFqcn = "io.legado.app.core.host.shelfsconce.SconceSpec",
            hostFqcn = "io.legado.app.core.host.shelfsconce.ShelfsconceHost",
            statsFqcn = "io.legado.app.core.host.shelfsconce.ShelfsconceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfscotia",
            domain = "misc",
            displayName = "Shelfscotia",
            modelFqcn = "io.legado.app.core.host.shelfscotia.ScotiaSpec",
            hostFqcn = "io.legado.app.core.host.shelfscotia.ShelfscotiaHost",
            statsFqcn = "io.legado.app.core.host.shelfscotia.ShelfscotiaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfscotia5",
            domain = "misc",
            displayName = "Shelfscotia5",
            modelFqcn = "io.legado.app.core.host.shelfscotia5.Scotia5Spec",
            hostFqcn = "io.legado.app.core.host.shelfscotia5.Shelfscotia5Host",
            statsFqcn = "io.legado.app.core.host.shelfscotia5.Shelfscotia5Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsearchfilter",
            domain = "misc",
            displayName = "Shelf Search Filter",
            modelFqcn = "io.legado.app.core.host.shelfsearchfilter.FilterKind",
            hostFqcn = "io.legado.app.core.host.shelfsearchfilter.ShelfSearchFilterHost",
            statsFqcn = "io.legado.app.core.host.shelfsearchfilter.ShelfSearchFilterStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfseat",
            domain = "misc",
            displayName = "Shelfseat",
            modelFqcn = "io.legado.app.core.host.shelfseat.SeatSpec",
            hostFqcn = "io.legado.app.core.host.shelfseat.ShelfseatHost",
            statsFqcn = "io.legado.app.core.host.shelfseat.ShelfseatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsele",
            domain = "misc",
            displayName = "Shelsele",
            modelFqcn = "io.legado.app.core.host.shelfsele.SeleSpec",
            hostFqcn = "io.legado.app.core.host.shelfsele.ShelseleHost",
            statsFqcn = "io.legado.app.core.host.shelfsele.ShelseleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsigillum",
            domain = "misc",
            displayName = "Shelfsigillum",
            modelFqcn = "io.legado.app.core.host.shelfsigillum.SigillumSpec",
            hostFqcn = "io.legado.app.core.host.shelfsigillum.ShelfsigillumHost",
            statsFqcn = "io.legado.app.core.host.shelfsigillum.ShelfsigillumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsigma",
            domain = "misc",
            displayName = "Shelfsigma",
            modelFqcn = "io.legado.app.core.host.shelfsigma.SigmaSpec",
            hostFqcn = "io.legado.app.core.host.shelfsigma.ShelfsigmaHost",
            statsFqcn = "io.legado.app.core.host.shelfsigma.ShelfsigmaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsill",
            domain = "misc",
            displayName = "Shelfsill",
            modelFqcn = "io.legado.app.core.host.shelfsill.SillSpec",
            hostFqcn = "io.legado.app.core.host.shelfsill.ShelfsillHost",
            statsFqcn = "io.legado.app.core.host.shelfsill.ShelfsillStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsima",
            domain = "misc",
            displayName = "Shelfsima",
            modelFqcn = "io.legado.app.core.host.shelfsima.SimaSpec",
            hostFqcn = "io.legado.app.core.host.shelfsima.ShelfsimaHost",
            statsFqcn = "io.legado.app.core.host.shelfsima.ShelfsimaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsima2",
            domain = "misc",
            displayName = "Shelfsima2",
            modelFqcn = "io.legado.app.core.host.shelfsima2.Shelfsima2Spec",
            hostFqcn = "io.legado.app.core.host.shelfsima2.Shelfsima2Host",
            statsFqcn = "io.legado.app.core.host.shelfsima2.Shelfsima2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfslat",
            domain = "misc",
            displayName = "Shelfslat",
            modelFqcn = "io.legado.app.core.host.shelfslat.SlatSpec",
            hostFqcn = "io.legado.app.core.host.shelfslat.ShelfslatHost",
            statsFqcn = "io.legado.app.core.host.shelfslat.ShelfslatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsoccus",
            domain = "misc",
            displayName = "Shelfsoccus",
            modelFqcn = "io.legado.app.core.host.shelfsoccus.SoccusSpec",
            hostFqcn = "io.legado.app.core.host.shelfsoccus.ShelfsoccusHost",
            statsFqcn = "io.legado.app.core.host.shelfsoccus.ShelfsoccusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsocle",
            domain = "misc",
            displayName = "Shelfsocle",
            modelFqcn = "io.legado.app.core.host.shelfsocle.SocleSpec",
            hostFqcn = "io.legado.app.core.host.shelfsocle.ShelfsocleHost",
            statsFqcn = "io.legado.app.core.host.shelfsocle.ShelfsocleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfsort",
            domain = "misc",
            displayName = "Shelf Sort",
            modelFqcn = "io.legado.app.core.host.shelfsort.SortKey",
            hostFqcn = "io.legado.app.core.host.shelfsort.ShelfSortHost",
            statsFqcn = "io.legado.app.core.host.shelfsort.ShelfSortStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfspan",
            domain = "misc",
            displayName = "Shelfspan",
            modelFqcn = "io.legado.app.core.host.shelfspan.SpanSpec",
            hostFqcn = "io.legado.app.core.host.shelfspan.ShelfspanHost",
            statsFqcn = "io.legado.app.core.host.shelfspan.ShelfspanStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfspicatum",
            domain = "misc",
            displayName = "Shelfspicatum",
            modelFqcn = "io.legado.app.core.host.shelfspicatum.SpicatumSpec",
            hostFqcn = "io.legado.app.core.host.shelfspicatum.ShelfspicatumHost",
            statsFqcn = "io.legado.app.core.host.shelfspicatum.ShelfspicatumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfspine",
            domain = "misc",
            displayName = "Shelfspine",
            modelFqcn = "io.legado.app.core.host.shelfspine.SpineSpec",
            hostFqcn = "io.legado.app.core.host.shelfspine.ShelfspineHost",
            statsFqcn = "io.legado.app.core.host.shelfspine.ShelfspineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfspira",
            domain = "misc",
            displayName = "Shelfspira",
            modelFqcn = "io.legado.app.core.host.shelfspira.SpiraSpec",
            hostFqcn = "io.legado.app.core.host.shelfspira.ShelfspiraHost",
            statsFqcn = "io.legado.app.core.host.shelfspira.ShelfspiraStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfspira2",
            domain = "misc",
            displayName = "Shelf Spira2",
            modelFqcn = "io.legado.app.core.host.shelfspira2.Spira2Spec",
            hostFqcn = "io.legado.app.core.host.shelfspira2.ShelfSpira2Host",
            statsFqcn = "io.legado.app.core.host.shelfspira2.ShelfSpira2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfstile",
            domain = "misc",
            displayName = "Shelfstile",
            modelFqcn = "io.legado.app.core.host.shelfstile.StileSpec",
            hostFqcn = "io.legado.app.core.host.shelfstile.ShelfstileHost",
            statsFqcn = "io.legado.app.core.host.shelfstile.ShelfstileStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfstring",
            domain = "misc",
            displayName = "Shelfstring",
            modelFqcn = "io.legado.app.core.host.shelfstring.StringSpec",
            hostFqcn = "io.legado.app.core.host.shelfstring.ShelfstringHost",
            statsFqcn = "io.legado.app.core.host.shelfstring.ShelfstringStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfstucco",
            domain = "misc",
            displayName = "Shelfstucco",
            modelFqcn = "io.legado.app.core.host.shelfstucco.StuccoSpec",
            hostFqcn = "io.legado.app.core.host.shelfstucco.ShelfstuccoHost",
            statsFqcn = "io.legado.app.core.host.shelfstucco.ShelfstuccoStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfstylobate",
            domain = "misc",
            displayName = "Shelfstylobate",
            modelFqcn = "io.legado.app.core.host.shelfstylobate.StylobateStage",
            hostFqcn = "io.legado.app.core.host.shelfstylobate.ShelfstylobateHost",
            statsFqcn = "io.legado.app.core.host.shelfstylobate.ShelfstylobateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfstylobate2",
            domain = "misc",
            displayName = "Shelf Stylobate2",
            modelFqcn = "io.legado.app.core.host.shelfstylobate2.Stylobate2Spec",
            hostFqcn = "io.legado.app.core.host.shelfstylobate2.ShelfStylobate2Host",
            statsFqcn = "io.legado.app.core.host.shelfstylobate2.ShelfStylobate2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfswing",
            domain = "misc",
            displayName = "Shelfswing",
            modelFqcn = "io.legado.app.core.host.shelfswing.SwingSpec",
            hostFqcn = "io.legado.app.core.host.shelfswing.ShelfswingHost",
            statsFqcn = "io.legado.app.core.host.shelfswing.ShelfswingStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftaenia",
            domain = "misc",
            displayName = "Shelftaenia",
            modelFqcn = "io.legado.app.core.host.shelftaenia.TaeniaSpec",
            hostFqcn = "io.legado.app.core.host.shelftaenia.ShelftaeniaHost",
            statsFqcn = "io.legado.app.core.host.shelftaenia.ShelftaeniaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftholus",
            domain = "misc",
            displayName = "Shelftholus",
            modelFqcn = "io.legado.app.core.host.shelftholus.TholusSpec",
            hostFqcn = "io.legado.app.core.host.shelftholus.ShelftholusHost",
            statsFqcn = "io.legado.app.core.host.shelftholus.ShelftholusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftier",
            domain = "misc",
            displayName = "Shelftier",
            modelFqcn = "io.legado.app.core.host.shelftier.TierSpec",
            hostFqcn = "io.legado.app.core.host.shelftier.ShelftierHost",
            statsFqcn = "io.legado.app.core.host.shelftier.ShelftierStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftorus",
            domain = "misc",
            displayName = "Shelftorus",
            modelFqcn = "io.legado.app.core.host.shelftorus.TorusSpec",
            hostFqcn = "io.legado.app.core.host.shelftorus.ShelftorusHost",
            statsFqcn = "io.legado.app.core.host.shelftorus.ShelftorusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftorus2",
            domain = "misc",
            displayName = "Shelftorus2",
            modelFqcn = "io.legado.app.core.host.shelftorus2.Torus2Spec",
            hostFqcn = "io.legado.app.core.host.shelftorus2.Shelftorus2Host",
            statsFqcn = "io.legado.app.core.host.shelftorus2.Shelftorus2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftriglyph",
            domain = "misc",
            displayName = "Shelftriglyph",
            modelFqcn = "io.legado.app.core.host.shelftriglyph.TriglyphSpec",
            hostFqcn = "io.legado.app.core.host.shelftriglyph.ShelftriglyphHost",
            statsFqcn = "io.legado.app.core.host.shelftriglyph.ShelftriglyphStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftriglyph2",
            domain = "misc",
            displayName = "Shelftriglyph",
            modelFqcn = "io.legado.app.core.host.shelftriglyph2.TriglyphSpec",
            hostFqcn = "io.legado.app.core.host.shelftriglyph2.ShelftriglyphHost",
            statsFqcn = "io.legado.app.core.host.shelftriglyph2.ShelftriglyphStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftriglyph4",
            domain = "misc",
            displayName = "Shelftriglyph4",
            modelFqcn = "io.legado.app.core.host.shelftriglyph4.Triglyph4Spec",
            hostFqcn = "io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Host",
            statsFqcn = "io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftrochilus",
            domain = "misc",
            displayName = "Shelftrochilus",
            modelFqcn = "io.legado.app.core.host.shelftrochilus.TrochilusSpec",
            hostFqcn = "io.legado.app.core.host.shelftrochilus.ShelftrochilusHost",
            statsFqcn = "io.legado.app.core.host.shelftrochilus.ShelftrochilusStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelftympanum",
            domain = "misc",
            displayName = "Shelftympanum",
            modelFqcn = "io.legado.app.core.host.shelftympanum.TympanumSpec",
            hostFqcn = "io.legado.app.core.host.shelftympanum.ShelftympanumHost",
            statsFqcn = "io.legado.app.core.host.shelftympanum.ShelftympanumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvalance",
            domain = "misc",
            displayName = "Shelfvalance",
            modelFqcn = "io.legado.app.core.host.shelfvalance.ValanceSpec",
            hostFqcn = "io.legado.app.core.host.shelfvalance.ShelfvalanceHost",
            statsFqcn = "io.legado.app.core.host.shelfvalance.ShelfvalanceStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvellum",
            domain = "misc",
            displayName = "Shelfvellum",
            modelFqcn = "io.legado.app.core.host.shelfvellum.VellumSpec",
            hostFqcn = "io.legado.app.core.host.shelfvellum.ShelfvellumHost",
            statsFqcn = "io.legado.app.core.host.shelfvellum.ShelfvellumStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfverge",
            domain = "misc",
            displayName = "Shelfverge",
            modelFqcn = "io.legado.app.core.host.shelfverge.VergeSpec",
            hostFqcn = "io.legado.app.core.host.shelfverge.ShelfvergeHost",
            statsFqcn = "io.legado.app.core.host.shelfverge.ShelfvergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvitta",
            domain = "misc",
            displayName = "Shelfvitta",
            modelFqcn = "io.legado.app.core.host.shelfvitta.VittaSpec",
            hostFqcn = "io.legado.app.core.host.shelfvitta.ShelfvittaHost",
            statsFqcn = "io.legado.app.core.host.shelfvitta.ShelfvittaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvitta2",
            domain = "misc",
            displayName = "Shelf Vitta2",
            modelFqcn = "io.legado.app.core.host.shelfvitta2.Vitta2Spec",
            hostFqcn = "io.legado.app.core.host.shelfvitta2.ShelfVitta2Host",
            statsFqcn = "io.legado.app.core.host.shelfvitta2.ShelfVitta2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvolute",
            domain = "misc",
            displayName = "Shelfvolute",
            modelFqcn = "io.legado.app.core.host.shelfvolute.VoluteSpec",
            hostFqcn = "io.legado.app.core.host.shelfvolute.ShelfvoluteHost",
            statsFqcn = "io.legado.app.core.host.shelfvolute.ShelfvoluteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvolute2",
            domain = "misc",
            displayName = "Shelfvolute2",
            modelFqcn = "io.legado.app.core.host.shelfvolute2.VoluteSpec",
            hostFqcn = "io.legado.app.core.host.shelfvolute2.Shelfvolute2Host",
            statsFqcn = "io.legado.app.core.host.shelfvolute2.Shelfvolute2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvolute3",
            domain = "misc",
            displayName = "Shelfvolute3",
            modelFqcn = "io.legado.app.core.host.shelfvolute3.Volute3Spec",
            hostFqcn = "io.legado.app.core.host.shelfvolute3.Shelfvolute3Host",
            statsFqcn = "io.legado.app.core.host.shelfvolute3.Shelfvolute3Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfvoussoir",
            domain = "misc",
            displayName = "Shelfvoussoir",
            modelFqcn = "io.legado.app.core.host.shelfvoussoir.VoussoirSpec",
            hostFqcn = "io.legado.app.core.host.shelfvoussoir.ShelfvoussoirHost",
            statsFqcn = "io.legado.app.core.host.shelfvoussoir.ShelfvoussoirStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelfweight",
            domain = "weight",
            displayName = "Shelfweight",
            modelFqcn = "io.legado.app.core.host.shelfweight.WeightSpec",
            hostFqcn = "io.legado.app.core.host.shelfweight.ShelfweightHost",
            statsFqcn = "io.legado.app.core.host.shelfweight.ShelfweightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelpane",
            domain = "misc",
            displayName = "Shelfpane",
            modelFqcn = "io.legado.app.core.host.shelpane.PaneCell",
            hostFqcn = "io.legado.app.core.host.shelpane.ShelfpaneHost",
            statsFqcn = "io.legado.app.core.host.shelpane.ShelfpaneStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelpatera",
            domain = "misc",
            displayName = "Shelpatera",
            modelFqcn = "io.legado.app.core.host.shelpatera.PateraSpec",
            hostFqcn = "io.legado.app.core.host.shelpatera.ShelpateraHost",
            statsFqcn = "io.legado.app.core.host.shelpatera.ShelpateraStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelpinnacle",
            domain = "misc",
            displayName = "Shelpinnacle",
            modelFqcn = "io.legado.app.core.host.shelpinnacle.PinnacleSpec",
            hostFqcn = "io.legado.app.core.host.shelpinnacle.ShelpinnacleHost",
            statsFqcn = "io.legado.app.core.host.shelpinnacle.ShelpinnacleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelvesconcheon",
            domain = "misc",
            displayName = "Shelvesconcheon",
            modelFqcn = "io.legado.app.core.host.shelvesconcheon.EscutcheonSpec",
            hostFqcn = "io.legado.app.core.host.shelvesconcheon.ShelvesconcheonHost",
            statsFqcn = "io.legado.app.core.host.shelvesconcheon.ShelvesconcheonStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shelvespline",
            domain = "misc",
            displayName = "Shelvespline",
            modelFqcn = "io.legado.app.core.host.shelvespline.SplineSpec",
            hostFqcn = "io.legado.app.core.host.shelvespline.ShelvesplineHost",
            statsFqcn = "io.legado.app.core.host.shelvespline.ShelvesplineStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shortcutblank",
            domain = "blank",
            displayName = "Shortcutblank",
            modelFqcn = "io.legado.app.core.host.shortcutblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.shortcutblank.ShortcutblankHost",
            statsFqcn = "io.legado.app.core.host.shortcutblank.ShortcutblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shortcutconflict",
            domain = "misc",
            displayName = "Shortcutconflict",
            modelFqcn = "io.legado.app.core.host.shortcutconflict.ConflictPair",
            hostFqcn = "io.legado.app.core.host.shortcutconflict.ShortcutconflictHost",
            statsFqcn = "io.legado.app.core.host.shortcutconflict.ShortcutconflictStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shortcuthint",
            domain = "misc",
            displayName = "Shortcuthint",
            modelFqcn = "io.legado.app.core.host.shortcuthint.HintState",
            hostFqcn = "io.legado.app.core.host.shortcuthint.ShortcuthintHost",
            statsFqcn = "io.legado.app.core.host.shortcuthint.ShortcuthintStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.shortcutmap",
            domain = "map",
            displayName = "Shortcutmap",
            modelFqcn = "io.legado.app.core.host.shortcutmap.MapHit",
            hostFqcn = "io.legado.app.core.host.shortcutmap.ShortcutmapHost",
            statsFqcn = "io.legado.app.core.host.shortcutmap.ShortcutmapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sigalign",
            domain = "misc",
            displayName = "Sigalign",
            modelFqcn = "io.legado.app.core.host.sigalign.AlignResult",
            hostFqcn = "io.legado.app.core.host.sigalign.SigalignHost",
            statsFqcn = "io.legado.app.core.host.sigalign.SigalignStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sigblank",
            domain = "blank",
            displayName = "Sigblank",
            modelFqcn = "io.legado.app.core.host.sigblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.sigblank.SigblankHost",
            statsFqcn = "io.legado.app.core.host.sigblank.SigblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sigmark",
            domain = "misc",
            displayName = "Sigmark",
            modelFqcn = "io.legado.app.core.host.sigmark.MarkTier",
            hostFqcn = "io.legado.app.core.host.sigmark.SigmarkHost",
            statsFqcn = "io.legado.app.core.host.sigmark.SigmarkStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sigorder",
            domain = "misc",
            displayName = "Sigorder",
            modelFqcn = "io.legado.app.core.host.sigorder.OrderEntry",
            hostFqcn = "io.legado.app.core.host.sigorder.SigorderHost",
            statsFqcn = "io.legado.app.core.host.sigorder.SigorderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silkblank",
            domain = "blank",
            displayName = "Silk Blank",
            modelFqcn = "io.legado.app.core.host.silkblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.silkblank.SilkBlankHost",
            statsFqcn = "io.legado.app.core.host.silkblank.SilkBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silkgap",
            domain = "misc",
            displayName = "Silk Gap",
            modelFqcn = "io.legado.app.core.host.silkgap.GapSpec",
            hostFqcn = "io.legado.app.core.host.silkgap.SilkGapHost",
            statsFqcn = "io.legado.app.core.host.silkgap.SilkGapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silktexture",
            domain = "misc",
            displayName = "Silk Texture",
            modelFqcn = "io.legado.app.core.host.silktexture.SilkSpec",
            hostFqcn = "io.legado.app.core.host.silktexture.SilkTextureHost",
            statsFqcn = "io.legado.app.core.host.silktexture.SilkTextureStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silkwarp",
            domain = "misc",
            displayName = "Silk Warp",
            modelFqcn = "io.legado.app.core.host.silkwarp.WarpSpec",
            hostFqcn = "io.legado.app.core.host.silkwarp.SilkWarpHost",
            statsFqcn = "io.legado.app.core.host.silkwarp.SilkWarpStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silkweft",
            domain = "misc",
            displayName = "Silk Weft",
            modelFqcn = "io.legado.app.core.host.silkweft.WeftSpec",
            hostFqcn = "io.legado.app.core.host.silkweft.SilkWeftHost",
            statsFqcn = "io.legado.app.core.host.silkweft.SilkWeftStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silverblank",
            domain = "blank",
            displayName = "Silver Blank",
            modelFqcn = "io.legado.app.core.host.silverblank.BlankInput",
            hostFqcn = "io.legado.app.core.host.silverblank.SilverBlankHost",
            statsFqcn = "io.legado.app.core.host.silverblank.SilverBlankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silverrule",
            domain = "misc",
            displayName = "Silver Rule",
            modelFqcn = "io.legado.app.core.host.silverrule.RuleInput",
            hostFqcn = "io.legado.app.core.host.silverrule.SilverRuleHost",
            statsFqcn = "io.legado.app.core.host.silverrule.SilverRuleStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silverseg",
            domain = "misc",
            displayName = "Silver Seg",
            modelFqcn = "io.legado.app.core.host.silverseg.SegInput",
            hostFqcn = "io.legado.app.core.host.silverseg.SilverSegHost",
            statsFqcn = "io.legado.app.core.host.silverseg.SilverSegStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.silverwear",
            domain = "misc",
            displayName = "Silver Wear",
            modelFqcn = "io.legado.app.core.host.silverwear.WearInput",
            hostFqcn = "io.legado.app.core.host.silverwear.SilverWearHost",
            statsFqcn = "io.legado.app.core.host.silverwear.SilverWearStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skeletonpulse",
            domain = "misc",
            displayName = "Skeletonpulse",
            modelFqcn = "io.legado.app.core.host.skeletonpulse.PulseState",
            hostFqcn = "io.legado.app.core.host.skeletonpulse.SkeletonpulseHost",
            statsFqcn = "io.legado.app.core.host.skeletonpulse.SkeletonpulseStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skeletonspec",
            domain = "misc",
            displayName = "Skeletonspec",
            modelFqcn = "io.legado.app.core.host.skeletonspec.SpecPageKind",
            hostFqcn = "io.legado.app.core.host.skeletonspec.SkeletonspecHost",
            statsFqcn = "io.legado.app.core.host.skeletonspec.SkeletonspecStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skeltonblank",
            domain = "blank",
            displayName = "Skeltonblank",
            modelFqcn = "io.legado.app.core.host.skeltonblank.SkipReason",
            hostFqcn = "io.legado.app.core.host.skeltonblank.SkeltonblankHost",
            statsFqcn = "io.legado.app.core.host.skeltonblank.SkeltonblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skeltonswap",
            domain = "misc",
            displayName = "Skeltonswap",
            modelFqcn = "io.legado.app.core.host.skeltonswap.SwapState",
            hostFqcn = "io.legado.app.core.host.skeltonswap.SkeltonswapHost",
            statsFqcn = "io.legado.app.core.host.skeltonswap.SkeltonswapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skinblend",
            domain = "misc",
            displayName = "Skinblend",
            modelFqcn = "io.legado.app.core.host.skinblend.BlendSpec",
            hostFqcn = "io.legado.app.core.host.skinblend.SkinblendHost",
            statsFqcn = "io.legado.app.core.host.skinblend.SkinblendStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skincontrast",
            domain = "misc",
            displayName = "Skincontrast",
            modelFqcn = "io.legado.app.core.host.skincontrast.ContrastSpec",
            hostFqcn = "io.legado.app.core.host.skincontrast.SkincontrastHost",
            statsFqcn = "io.legado.app.core.host.skincontrast.SkincontrastStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skinmigrate",
            domain = "misc",
            displayName = "Skinmigrate",
            modelFqcn = "io.legado.app.core.host.skinmigrate.MigrateToken",
            hostFqcn = "io.legado.app.core.host.skinmigrate.SkinmigrateHost",
            statsFqcn = "io.legado.app.core.host.skinmigrate.SkinmigrateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.skintoken",
            domain = "misc",
            displayName = "Skintoken",
            modelFqcn = "io.legado.app.core.host.skintoken.TokenKind",
            hostFqcn = "io.legado.app.core.host.skintoken.SkintokenHost",
            statsFqcn = "io.legado.app.core.host.skintoken.SkintokenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slatbind",
            domain = "misc",
            displayName = "Slatbind",
            modelFqcn = "io.legado.app.core.host.slatbind.SlatbindMark",
            hostFqcn = "io.legado.app.core.host.slatbind.SlatbindHost",
            statsFqcn = "io.legado.app.core.host.slatbind.SlatbindStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slatblank",
            domain = "blank",
            displayName = "Slatblank",
            modelFqcn = "io.legado.app.core.host.slatblank.BlankCase",
            hostFqcn = "io.legado.app.core.host.slatblank.SlatblankHost",
            statsFqcn = "io.legado.app.core.host.slatblank.SlatblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slatgap",
            domain = "misc",
            displayName = "Slatgap",
            modelFqcn = "io.legado.app.core.host.slatgap.SlatgapMark",
            hostFqcn = "io.legado.app.core.host.slatgap.SlatgapHost",
            statsFqcn = "io.legado.app.core.host.slatgap.SlatgapStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slatorder",
            domain = "misc",
            displayName = "Slatorder",
            modelFqcn = "io.legado.app.core.host.slatorder.SlatorderMark",
            hostFqcn = "io.legado.app.core.host.slatorder.SlatorderHost",
            statsFqcn = "io.legado.app.core.host.slatorder.SlatorderStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sleeveblank",
            domain = "blank",
            displayName = "Sleeveblank",
            modelFqcn = "io.legado.app.core.host.sleeveblank.SleeveblankInput",
            hostFqcn = "io.legado.app.core.host.sleeveblank.SleeveblankHost",
            statsFqcn = "io.legado.app.core.host.sleeveblank.SleeveblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sleevefit",
            domain = "misc",
            displayName = "Sleevefit",
            modelFqcn = "io.legado.app.core.host.sleevefit.SleevefitInput",
            hostFqcn = "io.legado.app.core.host.sleevefit.SleevefitHost",
            statsFqcn = "io.legado.app.core.host.sleevefit.SleevefitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sleevegrip",
            domain = "misc",
            displayName = "Sleevegrip",
            modelFqcn = "io.legado.app.core.host.sleevegrip.SleevegripInput",
            hostFqcn = "io.legado.app.core.host.sleevegrip.SleevegripHost",
            statsFqcn = "io.legado.app.core.host.sleevegrip.SleevegripStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sleeveopen",
            domain = "misc",
            displayName = "Sleeveopen",
            modelFqcn = "io.legado.app.core.host.sleeveopen.SleeveopenInput",
            hostFqcn = "io.legado.app.core.host.sleeveopen.SleeveopenHost",
            statsFqcn = "io.legado.app.core.host.sleeveopen.SleeveopenStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slipcaseblank",
            domain = "blank",
            displayName = "Slipcaseblank",
            modelFqcn = "io.legado.app.core.host.slipcaseblank.SlipcaseblankInput",
            hostFqcn = "io.legado.app.core.host.slipcaseblank.SlipcaseblankHost",
            statsFqcn = "io.legado.app.core.host.slipcaseblank.SlipcaseblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slipcasedraw",
            domain = "misc",
            displayName = "Slipcasedraw",
            modelFqcn = "io.legado.app.core.host.slipcasedraw.SlipcasedrawInput",
            hostFqcn = "io.legado.app.core.host.slipcasedraw.SlipcasedrawHost",
            statsFqcn = "io.legado.app.core.host.slipcasedraw.SlipcasedrawStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slipcasefit",
            domain = "misc",
            displayName = "Slipcasefit",
            modelFqcn = "io.legado.app.core.host.slipcasefit.SlipcasefitInput",
            hostFqcn = "io.legado.app.core.host.slipcasefit.SlipcasefitHost",
            statsFqcn = "io.legado.app.core.host.slipcasefit.SlipcasefitStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.slipcasetab",
            domain = "misc",
            displayName = "Slipcasetab",
            modelFqcn = "io.legado.app.core.host.slipcasetab.SlipcasetabInput",
            hostFqcn = "io.legado.app.core.host.slipcasetab.SlipcasetabHost",
            statsFqcn = "io.legado.app.core.host.slipcasetab.SlipcasetabStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sourceblank",
            domain = "blank",
            displayName = "Sourceblank",
            modelFqcn = "io.legado.app.core.host.sourceblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.sourceblank.SourceblankHost",
            statsFqcn = "io.legado.app.core.host.sourceblank.SourceblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sourcehealth",
            domain = "misc",
            displayName = "Sourcehealth",
            modelFqcn = "io.legado.app.core.host.sourcehealth.HealthRecord",
            hostFqcn = "io.legado.app.core.host.sourcehealth.SourcehealthHost",
            statsFqcn = "io.legado.app.core.host.sourcehealth.SourcehealthStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sourcesort",
            domain = "misc",
            displayName = "Sourcesort",
            modelFqcn = "io.legado.app.core.host.sourcesort.SortableSource",
            hostFqcn = "io.legado.app.core.host.sourcesort.SourcesortHost",
            statsFqcn = "io.legado.app.core.host.sourcesort.SourcesortStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.sourcestate",
            domain = "misc",
            displayName = "Sourcestate",
            modelFqcn = "io.legado.app.core.host.sourcestate.SourceToggle",
            hostFqcn = "io.legado.app.core.host.sourcestate.SourcestateHost",
            statsFqcn = "io.legado.app.core.host.sourcestate.SourcestateStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.speckarea",
            domain = "misc",
            displayName = "Speckarea",
            modelFqcn = "io.legado.app.core.host.speckarea.SpeckareaMark",
            hostFqcn = "io.legado.app.core.host.speckarea.SpeckareaHost",
            statsFqcn = "io.legado.app.core.host.speckarea.SpeckareaStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.speckblank",
            domain = "blank",
            displayName = "Speckblank",
            modelFqcn = "io.legado.app.core.host.speckblank.SpeckblankMark",
            hostFqcn = "io.legado.app.core.host.speckblank.SpeckblankHost",
            statsFqcn = "io.legado.app.core.host.speckblank.SpeckblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.speckmerge",
            domain = "misc",
            displayName = "Speckmerge",
            modelFqcn = "io.legado.app.core.host.speckmerge.SpeckmergeMark",
            hostFqcn = "io.legado.app.core.host.speckmerge.SpeckmergeHost",
            statsFqcn = "io.legado.app.core.host.speckmerge.SpeckmergeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.speckseed",
            domain = "misc",
            displayName = "Speckseed",
            modelFqcn = "io.legado.app.core.host.speckseed.SpeckseedMark",
            hostFqcn = "io.legado.app.core.host.speckseed.SpeckseedHost",
            statsFqcn = "io.legado.app.core.host.speckseed.SpeckseedStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spineblank",
            domain = "blank",
            displayName = "Spineblank",
            modelFqcn = "io.legado.app.core.host.spineblank.SpineblankOutcome",
            hostFqcn = "io.legado.app.core.host.spineblank.SpineblankHost",
            statsFqcn = "io.legado.app.core.host.spineblank.SpineblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spineblank2",
            domain = "misc",
            displayName = "Spineblank2",
            modelFqcn = "io.legado.app.core.host.spineblank2.Spineblank2Outcome",
            hostFqcn = "io.legado.app.core.host.spineblank2.Spineblank2Host",
            statsFqcn = "io.legado.app.core.host.spineblank2.Spineblank2Stats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spinecurve",
            domain = "misc",
            displayName = "Spinecurve",
            modelFqcn = "io.legado.app.core.host.spinecurve.SpinecurveSpec",
            hostFqcn = "io.legado.app.core.host.spinecurve.SpinecurveHost",
            statsFqcn = "io.legado.app.core.host.spinecurve.SpinecurveStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spineflat",
            domain = "misc",
            displayName = "Spineflat",
            modelFqcn = "io.legado.app.core.host.spineflat.SpineflatSpec",
            hostFqcn = "io.legado.app.core.host.spineflat.SpineflatHost",
            statsFqcn = "io.legado.app.core.host.spineflat.SpineflatStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spinelight",
            domain = "misc",
            displayName = "Spinelight",
            modelFqcn = "io.legado.app.core.host.spinelight.SpinelightOutcome",
            hostFqcn = "io.legado.app.core.host.spinelight.SpinelightHost",
            statsFqcn = "io.legado.app.core.host.spinelight.SpinelightStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spineshadow",
            domain = "misc",
            displayName = "Spineshadow",
            modelFqcn = "io.legado.app.core.host.spineshadow.SpineshadowRect",
            hostFqcn = "io.legado.app.core.host.spineshadow.SpineshadowHost",
            statsFqcn = "io.legado.app.core.host.spineshadow.SpineshadowStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spinetext",
            domain = "text",
            displayName = "Spinetext",
            modelFqcn = "io.legado.app.core.host.spinetext.SpinetextOutcome",
            hostFqcn = "io.legado.app.core.host.spinetext.SpinetextHost",
            statsFqcn = "io.legado.app.core.host.spinetext.SpinetextStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.spinetik",
            domain = "misc",
            displayName = "Spinetik",
            modelFqcn = "io.legado.app.core.host.spinetik.SpinetikOutcome",
            hostFqcn = "io.legado.app.core.host.spinetik.SpinetikHost",
            statsFqcn = "io.legado.app.core.host.spinetik.SpinetikStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.springmotion",
            domain = "misc",
            displayName = "Spring Motion",
            modelFqcn = "io.legado.app.core.host.springmotion.SpringSpec",
            hostFqcn = "io.legado.app.core.host.springmotion.SpringMotionHost",
            statsFqcn = "io.legado.app.core.host.springmotion.SpringMotionStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.srcbudget",
            domain = "misc",
            displayName = "Srcbudget",
            modelFqcn = "io.legado.app.core.host.srcbudget.BudgetRule",
            hostFqcn = "io.legado.app.core.host.srcbudget.SrcbudgetHost",
            statsFqcn = "io.legado.app.core.host.srcbudget.SrcbudgetStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.srcdigest",
            domain = "misc",
            displayName = "Srcdigest",
            modelFqcn = "io.legado.app.core.host.srcdigest.SourceRule",
            hostFqcn = "io.legado.app.core.host.srcdigest.SrcdigestHost",
            statsFqcn = "io.legado.app.core.host.srcdigest.SrcdigestStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.srcprobe",
            domain = "misc",
            displayName = "Srcprobe",
            modelFqcn = "io.legado.app.core.host.srcprobe.ProbeKind",
            hostFqcn = "io.legado.app.core.host.srcprobe.SrcprobeHost",
            statsFqcn = "io.legado.app.core.host.srcprobe.SrcprobeStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.srcrepair",
            domain = "misc",
            displayName = "Srcrepair",
            modelFqcn = "io.legado.app.core.host.srcrepair.RepairDraft",
            hostFqcn = "io.legado.app.core.host.srcrepair.SrcrepairHost",
            statsFqcn = "io.legado.app.core.host.srcrepair.SrcrepairStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.starblank",
            domain = "blank",
            displayName = "Starblank",
            modelFqcn = "io.legado.app.core.host.starblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.starblank.StarblankHost",
            statsFqcn = "io.legado.app.core.host.starblank.StarblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.starburst",
            domain = "misc",
            displayName = "Starburst",
            modelFqcn = "io.legado.app.core.host.starburst.BurstSpec",
            hostFqcn = "io.legado.app.core.host.starburst.StarburstHost",
            statsFqcn = "io.legado.app.core.host.starburst.StarburstStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.starcount",
            domain = "misc",
            displayName = "Starcount",
            modelFqcn = "io.legado.app.core.host.starcount.CountSpec",
            hostFqcn = "io.legado.app.core.host.starcount.StarcountHost",
            statsFqcn = "io.legado.app.core.host.starcount.StarcountStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.starray",
            domain = "misc",
            displayName = "Starray",
            modelFqcn = "io.legado.app.core.host.starray.RaySpec",
            hostFqcn = "io.legado.app.core.host.starray.StarrayHost",
            statsFqcn = "io.legado.app.core.host.starray.StarrayStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statblank",
            domain = "blank",
            displayName = "Statblank",
            modelFqcn = "io.legado.app.core.host.statblank.BlankKind",
            hostFqcn = "io.legado.app.core.host.statblank.StatblankHost",
            statsFqcn = "io.legado.app.core.host.statblank.StatblankStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statgazette",
            domain = "misc",
            displayName = "Statgazette",
            modelFqcn = "io.legado.app.core.host.statgazette.GazetteRecord",
            hostFqcn = "io.legado.app.core.host.statgazette.StatgazetteHost",
            statsFqcn = "io.legado.app.core.host.statgazette.StatgazetteStats",
            dependsOnAndroid = false
        ),
        HostEntry(
            pkg = "io.legado.app.core.host.statreport",
            domain = "misc",
            displayName = "Statreport",
            modelFqcn = "io.legado.app.core.host.statreport.ReportMetric",
            hostFqcn = "io.legado.app.core.host.statreport.StatreportHost",
            statsFqcn = "io.legado.app.core.host.statreport.StatreportStats",
            dependsOnAndroid = false
        ),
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
            pkg = "io.legado.app.core.host.swiperule",
            domain = "misc",
            displayName = "Swiperule",
            modelFqcn = "io.legado.app.core.host.swiperule.RuleDir",
            hostFqcn = "io.legado.app.core.host.swiperule.SwiperuleHost",
            statsFqcn = "io.legado.app.core.host.swiperule.SwiperuleStats",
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
            pkg = "io.legado.app.core.host.windowlattice",
            domain = "misc",
            displayName = "Window Lattice",
            modelFqcn = "io.legado.app.core.host.windowlattice.LatticeCell",
            hostFqcn = "io.legado.app.core.host.windowlattice.WindowLatticeHost",
            statsFqcn = "io.legado.app.core.host.windowlattice.WindowLatticeStats",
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
        )
    )
}
