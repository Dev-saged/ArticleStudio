# code-index (يُولَّد تلقائياً — لا تقرأه كاملاً)

> الاستعمال: `Grep "اسم_الرمز" docs/code-index.md` ثم Read بنطاق أسطر من الملف الناتج.

<!-- repomap:auto:start (tools/repomap.py — لا تعدّل يدوياً) -->
## Code index (auto)
> 163 ملفاً · 20168 سطراً. للتفاصيل: Grep باسم الرمز ثم Read بنطاق أسطر، لا تقرأ الملفات الكبيرة كاملة.
> الأكبر: 8.json 683 · ShareTest.kt 572 · 7.json 549 · package-lock.json 544 · 6.json 542 · Sites.kt 448 · recipes.json 440 · Articles.kt 418

### ./
- CLAUDE.md (44)
- README.md (57)
- build.gradle.kts (9)
- settings.gradle.kts (10)
- version.json (5)
### .github/workflows/
- apply-to-all-repos.yml (106)
- build.yml (104)
- new-project.yml (95)
- repomap.yml (41)
- unpack-zip.yml (79)
### app/
- build.gradle.kts (91)
### app/schemas/com.sajed.articlestudio.data.AppDb/
- 1.json (139)
- 2.json (181)
- 3.json (202)
- 4.json (209)
- 5.json (322)
- 6.json (542)
- 7.json (549)
- 8.json (683)
### app/src/main/
- AndroidManifest.xml (50)
### app/src/main/assets/
- studio-data.json (1)
### app/src/main/assets/social/
- automation.js (154)
- recipes.json (440)
### app/src/main/kotlin/com/sajed/articlestudio/
- App.kt (32): App
- BrandConfig.kt (40): BrandConfig
- MainActivity.kt (55): MainActivity, DeepLink
### app/src/main/kotlin/com/sajed/articlestudio/data/
- Db.kt (206): ArticleRow, DateGap, ArticleDao, ReviewDao, JobDao, Migrations, AppDb
- Entities.kt (66): ArticleEntity, JobEntity, ReviewEntity
- KeyBackup.kt (154): BackupEntry, BackupGit, Backup, ImportReport, KeyBackup
- Providers.kt (64): ProviderSpec, ProviderCatalog, ProviderStore
- SecretStore.kt (66): SecretException, SecretStore
- SocialEntities.kt (225): SocialAccountEntity, ShareJobEntity, MetricEntity, SocialDao, JobMark, ShareCandidate, PlatformStat +2
- Stores.kt (81): GenSettings, Health, HealthStore, History, HistoryStore, GitHubSettings
### app/src/main/kotlin/com/sajed/articlestudio/di/
- Modules.kt (31): DataModule
### app/src/main/kotlin/com/sajed/articlestudio/engine/
- AutoPipeline.kt (54): interface, AutoPipeline, PipelineModule
- AutoRun.kt (95): AutoPlan, AutoRunner, AutoScheduler, AutoEntry, AutoWorker
- Backup.kt (104): BackupFile, AccountBackup, ReviewBackup, BackupManager
- BlogIndex.kt (81): BlogPost, BlogIndex
- Diag.kt (128): CrashInfo, DiagRules, DiagReporter
- ExportManager.kt (232): ExportSummary, ExportFile, ExportUi, ExportManager
- ExportNaming.kt (28): ExportNaming
- GenerationService.kt (103): GenerationService
- Generator.kt (251): PlanMode, OffTopicException, Generator
- GitHubClient.kt (156): GitHubException, ImageFile, GitHubClient
- GoogleAuth.kt (53): GoogleAuth
- Guards.kt (82): NicheGuard, FactGuard, toneGuide
- ImageEngine.kt (206): ImgReq, ImgHit, ImgStat, ImageEngine
- ImageRenderer.kt (344): RenderedImages, ImageRenderer
- JobRunner.kt (230): JobUi, SiteSlot, Gate, JobRunner
- Models.kt (37): Ref, Topic, Fact, Section, Faq, Article
- NewsSources.kt (105): Feed, feedsFor, NewsSources
- Performance.kt (84): LabelScore, PlanHints, PerformanceRules, Performance
- PhotoService.kt (90): PhotoPrompt, PhotoService
- ProviderEngine.kt (295): ApiException, ChatMessage, ChatOpts, ChatResult, ProviderStat, ValidationFail, friendlyApi +2
- PublishManager.kt (102): PublishReport, PublishEntry, PublishManager
- Publisher.kt (156): PubState, PublishItem, Remote, bloggerTime, PublishException, BlogPublisher, withRetry +1
- Review.kt (135): ReviewTags, ReviewAnalyzer, Group, Insights, ReviewStore
- RunBus.kt (46): LogLine, PassEvent, RunBus
- SigningInfo.kt (21): SigningInfo
- Site.kt (183): FeedDef, Niche, Niches, SiteConfig, SiteRules, SiteStore
- SiteIndex.kt (36): IndexItem, SiteIndexDoc, SiteIndex
- SiteProfiler.kt (130): BlogSnapshot, SiteProfile, SiteProfiler, ProfileLogic
- Stats.kt (36): ProvRate, SiteWeek, Stats
- StudioData.kt (19): StudioData
- SvgDraw.kt (131): hsl, SvgDraw
- Text.kt (89): esc, toHtml, Tag, parseTags, one, List, wc +9
- Updater.kt (140): UpdateInfo, UpdatePhase, UpdateUi, Updater
- XmlBuilder.kt (110): XmlBuilder
- XmlImport.kt (42): XmlImport
### app/src/main/kotlin/com/sajed/articlestudio/schema/
- Engine.kt (113): SchemaForm, KpiRow, SchemaRow
- Schema.kt (117): FieldType, Field, Kpi, ModuleSchema, SchemaRules, Schemas
### app/src/main/kotlin/com/sajed/articlestudio/social/
- Metrics.kt (39): Metrics
- PlatformText.kt (110): TextSource, PlatformText, PlatformWriter
- Platforms.kt (23): PlatformSpec, Platforms
- Publishers.kt (179): ShareException, ShareResult, Post, SocialPublisher, extraOf, JsonObject.s, TelegramPublisher +1
- Recipes.kt (72): RecipeRules, RecipeStore
- Scheduler.kt (54): Scheduler
- SessionWatch.kt (75): SessionWatch, WatchEntry, WatchScheduler, WatchWorker
- ShareMedia.kt (88): MediaSource, ImageSpecs, MediaRules, ShareMedia
- ShareRunner.kt (243): HookSource, ShareWriter, ShareNotifier, ShareRunner, WebSessionPublisher, ShareActionReceiver
- ShareStore.kt (224): ShareStore
- ShareText.kt (104): ShareText, ShareRules
- ShareWorker.kt (74): ShareScheduler, ShareEntry, ShareWorker
- SocialModule.kt (22): SocialModule
- WebAutomator.kt (183): AutoOutcome, WebAutomator
### app/src/main/kotlin/com/sajed/articlestudio/ui/
- Components.kt (118): Modifier.focusRing, IconBtn, PrimaryButton, AppChip, Panel, LiveBar
- Motion.kt (55): Modifier.stagger, AmbientBackground
- Prefs.kt (33): UiPrefs, LiveStatus
- UpdateCard.kt (93): UpdateCard
### app/src/main/kotlin/com/sajed/articlestudio/ui/home/
- HomeViewModel.kt (168): NodeState, NodeUi, BallPass, RowUi, SiteCardUi, HomeUiState, HomeViewModel
### app/src/main/kotlin/com/sajed/articlestudio/ui/icons/
- Icons.kt (78): Icons
### app/src/main/kotlin/com/sajed/articlestudio/ui/nav/
- AppNav.kt (179): AppNav
### app/src/main/kotlin/com/sajed/articlestudio/ui/pipe/
- Articles.kt (418): ArticleRow.matches, ArticleHubViewModel, ArticlesHub, QualityTag, ArticleLine
- Home.kt (358): hm, PipeHome, StageSep, Stage, PlatformCard, RunScreen, NeedsScreen
- Kit.kt (371): platformIcon, Tone, PCard, PTop, PIcon, PRing, PSpark +24
- More.kt (78): MoreScreen
- Perf.kt (82): PerfViewModel, PerformancePanel
- PipeViewModel.kt (114): PlatformSum, NeedItem, Overview, PipeViewModel, Background
- Platforms.kt (312): PlatformsHub, PlatformPage, PlatformSettings
### app/src/main/kotlin/com/sajed/articlestudio/ui/screens/
- Articles.kt (75): ArticleItem, ArticlesViewModel
- Export.kt (335): ExportViewModel, ExportScreen, pubModeLabel
- Insights.kt (265): InsightsUi, InsightsViewModel, InsightsScreen
- Providers.kt (281): ProviderUi, ProvidersViewModel, ProvidersScreen
- Publish.kt (237): GuideStep, PublishGuide, TestUi, PublishViewModel, PublishSheet
- Sites.kt (448): SiteStats, SiteForms, SitesViewModel, SitesScreen
- Social.kt (204): SocialViewModel, shareIntent, extraVal, SocialLoginScreen
- SocialSheets.kt (139): CredsSheet, SocialInput, AddAccountSheet, EditAccountSheet
### app/src/main/kotlin/com/sajed/articlestudio/ui/test/
- SelfTestScreen.kt (116): SelfTestScreen
### app/src/main/kotlin/com/sajed/articlestudio/ui/theme/
- Oklch.kt (27): Oklch
- Theme.kt (73): ThemeMode, AppColors, AppTheme, rememberReduceMotion, ArticleStudioTheme
- Type.kt (40): String.ltr
### app/src/main/res/drawable/
- ic_launcher_bg.xml (6)
- ic_launcher_fg.xml (11)
- ic_launcher_mono.xml (11)
- ic_stat.xml (8)
### app/src/main/res/mipmap-anydpi-v26/
- ic_launcher.xml (7)
### app/src/main/res/values/
- strings.xml (4)
- themes.xml (9)
### app/src/main/res/xml/
- file_paths.xml (6)
### app/src/test/kotlin/com/sajed/articlestudio/
- CoreTest.kt (39): CoreTest
- MigrationTest.kt (90): MigrationTest
### app/src/test/kotlin/com/sajed/articlestudio/engine/
- AutoRunTest.kt (40): AutoRunTest
- BackupCodecTest.kt (23): BackupCodecTest
- BloggerDatesTest.kt (31): BloggerDatesTest
- DiagTest.kt (63): DiagTest
- EngineTest.kt (83): EngineTest
- Fixtures.kt (14): sampleArticle
- GateTest.kt (33): GateTest
- GeneratorTest.kt (106): GeneratorTest
- GuardsTest.kt (52): GuardsTest
- ImageEngineTest.kt (138): ImageEngineTest
- JobRunnerTest.kt (165): JobRunnerTest
- MotifTest.kt (22): MotifTest
- PerformanceTest.kt (34): PerformanceTest
- PhotoServiceTest.kt (99): PhotoServiceTest
- ProviderHttpTest.kt (100): ProviderHttpTest
- PublishTest.kt (147): PublishTest
- RenderTest.kt (73): RenderTest
- ReviewTest.kt (135): ReviewTest
- SiteProfilerTest.kt (51): SiteProfilerTest
- SiteTest.kt (94): SiteTest
- V3Test.kt (114): V3Test
### app/src/test/kotlin/com/sajed/articlestudio/social/
- ShareTest.kt (572): ShareTest
### app/src/test/kotlin/com/sajed/articlestudio/ui/
- PipeLookTest.kt (111): PipeLookTest
- ScreensRunTest.kt (112): ScreensRunTest
### docs/
- publishing.md (20)
- repo-map.md (72)
### docs/design/ui-c/
- b1.html (79)
- b2.html (91)
- b3.html (96)
- b4.html (84)
- style.css (69)
### docs/design/ui-v2/
- a.html (55)
- b.html (58)
- c.html (48)
### tools/
- repomap.py (146): files, symbols, build, main
- ui_audit.py (107): kt_files, audit, top, render, main
### tools/media/
- build_svgs.py (135): hero, control_room, architecture, providers, features, social
- common.py (104): font_css, svg, t, rect, backdrop, mark, pill +2
### tools/promo/
- README.md (2)
### tools/social-test/
- package-lock.json (544)
- package.json (2)
- recipes.test.js (169): page, sub, run, runAndWait, fast
<!-- repomap:auto:end -->
