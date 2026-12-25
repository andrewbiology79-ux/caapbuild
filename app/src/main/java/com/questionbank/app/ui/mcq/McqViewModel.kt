package com.questionbank.app.ui.mcq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.mcq.McqAttempt
import com.questionbank.app.domain.mcq.McqQuestion
import com.questionbank.app.domain.mcq.McqQuestionRules
import com.questionbank.app.domain.mcq.McqRepository
import com.questionbank.app.domain.mcq.McqScore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.UUID

data class McqQuizUiState(
    val questions: List<McqQuestion>,
    val currentIndex: Int = 0,
    val selectedOption: Int? = null,
    val responses: List<Int?> = List(questions.size) { null },
    val checked: List<Boolean> = List(questions.size) { false },
    val startedAt: Long = System.currentTimeMillis(),
    val isFinishing: Boolean = false,
) {
    val currentQuestion: McqQuestion? get() = questions.getOrNull(currentIndex)
    val isLastQuestion: Boolean get() = currentIndex >= questions.lastIndex
}

data class McqUiState(
    val loading: Boolean = true,
    val questions: List<McqQuestion> = emptyList(),
    val attempts: List<McqAttempt> = emptyList(),
    val questionCount: Int = 0,
    val subjectCount: Int = 0,
    val searchQuery: String = "",
    val quiz: McqQuizUiState? = null,
    val latestResult: McqScore? = null,
    val errorMessage: String? = null,
)

/** Screen state and practice logic for the standalone MCQ section. */
class McqViewModel(private val repository: McqRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(McqUiState())
    private val questionSaveMutex = Mutex()
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                combine(
                    repository.observeQuestions(),
                    repository.observeAttempts(),
                    repository.observeQuestionCount(),
                    repository.observeSubjectCount(),
                ) { questions, attempts, count, subjects ->
                    McqUiState(
                        loading = false,
                        questions = questions,
                        attempts = attempts,
                        questionCount = count,
                        subjectCount = subjects,
                        searchQuery = mutableState.value.searchQuery,
                        quiz = mutableState.value.quiz,
                        latestResult = mutableState.value.latestResult,
                        errorMessage = mutableState.value.errorMessage,
                    )
                }.collect { fresh -> mutableState.value = fresh }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, errorMessage = "MCQ ডেটা পড়া যায়নি। আবার চেষ্টা করুন।")
            }
        }
    }

    fun setSearchQuery(value: String) {
        mutableState.value = mutableState.value.copy(searchQuery = value)
    }

    fun clearMessage() {
        mutableState.value = mutableState.value.copy(errorMessage = null)
    }

    fun reportError(message: String) {
        mutableState.value = mutableState.value.copy(errorMessage = message)
    }

    fun saveQuestion(
        id: String?,
        subject: String,
        chapter: String,
        questionType: String = "",
        questionText: String,
        options: List<String>,
        correctOption: Int,
        explanation: String,
        onResult: (String?) -> Unit,
    ) {
        val validation = McqQuestionRules.validate(subject, questionText, options, correctOption)
        if (validation != null) {
            onResult(validation)
            return
        }
        if (!questionSaveMutex.tryLock()) {
            onResult("একটি প্রশ্ন ইতিমধ্যে সংরক্ষণ হচ্ছে।")
            return
        }
        viewModelScope.launch {
            try {
                val old = id?.let { key -> mutableState.value.questions.firstOrNull { it.id == key } }
                val now = System.currentTimeMillis()
                repository.saveQuestion(
                    McqQuestion(
                        id = old?.id ?: id ?: UUID.randomUUID().toString(),
                        subject = subject.trim(),
                        chapter = chapter.trim(),
                        questionType = questionType.trim(),
                        text = questionText.trim(),
                        options = options.map(String::trim),
                        correctOption = correctOption,
                        explanation = explanation.trim(),
                        createdAt = old?.createdAt ?: now,
                        updatedAt = now,
                    )
                )
                mutableState.value = mutableState.value.copy(errorMessage = null)
                onResult(null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onResult("প্রশ্নটি সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।")
            } finally {
                questionSaveMutex.unlock()
            }
        }
    }

    fun deleteQuestion(questionId: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val removed = try {
                repository.deleteQuestion(questionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onResult(removed)
            if (!removed) mutableState.value = mutableState.value.copy(errorMessage = "প্রশ্নটি মুছে ফেলা যায়নি।")
        }
    }

    fun startPractice(limit: Int, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val questions = repository.randomQuestions(limit)
                if (questions.isEmpty()) {
                    mutableState.value = mutableState.value.copy(errorMessage = "অনুশীলনের জন্য আগে MCQ প্রশ্ন যোগ করুন।")
                    onResult(false)
                    return@launch
                }
                mutableState.value = mutableState.value.copy(
                    quiz = McqQuizUiState(questions = questions),
                    latestResult = null,
                    errorMessage = null,
                )
                onResult(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(errorMessage = "প্রশ্ন লোড করা যায়নি। আবার চেষ্টা করুন।")
                onResult(false)
            }
        }
    }

    fun selectOption(option: Int) {
        val current = mutableState.value.quiz ?: return
        if (current.currentQuestion == null || current.checked[current.currentIndex] || option !in 0..3) return
        mutableState.value = mutableState.value.copy(quiz = current.copy(selectedOption = option))
    }

    fun checkAnswer() {
        val current = mutableState.value.quiz ?: return
        if (current.checked[current.currentIndex] || current.selectedOption == null) return
        val responses = current.responses.toMutableList().apply { this[current.currentIndex] = current.selectedOption }
        val checked = current.checked.toMutableList().apply { this[current.currentIndex] = true }
        mutableState.value = mutableState.value.copy(quiz = current.copy(responses = responses, checked = checked))
    }

    fun skipQuestion() {
        val current = mutableState.value.quiz ?: return
        if (current.checked[current.currentIndex]) return
        val responses = current.responses.toMutableList().apply { this[current.currentIndex] = null }
        val checked = current.checked.toMutableList().apply { this[current.currentIndex] = true }
        mutableState.value = mutableState.value.copy(quiz = current.copy(selectedOption = null, responses = responses, checked = checked))
    }

    fun nextQuestion() {
        val current = mutableState.value.quiz ?: return
        if (current.isFinishing || current.checked.getOrNull(current.currentIndex) != true) return
        if (current.isLastQuestion) {
            // Lock the final action immediately; a rapid second tap must not create a second attempt row.
            val finishing = current.copy(isFinishing = true)
            mutableState.value = mutableState.value.copy(quiz = finishing)
            finishPractice(finishing)
        } else {
            mutableState.value = mutableState.value.copy(
                quiz = current.copy(currentIndex = current.currentIndex + 1, selectedOption = null)
            )
        }
    }


    private fun finishPractice(quiz: McqQuizUiState) {
        val completedAt = System.currentTimeMillis()
        val elapsed = ((completedAt - quiz.startedAt) / 1000L).coerceAtLeast(0L)
        val score = McqScore.calculate(quiz.questions, quiz.responses, quiz.checked, elapsed)
        val attempt = McqAttempt(
            id = UUID.randomUUID().toString(),
            totalQuestions = score.total,
            correctAnswers = score.correct,
            wrongAnswers = score.wrong,
            skippedQuestions = score.skipped,
            percentage = score.percentage.toDouble(),
            elapsedSeconds = score.elapsedSeconds,
            completedAt = completedAt,
        )
        viewModelScope.launch {
            val saved = try {
                repository.saveAttempt(attempt)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            mutableState.value = mutableState.value.copy(
                quiz = null,
                latestResult = score,
                errorMessage = if (saved) null else "ফলাফল দেখানো হয়েছে, তবে attempt history-তে সংরক্ষণ করা যায়নি।",
            )
        }
    }

    fun leavePractice() {
        mutableState.value = mutableState.value.copy(quiz = null)
    }

    companion object {
        fun factory(repository: McqRepository) = viewModelFactory {
            initializer { McqViewModel(repository) }
        }
    }
}
