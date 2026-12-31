package com.questionbank.app.ui.question

import com.questionbank.app.ui.format.toBengali

/** P3: the four buttons of a question list. Only CQ has cards until P4 (ক, খ) and P5 (MCQ). */
enum class ListKind(val label: String) { CQ("CQ"), MCQ("MCQ"), KA("ক"), KHA("খ") }

/** "selected/total" at the right end of the row; total is null while the list loads. */
fun countLabel(selected: Int, total: Int?): String = "${selected.toBengali()}/${total?.toBengali() ?: "—"}"

/** The full meaning (long press). The selection of other lists is named only when there is one. */
fun countMeaning(selected: Int, total: Int?, selectedAll: Int): String =
    "নির্বাচিত: ${selected.toBengali()} · মোট: ${total?.toBengali() ?: "—"}" +
        if (selectedAll > selected) " · সব তালিকা মিলিয়ে নির্বাচিত: ${selectedAll.toBengali()}" else ""
