package com.questionbank.app.domain.cqimport

import java.io.File

/**
 * The two helper files of "ফোল্ডার থেকে প্রশ্ন তৈরি কর" for another AI, both shipped inside the app (src/main/assets):
 *  - [AI_INSTRUCTION]: the step-by-step instruction text the person gives to the AI together with the book pages;
 *  - [SAMPLE_JSON]: the JSON structure the AI must produce (the same sample that ends the instruction text).
 * Tapping an option saves its file into the phone's Download folder (not into the import folder: the sample would otherwise be read
 * as a question file). Pure Kotlin; reading the asset and finding the Download folder are Android code ([com.questionbank.app.ui.question.AiInstructionAccess]).
 */
enum class ImportGuide(val label: String, val assetName: String) {
    AI_INSTRUCTION("AI Instruction", "QuestionBank_AI_Instruction.txt"),
    SAMPLE_JSON("Sample Json", "QuestionBank_Sample.json"),
    ;

    /** The name the person sees in the Download folder (same as the asset name). */
    val fileName: String get() = assetName
}

object ImportGuideFiles {
    /**
     * Writes [content] as [guide]'s file into [folder] (UTF-8, no byte-order mark; temporary file first, so a failure never leaves a
     * half-written file; the same text again writes nothing; an older file of that name is replaced). Nothing else in the folder is touched.
     */
    fun saveTo(folder: File, guide: ImportGuide, content: String): AiInstructionSave =
        AiInstructionFile.saveTo(folder, guide.fileName, content)
}
