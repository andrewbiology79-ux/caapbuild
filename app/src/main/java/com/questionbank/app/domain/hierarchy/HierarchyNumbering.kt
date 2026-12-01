package com.questionbank.app.domain.hierarchy

import com.questionbank.app.ui.format.toBengali

enum class HierarchyLevel(val label: String) { SUBJECT("বিষয়"), CHAPTER("অধ্যায়"), TOPIC("টপিক") }

/** A name that got a number because the same name was already taken. */
data class HierarchyRename(val level: HierarchyLevel, val from: String, val to: String)

data class PlannedTopic(val name: String, val original: String)
data class PlannedChapter(val name: String, val original: String, val topics: List<PlannedTopic>)
data class PlannedSubject(val name: String, val original: String, val chapters: List<PlannedChapter>)

/** What will be created from a pasted JSON, with the final (numbered) names. Nothing is written by this class. */
data class HierarchyPlan(val subjects: List<PlannedSubject>) {
    val subjectCount: Int get() = subjects.size
    val chapterCount: Int get() = subjects.sumOf { it.chapters.size }
    val topicCount: Int get() = subjects.sumOf { s -> s.chapters.sumOf { it.topics.size } }

    val renames: List<HierarchyRename> by lazy {
        val out = ArrayList<HierarchyRename>()
        for (s in subjects) {
            if (s.name != s.original) out += HierarchyRename(HierarchyLevel.SUBJECT, s.original, s.name)
            for (c in s.chapters) {
                if (c.name != c.original) out += HierarchyRename(HierarchyLevel.CHAPTER, c.original, c.name)
                for (t in c.topics) if (t.name != t.original) out += HierarchyRename(HierarchyLevel.TOPIC, t.original, t.name)
            }
        }
        out
    }

    /** One line for the preview: "২ টি নতুন বিষয়, ৫ টি অধ্যায়, ১২ টি টপিক। এর মধ্যে ১ টির নামে সংখ্যা যোগ হবে।" */
    fun summary(): String {
        val head = "${subjectCount.toBengali()} টি নতুন বিষয়, ${chapterCount.toBengali()} টি অধ্যায়, ${topicCount.toBengali()} টি টপিক"
        return if (renames.isEmpty()) "$head।" else "$head। এর মধ্যে ${renames.size.toBengali()} টির নামে সংখ্যা যোগ হবে।"
    }

    /** Notice after a successful save: "যোগ হয়েছে: ১ টি বিষয়, ৫ টি অধ্যায়, ১২ টি টপিক।" (+ how many names got a number). */
    fun doneText(): String {
        val head = "যোগ হয়েছে: ${subjectCount.toBengali()} টি বিষয়, ${chapterCount.toBengali()} টি অধ্যায়, ${topicCount.toBengali()} টি টপিক"
        return if (renames.isEmpty()) "$head।" else "$head। ${renames.size.toBengali()} টির নামে সংখ্যা যোগ হয়েছে।"
    }

    /** "বিষয়: Physics 1st → Physics 1st (২)" for every renamed item, in order. */
    fun renameLines(): List<String> = renames.map { "${it.level.label}: ${it.from} → ${it.to}" }
}

/**
 * The "same name already there" rule of the JSON paste (plan v3, ধ৩): the new item is still created, with a number after the name,
 * " (২)", " (৩)", ... The smallest number whose name is free is used, so a gap is filled. Names are compared exactly, after
 * [HierarchyName.clean] (as the app does everywhere). The result never exceeds [HierarchyName.MAX_LENGTH]: a name that would is cut at the
 * end first. Pure Kotlin.
 */
object HierarchyNumbering {
    fun suffix(number: Int): String = " (${number.toBengali()})"

    /** [name] itself if it is not in [taken], else the first free "name (N)" with N from 2. */
    fun uniqueName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        var n = 2
        while (true) {
            val suf = suffix(n)
            val candidate = fit(name, HierarchyName.MAX_LENGTH - suf.length) + suf
            if (candidate !in taken) return candidate
            n++
        }
    }

    /** Numbers [names] one after the other: each result is also taken for the next ones, so equal names inside [names] get (২), (৩)... */
    fun assign(names: List<String>, existing: Set<String>): List<String> {
        val taken = HashSet(existing)
        val out = ArrayList<String>(names.size)
        for (n in names) {
            val u = uniqueName(n, taken)
            taken += u
            out += u
        }
        return out
    }

    /**
     * Final names for everything in [subjects]. A new subject starts empty, so its chapters and topics can only collide with each
     * other inside the JSON; subjects also collide with [existingSubjectNames]. Step 3 calls this again inside the write transaction
     * with the names then in the database.
     */
    fun plan(subjects: List<JsonSubject>, existingSubjectNames: Set<String>): HierarchyPlan {
        val subjectNames = assign(subjects.map { it.name }, existingSubjectNames)
        return HierarchyPlan(
            subjects.mapIndexed { i, s ->
                val chapterNames = assign(s.chapters.map { it.name }, emptySet())
                PlannedSubject(
                    subjectNames[i], s.name,
                    s.chapters.mapIndexed { j, c ->
                        val topicNames = assign(c.topics, emptySet())
                        PlannedChapter(
                            chapterNames[j], c.name,
                            c.topics.mapIndexed { k, t -> PlannedTopic(topicNames[k], t) },
                        )
                    },
                )
            }
        )
    }

    private fun fit(name: String, max: Int): String {
        if (name.length <= max) return name
        var cut = name.substring(0, max)
        if (cut.isNotEmpty() && cut.last().isHighSurrogate()) cut = cut.dropLast(1)
        return cut.trimEnd()
    }
}
