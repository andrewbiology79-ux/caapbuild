# ফোল্ডার থেকে প্রশ্ন তৈরি কর — অগ্রগতি (পরিকল্পনা ২০২৬-১১-২৯)

**অবস্থা: ধাপ ১–৪ক CI-তে পাস (রান #১১৯: ইউনিট ৩০৬/৩০৬, ইনস্ট্রুমেন্টেড ১২৪/১২৪)। ধাপ ৫ লেখা হয়েছে — কম্পাইল/CI/ফোনে এখনো যাচাই হয়নি** (এই পরিবেশে Kotlin/Gradle নেই)।

## ধাপ ১ — মেনু
- `TypeCqHeaderMenu.kt`: "ফোল্ডার থেকে সিঙ্ক করুন" → "ফোল্ডার থেকে প্রশ্ন তৈরি কর"।
- নতুন ঐচ্ছিক প্যারামিটার `onCreateFromFolder`। দেওয়া থাকলে ঐ বিকল্প সক্রিয় (ধূসর নয়); `null` হলে আগের মতো ধূসর। উইন্ডো ধাপ ৩–৫ এ আসবে, তাই `QuestionListScreen` এখনো কিছু পাঠায় না।
- টেস্ট: `CardSortAndFilterTest.headerMenuListsEightOptionsWithTheSelectedCount` (লেবেল ও ক্রম)।

## ধাপ ২ — JSON মডেল, পার্সার, যাচাই (বিশুদ্ধ Kotlin)
নতুন প্যাকেজ `domain/cqimport/`:
- `MiniJson.kt` — নিজস্ব কড়া JSON পাঠক (Android-এর org.json JVM টেস্টে স্টাব, তাই ব্যবহার হয়নি; নতুন ডিপেন্ডেন্সিও লাগেনি)। ভুল হলে লাইন/কলামসহ বাংলা বার্তা। একক ব্যাকস্ল্যাশ (`\sqrt`) = ভুল; `\frac`/`\theta` JSON-এ বৈধ escape, তাই পরে সতর্কতা।
- `CqImportModels.kt` — `ImportDocument`, `ImportQuestion`, `ImportStimulus`, `ImportSub`, `ImportIssue` (ERROR/WARNING) ইত্যাদি।
- `CqImportParser.kt` — অংশ ৫-এর ভুল/সতর্কতা, `reference` (লেখা বা অবজেক্ট → এক লাইন), `_images_needed`/`_issues` পড়া, `summary()` ("১২টি প্রশ্ন, ৩টিতে ভুল, ২টিতে সতর্কতা")।

## ধাপ ৩ — ফোল্ডার পাঠক + ছবি-ম্যাচার (বিশুদ্ধ Kotlin, java.io.File)
- `FolderImageMatcher.kt` — শুধু নামের উপর কাজ: বড়/ছোট হাতের অক্ষর ও বাংলা Unicode-রূপ (NFC) উপেক্ষা করে মেলায়। ফোল্ডারে ছবি না থাকা, একই নামে একাধিক ফাইল, png/jpg/jpeg/webp ছাড়া ধরন, নষ্ট ছবি = ওই প্রশ্নে ভুল। কোনো প্রশ্ন ব্যবহার করেনি এমন ফোল্ডার-ছবি = ফাইল-স্তরের সতর্কতা।
- `CqImportFolder.kt` — `DEFAULT_PATH` এক জায়গায় (`/storage/emulated/0/Download/00. QB Collection SQL/00. Create QA`)। ফোল্ডার নেই / ফোল্ডার নয় / পড়া যায় না / JSON নেই / একাধিক JSON / JSON ভুল — প্রতিটির স্পষ্ট বার্তা (কোন পথে খোঁজা হয়েছে সহ)। সফল হলে `Loaded(jsonFile, document, images)`; `images` = JSON-নাম-কী → আসল `File` (ধাপ ৪ ও ৭ ব্যবহার করবে)।
- ছবি নষ্ট কিনা: ডিফল্ট শুধু খালি ফাইল ধরে; আসল ডিকোড-পরীক্ষা (BitmapFactory, bounds-only) `isReadable` হুকে ধাপ ৫-এর Android স্তর থেকে দেওয়া হবে।
- অনুমতি (MANAGE_EXTERNAL_STORAGE) যাচাই ও সেটিংসে যাওয়ার বোতাম ধাপ ৫-এ (Android লাগে)।
- টেস্ট: `FolderImageMatcherTest`, `CqImportFolderTest` (TemporaryFolder)।

### এখনো বাকি (পরের ধাপে)
- বোর্ড নাম ↔ ক্যাটালগ মেলানো ও "নতুন বোর্ড" (ধাপ ৫, অংশ ১৩.২)।
- ডুপ্লিকেট-প্রশ্ন সতর্কতা (ধাপ ৭, ডাটাবেস লাগে)।
- লেখাহীন দাগে "লেখা ছাড়া সংরক্ষণ হবে না" সতর্কতা দেওয়া আছে; উদ্দীপক ছাড়া রেফারেন্সের জায়গা (অংশ ১৩.১) ধাপ ৪-এ কোড দেখে যাচাই হবে।

### টেস্ট
- `MiniJsonTest`, `CqImportParserTest` (নতুন)।
- `app/src/test/resources/AI_Instruction_Sample.json` — নির্দেশ-ফাইলটিই পার্সারে পাস করে: ০ ভুল, ০ সতর্কতা (অংশ ১২.৬)।


## ধাপ ৪ — খসড়া রূপান্তর (CI পাস, রান #১১৮)
- `CqImportDraftAdapter.kt`: `ImportQuestion` → `ImportDraft` (ভেতরে বিদ্যমান `DraftText`), ছবি = ফাইল-রেফারেন্স (`pending-file:`), `toGroupInput` = `QuestionEditorViewModel.save`-এর অনুরূপ, `withImportedImages` (ধাপ ৭-এর জন্য)।
- লেখাহীন দাগ খসড়া থেকে বাদ; কোনো দাগেই লেখা না থাকলে ভুল (প্রশ্ন যুক্ত হবে না)।
- টেস্ট: `CqImportDraftAdapterTest` (২০)।

## ধাপ ৪ক — বোর্ড-নিয়ম ও মেলানো (CI পাস, রান #১১৯)
- `BoardRules.customBoardName/customBoardCode/boardMatchKey` (নতুন বোর্ডের নামই কোড); পুরনো `cleanCode` ও `addCustomBoard(code, name)` অপরিবর্তিত।
- `CqImportBoards.kt`: কোড বা নাম দিয়ে মেলানো, "নতুন বোর্ড" তালিকা (প্রশ্ন-গণনাসহ), কাছাকাছি নাম, সিদ্ধান্ত (`MapTo`/`Drop`), `resolver`।
- `TypeCqQuestionRepository.addBoardByName(name)`।
- টেস্ট: `CqImportBoardsTest` (১৫), `BoardNameRulesTest` (৫), instrumented `QuestionBoardTest` +১।

## ধাপ ৫ — প্রিভিউ পাতা (লেখা হয়েছে; কম্পাইল/CI/ফোনে যাচাই বাকি)
শুধু পড়া: ডাটাবেসে কিছুই লেখা হয় না।
- **মেনু:** "ফোল্ডার থেকে প্রশ্ন তৈরি কর" এখন সক্রিয়; চাপলে নতুন রুট `type_cq/topics/{topicId}/questions/import` (নিচের ট্যাব-বার লুকানো)।
- **অনুমতি:** সব-ফাইলের অনুমতি না থাকলে বার্তা + "সেটিংসে যান"; ফিরে এলে (ON_RESUME) ফোল্ডার নিজেই আবার পড়া হয়। নতুন কোনো অনুমতি লাগেনি।
- **একাধিক JSON (Q২):** `CqImportFolder.load` এখন `FolderLoadResult.ChooseJson` দেয়; পাতায় নাম বেছে নেওয়ার তালিকা; বাছাই `load(jsonName = ...)`।
- **ছবি যাচাই:** `ImportStorageAccess.isDecodableImage` (BitmapFactory, শুধু আকার পড়ে) — নষ্ট ছবি = ওই প্রশ্নে ভুল।
- **কার্ড:** বিদ্যমান `QuestionCard` হুবহু; `CqImportPreview` খসড়াকে `SavedGroup`-এ বদলায়। উদ্দীপক (লেখা/রেফারেন্স/ছবি) থাকলে একটি কার্ড; না থাকলে অ্যাপের সংরক্ষণ নিয়মের মতোই প্রতিটি দাগ আলাদা একক কার্ড।
- **ছবি দেখানো:** `LocalImportImageFiles` (EditorImageAttachments.kt) — `pending-file:` আইডির ছবি ফোল্ডারের ফাইল থেকে পড়ে; অন্য সব আইডি আগের মতোই `ImagePipeline` দিয়ে।
- **ভুল/সতর্কতা:** ভুলওয়ালা প্রশ্ন লাল ফ্রেম ও "✖ … যুক্ত হবে না"; কারণ কার্ডের নিচে; সতর্কতা ⚠। উপরে সারাংশ ("১২টি প্রশ্ন · ৩টিতে ভুল · ২টিতে সতর্কতা"), ফাইল-স্তরের সতর্কতা ও এআই-এর নোট।
- **অচেনা বোর্ড:** প্রশ্ন আটকে থাকে ও বার্তা বলে কোন বোর্ড; যোগ/মেলান/বাদ দেওয়ার প্যানেল ধাপ ৫ক-তে।
- **টেস্ট:** `CqImportPreviewTest` (৯), `CqImportFolderTest` (একাধিক-JSON টেস্ট বদলেছে, +৪)।
- **এখনো নেই:** কার্ড বাদ দেওয়া/সম্পাদনা (ধাপ ৬), "যুক্ত করুন" ও সংরক্ষণ (ধাপ ৭), নতুন বোর্ড প্যানেল (ধাপ ৫ক)।
