# Question Browse & Saved Library — Plan v1 (rechecked)

## উদ্দেশ্য

প্রশ্ন খোঁজার জন্য Type-wise এবং Chapter-wise—দুইটি স্পষ্ট browsing path রাখা। CQ-এর বর্তমান পৃথক Type CQ ও Chapter CQ workflow অক্ষত থাকবে; MCQ এবং Saved library-তে একই দুইটি browse mode থাকবে।

1. **Type-wise** — প্রশ্নের ধরন/টপিক ধরে খোঁজা।
2. **Chapter-wise** — বিষয় ও অধ্যায় ধরে খোঁজা।

MCQ, Type CQ এবং Chapter CQ-এর domain flow ও database identity এক করা হবে না। CQ-এর ক/খ অংশ পৃথকভাবে এবং MCQ সম্পূর্ণ item হিসেবে Save করা যাবে।

## Navigation নীতি

- Supplied v0.2.232 ZIP-এর মূল পাঁচটি Bottom Tab—Create, MCQ, Type CQ, Chapter CQ, Profile—নাম ও ক্রমসহ অপরিবর্তিত থাকবে।
- এই release-এ `Saved` নতুন ষষ্ঠ/ডানদিকের tab হিসেবে যোগ হবে। Bottom Bar fixed-width item নিয়ে horizontal-scroll করবে; সব tab চাপ দিয়ে একই স্ক্রিনে সংকুচিত করা হবে না।
- প্রত্যেক tab-এর `saveState` / `restoreState` এবং nested navigation history বজায় থাকবে।
- Saved library-র data Create/Paper-এর `SelectedQuestionStore` থেকে আলাদা থাকবে।

## Browse নীতি

### MCQ

- MCQ তালিকার উপরে segmented choice: `টাইপ অনুযায়ী` এবং `অধ্যায় অনুযায়ী`।
- Type-wise group এই release-এ যোগ করা `mcq_questions.question_type` field দিয়ে হবে। ফাঁকা Type-গুলো `ধরন নির্ধারণ করা হয়নি` গ্রুপে থাকবে।
- Chapter-wise group Subject + Chapter দিয়ে হবে।
- MCQ editor-এ Type/Topic ঐচ্ছিকভাবে দেওয়া যাবে।
- supplied baseline Room v6-এ Type column ছিল না; এই release-এর `MIGRATION_6_7` সেটি যোগ করবে। Type-এর জন্য দ্বিতীয় duplicate column থাকবে না।

### CQ

- Type CQ এবং Chapter CQ তাদের নিজস্ব পরিচয়, graph ও route-সহ থাকবে।
- Type CQ-এর স্বাভাবিক পথ Subject → Chapter → Topic → Questions; Chapter CQ-এর পথ Subject → Chapter → Questions।
- CQ-এর ক ও খ sub-question আলাদাভাবে Save/Unsave করা যাবে। গ/ঘ quick-save এই release-এর scope-এ নেই।

### Saved Library

- এই release-এ নতুন Saved tab-এ CQ ক/খ sub-question bookmark এবং সম্পূর্ণ MCQ bookmark একত্রে থাকবে।
- Browse selector: Type-wise / Chapter-wise।
- Quick filters: সব, ক, খ, MCQ; সঙ্গে text search।
- CQ saved item-এ sub-question ও stimulus snapshot থাকবে এবং source route-এ যাওয়ার action থাকবে। বর্তমান store source sub-question মুছে গেলে CQ bookmark prune করে।
- MCQ saved item-এ প্রশ্ন, চারটি option, সঠিক উত্তর এবং explanation snapshot থাকবে। MCQ snapshot-এর source question-এর সঙ্গে foreign key নেই।
- CQ saved record-এ chapter breadcrumb থাকবে। Decoder ১২-field legacy payload shape-ও গ্রহণ করে; এটি supplied v0.2.232 baseline-এ Saved feature ছিল—এমন প্রমাণ নয়।
- Saved item remove/clear করা যাবে।

## Database / backup

- supplied source ZIP-এর baseline Room v6।
- এই release-এর নতুন Room v6 → v7 migration `mcq_questions.question_type` এবং Type index যোগ করবে।
- Room v7 → v8 additive migration `saved_questions` table ও supporting index যোগ করবে।
- Saved MCQ snapshot source MCQ row-এর সঙ্গে FK-যুক্ত নয়; source MCQ delete হলেও snapshot থাকবে।
- CQ ক/খ bookmark `app_metadata` table-এর `saved_cq_parts:v1` key-তে persist হবে; এটি আলাদা Room table নয়।
- `BackupService` schema v8-কে current ধরে; supported v1–v7 backup candidate copy-তে migration chain দিয়ে upgrade হবে। Original selected backup file সরাসরি পরিবর্তন করা হবে না।
- `BackupInspector` v8+ backup-এ `saved_questions` table যাচাই করবে।

## Visual direction (user reference screenshots)

- Subject/Chapter selection: বড় tap-target card/list row, নাম এবং প্রয়োজনীয় count/metadata।
- Mode selection: স্পষ্ট দুই-option segmented selector।
- MCQ: Type-wise ও Chapter-wise browse, optional Type chip, whole-question Save action।
- Saved: একই দুই browse mode, ক/খ/MCQ filters এবং search।
- Screenshot-এ দেখানো exam setup-এর count/time/difficulty control-এর ভিজ্যুয়াল ধারণা নেওয়া হয়েছে; বর্তমান MCQ Practice Setup-এ question-count selection আছে। Subject/time/difficulty-সহ পূর্ণ custom-test builder এই release-এর implemented scope নয়।
- Screenshot-এর brand, logo, mascot বা exact branded artwork copy করা হবে না; app-এর existing Compose/Material theme থাকবে।

## Acceptance criteria

1. মূল পাঁচটি Bottom Tab-এর order অক্ষত এবং নতুন Saved tab ডানদিকে; horizontal scrolling কাজ করে।
2. MCQ Type-wise mode `question_type` দিয়ে group করে; Chapter-wise mode Subject + Chapter দিয়ে group করে।
3. পুরোনো MCQ row-তে Type empty default হয়; migration-এ question/attempt data মুছে যায় না।
4. CQ ক/খ Save/Unsave নতুন `saved_cq_parts:v1` metadata store-এ persist করে; Paper selection store আলাদা থাকে।
5. ১২-field decoder compatibility এবং বর্তমান chapter breadcrumb encoding/decoding test করা হয়।
6. MCQ Saved snapshot-এ options, answer ও explanation থাকে এবং Room/backup path-এ persist হয়।
7. Saved page-এ CQ + MCQ একত্রে Type-wise / Chapter-wise group ও filters কাজ করে।
8. Room 6→7 ও 7→8 migrations, backup inspection, restore path, gate scripts এবং CI workflow aligned থাকে।

## Explicit out of scope

- Type CQ / Chapter CQ database বা repository এক করে ফেলা।
- Existing production question/test data বা unrelated CQ schema rewrite।
- MCQ option ক/খ/গ/ঘ-কে আলাদা Saved item করা; সম্পূর্ণ MCQ-ই Saved হবে।
- Subject/time/difficulty-সহ পূর্ণ Mock/Live exam builder বা backend synchronization।
