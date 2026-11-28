# repo-map — ArticleStudio

> أول ما تفتح: هذا الملف ثم `.claude/session-handoff.md`. ابحث عن الرموز بـ `Grep` في `docs/code-index.md` (يُولَّد تلقائياً) ولا تقرأ ملفاً فوق 300 سطر كاملاً.

## Quick index (ميزة → ملف → ابحث بـ)
- الهوية والألوان → `BrandConfig.kt` → `BrandConfig`
- الثيم، المكونات، الحركة، الأيقونات → `ui/theme/*`، `ui/Components.kt`، `ui/Motion.kt`، `ui/icons/Icons.kt`
- الحرّاس → `engine/Guards.kt` (`NicheGuard` مجال، `FactGuard` أرقام/اقتباسات، `toneGuide`)؛ الصور الواقعية → `engine/PhotoService.kt` فوق `engine/ImageEngine.kt` (سلسلة: Gemini، Together، Cloudflare، Pollinations، Pexels، Pixabay؛ تجميد وإحصاءات؛ احتياط SVG)؛ فهرس الموقع → `engine/SiteIndex.kt`
- المخططات → `schema/*`؛ الرسم → `engine/ImageRenderer.kt`؛ التحديث → `engine/Updater.kt`؛ الشاشات → `ui/screens/*`
- الرئيسية = غرفة التحكم: بطاقات المواقع (`SiteCard`) ثم غرفة الموقع → `ui/home/*` → `HomeViewModel` (`openRoom`، `quick`)، `PitchBoard` ثابتة لكل المواقع
- المواقع المتعددة: النماذج الجاهزة، المخزن، القواعد → `engine/Site.kt` → `SiteConfig`، `Niches`، `SiteStore`، `SiteRules`
- النشر المباشر: ناشر واحد (Blogger API بتفويض جوجل) → `engine/Publisher.kt`، `engine/PublishManager.kt`، `engine/GoogleAuth.kt`، `engine/XmlImport.kt`؛ الدليل والإعداد → `ui/screens/Publish.kt` → `PublishGuide`
- المسار التلقائي بعد التوليد → `engine/AutoPipeline.kt` (`PostRun`، يستدعيه `JobRunner.execute`)؛ المؤقت الدوري → `engine/AutoRun.kt` (`AutoPlan`، `AutoRunner.tick`، `AutoWorker`)؛ حقول `auto*` في `SiteConfig`
- محرر الموقع (ورقة واحدة + زر «تعبئة تلقائية») → `ui/screens/Sites.kt` → `SiteEditor`؛ التحليل → `engine/SiteProfiler.kt` (`ProfileLogic` نقية)
- Room v5 + ترحيلات (…، reviews) → `data/{Db,Entities}.kt`؛ المراجعة/الإحصاء/النسخة → `engine/{Review,Stats,Backup}.kt`، الواجهة `ui/screens/Insights.kt` (مسار `insights`)
- المفاتيح/المزودون → `data/{KeyBackup,Providers,SecretStore,Stores}.kt`؛ التوليد → `engine/{Generator,JobRunner}.kt`؛ GitHub → `engine/GitHubClient.kt`
- فهرس المدونة → `engine/BlogIndex.kt`؛ الأخبار → `engine/NewsSources.kt`؛ المكرر: حالة `duplicate` (مستثناة لا فاشلة) في `JobRunner`
- XML بلوجر، التصدير، التسمية، الخدمة الأمامية → `engine/{XmlBuilder,ExportManager,ExportNaming,GenerationService}.kt`

## Decisions
- كل موقع مستقل بمفتاح `siteId`؛ `default` = سبورت لايف 24 ويحتفظ بقائمة `seed`.
- كل مقال يُحفظ في Room فور اكتماله؛ المهمة تستأنف من `jobs.next` بعد أي توقف.

## Solved bugs (never reintroduce)
- `SchemaRules.sanitize` كان يقص المسافات أثناء الكتابة؛ في الحقول استعمل `trim = false`.
- تداخل الواجهة مع الأشرطة: استعمل `EdgeBar` (`ui/nav/AppNav.kt`).
- الأرقام معكوسة في الصور: استعمل `drawText` مع RLM (`ImageRenderer.textR`).
- مقالات فاشلة كانت بلا `siteId` فتظهر في سبورت لايف؛ كل `ArticleEntity(` يجب أن يحمل `siteId`، و`start` بلا افتراضي.
- أحمر المزودين: `ValidationFail` لا يمس `stat`؛ `ProviderStat.hard` (401/403 فقط)؛ LLM7 يحتاج `Bearer unused`.
- توقيع الإصدار: `keystorePath` من البيئة لا `storeFile` داخل `create("release")`.

- صور: `ProviderCatalog` بـ`kind="image"` ومفاتيحها `key.<id>`؛ Cloudflare: `ACCOUNT_ID:TOKEN`.
- مهلات الشبكة: `DataModule.http` قراءة 60ث/كتابة 90ث؛ `GitHubClient.gh` يعيد 3 مرات للشبكة/5xx/429. سبب «timeout» القديم: مهلة 10ث الافتراضية.
- المتوقف عن النشر: `ExportManager.publishPending` (recheck)، زر «انشر المتوقف».
- `JobRunner`: مهمة مستقلة لكل موقع (`runs[siteId]`)؛ `states`/`stateOf(id)`، `state` مجمّع؛ `Gate` (حد `GenSettings.parallel` 1..4)؛ `findByTitle` يمنع تكرار النشر عند إعادة المحاولة؛ `perSlot` للجدولة؛ `resume(siteId)`، `stop(siteId?)`.

- مشاركة اجتماعية: `social/` (`ShareStore.enqueue` بعد `setRemote`، `ShareRunner.tick`، `ShareWorker`)؛ حسابات api (تيليغرام/بلوسكي بـ`SecretStore soc.<id>`) أو ويب (جلسة WebView لكل حساب، `WebAutomator` + `assets/social/recipes.json` تُحدَّث من GitHub). Room v6: `social_accounts`,`share_jobs`. شاشة `Social.kt`.
- مشاركة: المهمة `running` المقطوعة تُركن `needs_you` ولا تُعاد (منعاً لنشر مكرر)؛ `login_required` يوقف الحساب؛ `ShareEntry` بأسماء `share*` لتفادي تعارض Hilt مع `AutoEntry.runner`.

- مشاركة v0.14.1: تحقق جلسة الويب بالكوكيز (`WebAutomator.hasSession` + `PlatformSpec.cookies`: x auth_token، facebook c_user+xs، threads sessionid، linkedin li_at) لا بفتح صفحة الدخول (كان regex الدخول يطابق رابط الفحص نفسه فتظهر «الجلسة منتهية» دائماً).
- مشاركة: تيليغرام `tgFail` (401 توكن، 403/400 `rejected` لا `login_required`)، `check` يتحقق من getChat وصلاحية المشرف؛ `ShareStore.catchUp` (قديم غير مسجَّل، الأقدم أولاً ضمن السقف اليومي، مفتاح `prefs social/backfill`)، `shareNow`، `setCredentials`؛ حالة حساب `attention`؛ `SiteConfig.share` افتراضي true.

- مشاركة v0.15.0: خزنة كوكيز مشفرة لكل حساب ويب (`WebAutomator.saveSession/restoreSession`، مفتاح `soc.cookies.<id>`): تُحدَّث عند النجاح وتُستعاد قبل كل فحص/نشر (كوكيز الجلسة غير الدائمة كانت تضيع)؛ `getOrCreateProfile` بدل `getProfile`؛ `resumeTimers` للـWebView المنفصل؛ ظهور صفحة دخول مع وجود الكوكيز يُعاد مرة ثم `ui_changed` (لا يوقف الحساب).
- إنستغرام: منصة ويب `needsImage` (وصفة `instagram` في recipes.json، عملية `attach` في automation.js ترفع الصورة base64 عبر DataTransfer). `ShareMedia` (غلاف المقال من `…-cover.jpg` في `ArticleEntity.html` ثم og:image) يُنزَّل ويُصغَّر 1080px في `filesDir/share-media/<id>.jpg` ويُحذف بعد 3 أيام (`MediaRules.KEEP_MS`، يُستدعى من `ShareRunner.tick`).

- طابور المشاركة v0.16.0: أقسام لكل منصة (`SocialQueue.kt`: instagram، x، linkedin، facebook، threads، telegram، bluesky) بفاصل محفوظ لكل منصة (`ShareStore.gaps`، prefs `gap.<platform>`، 1/2/5/10/30 د). `publishNow(jobId)` و`publishAll(platform, gapMin)` يضعان `forced=1` (Room v7) فيتجاوز المشغّل السقف والفاصل والنافذة، وتُوزَّع `runAt` بالفاصل؛ `stopForced` يعيدها للقواعد. `ShareWorker` ينتظر المهمة التالية داخل نافذة 8 دقائق. تقسيم الواجهة: `Social.kt` (VM والشاشة)، `SocialQueue.kt`، `SocialSheets.kt`؛ أسماء `SocialInput`/`jobStatusLabel` لتفادي تعارض `Articles.kt`.

- واجهة v0.17.0 «خط الإنتاج» (`ui/pipe/`): `Kit.kt` (كل المكونات P*: PCard، PTop، PIcon، PRing، PSpark، PCta، PTabs، PChip، PSheet، PPager…)، `Home.kt` (PipeHome: مراحل المقال، توليد بنافذة، التشغيل الحي `RunScreen`، `NeedsScreen` للجرس)، `Articles.kt` (ArticlesHub: قائمة بفلاتر وصفحات 20 + لوحة أعمدة + `ArticleDetail` + `PublishProgress`)، `Platforms.kt` (PlatformsHub، PlatformPage بتبويبات وصفحات من `ShareStore.page`، PlatformSettings)، `More.kt`، `PipeViewModel` (Overview: عدادات، `PlatformSum` بمنحنى أسبوعي، `NeedItem`). التنقل `nav/AppNav.kt`: 4 تبويبات (line، articles?f=، platforms?add=، more) + run، needs، plat/{id}?tab=، plat/{id}/settings، login/{id}، sites، providers، publish، insights، test؛ شريط سفلي عائم `PillNav`.
- أُزيلت الواجهة القديمة: `HomeScreen.kt`، `PitchBoard.kt`، `SocialQueue.kt`، `SocialScreen`، `ArticlesScreen` (بقيت ViewModels). أيقونة Play لا تنعكس في RTL. نص مختلط: اعزل الأرقام فقط (`${n.toString().ltr()}`) لا الجملة كلها.
- تحقق بصري: `PipeLookTest` (Roborazzi + Robolectric NATIVE) يرسم صوراً في `app/build/outputs/roborazzi/`.
- النشر: `ua: desktop` في الوصفة يشغّل WebView بمتصفح سطح المكتب 1280×900 (لينكدإن وإنستغرام؛ `PlatformSpec.desktop` لصفحة الدخول أيضاً)؛ لينكدإن 3 نسخ (feed، share-offsite، post/new)؛ `automation.js`: beforeinput ثم insertText ثم لصق ClipboardEvent ثم textContent، وscrollIntoView قبل النقر، و`waitGone` اختياري.

- استقرار v0.18.0: `engine/Diag.kt` (`DiagReporter`: ملتقط انهيار `install()` في `App.onCreate`، `recordShare` من خطاف `ShareRunner.onFailure` لأخطاء ui_changed/login/غير القابلة للإعادة، `flush()` يرفع إلى `app-backup/diag/<يوم>/` بعد كل دورة مشاركة ويومياً وعند الفتح؛ `DiagRules.scrub` يمحو المفاتيح والرموز وكلمات المرور). `social/SessionWatch.kt` (فحص يومي `WatchWorker` 24س يضع needs_login وينبّه؛ أخطاء الشبكة لا تغيّر الحالة). `Background` في PipeViewModel (استثناء البطارية، إذن REQUEST_IGNORE_BATTERY_OPTIMIZATIONS). النسخة الاحتياطية تضم `accounts` (بلا أسرار ولا كوكيز) و`shareGaps` و`backfill`؛ الاستعادة تعيد الحسابات بحالة needs_login.
- «يحتاجك» يعرض الانهيارات (نافذة نص + نسخ + إخفاء) والعمل في الخلفية؛ «المزيد» فيه تقارير الأعطال (رفع يدوي) وحالة الخلفية.
- اختبار التشغيل `ScreensRunTest` (Hilt + Robolectric + Roborazzi): يفتح التطبيق الحقيقي ويتنقل بين 16 شاشة بالنقر وينتج صورها في `app/build/outputs/roborazzi/screen_*.png`. `@BindValue SecretStore` بالذاكرة (Keystore غير متاح). Room يسلّم من خيط حقيقي: `settle()` يمزج `Thread.sleep` مع `mainClock`. الرجوع بـ`Espresso.pressBackUnconditionally` (يصل للنوافذ السفلية). لا `performScrollToNode` مع `autoAdvance=false` (يتجمد).

- الخط المتكامل v0.19.0 (Room v8، `M7_8`): `articles.published_at` (0 مجهول، −1 غير قابل للمعرفة) يُكتب في `PublishManager` بعد النشر (Remote.published أو موعد الجدولة)، والقديم يُملأ بـ`fillDates` عبر `GooglePublisher.publishedOf` (posts/bypath؛ 404→−1؛ مؤقت→توقف) من `WatchWorker`. المشاركة المجدولة تبدأ من `published_at` الحقيقي.
- `share_jobs`: `kind` new|reshare + `round` (فهرس فريد article,account,round)، `approval` auto|pending|notified|approved، `post_ref` (at-uri بلوسكي). `share_metrics` (job_id فريد). الحساب: `mode` auto|approve، `approve_min` (0=لا نشر دون موافقة)، `reshare_per_day`. `doneSince` يعد الجديد فقط.
- نص المنصات: `social/PlatformText.kt` (`PlatformText.finalFor/accept/template/parse/similarity`، `PlatformWriter` استدعاء واحد JSON لكل المنصات). حارس القبول: تداخل مع العنوان ≥0.15 أو ≥50% من كلمات النص من المقال، بلا أرقام مخترعة، تشابه <0.5 مع `avoid` (الإعادات). `ShareRunner.prepareArticle` يملأ كل مهام المقال المفتوحة دفعة واحدة.
- الصور: `ImageRenderer.portraitBitmap` (1080×1350: الغلاف والبطاقة مقصوصان فوق شريط القناة عند y=528، ثم «الرابط في البايو» وشريط قناة واحد)، `ShareMedia.platformImage` مخزنة `share-media/<id>-<platform>.jpg`. تيليغرام sendPhoto (≤1024 حرفاً) ثم sendMessage؛ بلوسكي uploadBlob + embed.external.
- الاعتماد: pending → `notified` بـ`runAt = now + approveMin` (أو 30 يوماً عند 0) + `ShareNotifier.approval` بزر `ShareActionReceiver` (APPROVE) ورابط عميق `MainActivity.EXTRA_ARTICLE` → `DeepLink.article` → `articles?open=`. `ShareStore.approveArticle`.
- إعادة النشر: `ShareStore.reshareTick` من `ShareWorker` (≥45 يوماً من آخر نشر، حتى 3، حصة `resharePerDay`، المقالات من مهام Evergreen/Mine أو وسم شروحات عبر `SocialDao.evergreen`). الجدولة الموزونة `social/Scheduler.kt` (`slot`، `hours` تتعلم بعد 8 قياسات بلوسكي، `explain`) مفتاح `smart.<p>`. القياس `social/Metrics.kt` (بلوسكي getPosts، آخر 14 يوماً).
- الأداء: `engine/Performance.kt` (`PerformanceRules.articleScore` متوسط المتاح، `rank` قسم بمقالين على الأقل، `PlanHints.prompt` يُلحق بخطة `Generator`)، واجهة `ui/pipe/Perf.kt` في تبويب «الأداء» (`Insights.kt` tab 3).
- الواجهة: `Home.kt` `Readiness` (5 خطوات)، المراحل (قيد التوليد/جاهزة/مجدولة/منشورة/للمشاركة)؛ `Articles.kt` تبويب تقويم `CalendarView` و`SharePreview`؛ الشاشات القديمة بـ`PTop` و`onBack` (أُزيل `BackStrip`).
- اختبارات: `MigrationTest` 7→8، `ShareTest` (نصوص، اعتماد، إعادة، جدولة، تيليغرام صورة، بلوسكي embed/metrics)، `PerformanceTest`، `BloggerDatesTest`، `RenderTest.portrait…`، `ScreensRunTest` 19 لقطة؛ jsdom 17. في الاختبارات: نقر شريحة خارج الشاشة بـ`performSemanticsAction(OnClick)` على الشجرة المدمجة (لا `performScrollTo` مع autoAdvance=false)، و`onAllNodesWithText` مع substring قد يطابق عنواناً فرعياً.

## Open issues
- لم يُجرَّب حياً (v0.19): الإرفاق على X/لينكدإن، ملء التواريخ من مدونات حقيقية، إشعار الاعتماد على الهاتف، قياسات بلوسكي من الـAPI الحقيقي، شكل الشاشات المعاد تصميمها على الجهاز. مشاهدات بلوجر لكل مقال غير متاحة في API v3 فلا تدخل في الأداء.
- لم تُجرَّب حياً وصفات فيسبوك/X/ثريدز/لينكدإن (محددات تخمينية + `recipe doctor` يسجل أزرار الصفحة عند الفشل).
- لم يُجرَّب حياً: مصادر الصور المفتاحية وGitHub Models (MockWebServer فقط).
- Media: `tools/media` (SVG) ؛ الفيديو من sajed-brain/video-identity/film.
