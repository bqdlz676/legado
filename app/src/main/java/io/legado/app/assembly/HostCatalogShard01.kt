// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

internal object HostCatalogShard01 {
    val entries: List<HostEntry> = listOf(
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
            pkg = "io.legado.app.core.host.audiobookmark",
            domain = "misc",
            displayName = "Audiobookmark",
            modelFqcn = "io.legado.app.core.host.audiobookmark.AudioBookmark",
            hostFqcn = "io.legado.app.core.host.audiobookmark.AudiobookmarkHost",
            statsFqcn = "io.legado.app.core.host.audiobookmark.AudiobookmarkStats",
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
            pkg = "io.legado.app.core.host.backupselect",
            domain = "misc",
            displayName = "Backupselect",
            modelFqcn = "io.legado.app.core.host.backupselect.SelectItem",
            hostFqcn = "io.legado.app.core.host.backupselect.BackupselectHost",
            statsFqcn = "io.legado.app.core.host.backupselect.BackupselectStats",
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
            pkg = "io.legado.app.core.host.battlerank",
            domain = "rank",
            displayName = "Battlerank",
            modelFqcn = "io.legado.app.core.host.battlerank.RankEntry",
            hostFqcn = "io.legado.app.core.host.battlerank.BattlerankHost",
            statsFqcn = "io.legado.app.core.host.battlerank.BattlerankStats",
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
            pkg = "io.legado.app.core.host.bookcardgrid",
            domain = "misc",
            displayName = "Book Card Grid",
            modelFqcn = "io.legado.app.core.host.bookcardgrid.CardSize",
            hostFqcn = "io.legado.app.core.host.bookcardgrid.BookCardGridHost",
            statsFqcn = "io.legado.app.core.host.bookcardgrid.BookCardGridStats",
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
            pkg = "io.legado.app.core.host.bracketangle",
            domain = "misc",
            displayName = "Angle",
            modelFqcn = "io.legado.app.core.host.bracketangle.AngleIssue",
            hostFqcn = "io.legado.app.core.host.bracketangle.AngleHost",
            statsFqcn = "io.legado.app.core.host.bracketangle.AngleStats",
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
            pkg = "io.legado.app.core.host.chapterlistpane",
            domain = "misc",
            displayName = "Chapter List Pane",
            modelFqcn = "io.legado.app.core.host.chapterlistpane.ChapterMark",
            hostFqcn = "io.legado.app.core.host.chapterlistpane.ChapterListPaneHost",
            statsFqcn = "io.legado.app.core.host.chapterlistpane.ChapterListPaneStats",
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
            pkg = "io.legado.app.core.host.cpcbase",
            domain = "misc",
            displayName = "Cpcbase",
            modelFqcn = "io.legado.app.core.host.cpcbase.BasePolygon",
            hostFqcn = "io.legado.app.core.host.cpcbase.CpcbaseHost",
            statsFqcn = "io.legado.app.core.host.cpcbase.CpcbaseStats",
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
            pkg = "io.legado.app.core.host.dictpick",
            domain = "misc",
            displayName = "Dictpick",
            modelFqcn = "io.legado.app.core.host.dictpick.PickSpan",
            hostFqcn = "io.legado.app.core.host.dictpick.DictpickHost",
            statsFqcn = "io.legado.app.core.host.dictpick.DictpickStats",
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
            pkg = "io.legado.app.core.host.explorefade",
            domain = "misc",
            displayName = "Explorefade",
            modelFqcn = "io.legado.app.core.host.explorefade.FadeReason",
            hostFqcn = "io.legado.app.core.host.explorefade.ExplorefadeHost",
            statsFqcn = null,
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
            pkg = "io.legado.app.core.host.fontsize",
            domain = "misc",
            displayName = "Fontsize",
            modelFqcn = "io.legado.app.core.host.fontsize.FontsizeStage",
            hostFqcn = "io.legado.app.core.host.fontsize.FontsizeHost",
            statsFqcn = "io.legado.app.core.host.fontsize.FontsizeStats",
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
            pkg = "io.legado.app.core.host.hmark",
            domain = "misc",
            displayName = "Hmark",
            modelFqcn = "io.legado.app.core.host.hmark.MarkInput",
            hostFqcn = "io.legado.app.core.host.hmark.HmarkHost",
            statsFqcn = "io.legado.app.core.host.hmark.HmarkStats",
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
            pkg = "io.legado.app.core.host.importqueue",
            domain = "misc",
            displayName = "Import Queue",
            modelFqcn = "io.legado.app.core.host.importqueue.ImportStatus",
            hostFqcn = "io.legado.app.core.host.importqueue.ImportQueueHost",
            statsFqcn = "io.legado.app.core.host.importqueue.ImportQueueStats",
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
            pkg = "io.legado.app.core.host.moonphase",
            domain = "misc",
            displayName = "Moonphase",
            modelFqcn = "io.legado.app.core.host.moonphase.MoonSpec",
            hostFqcn = "io.legado.app.core.host.moonphase.MoonphaseHost",
            statsFqcn = "io.legado.app.core.host.moonphase.MoonphaseStats",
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
            pkg = "io.legado.app.core.host.pageturn",
            domain = "misc",
            displayName = "Pageturn",
            modelFqcn = "io.legado.app.core.host.pageturn.TurnState",
            hostFqcn = "io.legado.app.core.host.pageturn.PageturnHost",
            statsFqcn = "io.legado.app.core.host.pageturn.TurnStats",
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
            pkg = "io.legado.app.core.host.pomefruit",
            domain = "fruit",
            displayName = "Pomefruit",
            modelFqcn = "io.legado.app.core.host.pomefruit.FruitReason",
            hostFqcn = "io.legado.app.core.host.pomefruit.PomefruitHost",
            statsFqcn = "io.legado.app.core.host.pomefruit.PomefruitStats",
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
            pkg = "io.legado.app.core.host.readingscrinium",
            domain = "scrinium",
            displayName = "Readingscrinium",
            modelFqcn = "io.legado.app.core.host.readingscrinium.ScriniumSpec",
            hostFqcn = "io.legado.app.core.host.readingscrinium.ReadingscriniumHost",
            statsFqcn = "io.legado.app.core.host.readingscrinium.ReadingscriniumStats",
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
            pkg = "io.legado.app.core.host.readprogress",
            domain = "misc",
            displayName = "Read Progress",
            modelFqcn = "io.legado.app.core.host.readprogress.VolumePlan",
            hostFqcn = "io.legado.app.core.host.readprogress.ReadProgressHost",
            statsFqcn = "io.legado.app.core.host.readprogress.ReadProgressStats",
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
            pkg = "io.legado.app.core.host.searchblank",
            domain = "blank",
            displayName = "Searchblank",
            modelFqcn = "io.legado.app.core.host.searchblank.BlankScenario",
            hostFqcn = "io.legado.app.core.host.searchblank.SearchblankHost",
            statsFqcn = "io.legado.app.core.host.searchblank.SearchblankStats",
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
            pkg = "io.legado.app.core.host.shelfdivider",
            domain = "misc",
            displayName = "Shelfdivider",
            modelFqcn = "io.legado.app.core.host.shelfdivider.DividerSpec",
            hostFqcn = "io.legado.app.core.host.shelfdivider.ShelfdividerHost",
            statsFqcn = "io.legado.app.core.host.shelfdivider.ShelfdividerStats",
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
            pkg = "io.legado.app.core.host.shelfkeystone",
            domain = "stone",
            displayName = "Shelfkeystone",
            modelFqcn = "io.legado.app.core.host.shelfkeystone.KeystoneSpec",
            hostFqcn = "io.legado.app.core.host.shelfkeystone.ShelfkeystoneHost",
            statsFqcn = "io.legado.app.core.host.shelfkeystone.ShelfkeystoneStats",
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
            pkg = "io.legado.app.core.host.shelfsort",
            domain = "misc",
            displayName = "Shelf Sort",
            modelFqcn = "io.legado.app.core.host.shelfsort.SortKey",
            hostFqcn = "io.legado.app.core.host.shelfsort.ShelfSortHost",
            statsFqcn = "io.legado.app.core.host.shelfsort.ShelfSortStats",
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
            pkg = "io.legado.app.core.host.skincontrast",
            domain = "misc",
            displayName = "Skincontrast",
            modelFqcn = "io.legado.app.core.host.skincontrast.ContrastSpec",
            hostFqcn = "io.legado.app.core.host.skincontrast.SkincontrastHost",
            statsFqcn = "io.legado.app.core.host.skincontrast.SkincontrastStats",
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
            pkg = "io.legado.app.core.host.statreport",
            domain = "misc",
            displayName = "Statreport",
            modelFqcn = "io.legado.app.core.host.statreport.ReportMetric",
            hostFqcn = "io.legado.app.core.host.statreport.StatreportHost",
            statsFqcn = "io.legado.app.core.host.statreport.StatreportStats",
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
            pkg = "io.legado.app.core.host.texttransform",
            domain = "form",
            displayName = "Text Transform",
            modelFqcn = "io.legado.app.core.host.texttransform.TransformKind",
            hostFqcn = "io.legado.app.core.host.texttransform.TextTransformHost",
            statsFqcn = "io.legado.app.core.host.texttransform.TextTransformStats",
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
            pkg = "io.legado.app.core.host.ttsvoice",
            domain = "misc",
            displayName = "Ttsvoice",
            modelFqcn = "io.legado.app.core.host.ttsvoice.VoiceCandidate",
            hostFqcn = "io.legado.app.core.host.ttsvoice.TtsvoiceHost",
            statsFqcn = "io.legado.app.core.host.ttsvoice.TtsvoiceStats",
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
            pkg = "io.legado.app.core.host.volumetristate",
            domain = "misc",
            displayName = "Volume Tri State",
            modelFqcn = "io.legado.app.core.host.volumetristate.VolumeMode",
            hostFqcn = "io.legado.app.core.host.volumetristate.VolumeTriStateHost",
            statsFqcn = "io.legado.app.core.host.volumetristate.VolumeTriStateStats",
            dependsOnAndroid = false
        )
    )
}
