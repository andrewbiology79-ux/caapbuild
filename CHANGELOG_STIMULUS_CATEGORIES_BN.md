# উদ্দীপক ক্যাটাগরি Dropdown — Step 3 / B2

তারিখ: ২৮ নভেম্বর ২০২৬  
বেস: `QuestionBank_EditorLog_SaveFix_Full.zip` (versionCode 50 / versionName 0.2.45-profile-categories)  
নতুন source version: `0.2.46-stimulus-categories` (versionCode 51)

## বাস্তবায়নের সারাংশ

- `type_cq_stimulus_category_links` নামে আলাদা Room Entity/SQLite table যোগ হয়েছে। এটি একই `type_cq_question_categories` catalog ব্যবহার করে, কিন্তু আগের `type_cq_question_category_links` (প্রতি দাগের category) অক্ষত রাখে।
- Type CQ card ribbon-এ “উদ্দীপক ক্যাটাগরি” dropdown যোগ হয়েছে। একাধিক active category checkbox দিয়ে বাছা যায়; tap করলেই সংরক্ষণ হয়। বাছা নাম এক লাইনে comma-separated থাকে এবং জায়গা কম হলে horizontal swipe করা যায়; scrollbar দেখানো হয় না। নির্বাচন ফাঁকা হলে placeholder থাকে।
- Archived category নতুন করে যোগ করা যায় না। আগে লিংক থাকলে তা দৃশ্যমান থাকে এবং uncheck করে সরানো যায়।
- উদ্দীপকবিহীন একক প্রশ্নের কার্ডে একই নিয়ন্ত্রণ ওই প্রশ্নের নিজস্ব বিদ্যমান category link-গুলো পরিবর্তন করে; নতুন stimulus-link row তৈরি করে না।
- Editor-এর বিদ্যমান per-question category selector-এর label “দাগের ক্যাটাগরি” করা হয়েছে। Chapter CQ editor-এর selector অপরিবর্তিত।
- `SavedGroup.stimulusCategoryIds`, create/save snapshot এবং repository/ViewModel/Card flow যুক্ত হয়েছে। Topic list-এর সব stimulus-category link এক batch query-তে লোড হয়; প্রতিটি card-এর জন্য আলাদা category query নেই।
- Group duplicate করলে stimulus-এর category links-ও কপি হয়। Stimulus delete হলে FK cascade নতুন link rows মুছে দেয়। Category reassign/archive workflow-এ stimulus links-ও target category-তে স্থানান্তরিত হয়। Backup archive format পরিবর্তন করা হয়নি; এটি database snapshot নেয়, ফলে নতুন table-ও snapshot-এর অংশ হবে।
- rapid repeated taps-এর save request ViewModel-এ serial করা হয়েছে, যাতে database write tap-এর ক্রম অনুসরণ করে।

## Database পরিবর্তন

- Room database version `1 → 2`; `MIGRATION_1_2` নতুন relation table ও index যোগ করে। পুরোনো question links বা অন্য table drop করে না।
- `database/QuestionBank_SQLite_Schema_v1_2.sql` নতুন canonical schema; `database/migrations/1_to_2_stimulus_category_links.sql` migration DDL আলাদাভাবে রাখা হয়েছে। v1.1 schema historical source হিসেবে অক্ষত।
- Room Entity সংখ্যা 35 → 36। `app/schemas/.../2.json` KSP/Room compile থেকে তৈরি হওয়া এখনো বাকি; পুরোনো `1.json` মুছে বা হাতে এডিট করা হয়নি।
- app versionCode/versionName: `51 / 0.2.46-stimulus-categories`।

## যোগ করা/পরিবর্তিত টেস্ট

- Android integration test source যোগ হয়েছে: stimulus category persist + card load + duplicate, single-question category control, archived category retain/reject-new behavior, category reassignment এবং card delete cascade। Domain rule test-এ blank/duplicate stimulus-category ID-ও পরীক্ষা করার case যোগ হয়েছে।
- Canonical SQL inventory/parity test 36 Room entities ও schema version 2 প্রত্যাশা করে।
- টেস্টগুলো source-এ যোগ হয়েছে, কিন্তু এই environment-এ Gradle/KSP চালানো যায়নি; তাই কোনো Kotlin/Room compile, unit test, instrumentation test বা APK build PASS দাবি করা হচ্ছে না।

## সীমাবদ্ধতা ও পরবর্তী যাচাই

- Source review এবং SQLite DDL/migration replay আলাদাভাবে করা হয়েছে; Android runtime verification নয়।
- KSP চালিয়ে `app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/2.json` generate/commit করতে হবে এবং Room schema parity + সম্পূর্ণ unit/instrumentation suite চালাতে হবে।
- ফোনে ribbon width, বহু/দীর্ঘ বাংলা category name, checkbox touch behavior, menu placement, archived chip state, light/dark contrast এবং দ্রুত একাধিক category tap পরীক্ষা করতে হবে।
- বর্তমান restore flow Room identity hash কঠোরভাবে মেলায়। তাই schema v1-এর পুরোনো `.qbbak`/raw DB backup schema v2 app-এ restore গ্রহণ করবে না; নতুন v2 backup তৈরি করতে হবে। আগের installed v1 database স্বয়ংক্রিয় `1 → 2` migration পাবে।
- Step 3-এ E2 category filter, E1 vector search icon, D clipboard/bulk workflow, C Concept feature এবং B10 Concept button করা হয়নি।

**Status: SOURCE IMPLEMENTED — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED.**

## মাইগ্রেশন index-নাম সংশোধন (২৮ নভেম্বর ২০২৬, কোড পর্যালোচনার পর)

- সমস্যা: `type_cq_stimulus_category_links`-এর index entity-তে নামহীন, তাই Room প্রত্যাশা করে `index_type_cq_stimulus_category_links_category_id_stimulus_id`। কিন্তু `MIGRATION_1_2` ও migration SQL তৈরি করছিল `idx_type_cq_stimulus_category_links_category`। Room migration-এর পর index নাম যাচাই করে, তাই v1 থেকে আপগ্রেডে "Migration didn't properly handle" ক্র্যাশ হতো। নতুন ইনস্টলে সমস্যা ছিল না।
- সংশোধন: `QuestionBankDatabase.kt`-এর `MIGRATION_1_2` এবং `database/migrations/1_to_2_stimulus_category_links.sql`-এ নাম এখন Room-এর নামের সমান।
- নতুন JVM টেস্ট `MigrationIndexNameTest`: Kotlin migration ও standalone SQL দুটোতেই Room-নাম আছে এবং পুরোনো `idx_` নাম নেই, তা পরীক্ষা করে। টেস্টটি এখানে চালানো যায়নি (Gradle নেই)।
- SQLite replay (Python): v1 schema + সংশোধিত migration চালিয়ে দেখা হয়েছে, index-টি Room-নামে তৈরি হয়।
- Canonical v1.2 SQL-এর `idx_...` নাম অপরিবর্তিত; fresh install Room-এর নামে টেবিল বানায় এবং parity test শুধু column/unique মেলায়।
- এখনো বাকি: `2.json` generate (KSP/CI), এবং `MigrationTestHelper` দিয়ে সত্যিকারের v1 → v2 migration instrumentation test।

**Status: SOURCE FIXED — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED.**

## CI ও instrumented ফলাফল (২৮ নভেম্বর ২০২৬)

- CI: clean। KSP-জেনারেটেড `2.json` (version 2, ৩৬ entity) এখন সোর্সে আছে; এতে index নাম `index_type_cq_stimulus_category_links_category_id_stimulus_id`, যা migration সংশোধনের সাথে মেলে।
- Instrumented: ১১৮ টেস্টের ১টি ফেল — `RoomRuntimeTest.installedObjectsMatchInstaller` (expected 35, actual 36)। কারণ: টেস্ট পুরোনো ৩৫ টেবিল ধরে ছিল; Step 3-এ ৩৬তম টেবিল যোগ হয়েছে, তাই ৩৬ সঠিক।
- সংশোধন: assertion `36L` করা হয়েছে; production code অপরিবর্তিত। সংশোধনের পর আবার চালানো হয়নি।

**Status: CI CLEAN — INSTRUMENTED 117/118 → TEST FIXED, RERUN PENDING — NOT DEVICE-VERIFIED.**

## তৃতীয় Deep Static Review অনুযায়ী সংশোধন (২৮ নভেম্বর ২০২৬) — 0.2.47-stimulus-categories-review-fix (versionCode 52)

রিপোর্ট: `docs/QuestionBank_Step3_B2_Third_Deep_Static_Review_BN.txt`

- **Finding 1 (P1, data-loss)**: `CategoryDataDao.reassignAndArchiveType()` এখন link সরানোর আগে ওই category-র প্রশ্ন ও উদ্দীপকের `updated_at` touch করে (একই transaction)। এর সঙ্গে (রিপোর্টের বিকল্প B) `observeGroups()` এখন প্রশ্ন-category link ও উদ্দীপক-category link table-ও সরাসরি observe করে (`observeCategoryLinksOfTopic`, `observeStimulusCategoryLinksOfTopic`), তাই শুধু link বদলালেও কার্ড নতুন category ID পায়। `sort_order` অপরিবর্তিত, তাই তালিকার ক্রম বদলায় না।
- **Finding 2**: নতুন instrumented test — `liveGroupsFlowReloadsStimulusCategoryIdsAfterReassign`, `liveGroupsFlowReloadsSingleQuestionCategoryIdsAfterReassign`, `reassignTouchesParentRowsButKeepsTheListOrderAndLinks`। collector চালু রেখে A→B reassign করে একই Flow থেকে B আসে কি না দেখে।
- **Finding 3**: `BackupRestoreTest.stimulusCategoryLinksSurviveSnapshotAndRestore` — snapshot ফাইল (plain driver) ও restore-এর পর (Room) stimulus_id/category_id/assigned_at সারি হুবহু মেলে কি না পরীক্ষা করে।
- **Finding 4/5**: canonical `QuestionBank_SQLite_Schema_v1_2.sql`-এ index নাম এখন Room-এর নামের সমান (`index_type_cq_stimulus_category_links_category_id_stimulus_id`)। `MigrationIndexNameTest`-এ canonical SQL ও `2.json` নামের test যোগ।
- **Finding 6**: `2.json` আগের ধাপেই KSP থেকে তৈরি হয়ে সোর্সে আছে — এই ZIP-এ উপস্থিত (খোলা blocker নেই)।
- **Finding 7**: নতুন `RoomMigration1To2Test` (`MigrationTestHelper`): v1 Room DB-তে নমুনা data → বাস্তব `MIGRATION_1_2` → Room validation against `2.json` → পুরোনো সারি অক্ষত, নতুন table/index/FK/cascade ঠিক। এজন্য `app/build.gradle.kts`-এ `androidx.room:room-testing` ও `androidTest` assets-এ `schemas/` যোগ হয়েছে।
- **Finding 8 (নীতি)**: v1 backup স্বয়ংক্রিয়ভাবে v2-তে migrate করা হয়নি (সিদ্ধান্ত মালিকের)। আপাতত restore বাতিল থাকে, তবে বার্তায় এখন backup-এর schema সংস্করণ ও "নতুন ব্যাকআপ তৈরি করুন" নির্দেশ আছে।
- Version: versionCode 51 → 52, versionName `0.2.47-stimulus-categories-review-fix`।

**Status: SOURCE FIXED — NOT COMPILED / NOT TESTED (CI ও instrumented rerun বাকি) / NOT DEVICE-VERIFIED.**

### CI/instrumented rerun (२८ नভেম্বর ২০২৬): ১২৩ টেস্টের ১টি ফেল
- CI clean। Instrumented: ১২২ পাস (নতুন live-Flow ও backup round-trip টেস্টসহ), ১ ফেল — `RoomMigration1To2Test`: `AbstractMethodError ... GeneratedSerializer.typeParametersSerializers()`।
- কারণ: `room-testing` dependency kotlinx-serialization 1.7.3-এর সঙ্গে runtime-এ সংঘর্ষ করেছে; production code বা migration ভুল ছিল না।
- সংশোধন: `room-testing` সরানো হয়েছে। টেস্ট এখন `1.json` থেকে (createSql, indices, setupQueries, v1 identity hash, user_version 1) version-1 database বানিয়ে `Room.databaseBuilder + MIGRATION_1_2` দিয়ে খোলে; Room নিজেই migration-পরবর্তী schema validate করে। পুরোনো সারি, নতুন table/index/cascade assert করা আছে।
- Status: rerun বাকি।

### androidTest compile সংশোধন (২৮ নভেম্বর ২০২৬)
- CI: clean। androidTest compile ফেল: `RoomMigration1To2Test.kt` ১০৫–১০৯ লাইনে `PooledConnection`-এ `execSQL` (receiver type mismatch)।
- সংশোধন: writer block-এ প্রজেক্টের নিজস্ব `PooledConnection.exec()` ব্যবহার। Production code অপরিবর্তিত। Rerun বাকি।

### Recheck সমস্যা-তালিকা অনুযায়ী সংশোধন (২৮ নভেম্বর ২০২৬)
- Item 1 (migration test API): আগের ধাপেই `MigrationTestHelper`/`SupportSQLiteDatabase` পথ বাদ; টেস্ট এখন Room builder + `MIGRATION_1_2` (SQLiteConnection) ব্যবহার করে। Rerun বাকি।
- Item 2: `gradlew` 755 (executable) — ZIP-এ permission যাচাই করা।
- Item 7: একক প্রশ্নের (উদ্দীপকবিহীন) কার্ডে dropdown placeholder এখন “দাগের ক্যাটাগরি”; উদ্দীপকযুক্ত কার্ডে “উদ্দীপক ক্যাটাগরি”।
- Item 11/12: CI-তে androidTest compile ও release assemble এখন blocking (`continue-on-error` সরানো)।
- অপরিবর্তিত/বাকি: Item 8 (touch target), 9 (সিরিয়াল label — মালিকের সিদ্ধান্ত), 10 (performance benchmark), 13, 14–20 (feature/ফোন acceptance)।

### Profile > অ্যাপ তথ্য: সোর্স ফাইলের নাম (২৮ নভেম্বর ২০২৬) — 0.2.48-profile-source-info (versionCode 53)
- Profile-এর "অ্যাপ তথ্য" কার্ডে দুটি লাইন যোগ: "সোর্স ZIP ফাইল: QuestionBank_Step3_StimulusCategories_ReviewFix5_Source.zip" ও "প্ল্যান টেক্সট ফাইল: QuestionBank_TypeCQ_Full_Plan_Updated_2026-11-28_ReviewFix5_BN.txt"।
- নাম দুটি `app/src/main/java/com/questionbank/app/AppSourceInfo.kt`-এ আছে; নতুন ZIP/প্ল্যান দিলে এই দুই নাম হালনাগাদ করতে হবে।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED।

## ReviewFix6 — কার্ড UI সংশোধন (২৮ নভেম্বর ২০২৬)
- রেটিং ব্যাজ: "৩★"/"৪★" ফরম্যাট (খালি তারা ও মাঝারি/চ্যালেঞ্জিং বাদ), Chapter CQ-র মতোই।
- সমাধান দেখো সারি: বোর্ড চিপের প্রথম লাইন বাটনের সাথে একই উচ্চতায়; ডান থেকে বামে বাড়ে, বাটন পর্যন্ত এলে নিচের লাইনে নামে।
- উপরের সারি: প্রশ্নপত্রের ক্যাটাগরি এক লাইনে (বেশি হলে স্ক্রল); বোর্ড চিপ তার ডানে, জায়গা না থাকলে নিচের লাইনে।
- উদ্দীপক ক্যাটাগরি ড্রপডাউন আগের মতোই চেকবক্স থেকে রেটিং পর্যন্ত পুরো জায়গা নেয় (রেটিং ছোট হওয়ায় বেশি জায়গা পায়)।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED।
- Profile > অ্যাপ তথ্য: ZIP নাম QuestionBank_Step3_StimulusCategories_ReviewFix6_Source.zip, প্ল্যান টেক্সট নাম QuestionBank_TypeCQ_Full_Plan_Updated_2026-11-28_ReviewFix6_BN.txt। Version 0.2.49-card-ui-fix / versionCode 54।
- GitHub Actions: android-instrumented.yml এখন push/pull_request-এও স্বয়ংক্রিয় চলে (হাতে চালানোও থাকল)। ডিফল্ট benchmark ২০০০০ সারি, API 34; একই branch-এ নতুন push এলে পুরোনো চলমান run বাতিল (concurrency)।

## ReviewFix7 — পুরোনো অ্যাপের মতো বোর্ড নাম ও দাগের বিন্যাস (২৮ নভেম্বর ২০২৬)
- বোর্ড চিপ: ইংরেজিতে কোড + apostrophe + সালের ২ অঙ্ক (যেমন DHA'26, BB'23); আগে "DHA ২৬" ছিল। Type CQ কার্ড (উপরের সারি ও সমাধান-সারি) এবং একই TagChipRow ব্যবহারকারী Chapter CQ কার্ডে প্রযোজ্য।
- দাগ: "গ. · ৩ নম্বর" শিরোনাম বাদ; "গ." বামের সরু কলামে, প্রশ্নের লেখা ঠিক তার পাশ থেকে শুরু (পুরোনো অ্যাপের মতো)। কার্ডে নম্বর দেখানো হয় না (ডাটা অক্ষত)।
- Profile অ্যাপ তথ্য: ZIP/প্ল্যান নাম ReviewFix7; Version 0.2.50-card-legacy-look / code 55।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED।

## ReviewFix8 (২৮ নভেম্বর ২০২৬)
- দাগের অক্ষর ("গ.") ও প্রশ্নের লেখার মাঝের ফাঁক কমানো (৬dp→৩dp, সর্বনিম্ন কলাম ২২dp→১৬dp)।
- "রেফারেন্স ডেটা" বিষয়-তালিকার উপরের বাটন থেকে সরিয়ে Profile-এ নতুন কার্ড "রেফারেন্স ডেটা" (ProfileScreen.onOpenReferences → Routes.REFERENCE_HOME)। স্ক্রিন নিজে অপরিবর্তিত।
- Profile অ্যাপ তথ্য: ZIP/প্ল্যান নাম ReviewFix8; Version 0.2.51-reference-in-profile / code 56।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED।

## ReviewFix9 (২৮ নভেম্বর ২০২৬)
- দাগের অক্ষর ("ক.") ও প্রশ্নের লেখার ফাঁক আরও কমানো: সর্বনিম্ন কলাম ১৬dp→১৪dp (spacing ৩dp অপরিবর্তিত)। পুরোনো অ্যাপে অক্ষরের শুরু থেকে লেখার শুরু ≈২০dp; এখন ≈১৭dp।
- উদ্দীপক ক্যাটাগরির লেখার রং: মালিক বললেন পরে করা হবে — এই ধাপে করা হয়নি।
- Profile অ্যাপ তথ্য: ZIP/প্ল্যান নাম ReviewFix9; Version 0.2.52-letter-gap / code 57।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED।

## ReviewFix10 (২৯ নভেম্বর ২০২৬)
- **E1 আইকন:** 🔍 emoji ও "✕" লেখার বদলে Canvas-আঁকা vector আইকন (খুঁজুন, মুছুন, ফিল্টার ফানেল)। নতুন লাইব্রেরি লাগেনি। ফাইল: `ui/components/AppIcons.kt`।
- **E2 ফিল্টার:** হেডারে ফিল্টার আইকন (সক্রিয় ফিল্টার সংখ্যার ব্যাজসহ), তার ডানে খুঁজুন, তারপর ⋮। ফিল্টারে চাপলে bottom sheet: সাজান (ডিফল্ট ক্রম / রেটিং বেশি আগে / মোট নম্বর বেশি আগে / প্রশ্নের ধরন), বোর্ড, সাল, দাগের ক্যাটাগরি, উদ্দীপকের ক্যাটাগরি (নতুন), রেটিং, প্রশ্নের ধরন, "সব ফিল্টার মুছুন" (সাজান মোছে না)।
- ফিল্টার এখন সার্চ-বাক্স ছাড়াই চলে এবং সার্চ বন্ধ করলেও থাকে (`closeSearch` আর ফিল্টার মোছে না; ফলাফল দেখানো `searchOpen`-এর ওপর নির্ভর করে না)। সার্চ বাক্সের নিচে আর চিপ-সারি আসে না।
- উদ্দীপকের ক্যাটাগরি ফিল্টার: উদ্দীপকওয়ালা কার্ডে উদ্দীপকের লিংক, উদ্দীপকবিহীন একক প্রশ্নে ওই প্রশ্নের নিজের লিংক (কার্ডের ড্রপডাউনের মতোই)। `BoardFilter.stimulusCategoryId`, `QuestionSearchRules.filterByBoards`।
- আগের "ক্যাটাগরি" ফিল্টারের নাম এখন "দাগের ক্যাটাগরি"।
- সাজান: `domain/question/CardSort.kt` (স্থিতিশীল sort)। ViewModel-এ `sort`, `changeSort`, `clearFilter`।
- **⋮ মেনু (শুধু তালিকা, function নেই):** হেডার ⋮-এ ৮টি অপশন (JSON পেস্ট, সব নির্বাচন, নির্বাচিত কপি/কাট/ডিলিট (N টি), পেস্ট, ফোল্ডার সিঙ্ক দুটি) এবং কার্ড ⋮-এ কাট, এর পরে পেস্ট, এর আগে পেস্ট — সবই ধূসর ও নিষ্ক্রিয় (`NotYetMenuItem`)। কার্ডের Edit, রেফারেন্স, কপি, ডিলিট অপরিবর্তিত।
- নতুন JVM টেস্ট: `CardSortAndFilterTest`।
- Profile অ্যাপ তথ্য: ZIP/প্ল্যান নাম ReviewFix10; Version 0.2.53-filter-and-menus / code 58।
- Status: SOURCE EDIT — NOT COMPILED / NOT TESTED / NOT DEVICE-VERIFIED।

