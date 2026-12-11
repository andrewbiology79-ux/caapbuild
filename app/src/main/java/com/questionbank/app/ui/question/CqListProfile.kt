package com.questionbank.app.ui.question

/**
 * The only differences between the Type CQ list and the Chapter CQ list that live in the shared
 * [QuestionListScreen] / [QuestionListViewModel] (plan P2b). [TYPE] holds exactly today's Type behaviour, so a caller that
 * passes nothing gets the old Type list.
 *
 * - [containerLabel] / [containerLocative]: the word for the list's container ("টপিক" / "অধ্যায়") and its locative form
 *   ("টপিকে" / "অধ্যায়ে"). The shared texts are built from them; no other text differs.
 * - [deleteOneFailed] / [deleteManyFailed] (K4): the failed-delete messages. Type keeps its old text; Chapter gets a text that
 *   states the real reason (the saved paper keeps its own snapshot, so a paper never blocks a delete).
 * - [cutSourceKept]: what the cut message says when the copies exist but the originals stayed (Type: a paper may use them; Chapter: check
 *   the list first, because pasting again would make a second copy).
 * - [keepClipboardInSync] (K1 + K2): after a delete the deleted cards leave the clipboard, and a list that opens or changes
 *   drops clipboard entries of its own container whose card no longer exists.
 * - [backgroundListWork] (K3): searching and sorting run on Dispatchers.Default, so a big container never blocks the UI thread.
 */
data class CqListProfile(
    val containerLabel: String,
    val containerLocative: String,
    val deleteOneFailed: String,
    val deleteManyFailed: String,
    /** Tail of the cut message when the copies were saved but the originals could not be removed. */
    val cutSourceKept: String,
    val keepClipboardInSync: Boolean,
    val backgroundListWork: Boolean,
) {
    /** "এই টপিকের" / "এই অধ্যায়ের". */
    val genitive: String get() = "${containerLabel}ের"

    companion object {
        /** Today's Type CQ behaviour, unchanged. */
        val TYPE = CqListProfile(
            containerLabel = "টপিক",
            containerLocative = "টপিকে",
            deleteOneFailed = "কার্ডটি মুছতে পারেনি। প্রশ্নটি কোনো সংরক্ষিত প্রশ্নপত্রে ব্যবহৃত হলে তা মুছতে বাধা দেবে।",
            deleteManyFailed = "নির্বাচিত কার্ডগুলোর কোনোটি সংরক্ষিত প্রশ্নপত্রে ব্যবহৃত বা আর উপলভ্য থাকায় পুরো নির্বাচন মুছে ফেলা যায়নি।",
            cutSourceKept = "(প্রশ্নপত্রে ব্যবহৃত হতে পারে)।",
            keepClipboardInSync = false,
            backgroundListWork = false,
        )

        /** Chapter CQ: "অধ্যায়" wording, and the data-safety extras Chapter already had (K1–K4). */
        val CHAPTER = CqListProfile(
            containerLabel = "অধ্যায়",
            containerLocative = "অধ্যায়ে",
            deleteOneFailed = "কার্ডটি মুছতে পারেনি। তথ্য পরিবর্তিত হয়ে থাকলে তালিকা রিফ্রেশ করুন; না হলে আবার চেষ্টা করুন।",
            deleteManyFailed = "নির্বাচিত কার্ডগুলো মুছে ফেলা যায়নি। তথ্য পরিবর্তিত হয়ে থাকলে তালিকা রিফ্রেশ করুন; না হলে আবার চেষ্টা করুন।",
            cutSourceKept = "তালিকা দেখে নিন; আবার পেস্ট করলে দ্বিতীয় কপি হবে।",
            keepClipboardInSync = true,
            backgroundListWork = true,
        )
    }
}
