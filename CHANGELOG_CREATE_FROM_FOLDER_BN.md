# ফোল্ডার থেকে প্রশ্ন তৈরি কর — অগ্রগতি (পরিকল্পনা ২০২৬-১১-২৯)

**অবস্থা: ধাপ ১, ২ ও ৩ লেখা হয়েছে। Compile/test/ফোনে যাচাই হয়নি** (এই পরিবেশে Kotlin/Gradle নেই)। CI বা আপনার দিকে চালাতে হবে।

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
