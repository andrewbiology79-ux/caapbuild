## v0.2.238 (versionCode 243) — Filter bottom tab

- Filter আবার Bottom Navigation-এ: Create, MCQ, Type CQ, Chapter CQ, Filter, Profile, Saved।
- Profile-এর "প্রশ্ন ফিল্টার" সারি রাখা হয়েছে; এটি এখন Filter tab-এ নিয়ে যায়।
- Room schema v8 অপরিবর্তিত। CI-তে এখনো চালানো হয়নি।

## v0.2.237 (versionCode 242) — instrumented test fix

- `BackupLegacyMigrationTest` এবং `BackupLegacyMigrationChapterDataTest` এখনো Room version 6 আশা করছিল; 8 করা হয়েছে।
- অ্যাপের আচরণ বদলায়নি। Room schema v8 অপরিবর্তিত।
- v0.2.236 CI: JVM 1033/1033 পাস; instrumented 540/542 পাস (উপরের দুটি ব্যর্থ)। এই সংস্করণ CI-তে এখনো চালানো হয়নি।

## v0.2.236 (versionCode 241) — compile fix

- `QuestionListScreen.kt`: Saved ক/খ state was used inside `CqCardList` without being passed to it, so Kotlin compilation failed (present since the Saved feature was added). The values are now passed through `ListBody` / `SearchBody` / `CqCardList`.
- Room schema v8 unchanged. Build and tests still to be confirmed by GitHub Actions.

## v0.2.235 (versionCode 240) — Saved bookmark fix

- কার্ড Cut করে অন্য টপিক/অধ্যায়ে Paste করলে Saved ক/খ এখন নতুন কপির সঙ্গে যায়।
- Saved MCQ একটি করে সরাতে ব্যর্থ হলে ক্র্যাশের বদলে Toast দেখায়।
- বিষয়/অধ্যায় মুছলে Saved CQ সঙ্গে সঙ্গে prune হয়।
- Room schema v8 অপরিবর্তিত। একটি relocation unit test যোগ। Android build/JUnit/device test চালানো হয়নি।

## v0.2.234 (versionCode 239) — Saved concurrency and navigation hardening

- Saved MCQ repository-তে Mutex যোগ: save/remove/toggle/clear-all এখন serialized; rapid concurrent Bookmark tap-এ exists→insert/delete race রোধ। `SavedQuestionDao.deleteAll()` দিয়ে একটি SQL statement-এ MCQ Saved clear হয়।
- CQ Saved prune race ঠিক: DAO existence lookup চলাকালে নতুন Saved item যোগ হলে পুরোনো snapshot-এর ফল দিয়ে সেটি আর মুছে যাবে না। নতুন regression unit test যোগ।
- Saved Library-র `সব সরান` এখন confirmation dialog দেখায়; নিশ্চিত না করলে CQ ক/খ বা MCQ bookmark মুছবে না।
- MCQ Saved write failure আর নীরবে বাদ যায় না; cancellation rethrow হয় এবং সাধারণ database error MCQ screen-এ দেখানো হয়।
- Bottom Navigation-এ programmatic navigation-এর পর selected tab viewport-এর বাইরে থাকলে horizontal bar সেটিকে স্বয়ংক্রিয়ভাবে দৃশ্যমান করে।
- Gate-এ concurrency, clear-all, confirmation, CQ prune race, error feedback ও selected-tab auto-scroll assertions যোগ; concurrent toggle ও prune-policy unit test যোগ।
- Residual limitation: CQ metadata ও MCQ Saved table আলাদা persistence path-এ clear হয়; confirmation আছে, কিন্তু একক cross-store transaction নয়—একটি write ব্যর্থ হলে আংশিক clear হতে পারে. MCQ clear failure Toast দেখায়.
- Version `0.2.234-browse-saved-hardening` / versionCode 239; `AppSourceInfo`, README, Plan v2 এবং detailed report sync করা হয়েছে। Room schema v8 অপরিবর্তিত। Final gate output: `Question_Browse_Saved_Gate_Results_v3.txt`.
- এই পরিবেশে Android Gradle/Compose/KSP/JUnit/androidTest/device run হয়নি। Final gate result ও audit report ZIP-এ আছে; GitHub CI verification আবশ্যক।

পরিকল্পনা: `Question_Browse_Saved_Plan_v2.md`। বিস্তারিত: `Question_Browse_Saved_Changes_v2.md`। Audit: `Question_Browse_Saved_Audit_v2.md`।

## v0.2.233 (versionCode 238) — Question Browse + Saved Library (rechecked)

- Bottom Navigation-এর supplied v0.2.232-এর পাঁচটি tab (Create, MCQ, Type CQ, Chapter CQ, Profile) একই নাম ও ক্রমে রাখা হয়েছে। এই release-এ `Saved` নতুন ষষ্ঠ tab হিসেবে ডানদিকে যোগ হয়েছে; fixed-width item-সহ Bottom Bar horizontal-scroll করে এবং tab state/back stack সংরক্ষণ করে।
- MCQ-তে `টাইপ অনুযায়ী` ও `অধ্যায় অনুযায়ী` দুই browse mode যোগ হয়েছে। MCQ editor-এ optional Type/Topic field আছে; Type-wise group `question_type` দিয়ে এবং Chapter-wise group Subject + Chapter দিয়ে তৈরি হয়। supplied baseline Room v6-এ Type column ছিল না; নতুন `MIGRATION_6_7` এটি empty default ও index-সহ যোগ করে। পুরোনো MCQ auto-classify হয় না।
- এই release-এ CQ ক/খ sub-question-এর পৃথক Save/Unsave ও `saved_cq_parts:v1` app-metadata persistence নতুনভাবে যোগ হয়েছে। সম্পূর্ণ MCQ snapshot আলাদা Room `saved_questions` table-এ থাকে। Create/Paper-এর `SelectedQuestionStore` আলাদা রাখা হয়েছে।
- Saved library-তে Type-wise / Chapter-wise grouping, ক / খ / MCQ filter, search, item remove/clear, MCQ options/answer/explanation snapshot এবং CQ item থেকে মূল প্রশ্নে যাওয়ার action আছে। Decoder ১২-field legacy payload-ও গ্রহণ করে; supplied baseline-এ আগে CQ Saved store ছিল এমন দাবি করা হচ্ছে না। CQ Saved item source sub-question মুছে গেলে বর্তমানে prune হয়; MCQ snapshot-এর source foreign key নেই।
- Room schema v8: নতুন `MIGRATION_6_7` MCQ `question_type` যোগ করে; additive `MIGRATION_7_8` `saved_questions` table ও index যোগ করে। Backup/restore v8 current ধরে এবং supported v1–v7 backup upgrade করে।
- Gate script Room v5→v8 SQLite migration, Kotlin/SQL statement parity, Type persistence, Saved MCQ snapshot, unrelated app-metadata sentinel ও CQ data preservation, SQLite integrity/foreign-key check, Saved/navigation wiring এবং source import references যাচাই করে। Migration instrumentation test-এর নাম `McqMigration5To8Test` করা হয়েছে যাতে প্রকৃত chain প্রতিফলিত হয়।
- Supplied reference screenshots থেকে subject/chapter card hierarchy ও segmented selector-এর visual direction নেওয়া হয়েছে; brand artwork কপি করা হয়নি। বর্তমানে MCQ Practice setup-এ question-count selection আছে; screenshot-এ দেখানো subject/time/difficulty-সহ পূর্ণ custom-test builder এই release-এর অংশ নয়।
- **Recheck:** সব ৯টি project static gate ও Python syntax check পুনরায় চালানো হয়েছে। Pure Kotlin domain files targeted `kotlinc` check-এ পাস করেছে। Room schema `8.json` এখানে তৈরি হয়নি, কারণ KSP/Gradle চালানো হয়নি; `7.json` supplied v6 baseline থেকে আলাদা historic schema হিসেবে বাধ্যতামূলক নয়। Full Android Gradle build, KSP, JVM suite, Android instrumentation, emulator/device UI testing এখানে চালানো হয়নি। GitHub CI/device verification এখনও প্রয়োজন।

পরিকল্পনা: `Question_Browse_Saved_Plan_v1.md`। বিস্তারিত: `Question_Browse_Saved_Changes_v1.md`। Recheck: `Question_Browse_Saved_Audit_v1.md`।

## v0.2.232 (versionCode 237) — instrumented test সংশোধন

- `McqMigration5To6Test`-এর test method `Unit` ফেরত দিত না, তাই JUnit class চালু করতে পারেনি (৫৪২টির মধ্যে ১টি ব্যর্থ)। `runBlocking<Unit>` করা হয়েছে; gate-এ যাচাই যোগ।
- CI-তে KSP-এর তৈরি Room schema `6.json` যোগ।
- অ্যাপের কোড বদলায়নি। Plan: `MCQ_Module_Plan_v4.txt`। সংশোধিত test এখনো emulator-এ চালানো হয়নি।

## v0.2.231 (versionCode 236) — অ্যাপের নাম "Mcq & Qb", নতুন প্যাকেজ ও MCQ UI সংশোধন

- অ্যাপের নাম `Mcq & Qb`, `applicationId = com.mcqqb.app`। এটি আলাদা অ্যাপ হিসেবে install হয়; পুরোনো অ্যাপের ডেটা backup → restore করে আনতে হবে।
- MCQ: navigation bar ও কিবোর্ডের জায়গা, প্রস্তুতি screen scroll, lazy প্রশ্নতালিকা, সবুজ/লাল উত্তর, স্পষ্ট অপশন অক্ষর, না-সংরক্ষণে সতর্কতা, `$...$` সূত্র, delete বাক্য সংশোধন।
- instrumented workflow-তে card menu ও MCQ gate যোগ।
- Plan: `MCQ_Module_Plan_v4.txt`। ডাটাবেস স্কিমা বদলায়নি। Android build, JUnit, emulator ও ফোনে পরীক্ষা চালানো হয়নি।

## v0.2.230 (versionCode 235) — MCQ final audit, database tests and gate hardening

- “সব প্রশ্ন” অনুশীলনের জন্য `McqDao.allRandomQuestions()` আলাদা unbounded random query যোগ; `-1` sentinel ViewModel ও repository-তে অপরিবর্তিত থাকে, আর সীমিত ৫/১০/২০ প্রশ্নের query আলাদা থাকে।
- নতুন MCQ-তে কোনো সঠিক অপশন আগে থেকে নির্বাচিত থাকে না (`correctOption = -1`); চারটি অপশনের মধ্যে একটি স্পষ্টভাবে নির্বাচন না করলে save হয় না।
- Save double-tap ঠেকাতে editor-এর in-flight UI state ও ViewModel-এর `Mutex` lock; data layer-এ question validation এবং attempt-এর count/percentage সামঞ্জস্য, finite percentage, সময় ও timestamp validation। Score calculation-এ question/response/checked list-এর দৈর্ঘ্য অসমান হলে নীরবে partial score না দেখিয়ে fail-fast validation যোগ।
- process death-এর পরে অসমাপ্ত quiz/result route অনির্দিষ্ট loading-এ না থেকে স্পষ্ট recovery message ও MCQ Home navigation দেখায়। অসমাপ্ত quiz এখনো ইচ্ছাকৃতভাবে persist করা হয় না।
- BackupInspector schema v6 backup-এ `mcq_questions` এবং `mcq_attempts`—দুই টেবিল থাকা বাধ্যতামূলক করেছে; v1–v5 legacy backup-এ MCQ table না থাকাকে স্বাভাবিক হিসেবে গণ্য করে।
- Migration instrumentation test-এ দুইটি MCQ ও দুইটি distinct subject insert-এর পরে expected question/subject count `2` করা হয়েছে; missing `mcq_attempts` এবং missing `mcq_questions`—দুই ধরনের v6 backup rejection test যোগ।
- `scripts/check_mcq_module.py` gate-এ count regression, both-table backup rejection, unlimited-query semantics, answer-percentage ও malformed score-state unit regression, import/DI/navigation, Room KSP schema-export config, Kotlin/SQL migration statement parity, GitHub workflow steps এবং schema-v5 থেকে v6 বাস্তব SQLite migration/data-preservation/integrity/foreign-key assertions যোগ/শক্তিশালী করা হয়েছে।
- Repository-এর attempt percentage mismatch এবং score input-list length mismatch-এর জন্য স্থায়ী JVM regression test যোগ।
- GitHub Actions-এ compileSdk 36-এর `platforms;android-36` ও `build-tools;36.0.0` স্পষ্টভাবে install করা হয়; setup action-এর default `platform-tools`-এর ওপর auto-download নির্ভরতা রাখা হয়নি।
- Active plan: `MCQ_Module_Plan_v3.txt`; all-changes audit: `MCQ_Recheck_All_Changes_v3.md`।
- Official AndroidX docs-এ Room 2.8.5, SQLite 2.7.1, Lifecycle 2.10.0, Compose UI 1.11.4, Material3 1.4.0-এর API signature এবং Kotlin Compose plugin 2.4.21 মিলিয়ে দেখা হয়েছে; Material3 1.5.0 নতুন stable হওয়ায় অপ্রয়োজনীয় dependency bump করা হয়নি।
- `AppSourceInfo.kt`, Gradle version identity এবং plan filename একই release-এ sync করা হয়েছে। সব ৯টি project static gate script (MCQ gate-সহ) এই final source-এ পুনরায় চালানো হয়েছে। MCQ domain/DAO/entity/repository/ViewModel core targeted Kotlin compile এবং domain/repository smoke checks পাস করেছে—percentage mismatch rejection-সহ। MCQ JVM test source-গুলিও local JUnit/Room compatibility stubs দিয়ে compile ও assertion method invocation-এ পাস করেছে; এটিকে Gradle-এর প্রকৃত JUnit suite run হিসেবে গণ্য করা হয়নি।
- CI workflow-তে MCQ gate, JVM tests, Android test-source compile, release assembly, API 36 SDK/build-tools package install এবং সফল build-এর পরে generated Room `6.json` থাকা বাধ্যতামূলক করা হয়েছে।
- এই workspace-এ KSP চালানো হয়নি; তাই Room-generated `6.json` এখনো তৈরি হয়নি। KSP schema export path configured আছে এবং CI-তে তৈরি/পরীক্ষা করতে হবে। পূর্ণ Android Gradle build, সম্পূর্ণ JUnit suite, Android instrumented execution/emulator, APK assembly ও physical-device UI test এখানে চালানো হয়নি। GitHub CI ও বাস্তব ডিভাইস যাচাই বাধ্যতামূলক।

## v0.2.229 (versionCode 234) — MCQ recheck fixes

- Recheck-এ পাওয়া দুটি compile-risk ঠিক: ViewModel-এ Flow `collect` import যোগ এবং Room migration test-এ সরাসরি `SQLiteConnection` query helper যোগ।
- শেষ প্রশ্নের ফলাফল সংরক্ষণের সময় double-tap lock যোগ; একই quiz completion থেকে duplicate attempt তৈরি হবে না। সংরক্ষণ ব্যর্থ হলে ফলাফল screen-এ সতর্কবার্তা দেখাবে।
- v5 Room-export schema থেকে v6 migration SQL আবার চালিয়ে দেখা হয়েছে; পুরোনো subject row অক্ষত, নতুন MCQ table-এ insert/read, `integrity_check=ok`, `foreign_key_check` খালি।
- সব ৯টি static project gate এবং MCQ domain source-এর Kotlin compile পুনরায় যাচাই করা হয়েছে। পূর্ণ Android Gradle build/JVM suite/emulator test এখানে চালানো হয়নি; CI/device verification এখনও বাকি।

## v0.2.228 (versionCode 233) — MCQ module

- নতুন MCQ tab: আলাদা প্রশ্ন যোগ, সম্পাদনা, সার্চ ও মুছে ফেলা; বিষয়/অধ্যায়ের নাম এবং চারটি অপশন, একটিমাত্র সঠিক উত্তর ও ব্যাখ্যা সংরক্ষণ।
- অনুশীলন: সর্বোচ্চ ৫/১০/২০ বা সব প্রশ্ন থেকে র‍্যান্ডম quiz; progress, উত্তর যাচাই, সঠিক উত্তর/ব্যাখ্যা, skip, score ও সর্বশেষ ৫০টি attempt history।
- Room schema 5 → 6: `mcq_questions` ও `mcq_attempts`; পুরোনো CQ টেবিল অপরিবর্তিত। পুরোনো v1–v5 backup v6-এ migrate হবে; restore summary-তে MCQ count যোগ।
- Bottom navigation-এ MCQ tab যোগ; Filter-এর আগের feature Profile থেকে খোলা যাবে।
- MCQ rules/scoring unit tests ও v5→v6 Room migration test যোগ।
- Android SDK/Gradle build, JVM test, emulator test ও real-device UI check এই পরিবেশে চালানো হয়নি; GitHub CI এবং ফোনে যাচাই বাকি।

## v0.2.227 (232) — কার্ড ও Filter মেনু
- কার্ডের "সম্পূর্ণ গ্রুপ কপি" এখন ক্লিপবোর্ডে রাখে; সাথে সাথে কপি বানানোর কাজ "ডুপ্লিকেট" নামে।
- কাট করা কার্ড হালকা ও "কাট করা" লেখা দেখায়; ওই কার্ডের মেনুতে "কাট বাতিল"।
- Filter ট্যাবের কার্ড মেনুতে কপি, কাট, কাট বাতিল, ডুপ্লিকেট, আগে / পরে পেস্ট ও ডিলিট।
- ধূসর অপশনের নিচে কারণ; যেগুলোর কাজ নেই সেগুলোতে তালা ও "এখনো চালু হয়নি"।
- Filter ট্যাবের উপরের মেনুতে আইকন।
- পেস্টের নিয়ম `CardPaste.kt`-তে সরানো হয়েছে (তালিকা ও Filter দুটোই ব্যবহার করে)। ডাটাবেস স্কিমা বদলায়নি।
- কম্পাইল, JVM ও instrumented টেস্ট চালানো হয়নি।

## v0.2.226 (231) — কার্ড মেনুর "কাট"
- কার্ডের ⋮ মেনুর "কাট" চালু (Type CQ ও Chapter CQ): শুধু ওই কার্ড ক্লিপবোর্ডে যায়; পেস্ট করলে তবেই সরে। আগের ক্লিপবোর্ড বদলে যায়।
- gate `check_card_menu.py`-তে কাটের যাচাই যোগ।
- কম্পাইল, JVM ও instrumented টেস্ট চালানো হয়নি।

## v0.2.225 (230) — কার্ডে "আগে / পরে পেস্ট" ও মেনুর আইকন
- কার্ডের ⋮ মেনুর "এর পরে পেস্ট" ও "এর আগে পেস্ট" চালু (Type CQ ও Chapter CQ)। আগে ⋮ (উপরের) মেনু থেকে কার্ড কপি বা কাট করতে হয়; নইলে অপশন দুটি ধূসর থাকে।
- একই তালিকায় কাট করা কার্ড নতুন কপি না হয়ে শুধু জায়গা বদলায়।
- উপরের মেনু ও কার্ডের মেনুর সব অপশনে আউটলাইন আইকন (`MenuIcons.kt`); ডিলিট লাল। নতুন লাইব্রেরি নেই।
- কার্ড মেনুর একক "কাট" আগের মতোই নিষ্ক্রিয়।
- ডাটাবেস স্কিমা বদলায়নি। নতুন JVM টেস্ট `CardOrderRulesTest` ও gate `check_card_menu.py`।
- কম্পাইল, JVM ও instrumented টেস্ট চালানো হয়নি।

## v0.2.224 (229) — Filter ট্যাব F7 (পরিষ্কার)
- সংরক্ষিত ফিল্টার ও PDF প্ল্যান ও ⋮ মেনু থেকে বাদ।
- পুরোনো সার্চ পাতা, তার কোড এবং অব্যবহৃত ডিজাইন নমুনা সরানো।
- সেটিংসের "Search term highlight" সরানো: এটি শুধু পুরোনো সার্চ পাতায় কাজ করত।
- CI ও instrumented টেস্ট চালানো হয়নি।

## v0.2.223 (228) — Filter ট্যাব F5-গ (কপি ও কাট)
- ⋮ মেনুর "কপি করুন" ও "কাট করুন" চালু; পেস্ট তালিকা পাতা থেকে।
- কাটের আগে সংখ্যা জানিয়ে নিশ্চিতকরণ; Type ও Chapter একসাথে থাকলে যেকোনো একটি বাছতে হয়।
- নতুন JVM টেস্ট। CI ও instrumented টেস্ট চালানো হয়নি।

## v0.2.222 (227) — Filter ট্যাব F5-খ-এর টেস্ট
- নতুন instrumented টেস্ট `CardFilterActionsTest.kt`: দুই scope-এর রেটিং ও ডিলিট, লুকানো সিলেকশন অক্ষত থাকা।
- অ্যাপের আচরণ বদলায়নি (শুধু সংস্করণ ও সোর্স-zip-এর নাম)। CI ও instrumented টেস্ট চালানো হয়নি।

## v0.2.221 (226) — Filter ট্যাব F5-খ-এর সংশোধন
- Filter ট্যাব থেকে Type CQ-র রেটিং সেভ হত না; ঠিক করা হয়েছে।
- Filter থেকে Chapter CQ কার্ড ডিলিট করলে তা ক্লিপবোর্ড থেকেও সরে।
- ফিল্টারে লুকানো নির্বাচিত কার্ড থাকলে রেটিং / ডিলিটের আগে জানানো হয়।
- দুটি instrumented টেস্ট ও gate-এ F5-এর যাচাই যোগ; পুরোনো মন্তব্য ঠিক। ডকুমেন্ট: প্ল্যান v8।
- CI ও instrumented টেস্ট চালানো হয়নি।

## v0.2.220 (225) — Filter ট্যাব F5 (রেটিং ও ডিলিট)
- নির্বাচিত (ও বর্তমান ফিল্টারে থাকা) কার্ডের রেটিং বদল ও ডিলিট; আগে সংখ্যা জানিয়ে নিশ্চিতকরণ।
- কার্ডের রেটিং ব্যাজ থেকেও রেটিং বদলানো যায়। CI চালানো হয়নি।

## v0.2.219 (224) — Filter ট্যাব F5-এর প্রথম অংশ (সিলেকশন)
- কার্ড সিলেক্ট; "সব সিলেক্ট করুন" ও "উল্টো সিলেক্ট" (মিলে যাওয়া সব কার্ড); সিলেকশন মুছুন; নির্বাচিত সংখ্যা।
- সিলেকশন Create পাতার সাথে ভাগ করা। CI চালানো হয়নি।

## v0.2.218 (223) — Filter ট্যাব F4 (ফিল্টার-শিট)
- শিটের ১৪টি অংশ চালু; ড্রপডাউনের সাথে একই অবস্থা। ফলাফলের সংখ্যার বাটন ও "সব মুছুন" কাজ করে।
- প্রশ্নপত্রের ক্যাটাগরি ফিল্টারের অপশন যোগ। একটি নতুন instrumented টেস্ট।
- CI ও instrumented টেস্ট এখনো চালানো হয়নি। ডাটাবেস স্কিমা বদলায়নি।
- ডকুমেন্ট: প্ল্যান v6।

## v0.2.217 (222)
- "টাইপ"-এ শুধু বাছা বিষয়ের টাইপ দেখায়।
- CI ও instrumented টেস্ট পাস।

## v0.2.216 (221)
- একাধিক বিষয় বাছা যায়; অন্তত একটি বাধ্যতামূলক।

## v0.2.215 (220)
- সার্চ রিবনের আইকনে; ফাঁকা জায়গা কমানো; ফিল্টার বাটনের নতুন ডিজাইন।
- "বিষয়" ড্রপডাউন; তালিকায় শুধু নাম; উৎস ও বিষয় বাধ্যতামূলক।

## v0.2.214 — F3 টেস্ট কম্পাইল ঠিক করা
- v0.2.213: release build ও 1015টি JVM টেস্ট পাস; `compileDebugAndroidTestKotlin` ফেল।
- কারণ: `CardFilterScreenTest`-এ `QuestionBankTheme`-এর `darkTheme` ও `textSize` দেওয়া হয়নি। ঠিক করা হয়েছে।
- `check_filter_tab.py` এখন এই ভুল আগেই ধরে।
- অ্যাপের কোড বদলায়নি। instrumented টেস্ট এখনো চলেনি।

## v0.2.213 — Filter ট্যাব F3 (ড্রপডাউন)
- ৯টি ড্রপডাউন চালু: উৎস, অধ্যায়, টাইপ, বোর্ড, সাল, রেটিং, ক্যাটাগরি, ধরন (ক–ঘ), সাজান। প্রতিটিতে "মুছুন"।
- অধ্যায় বদলালে বাইরের টাইপ মুছে যায়; উৎস Chapter CQ হলে "টাইপ" নিষ্ক্রিয়। মুছে ফেলা অধ্যায়, টাইপ বা সাল ফিল্টারে থেকে যায় না।
- gate বাড়ানো; `CardFilterRulesTest` ও `CardFilterScreenTest`-এ নতুন টেস্ট। এই ভার্সন কম্পাইল বা টেস্ট চালানো হয়নি।
- ডাটাবেস স্কিমা বদলায়নি।

## v0.2.212 — Filter ট্যাব F2 (সার্চ বক্স ও ফলাফল)
- v0.2.211 (F1): CI ও instrumented টেস্ট পাস।
- Filter ট্যাবে সার্চ বক্স, ফলাফলের সংখ্যা ও দুই scope-এর প্রশ্ন কার্ড কাজ করে; ৪০টি করে "আরও দেখুন"। কার্ডে বিস্তারিত, এডিট ও ক্যাটাগরি।
- ডাটা বদলালে ফলাফল নিজে হালনাগাদ হয়। ⋮ → "প্রশ্ন সার্চ" সার্চ বক্সে কার্সর নেয়।
- খোলা ড্রপডাউন ও ফলাফল কার্ডের ডিজাইন নমুনা সরানো হয়েছে। ড্রপডাউন ও ফিল্টার-শিট এখনো ধূসর (F3, F4)।
- নতুন `CardFilterScreenTest`; gate `check_filter_tab.py` বাড়ানো। এই ভার্সন কম্পাইল বা টেস্ট চালানো হয়নি।
- ডাটাবেস স্কিমা বদলায়নি।

## v0.2.211 — Filter ট্যাব F1 (নিয়ম ও query)
- `domain/search/CardFilter.kt`: ফিল্টার অবস্থা ও নিয়ম। ফলাফল কার্ড ধরে; এক ফিল্টারে একাধিক পছন্দ OR, আলাদা ফিল্টার AND।
- `data/local/CardFilterSearch.kt`: দুই scope-এর কার্ড query, মোট সংখ্যা ও পাতায় পাতায় ফলাফল। উদ্দীপকের ক্যাটাগরিও ধরা হয়।
- নতুন gate `scripts/check_filter_tab.py` (দুই workflow-এ যুক্ত)।
- টেস্ট: `CardFilterRulesTest`, `CardFilterSearchTest`। কম্পাইল বা চালানো হয়নি।
- পর্দায় কোনো পরিবর্তন নেই (F2 থেকে)। ডাটাবেস স্কিমা বদলায়নি।

## v0.2.210 — Container concept T6 (যাচাই)
- `BackupRestoreConceptTest`: টাইপ/অধ্যায়ের কনসেপ্ট, ক্যাটাগরি ও ছবির reference রিস্টোরের পরে থাকে কিনা যাচাই যোগ।
- ফোন চেকলিস্ট: `docs/Container_Concept_Phone_Check.md`।
- অ্যাপের আচরণ বদলায়নি। Static gate চালানো হয়েছে; কম্পাইল, JVM/instrumented টেস্ট ও ফোন চেক হয়নি।

## v0.2.209 — Container concept T5 (তালিকা ও ফিল্টার)
- "সব কনসেপ্ট দেখুন": টাইপ/অধ্যায়ের কনসেপ্ট সবার উপরে, "টাইপের কনসেপ্ট" / "অধ্যায়ের কনসেপ্ট" নামে; নামে চাপলে তার উইন্ডো খোলে।
- Profile → কনসেপ্ট: এগুলোও আসে (ক্যাটাগরি ফিল্টারসহ), নিজের টাইপ/অধ্যায়ের কার্ডগুলোর উপরে। যে টাইপ/অধ্যায়ে শুধু এই কনসেপ্ট আছে, সেটিও আসে।
- টেস্ট: `ConceptPageRulesTest`-এ একটি নতুন, নতুন `ContainerConceptPageTest`। কম্পাইল বা চালানো হয়নি।
- ডাটাবেস স্কিমা বদলায়নি।

## v0.2.208 — T4 compile fix
- `ConceptWindowScreen.kt`: `ConceptWindowBody`-তে `isContainer` পাঠানো হয়নি, তাই compile ব্যর্থ হয়েছিল। ঠিক করা হয়েছে।

## v0.2.207 — Container concept T4 (বাটন ও নেভিগেশন)
- প্রশ্ন তালিকার গণনার সারিতে "নির্বাচিত" ও "মোট"-এর মাঝে টাইপ/অধ্যায়ের "কনসেপ্ট" বাটন (দুই scope)।
- একই উইন্ডো ও এডিটর `t-`/`c-` key দিয়ে খোলে; শিরোনামে টাইপ/অধ্যায়ের নাম।
- নতুন টেস্ট: `ListCountRowTest`। কম্পাইল বা চালানো হয়নি।
- "সব কনসেপ্ট" ও Profile ফিল্টারে এখনো আসে না (T5)।

## v0.2.206 — Container concept T3 (মোছার পথ)
- বিষয় cascade delete (দুই scope) ও খালি topic/অধ্যায় মোছার সময় কনসেপ্টের ছবি সংগ্রহ হয়, `t-`/`c-` draft মুছে যায়।
- কনসেপ্ট থাকলে মোছার dialog-এ "এর কনসেপ্টও মুছে যাবে।" দেখায়।
- নতুন টেস্ট: `ContainerConceptDeleteTest`। কম্পাইল বা চালানো হয়নি।

## v0.2.205 — Container concept T2 (রিপোজিটরি ও DAO)
- `t-<topicId>` ও `c-<chapterId>` key; দুই scope-এর DAO, store ও repository-তে টাইপ/অধ্যায়ের কনসেপ্ট (সেভ, লোড, মোছা, ব্যাজ)।
- ক্যাটাগরি মোছার গণনায় নতুন টেবিল যোগ। কার্ডের পথগুলো `t-`/`c-` key উপেক্ষা করে।
- নতুন টেস্ট: `ContainerConceptRepositoryTest`, `RoomMigration4To5Test`। কম্পাইল বা চালানো হয়নি।
- UI-তে এখনো কিছু বদলায়নি (T4)।

## Instrumented test fix (v0.2.204)
- Schema v5-এর ৪টি নতুন table অনুযায়ী `RoomRuntimeTest` (43→47) এবং `RoomMigration3To4Test` (table 6→10, trigger 12→16) ঠিক করা হয়েছে। App code বদলায়নি। এখনও চালিয়ে দেখা হয়নি।

## v0.2.204 (versionCode 209) - T1-এর CI ত্রুটি ঠিক করা

- বাগ: ব্যাকআপ রিস্টোর ভার্সন 4-কে বর্তমান ধরত, ফলে v5 ব্যাকআপ বাতিল হতো এবং পুরোনো ব্যাকআপ মাইগ্রেট হতো না। এখন 5 বর্তমান, 1..4 মাইগ্রেট হয়।
- আগের "v4 ব্যাকআপ রিস্টোর হবে না" কথাটি আর প্রযোজ্য নয়।
- টেস্ট হালনাগাদ: user_version 5, trigger ও table গণনা।
- Gate: রিস্টোরের ভার্সন ও MIGRATION_4_5 যাচাই যোগ।
- কম্পাইল ও টেস্ট এখানে চালানো হয়নি।

## v0.2.203 (versionCode 208) - টাইপ/অধ্যায় কনসেপ্ট, ধাপ T1 (ডাটাবেস)

- ডাটাবেস ভার্সন 4 → 5 (MIGRATION_4_5, শুধু CREATE)।
- নতুন টেবিল: type_cq_topic_concepts, type_cq_topic_concept_parts, chapter_cq_chapter_concepts, chapter_cq_chapter_concept_parts।
- ৪টি entity, parts টেবিলের CHECK trigger, canonical SQL ও 4_to_5 মাইগ্রেশন ফাইল যোগ।
- ছবির reference গণনায় নতুন parts টেবিল যোগ।
- টেস্ট হালনাগাদ: schema parity (5.json, ৪৭টি টেবিল), canonical SQL contract, migration chain।
- Gate: নতুন `scripts/check_container_concept.py` (দুটি CI workflow-তেও যোগ); data integrity gate এখন ভার্সন 5 ধরে।
- `AppSourceInfo.SOURCE_ZIP` হালনাগাদ।
- পুরোনো (v4) ব্যাকআপ রিস্টোর হবে না।
- স্ক্রিনে কোনো পরিবর্তন নেই।
- ছয়টি static gate স্থানীয়ভাবে চালানো হয়েছে: সবগুলো পাস। কম্পাইল, JVM টেস্ট ও instrumented টেস্ট চালানো হয়নি।

## v0.2.202 (versionCode 207) - গেট স্ক্রিপ্ট ঠিক করা

- `AppSourceInfo.kt`-এ ZIP-এর নাম পুরোনো (v0.2.199) থাকায় দুটি গেট ফেল করছিল; হালনাগাদ করা হয়েছে।
- পাঁচটি static gate চালানো হয়েছে: সবগুলো পাস।
- কম্পাইল, JVM টেস্ট ও instrumented টেস্ট চালানো হয়নি (নতুন `ImportLeaveTest` সহ)।

## v0.2.201 (versionCode 206) - রিফ্রেশের আগে নিশ্চিতকরণ

- "একাধিক টপিকে প্রশ্ন" পাতায় পরিবর্তন থাকলে "রিফ্রেশ" ও "ফোল্ডার তৈরি করুন" আগে জিজ্ঞেস করে।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.200 (versionCode 205) - ইম্পোর্ট প্রিভিউ থেকে ব্যাক করলে নিশ্চিতকরণ

- "ফোল্ডার থেকে প্রশ্ন" ও "একাধিক টপিকে প্রশ্ন" পাতায় পরিবর্তন থাকলে ব্যাক করার আগে জিজ্ঞেস করে।
- সংরক্ষণ চলাকালে ব্যাক কাজ করে না।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.199 (versionCode 204) - সম্পাদনার পরেও অচেনা বোর্ড থাকে

- প্রিভিউতে সম্পাদনা করলেও অচেনা বোর্ড যোগ, মেলানো বা বাদ না দেওয়া পর্যন্ত থাকে, আর ততক্ষণ প্রশ্নটি যুক্ত হয় না।
- পরে যোগ বা মেলালে সেই বোর্ড সম্পাদিত প্রশ্নেও বসে।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.198 (versionCode 203) - প্রিভিউতে বাছাই করলে নতুন বোর্ডের অপশন হারায় না

- সমস্যা: ক্যাটাগরি বা রেটিং বাছলে প্রশ্নটি "সম্পাদিত" হয়ে অচেনা বোর্ড বাদ পড়ত, "নতুন বোর্ড" অংশ থেকেও চলে যেত।
- সমাধান: এই দুই বাছাই এখন সম্পাদনা থেকে আলাদা রাখা হয়; বোর্ডের অপশন ও ত্রুটি আগের মতো থাকে।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.197 (versionCode 202) - রঙসহ নতুন ক্যাটাগরি, নতুন রেটিং মেনু

- কার্ড ও প্রিভিউর "+ নতুন ক্যাটাগরি" উইন্ডোতে নাম ও রং বাছাই।
- কার্ডের রেটিং মেনু সম্পাদনার মতো (১★ · সহজ থেকে ৫★ · চ্যালেঞ্জিং, বর্তমানটি বোল্ড)।
- রং বাছাইয়ে প্রতি সারিতে ৬টি, যাতে শেষ বৃত্তটি চেপে না যায়।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.196 (versionCode 201) - ডুপ্লিকেট ক্যাটাগরির বার্তা

- একই নাম থাকলে বার্তা দেখায় ও সেভ বন্ধ থাকে।
- AppSourceInfo.SOURCE_ZIP ঠিক করা (গেট স্ক্রিপ্ট)।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.195 (versionCode 200) - প্রিভিউতে ক্যাটাগরি

- দুই ইমপোর্ট প্রিভিউতে ক্যাটাগরি বাছাই ও নতুন তৈরি।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.194 (versionCode 199) - কার্ড থেকে নতুন ক্যাটাগরি

- সেভ করা কার্ডের ড্রপডাউনে "+ নতুন ক্যাটাগরি"।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.193 (versionCode 198) - প্রিভিউতে রেটিং

- দুই ইমপোর্ট প্রিভিউতে রেটিং বাছাই।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.192 (versionCode 197) - কার্ডে রেটিং বাছাই

- সেভ করা কার্ডের রেটিং বোতামে চাপলে তালিকা, বাছলেই সেভ।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.191 (versionCode 196) - একটু গাঢ় ব্যাকগ্রাউন্ড

- লাইট থিমে সব উইন্ডোর ব্যাকগ্রাউন্ড #F2F4F8 থেকে #E4E8F1। কার্ড আগের রঙেই। ডার্ক ও হাই-কনট্রাস্ট অপরিবর্তিত।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.190 (versionCode 195) - প্রশ্ন গোনা হয় কার্ড হিসেবে

- বিষয়, অধ্যায় ও টপিকের "N টি প্রশ্ন" এখন প্রশ্ন কার্ডের সংখ্যা (Type CQ ও Chapter CQ)। ডিলিটের বার্তাতেও তাই।
- ডেটাবেস স্কিমা অপরিবর্তিত। নতুন instrumented টেস্ট যোগ। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.189 (versionCode 194) - "+N প্রশ্ন" ভাসমান বোতাম

- নিচের চওড়া বোতামের জায়গায় ডান কোণে ছোট ভাসমান বোতাম; যোগ করার মতো প্রশ্ন না থাকলে দেখায় না।
- প্রগ্রেস বার অপরিবর্তিত। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.188 (versionCode 193) - ফোল্ডার তৈরির নতুন আইকন

- হেডারে "+" দেওয়া ফোল্ডার আইকন। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.187 (versionCode 192) - বহু-টপিক পেজে জায়গা বাঁচানো

- "ফোল্ডার তৈরি করুন" ও "রিফ্রেশ" এখন হেডারে আইকন; চেপে ধরলে কাজটি লেখা আসে।
- নিচের বোতামে "+N প্রশ্ন"। প্রগ্রেস বার অপরিবর্তিত।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.186 (versionCode 191) - বহু-টপিক ইমপোর্ট পেজ ভাঁজ করা

- নির্দেশনা, বাদ পড়া টপিক, ফাইলের নোট ও বাদ দেওয়া প্রশ্ন শুরুতে বন্ধ থাকে; শিরোনামে চাপলে খোলে।
- নতুন বোর্ড অংশ সিদ্ধান্ত বাকি থাকলে খোলা থাকে। ফাইলের ত্রুটি সবসময় দেখা যায়।
- কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.185 (versionCode 190) - যোগ করা বোর্ডের সারি থাকবে

- "যোগ করুন"-এর পরও সারিটি "নতুন বোর্ড" অংশে থাকে; নাম, কোড ও বাছা সাল দেখায়।
- নতুন JVM টেস্ট যোগ। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.184 (versionCode 189) - ইমপোর্টে নতুন বোর্ডের নাম, কোড ও সাল (Board_Management_Plan, ধাপ গ)

- "যোগ করুন" চাপলে ডায়ালগ: নাম, কোড ও সাল। JSON-এর সাল আগে থেকে টিক; অন্তত একটি লাগবে।
- বাছা সাল ওই ইমপোর্টে ওই বোর্ডের সব প্রশ্নে JSON-এর সালের জায়গায় বসে। JSON ফাইল বদলায় না।
- "অন্য ফাইল" বা বহু-টপিকের "রিফ্রেশ" করলে বাছা সাল থাকে না।
- ডেটাবেস স্কিমা অপরিবর্তিত। নতুন JVM টেস্ট যোগ। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.183 (versionCode 188) - বোর্ড সম্পাদনা ও ডিলিট (Board_Management_Plan, ধাপ খ)

- বোর্ড স্ক্রিনে "সম্পাদনা": কোড ও নাম দুটোই বদলানো যায়, বিল্ট-ইনসহ। কার্ডের ট্যাগে নতুন কোড নিজে থেকে বসে।
- কাস্টম বোর্ডে "ডিলিট" (নিশ্চিতকরণসহ): সব কার্ড থেকে ওই বোর্ডের ট্যাগ মুছে যায়। বিল্ট-ইনে ডিলিট নেই।
- ডিলিটের আগে আলাদা ব্যাকআপ তৈরি হয় না; `beforeWrite()` শুধু লেখাটি স্টোরেজে নিশ্চিত করে।
- খোলা ড্রাফটের পুরোনো কোড বদলানো হয় না (সেভে "অজানা বোর্ড" বার্তা এলে ট্যাগটি × চেপে সরান)।
- নতুন instrumented টেস্ট যোগ। ডেটাবেস স্কিমা অপরিবর্তিত। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.182 (versionCode 187) - বোর্ডের কোড ও নামের সীমা তুলে দেওয়া (Board_Management_Plan_v6, ধাপ ক)

- বোর্ডের কোড ও নামে যেকোনো লেখা, যেকোনো দৈর্ঘ্যে দেওয়া যায়। দুটোই বাধ্যতামূলক, আর দুটো একই হতে পারে।
- কোড আর নিজে থেকে বড় হাতের হয় না।
- একই কোড আবার যোগ করা যায় না (ইংরেজি ছোট-বড় হাতের পার্থক্য ধরা হয় না); যোগ করার সব পথেই এই নিয়ম।
- অতিরিক্ত ফাঁকা জায়গা আগের মতোই একটিতে নেমে আসে।
- AI নির্দেশনা থেকে ১০০ অক্ষর ও অনুমোদিত চিহ্নের নিয়ম তুলে দেওয়া হয়েছে।
- নতুন নিয়ম অনুযায়ী টেস্ট হালনাগাদ করা হয়েছে।
- `AppSourceInfo.kt`-এ ZIP-এর নাম হালনাগাদ (এটা না করলে দুটি static gate ফেল করত)।
- instrumented workflow-তে বাদ পড়া `check_import_scope_folders.py` gate যোগ করা হয়েছে।
- প্রতি ব্লকে ৩০টি ট্যাগের সীমা ও ডেটাবেস স্কিমা অপরিবর্তিত। কম্পাইল বা টেস্ট এখনো চালানো হয়নি।

## v0.2.181 (versionCode 186) - fix the CI compile error of 0.2.180 (Concept_Feature_Plan_v36)

- 0.2.180 reports: CI run 241 failed, instrumented 510 of 510 passed (incl. CqExportMenuTest).
- Cause: `CqExportTest.kt:87` called `.single()` on `draft.stimulusImages`, which is `List<...>?`. Test compile failed, so no JVM test ran.
- Fix: `draft.stimulusImages!!.single()`. Test file only; app code and schema unchanged. Not run yet.

## v0.2.180 (versionCode 185) - selected cards to ZIP, step 2: menu and save (Concept_Feature_Plan_v35)

- Three-dot menu of the Type CQ type list and the Chapter CQ chapter list: "নির্বাচিত ZIP করুন". Saves to Download; asks for all-files access first.
- Tests: CqSelectedExportTest (JVM), CqExportMenuTest (instrumented). Started before the 0.2.179 CI result. Not run yet.

## v0.2.179 (versionCode 184) - selected cards to JSON + pictures ZIP, step 1: core (Concept_Feature_Plan_v34)

- New `domain/cqexport`: builds the folder-import JSON (version 1) with concepts, without categories and ratings, and writes it with the pictures into one ZIP that never replaces a file.
- JVM `CqExportTest` reads the ZIP back with the real folder import. No screen or menu yet (step 2). Not run yet.

## v0.2.178 (versionCode 183) - board chips wrap under the solution button (Concept_Feature_Plan_v33)

- Sub-question board chips start beside "সমাধান দেখো"; further lines use the full width, down to the left edge. Every line, including a short last one, is right-aligned (owner decision).
- Heading button question closed: the add row above the first box already puts a heading at the start. No code change.
- Schema unchanged. Not run yet.

## v0.2.177 (versionCode 182) - paste dialog: smaller title (Concept_Feature_Plan_v32)

- The dialog title uses titleMedium. Text, behaviour and schema unchanged. Not run yet.

## v0.2.176 (versionCode 181) - paste dialog: copy button instead of the example box (Concept_Feature_Plan_v31)

- Owner's phone check: the long example is not needed. The dialog now has one button, "উদাহরণ কপি করুন", which copies the same example. Test tag unchanged; schema unchanged. Not run yet.

## v0.2.175 (versionCode 180) - fix 4 failing instrumented tests of the paste screen (Concept_Feature_Plan_v30)

- 0.2.174 reports: CI clean; instrumented 505 of 509 passed. All 4 failures were in `ConceptJsonPasteScreenTest`.
- Cause: on the 320x640 CI emulator the category choices are below the visible part of the scrolling dialog, so the test's tap on them did not land and "যোগ করুন" stayed off.
- Fix: the test scrolls to a choice (`performScrollTo`) before checking or tapping it. No behaviour change in the app; schema unchanged. Not run yet.

## v0.2.174 (versionCode 179) - concept JSON paste, step C6-খ: the screen (Concept_Feature_Plan_v29)

- Owner said: the CI and instrumented reports of 0.2.173 (C6-ক) have not come yet, start the next step anyway; the results will be reported later. So this ZIP stands on a C6-ক that is NOT yet confirmed green. If C6-ক fails, fix it first; C6-খ only calls its public functions (`ConceptJsonParser.parse`, `ConceptJsonImporter.matchCategory / cardHasConcept / apply / problemText`, `ConceptJsonParser.EXAMPLE`) and does not change them.
- The grey JSON button of the concept window is now on, in both scopes (one shared `ConceptWindowScreen`). It opens the paste dialog (`ConceptJsonPasteDialog`): the example (a tap copies it), the paste box, "ক্লিপবোর্ড থেকে পেস্ট", and a live preview: a Bengali error for a faulty paste, otherwise the counts (headings / texts), the category state and the warnings. Add stays off until the paste is clean.
- Category question: a name that does not exist asks "নতুন বানাও" or "ক্যাটাগরিহীন রাখো" (nothing is created before the pick; the colour is the first unused palette colour). An archived name needs no click: it goes without a category and the dialog says so. An existing name is used silently. Only the categories of the card's own scope are looked at.
- Replace confirmation: when the card already has a concept, "যোগ করুন" first asks (old text, headings and pictures go; cannot be undone). Cancel keeps the dialog and the pasted text.
- After a save the window reads the concept again without a spinner and shows a short snackbar; a failed save leaves the dialog open with the reason in red and writes nothing.
- New `domain/concept/ConceptJsonPasteRules.kt` (pure rules and Bengali lines), `ConceptJsonPasteUi` and the paste functions in `ConceptWindowViewModel` (the state lives in the ViewModel, so a screen turn keeps the text), `ui/concept/ConceptJsonPasteDialog.kt`. The ViewModel builds its importer from its own constructor repository; the dialog never touches a repository.
- New tests: JVM `ConceptJsonPasteRulesTest` (11); instrumented `ConceptJsonPasteScreenTest` (13, real Room, both scopes, same card key "s-st" in both). `ConceptWindowScreenTest` first test now expects the JSON button to be enabled.
- Static gate `check_concept_editor_wiring.py` got rule 17 (importer from own repository, button on, replace dialog wired, dialog free of repositories). Gate run here: passes.
- No schema, DAO, route, backup or navigation change (Room stays 4).
- CI and instrumented NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the code was read line by line instead.

## v0.2.173 (versionCode 178) - concept JSON paste, step C6-ক: logic and tests, no screen yet (Concept_Feature_Plan_v28)

- Owner reported 0.2.172: CI and instrumented both successful; the Chapter CQ second-import problem is solved (folder import steps ফ১-ফ৬ are complete). Next step is C6 (JSON paste into the concept window), split in two like the earlier steps.
- New `domain/concept/ConceptJson.kt`: `ConceptJsonParser.parse(text)` reads `{ "category": "...", "parts": [ {"heading": ...}, {"text": ...} ] }` (or a bare list of parts). Exactly one of heading/text per part, "_" keys are notes, unknown keys only warn, any fault fails the WHOLE paste with the part number, blank boxes are dropped (same cleaning as `ConceptRules.normalizeParts`), an empty result fails. A picture ("image") is refused with the sentence that says to add it in the editor afterwards. `ConceptJsonParser.EXAMPLE` is the text the window will show.
- New `domain/concept/ConceptJsonImporter.kt`: `ConceptJsonCategories.match` (none / active found / archived / missing) and `ConceptJsonImporter.apply(groupKey, draft, choice)`. A missing category is never created by itself: the call returns `NeedsChoice` until the person chooses CREATE (colour = first unused palette colour) or WITHOUT. An archived category is never reused silently (only WITHOUT goes on). The concept is saved through `ConceptRepository.save`, the same door as the editor; if that fails after a category was created for this paste, the category is deleted again. A thrown error becomes `Failed`, not a crash. `cardHasConcept` is for the replace confirmation (screen, C6-খ).
- No screen, route, DAO, schema or backup change (Room stays 4). The grey JSON button of the concept window is still grey; C6-খ turns it on.
- New JVM tests: `ConceptJsonParserTest` (15), `ConceptJsonImporterTest` (15, on a fake repository).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_173_Concept_C6a_Json_Paste_Logic.zip`, PLAN_TEXT = `Concept_Feature_Plan_v28.txt` (v27 removed from the root).
- Next: C6-খ (button on, paste dialog, category choice, replace confirmation, instrumented test on real Room, both scopes). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.172 (versionCode 177) - concept in folder import, step ফ৬: Chapter CQ second import fix (plan v16)

- Owner's phone finding: after one Chapter CQ import, importing the same kind of file again (also into another chapter) failed for every question with the generic "same id or same place twice" text. The first F6 run of `chapter_cq_concept_test.json` (q01 failed, q02 and q03 added) had the same cause. Type CQ was not affected.
- Cause: the folder import gives every solution part the id `import:<question number>:<label>:<position>`, the same in every file. `ChapterCqQuestionStoreImpl` stored that id as the primary key of `chapter_cq_solution_parts`, so a second import (or another file with a solution at the same number, label and position) collided. The Type CQ door already had a guard (`safePartId`); the Chapter door had none. Not related to the concept.
- Fix: the Chapter door keeps a wanted part id only when it is free; a blank or already used id is replaced by a fresh one (`ChapterCqDataDao.ownerOfPart`, one read-only query; no schema change, Room stays 4). The 0.2.171 diagnosis wording stays.
- New instrumented test `ChapterCqConceptImportSaveTest.theSameFileImportedTwiceAlsoIntoAnotherChapterIsAddedBothTimes`.
- CI and instrumented NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.171 (versionCode 176) - concept in folder import, step ফ৬: diagnosis of a Chapter CQ failure (plan v16)

- Owner reported 0.2.170: CI and instrumented both successful. Phone test (F6 kit): Type CQ adds all 3 questions; Chapter CQ adds q02 and q03 but q01 fails with the generic "same id or same place twice" text (a `UNIQUE constraint failed` database error). The retry without the concept failed too, so the cause is not the concept itself. Not found by reading the code yet.
- No behaviour change except the wording of an import failure: `SaveFailureText.explainWithDetail` adds the raw technical text in brackets (table and column of the failed constraint) to the three places of `CqImportSaver` that report a failed question (failed save, thrown error, concept skipped after a failed first try). Bengali-only reasons are unchanged.
- New JVM test `SaveFailureTextTest.theImportReportLineKeepsTheCauseAndAddsTheRawDatabaseText`.
- Next: run the Chapter CQ import of `chapter_cq_concept_test.json` again and send a screenshot of the report; the bracket names the exact constraint. CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.170 (versionCode 175) - concept in folder import, step ফ৫-খ: sample JSON with concept examples (plan v16)

- Owner reported 0.2.169: CI and instrumented both successful (step ফ৫-ক is complete).
- No app behaviour change. `QuestionBank_Sample.json` now shows the concept: `_run.concept = "yes"`; q01 (first question of its topic) has the five headings including "পুরো টপিকের কনসেপ্ট" with one picture (`q01_concept_1.png`) between two texts; q02 and q03 have the four ordinary headings. `_images_needed` lists the concept picture (part `concept`); `_counts` has `pdf_images`/`json_images` 4 and `json_concepts` 3.
- The sample at the end of `QuestionBank_AI_Instruction.txt` is replaced by the same text (byte for byte); the short description above it mentions the concept. Edition stays 3.8.
- New JVM test `ImportGuideFilesTest.theSampleJsonCarriesConceptExamplesThatTheImporterKeepsWhole` (no concept dropped, no file warning, heading order, picture between two texts, picture in `_images_needed`). The existing sample tests (zero errors, at most one warning, sample equals the end of the instruction) stay unchanged.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_170_Import_Concept_F5b_Sample.zip`, PLAN_TEXT = `Concept_Folder_Import_Plan_v16.txt` (v15 removed from the root).
- Next: ফ৬ (real end-to-end proof on the phone). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.169 (versionCode 174) - concept in folder import, step ফ৫-ক: AI instruction 3.8 (plan v15)

- Owner reported 0.2.168: CI and instrumented both successful (step ফ৪-খ is complete).
- Step ফ৫ is split in two. This is ফ৫-ক: the instruction text only. No app behaviour change.
- `QuestionBank_AI_Instruction.txt` TEXT EDITION 3.7 -> 3.8: new setting `CONCEPT` (yes/no, default yes); new `STEP 9b` (shape, the five heading names and order, whole-topic concept in the first extracted question of every topic, copied parts, the three AI-written parts, picture names `<id>_concept_<n>`, no-concept rule, size advice); small changes to must-rules 1, 2, 10, the EXCEPTION lines, STEP 1.1b, 1.2, 1.3, 2.5 (IGNORE list), 9.1, 10, 11 (element `concept`), 12, 13, 14, 15. The sample at the end of the file is unchanged (ফ৫-খ).
- New JVM test `ImportGuideFilesTest.theInstructionTeachesTheConceptStepWithItsFiveHeadingsAndPictureNames`.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_169_Import_Concept_F5a_Instruction.zip`, PLAN_TEXT = `Concept_Folder_Import_Plan_v15.txt` (v14 removed from the root).
- Next: ফ৫-খ (sample JSON with concept examples, sample tests). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.168 (versionCode 173) - concept in folder import, step ফ৪-খ closing tests: two scopes never mix, picture life cycle (plan v14)

- Owner reported 0.2.167: CI and instrumented both successful (step ফ৪-খ, Chapter CQ saves the concept).
- No app behaviour change. Only the version, `AppSourceInfo` (ZIP name, PLAN_TEXT = `Concept_Folder_Import_Plan_v14.txt`; v13 removed from the root) and one new instrumented test file.
- New instrumented `TwoScopeConceptImportTest` (5), the two tests that were still open in ফ৪-খ:
  - mixing: one database, same file name (`q01_concept_1.png`, different pictures) and same concept text in the `Type CQ` and `Chapter CQ` folders -> each scope table holds only its own concept, parts, picture and id style (`type_cq_concept_` / `chapter_cq_concept_`); the picture id exists only in its own scope and file folder; importing into one scope leaves the other empty; deleting a Type card never touches a Chapter picture.
  - life cycle (Type and Chapter): one picture under two names is ONE image row with two references; `deleteImage` refuses while a concept part points at it; deleting one card keeps picture and file; deleting both makes it an orphan that is then cleaned (row and file gone).
- Step ফ৪-খ is complete once this ZIP is green. Next: ফ৫ (AI instruction 3.7 -> 3.8 and sample). CI and instrumented NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.167 (versionCode 172) - concept in folder import, step ফ৪-খ: Chapter CQ saves the concept (plan v13)

- Owner reported 0.2.166: CI and instrumented both successful.
- `ChapterCqQuestionStoreImpl` implements `CqImportConceptSaver`; new soft door `ChapterCqDataDao.saveChapterGroupForImport`. The strict save path is unchanged. The Chapter import route uses it.
- Static gate (`check_import_scope_folders.py`) now checks both soft doors and the Chapter wiring.
- New instrumented `ChapterCqConceptImportSaveTest` (5). Not covered yet: two-scope mixing test and picture delete life cycle. CI and instrumented NOT RUN for this ZIP.

## v0.2.166 (versionCode 171) - concept in folder import, step ফ৪-ক-২: report wording and tests (plan v12)

- After adding: the summary counts concepts, and each added question says whether its concept was added, absent, or left out (with the reason). Single and Multi import.
- The preview's "not saved yet" line is gone for Type CQ; Chapter CQ shows its own reason until ফ৪-খ.
- New tests: JVM `ImportConceptResultTextTest` (2); instrumented golden read-back, "question is always added" and Multi import (3, in `TypeCqConceptImportSaveTest`).
- Not done: a static gate for the strict/soft DAO doors. 0.2.165 results were not reported; CI and instrumented NOT RUN for this ZIP.

## v0.2.165 (versionCode 170) - fix of one instrumented test of step ফ৪-ক-১ (plan v11)

- Owner reported 0.2.164: CI successful; instrumented 482 tests, 1 failed: `TypeCqConceptImportSaveTest.severalBlocksWithoutAStimulusHaveNoSingleOwnerSoEvenAForcedConceptIsLeftOut`.
- The test was wrong, not the app: it forces a concept in at the door, while the saver reports `None` when it sent no concept itself. The test now checks the door's answer (`Skipped`) and the report (`None`).
- Changed: that test, the version and `AppSourceInfo`. CI and instrumented NOT RUN for this ZIP.

## v0.2.164 (versionCode 169) - concept in folder import, step ফ৪-ক-১: Type CQ saves the concept with the question (plan v10)

- Owner reported 0.2.163: CI and instrumented both successful (step ফ৩, preview).
- New narrow door `CqImportConceptSaver` (`domain/cqimport/CqImportConceptSaver.kt`): stores a question and, in the same Room transaction, its concept. `TypeCqQuestionRepositoryImpl` implements it; `TypeCqQuestionRepository` and `CqQuestionEditorStore` are untouched.
- `TypeCqQuestionDao`: the body of `insertGroup` is now `insertGroupInternal(soft)`. `insertGroup` (strict, card copy, same behaviour as before) and the new `insertGroupForImport` (soft) are thin doors over it. The soft door checks the concept BEFORE the first write (`ImportConceptCheck`: part types, text/picture exclusive, pictures exist, a card owner exists) and leaves a refused concept out whole, with the reason; the card is still written. A concept that passed the check but fails its read-back throws, and the whole card rolls back.
- `CqImportSaver`: new required parameter `conceptSaver` (replaces `save`). Concept pictures are imported after the question's own; one failed picture drops the whole concept, never the question. If storing question + concept fails as a whole, the question is tried ONCE more without the concept (nothing of the first try is stored, so it cannot be added twice).
- `ImportItemOutcome.Added` carries the concept result (`None` / `Written` / `Skipped(reason)`); `ImportSaveReport.conceptsWritten` / `conceptsSkipped`.
- Wiring: Type single import and Multi import use `AppContainer.typeCqImportConceptSaver`. Chapter CQ uses `PlainCqImportConceptSaver` until ফ৪-খ: a concept is not stored and not even its pictures are imported; the report says why. Chapter behaviour for the question is unchanged.
- Existing tests: the saver construction changed in seven test files (`save =` became `conceptSaver = PlainCqImportConceptSaver(save = ...)`); their assertions are unchanged.
- New tests: JVM `CqImportConceptSaverTest` (12), instrumented `TypeCqConceptImportSaveTest` (7).
- NOT YET (ফ৪-ক-২): report/screen wording for the concept, the "question is always added" matrix, the golden concept test, Multi instrumented test. CI and instrumented NOT RUN (no Gradle or Kotlin compiler here).

## v0.2.163 (versionCode 168) - fix of the androidTest compile error of step ফ৩ (plan v9)

- 0.2.162: CI run 19 and the instrumented run failed at `compileDebugAndroidTestKotlin`: `ImportConceptRowTest` called `QuestionBankTheme` without `darkTheme` and `textSize`. No instrumented test ran. JVM tests: 941, 0 failed.
- Only that test call changed, plus the version and `AppSourceInfo`. CI and instrumented NOT RUN for this ZIP.

## v0.2.162 (versionCode 167) - concept in folder import, step ফ৩: preview (plan v8)

- Owner reported 0.2.161: CI and instrumented both successful.
- Every preview question (Type, Chapter, Multi) has a concept line: closed it lists the headings, a tap opens text and folder pictures; "কনসেপ্ট নেই" / "কনসেপ্ট ছাড়া যোগ হবে" otherwise. The summary counts dropped concepts.
- Several blocks without a stimulus: the concept is dropped with a warning (no single card for it).
- "যুক্ত করুন" never depends on the concept. NOT SAVED yet (ফ৪); the line says so.
- Tests: new JVM `CqImportConceptPreviewTest` (4), instrumented `ImportConceptRowTest` (3). CI NOT RUN (no Gradle or Kotlin compiler here).

## v0.2.161 (versionCode 166) - concept in folder import, step ফ২: parser, model, picture check (plan v7)

- The JSON question may now carry `"concept"`: a list of `{"heading"}`, `{"text"}` or `{"image"}` parts. New `domain/cqimport/ConceptImportParser.kt`; `ImportQuestion.concept` (default null).
- A concept problem is only ever a WARNING and drops the whole concept; the question is still created. Question pictures block the question as before; concept pictures are checked apart.
- `_images_needed` and the unused-picture check know concept pictures; one concept picture name in two questions is a file warning.
- NOT YET: no preview of the concept (ফ৩) and it is NOT SAVED (ফ৪). No screen code, schema or AI instruction change.
- Tests: new JVM `CqImportConceptParseTest` (8). CI NOT RUN (no Gradle or Kotlin compiler here). CI result of 0.2.160 was not reported when this step was made.

## v0.2.160 (versionCode 165) - fix of the one failed JVM test of step ফ১-খ (plan v6)

- Owner's results for 0.2.159: instrumented successful (471 tests, 0 failures, 0 skipped); CI run 17 failed: 929 JVM tests, 1 failed (`LegacyImportNoticeTest.theMessageNamesWhatLiesThereInBengaliDigits`).
- Cause: a wrong assertion. It expected no ASCII digit anywhere in the message, but the message names the real folder "00. Create QA". The test now requires that exact name and checks for ASCII digits only outside it.
- No behaviour change: the only app-code edits are the version and `AppSourceInfo` (ZIP name, PLAN_TEXT = `Concept_Folder_Import_Plan_v6.txt`; v5 removed from the root).
- CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.159 (versionCode 164) - folder import, step ফ১-খ: message about old files left in "00. Create QA" (plan v5)

- Previous ZIP (ফ১-ক, 0.2.158): owner reported CI and instrumented both successful (run numbers and test counts not given). So step ফ১ is complete with this ZIP.
- New `domain/cqimport/LegacyImportNotice.kt` (pure `java.io.File`): `scan(root)` counts what an old app version left DIRECTLY in `00. Create QA`: `.json` files, picture files (png, jpg, jpeg, webp, gif, bmp) and a folder named "Multi Create" (any letter case). `message(found)` gives the Bengali text: "আগের ফাইল/ফোল্ডার নতুন ফোল্ডারে (Type CQ বা Chapter CQ) সরান। ... পড়ে আছে: ২টি JSON ফাইল, ১২টি ছবি, পুরোনো "Multi Create" ফোল্ডার। এগুলো এখন আর পড়া হয় না। অ্যাপ কিছু সরায় বা মোছে না।" Only the kinds that are present are named; the digits are Bengali.
- Not counted (the person's own things): hidden names (".nomedia"), other files (PDF, txt), other folders, and the two scope folders with everything inside them. A root that is missing or cannot be listed gives no message.
- It only looks: nothing is moved, copied, renamed, written or deleted. The folder names come from `CqScopeSpec` and `MultiImportNames` (not spelled again).
- `CqImportViewModel` and `CqMultiImportViewModel` expose `legacyNotice` (StateFlow<String?>), computed from the PARENT of their scope folder on every folder read, so the message disappears after the person moves the files and refreshes. New `ui/question/LegacyImportNoticeBar.kt` shows it as a slim bar above the page in `CqImportPreviewScreen` (Type and Chapter) and under the folder buttons in `CqMultiImportScreen`, in every page state (also "no JSON" and errors), only when the all-files permission is given. It does not block anything and has no button.
- Behaviour that stays: the old files are still not read (ফ১-ক); the app still only creates empty scope folders.
- Tests: new JVM `LegacyImportNoticeTest` (11: empty root, missing root, scope folders never counted also in another letter case, JSON and pictures counted, old Multi Create found in any letter case, the person's own files and hidden names ignored, Bengali message text and digits, only present kinds named, nothing moved or deleted and the same answer twice, message gone after the files are moved by hand). Gate `scripts/check_import_scope_folders.py` rule 5: the notice code has no delete/rename/copy/move/write/mkdir call, takes folder names from the spec, both view models scan the parent folder, both screens show the bar; checked with a planted `delete()`: the gate fails.
- No schema change (Room stays 4), no backup change, no concept code yet (the concept part starts at step ফ২).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_159_Import_Folders_F1b.zip`, PLAN_TEXT = `Concept_Folder_Import_Plan_v5.txt` (v4 removed from the root). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the five static gates pass.

## v0.2.158 (versionCode 163) - folder import, step ফ১-ক: separate "Type CQ" and "Chapter CQ" folders (plan v4)

- Base: the delivered ZIP `QuestionBank_v0_2_157_Category_Colors.zip` (its code and CHANGELOG still said 0.2.150 / versionCode 155; versionCode 163 is higher than both numbers, so the APK installs over either). Owner's CI and instrumented results for that ZIP were not given.
- Step ফ১ of the plan is split in two. This ZIP is part ক (the folders and their wiring). Part খ (the "old files are still in 00. Create QA" message) comes next. Nothing in the concept feature is started yet.
- `CqScopeSpec.importFolderName`: "Type CQ" / "Chapter CQ" (the only place the names are written).
- `CqImportFolder.folderFor(scope)` = `00. Create QA/<scope folder>`. `DEFAULT_PATH` stays as the parent only. `defaultFolder()` is removed; the `folder` / `base` parameters of `CqImportFolder.load`, `CqMultiImportFolder` (all four functions), `CqImportViewModel` and `CqMultiImportViewModel` have no default any more, so the compiler stops anyone from reading a folder without naming its scope.
- `AppNavHost`: Type single import = Type CQ folder; Multi Create base = Type CQ folder (so "Multi Create" is now `Type CQ/Multi Create/...`); Chapter import = Chapter CQ folder. The app still only makes empty folders (the existing `createIfMissing`); it moves and deletes nothing.
- Behaviour change to expect on the phone: files that were directly in `00. Create QA` (and the old `Multi Create` folder) are no longer read. Move them into `Type CQ` (or `Chapter CQ`) by hand. Part খ will show a message about this.
- Tests: updated `CqImportFolderTest` (path test); new JVM `CqImportScopeFoldersTest` (10: names, paths, one scope never sees the other's file or picture, same file name in both folders, the Multi Create sub-folder is not read as an import folder, Multi Create inside Type CQ, only the asked folder is created, root files untouched and unread). New gate `scripts/check_import_scope_folders.py`, added to the blocking static gates of `android-build.yml`.
- No schema change (Room stays 4), no backup change.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_158_Import_Folders_F1a.zip`, PLAN_TEXT = `Concept_Folder_Import_Plan_v4.txt` (v3 removed from the root). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the static gates were run and pass.


## v0.2.150 (versionCode 155) - concept feature, step C5-খ revised: the Profile concept window shows a whole level at once (plan v27)
- Owner's request on 0.2.149: (1) the filter options must sit in ONE line, left to right, scrollable; (2) nothing has to be chosen first: with Type CQ selected the window shows every Type CQ concept, and each further choice only narrows the list.
- The dropdowns (side, subject, chapter, topic for Type CQ, category) are one horizontally scrolling row of fixed-width fields. Subject, chapter and topic have a first item "সব বিষয় / সব অধ্যায় / সব টপিক" that clears that choice (and the ones below). Chapter stays disabled until a subject is chosen, topic until a chapter is chosen.
- The window no longer waits for a chosen chapter or topic: no subject = the whole side, a subject = that subject, a chapter = that chapter, a topic = that topic. The "choose first" message is gone.
- New `ConceptRepository.observeLevel(subjectId, chapterId, topicId)`: the rows of every topic (Type CQ) or chapter (Chapter CQ) inside the level, in hierarchy order, each with its own card order, so "প্রশ্ন N" is still the number inside its own topic/chapter. Two new queries per scope (`observeLevelOrder`, `observeLevelRows`, one query each for the whole level, both limited to containers that really have a concept); the level is a nullable-parameter filter, not one query per container. Each row carries `subjectId`, `containerId` and `containerTitle` (new optional fields of `ConceptPageCard`), and a small path line ("বিষয় › অধ্যায় › টপিক") shows above the row only in this window. "প্রশ্ন N" opens the full card with the row's own subject and container.
- No schema change (Room stays 4), no backup change. The all-concepts page of one topic/chapter is unchanged.
- Tests: instrumented `ConceptFilterScreenTest` rewritten for the level view (9). Gate rule 16 updated (observeLevel, no required container, one scrolling line, level queries read only their own tables).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_150_Concept_C5b_Profile_Window_Level.zip`, PLAN_TEXT = `Concept_Feature_Plan_v27.txt`. CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the static gates pass.

## v0.2.149 (versionCode 154) - concept feature, step C5-খ: the Profile concept window (plan v26)
- Previous ZIP (C5-ক, 0.2.148): owner reported CI and instrumented both successful (run numbers and test counts not given).
- New row "কনসেপ্ট দেখুন" in Profile > "প্রশ্নপত্র ও ডেটা" (above the two concept-category rows) opens a full-screen window (route `profile/concepts`, bottom bar hidden). Dropdowns: side (Chapter CQ / Type CQ), category (all / without category / the active categories of that side), subject, chapter, and for Type CQ the topic. A dropdown with nothing to offer is a plain field that says why ("আগে বিষয় বাছুন", "কোনো টপিক নেই").
- Below the dropdowns the same rows as the all-concepts page: closed at first, "সব খুলুন / সব বন্ধ করুন" in the ⋮ menu, heading index with scroll, "প্রশ্ন N" opens the full card of its own side (Type: detail of the chosen topic; Chapter: detail of the chosen subject and chapter). `PageList` (and `PageMenu`) in `ConceptPageScreen.kt` became `internal` and take the rows and the open set as parameters, so both screens share one list; the all-concepts page behaves as before.
- Messages: nothing chosen yet (one text per side), no concept in the chosen container, and a separate text when the chosen category has no concept there. Card numbers stay the numbers of the card list whatever the category hides.
- `ConceptFilterViewModel` follows the remembered choice (`ConceptFilterMemory`), reads the lists of the current choice, trims what no longer exists with `ConceptFilterRules.reconcile` (it stores the trimmed choice and so reads again until stable), and follows `observePage` of the chosen container with `applyCategory` in memory. One side = one repository + one hierarchy source + one picture scope; changing the side starts from nothing.
- New: `domain/concept/ConceptFilterSource.kt` (subjects, chapters of a subject, topics of a chapter), `data/repository/ConceptFilterSources.kt` (`TypeCqConceptFilterSource` over `TypeCqHierarchyRepository`; `ChapterCqConceptFilterSource` over `ChapterCqRepository`, no topics), `ui/concept/ConceptFilterViewModel.kt`, `ui/concept/ConceptFilterScreen.kt`. No schema change (Room stays 4), no backup change, no new DAO query.
- Tests: new instrumented `ConceptFilterScreenTest` (9: start state; chapter rows after choosing subject and chapter; Type side needs a topic and never shows a Chapter concept; category choice hides rows but keeps card numbers; empty-category message; empty container; remembered choice and side change starting again; vanished remembered subject dropped; number opens the card with the current filter). `scripts/check_concept_editor_wiring.py` rule 16 (each side reads only its own repository, source and picture scope; reconcile and applyCategory present; route wiring; bottom bar; Profile row), checked with a planted wrong repository: the gate fails.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_149_Concept_C5b_Profile_Window.zip`, PLAN_TEXT = `Concept_Feature_Plan_v26.txt` (v25 removed from the root). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the static gates pass.

## v0.2.148 (versionCode 153) - concept feature, step C5-ক: rules of the Profile concept filter (plan v25)
- Previous ZIP (C4-খ, 0.2.147): owner reported "all fine again" (CI and instrumented; run numbers and test counts not given).
- C5 (the Profile concept window with its filter) is split in two. This ZIP is part ক, rules and memory only: no screen, no Profile row, nothing new to see on the phone. Part খ (the window, the Profile row, the route) follows once this one is green.
- `ConceptFilter` (side: Chapter CQ or Type CQ, subject, chapter, topic, category choice all / without category / one category) with `containerId` = the topic for Type CQ and the chapter for Chapter CQ, null until chosen. Chapter CQ goes subject, chapter; Type CQ goes subject, chapter, topic.
- `ConceptFilterRules`: changing the side starts from nothing (hierarchies and concept categories of the two sides are separate); a different subject clears chapter and topic, a different chapter clears the topic, choosing the same value again changes nothing; the category choice survives a move to another container; a Chapter filter ignores a topic. `applyCategory` keeps the order and the card numbers ("প্রশ্ন N" is not renumbered when rows are hidden); "without category" includes concepts whose category was deleted; a concept of an ARCHIVED category is only in "all" (archived categories are not offered, plan §9). `reconcile` trims a remembered choice from the top down (deleted subject, chapter or topic, a level without its parent, a topic on the Chapter side, a deleted or archived category becomes "all"), returns the same instance when nothing changes and is idempotent.
- `ConceptFilterMemory`: the last choice as a `StateFlow`, atomic `update` (compareAndSet, returns the stored value), `reset`; one instance in `AppContainer` (`conceptFilterMemory`). It lives as long as the app process; nothing is written to the database, a file or a backup.
- No new DAO query: the rows of a chosen topic or chapter come from the existing `observePage`, and the category filter runs on them in memory. No schema change (Room stays 4), no backup change.
- Tests: new JVM `ConceptFilterRulesTest` (30). `scripts/check_concept_editor_wiring.py` rule 15 (the two filter files are pure domain code with no Android, data, UI or question-category type; all rule functions exist; side change starts from the default; `containerId` definition; atomic memory update; exactly one `ConceptFilterMemory` in `AppContainer`). All static gates pass here.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_148_Concept_C5a_Profile_Filter_Rules.zip`, PLAN_TEXT = `Concept_Feature_Plan_v25.txt` (v24 removed from the root). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here).

## v0.2.147 (versionCode 152) - concept feature, step C4-খ: the all-concepts page (plan v24)
- Previous ZIP (C4-ক, 0.2.146): owner reported "all fine" (CI and instrumented green; run numbers and test counts not given).
- New page "সব কনসেপ্ট" for a topic (Type CQ) and a chapter (Chapter CQ), one shared `ConceptPageScreen`; only the repository, the picture scope and the route differ. Opened from a new last option "সব কনসেপ্ট দেখুন" in the ⋮ menu of both question lists (`enabledMenuActions` now has "concepts" in both scopes; the new label is added LAST so every older menu index is unchanged).
- Rows: one per card that has a concept, in card order, every row closed at first. A closed row shows a colour stripe (category colour; grey without a usable category), "প্রশ্ন N", the category name, an arrow and the headings as plain text joined by " • " (no formula is drawn for a closed row). Tapping the row (summary or the category/arrow area) opens or closes it. Tapping "প্রশ্ন N" opens the full card (the existing detail route of the same scope).
- An open row shows its numbered heading index and then its parts (text with formulas, pictures, headings) with the same part view as the concept window. Tapping a heading scrolls the page to exactly that part of that row.
- Top option in the page ⋮ menu: "সব খুলুন" / "সব বন্ধ করুন". Empty page text; spinner; "আবার চেষ্টা করুন" on a read failure.
- Lazy by construction: `ConceptPageList.flatten` turns rows into a flat list (a closed row = 1 header item; an open row = header + one item per part) with stable keys, so only open rows have parts and only visible parts are composed. The page follows `observePage`, so a concept saved elsewhere, a changed category colour or a moved card appears without reading again; rows that vanish are dropped from the open set (`ConceptPageOpen.keepOnly`).
- Route hides the bottom bar (like the concept window). No schema change (Room stays 4), no backup change.
- New files: `domain/concept/ConceptPageList.kt`, `ui/concept/ConceptPageViewModel.kt`, `ui/concept/ConceptPageScreen.kt`. `ConceptPartView` became `internal` to be reused.
- Tests: new JVM `ConceptPageListTest` (8); new instrumented `ConceptPageScreenTest` (9: empty page; closed rows without parts; open/close by tap; top option; number opens the full card without toggling; heading scroll far below; live row after a save; Type page never shows a Chapter concept; Chapter page shows its own rows). `CqScopeSpecTest` and `CardSortAndFilterTest` updated (nine menu options; "concepts" action). `scripts/check_concept_editor_wiring.py` rule 14 (each page route uses only its own scope's repository and pictures, opens its own scope's detail route, hides the bottom bar; list routes pass `onAllConcepts`; menu, view model and screen wiring). The rule was checked against a deliberately wrong repository: the gate goes red.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_147_Concept_C4b_All_Concepts_Page.zip`, PLAN_TEXT = `Concept_Feature_Plan_v24.txt` (v23 removed from the root). CI NOT RUN for this ZIP (no Gradle or Kotlin compiler here); the static gates pass.

## v0.2.146 (versionCode 151) - concept feature, step C4-ক: data of the all-concepts page (plan v23)
- Previous ZIP (C3-ঘ১ and C3-ঘ২, 0.2.144 / 0.2.145): CI green (owner report; run numbers and test counts not given).
- C4 (the all-concepts page) is split in two. This ZIP is part ক, data and rules only: no screen, no menu item, nothing new to see on the phone. Part খ (the page, the "সব কনসেপ্ট দেখুন" menu item, routes) follows once this one is green.
- `ConceptRepository.observePage(containerId)`: every card of a topic (Type CQ) or chapter (Chapter CQ) that has a concept, in card order, with its card number, category name and colour (archived categories keep their colour; a deleted category gives none), headings and parts. Two queries for the whole container (card order, ids only; concepts with category and parts joined), never one per card; re-emits when concepts, categories or the card order change.
- New DAO queries `observeCardOrder` and `observePageRows` in both `TypeCqConceptDao` and `ChapterCqConceptDao` (own tables only). The card order query repeats the card list's rows and order (the Chapter one with the same stimulus filter), so the number equals the "প্রশ্ন N" of the list in its default order. Both queries were run against canonical schema v1_4 in SQLite here.
- Pure rules `ConceptPageRules` (card numbers, rows, a concept without a card is dropped, a card without a concept is not listed) and `ConceptPageOpen` (every row starts closed; toggle, open all, close all, drop rows that are gone).
- No schema change (Room stays 4), no backup change.
- Tests: new JVM `ConceptPageRulesTest` (7); new instrumented `ConceptPageRepositoryTest` (5, both scopes). `scripts/check_concept_editor_wiring.py` rule 13 (each scope's page queries read only their own tables; repository and both stores have the new members), checked with a planted Type table in the Chapter query. All static gates pass here.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_146_Concept_C4a_All_Concepts_Data.zip`, PLAN_TEXT = `Concept_Feature_Plan_v23.txt` (v22 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.145 (versionCode 150) - concept feature, step C3-ঘ২: concept category management (plan v22)
- One page per scope (add, edit, order, archive, restore, delete), from Profile and the editor. No schema change. Not compiled here.

## v0.2.144 (versionCode 149) - concept feature, step C3-ঘ১: category picker in the concept editor (plan v21)
- Choose one category or none; make a new one (name and one of 12 colours). No schema change. Not compiled here.

## v0.2.143 (versionCode 148) - concept feature, step C3-গ-খ২: picture screen of the concept editor (plan v20)
- Picture buttons pick a file; the picture box reuses the solution editor's thumbnail (Full: replace, export, edit, preview).
- Editor preview and concept window show the real pictures; busy and error messages; save waits for an import.
- A stored picture that a save leaves out is now cleaned up (only if nothing else uses it).
- No schema or backup change. Not compiled here.

## v0.2.142 (versionCode 147) - concept feature, step C3-গ-খ১: picture logic of the concept editor (plan v19)
- Previous ZIP (C3-গ-ক, 0.2.141): CI and instrumented run both green (owner report; run number and test counts not given).
- C3-গ-খ (pictures in the editor screen) is split in two. This ZIP is part গ-খ১, logic only: no screen change, the picture buttons stay grey. Part গ-খ২ (picker button, real pictures in the boxes and the preview, replace) follows once this one is green.
- `ConceptEditorState.replaceImage(key, imageId)`: a picture box keeps its place but becomes a new part when saved; same picture, a non-picture box or an unknown key change nothing.
- `ConceptEditorViewModel`: new `importing` / `imageError`, `addPicture(uri)` and `replacePicture(key, uri)` (constructor parameters `importImage` and `dropImage`, default none, so old callers are unchanged). One import at a time; none while saving or finished. A failed import shows "ছবি যোগ করা যায়নি: <reason>" and changes nothing; the next change clears it.
- Session pictures the editor no longer holds (box removed, replaced, discarded, left out by a save, box gone while importing) go to `dropImage` (ImagePipeline.deleteImage); the image reference check from 0.2.141 still refuses any picture a saved concept or a draft uses. Adding a picture to the editor and to the session list is one step under `imageLock`, and the cleanup reads the editor under the same lock, so a fresh picture cannot be deleted by a concurrent cleanup. Cleanup runs after each draft write, after a successful save (kept pictures excepted) and after a discard.
- `AppNavHost`: each editor route gives its ViewModel `importImage` / `dropImage` of its OWN scope only (Type: `ImageScope.TYPE_CQ`, Chapter: `ImageScope.CHAPTER_CQ`).
- No schema change (Room stays 4), no backup change.
- Tests: `ConceptEditorStateTest` +3 (JVM); new instrumented `ConceptEditorPictureTest` (7 tests, both scopes; import and delete are fakes). `scripts/check_concept_editor_wiring.py` rule 10 (importer and dropper present and of the route's own scope; `imageLock` / `dropSessionImages` in the ViewModel), checked with a planted scope mix-up. All static gates pass here.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_142_Concept_C3g_B1_Picture_Logic.zip`, PLAN_TEXT = `Concept_Feature_Plan_v19.txt` (v18 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.141 (versionCode 146) - concept feature, step C3-গ-ক: picture safety of concept drafts (plan v18)
- Previous ZIP (C3-খ, 0.2.140): CI and instrumented run both green (owner report; run number and test counts not given).
- C3-গ (pictures in the concept editor) is split in two. This ZIP is part গ-ক, bookkeeping only; no screen changes. Part গ-খ (add / show / replace / remove pictures) follows after this one is green.
- `ImageReferenceResolver` now also counts the pictures of unsaved concept-editor drafts (keys `draft:<scope>:concept:`, same scope only, unreadable drafts hold nothing), so `ImagePipeline.deleteImage` / `deleteIfUnreferenced` never delete a picture a draft still holds. New `CqScopeSpec.conceptDraftPrefix()` (`conceptDraftKey` builds on it; key shape unchanged).
- `AppContainer`: both concept draft stores get `releaseDraftImages` (`conceptDraftImageRelease`): a picture that a draft lets go of (replaced, draft discarded, draft of a card that is gone) is passed to `imagePipeline.deleteImage`, which still refuses while anything else uses it.
- `TypeCqQuestionDao.deleteGroup` and `deleteQuestionGroups` remove the concept draft of the deleted card(s) in the same transaction (`s-<stimulusId>` / `q-<questionId>`; a stimulus card in a bulk delete only when the stimulus is really gone). Chapter CQ and subject deletes already did this.
- Known limit: a card delete leaves the picture files / rows of its concept draft unused (no data loss), as for solution and stimulus pictures.
- No schema change (Room stays 4), no backup change.
- Tests: new instrumented `ConceptDraftImageSafetyTest` (8 tests, both scopes). `scripts/check_concept_editor_wiring.py` rule 9 (resolver counts concept drafts, both stores wired to the right scope, Type DAO deletes remove s- and q- drafts); checked with planted mistakes. All static gates pass here.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_141_Concept_C3g_A_Draft_Picture_Safety.zip`, PLAN_TEXT = `Concept_Feature_Plan_v18.txt` (v17 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.140 (versionCode 145) - fix 3 flaky instrumented tests of the concept editor screen (plan v17)
- CI run #214 (0.2.139): CI green (848 JVM tests, androidTest compiles). Instrumented: 423 tests, 3 failed, all in `ConceptEditorScreenTest` (`theTopRightHeadingButtonAddsAHeadingBoxToo`, `leavingWithoutChangesGoesBackWithoutAsking`, `aStoredConceptOpensFilledAndEditingKeepsItsPartIds`), each timing out in `show()` waiting for a text box; the other 10 tests of the class passed through the same `show()`.
- Likely cause (a guess: the log had no reason): the test ViewModel ran on `Dispatchers.Default`, so its Compose state was written from another thread, racing the first draw. The app's ViewModel runs on `viewModelScope` (Main).
- Test-only fix: `ConceptEditorScreenTest` gives the ViewModel a `Dispatchers.Main.immediate` scope (like the app) and, on a timeout, reports `load state` and `saveError`. Main code unchanged.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_140_Concept_C3b_Editor_Screen_Test_Fix.zip`, PLAN_TEXT = `Concept_Feature_Plan_v17.txt`. CI NOT RUN for this ZIP.

## v0.2.139 (versionCode 144) - fix the CI failure of 0.2.138 (plan v16)
- CI run #213 and the instrumented run of 0.2.138 both failed on ONE compile error: `ConceptEditorScreenTest.kt:9` imported `androidx.compose.ui.test.onAllNodes`, which does not exist (it is a method of the compose rule). The import line is removed; the uses are all `composeRule.onAllNodes(...)`. JVM tests of that run: 848 tests, 0 failed; debug APK and release assemble succeeded.
- `scripts/check_concept_editor_wiring.py` now also fails on `import androidx.compose.ui.test.onAllNodes` / `onNode` in androidTest (checked with a planted import).
- Main code unchanged. `AppSourceInfo`: ZIP `QuestionBank_v0_2_139_Concept_C3b_Editor_Screen_Fix.zip`, PLAN_TEXT = `Concept_Feature_Plan_v16.txt`. CI NOT RUN for this ZIP.

## v0.2.138 (versionCode 143) - concept feature, step C3-খ reviewed; CI gate and test counts (plan v15)
- The v0.2.137 ZIP (C3-খ) was compared file by file with v0.2.136 and its new code was read line by line against plan v14 (§1.4, C3-খ). No compile or logic error was found, so the app's Kotlin code is unchanged.
- New static gate `scripts/check_concept_editor_wiring.py`, run in the "Static source gates" step of both workflows: the Type CQ editor route may only get Type CQ repositories (and the Chapter route only Chapter ones), both editor routes hide the bottom bar, both concept windows open the editor and read again after a save, and the editor screen asks before leaving with unsaved changes, writes the draft on `ON_STOP` and never pops by itself. Checked with a planted scope mix-up: the gate fails on it.
- New `scripts/summarize_test_results.py` and a non-blocking step in both workflows: prints how many JVM / instrumented tests ran, failed or were skipped and appends it to `build-report/test-summary.txt` (uploaded with the report), so a green run can be recorded with real numbers.
- `android-build.yml`: `timeout-minutes: 60` on the job. Everything else in both workflows is unchanged.
- Open design question (plan §0ঝ): the top and bottom heading buttons both add the heading at the end; owner to say whether the top one should add at the start.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_138_Concept_C3b_Editor_Screen_Reviewed.zip`, PLAN_TEXT = `Concept_Feature_Plan_v15.txt` (v14 removed from the root). CI NOT RUN for this ZIP (no Gradle here); the three older static gates and the new one pass here.

## v0.2.137 (versionCode 142) - concept feature, step C3-খ: the concept editor screen (plan v14)
- Previous ZIP (C3-ক): CI and instrumented run both green (owner report; run number and test counts not given).
- New `ConceptEditorScreen` (ui/concept), reached from the concept window's "যোগ করুন" / "এডিট" (both now enabled) through new routes `type_cq/topics/{topicId}/questions/concept/{groupKey}/edit` and `chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concept/{groupKey}/edit`; the bottom bar is hidden there. Each route gives the editor only its own scope's `ConceptRepository` and `ConceptDraftRepository` (`container.typeCqConcepts` / `typeCqConceptDrafts`, `chapterCqConcepts` / `chapterCqConceptDrafts`), with `container.appScope` as the draft scope.
- Screen: top bar (close, "অসংরক্ষিত" badge, round save button; no undo/redo, the concept editor has no history), Minimum / Full Editor tabs (88 dp / 112 dp body boxes, 56 dp heading boxes), Σ formula bar in Full for body text only, the eye (a preview card of exactly what a save would store), heading button (top right, left of the eye and the picture button, and again in the bottom row), add-body-box "+" in the bottom row, a corner "x" per box when there is more than one box (a picture box can always be removed), labels "হেডিং N" / "লেখা N" counted per kind, scroll-to-end when a box is added.
- Leaving: with unsaved changes the close button and the system back ask "পরিবর্তন সংরক্ষিত হয়নি" (discard = changes and draft thrown away; keep editing); without changes it just goes back. A save in progress is not interrupted. The last typing is written to the draft whenever the screen stops (`ON_STOP`).
- Notices: "আগের অসংরক্ষিত লেখা ফিরিয়ে আনা হয়েছে।" for a restored draft; a warning that stays while typing when the concept was changed elsewhere after the draft began. Failed saves show the Bengali message of the ViewModel; a missing card shows "কার্ডটি আর নেই…".
- After a save the editor leaves a saved-state flag on the window (`ConceptNavHelpers.kt`); the window then calls the new `ConceptWindowViewModel.refresh()`, which reads again WITHOUT a spinner (scroll place stays; a failed read keeps the old picture). `load()` (with spinner) is unchanged.
- Shared editor pieces touched: new `EdIcon.HEADING` (an "H" drawn on the canvas); `EditorTopBar` got `showHistory: Boolean = true` (all old callers unchanged). `EditorMode` of the editor state (domain.editor) is converted to the tabs' `ui.question.EditorMode` by `ConceptEditorUiRules`.
- Not yet: picture buttons are grey and a picture box (none can be made yet) shows a placeholder that can be removed (C3-গ); the category is shown but cannot be changed or created here (C3-ঘ); no "delete only the concept" button (no plan item; owner to say if wanted).
- No schema change (Room stays 4), no backup change.
- Tests: new JVM `ConceptEditorUiRulesTest`; new instrumented `ConceptEditorScreenTest` (type and save, heading buttons, leave with and without changes, discard, eye, Full-mode formula bar, corner cross, grey picture buttons, stored concept opens filled and keeps part ids, restored draft notice, empty-save message, Chapter scope isolation, missing card); `ConceptWindowScreenTest` updated (add / edit now enabled, callbacks, `refresh()`).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_137_Concept_C3b_Editor_Screen.zip`, PLAN_TEXT = `Concept_Feature_Plan_v14.txt` (v13 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.136 (versionCode 141) - concept feature, step C3-ক: concept editor core, no screen yet (plan v13)
- Previous ZIP (C2): CI and instrumented run both green (owner report; run number and test counts not given). The phone check of card scrolling was not reported yet.
- C3 (concept editor) is split in four parts. This is the first: the editor's logic, draft and ViewModel. Nothing new is visible in the app.
- New pure `ConceptEditorState` (boxes, heading / body / picture, add, edit, remove, category, mode, "unsaved changes" = differs from what is stored; blank boxes never count) and `ConceptEditorDraft` + `ConceptEditorDraftCodec` (versioned JSON, unreadable draft = ignored).
- New `ConceptDraftRepository` per scope (`ConceptDraftRepositoryImpl`, container.typeCqConceptDrafts / chapterCqConceptDrafts): stored in app_metadata under `draft:<scope>:concept:<groupKey>` (never under `...:editor:...`); a late write for a deleted card is removed again.
- New `ConceptEditorViewModel`: opens from the stored concept or from a draft; archived category stays shown as chosen but is not offered; a draft category that is gone is dropped; typing is written to the draft after a short pause (an edit typed back to the stored text removes the draft); save through `ConceptRepository.save` (kept boxes keep their part ids), draft removed after a save; discard removes the draft; messages in Bengali for every failed save.
- `ConceptRepository.cardExists(groupKey)` added (used by the draft store).
- Not yet (later parts): the screen and hooking the window's "যোগ করুন"/"এডিট" buttons (C3-খ); pictures, incl. counting concept-draft pictures in `ImageReferenceResolver` and clearing concept drafts when a single Type CQ card is deleted (C3-গ); category dropdown, "＋ নতুন ক্যাটাগরি" and the category management page (C3-ঘ).
- No schema change (Room stays 4), no backup change.
- Tests: new JVM `ConceptEditorStateTest`; new instrumented `ConceptEditorTest` (draft codec, draft store per scope and card, new concept typed / drafted / saved, reopening from a draft, discard, stored concept edited with kept part ids, empty save message, archived category, missing card), both scopes.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_136_Concept_C3a_Editor_Core.zip`, PLAN_TEXT = `Concept_Feature_Plan_v13.txt` (v12 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.135 (versionCode 140) - concept feature, step C2: card button and concept window (plan v12)
- Previous ZIP (C1-গ): CI NOT RUN when it was delivered; this step builds on it. If its CI/instrumented run is not green yet, fix that first.
- Every saved question card now has a "কনসেপ্ট" button in the bottom-right corner (`ConceptButton`): grey without a concept; the category colour with one (black text on yellow and olive, white on the other ten); grey with a small filled dot for a concept without a category. A colour outside the 12-colour palette reads as grey.
- Tapping it opens the concept window (`ConceptWindowScreen`, full screen, bottom bar hidden): empty state "এই কার্ডে এখনো কনসেপ্ট নেই।", or the concept preview (text and formulas through `RichLatexText`), the category name with its colour dot, and - when the concept has headings - a heading index; tapping a heading scrolls to that place. Picture parts show a placeholder until step C3. "যোগ করুন" / "এডিট" and "JSON পেস্ট করে কনসেপ্ট যোগ — শীঘ্রই" are grey and do nothing yet (editor: C3, JSON: C6).
- One window for both scopes: new routes `type_cq/topics/{topicId}/questions/concept/{groupKey}` and `chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concept/{groupKey}`; each reads only its own scope's repository (`container.typeCqConcepts` / `container.chapterCqConcepts`).
- Card list cost: the button colours of all cards of a topic / chapter come from ONE query (`QuestionListViewModel.conceptBadges` <- `ConceptRepository.observeBadges`); a card does no query of its own. A failed read leaves the buttons grey. Import preview screens pass no `onConcept`, so they show no button.
- No schema change (Room stays 4), no backup change.
- Tests: new JVM `ConceptViewTest` (heading index, button state, palette colour parsing, text colour); new instrumented `ConceptWindowScreenTest` (empty window, concept + category, heading index scroll, Type concept not visible in the Chapter window of the same card key, button states and tap).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_135_Concept_C2_Button_Window.zip`, PLAN_TEXT = `Concept_Feature_Plan_v12.txt` (v11 removed from the root). CI NOT RUN for this ZIP (no Gradle here).

## v0.2.134 (versionCode 139) - concept feature, step C1-গ: copy / cut carry the concept, backup-restore test (plan v11)
- Previous ZIP: CI and instrumented run both green (owner report).
- Card copy (duplicate, paste, cut) now copies the card's concept in the SAME Room transaction as the card, in both scopes: `TypeCqQuestionDao.insertGroup` and `ChapterCqDataDao.saveChapterGroup` take an optional `NewConceptCopy`. The copy gets a new concept id and new part ids, the same category and the same picture rows (no picture file is duplicated). If the concept write fails, the whole copy is rolled back (no card without its concept).
- Cut = copy + delete of the old card (unchanged flow); the old concept goes with the old card by ON DELETE CASCADE, the pictures stay because the new concept still uses them.
- A category archived after the concept was made stays on the copy.
- No schema change (Room stays 4). Plain `saveGroup` (editor, import) is unchanged: `conceptCopy` defaults to null.
- Tests: new instrumented `ConceptCopyTest` (both scopes: duplicate of a stimulus card and of a stand-alone question, paste into another topic/chapter, no-concept card, cut, archived category, rollback when the concept write is blocked by a test trigger) and `BackupRestoreConceptTest` (concepts, parts with picture, active and archived categories, badges, integrity and foreign-key check after restore; empty backup restores to empty concept tables).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_134_Concept_C1c_Copy_Backup.zip`, PLAN_TEXT = `Concept_Feature_Plan_v11.txt`. CI NOT RUN for this ZIP (no Gradle here).

## v0.2.133 (versionCode 138) - concept feature, step C1-খ: repository, picture counting, delete paths (plan v10)
- Previous ZIP: CI run #207 green (821 JVM, 377 instrumented).
- New `ConceptRepository` (one instance per scope): load / save / delete a card's concept; category add, rename, recolour, reorder, archive, delete; badges of a topic or chapter in one query. No screen uses it yet.
- Picture usage count now includes concept parts (`MediaDataDao`), so a picture used by a concept is never removed.
- Subject delete (both scopes) and Chapter CQ card / empty-chapter delete collect concept pictures and remove concept drafts. Concepts and parts themselves go by ON DELETE CASCADE.
- No schema change (Room stays 4). Tests: new JVM `ConceptRulesTest`; new instrumented `ConceptRepositoryTest`, `ConceptDeleteCascadeTest`.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_133_Concept_C1b_Repository.zip`, PLAN_TEXT = `Concept_Feature_Plan_v10.txt`. CI NOT RUN (no Gradle here); changed queries were run on SQLite.

## v0.2.132 (versionCode 137) - second CI result, same test fixed properly (plan v8)
- CI of the previous ZIP: identical to the first run - gates, compile (main, androidTest, release) OK, 820 of 821 JVM tests, instrumented 377 of 377 OK; only `ConceptSchemaTest.checkEmulationTriggersEnforceConceptRulesWithoutInlineChecks` failed again (now at line 147).
- Cause of the miss: the `PRAGMA foreign_keys = OFF` was placed BEFORE the canonical schema script, whose line 2 is `PRAGMA foreign_keys = ON`, so foreign keys were on again. The pragma now runs after the schema and the canonical objects are loaded. Reproduced with the real `QuestionBank_SQLite_Schema_v1_4.sql` (OFF before: fails; OFF after: passes).
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_132_Concept_C1a_Data_CI_Fix3.zip`, PLAN_TEXT = `Concept_Feature_Plan_v8.txt`. CI NOT RUN for this ZIP.

## v0.2.132 (versionCode 137) - first CI result, one test fixed (plan v7)
- CI result for the previous ZIP: static gates pass; Kotlin compile OK (main, unit tests, androidTest, release); 820 of 821 JVM tests pass; instrumented run 377 of 377 pass (incl. `RoomMigration3To4Test`, `ConceptDaoTest`, backup tests); `RoomSchemaParityTest` passes with the generated `4.json`.
- The one failure was a wrong test, not wrong data code: `ConceptSchemaTest.checkEmulationTriggersEnforceConceptRulesWithoutInlineChecks` inserts sample concepts without parent cards while the sqlite-jdbc connection enforces foreign keys by default. The test now runs `PRAGMA foreign_keys = OFF` first (its own comment already assumed it).
- `app/schemas/.../4.json` (generated by CI, Room version 4, 43 entities) is now committed in this ZIP.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_132_Concept_C1a_Data_CI_Fix2.zip`, PLAN_TEXT = `Concept_Feature_Plan_v7.txt`. CI NOT RUN for this ZIP.

## v0.2.132 (versionCode 137) - CI static-gate fix (plan v6)
- The first CI run of C1-ক would have stopped before compiling: `scripts/check_chapter_cq_data_integrity.py` (a blocking gate in both workflows) hard-coded Room `version = 3` and only accepted a plan file named `Chapter_CQ_Like_Type_CQ_Plan_v3_N.txt`. It now expects `version = 4` and also accepts `Concept_Feature_Plan_vN.txt`. Workflow files unchanged; all three gates in `scripts/` now exit 0.
- Stale comments corrected (`CanonicalDatabaseObjects`: v1.4, 43 tables, 58 triggers; `ScaleBenchmarkTest`; `BackupFutureAndCorruptRejectedTest`). No behaviour change, no app version change.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_132_Concept_C1a_Data_CI_Fix.zip`, PLAN_TEXT = `Concept_Feature_Plan_v6.txt` (v5 removed from the root). CI NOT RUN. Reminder: the gate's `version = 4` line must be bumped whenever the Room schema version changes again.

## v0.2.132 (versionCode 137) - concept feature, step C1-ক: data tables (plan v5)
- First third of plan step C1 (data, categories, copy/cut/delete rules). No screen changes; the app looks and works as v0.2.131.
- Room schema 3 -> 4: six new tables, three per scope (`type_cq_` and `chapter_cq_`): `*_concept_categories` (name, colour, order, archived; separate from the question categories, no shared row or foreign key), `*_concepts` (one per card: `stimulus_id` or `question_id`, ON DELETE CASCADE; `category_id` ON DELETE SET NULL), `*_concept_parts` (TEXT / HEADING / IMAGE, ordered; image RESTRICT). No seed categories.
- `MIGRATION_3_4` (CREATE only, old rows untouched) with its DDL in `ConceptSchema.kt`; registered in `QuestionBankDatabase.create`. Canonical SQL `database/QuestionBank_SQLite_Schema_v1_4.sql` and `database/migrations/3_to_4_concepts.sql`.
- `CheckEmulationTriggers`: 12 new triggers (one-card rule, part kinds, `is_archived`). Total triggers 17 + 58 = 75.
- New entities (6) and `TypeCqConceptDao` / `ChapterCqConceptDao` (category CRUD, archive, concept by stimulus / question, ordered parts, replace parts). Repository, image counting, delete order, copy/cut and drafts come in C1-খ and C1-গ.
- Backup/restore kept working with schema 4 (small change pulled forward from C1-গ): version 4 accepted, versions 1-3 migrated through `MIGRATION_1_2`, `2_3`, `3_4`; version 5+ still rejected as "future".
- Tests: `RoomSchemaParityTest` and `CanonicalSqlContractTest` now use schema 4 / canonical v1_4 (43 tables, 56 CHECK, 75 triggers); new JVM `ConceptSchemaTest`; new instrumented `RoomMigration3To4Test` and `ConceptDaoTest`; `RoomMigration1To2/1To3/2To3`, `BackupLegacyMigration*`, `BackupFutureAndCorruptRejectedTest`, `RoomRuntimeTest` updated for version 4.
- `schemas/4.json` is NOT in this ZIP: Room writes it during the build (README: never write an identity hash by hand). Commit the CI-generated file afterwards.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_132_Concept_C1a_Data.zip`, PLAN_TEXT = `Concept_Feature_Plan_v5.txt`. CI NOT RUN (no Gradle here); the SQL was run on SQLite (see plan v5 §0).

## v0.2.131 (versionCode 136) - cheaper card composition (plan v3.54)
- Report: even with formula bitmaps cached, scrolling again (and fast scrolling more) shakes. So the cost is putting the cards on the screen, not drawing formulas.
- Cause found by reading (not profiled): on a line with a formula every word is its own `Text`, and each time a card came back on screen the text was split again (`tokenizeLatexText`, `buildRenderRuns`, `splitProseForFlow`), with the `Regex` objects rebuilt on every call.
- New `LatexTextCache` (LruCache): text -> render runs (1500) and line -> word pieces (3000), used by `RichLatexText` and `InlineLatexRun`. The three regexes are built once. `asImageBitmap()` of a formula is remembered. Layout and look unchanged.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_131_Card_Compose_Cost.zip`, PLAN_TEXT = v3_54. CI NOT RUN. If shaking remains: fewer `Text` nodes per line, and `horizontalScroll` only on wide formulas.

## v0.2.130 (versionCode 135) - gentler formula prefetch (plan v3.53)
- v0.2.129 passed CI and instrumented tests; card jumping is almost gone. Report: scrolling sometimes feels stuck. Likely cause (not profiled): formulas are drawn on the main thread, so a prefetch that starts in the pause between two swipes can block the next scroll.
- Prefetch now starts only after the list has been still for 400 ms, and pauses before each formula while the list is moving.
- Look-ahead 10 -> 5 cards; gap between two drawings 16 -> 48 ms; splitting card text into formulas runs on `Dispatchers.Default`.
- `AppSourceInfo`: ZIP `QuestionBank_v0_2_130_Formula_Prefetch_Gentler.zip`, PLAN_TEXT = v3_53. CI NOT RUN. If the stutter stays, the cause is not the prefetch (look at `QbPerf` `formula_render` times of visible cards).

## v0.2.129 (versionCode 134) - question-card jump fix (plan v3.52)
- Formula sizes are now kept in the app's private folder (`filesDir/formula_sizes_v1.bin`, sizes only, no pictures). A card's first frame after an app restart already reserves the exact formula height, so the text below no longer moves when the formula is drawn.
- The size key no longer contains the colour, so switching light/dark keeps every known size.
- New `FormulaPrefetch.kt`: while the list is still, the formulas of the next 10 cards are drawn in the background into the bitmap cache. A started drawing is never cancelled halfway.
- `CqCardList` keeps `page` in `remember`, so the prefetch is not restarted on every recomposition.
- New JVM test `FormulaPrefetchTest`. Room schema unchanged (3). `AppSourceInfo`: ZIP `QuestionBank_v0_2_129_Formula_No_Jump.zip`, PLAN_TEXT = v3_52. CI NOT RUN (no Gradle here); a first-ever formula scrolled to faster than the prefetch can still shift once.

## Plan v3.51 (P6b)
- Removed 11 unused ChapterCqRepository members and DAO queries paperUsagesForQuestion/chapterBelongsToSubject (no callers). Room schema unchanged. PLAN_TEXT = v3_51. CI NOT RUN.

## Plan v3.50 (P6)
- Removed legacy Chapter CQ workspace (ChapterCqWorkspaceScreen, ChapterCqQuestionGroupCard, ChapterCqQuestionDetailDialog) and CHAPTER_CQ_LEGACY_QUESTIONS route. Nothing navigated to it. PLAN_TEXT = v3_50. CI NOT RUN.

## Plan v3.49 (P5c T5-2)
- New instrumented ChapterCqListScreenSmokeTest: shared QuestionListScreen in Chapter scope shows own cards/breadcrumb only. PLAN_TEXT = v3_49. CI NOT RUN.

## Plan v3.48 (P5c rest)
- G23: Chapter updateGroup now names why a refused edit was refused (missing stimulus/solution image, missing chapter), like Type CQ. Read-only checks after the refusal; nothing written.
- G24: closed by reading. Chapter has one canonical edit-draft key (legacy edit-draft calls are no-ops), removed in the save transaction.
- New instrumented ChapterCqUpdateRefusalTest. PLAN_TEXT = v3_48. CI NOT RUN.

## Plan v3.47 (P5c part)
* Chapter card edit now reports an unknown board by code. Added T9-4 and 1200/5000-card load timing tests. Version unchanged.

## P5b — backup, migration, editor save, cascade and legacy-refresh tests (plan v3.46)
* No app behaviour change. Only tests, plan and `AppSourceInfo.PLAN_TEXT` (now `Chapter_CQ_Like_Type_CQ_Plan_v3_46.txt`). App version unchanged (0.2.128 / 133, Room schema 3).
* T7-1 `RoomMigration2To3Test`: real 2 -> 3 migration from schema 2.json, old Type and Chapter rows kept, new `chapter_cq_stimulus_category_links` table + index, FK cascade/RESTRICT, Room validation.
* T7-2 `BackupFutureAndCorruptRejectedTest`: through the real `BackupService.prepareRestore`: v4, v99, v0, random bytes, text, empty, truncated and page-damaged files are rejected, SHA-256 of the picked file unchanged; a valid v3 backup is still accepted (guard against "everything rejected").
* T7-3 `BackupLegacyMigrationChapterDataTest`: v1 and v2 backups full of Chapter data (subject, chapter, category, stimulus, questions, links, image, solution part) keep every row and the restore-preview counts after migration; the migrated copy opens in Room, the store reads it, and a card saved after the restore is searchable.
* T8-2..T8-4 `ChapterCqEditorSaveTest`: draft deleted in the same transaction on a real save/edit, kept on empty / invalid / refused / failed saves (forced in-transaction failure by trigger rolls everything back); updateGroup adds a label, removes a question, keeps ids, refuses deleting all or a foreign question; 16 broken group keys read as "not found" without a crash.
* T10-1..T10-3 `ChapterCqSubjectCascadeTest`: subject cascade removes exactly its own rows (incl. full-text rows and drafts), keeps the other subject, Type CQ and paper items (source id NULL, snapshot kept), journals pictures; 120 of 125 subjects in one call; a stale id in a 61-subject selection deletes nothing; legacy-path save / edit / add / delete refreshes the new list flow.
* Sources only. NOT RUN here (no Gradle/SDK/network). Still open in P5: P5c (updateGroup comparison, 1200/5000-card performance), T5-2 and T9-4. P3, P4, P5a, P5b all wait for a CI run.

## P5a — parity list and missing tests (plan v3.45)
* New plan section 39.9: the Type-vs-Chapter parity list (read from `AppNavHost`, `CqScopeSpec` and the shared screens). One real mismatch found and fixed: `CqScopeSpec.CHAPTER.showQuestionTypeSelector` was a stale `false` (the shared filter sheet already shows the selector for Chapter since P2b); now `true`, `CqScopeSpecTest` changed. Visible behaviour is unchanged.
* New tests: `ChapterCqSearchTest` T6-1..T6-6 (hashtag, AND + prefix, hashtag-only and mixed, stimulus match, board/year filter + search, same word in two chapters) and NoTerms; `ChapterCqDraftCodecSafetyTest` T8-1 (old/wrong/broken draft JSON decodes to null; draft round trip). Both instrumented (org.json is a stub on the JVM classpath). NOT RUN here (no Gradle).
* Still open in P5: P5b (T7-1..3, T8-2..4, T10-1..3) and P5c (updateGroup line comparison, 1200/5000-card performance). P3 and P4 still wait for their CI run. App version unchanged. Plan is `Chapter_CQ_Like_Type_CQ_Plan_v3_45.txt`.

## P4 — folder import into a Chapter (plan v3.44)
* `CqScopeSpec.CHAPTER.enabledMenuActions` gets `folder_import`: Chapter and Type now have the same ⋮ menu set. The Chapter list opens the new routes `CHAPTER_CQ_IMPORT` / `CHAPTER_CQ_IMPORT_EDIT`.
* Same `CqImportViewModel`, `CqImportPreviewScreen`, `QuestionEditorScreen` as Type. The Chapter route passes every Chapter value: `ChapterCqQuestionRepositoryAdapter`, `chapterId`, `ImageScope.CHAPTER_CQ` (folder pictures), `CqScopeSpec.CHAPTER`, Chapter categories/question types, `addChapterCategory`, wording "অধ্যায়".
* `CqImportPreviewScreen`: `imageScope` is now required (no default); new `containerLabel`/`containerLocative`/`destinationName`. Chapter shows "গন্তব্য অধ্যায়: <name>". The Type route passes `TYPE_CQ` explicitly and has no destination line.
* `CqImportSaver` / `CqImportViewModel`: `containerMissingText` (default = Type's text). `DuplicateKind.messageIn(locative)` for the duplicate warning; `message` is unchanged for Type.
* AI Instruction and Sample JSON checked: no app-level "topic" wording, so unchanged.
* New tests: `ChapterCqImportSaveTest` T11-1..T11-6 (instrumented), three cases in `CqImportSaverTest`, changed `CqScopeSpecTest` (JVM). NOT RUN here (no Gradle). P3 is also still waiting for its CI run. Plan is `Chapter_CQ_Like_Type_CQ_Plan_v3_44.txt`.

## P3 — copy, cut, paste, duplicate in the Chapter list (plan v3.43)
* CI run #190 recorded: unit 808/808, instrumented 306/306 → P2b closed in code.
* `CqScopeSpec.CHAPTER.enabledMenuActions` now has duplicate, copy, cut, paste; behaviour is the shared `QuestionListViewModel.pasteCards` (same as Type). `CqListProfile.cutSourceKept` gives Chapter a correct cut-failure message.
* New tests T9-1..T9-6 (instrumented) and `cutMessageTailIsCorrectPerScope` (JVM). NOT RUN here (no Gradle).

## P2b — Chapter list uses the shared Type list (plan v3.42)
* CI run #189 recorded: unit 805/805, instrumented 300/300 → P1 and P2a closed in code (Type phone check still owed by the owner).
* `AppNavHost`: Chapter questions route now opens `QuestionListScreen`/`QuestionListViewModel` (scope CHAPTER, `ChapterCqQuestionRepositoryAdapter`, `ChapterCqHierarchySource` crumbs). `ChapterCqQuestionListScreen`/`ViewModel` deleted.
* New `CqListProfile` (TYPE = today's behaviour; CHAPTER = "অধ্যায়" wording + K1 clipboard cleanup on delete, K2 stale clipboard pruning, K3 background search/sort, K4 correct delete-failure text).
* G9 selected counter = all lists (like Type). G10 Chapter editor/edit hand saved-count/edited messages to the list entry by route. G11 breadcrumb: subject → subject list. S2 "open detail" removed from the Chapter card menu.
* Visible changes to check on the phone: filter sheet now shows the question-type selector for Chapter; ⋮ menu is Type's (copy/cut/paste/folder greyed until P3/P4).
* New tests: `CqListProfileTest` (JVM), `QuestionListViewModelChapterScopeTest` (instrumented). NOT RUN here (no Gradle). Plan is `Chapter_CQ_Like_Type_CQ_Plan_v3_44.txt`.

## Plan step P2a (part 2) — list ViewModel takes a breadcrumb flow

* `QuestionListViewModel` no longer takes `TypeCqHierarchyRepository`; it takes `crumbsFlow` and exposes `crumbs`. The screen reads the breadcrumb labels and the current container id from it. Type passes `TypeCqHierarchySource`.
* New instrumented Type regression test `QuestionListViewModelScopeTest` (breadcrumb, copy-paste, cut-paste, wrong-scope clipboard refused). Not run here. Plan is `Chapter_CQ_Like_Type_CQ_Plan_v3_44.txt`.

## Plan step P2a (part 1) — shared list made scope-aware; Type behaviour unchanged

* `CqScopeSpec.TYPE` gains `duplicate`; `QuestionListScreen` takes `scopeSpec` (default TYPE) and honours `enabledMenuActions` (closed action = null callback). Type keeps every action.
* `imageScope` is now required on `QuestionCard`, `CqCardList`, `ListBody`, `SearchBody`; the two import preview screens pass `TYPE_CQ` explicitly (G13).
* `CardClipboard.Entry` lost its two-argument constructor; the list screen and `QuestionListViewModel.pasteCards` use `scopeSpec.scopeId` instead of the literal `"type_cq"` (G14).
* New `CqLegacyEntityBridge` replaces four hand-written conversions in `AppNavHost` (G16); tests `CqLegacyEntityBridgeTest` (T2-1) and a full-menu assertion for TYPE in `CqScopeSpecTest`.
* Not done yet in P2a: hierarchy -> crumbs parameter on `QuestionListViewModel`, Type regression tests. P1 and P2a are unverified: Gradle/tests NOT RUN here. Plan is now `Chapter_CQ_Like_Type_CQ_Plan_v3_40.txt`.

## Plan step P1 — rating rounding, question-type names, activity log (Chapter CQ only; version unchanged)

* G5: `ChapterCqGroupMapper` card fallback rating now uses `kotlin.math.round` (ties-to-even), like Type CQ: (2,3)->2, (4,5)->4, (1,2)->2, (3,4,5)->4, (3)->3. `ChapterCqGroupMapperTest` updated; T4-2 cases added.
* G6 / S6: Chapter `observeQuestionTypes()` reads the shared `type_cq_question_types` catalog (new `SharedDataDao.observeQuestionTypeCatalog`). New pure `ChapterCqQuestionTypeCatalog.merge` keeps only the four fixed types; a missing, inactive or blank-named row falls back to the fixed `CqLabel` name. A failing flow logs DB-FAIL and emits the fixed names. Type CQ is untouched.
* G12: Chapter store saveGroup / updateGroup / copy+duplicate / deleteGroups write DB-WRITE (before and outcome) and DB-FAIL (exception, `Failed`, or `false`) lines to ActivityLog, ids and counts only.
* New tests (written, NOT RUN here): `ChapterCqQuestionTypeCatalogTest`, `ChapterCqQuestionRepositoryAdapterTest` (T3-1, T3-2), `ChapterCqRatingParityTest` (T4-1, instrumented), `ChapterCqQuestionStoreTest.questionTypeNamesFollowSharedCatalogWithFallback`.
* Not changed on purpose: the shared `QuestionCardRules` has its own `roundToInt` (displayed card rating); to be compared in P5.
* Plan updated to `Chapter_CQ_Like_Type_CQ_Plan_v3_39.txt`; `AppSourceInfo.PLAN_TEXT` names it. The three static gates pass here; Gradle/Kotlin build and tests are NOT RUN (no network). P1 is not closed until CI is green.

## Plan step P0 — CI foundation (tooling only; app code and version unchanged)

* The data-integrity and draft-owner static gates no longer hard-code versionCode/versionName/ZIP/plan names. They read `app/build.gradle.kts` and `AppSourceInfo.kt` and check that they agree and that the named plan file exists. The wrong "must be 132" message is gone.
* `android-build.yml` and `android-instrumented.yml` now run the three static gates first (blocking).
* CI run 186: unit tests, debug APK and release assemble PASSED; androidTest compile failed on a missing `assertFalse` import in `BackupLegacyMigrationTest.kt` (fixed; that error also stopped the instrumented run).
* CI run after the import fix: CI clean; instrumented run executed 293 tests, 291 passed, 2 failed (both in `ChapterCqQuestionStoreTest`). (1) Real bug fixed: copying a card whose board was archived after assignment was rejected, because `saveQuestionBundleBody` re-checked boards without the archived-board allowlist the outer validation already had; it now takes `allowArchivedBoardCodes` (boards must still exist in the catalog) and the group-create path passes it. (2) Test bug fixed: expected category ids were compared unsorted against a sorted actual list.
* Plan updated to `Chapter_CQ_Like_Type_CQ_Plan_v3_38.txt`: P0 closed (CI run 188 green; instrumented 293/293 passed). `AppSourceInfo.PLAN_TEXT` names it; older plan files removed.
* Gradle/Kotlin build, JVM and instrumented tests are still NOT RUN here (no network); the green baseline must come from the next GitHub Actions run.

## 0.2.128 — Chapter CQ Part 3A verification fixes (static gates only; NOT RELEASE-READY)

* Group-level draft/image queries are chunked (400/100 ids) and the subject cascade chunk is 50, so large selections (e.g. 1200 cards) stay below the SQLite variable limit.
* Chapter CQ delete confirmation/result texts no longer show "0 topics".
* Deleting an empty chapter also removes questionless stimuli (and journals their images) instead of failing on FK RESTRICT.
* Three regression-test sources added; all NOT RUN. Gradle/Kotlin build, JVM/instrumented tests and phone checks NOT RUN (no network). Room schema remains v3.

ZIP: `QuestionBank_v0_2_128_ChapterCQ_Part3A_Chunking_Fixes.zip`  
Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_30.txt`  
versionName: `0.2.128-chapter-cq-part3a-chunking-fixes` · versionCode `133`

## 0.2.127 — Chapter CQ data-integrity audit fixes (static gates only; NOT RELEASE-READY)

* Fixed the Chapter CQ legacy duplicate and shared-stimulus detach paths to copy all stimulus-owned image, board/year and stimulus-category links. Clone read-back checks now compare image ID/position/placement, board ordering and category IDs inside the Room transaction.
* Preserved already-assigned archived question/stimulus categories during edit, copy and legacy duplicate without permitting a public editor save to add a new archived category. The archive allowlist is private to the Chapter store's copy helper and is derived from persisted source records; it is not part of shared `QuestionGroupInput`.
* Added six Chapter CQ instrumented regression-test sources covering stimulus clone/detach metadata, archived-category preservation and spoof rejection.
* Re-ran the draft-owner wiring gate and data-integrity source gate: both PASS. A bundled 103-path inventory and 380-file Kotlin lexical scans are part of the reproducible static checks.
* Build limitation: the final-source Gradle compile attempt did not start because the wrapper could not resolve `services.gradle.org` to download Gradle 8.14.3. Kotlin compile, JVM tests, Android test compile/run, APK assembly and device checks are NOT RUN. Room schema remains v3.

ZIP: `QuestionBank_v0_2_127_ChapterCQ_Data_Integrity_Audit_Fixes.zip`  
Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_29.txt`  
versionName: `0.2.127-chapter-cq-data-integrity-audit-fixes` · versionCode `132`

---

## Chapter CQ — full plan/source audit fix 0.2.125 (source delivery; verification blocked)

The all-section plan/source crosswalk corrected a fail-open Chapter CQ editor draft-owner guard: malformed `edit:` and unknown Chapter CQ owner formats now fail closed. The guard test now exercises that owner resolver. The audit also updated stale historical completion checklists: the Chapter New/Edit/Detail routes, canonical draft wiring and Global Search detail navigation are present in source; they remain unverified at runtime. The Chapter list/ViewModel is still separate, and database paging, atomic multi-card clipboard, full backup archive restore, performance/visual/device checks and legacy route retirement remain open.

Gradle tests did not start because JAVA_HOME is unset and Java is not available on PATH. Build, tests and APK are NOT RUN/NOT BUILT. Not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_125_ChapterCQ_Part2_Draft_Owner_Audit_Fix.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_26.txt` · versionCode 130.

---

## Chapter CQ — draft orphan guard review fix 0.2.124 (source delivery; CI pending)

Review of v0.2.123 found that the new owner-existence guard covered canonical `new:` and `edit:` owners but missed the still-used `legacy:new:` and `legacy:edit:` owner formats in ChapterCqWorkspaceScreen. The guard now checks legacy Chapter and question owners, and confirms a grouped new draft's stimulus still belongs to the Chapter. If the owner has disappeared, the post-write cleanup removes the draft row and releases its draft image references. Type CQ behavior and Room schema v3 are unchanged.

Source review only. Gradle compile, JVM tests, androidTest and APK build are NOT RUN. Not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_124_ChapterCQ_Part2_Draft_Orphan_Fix.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_25.txt` · versionCode 129.

---

## Chapter CQ — third logic re-check 0.2.122 (source delivery; CI re-run pending)

A further pass found that direct single/bulk Chapter card deletion did not prune clipboard entries for the deleted group keys. Added `CardClipboard.removeGroups(scope, containerId, groupKeys)` and wired the exact shared clipboard into `ChapterCqQuestionListViewModel`; entries are removed only after successful store deletion, while other Chapter containers, other card keys, Type CQ entries and clipboard cut state are preserved. Added `CardClipboardTest.removesDeletedGroupsOnlyFromMatchingChapterAndPreservesOtherEntries` (source only; NOT RUN). Corrected the plan's stale note that Type CQ cross-scope clipboard rejection was incomplete; v0.2.121 already contains the fail-closed guard.

Cumulative re-check fixes include delimiter-safe draft key matching, cancellation propagation in selected suspend call paths and live migration-copy journal-mode validation. Atomic Chapter multi-card cut/paste and complete `.qbbak` restore remain disabled/open. Room schema v3 unchanged. Gradle build and tests require CI re-run; this version is not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_122_ChapterCQ_Clipboard_Fix.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_23.txt` · versionCode 127.

---

## Chapter CQ — second re-check fixes 0.2.121 (source delivery; CI re-run pending)

Independent source re-check of v0.2.120 found additional correctness issues: delimiter-free legacy draft prefix matching could cross-delete `cc10` data when deleting `cc1`; single Chapter deletion did not prune the clipboard; Type CQ paste could mishandle Chapter/mixed-scope clipboard and clear the wrong scope; suspend `runCatching` wrappers could swallow cancellation; and the backup test did not prove the configured journal mode. v0.2.121 patches these paths and adds regression-test sources.

The source now uses exact/delimited draft keys, invokes deletion cleanup for one Chapter, validates clipboard scope before Type CQ paste, propagates coroutine cancellation from shared/legacy editor and image operations, and checks live `PRAGMA journal_mode=truncate` on the migration copy connection. A manual SQLite fixture verified `cc1` deletion leaves `cc10` draft keys intact. This is not a Room/Android runtime test.

Atomic Chapter multi-card cut/paste, full `.qbbak` restore, writer-vs-delete race, draft failure injection, shared-store/list refactor, Paging/performance and phone checks remain open. Gradle 8.14.3 download was blocked by `UnknownHostException: services.gradle.org`; Kotlin compile, JVM tests, instrumented tests and APKs are NOT RUN/NOT BUILT. Not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_121_ChapterCQ_Recheck_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_22.txt` · versionCode 126.

---

## 0.2.120 — Chapter CQ Part 2/3 audit fixes (source delivery; CI/instrumented re-run pending)

* Draft isolation: the legacy workspace now uses `legacy:new:*` / `legacy:edit:*` owners, separated from canonical full-screen editor keys. Chapter copy/duplicate no longer deletes the target chapter's unsaved New draft: `saveGroup` only deletes an explicitly supplied `editorDraftKey`.
* Draft persistence status: New/Edit writers now distinguish legacy and canonical persistence, rethrow cancellation, show `FAILED` on actual Chapter canonical-store failure, and expose a retry action. A failed content save re-queues the snapshot rather than displaying false `SAVED`.
* Archived boards: copy may preserve board codes already attached to the source card, subject to catalog existence; editing may keep already-linked archived boards but cannot add a new archived link.
* Cleanup/navigation: empty-chapter delete removes canonical/isolated legacy new drafts transactionally; group/subject cleanup preflights legacy edit/new draft image references; subject cascade returns deleted chapter IDs and clears only their Chapter clipboard entries. Removed the old-workspace menu action while retaining the route as a verification fallback.
* UI/backup: Detail load exceptions show Retry; Chapter search shows visible count; chapter-name Flow is remembered; migration-only backup DB copy uses Room `JournalMode.TRUNCATE` and test source asserts no WAL/SHM sidecars.
* Safety guard: Chapter cut and multi-card paste remain disabled/fail-closed; atomic multi-card transaction is not implemented. Single-card copy logic remains available behind the existing disabled capability flag.
* Added regression-test source for draft survival, archived-board copy/edit, legacy draft cleanup, empty chapter draft removal, Chapter JSON import warning/numbering/rollback, cascade clipboard cleanup, CardClipboard filtering and migration sidecar checks.
* No Room schema or migration change (schema v3). **Gradle build was attempted but did not start**: Gradle 8.14.3 download failed with `UnknownHostException: services.gradle.org`. Compile, JVM, androidTest compile, instrumented and APK are all **NOT RUN / NOT BUILT**. Not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_120_ChapterCQ_Part2_3_Audit_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_21.txt` · versionCode 125.

# Changelog

## 0.2.119 — Part 1 (foundation / read model) audit fixes (source delivery; CI re-run pending)

* **Audit scope:** Part 1 files of the Chapter CQ plan (`domain/cq/*`, `data/repository/cq/*`, `ChapterCqDataDao` read/delete paths, `QuestionGroupKey`) were re-read line by line against plan §১৬.২–১৬.৪ and Type CQ.
* **Fix 1 — `ChapterCqGroupMapper`:** the card's `unfilteredFallbackRating` used `kotlin.math.round` (round-half-to-even), so an average of exactly 2.5 or 4.5 gave 2 or 4. Rule U-1 (`QuestionCardRules.rating`) says ties round up, and `roundToInt()` is what the same rule uses. Changed to `roundToInt()`; new JVM test `fallback rating rounds an exact half up as rule U-1 states`. Type CQ has the identical `round(...)` line in `TypeCqQuestionRepositoryImpl.group`; it was **not** changed (Type CQ behavior is frozen) — decision pending.
* **Fix 2 — missing test (plan §১৬.৪ / §১৮ open gap):** added `TypeCqQuestionStoreAdapterContractTest` (androidTest, 8 tests): core read/delete by group key, editor save forcing the container id, search, catalog field mapping, board add + duplicate code, legacy draft round trip, duplicate/copy, stimulus-category link.
* No schema (Room v3), DAO, navigation or backup change. Not compiled locally (no Gradle/SDK here); verify via CI + instrumented.

Files: `QuestionBank_RenderingPerformance_v0_2_119_ChapterCQ_Part1_Audit_Fixes.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_20.txt`.

## 0.2.118 — Editor/Backup compile fixes (CI run #14 failure; re-run pending)

* **Problem:** CI run #14 (commit 333cb6a, v0.2.117 source) and the instrumented run failed at `:app:compileDebugKotlin` (6 errors, exit 1); no test ran.
* `QuestionEditorScreen.kt:65` — `"$containerLabelটি ..."`: the Bengali letter was parsed as part of the identifier. Changed to `"${containerLabel}টি ..."`.
* `QuestionEditorScreen.kt:366/373/450` — `QuestionBlockCard` used `imageScope` that was not one of its parameters. Added `imageScope: ImageScope` to its signature and passed `imageScope = imageScope` from `QuestionEditorScreen`, so Chapter CQ screens keep using their own scope.
* `BackupService.kt:378-379` — `Transactor` has no `prepare`; replaced with `connection.usePrepared("SELECT 1") { it.step() }` (same API as `DatabaseSnapshot.kt`). This also removes the "cannot infer type R" error.
* No behavior, schema (Room v3) or test change. Not compiled locally; verify via CI.

Files: `QuestionBank_RenderingPerformance_v0_2_118_ChapterCQ_Editor_Backup_Compile_Fixes.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_19.txt`.

## 0.2.116 — CI and instrumented green; Room schema 3.json committed

* **Result:** CI run #13 (commit 8cfa821): build success, 781 JVM unit tests / 0 failures, signed debug APK, release assemble OK, androidTest compile 0 errors. Instrumented run: 259/259 passed on emulator-5554 (Android 14, SDK 34); 20,000-row benchmark completed (import ~8.9k rows/s, FTS search 0.1-5 ms, consistency 19,800 questions = 19,800 FTS rows).
* Added `app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/3.json`, the Room-generated schema from the CI artifact (version 3, 37 entities). `1.json` and `2.json` are byte-identical to the CI copies.
* No production or test source change versus 0.2.115; version and plan metadata only.
* Release readiness: still not release-ready; the open Part 2/3 and E2 items remain (plan §২১.৪, §২৫).

Files: `QuestionBank_RenderingPerformance_v0_2_116_ChapterCQ_CI_Green_Schema3.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_17.txt`.

## 0.2.115 — instrumented test assertion fixes (2 of 259 failed; re-run pending)

* **Problem:** with CI green, the instrumented run (emulator-5554, API 14) executed 259 tests: 257 passed, 2 failed.
* `RoomRuntimeTest.installedObjectsMatchInstaller` (RoomRuntimeTest.kt:88): `expected:<36> but was:<37>`. The expected ordinary-table count was stale; schema v3 added `chapter_cq_stimulus_category_links` (v1: 35, v2: +`type_cq_stimulus_category_links` = 36, v3: +chapter = 37). Updated the constant to 37 (confirmed against exported 1/2/3.json).
* `ChapterCqQuestionStoreTest.stimulusAndSingleQuestionCategoriesArePersistedInTheirOwnChapterLinks` (line 307): asserted the stimulus group was found by `stimulusCategoryId` filtering *after* the test had cleared that stimulus's categories. `QuestionSearchRules` correctly matches a stimulus group only by its stimulus category links. Test now asserts the match before clearing and the non-match after clearing; the single question keeps matching.
* Test source only; no production, schema (Room v3) or behavior change.

Files: `QuestionBank_RenderingPerformance_v0_2_115_ChapterCQ_AndroidTest_Assertion_Fixes.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_16.txt`.

## 0.2.114 — androidTest compile fix (instrumented run failure; re-run pending)

* **Problem:** after 0.2.113, CI run #11 compiled main and produced a signed debug APK, but the instrumented run (and the androidTest compile step) failed at `:app:compileDebugAndroidTestKotlin`: `ChapterCqQuestionStoreTest.kt:61` and `:243` — `Unresolved reference 'chapterCqFtsMatch' on receiver of type 'QuestionBankDatabase'`. No instrumented test ran.
* **Fix:** added `import com.questionbank.app.data.local.chapterCqFtsMatch` (top-level extension in `ChapterCqFtsSearch.kt`) to `ChapterCqQuestionStoreTest.kt`. Test-source only; no production, schema (Room v3) or behavior change.

Files: `QuestionBank_RenderingPerformance_v0_2_114_ChapterCQ_AndroidTest_Compile_Fix.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_15.txt`.

## 0.2.113 — Chapter CQ compile fixes (CI + instrumented build failure; re-run pending)

* **Problem:** CI run #10 and the instrumented run failed at `:app:compileDebugKotlin` (42 errors, Gradle exit code 1). No debug APK was produced (apksigner: `app-debug.apk` not found) and no instrumented test ran.
* `ChapterCqDataDao.kt:938` — `setOf("ক" to 1, ...)[label]` has no `get` operator; changed to `mapOf(...)`.
* `ChapterCqQuestionStoreImpl.kt:209` — `!it.isArchived` on a `Long` column; changed to `it.isArchived == 0L`.
* `ChapterCqQuestionStoreImpl.kt` — added missing `import ...domain.question.SubQuestionInput` (also cleared the follow-on "cannot infer type R" error).
* `ChapterCqQuestionStoreImpl.kt` (3 calls) and `ChapterCqRepositoryImpl.kt` (1 call) — `withImageCleanup` / `withCascadeMediaJournal` are function-typed properties, so `collectImageIds =` / `commitDatabase =` named arguments are illegal; the two lambdas are now passed positionally (collect first, commit second). `AppContainer.kt` already matched.
* No behavior, schema (Room v3) or test change. Not compiled locally (no Gradle/SDK in the authoring environment); verify via CI.
* `schemas/3.json` is generated by Room/KSP at build time (the CI artifact contains it); commit it from the first green build.

Files: `QuestionBank_RenderingPerformance_v0_2_113_ChapterCQ_Compile_Fixes.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_14.txt`.

## 0.2.112 — Chapter CQ audit fixes (source only; CI pending)

* Chapter cards now pass `ImageScope.CHAPTER_CQ` through shared stimulus and solution image rendering; Type CQ defaults remain unchanged.
* Corrected the shared card delete explanation and both Type/Chapter repository contract comments for paper snapshots (`ON DELETE SET NULL`).
* Chapter clipboard cut now fails closed while the operation remains disabled; copy keeps clipboard entries on partial failure and warns about duplicate retries. Stale entries for the currently open Chapter are pruned after list refresh.
* Moved Chapter group FTS ID and group sort-order allocation into the DAO's Room transaction to avoid concurrent pre-read races.
* Subject cascade now validates the complete selection before deleting any 100-ID chunk; mixed valid/missing selections roll back instead of silently partially deleting.
* Chapter JSON preview warns before confirmation when topic entries cannot be imported; post-import warning truncation reports the remaining count.
* Added concurrency, stale-cascade and topic-preview test sources. Gradle, Room/KSP, JVM and Android tests were **NOT RUN** in this environment; this is not a release-ready build.

Files: `QuestionBank_RenderingPerformance_v0_2_112_ChapterCQ_Audit_Fixes.zip`, `Chapter_CQ_Like_Type_CQ_Plan_v3_13.txt`.

## 0.2.111 — Chapter CQ source audit fixes (partial; not release-ready)

* Re-audited the delivered 0.2.110 ZIP against its Room/DAO/ViewModel/UI/test sources and the v3.11 plan. Corrected the earlier audit checklist: a 1,200-card Chapter core instrumented test already exists (source only; not executed), and stimulus-category filtering already has UI/domain logic (runtime/CI evidence remains pending).
* Fixed the `CqScopeSpecTest` expectation so Chapter CQ correctly advertises stimulus categories; the Chapter scope still intentionally enables only selection and delete, not copy/cut/paste.
* Updated the Chapter question-list menu to honor the Chapter capability flags; unsupported copy/cut/paste/duplicate actions remain disabled rather than appearing active.
* Extended both group-draft collection and deletion queries to include the legacy standalone-question edit key `draft:chapter_cq:editor:edit:<questionId>`, preventing an orphan Draft from retaining image references after deleting a single-question card. Added an instrumented regression test source.
* Added instrumented source coverage for Chapter question/stimulus category filtering and category reassign/archive across both link tables, including observer timestamp touches. These tests are written but NOT RUN.
* Updated the old v1→v2-named migration regression to execute and validate the actual v1→v2→v3 chain. The dedicated v1→v3 test remains and exercises Chapter stimulus-category link FK behavior.
* Corrected the delete confirmation/error text for paper references: a deleted source question becomes unlinked (`ON DELETE SET NULL`), while the saved paper snapshot remains.
* Updated the stale canonical SQL source comment to schema v1.3 and aligned `AppSourceInfo` and version metadata to this delivery.
* SQLite-local checks passed for the exact Chapter FTS `MATCH` query, migration 2→3 SQL, and Draft read/delete SQL. These are local SQLite/source checks, not Android Room/KSP or emulator test results.
* **Build/JVM/Android tests NOT RUN**: Gradle 8.14.3 download still fails with `UnknownHostException` for `services.gradle.org`; Android SDK is not installed in this environment. Room-generated `3.json` must come from KSP/CI and is not hand-authored.
* Room DB remains version 3. No test database or synthetic question data was added to production assets; fixtures remain inside test source. Chapter editor/draft flow, full shared screen integration, paging, clipboard cut/paste safety, and release evidence remain incomplete.

## 0.2.109 — Chapter CQ Part 1 audit fixes

* Fixed the `AppContainer` Chapter store construction to use the named `beforeWrite` argument; the previous trailing lambda was incorrectly bound to the final `clock` parameter.
* Added the missing Chapter CQ `insertStimulusBoard` Room DAO method for the integration test and upcoming stimulus-board write capability. The entity already existed, so this does not change the Room schema or database version.
* Made Chapter group load/delete validate the stimulus parent and every question referencing the selected stimulus inside Room transactions. Whole-group delete is now an all-or-nothing DAO operation; malformed/cross-chapter references are rejected without deleting any question or stimulus.
* Tightened `QuestionGroupKey` parsing and `CqScopeSpec.editDraftOwnerId` to reject empty or whitespace-only IDs.
* Added tests for the Chapter stimulus-board insert, database trigger enforcement, defensive handling of deliberately corrupted cross-chapter rows, malformed group keys, visibility filtering, and removal of unused stimuli after group deletion.
* Fixed the Android integration test to use Room `useWriterConnection` with `BundledSQLiteDriver`; `RoomDatabase.openHelper` is a SupportSQLite compatibility API and is unavailable after `setDriver()`.
* No Room entity, schema, migration, seed database, user data or production sample asset was changed. **Build/tests remain NOT RUN here**: Gradle 8.14.3 could not be downloaded because `services.gradle.org` DNS resolution failed. GitHub Actions and emulator verification remain mandatory.
* Reviewed the pinned build stack against 10 December 2026 release information. KSP 2.3.15 and Compose UI 1.13.1 / Material 3 1.5.0 are newer stable releases; pins were deliberately not bumped without a successful coordinated build. `docs/Dependency_Version_Freeze.md` records the current release/compatibility status.

## 0.2.108 — Chapter CQ Part 1 foundation

* Added CQ-neutral scope and value models, breadcrumb source, and capability-separated question-store interfaces. Unsupported capabilities are no longer represented as `null`/no-op stubs on the Chapter store.
* Added the Type CQ adapter without changing the existing Type CQ repository implementation.
* Added the Chapter CQ read/delete store and pure `ChapterCqGroupMapper`. Card metadata is fetched through chapter-scoped batch flows (boards, categories, ordered solutions, stimulus image dimensions/references and latest paper-category usage), avoiding per-card DAO lookups.
* Added lazy `AppContainer` registrations; existing navigation still uses the old routes/ViewModels until Part 2.
* Added JVM tests for scope/draft-key conventions and card mapping, plus Android integration coverage for scoped reads, metadata, deletes and custom boards. These tests are written but NOT RUN in this environment because the Gradle wrapper distribution could not be downloaded (network/DNS unavailable); Android SDK/emulator execution remains a CI requirement.
* No Room entity/schema version/migration, database seed, current user data, test database, or production assets were changed.

## Unreleased - Profile and Settings windows re-organised (UI only)
* **Profile** is now a hub: an app card (name, version), then groups "প্রশ্নপত্র ও ডেটা" (categories, reference data, media), "ব্যাকআপ" (backup and restore, with its status line) and "অ্যাপ" (Settings, and a quick dark-theme switch). Rows have icons and chevrons.
* **Settings** has three tabs: "পড়ার লেখা" (live preview pinned on top; line spacing, `<br>` gap, `$$` gap, font size, each with slider, minus/plus, default and a reset-all button), "পছন্দ" (dark theme, high contrast, default editor mode, search highlight, image policy) and "লগ ও তথ্য" (activity log, editor log, app information). These options moved here from Profile; their behaviour and storage are unchanged.
* **Code:** `ui/profile/ProfileScreen.kt`, `ui/settings/SettingsScreen.kt` rewritten; new `ui/components/ListRows.kt` and `ui/components/SectionIcons.kt`. `ProfileScreen` and `SettingsScreen` signatures, `AppNavHost`, `AppSettings`, `SpacingPolicy`, `TextSizePolicy` and the tests are not changed.
* **Not compiled or run here** (no Gradle / Android SDK in this environment): CI and a phone check are still to do.

## 0.2.107 - 0.2.106 checked by reading; edge-case tests and a real-database test for the multi-topic import (tests only)
* **Why:** the change log of 0.2.106 says it was not compiled or run. This environment has no Kotlin compiler, Gradle or Android SDK either, so a compile or a run is still not possible here. What could be done was checked by reading, and tests were added for what reading cannot settle.
* **Checked by reading (no mismatch found):** every call from the new 0.2.106 files into existing code was compared with the existing definition: `CqImportFolder.load` and `FolderLoadResult` (3 cases), `CqImportPreview.buildAll / withEditedDraft / split / counts`, `CqImportDuplicates.find`, `CqImportBoards.resolver / newBoards / suggestions`, `NewBoard` fields, `CqImportSaver` (constructor, `run`, progress calls), `ImportSaveReport` (`added`, `failed`, `notTried`, `addedIndexes`, `failedItems`), `TypeCqQuestionRepository.observeBoards / observeGroups / saveGroup / addBoardByName`, every branch of `AddBoardResult`, `ImagePipeline.importImage`, `observeChapterPath`, `observeTopics`, `observeTopicName`, `QuestionCard`, `AiNoteInfoButton`, `FormulaBitmapRenderer.render`, `formulaCacheKey`, `tokenizeLatexText`, `ImportStorageAccess`, `ImportEditSession`, `LocalImportImageFiles`, the `combine` type arguments of the ViewModel, the imports of `AppNavHost`, and the two route patterns (`getBackStackEntry(Routes.MULTI_IMPORT)` is used the same way as for the single-topic route). The formula-warning code of the new screen is the same as the single-topic page's. The two test classes of 0.2.106 were read against the real code (JSON shape, messages, Bengali sentences, numbers): no mismatch found.
* **Not settled by reading:** that the code compiles; how the Compose window behaves on a phone; the ViewModel (the project has no `kotlinx-coroutines-test` and no ViewModel unit test, also not for the single-topic page; adding one would need a new dependency, so it was not done).
* **Tests added (JVM, new) - `CqMultiImportEdgeCasesTest` (27 tests):** name limits (exactly 80 characters kept, 81 cut; cut then trimmed; no emoji split in half; only-illegal-characters and only-dots names; outer spaces; the nukta letter in both forms; `key`; two names that clean to the same name; a taken suffix; an empty topic list; a chapter name with a slash), folders (a chapter without topics makes nothing; two topics with one name read their own folders `গতি` and `গতি (2)`; a topic name with a slash; a chapter path or a topic path that is a plain file; a stray file is not an unknown folder; unknown folders are sorted), preview (no topics; an edit for a missing question is ignored; removing one of two questions with the same new board lowers the count only; an edited or added question asks for no board decision), saving (the progress total counts only addable questions; a topic with nothing to add does not stop the next; the result sentence with "not tried"), and the exact folder note in every combination. The expected values of the name rules were also run through a line-by-line Java copy of the functions (all matched).
* **Tests added (instrumented, new) - `CqMultiImportSaveTest` (3 tests):** real Room database, real image pipeline, real folders in the app's cache folder, the real folder reader, preview and saver (no window, no ViewModel). (1) every question is saved in its own topic, and two topics with a picture of the same file name but different pixels keep two stored pictures; (2) a topic that no longer exists fails alone and writes nothing, the other topic is saved; (3) the duplicate warning is made per topic from the cards the database really holds (same question in two topics, only one saved: warned in that topic only).
* **Finding, not changed:** a topic folder made **by hand** whose name is the same text in another Unicode form (for example a Bengali vowel sign written as one character or as two) is not found: the app makes and looks up the NFC form with an exact path, so the topic is reported as "folder missing", and the folder is also not reported as "belongs to no topic" because that check compares NFC keys. Folders made with the app's "ফোল্ডার তৈরি করুন" button are not affected. A small fix would be in `CqMultiImportFolder.load`: if the exact folder is missing, take the existing folder whose `MultiImportNames.key` is equal. It was not made because it cannot be compiled or run here.
* **Scope:** tests, version and this text only. No production code, Room schema, migration, dependency or rendering change.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_107.zip`, version `0.2.107-multi-import-edge-tests` (versionCode 112). `Rendering_Performance_Plan_v14.txt` is not changed. **Not compiled or run here:** CI, the emulator run (the new instrumented test) and a phone check of 0.2.106 are still to do.

## 0.2.106 - "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" (new, separate option in the topic list header ⋮ menu)
* **What is new:** the ⋮ menu in the header of the Type CQ **topic list** has one option, "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর". It opens a new window "একাধিক টপিকে প্রশ্ন" that adds questions to **many topics of the chapter at once**. The existing "ফোল্ডার থেকে প্রশ্ন তৈরি কর" inside a topic is **not changed** (`CqImportViewModel`, `CqImportPreviewScreen`, `CqImportFolder`, `TypeCqHeaderMenu`, their tests and the route `type_cq/topics/{topicId}/questions/import` are untouched).
* **Folders:** the window's "ফোল্ডার তৈরি করুন" button makes `/storage/emulated/0/Download/00. QB Collection SQL/00. Create QA/Multi Create/<অধ্যায়ের নাম>/<টপিকের নাম>/` for every topic of the chapter (decision of the owner: the chapter name is a folder level, so two chapters never mix). The owner puts that topic's JSON and pictures in each topic folder. A folder that is already there, and everything in it, is never touched. Reading never creates a folder.
* **Folder names:** exactly the topic's (chapter's) name; characters a file system cannot hold (`/ \ : * ? " < > |` and control characters) become `_`; a leading dot, a trailing dot or space is removed; a name longer than 80 characters is cut; two topics of one chapter with the same name (also when only letter case or Unicode form differs) get `(2)`, `(3)` ... in the order of the topic list.
* **রিফ্রেশ:** reads every topic folder with the existing `CqImportFolder.load` (same JSON check, same picture matching, same rules) and shows the preview: the topic's name as a heading, then that topic's questions, then the next topic. The numbering restarts at 1 under every heading. A picture is looked for in the topic's own folder only, so two topics may use a picture of the same name. The first open reads once (also back from Settings); a shown page stays until "রিফ্রেশ" (a refresh clears the removed / edited / already-added marks, like a fresh read; the board decisions stay).
* **Same features as the single-topic page:** JSON check, picture matching, the "নতুন বোর্ড" panel (যোগ করুন / মেলান / বাদ দিন), "সম্পাদনা" (the existing editor, per topic), "বাদ দিন" / "ফিরিয়ে আনুন" (per topic), duplicate warning (against the question's own topic), the formula warning, and "যুক্ত করুন".
* **Decisions the owner confirmed / assumptions:** (1) a board written in several topics is decided **once** (one row, counted over all topics); (2) a topic whose folder is missing or empty, whose JSON is wrong, or that has more than one JSON file is **left out with its reason** and the other topics are added; (3) every question is saved as before in its **own transaction** (`CqImportSaver`, one per topic), so one failure never stops the rest; at the end a **summary by topic** is shown; (4) folders that belong to no topic of this chapter (for example after a topic was renamed) are listed as a warning and not read.
* **Code:** new `domain/cqimport/CqMultiImportFolder.kt` (names, create, read), `domain/cqimport/CqMultiImportPreview.kt` (sections by topic, combined new-board list, `CqMultiImportSaver`), `ui/question/CqMultiImportViewModel.kt`, `ui/question/CqMultiImportScreen.kt`, `ui/question/CqMultiImportText.kt`, `ui/hierarchy/TopicHeaderMenu.kt`. Small edits: `HierarchyListScreen` got the optional parameter `onMultiCreate` (null = no menu, so every other list is unchanged), `AppNavHost` got the routes `MULTI_IMPORT` and `MULTI_IMPORT_EDIT` and passes `onMultiCreate` to the topic list only.
* **Tests (JVM, new):** `CqMultiImportFolderTest` (names, creating, reading, skipping, own-folder pictures, unknown folders) and `CqMultiImportPreviewTest` (sections by topic, removed / added / edited per topic, one board decision for all, duplicates per topic, saving topic by topic, a failed topic does not stop the next, progress, the sentences, the menu text).
* **Known limits:** (a) renaming a topic changes its folder name; the old folder is then reported as "belongs to no topic" and the new folder must be made with "ফোল্ডার তৈরি করুন" (files are not moved); (b) two chapters with the **same name** in different subjects share one chapter folder; (c) the duplicate warning compares with the cards the topic had when the folders were read.
* **Scope:** no Room schema, migration, dependency or rendering change.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_106.zip`, version `0.2.106-multi-topic-folder-import` (versionCode 111). `Rendering_Performance_Plan_v14.txt` is not changed (no new plan text was delivered). **Not compiled or run here** (no Gradle / Android SDK in this environment): CI, the emulator run and a phone check are still to do.

## 0.2.105 - "AI Instruction" and "Sample Json" in "ফোল্ডার থেকে প্রশ্ন"; RaTeX test for the AI instruction's commands
* **New menu on the page:** the header of "ফোল্ডার থেকে প্রশ্ন" has a ⋮ menu with two items, **AI Instruction** and **Sample Json**. A tap saves the shipped file into the phone's Download folder (`/storage/emulated/0/Download`, not the import folder, so the sample is never read as a question file) and a Toast shows the path. Same behaviour as before for the file itself: written through a temporary file, the same text again writes nothing, an older file of that name is replaced, other files are never touched. Needs the "all files" access like the rest of the page (the Toast says so when it is missing).
* **Files:** `QuestionBank_AI_Instruction.txt` = the owner's `AI_Instruction_Steps_Edition3_7.txt` (15 steps, byte for byte) and `QuestionBank_Sample.json` = the sample JSON that ends that text (cut out by script; a JVM test keeps the two equal). Both are in `app/src/main/assets`.
* **Code:** new `domain/cqimport/ImportGuide.kt` (enum `ImportGuide`: label + asset name; `ImportGuideFiles.saveTo`). `AiInstructionFile.saveTo` got an overload with a file name (the old one delegates; a name with a path separator or a blank name is refused; the messages now name the saved file). `AiInstructionAccess` got `loadAsset`, `downloadsFolder` and `saveGuideToDownloads`. `CqImportPreviewScreen`: the "এআই নির্দেশ" button and its dialog (save into the import folder / copy / share) are replaced by `ImportGuideMenu`. `copy` and `share` stay in `AiInstructionAccess` but have no button now.
* **Tests:** new JVM `ImportGuideFilesTest` (the two options and file names; the instruction is plain UTF-8 without BOM or CR; the sample equals the JSON inside the instruction; the sample parses with 0 errors and at most the one expected "empty stimulus text" warning; saving creates/updates/skips and leaves no temporary file; a name with a path is refused). New instrumented `ImportGuideAssetTest` (both files are in the installed app; the sample parses; saving answers with a sentence). `RaTeXCompatibilityTest` got `commandsTheAiInstructionAsksForCanBeDrawn`: 41 formulas from STEP 8 of the instruction (aligned, vmatrix, `\overrightarrow`, `\hat`, `\nabla`, `\partial`, units, Bengali inside `\text`, ...) must all draw; the failure message lists every formula that RaTeX 0.1.15 could not draw. `\nless` was added to the "only reported" test. **A failing formula there is a real finding, not a test bug:** forbid that command in the instruction or move it to the "only reported" test.
* **Read-through of the instruction (no code change):** the parser, board rules (codes, 1900-2200, 100 characters, 30 pairs per block), default marks and image extensions agree with STEP 4-11 of the text. Open points: `INFER_UNCLEAR` defaults to `yes` (STEP 1.2, 3b), which lets the AI complete small unclear parts; the sample writes `question_no` as "1" while STEP 6 says to keep the printed digit style; the app only warns (not errors) for a figure-only stimulus, as the sample says.
* **Not changed on purpose:** the old `AI_Instruction_Sample.json` (old instruction + 2 sample questions) stays in `app/src/main/assets`: `CqImportBoardsTest`, `CqImportDraftAdapterTest`, `AiInstructionFileTest` and `AiInstructionAssetTest` use it. It is shipped in the APK but no button offers it now. Moving it to `src/test/resources` is a separate step.
* **Scope:** no Room schema, migration, dependency or rendering change.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_105.zip`, `Rendering_Performance_Plan_v14.txt`, version `0.2.105-import-guide-files` (versionCode 110). Not compiled or run here (no Gradle / Android SDK): CI, the emulator run (especially the new RaTeX test) and a phone check are still to do.

## 0.2.104 - Formula size index, exact placeholders, image frame ratio (layout jump while formulas/images load)
* **Reported problem:** the screen jumps when formulas are shown or texts load. Cause found by reading the code (not measured on a phone): an undrawn inline formula reserved zero width and only an estimated height, so when its bitmap arrived the words around it re-flowed and the card changed height; a formula whose bitmap was evicted from the cache started from the estimate again; a stimulus image used the stored ratio while loading but the decoded bitmap's ratio when finished (off by 1-2 px after `inSampleSize`).
* **`FormulaSizeIndex` (new, `FormulaBitmaps.kt`):** remembers the real pixel size of every formula drawn in this process (LruCache, 20,000 entries, a few bytes each). It is written by `FormulaBitmapCache.put` and outlives the bitmap. Memory only, not on disk.
* **`formulaPlaceholder` (new, `FormulaLayoutRules.kt`, used in `ScrollableLatexFormula`):** a known size is reserved exactly (px / density = dp). An unknown inline formula now reserves an estimated width (`estimateFormulaWidthDp`: visible glyphs x 0.55 of the font size, bounded) as well as the estimated height. A display formula reserves only height because it fills the line.
* **`stimulusImageFrameRatio` (new, used in `MediaFullWidthImage`):** the frame of a finished picture uses the stored width/height, the same ratio as the loading placeholder; the decoded bitmap's ratio is only used if the stored size is missing or differs by more than 5%.
* **Measuring:** new `QB_PERF` event `formula_shift` (when a formula bitmap arrives: `exact`, and `dw`/`dh` in dp between the reserved and the real size; `dh` near 0 with `exact=true` is the goal). Strings are built only when logging is on (`eventLazy`).
* **Tests:** new JVM `FormulaPlaceholderTest` (exact dp, no width for display formulas, half-known/zero sizes not exact, width estimate growth/bounds/silent commands, image ratio rules). Not compiled or run here.
* **Not done on purpose:** disk cache, prefetch and drawing off the Main thread (decide after measuring on the phone). Scrolling stutter is not addressed by this version, only the position jump. Never-seen formulas still start from an estimate.
* **Scope:** only shared rendering code; Room schema, migrations, dependencies, `RichLatexText` signature and the Type CQ / Chapter CQ screens are unchanged.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_104.zip`, `Rendering_Performance_Plan_v13.txt`, version `0.2.104-formula-size-index-image-ratio` (versionCode 109). Not compiled here (no Gradle / Android SDK): CI, the emulator run and a phone check are still to do.

## 0.2.103 - Instrumented test fixes (2 of 239 tests failed in the emulator run)
* **Result for 0.2.102:** unit tests, APK builds and androidTest compilation succeeded; the emulator ran 239 instrumented tests and 237 passed. The two failures were test-source mistakes, not app defects.
* **Journey test:** `onNodeWithContentDescription("গাণিতিক সূত্র")` threw because two formulas (stimulus and question) are on screen, so the wait never finished (20 s timeout). The waits now count all matching nodes with `onAllNodesWithContentDescription(...).fetchSemanticsNodes()`.
* **`topicScopedQueriesHandleMoreThanSqliteBindParameterLimit`:** inserted questions with the hard-coded type `'qt1'`, which does not exist in this test class's database (it has the default question types), so SQLite rejected the rows (FOREIGN KEY constraint, code 787). The insert now takes an existing type via `(SELECT question_type_id FROM type_cq_question_types ORDER BY sort_order, question_type_id LIMIT 1)`.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_103.zip`, `Rendering_Performance_Plan_v12.txt`, version `0.2.103-instrumented-test-fix` (versionCode 108). No production code, schema or dependency change.

## 0.2.102 - androidTest compile fix (CI run 173 and instrumented run)
* **CI result for 0.2.101:** `testDebugUnitTest`, `assembleDebug` and `assembleRelease` succeeded (exit code 0). Only `compileDebugAndroidTestKotlin` failed, which also stopped the emulator workflow before any test ran.
* **Error 1 fixed:** `QuestionListPerformanceJourneyTest.kt:6` imported `androidx.compose.ui.test.assertExists`; it is a member function of `SemanticsNodeInteraction`, not a top-level function. The import is removed.
* **Error 2 fixed:** `TypeCqQuestionRepositoryTest.kt:377` used `firstStimulusId`, a local variable of a different test method. This test has its own `first`, so it now uses `first.stimulusId`.
* **Profile/version:** `QuestionBank_RenderingPerformance_v0_2_102.zip`, `Rendering_Performance_Plan_v11.txt`, version `0.2.102-androidtest-compile-fix` (versionCode 107). No production code, schema or dependency change.

## 0.2.101 - Fixes from the independent code review of 0.2.100
* **Journey test could never pass (fixed):** `QuestionListPerformanceJourneyTest` used an expression body (`= runBlocking { ... assertExists() }`), so the JUnit method returned a Compose node instead of void and JUnit4 rejects it. It now has a block body; `setUp` is `runBlocking<Unit>`.
* **Journey test scrolling (fixed):** `performScrollTo()` cannot reach lazy items that are not composed (the "load more" button and card 45). The list now carries `testTag("question_list")` and the test uses `performScrollToNode(hasText(...))`.
* **Main-thread work (fixed):** `observeGroups` now ends in `flowOn(Dispatchers.Default)`, so grouping/enriching a large topic no longer runs on the Main thread.
* **Formula render queue (fixed):** the single render permit (held while waiting up to ~600 ms for a size) is now three permits, so one slow formula cannot block all others; memory stays bounded (each bitmap <= ~6 MiB, area cap unchanged).
* **Logging cost (fixed):** `QbPerf.eventLazy { }` builds detail strings only when `QB_PERF` logging is enabled; all call sites use it.
* **Chapter CQ first-frame layout jump (fixed):** question rows are shown immediately from the card rows; boards, solutions and paper usages join when the batch metadata arrives.
* **RaTeX compatibility test:** `\frac` must now render (assertion); other commands are still only reported.
* **Profile/version:** Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0_2_101.zip` and `Rendering_Performance_Plan_v10.txt` (the ZIP name now uses underscores, matching the downloaded file name); version `0.2.101-rendering-performance-fixes` (versionCode 106).
* **Verification status:** source/static checks only. No Room schema or dependency change. Gradle/KSP/JVM/Instrumented runs on GitHub Actions and phone timing are still required.

## 0.2.100 - Sixth independent rendering/performance audit
* **Chapter CQ bulk-delete N+1 removal:** after the selected questions are deleted, candidate stimuli are now cleaned with one correlated `DELETE ... NOT EXISTS` per 400 stimulus IDs instead of a separate `COUNT` and possible `DELETE` for every stimulus. Each statement has at most 401 bound values (400 IDs + chapterId); the enclosing Room transaction and missing-ID preflight remain.
* **Large stimulus-set regression:** the 1,200-question repository test now includes 1,199 selected-only stimuli plus one stimulus shared with an unselected question. It checks all-or-nothing behavior for a missing ID, deletes through `repository.deleteQuestions()`, and verifies that the 1,199 unused stimuli disappear while the shared stimulus and retained question/FTS row survive.
* **SQL simulation:** 36 Room entity tables, all 51 exported indices, foreign keys and Chapter CQ FTS triggers; 1,200 candidate stimuli processed in three 400-ID chunks. 1,199 deleted, shared stimulus retained, `integrity_check=ok`, `foreign_key_check` empty. This is SQLite simulation, not Room/KSP or Android runtime test.
* **Correctness/dependencies:** no Room entity, schema version, migration or dependency version changed. Existing formula bitmap memory limit and image ratio safeguards remain.
* **Profile/version:** Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0.2.100.zip` and `Rendering_Performance_Plan_v9.txt`; version `0.2.100-rendering-performance-audit` (versionCode 105).
* **Verification status:** full Gradle/KSP/JVM/Instrumented, GitHub Actions and physical-device checks remain pending; no wall-clock speed-up percentage is claimed.

## 0.2.99 - Fifth independent rendering/performance re-check
* **Chapter CQ stimulus-retention regression:** the 1,200-question repository test now has two stimuli. One stimulus is also referenced by an unselected question and must remain after deleting the 1,200 selected questions; a second stimulus used only by the selected rows must be removed. The test also checks missing-ID all-or-nothing behavior, solution cascade, FTS retention, and SQLite integrity.
* **Revalidated database simulation:** all 36 Room entities and 51 exported indices are created, then the chunked delete is checked with foreign keys enabled, canonical Chapter CQ FTS insert/delete triggers, 1,200 question/solution rows, a retained question, `PRAGMA integrity_check`, and `PRAGMA foreign_key_check`.
* **Test import correction:** the second source review caught missing imports for `isFormulaBitmapSizeSafe` and `boundedStimulusImageAspectRatio` in `FormulaCacheKeyTest`; both are now imported. The JUnit file still needs compilation in CI.
* **Image import review:** imported images are already downsampled so the stored longest edge is at most 2,048px. A duplicate image decode-memory cap was not introduced without evidence from a real device trace.
* **Room index decision:** the existing scope/order indexes are used, but SQLite still uses a temporary B-tree for the final question ID tie-breaker. Candidate composite indexes stay deferred because they need a schema migration and a benchmark to justify write/storage costs.
* **Profile/version:** Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0.2.99.zip` and `Rendering_Performance_Plan_v8.txt`; version `0.2.99-rendering-performance-audit` (versionCode 104). No Room schema migration or dependency bump.
* **Verification status:** formula/image layout helper smoke and full-exported-schema SQLite simulation passed. Android Gradle/KSP compilation, JVM tests, Instrumented tests, GitHub Actions and real-phone performance remain unrun in this environment; do not treat this delivery as runtime-verified.

## 0.2.98 - Historical rendering/performance audit
* **Kotlin source blocker fixed:** `ChapterCqDataDao.kt` helper declarations were moved below the import block; Kotlin imports must precede declarations.
* **Chapter CQ large-selection safety:** stimulus lookup, preflight count and question deletion now use distinct 400-ID chunks inside one Room transaction (maximum 401 bound values per statement, including `chapterId`). The operation rejects a partially missing selection before the first delete, verifies that all selected IDs are gone, and removes a stimulus only when no remaining question references it.
* **Repository-level regression test:** `ChapterCqRepositoryTest` creates 1,200 questions and solutions for one stimulus, checks missing-ID all-or-nothing behavior, calls the actual `repository.deleteQuestions()` API, then checks question/solution/FTS deletion and SQLite integrity.
* **Formula memory guard:** formula bitmap allocation is capped by both a 4,096px side length and 1,500,000 total pixels (~6 MB for ARGB_8888). Larger formulas retain the live horizontally-scrollable RaTeX fallback. Formula bitmap Images expose the Bengali content description `গাণিতিক সূত্র`; the Compose journey asserts it appears.
* **Image layout stability:** the decoded full-width image now uses the same bounded aspect ratio as its loading placeholder and `ContentScale.Fit`, so extreme aspect ratios do not change the reserved frame or crop content.
* **Dependency freeze documented:** added `docs/Dependency_Version_Freeze.md`. Toolchain and library versions remain pinned; no Room schema change or migration.
* **Query-plan finding:** Type CQ and Chapter CQ list queries use their current scope/sort indexes, but SQLite reports a temporary B-tree for the final `question_id` order term. Composite indexes are a future migration-gated option, not added without migration/device proof.
* **Profile/version:** Profile > অ্যাপ তথ্য now reports `QuestionBank_RenderingPerformance_v0.2.98.zip` and `Rendering_Performance_Plan_v7.txt`; version `0.2.98-rendering-performance-audit` (versionCode 103).
* **Verification status:** Kotlin pure-helper smoke test and SQLite schema/query simulation passed; ZIP/source/config metadata checks are performed for this delivery. Full Gradle/KSP/Room compilation, JVM suite, instrumented emulator tests, GitHub Actions and physical-device tests remain pending; no runtime performance gain is claimed.

## 0.2.97 - Third independent rendering/performance re-check
* **Repository-level large-group regression:** the 1,200-question test now calls `repo.deleteGroup(topicId, "s-large-stimulus")`, not the DAO helper directly. It therefore exercises `loadOriginal()` read-back chunks and the repository's transactional group-delete path, then asserts all question IDs are gone.
* **Actual image UI assertion:** the 45-question Compose journey now waits for the image with content description `উদ্দীপকের ছবি`, proving the test reaches the decoded Image composable rather than only inserting an image row/file fixture.
* **GitHub root instructions:** the ZIP stores the project under `proj/proj/`; the v6 plan explicitly tells the user to put that folder's contents at the repository root so `gradlew` and `.github/workflows/` are discovered.
* **Source-claim correction:** v0.2.95 ZIP was not available for this re-check and is no longer claimed as inspected. The available v0.2.93 original, v0.2.94 prior output and v0.2.96 current delivery were the comparison inputs.
* **Scope note:** 400-ID chunking covers the Type CQ group Editor/Copy/read-back/count/delete path; separate `IN (:ids)` helpers elsewhere in `SharedDataDao` and `TypeCqSubjectDao` are not described as chunked by this change.
* **Profile/version:** Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0.2.97.zip` and `Rendering_Performance_Plan_v6.txt`; version `0.2.97-rendering-performance-recheck` (versionCode 102). No Room schema migration.
* **Verification status:** archive/source/SQL checks are static. The new tests, Kotlin/KSP/Room compilation, Gradle build and emulator tests remain unrun because Gradle distribution download failed with DNS resolution and Android SDK is absent; run both GitHub Actions workflows and real-device checks in Plan v6.

## 0.2.96 - Large-group Editor and bulk-query safety re-check
* **Editor/Copy read-back safety:** re-check found that one very large stimulus group could still send all question IDs to `IN (:ids)` while loading the original card. Type CQ DAO list helpers now split dynamic ID lists into 400-ID chunks for solution parts, category links, board links, read-back rows, bulk counts and bulk delete/select operations. Empty lists return without issuing an empty `IN` query.
* **Avoid duplicate read-back:** `loadOriginal()` now reuses the category and solution rows already fetched, rather than querying solution parts twice and category links twice.
* **Regression coverage:** the 1,200-question instrumented test also exercises the Editor read-back/count/category/board helper paths, not only topic-scoped list rendering.
* **Profile/version:** Profile > অ্যাপ তথ্য now reports `QuestionBank_RenderingPerformance_v0.2.96.zip` and `Rendering_Performance_Plan_v5.txt`; version `0.2.96-rendering-performance-recheck` (versionCode 101). No Room schema migration.
* **Verification status:** source review and SQLite/schema checks are static only. Gradle/Kotlin/Room compilation and Android tests remain unrun because Gradle distribution download failed with DNS resolution and Android SDK is absent; run both GitHub Actions workflows and real-device checks in Plan v5.

## 0.2.95 - Rendering/performance re-check refinements
* **Large-topic safety:** Type CQ solution-part, stimulus-image and paper-usage reads use topic-scoped SQL with a single topic parameter. The standalone search fallback no longer needs a large question-ID list. Added an instrumented regression test with 1,200 questions and solution parts in one topic.
* **Reactive query stability:** question/solution/image and tag Room flows filter identical emissions before rebuilding enriched cards. This avoids repeating the in-memory enrichment pass when joined-table invalidation returns unchanged related rows.
* **Diagnostics:** `QB_PERF` is disabled by default and enabled explicitly by the instrumented workflow via `log.tag.QB_PERF=INFO`, avoiding normal-run log I/O. `QB_BENCH` remains a separate log.
* **Cancellation safety:** formula renderer in-flight map cleanup runs in a non-cancellable section; if an owner is cancelled, waiting cards receive a null result and can use the live RaTeX fallback instead of inheriting the owner cancellation.
* **Regression coverage:** added the 1,200-question Type CQ topic test and Chapter CQ batch-metadata test for solution parts, reference text and intrinsic image dimensions.
* Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0.2.95.zip` and `Rendering_Performance_Plan_v4.txt`. Version `0.2.95-rendering-performance-recheck` (versionCode 100). No Room schema migration.
* **Verification status:** archive/profile/version/schema/SQL/source checks are static checks only. Gradle/Kotlin/Room compilation and Android tests remain unrun because Gradle distribution download failed with DNS resolution and Android SDK is absent; run both GitHub Actions workflows and real-device checks in Plan v4.

## 0.2.94 - Rendering and performance work
* **Type CQ list:** question/stimulus category, board and paper metadata are observed reactively; question solution parts and stimulus images are loaded in bounded batch queries. Search reuses the enriched list snapshot rather than rebuilding the topic, and the visible card set is sorted once. Existing LazyColumn item keys are retained and load-more has its own content type.
* **Chapter CQ:** card metadata (stimulus images with intrinsic dimensions, boards, solution parts and paper references) is now loaded with six chapter-scoped queries rather than per-card/per-stimulus reads. Global Search was audited and remains unchanged because it already reads through one combined SQL query.
* **Formula rendering:** RaTeX font size now accounts for system font scale and converts Compose `sp` to RaTeX `dp`; cache identity includes density/font scale; same-key misses share one in-flight render; native rendering is bounded; cache misses reserve an estimated height instead of 1dp. Wide formulas keep their existing horizontal-scroll behavior.
* **Images:** full-width stimulus images in the Question Card reserve the stored aspect ratio in loading/unavailable placeholders when metadata exists; legacy/unknown dimensions keep the prior fallback. Editor attachment thumbnails retain their existing fixed-size thumbnail layout.
* **Import preview:** formulas in stimulus, question, answer and solution text are tried through the bitmap renderer; failed formulas display a warning with the question index and field.
* **AI note header:** an empty AI note shows the normal “প্রশ্ন সম্পাদনা” header; the info button is shown only when a note exists.
* **Diagnostics/tests:** added `QB_PERF` timing events; instrumented coverage for a 45-question list journey, batch image ordering/dimensions, AI-note header rules, formula sizing/cache identity, and selected RaTeX commands. The instrumented script now saves `qb-perf-logcat.txt` separately from `qb-bench-logcat.txt`.
* Profile > অ্যাপ তথ্য reports `QuestionBank_RenderingPerformance_v0.2.94.zip` and `Rendering_Performance_Plan_v3.txt`. Version `0.2.94-rendering-performance` (versionCode 99). No Room schema migration.
* **Plan consistency:** v3.10 aligns the earlier §3.1/§5/§7 interface descriptions with the actual capability-split code and explicitly lists the Type adapter integration test as still required before Part 2.
* **Verification status:** source-level and archive checks completed. A local Gradle build and emulator execution were not possible in this environment (Gradle distribution download failed with DNS resolution and Android SDK is absent); run both GitHub Actions workflows and the real-device checks in Plan v3. Performance before/after figures are intentionally not claimed before those runs.

## 0.2.93 - Board name limit 100; AI instruction: reports unreadable pages
* **Board name** (`BoardRules.MAX_NAME_LENGTH`): 40 -> **100** characters, so long college names (for example "সরকারি হোসেন শহীদ সোহরাওয়ার্দী কলেজ মাগুরা", 43 characters) can be added as a board. The "বৈধ নয়" message of the import screen says ১০০. **The comma is now allowed** in a board name (`isAllowedNameChar`), so "কলেজ, মাগুরা" is kept as printed; the AI instruction says so. Test `BoardNameRulesTest` updated (comma accepted, `;` refused). The code (the name itself) has no database length limit.
* **AI_Instruction_Sample.json** (assets): school / college tags are ONE board (a comma only separates the college from its place), comma written as a space, year 2026 when no year is printed; new rule `TAG SPELLINGS PRINTED IN THIS BOOK` (bare two-digit years such as `CB'25, 22`, backtick instead of apostrophe, missing `;`, year-less boards); new `unreadable_rules` + top-level `_unreadable_pages` (the AI reports every blurred, cut or unclear page while it makes the JSON). Keys starting with `_` are ignored by the importer; the two sample questions are unchanged.
* **Two boards in one text** (`CqImportParser.looksLikeSeveralBoards`): a `board` text that, split at `,` or `;`, has at least two known boards (codes, the book's abbreviations, Bengali short names), e.g. `DB, RB`, is an import ERROR; a college with its place (`... কলেজ, মাগুরা`) is fine. The instruction has a new rule `ONE BOARD = ONE OBJECT`. Test added to `CqImportParserTest`.
* Version 0.2.93 (versionCode 98); `AppSourceInfo` names `QuestionBank_BoardName100.zip`. Not compiled here (no Gradle / Android SDK): CI is still to do.

## 0.2.92 - Stimulus picture above the text: same place in the PDF, the preview and the paper editor as in the question editor
* **Cause**: the question editor and the question card keep each stimulus picture's place (`TOP` above the text, `BOTTOM` below it), and copying a question into a paper keeps it as `STIMULUS_TOP` / `STIMULUS_BOTTOM`. But the PDF, the A4 preview and the paper editor never read that place: they printed the stimulus text first and then ALL pictures, so a picture placed on top moved under the text.
* **PDF**: `PdfPaperLoader` now splits `STIMULUS_TOP` from the other stimulus pictures. `PdfCardInput` has the new `stimulusTopImageIds` (default empty; `stimulusImageIds` stays the pictures BELOW the text). `PdfPaperContent.questionBlocks` prints the top pictures first, then the stimulus text, then the bottom pictures.
* **Question number**: when a picture is on top, the number ("১।") is printed with the first top picture (`PdfBlock.Image.label`), not with the stimulus text. `PaperPdfWriter.layoutImage` draws the number in bold at the left edge and hangs the picture to its right, like a text. With no top picture the number stays with the stimulus text as before.
* **No lonely picture at a page end**: a top picture is kept with the stimulus text that follows it (`layoutBlocks`).
* **Preview and paper editor**: `PaperPreviewLoader` / `LoadedPreviewCard.topStimulusImages` and `PaperEditorViewModel.readView` / `EditorCardView.topStimulusImages` split the pictures the same way (ordered by their saved position); `PaperPreviewScreen` and `PaperEditorScreen` show the top pictures before the stimulus text.
* Papers already saved are fixed too: the place was always stored, only the readers ignored it. No Room schema change. Version 0.2.92 (versionCode 97); `AppSourceInfo` names `QuestionBank_ImageOrder.zip`.
* Tests: `PdfPaperContentTest` (top pictures first and carry the number; without top pictures the number stays with the text). Not compiled here (no Gradle / Android SDK): CI and a hand test (a question with a top picture and a question with a bottom picture, PDF in all three copies, preview, paper editor, a picture near a page end) are still to do. The stimulus text under a top picture starts at the left edge, not under the number's hang.

## 0.2.91 - Note (দ্রষ্টব্য): centred, wraps line by line, no garbled letters
* **PDF** (`PaperPdfWriter.kt`): the note line was drawn in *italic*, but Bengali fonts have no real italic, so Android slanted the letters artificially and the glyphs ran into each other in the PDF. The note is now **upright** (`PdfTextStyle.NOTE`, `Metrics.italic = false`).
* **PDF**: a note line is drawn as **one string per line** (`Metrics.wholeLine`) instead of word by word, and each line is centred by its own measured width. Long notes still wrap by words: a line is filled, the rest goes to the next line, and every line is centred. Formulas inside the note still use the old word-by-word drawing.
* **Preview** (`PaperPreviewScreen.kt`): the note is no longer italic; it fills the full width with `TextAlign.Center`, so every wrapped line is centred.
* Only the note line changed: the title, the subject line and everything else are as before. No Room schema change. Version 0.2.91 (versionCode 96); `AppSourceInfo` names `QuestionBank_NoteCentred.zip`. Not compiled here (no Gradle / Android SDK): CI and a hand test (short note, long note over several lines, PDF and preview) are still to do.

## 0.2.90 - Note (দ্রষ্টব্য): empty by default, shown exactly as written
* The default note of a new paper is now **empty** (`AppSettings.DEFAULT_PAPER_NOTE = ""`). The old default already held "[ দ্রষ্টব্য: … ]" and the renderers wrapped it again, giving "[দ্রষ্টব্য: [ দ্রষ্টব্য: … ] ]".
* PDF (`PdfPaperContent`) and preview (`PaperPreviewScreen`) show the note **exactly as the owner wrote it**: no "দ্রষ্টব্য:" label and no brackets are added.
* Tests: `PdfPaperContentTest` (note text unchanged), `AppSettingsTest` (empty default). Papers already saved keep the note they were saved with; an old default text remembered in the form's dropdown can be removed with its 🗑. Not compiled here.

## 0.2.89 - Create window: new-paper form shows the total marks and remembers earlier texts
* **মোট মান** (`NewPaperTexts.totalMarks`, `CreateScreen.kt`): beside "N টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে" the form shows "মোট মান: ৫০", the sum of the marks of every part (ক/খ/গ/ঘ) of the selected cards. A card without marks counts 0. It follows the selection (added / removed cards) because `CreateViewModel` asks the new `PaperRepository.totalMarksOfCards` only when the picked cards change.
* **Dropdown with earlier texts** (`HistoryDropdown`): each of the five boxes (title, subject line, note, time, full marks) has a "▾" at its right end. It lists that box's own remembered texts (newest first); a tap puts the text into the box (replacing what is there); the 🗑 beside a text deletes it at once, without a question. Category has no list.
* **Remembering** (`NewPaperHistoryRules.kt`, `AppSettings.paperFormHistory`): only "সংরক্ষণ করুন" (after the checks pass) remembers the texts; "বাতিল" remembers nothing. Blank boxes are skipped, the same text is kept once, a new or re-used text goes to the top, at most 10 per box (the oldest drops out). Kept in SharedPreferences like the other form defaults (so, like them, not part of the backup archive).
* **The form opens with last time's texts**: each of the five boxes starts with the top (newest) remembered text; category is always empty. A box with nothing remembered keeps the old start (settings title / note, "২ ঘণ্টা ৩০ মিনিট", "৫০", empty subject line).
* No Room schema change. Version 0.2.89 (versionCode 94). Tests: JVM `NewPaperHistoryTest`, `NewPaperFormRulesTest` (opening with history, total-marks text); instrumented `PaperCreateFromSelectionTest` (marks total). Not compiled here (no Gradle / Android SDK): CI and a hand test are still to do.

## 0.2.88 - Picture editor: full screen, steady hold, back / tick buttons, zoom group, delete saved sizes
* **Full screen** (`ImageEditDialog.kt`): the window fills the whole screen (no rounded card); content keeps clear of the status and navigation bars. The picture window is now **35%** of the screen height (was 40%, `VIEWPORT_SCREEN_SHARE`).
* **Holding − / + is steady** (`ImageEditControls.kt: RepeatStepButton`, `ValueRow`): first repeat after 0.4 s, then one every 90 ms, always the SAME size (no speeding up, no bigger steps). Crop edges 0.30% per step; **filters now 0.30 per step** (`FILTER_STEP`, was 1); zoom hold keeps its fixed factor.
* **Bottom buttons removed** ("বাতিল" / "ঠিক আছে / সংরক্ষণ"). A **back arrow (←)** sits left of undo / redo and a **tick (✓)** right of "রিসাইজ" (saves; a spinner shows while saving). The ← button and the phone's Back key both ask "বাতিল করবেন?" ("বাতিল করুন" / "থাকুন"); tapping outside no longer closes the window.
* **Zoom group** (`IconChip` in `ImageEditControls.kt`): the zoom row under the picture is gone. Inside the "আঁকুন" bar, one row now holds the icon-only buttons 🖌 ব্রাশ, 🧽 ইরেজার, 💧 রং নিন (no text) and, in one bordered box, ↺ reset, ✋ move, the zoom % and − / +. The old hint text about "✋ সরান" was removed (only the colour-picker hint shows, while picking). Two-finger pinch zoom still works always.
* **Saved resize sizes can be deleted**: each size you added shows a 🗑 in the resize list; a confirmation ("মাপ মুছবেন?") comes first. The two built-in sizes cannot be deleted; deleting the size in use turns resize off.
* No Room schema change. Version 0.2.88 (versionCode 93). Not compiled here (no Gradle / Android SDK): CI and a hand test (full screen, hold − / +, ← / Back confirm, ✓ save, 🗑 delete) are still to do.

## 0.2.87 - Picture editor: new layout, filters, zoom, colour picker
* **Layout** (`ImageEditDialog.kt`): the title "ছবি এডিট" is gone; the top row now holds, left to right, undo, redo, "মাপ" and "রিসাইজ". Under it the picture sits in a **fixed window of 40% of the screen height** and does not scroll away; only the options below it scroll. Cancel / Save stay at the bottom.
* **Folding bars** (`ImageEditControls.kt: EditorBar`): "ক্রপ করুন", "ফিল্টার", "আঁকুন" and "ঘোরাও (রোটেট)" are full-width bars, all closed at first. The open / close button is at the **right** end of each bar, the title at the left. Drawing is on while the "আঁকুন" bar is open (closing it switches drawing off; the drawing stays).
* **Filters** (`ImageFilters.kt`): the old scan chips (যেমন আছে / পরিষ্কার (গ্রে) / সাদা-কালো) are kept, and four new filters were added: Contrast (−100..100), B&W High Contrast (0..100, grey + S-curve around the Otsu level), Sharpen (0..100, 3x3 unsharp mask), Auto Tone (0..100, per-channel stretch). 0 = off. Order of work when saving: rotate -> scan mode -> filters (auto tone, contrast, sharpen, B&W) -> drawing -> crop -> resize. Undo / redo cover the filters too.
* **Every bar has the same row** (`ValueRow`): round-knob slider, − and + buttons, and a box to type an exact value. **Holding − or + keeps going**, faster and faster (first repeat after 0.4 s, never faster than every 45 ms, bigger steps the longer it is held). This works for the crop edges as well (0.30% per tap) and for the filters (1 per tap).
* **Round knob** (`RoundKnobSlider`): the slider handle is a round knob. It only reacts when the knob itself is touched and the value follows the finger without jumping, so scrolling the options past a slider does not change it.
* **Zoom and move** (`ImageZoom.kt`, `ImageEditViewport.kt`): two fingers pinch-zoom (1x to 40x) and move the picture; below the picture are "↺ রিসেট", the "✋ সরান" switch, zoom out (−) and zoom in (+) (hold = keeps zooming). While "✋ সরান" is on, one finger only moves / zooms and nothing is drawn. With drawing on and the switch off, one finger draws; a second finger put down during a stroke cancels that stroke and zooms instead. Zoom is only how the picture is shown: the full-size bitmap is drawn (crisp pixels when zoomed far in), and the saved picture is still full resolution, same as before. Rotating resets the view.
* **Brush**: the size is now a bar with − / + and a typed value in picture pixels (1 to 100 px, 0.1 px steps); the pen is kept as a fraction of the picture's longer side as before, so the saved result does not change with zoom. The palette has 11 colours.
* **Colour picker (eyedropper)**: "💧 রং নিন" in the drawing bar; tap anywhere on the picture and that pixel's colour becomes the brush colour (zoom in first to take an exact pixel). Picked colours are added at the front of the palette (last 8), and the current colour is shown with its hex code.
* No Room schema change. Version 0.2.87 (versionCode 92); `AppSourceInfo` names `QuestionBank_ImageEditStep2.zip`. Tests (JVM): `ImageZoomTest` (fit, point under finger, limits, move limit), `ImageFiltersTest` (contrast, auto tone, sharpen, B&W curve). Not compiled here (no Gradle / Android SDK): CI and a hand test (open each bar, hold − / +, zoom + draw, ✋ switch, eyedropper, every filter, save, reopen) are still to do. The drawing is still not editable after saving (it becomes part of the picture).

## 0.2.86-fix1 - CI fixes for the drawing step
* `ImageInkRulesTest.leftUndoesRightAndFourTurnsAreNoChange` compared floats exactly (1 - (1 - 0.1) is 0.100000024); it now compares with a tolerance (1e-5). Test only, no app change.
* `SelectedQuestionStore`: the first read of the saved selection ran at the same time as the first save, so a late read could bring a just-unselected card back (`SelectedQuestionStoreTest.clearingRemovesTheSavedRow` failed on the emulator). Saving now waits (`loaded`) until the first read is over. This also protects the new "সব বাদ দিন" button of the Create window, which uses `clear()`. No schema change.

## 0.2.86 - Picture editor: drawing (pen)
* `ImageEditDialog` got a drawing tool, like a mark-up app. Below the picture: "✎ আঁকুন" turns drawing on; then "ব্রাশ" / "ইরেজার", seven colours (red, black, blue, green, yellow, orange, white), a size slider and "সব মুছুন". One finger draws on the picture (the window does not scroll while drawing). A tap makes a dot. The eraser removes only the drawing, never the photo.
* The drawing is kept in the picture's own proportions (`ImageInk.kt`: points are 0..1 of the rotated picture, the pen width is a fraction of its longer side), so it looks the same in the preview and in the saved picture. Order of work when saving: rotate -> scan mode -> DRAWING -> crop -> resize (colours stay colours even in a grey / black-and-white scan; a drawing outside the kept part is cut off with the rest). Turning the picture left / right turns the drawing with it.
* Undo / redo (↶ ↷ in the ribbon) now also cover drawing: every finished stroke, "সব মুছুন" and the rotation of strokes are one step each (`ImageEditState.strokes`). The saved picture goes through the same `ImagePipeline.importBitmap` as before; no Room schema change.
* Version 0.2.86 (versionCode 91); `AppSourceInfo` names `QuestionBank_ImageDrawStep1.zip`. Tests: JVM `ImageInkRulesTest` (rotation of strokes, pen width). Not compiled here (no Gradle / Android SDK): CI and a hand test (draw, erase, undo / redo, rotate, crop, save, reopen) are still to do. The drawing is not editable after saving (it becomes part of the picture).

## 0.2.85 - Type CQ question list ⋮ menu (select all, delete selected, copy / cut / paste) and "সব বাদ দিন" in Create
* Type CQ question list ⋮ menu: "সব নির্বাচন করুন" now selects every card shown (the search / filter result, or the whole topic); when all shown cards are already selected it reads "সব নির্বাচন বাতিল করুন" and unselects them. It uses `SelectedQuestionStore.setAll`, so the global selection (shared with Create) is the one that changes.
* "নির্বাচিত ডিলিট করুন (N টি)" works for the selected cards of THIS topic (grey when none here): a confirmation dialog, then `QuestionListViewModel.deleteGroups` (one transaction; a card used in a saved paper stops the whole batch and a message says so). The count in the menu label is the whole selection (also other topics / Chapter CQ); only this topic's cards are deleted.
* "নির্বাচিত কপি করুন" / "নির্বাচিত কাট করুন" put this topic's selected cards on an in-memory clipboard (`data/repository/CardClipboard.kt`, held by `AppContainer.cardClipboard`, empty after an app restart). "পেস্ট করুন (N টি)" saves a full copy of each card in the current topic through the new `TypeCqQuestionRepository.copyGroupToTopic(sourceTopicId, key, targetTopicId)` (`duplicateGroup` now calls it with the same topic). After a cut-paste the originals are deleted per source topic; if that fails (paper use) the copies stay, a message says so and the clipboard is kept. Cards cut from the same topic are skipped.
* Create window: the "N টি প্রশ্ন নির্বাচিত আছে" card has a red "সব বাদ দিন" button under "+ তৈরি করো" (only when something is selected). After a confirmation it empties the saved selection (`CreateViewModel.clearSelectedQuestions` -> `SelectedQuestionStore.clear`); no question is deleted.
* Menu helpers in `TypeCqHeaderMenu.kt` (`SELECT_ALL_MENU_INDEX`, `COPY_MENU_INDEX`, `CUT_MENU_INDEX`, `PASTE_MENU_INDEX`, `DELETE_SELECTED_MENU_INDEX`); the other options (JSON paste, folder sync) are unchanged. No Room schema change.
* Version 0.2.85 (versionCode 90); `AppSourceInfo` names `QuestionBank_TypeCqMenuStep1.zip`. Tests: JVM `CardSortAndFilterTest` (menu labels). Not compiled here (no Gradle / Android SDK): CI and a hand test (select all, delete, copy to another topic, cut, "সব বাদ দিন") are still to do.

## 0.2.84-fix1 - Folder import preview: picture edit and large preview could not open the picture
* In "ফোল্ডার থেকে প্রশ্ন তৈরি কর" (preview, then editing a question) the pictures are still file references (`pending-file:...`) read from the import folder through `LocalImportImageFiles`. The card thumbnail already did this, but `ImageEditDialog` and `ImagePreviewDialog` asked `ImagePipeline.fileForImage` directly, which only knows saved pictures, so they showed "ছবিটি খোলা যায়নি।" (edit) or an empty viewer (preview). Both now use `fileForCardImage` (made `internal` in `EditorImageAttachments.kt`), which reads a pending picture from the import folder and any other id from the pipeline as before.
* Saving an edit still goes through `ImagePipeline.importBitmap`, so the edited picture becomes a normal saved picture and replaces the pending one in the draft. No Room schema change, no version bump.
* Image edit window: the crop − / + buttons now move an edge by 0.30% per tap (was 0.01%). One constant, `CROP_STEP_HUNDREDTHS = 30` in `ImageEditDialog.kt`. The slider (0.01% steps) and the typed value box are unchanged.
* Not compiled here (no Gradle / Android SDK): CI and a hand test (open a folder import, edit a question, tap a picture\'s "এডিট" and the picture itself) are still to do.

## 0.2.84 - Type CQ subject window, step 6 (the delete screen: confirmation, progress, result)
* Type CQ subject list, multi-select mode: "নির্বাচিত ডিলিট করুন (N টি)" is now red and works once at least one subject is ticked (grey otherwise, and while the order is edited or a delete runs). Tapping it first counts what would go (`countSubjectContents`; a short "গণনা হচ্ছে…" with the confirm button disabled), then shows the confirmation: the names (first 5, then "… আরও N টি"), "২ টি বিষয়, ১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন স্থায়ীভাবে মুছে যাবে।" and that it cannot be undone except from a backup. Two buttons only: "মুছে ফেলুন" (red) and "বাতিল" (no typing to confirm, as decided).
* While `deleteSubjectsWithContents` runs a dialog with a spinner ("মুছে ফেলা হচ্ছে… একটু অপেক্ষা করুন।") cannot be dismissed and Back is blocked. Success: the multi-select mode closes and the snackbar says what went ("... মুছে ফেলা হয়েছে (১৪ টি অধ্যায়, ...)"). Failure: "মুছে ফেলা যায়নি, কিছুই মোছা হয়নি।" and the selection stays; subjects that vanished meanwhile: "বিষয়গুলো আর নেই, কিছুই মোছা হয়নি।"; a failed count: "গণনা করা যায়নি, কিছুই মোছা হয়নি।".
* `HierarchyListViewModel` got optional `countContents` / `deleteContents` (only the Type CQ subject list passes them, in `AppNavHost`) with `loadDeleteCounts` and `deleteWithContents`. Pure texts in `HierarchyListLogic.kt` (`deleteConfirmText`, `deleteCountsText`, `deleteDoneText`, `selectedNames`, ...). The card's own ⋮ "মুছে ফেলুন" is unchanged (still refuses a non-empty subject). Chapter and topic lists and Chapter CQ unchanged. No Room schema change.
* Version 0.2.84 (versionCode 89); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep6.zip` and `TypeCQ_Subject_Window_Plan_v8.txt`. Tests: JVM `HierarchyListLogicTest` (five new). Not compiled here (no Gradle / Android SDK): CI and the hand test (list in the plan, step 6) are still to do.

## 0.2.83 - Type CQ subject window, step 5 (delete a subject with everything inside: data layer only, no screen yet)
* `TypeCqHierarchyRepository.deleteSubjectsWithContents(ids)` and `countSubjectContents(ids)` (the numbers for the step-6 confirmation). Result types in `domain/hierarchy/HierarchyCascadeDelete.kt`: `DeleteCounts`, `CascadeDeleteResult` (`Done(counts, imagesRemoved)`, `NotFound`, `Failed(reason)`).
* `TypeCqSubjectDao.deleteWithContents` is ONE Room transaction (any exception or a count that does not add up rolls everything back). Inside to outside: unsaved drafts (topic draft, editor draft, card edit drafts), solution-part and stimulus picture links, questions (boards and category links cascade, the search-index row goes through the existing delete trigger, paper items get their question link set to NULL so a paper keeps its copy), stimuli, topics, chapters, subjects. Every statement works on subqueries; subject ids are bound in chunks of 100, so no row count can hit SQLite's variable limit. Subjects that no longer exist are skipped.
* After the commit (never inside the transaction, never able to undo it): `cleanupImages` removes pictures no card uses any more through `ImagePipeline.deleteImage` (it refuses while another card still uses the picture, so a shared picture stays); `afterContentsDeleted` runs `SelectedQuestionStore.pruneMissing`. The "লেখার আগে" backup point (`beforeWrite` = `forceFullSync`) runs before the transaction (new constructor parameters of `TypeCqHierarchyRepositoryImpl`, wired in `AppContainer`).
* Nothing in the screens calls this yet (the dialog and the delete button are step 6); the grey "নির্বাচিত ডিলিট করুন" stays grey. Chapter CQ is untouched. No Room schema change (plain @Query methods only).
* Version 0.2.83 (versionCode 88); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep5.zip` and `TypeCQ_Subject_Window_Plan_v7.txt`. Tests (emulator): `TypeCqSubjectCascadeDeleteTest` (counts, other subject untouched, drafts, search index, paper copy kept, shared picture kept, failed clean-up does not undo, rollback on a failure half way, 230 subjects across the chunk size, missing ids, Chapter CQ untouched). Not compiled or run here (no Gradle / Android SDK): CI and the instrumented run are still to do.

## 0.2.82 - Type CQ subject window, step 4 (multi-select mode; nothing is deleted yet)
* Type CQ subject list ⋮ menu: "একাধিক নির্বাচন করুন" now works (grey while the order is being edited, when the list is empty, or when the mode is already on). The mode shows a checkbox on every card (a tap on the card ticks it; it does not open the subject), the header title becomes "N টি নির্বাচিত", a header button "সব নির্বাচন" (becomes "সব বাদ" when all are ticked) and the "+ বিষয়" button is hidden. The Back key and the header arrow close the mode first; the next Back leaves the screen.
* "নির্বাচিত ডিলিট করুন" shows the count ("নির্বাচিত ডিলিট করুন (৩ টি)") but stays grey: the delete itself comes in steps 5-6. While the mode is on, "ক্রম পরিবর্তন" and "JSON পেস্ট" are grey (and the selection mode is grey while ordering), so the two modes never mix. Ids of rows that vanish are dropped from the selection. The selection is not kept over a rotation (same as the reorder mode).
* Pure helpers in `HierarchyListLogic.kt`: `toggleSelected`, `toggleSelectAll`, `allSelected`, `pruneSelection`, `selectionTitle`, `subjectDeleteMenuLabel`, `selectAllLabel`, `SUBJECT_MENU_SELECT_INDEX`, `SUBJECT_MENU_DELETE_INDEX`. Chapter and topic lists and Chapter CQ are unchanged (the mode lives behind `showHeaderMenu`).
* Version 0.2.82 (versionCode 87); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep4.zip` and `TypeCQ_Subject_Window_Plan_v6.txt`. No Room schema change. Tests: JVM `HierarchyListLogicTest` (seven new). Not compiled here (no Gradle / Android SDK): CI and a hand test on the phone are still to do.

## 0.2.81 - Type CQ subject window, step 3 (paste a JSON and save)
* Type CQ subject list ⋮ menu: "JSON পেস্ট করে অধ্যায়-টপিক যোগ" now works (grey while the order is being edited). It opens `HierarchyJsonDialog`: a big text box, "ক্লিপবোর্ড থেকে পেস্ট", a live preview (counts, which names get a number, warnings, or the Bengali error) and "যোগ করুন" (only when the text is valid).
* Save = `TypeCqHierarchyRepository.addFromJson` -> `TypeCqSubjectDao.importHierarchy`: subjects, chapters and topics in ONE Room transaction (all or nothing), new items at the end of their lists. The "name (২)" numbering is decided inside that transaction against the subject names the database has then, so the preview and the save cannot collide. A subject with an existing name is never merged into the old one. Success notice: `HierarchyPlan.doneText()`; failure: "যোগ করা যায়নি, কিছুই লেখা হয়নি।".
* `domain/hierarchy/HierarchyJsonImport.kt`: `HierarchyJsonImport.preview` (pure; text over 200 000 characters is refused), `HierarchyImportResult`, `HierarchyJsonPreview`. The dialog text is not kept over a rotation (a big paste must not overflow the saved state). No "লেখার আগে" backup point for this save (it only adds).
* `HierarchyListViewModel` got an optional `importItems` (only the Type CQ subject list gives it); `SubjectHeaderMenu` an optional `onPasteJson`. No Room schema change (one DAO @Transaction method with plain INSERT queries).
* Version 0.2.81 (versionCode 86); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep3.zip` and `TypeCQ_Subject_Window_Plan_v5.txt`. Tests: JVM `HierarchyJsonImportTest`; emulator `TypeCqHierarchyRepositoryTest` (order at the end, numbering without merging, rollback when a topic insert fails, empty list refused).

## 0.2.80 - Type CQ subject window, step 2 (JSON reader and the "same name gets a number" rule; no screen, no database)
* `domain/hierarchy/HierarchyJson.kt` (`HierarchyJsonParser`, on `MiniJson`): reads one subject `{ "subject", "chapters": [ { "name", "topics": [...] } ] }` or a list of them. Names are cleaned with `HierarchyName.clean`; "chapters" / "topics" may be missing. Anything wrong (unreadable JSON, wrong type, missing or blank name, name over 200 characters) is one `Failure` with a Bengali message that says where, so a faulty paste writes nothing. Unknown keys give a warning, keys starting with `_` are notes.
* `domain/hierarchy/HierarchyNumbering.kt`: a name that is already taken still gets created, as "name (২)", "name (৩)" ... (smallest free number; Bengali digits; cut at the end if the 200-character limit would be passed). Subjects are checked against the existing subjects and each other, chapters inside their subject, topics inside their chapter. `HierarchyPlan` gives the counts, the renames and the preview texts (`summary()`, `renameLines()`).
* Nothing calls these yet (the dialog and the save are step 3). Version 0.2.80 (versionCode 85); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep2.zip` and `TypeCQ_Subject_Window_Plan_v4.txt`. No Room schema change. Tests (JVM): `HierarchyJsonParserTest`, `HierarchyNumberingTest`.

## 0.2.79 - Type CQ subject window, step 1 (header menu, no "বিষয় তালিকা" row)
* Type CQ subject list only: a ⋮ menu in the header with "JSON পেস্ট করে অধ্যায়-টপিক যোগ", "ক্রম পরিবর্তন", "একাধিক নির্বাচন করুন", "নির্বাচিত ডিলিট করুন". Only "ক্রম পরিবর্তন" works; the other three are grey (`NotYetMenuItem`) until steps 3-6. `ui/hierarchy/SubjectHeaderMenu.kt`, `subjectHeaderMenuLabels()`.
* The "ক্রম পরিবর্তন" button above the list moved into that menu (the cancel / save buttons stay on the "মোট বিষয়" line while ordering).
* The breadcrumb row with the single crumb "বিষয় তালিকা" is no longer drawn on the subject list (`HierarchyListScreen`: `rootCrumb` is nullable, no crumbs = no row; new `showHeaderMenu`). Chapter and topic lists and Chapter CQ keep their breadcrumbs unchanged.
* Version 0.2.79 (versionCode 84); `AppSourceInfo` names `QuestionBank_TypeCqSubjectStep1.zip` and `TypeCQ_Subject_Window_Plan_v3.txt`. No Room schema change. Test: `HierarchyListLogicTest` (menu texts).

## 0.2.78 - Create window, step J (PDF in the sample paper's two-column design)
* The PDF now follows the sample paper (পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট-৬): the header spans the first page (centred bold title, centred bold "বিষয়: ...", the time at the left and the full marks at the right of one row, centred italic "[দ্রষ্টব্য: ...]", a thick rule), then the questions flow in TWO columns with a thin vertical divider, in all three copies (questions only / short answers / full solutions).
* A question number or part label ("১।", "ক)", "২। ক)") is bold at the left of the first line and the next lines hang under the text; the marks of a part are bold at the right edge of its first line (they are no longer "[৪]" inside the text). The grey stimulus box is gone (plain text). A thin grey line separates the questions. Each page has "— পৃষ্ঠা ১ / ৩ —" under the columns and the last column ends with "— সমাপ্ত —" (the old "প্রশ্নগুলোর মোট নম্বর" footer line is no longer printed in the PDF). The part labels print as "ক." (the preview keeps "ক)"). The divider between the columns is drawn on every page. Pictures are centred in the column (at most 40 % of the page height). Body text in a column is 85 % of the old single-column size (`PdfLayoutRules.columnFontPt`); the zoom steps still apply.
* New break rule (`PdfColumnPagination`, pure Kotlin): a question MAY continue in the next column/page, but only between slices and never where `keepWithNext` is set. `PdfKeepRules`: a text block is cut only when at least 2 lines stay above and 2 go below, so a block of fewer than 4 lines never splits and the question-number line never stands alone at the bottom of a column; the last 2 lines of a stimulus (and its pictures) stay with the first part under it; the part text keeps its marks line; "সমাধান" stays with its text and "উত্তর:" with its part. A unit taller than a column is cut between slices where the column ends.
* Code: `PdfPaperContent` (new `PdfBlock.Text.label` / `right`, `PdfBlock.Rule`, styles SUBTITLE / HEADER_ROW / END_MARK), `PdfLayoutRules` (column constants, page-number and end texts), `PdfSlice.keepWithNext`, `PaperPdfWriter` (rewritten drawing). The old single-column `PdfPagination` is kept (its test still runs) but the writer no longer uses it. Room schema unchanged.
* Tests: JVM - `PdfColumnPaginationTest`, `PdfKeepRulesTest`, `PdfPaperContentTest` and `PdfLayoutRulesTest` updated. The emulator tests (`PaperPdfSaverTest`, `PdfFormulaBanglaRiskTest`) are unchanged. Not compiled or run in the build environment (no Gradle / Android SDK): CI and an eyes-on check of a real PDF are still to do.

## 0.2.77 - Create window, step I (tidy up)
* The old working paper builder is gone. Removed: the ⋮ menu item "বর্তমান প্রশ্নপত্র নির্মাতা খুলুন (কাজ করে)" (`CREATE_OPEN_CURRENT_LABEL`, the `onOpenCurrent` parameter of `CreateScreen`), the route `Routes.CREATE_CURRENT` and its `composable`, `PaperBuilderScreen.kt` (one-part-one-item adding, text preview, the old `CreateDocument` PDF button) and `PaperPdfExporter.kt` (only the old builder used it; the new PDF path is `PaperPdfSaver` / `PaperPdfWriter`).
* `PaperImageThumbnail` (used by the editor and the preview) lived in the old builder file; it moved unchanged to its own file `ui/paper/PaperImageThumbnail.kt`.
* The grey notice of the Create list is now the constant `CREATE_GREY_NOTICE` (only the folder sync is grey; same words as before). `DesignOnlyScreensTest` checks it and that no builder item is left in the menu. The Filter window's own design-only parts are untouched.
* Texts/comments that named the old builder were updated (Profile > image note, `CreateScreen` header, `PaperSourceRowDb`, `PaperPdfWriter`). The repository functions the old builder used (`loadSourcePage`, `addQuestionSnapshot`, ...) stay: tests and the data layer still use them.
* NEW (asked after the first step-I delivery): a saved PDF can be opened in another app, for viewing only. The single result dialog (preview) has a "খুলুন" button next to the path; the many-papers result dialog lists every saved file with its own "খুলুন" button. `PdfOpener` (`ui/paper/PdfOpener.kt`) sends `ACTION_VIEW` with `application/pdf` and a read-only URI grant through a `FileProvider` (`<applicationId>.fileprovider`, `res/xml/file_paths.xml` = the shared storage, declared in the manifest); no PDF viewer installed, a deleted file or any other failure gives a Bengali Toast. New pure `PdfBatchRules.savedFiles` / `PdfSavedFile`, `PDF_MIME` and the Bengali texts (`BTN_OPEN`, ...). Tests: `PdfBatchRulesTest` (two new, JVM), `PdfOpenerTest` (emulator: the provider serves a file, a missing file is reported).
* Version 0.2.77 (versionCode 82); `AppSourceInfo` now names `QuestionBank_CreateStepI.zip` and `Create_Window_Plan_Updated_v16.txt`. No Room schema change.
* Not compiled here (no Gradle / Android SDK in this environment): CI will show it. Still open: the CI result of H-1b and H-2, and the hand test on the phone (one PDF, three copies, many PDFs, no permission).

## 0.2.76 - Create window, step H-2 (the PDF buttons work)
* The two grey PDF buttons are real now. Both use the H-1b saver (`PaperPdfSaver`), so the folder, the file names, the " (২)" rule and the temporary `.part` file are exactly as before.
* Preview (`PaperPreviewScreen`): the PDF button under the header opens a dialog with the copy to print (শুধু প্রশ্ন / প্রশ্ন + সংক্ষিপ্ত উত্তর / প্রশ্ন + পূর্ণ সমাধান) and the text size (the preview's zoom steps, starting at the zoom the preview shows). While the file is drawn the button waits with a small spinner. The result dialog shows the full path of the file, or the reason it failed.
* Create list (`CreateScreen`): the [PDF] button of the selection bar (works with at least one paper selected) asks the same two questions once for all selected papers, then saves them one after the other in the order they were selected. A progress dialog shows "X / Y" (finished of all), a bar and the paper being drawn, with a "থামান" button. A paper that fails does not stop the others. The result dialog says how many were saved and how many not, the folder(s) the files went to, and for each failure the paper's name and the Bengali reason. A run that saved something leaves the selection mode when the result is closed; a run where every paper failed keeps the selection so it can be tried again.
* Missing "সব ফাইল" permission: checked once before a run (one message, not one per paper); the result dialog then has a "সেটিংস খুলুন" button (the app's all-files page, the same intents the import uses), and a hint to come back and try again. The same button appears in the preview's result dialog.
* New pure Kotlin `PdfBatchRules` + `PdfBatchTexts` (`domain/paper/PdfBatchRules.kt`): the run (one paper's exception becomes a failed entry with its message, a cancellation goes through), progress reports, summary, saved folders, the Bengali texts of the three dialogs. New `PdfDialogs.kt` (options, progress, results; shared by both screens). `PdfSaveResult.Failed` got `needsAccess` (default false) and `toBatchOutcome()`. `CreateViewModel` got `savePdfs` / `stopPdfs` / `closePdfResult` and `pdfBatch`; `PaperPreviewViewModel` got `savePdf` and `pdf`. `CreateListState.labelOfPaper` holds "<short name> - <title>" of every paper. The saver is handed to both ViewModels from `AppNavHost` (a ViewModel without a saver, as in older tests, does nothing on the button).
* The grey notice of the Create window now says only the folder sync is still grey; the preview's "PDF সেভ পরের ধাপে চালু হবে" line is gone (`PDF_SOON` -> `PDF_SAVING`). The old `CreateDocument` PDF button in `PaperBuilderScreen` is untouched (step I).
* Tests: `PdfBatchRulesTest` (JVM: order, failures do not stop the run, exception text, cancellation, progress, summary, folders, permission, Bengali texts); `PaperPdfBatchTest` (emulator, real database and real PDF files: several papers with one missing, the same paper twice, no permission writes nothing, the ViewModel's run with its result and selection, all-failed keeps the selection, missing permission before any paper, stopping a run). No Room schema change.
* Not compiled here (no Gradle / Android SDK in this environment): CI will show it. Still open from H-1b: its CI result.

## 0.2.75 - Create window, step H-1b (the whole paper drawn as a PDF and saved)
* No screen changes: the PDF buttons stay grey until step H-2. Second half of step H-1: drawing a whole question paper into an A4 PDF in three copies, and saving it. H-1a's risk check passed (formulas and Bengali come out right), so the drawing uses the canvas path with formula bitmaps.
* New `PdfPaperContent` (`domain/paper/PdfPaperContent.kt`, pure Kotlin): WHAT each copy prints, reusing the preview's rules (numbering "১।", part marks only when the parts add up to the card's marks, else "মোট নম্বর: N", header lines, footer total). `QUESTIONS_ONLY` = the preview's paper; `SHORT_ANSWERS` = under each part "উত্তর: ..." only where there is one (a paper-only short answer replaces the part answers and is printed once); `FULL_SOLUTIONS` = under each question the word "সমাধান", the solution texts with their part label, and the solution pictures. A teacher copy prints "উত্তরমালা" / "সমাধান" under the title (the plan's assumption: yes).
* New `PdfLineBreaker` (`domain/paper/PdfLineBreaker.kt`, pure Kotlin): the word-wrap rule (fill while it fits; spaces at line ends dropped; a too-wide atom stands alone; forced breaks and blank lines). The caller measures the widths.
* New `PaperPdfWriter` (`ui/paper/PaperPdfWriter.kt`): measures and draws. Text is wrapped line by line with its own layout, so a formula can stand INSIDE a line of text (words, spaces and 288 dpi formula bitmaps are the atoms); a display formula ($$...$$) is centred on its own line; a formula RaTeX cannot read prints its source text; `<br>` and new lines break lines like on the screens. The stimulus is drawn on a light grey box; answers and solutions are indented; the title is centred. Pictures are read the old exporter's safe way (path inside the paper's folder, sha256, bounded decoding) and drawn at most half a page high; a missing or damaged picture stops the PDF with a message instead of printing a paper with a hole. Pages come from `PdfPagination` (a question is never cut in the middle). No page numbers in this step.
* New `PdfPaperLoader` (`ui/paper/PdfPaperLoader.kt`): reads the saved paper like the preview does (a saved paper-only edit wins) plus short answers, solution texts and the pictures of stimulus and solution. New `PaperSnapshotCodec.solutionTexts` (the TEXT solutions with their part label; the older functions are unchanged).
* New `PaperPdfSaver` (`ui/paper/PaperPdfSaver.kt`): one paper + mode + text size -> `PdfSaveResult.Saved(file)` or `Failed(Bengali reason)`. Checks the all-files permission first (nothing is written without it), makes `01. Pdfs/<category>` when missing, names the file `<short name> - <title>[ - উত্তরমালা|সমাধান].pdf` with " (২)", " (৩)" ... for an existing name (never replaces), writes into a temporary `.part` file and renames it when complete (removed again on any failure). H-2 will call it once for the preview's button and once per paper for the list's [PDF] button.
* Tests: `PdfPaperContentTest`, `PdfLineBreakerTest` (JVM); `PaperPdfSaverTest` (emulator, real database and real PDF opened again with PdfRenderer: file place and name, "(২)/(৩)", no permission writes nothing, missing paper fails, no `.part` left, empty paper = one page with its title, 60 questions = several pages with ink on each, the three copies differ in ink and in file name, a larger text size needs more pages). No Room schema change.
* Not compiled here (no Gradle / Android SDK in this environment): CI will show it.

## 0.2.74 - Create window, step H-1a FIX 2 (formula view measured like on the screens)
* CI of 0.2.73: JVM clean; instrumented 200 tests, 194 clean, the same 6 formula tests failed, now WITH the reason: "the view stayed 0x0 px after 600 ms" - the RaTeX view, created on the main thread and measured with "unspecified" sizes, gave no size at all, also after waiting.
* Fix 2: `PdfFormulaRenderer` now puts the view into a `HorizontalScrollView` with wrap-content, exactly as `RichLatexText` does on the screens, and measures with "at most" sizes (and, if that gives nothing, the bare view with "at most" sizes). If it still fails, the reason now also says what each way measured, whether the view is attached to a window, and lists the RaTeX view class's own methods and fields, so the library's way of working can be read from the CI report.

## 0.2.73 - Create window, step H-1a FIX 1 (formula bitmap on the main thread)
* CI of 0.2.72: JVM clean; instrumented 200 tests, 194 clean, 6 failed - all six were the formula tests of `PdfFormulaBanglaRiskTest`: `PdfFormulaRenderer.render` returned null (no bitmap). The Bengali glyph check, the broken-formula check and every older test passed.
* Cause (not proven, the report has no message): the RaTeX view was created and measured on the calling (background) thread and measured once. A view is made on the main thread on the screen. Fix: `PdfFormulaRenderer` now creates and measures the view on the MAIN thread and, when its size is still 0, waits up to 0.6 s in 50 ms steps and measures again. `render` is therefore a `suspend` function; new `renderDetailed` returns the reason when no bitmap can be drawn (`PdfFormulaOutcome`).
* The test now fails WITH the reason ("no bitmap for [...]: ..."), so if it still fails, the report says why. No other change.

## 0.2.72 - Create window, step H-1a (PDF: the risk check and the page-break rule)
* No screen changes. First half of step H-1 (PDF drawing and saving): the plan's first job, the risk check "do formulas and Bengali text come out right in a PDF drawn on a canvas?", and the pure page-break rule. The drawing of the whole paper and the saving come next (H-1b); the PDF buttons stay grey until H-2.
* New `PdfFormulaRenderer` (`ui/paper/PdfFormulaRenderer.kt`): draws a formula with the same RaTeX renderer the screens use, off screen into a bitmap (288 dpi, font scale 1, the formula's font size = the body text size in points), ready to be placed on a PDF page; a formula wider than the page is made smaller to fit; a formula RaTeX cannot read gives null (the PDF will print its source text instead). It does not depend on how the RaTeX view draws itself, only on the view drawing into an ordinary Canvas.
* New `PdfPagination` (`domain/paper/PdfPagination.kt`, pure Kotlin): a question never breaks in the middle; when it does not fit in the rest of the page the whole question goes to the next page; only a question taller than a page is cut, and only between two pieces (text line, formula, picture).
* New `PdfLayoutRules` (`domain/paper/PdfLayoutRules.kt`, pure Kotlin): A4 in points (595 x 842, margin 42), body text size 12 pt at 100 % following the preview's zoom steps, line height, gaps.
* Tests: `PdfPaginationTest`, `PdfLayoutRulesTest` (JVM); `PdfFormulaBanglaRiskTest` (emulator: the formula bitmap has ink and a sensible size, the size follows the font size, display vs inline, a too wide formula fits, a broken formula never crashes, the device has the Bengali glyphs, and a real PDF with Bengali text + a formula is written, opened again with `PdfRenderer` and its pixels checked: ink in the text and the formula area, nothing below or in the right margin). The test PDF is also copied to `Android/data/<app>/files/pdf-risk-check/risk.pdf` so it can be looked at. No Room schema change.

## 0.2.71 - Create window, step G (the A4 preview of a paper)
* Tapping a paper in the Create list now opens the new `PaperPreviewScreen`: a white A4-style sheet on a grey desk (always white paper with dark ink, also in the dark theme). It prints the title, subject line, time ("সময়"), full marks ("পূর্ণমান", only when declared), the note ("দ্রষ্টব্য"), then every question: Bengali number ("১।"), the stimulus once in a box, its pictures, and ক/খ/গ/ঘ with their marks, drawn with `RichLatexText` so formulas look as they will in the PDF. The footer shows the total of the question marks.
* Header: "A−" / "A+" change the text size in steps (80, 90, 100, 115, 130, 150, 175 %); it always starts at 100 % (not remembered). ⋮ menu: "সম্পাদনা" (opens the editor) and "মুছুন" (asks first; the bank's questions are never deleted). The PDF button is grey and without function until step H.
* The preview only READS the paper. It reads it again every time it comes back to the front (the screen gets its navigation entry as lifecycle owner), so a paper saved in the editor shows its new state at once; the old page stays on screen while it reloads.
* What is printed is what the paper holds now: a saved paper-only edit wins over the snapshot, and the card marks are the editor's own marks, else the paper-only marks, else the snapshot's sum (the editor's order). Part marks are printed only while the parts add up to the card's marks; after a marks change, or for a paper-only question text, a "মোট নম্বর: N" line is printed instead, so a wrong part mark is never shown. This follows the editor, which also prints a paper-only question text as one block.
* Navigation: `Routes.CREATE_PAPER` is now the preview; the editor has its own route `Routes.CREATE_PAPER_EDIT` (`Routes.createPaperEdit`). The new-paper form still opens the editor at once (questions are added there); the editor's Back goes to whatever opened it.
* New: `PaperPreviewRules` + `PaperPreviewTexts` (pure Kotlin, `domain/paper/PaperPreviewRules.kt`: text-size steps, numbering, part labels, when part marks are printed, header lines, footer), `PaperPreviewLoader` (reads a paper for the preview), `PaperPreviewViewModel`, `PaperPreviewScreen`.
* Page breaks are NOT in this step: the sheet is one continuous scroll. Real A4 page breaks come with the PDF (step H), because the preview and the PDF must use the same page size.
* Tests: `PaperPreviewRulesTest` (JVM); `PaperPreviewLoadTest` (emulator: details, one card per CQ with the parts in ক-খ-গ-ঘ order, paper order, a single question, editor marks, a saved paper-only edit, edited details, a missing paper, a deleted paper while the bank stays, and that loading changes nothing). No Room schema change.

## 0.2.70 - Create window, step F part 2 (the paper editor screen)
* The paper editor is a real screen now: tapping a paper in the Create list, or saving the new-paper form, opens `PaperEditorScreen` (the old builder stays reachable only through the ⋮ menu's "বর্তমান প্রশ্নপত্র নির্মাতা" until step I).
* It edits a DRAFT (`PaperEditorDraft`, pure Kotlin, `domain/paper/PaperEditorDraft.kt`) and writes it with ONE `savePaperEdits` ("সংরক্ষণ" in the header), so leaving with unsaved changes can be asked: Back, or the header arrow, shows "সংরক্ষণ করে বের হও / সংরক্ষণ ছাড়া বের হও / থাকো" when `isDirty()`; an open dialog takes Back first.
* One card per CQ (stimulus once, then ক/খ/গ/ঘ with their marks, pictures of the stimulus, "আগে ব্যবহৃত" warning). Per card: a marks box (Bengali or Latin digits), ↑ / ↓ (never into another section), "সম্পাদনা" (paper-only edit of question / stimulus / short answer / solution JSON; the bank's question never changes; an unchanged dialog makes no edit), "সমাধান দেখো" (solution text and pictures), "বাদ দাও" (asks first; the card is deleted at the save).
* Header strip: card count, sum of marks, and the marks-mismatch warning (a WARNING only, it never stops the save). A blank title, a declared total that is not a number, or a bad marks box blocks the save and shows its text.
* ⋮ menu "প্রশ্নপত্রের তথ্য": title*, subject line, time, note, full marks (empty = no total declared); "ঠিক আছে" puts them into the draft.
* Adding questions: the end of the list has "+ N টি নির্বাচিত প্রশ্ন যোগ করো" for the cards picked in the Type CQ / Chapter CQ tabs (the global selection of step D), or - with nothing picked - a "নির্বাচন করো" button that opens the collection. Added cards are one full CQ each (like step E), go to the end in the picked order, and the selection is emptied afterwards. This replaces the old "one part = one item" source list for the new editor.
* `PaperRepository.addCardsToPaper(paperId, cards)` -> `SharedDataDao.addCardItemsWithAssets`: all cards in ONE transaction (items + picture rows); a card deleted meanwhile throws `MissingQuestionException` and writes nothing; copied picture files are removed again on any failure. The row building of step E moved into one shared helper (`buildCardRows`, behaviour unchanged). The write is its own all-or-nothing step: the added cards count as saved in the draft, so adding alone is not an "unsaved change".
* `PaperSnapshotCodec`: `parts(json)` (ক/খ/গ/ঘ for the screen), `stimulusText(json)`. `PaperEditor.bn` is internal now (one number format for the editor).
* Tests: `PaperEditorDraftTest` (JVM: draft changes, dirty, blocking errors, move limits, remove, paper-only edits, request, added cards, texts); `PaperAddCardsTest` (emulator: order and sort order, one section, several cards, same card twice, deleted card, missing paper, and a draft that saves a paper together with the added cards). No Room schema change.

## 0.2.69 - Create window, step F part 1 (the editor's logic; the screen follows in part 2)
* Step F is split in two: part 1 (this version) is all logic with tests and changes no screen; part 2 builds the editor screen on it.
* `PaperEditor` (pure Kotlin, `domain/paper/PaperEditorRules.kt`): the editor works on a DRAFT and saves once, so "leave with unsaved changes?" can be asked and nothing is half-saved. Card marks (Bengali / Latin digits, decimal ok), the total of the cards that stay, move up / down (never into another section), remove, `isDirty` (order, removed cards, marks, paper-only edits, info boxes; spaces are not a change), blocking errors (blank title, declared total not a number), paper-only edit checks, the repository request, and the Bengali texts of the marks warning and the "আগে ব্যবহৃত" warning. **A marks mismatch is only a warning, never a blocker** (old app behaviour; before, `validatePaper` treated it as invalid).
* `PaperRepository.savePaperEdits(paperId, request)` -> `SharedDataDao.applyPaperEdits`: ONE transaction for title and details, removed cards, changed marks, paper-only edits and the new order (section by section). Returns false and writes nothing when the paper's cards are no longer exactly the editor's (changed elsewhere), or a value is bad (blank title, negative / NaN marks, a negative total, an unknown card). A write problem throws and rolls everything back. Pictures of removed cards are cleaned up after the save.
* `PaperRepository.loadPaperUsesOfQuestions(ids)` -> `SharedDataDao.papersUsingQuestion`: finds the papers that hold a question by the anchor columns OR by the parts listed in a card's snapshot (exact `instr` search, no wildcards). This closes the step E note: a card is now found by ANY of its parts, not only the first. `PaperSnapshotCodec.questionIds(json)` lists every part id of an item.
* Tests: `PaperEditorRulesTest` (JVM); `PaperEditorSaveTest` (emulator: one save changes order / marks / paper-only edit / details; the bank question is never changed; removed cards; empty paper; a paper changed elsewhere writes nothing; bad values write nothing; empty total; marks mismatch does not stop the save; a card is found by any part; two papers; a removed card no longer counts as used).
* No Room schema change (two queries and one transaction only). The screens are unchanged.
* (fix) `PaperEditorSaveTest`: duplicate helper functions (`items`, `create`, ...) made the emulator test source fail to compile (CI run: JVM 466/466 passed).

## 0.2.68 - Create window, step E (the new-paper form)
* Decision made before E (open point of plan v5): **one selected CQ card = one paper item**. The item holds a version 2 snapshot (`kind` `CQ_CARD`): the stimulus once, every part (ক, খ, গ, ঘ in that order, whatever the database order), marks = the sum of the parts. The top-level snapshot fields keep their version 1 meaning (`question` = all parts as text, `solutions` = all solution parts, now with the part label), so the editor, the preview and the PDF export keep working. The item's `type_cq_question_id` / `chapter_cq_question_id` is the first part (an anchor); the other parts are listed in the snapshot (`parts`). **No Room schema change.**
* `NewPaperFormRules` (pure Kotlin): the six boxes (title*, category*, subject line, note, time, full marks), defaults (title and note from the settings, time ২ ঘণ্টা ৩০ মিনিট, marks ৫০), marks in Bengali or Latin digits, an empty marks box = no total, checks and cleaned request.
* `PaperRepository.createPaperWithQuestions(request, cards)`: reads every selected card first (a card deleted meanwhile -> `MissingQuestionException`, nothing written), copies the picture files, then ONE transaction (`SharedDataDao.createPaperWithItems`) writes the paper, its default section, all items and picture rows. Any failure rolls back and removes the copied files. The picked order is kept; the same card twice is added once.
* `PaperSnapshotCodec`: `encodeCard`, `partCount`; schema version 2 (version 1 snapshots still read).
* `CreateScreen`: the sample form is gone. "+ নতুন প্রশ্নপত্র" (list title and bottom button) opens the real form as a dialog (empty paper); the banner's "+ তৈরি করো" opens it with the picked cards ("N টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে"). Category box with "+ নতুন ক্যাটাগরি"; errors show after the first save try; the chip's category is preselected. On success the selection is emptied and the paper opens in the editor (temporary builder until step F).
* `CreateViewModel`: `createPaper`, `addCategory`, `creating` (double-tap guard).
* Tests: `NewPaperFormRulesTest` (JVM); `PaperCreateFromSelectionTest` (emulator: one item per card, part order, marks sum, validation, picked order, metadata and short name, deleted card = nothing created, bad category / blank title, duplicate card); `DesignOnlyScreensTest` updated.
* Known, for step F: "আগে ব্যবহৃত" lookups use the anchor column only, so they find a card by its first part; step F must also search `parts` in the snapshot. The current builder's "add from source list" still adds one part per item.

## 0.2.67 - Create window, step D (global question selection)
* `SelectedQuestionRules` (pure Kotlin): `SelectedQuestionRef` = scope (TYPE_CQ / CHAPTER_CQ) + card key (`s-<stimulusId>` / `q-<questionId>`); toggle, add / remove many, prune, save / read as text, banner texts. One card = one CQ (ক/খ/গ/ঘ together).
* `SelectedQuestionStore` (`AppContainer.selectedQuestions`): the picked cards in picking order, saved in `app_metadata` (key `create:selected_questions`, no Room schema change); survives a tab change and an app restart; cards whose questions were deleted are dropped (`pruneMissing`).
* Type CQ list and Chapter CQ workspace: the card checkboxes now write to this global selection (before: local, lost when leaving the screen). The Type CQ counter / menu show the total over all lists. In Chapter CQ the bulk-delete button works only on the selected cards of the open chapter ("এই অধ্যায়ের নির্বাচিত মুছুন (N)").
* `CreateScreen`: the selected-questions banner is real (normal colours): "N টি প্রশ্ন নির্বাচিত আছে"; with nothing picked "নির্বাচন করো" opens the Type CQ tab. "+ তৈরি করো" stays grey until step E.
* `SharedDataDao`: four read-only existence queries. Tests: `SelectedQuestionRulesTest` (JVM), `SelectedQuestionStoreTest` (emulator). No Room schema change.

## 0.2.66 - Create window, step C (selection, copy / cut / paste, delete)
* `PaperSelectionRules` + `CreateActionTexts` (pure Kotlin): toggle / select all / prune, papers that really change category, Bengali messages.
* `CreateViewModel`: selection mode, copy / cut / paste (cut moves, copy makes independent papers), move to a category, delete. The clipboard lives in `AppContainer.paperClipboard`, so it survives a tab change.
* `CreateScreen`: ⋮ "প্রশ্নপত্র নির্বাচন করুন" and "পেস্ট করুন" work (only the folder-sync option is still grey); long press on a card starts selection; header "N টি নির্বাচিত" + "সব নির্বাচন"; bottom bar ক্যাটাগরি / কপি / কাট / ডিলিট (delete asks first); PDF stays grey until step H; real paste banner with ✕; Back leaves selection mode first. With "সব" chosen, paste asks for the category.
* Tests: `PaperSelectionRulesTest` (JVM); `DesignOnlyScreensTest` updated. No Room schema change.

## 0.2.65 - Create window, step B (the paper list works)
* `CreateListRules` (pure Kotlin): category chips with counts ("সব" first; empty system category hidden), selection fallback, card texts (marks, question count, Bengali date).
* `CreateViewModel`: all papers newest first, search by title / short name, category chip; reads only.
* `CreateScreen` replaces `CreateDesignScreen`: real cards in normal colours, working search box and chips, empty texts. The sample cards and chips are gone.
  Still grey (no function): the ⋮ options, selected-questions banner, "+ নতুন প্রশ্নপত্র", and the sample paste banner / bottom bar / form (steps C, D, E).
* A card tap opens that paper in the current builder (`create/paper/{categoryId}/{paperId}`; temporary until step G). The builder got a back arrow and no longer drops an opened paper before the list has loaded.
* Tests: `CreateListRulesTest` (JVM); `DesignOnlyScreensTest` updated. No Room schema change.

## 0.2.64 - Create window, step A (foundation, the screens do not change)
* (fix) `PaperListMoveCopyTest`: missing `forceFullSync` import.
* `PaperLabelRules`: short name = category name + "-" + Bengali running number (highest + 1); `createPaper` sets it; renaming a category keeps the numbers.
* `PaperRepository`: `observeAllPaperSummaries(query, categoryId)` (all categories, title / short name search, newest first), `movePapers`, `duplicatePapers` (items, paper-only edits, shared picture rows; all or nothing).
* `PaperClipboardRules` (copy / cut / paste state), `PdfExportFolder` (PDF folder `.../01. Pdfs/<category>`, file names, " (২)" rule), `AppSettings` default paper title and note.
* Tests: `PaperLabelRulesTest`, `PaperClipboardRulesTest`, `PdfExportFolderTest` (JVM); `PaperListMoveCopyTest`, `AppSettingsTest` (emulator). No Room schema change.

## 0.2.63 - step 8 fix 2
* CqImportEndToEndTest: a saved CQ always carries the four parts; q02 has text only in গ. App code unchanged.

## 0.2.62 - step 8 fix
* CqImportEndToEndTest: board tags are one per board-year pair (DHA 2022, DHA 2023, RAJ 2021); the test expected one per board. App code unchanged.

## 0.2.61 - step 8 (create from folder, finishing)
* End-to-end JVM test on the shipped sample (folder -> check -> board decisions -> preview -> saver): picture order, placements, solution order,
  missing / unused / upper-case picture names, board drop and map.
* README, CHANGELOG, sample picture folder (`Sample_Create_QA_Folder.zip`).

## 0.2.60 - step 7ক
* AI instruction + sample JSON shipped in the app (assets); header button "এআই নির্দেশ": save into the import folder, copy, share.

## 0.2.59 - step 7-2
* "যুক্ত করুন": real save with picture import (same sha256 stored once), progress, result message, duplicate warnings.

## 0.2.58 - step 7-1
* Save orchestration (`CqImportSaver`), duplicate search, result texts.

## 0.2.5x and earlier (steps 1-6)
* Menu entry, JSON parser, folder reader + picture matcher, draft adapter, board rules, preview page, new-board panel, remove and edit from preview.

## ফোল্ডার থেকে প্রশ্ন: প্রশ্ন-ভিত্তিক এআই নোট
- প্রিভিউয়ের প্রতিটি প্রশ্নের "সম্পাদনা"-র বাম পাশে লাল ইনফো (i) বাটন (শুধু যে প্রশ্নের এআই নোট আছে); চাপলে ছোট তথ্য-পপওভারে ওই প্রশ্নের নোট। পাতার উপরের এআই নোট আগের মতোই।
- এই প্রশ্নগুলোর সম্পাদনা এডিটরে "প্রশ্ন সম্পাদনা" লেখা নেই; জায়গায় একই লাল ইনফো বাটন। মূল অ্যাপের এডিটর অপরিবর্তিত।

## সূত্র: একবার আঁকা সূত্র ক্যাশে রাখা
- প্রতিটি সূত্র প্রথমবার আঁকার পর বিটম্যাপ হিসেবে ক্যাশে থাকে (`FormulaBitmaps.kt`)। তালিকায় স্ক্রল করে ফিরলে বা ট্যাব বদলে ফিরলে সূত্র প্রথম ফ্রেমেই চূড়ান্ত সাইজে দেখায়; আশপাশের লেখা নড়ে না।
- কোনো সূত্র বিটম্যাপে আঁকা না গেলে আগের লাইভ RaTeX ভিউ ব্যবহার হয় (আগের আচরণ)।

## সূত্রের পর লেখা নিচের লাইনে ভেঙে যাওয়া (দ্রুত সমাধান)
- যে লাইনে সূত্র আছে, তার সাধারণ লেখা এখন শব্দ ধরে ভেঙে FlowRow-তে বসে (`splitProseForFlow`), তাই সূত্রের পাশে যতটুকু জায়গা আছে ততটুকুতে লেখা শুরু হয়ে শব্দের মাঝে লাইন ভাঙে।
- সূত্র ছাড়া লাইন আগের মতোই একটা Text।


## 2026-12-10 — v0.2.117 Chapter CQ partial source patch

- Added Chapter shared New/Edit/Detail route wiring, canonical draft scope mapping and Chapter image scope.
- Routed Global Search Chapter results to the new detail route.
- Added source for migrating legacy v1/v2 backup database copies through Room 1→2→3 migrations.
- Added draft mapping JVM test source and legacy backup migration Android test source.
- **Not release-ready:** Gradle/Android tests were not run in this environment; UI Paging, atomic clipboard, device parity/performance and real backup archive/media acceptance remain open.

## 2026-12-10 — v0.2.126 Chapter CQ draft-owner scope guard

- Fixed the invalid `else ->` branch in `AppContainer.editorDrafts.ownerExists` and added the missing `ChapterCqDraftOwnerGuard` import.
- Centralized scope routing in `ChapterCqDraftOwnerGuard.ownerExistsForScope`; Chapter CQ validates a live owner while Type CQ retains its prior behavior.
- Added Android regression-test source for Type CQ pass-through, ghost Chapter rejection and live Chapter owner retention.
- Added and ran a pre-CI static source gate: 380 Kotlin source files scanned for misplaced `else ->`; new import targets, DAO declarations, tests and delivery identity checked. PASS.
- Gradle compile/JVM/Android tests were not run because the wrapper could not download Gradle 8.14.3 (network DNS failure). Room schema unchanged (3). Not release-ready pending CI and remaining project gates.


## 2026-12-10 — v0.2.127 Chapter CQ data-integrity audit fixes

- Legacy single-question duplicate and shared-stimulus detach now copy stimulus image, board/year and stimulus-category relations together; cloned relations are read back inside the Room transaction.
- Existing archived question/stimulus category links can be retained during edit and copied from an existing card, while new unlinked archived category assignments remain rejected.
- Added six Chapter CQ Android regression-test sources for duplicate/detach metadata and archived-category behavior. These tests have not been run locally.
- Added `scripts/check_chapter_cq_data_integrity.py`; both Chapter CQ pre-CI static gates passed across 380 Kotlin files and 103 inventory paths (23,883 lines).
- versionCode 132; versionName `0.2.127-chapter-cq-data-integrity-audit-fixes`; Room schema remains v3.
- Gradle compile, tests, assembly and phone checks remain NOT RUN because the Gradle 8.14.3 distribution could not be downloaded (`UnknownHostException: services.gradle.org`). Not release-ready pending CI and the remaining project gates.
