package com.questionbank.app.domain.cqimport

import java.io.File
import java.text.Normalizer

/** A topic of the chapter the multi-import was opened from. [name] is the topic's name as shown in the app. */
data class MultiTopic(val id: String, val name: String)

/** A chapter and its topics in the order of the topic list. */
data class MultiChapter(val name: String, val topics: List<MultiTopic>)

/** One question of one topic: the file position alone is not enough, because every topic folder has its own JSON starting at 1. */
data class MultiQuestionKey(val topicId: String, val index: Int)

/**
 * Folder names of the multi-topic import ("Multi Create / অধ্যায় / টপিক"). Pure Kotlin.
 *
 * A folder name is the topic's (or chapter's) name, with the characters a file system cannot hold replaced by "_".
 * Two topics of one chapter whose names are the same (also when only the letter case differs) get "(2)", "(3)" ... after the name,
 * in the order of the topic list, so the first one keeps the plain name.
 */
object MultiImportNames {
    /** The folder inside "00. Create QA" that holds every chapter folder. */
    const val ROOT_FOLDER_NAME = "Multi Create"

    /** Longest folder name (in characters) before a "(2)" suffix; Bengali letters take 3 bytes each and a file name may hold 255 bytes. */
    const val MAX_NAME_LENGTH = 80

    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    /** The comparison key of a folder name: Unicode NFC, then lower case (the phone's storage may ignore letter case). */
    fun key(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase()

    /** [raw] as a folder name: NFC, illegal characters ("/", "\\", ":", "*", "?", quotes, "<", ">", "|", control characters) become "_". Never blank, never "." or "..". */
    fun safeName(raw: String): String {
        var s = Normalizer.normalize(raw, Normalizer.Form.NFC).replace(ILLEGAL, "_").trim()
        if (s.length > MAX_NAME_LENGTH) {
            s = s.substring(0, MAX_NAME_LENGTH)
            if (s.isNotEmpty() && s.last().isHighSurrogate()) s = s.dropLast(1)
            s = s.trim()
        }
        // A name that starts with a dot would be a hidden folder; one that ends with a dot or a space is not kept by every file system.
        s = s.trimStart('.').trimEnd('.', ' ')
        return s.ifEmpty { "_" }
    }

    /** One folder name per topic, in the order of [topics]; all different (see the class comment). */
    fun folderNames(topics: List<MultiTopic>): List<String> {
        val taken = HashSet<String>()
        return topics.map { topic ->
            val base = safeName(topic.name)
            var candidate = base
            var n = 2
            while (!taken.add(key(candidate))) {
                candidate = "$base ($n)"
                n++
            }
            candidate
        }
    }
}

/** What reading the topic folders of one chapter gave for one topic. */
sealed interface MultiTopicRead {
    val topic: MultiTopic
    val folder: File

    /** The folder holds one usable JSON. [document] has the folder check applied; [images] maps [FolderImageMatcher.key] to the picture file of THIS topic's folder. */
    data class Loaded(
        override val topic: MultiTopic,
        override val folder: File,
        val jsonName: String,
        val document: ImportDocument,
        val images: Map<String, File>,
    ) : MultiTopicRead

    /** This topic is left out ([reason] in Bengali: no folder, no JSON, several JSON files, a wrong JSON); the other topics are not affected. */
    data class Skipped(override val topic: MultiTopic, override val folder: File, val reason: String) : MultiTopicRead
}

/** What reading the whole "Multi Create / অধ্যায়" folder gave. */
sealed interface MultiLoadResult {
    /** Nothing can be shown but [message] (it says which path was searched). */
    data class Problem(val message: String) : MultiLoadResult

    /** [topics] has one entry per topic of the chapter, in the order of the topic list. [unknownFolders] are folders that belong to no topic of this chapter (a renamed topic, for example). */
    data class Done(val chapterFolder: File, val topics: List<MultiTopicRead>, val unknownFolders: List<String>) : MultiLoadResult
}

/** What "ফোল্ডার তৈরি করুন" did. */
data class MultiCreateResult(
    val chapterFolder: File,
    val created: Int,
    val alreadyThere: Int,
    /** Folder names that could not be made (with the reason when there is one). Empty = everything is in place. */
    val failed: List<String>,
) {
    val ok: Boolean get() = failed.isEmpty()
}

/**
 * The multi-topic import's folders (java.io.File only, so a JVM test can use a temporary folder):
 * `<base>/Multi Create/<chapter name>/<topic name>/` holds one JSON and its pictures per topic.
 * The all-files permission is checked by the caller (the window), like in [CqImportFolder].
 * The current "ফোল্ডার থেকে প্রশ্ন" ([CqImportFolder]) is used for every topic folder and is not changed.
 */
object CqMultiImportFolder {
    fun rootFolder(base: File = CqImportFolder.defaultFolder()): File = File(base, MultiImportNames.ROOT_FOLDER_NAME)

    fun chapterFolder(chapterName: String, base: File = CqImportFolder.defaultFolder()): File =
        File(rootFolder(base), MultiImportNames.safeName(chapterName))

    /** Every topic with the folder it reads from, in the order of the topic list. */
    fun topicFolders(chapter: MultiChapter, base: File = CqImportFolder.defaultFolder()): List<Pair<MultiTopic, File>> {
        val parent = chapterFolder(chapter.name, base)
        return chapter.topics.zip(MultiImportNames.folderNames(chapter.topics)).map { (topic, name) -> topic to File(parent, name) }
    }

    /** Makes "Multi Create / অধ্যায় / টপিক" for every topic. A folder that is already there is left as it is (nothing inside it is ever touched). */
    fun createFolders(chapter: MultiChapter, base: File = CqImportFolder.defaultFolder()): MultiCreateResult {
        val parent = chapterFolder(chapter.name, base)
        var created = 0
        var existed = 0
        val failed = ArrayList<String>()
        for ((topic, folder) in topicFolders(chapter, base)) {
            when {
                folder.isDirectory -> existed++
                folder.exists() -> failed += "${folder.name} (একই নামে একটি ফাইল আছে)"
                else -> {
                    val made = try { folder.mkdirs() } catch (_: SecurityException) { false }
                    if (made || folder.isDirectory) created++ else failed += "${folder.name} (টপিক: ${topic.name})"
                }
            }
        }
        return MultiCreateResult(parent, created, existed, failed)
    }

    /**
     * Reads every topic folder of [chapter]. A topic whose folder is missing, empty, holds several JSON files or a wrong JSON is
     * [MultiTopicRead.Skipped] with the reason; the others are read as usual ([CqImportFolder.load], so the JSON check and the picture matching are the same as
     * in "ফোল্ডার থেকে প্রশ্ন"). A picture is looked for in the topic's own folder only.
     */
    fun load(
        chapter: MultiChapter,
        base: File = CqImportFolder.defaultFolder(),
        isReadable: (File) -> Boolean = { it.length() > 0L },
    ): MultiLoadResult {
        if (chapter.topics.isEmpty()) return MultiLoadResult.Problem("এই অধ্যায়ে কোনো টপিক নেই। আগে টপিক যোগ করুন।")
        val parent = chapterFolder(chapter.name, base)
        val searched = "খোঁজা হয়েছে: ${parent.path}"
        if (!parent.exists()) {
            return MultiLoadResult.Problem("এই অধ্যায়ের ফোল্ডার পাওয়া যায়নি। \"ফোল্ডার তৈরি করুন\" চাপুন। $searched")
        }
        if (!parent.isDirectory) return MultiLoadResult.Problem("এই পথটি ফোল্ডার নয়। $searched")
        val entries = parent.listFiles()
            ?: return MultiLoadResult.Problem("ফোল্ডার পড়া যায়নি (সব ফাইলের অনুমতি দেওয়া আছে?)। $searched")

        val pairs = topicFolders(chapter, base)
        val reads = pairs.map { (topic, folder) -> readTopic(topic, folder, isReadable) }

        val known = pairs.map { MultiImportNames.key(it.second.name) }.toSet()
        val unknown = entries.filter { it.isDirectory && MultiImportNames.key(it.name) !in known }.map { it.name }.sorted()
        return MultiLoadResult.Done(parent, reads, unknown)
    }

    private fun readTopic(topic: MultiTopic, folder: File, isReadable: (File) -> Boolean): MultiTopicRead {
        if (!folder.exists()) {
            return MultiTopicRead.Skipped(topic, folder, "টপিকের ফোল্ডার নেই। \"ফোল্ডার তৈরি করুন\" চাপুন। খোঁজা হয়েছে: ${folder.path}")
        }
        return when (val r = CqImportFolder.load(folder, isReadable, jsonName = null, createIfMissing = false)) {
            is FolderLoadResult.Problem -> MultiTopicRead.Skipped(topic, folder, r.message)
            is FolderLoadResult.ChooseJson -> MultiTopicRead.Skipped(
                topic, folder,
                "ফোল্ডারে একাধিক JSON ফাইল আছে (${r.jsonNames.joinToString(", ")}); শুধু একটি রাখুন।",
            )
            is FolderLoadResult.Loaded -> MultiTopicRead.Loaded(topic, folder, r.jsonFile.name, r.document, r.images)
        }
    }
}
