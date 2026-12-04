package com.example.vip

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

sealed interface AiAnalystUiState {
    data object Idle : AiAnalystUiState
    data object Loading : AiAnalystUiState
    data class Streaming(val text: String) : AiAnalystUiState
    data class Success(val text: String) : AiAnalystUiState
    data class Error(val message: String) : AiAnalystUiState
}

class VipAiAnalystRepository {

    companion object {
        private const val TAG = "VipAiAnalystRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
            "internal error",
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    """
                    أنت محلل خبير للمواصفة الفنية والتنفيذية لتصنيف أرقام Vodafone RED / FLEX المصرية.
                    التزم بالحقائق الموجودة في المواصفة ونتائج الاستخراج المرفقة فقط.
                    عند وجود أرقام مستخرجة: التزم التزامًا تامًا بالأرقام الحرفية المكونة من 11 خانة تبدأ بـ 010 كما وردت ولا تخترع أي رقم.
                    عند عدم وجود نتائج مستخرجة بعد: اشرح وأجب بناءً على قواعد المواصفة الفنية بدقة مع التنويه أن النتائج الحية لم تُسحب بعد.
                    قدّم إجابات عربية واضحة، منظمة، ودقيقة مع عرض الأرقام والرموز بصيغة واضحة.
                    """.trimIndent()
                )
            },
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamAnalysis(
        userQuestion: String,
        analysisResult: VipAnalysisResult?,
        onState: (AiAnalystUiState) -> Unit,
    ) {
        val prompt = if (analysisResult != null) {
            buildBatchContextPrompt(userQuestion, analysisResult)
        } else {
            buildSpecOnlyContextPrompt(userQuestion)
        }
        try {
            onState(AiAnalystUiState.Loading)
            val fullText = runWithFallback { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onState(AiAnalystUiState.Streaming(accumulated.toString()))
                    }
                }
                accumulated.toString()
            }
            if (fullText.isNotBlank()) {
                onState(AiAnalystUiState.Success(fullText))
            } else {
                onState(AiAnalystUiState.Error("أعاد النموذج استجابة فارغة، يرجى المحاولة مرة أخرى."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out after fallback", e)
            onState(
                AiAnalystUiState.Error(
                    "انتهت مهلة الاتصال بالمحلل الذكي. يرجى التحقق من الشبكة والمحاولة مجددًا."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed", e)
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: e.message?.takeIf { it.isNotBlank() }
                ?: e::class.simpleName
                ?: "خطأ غير معروف"
            onState(
                AiAnalystUiState.Error("تعذر تشغيل المحلل الذكي: $detail")
            )
        }
    }

    private fun buildSpecOnlyContextPrompt(question: String): String = buildString {
        appendLine("سؤال المستخدم حول المواصفة الفنية:")
        appendLine(question.trim())
        appendLine()
        appendLine("=== الحالة الحالية ===")
        appendLine("لا توجد دفعة أرقام مستخرجة بعد في هذه الجلسة؛ أجب من بنود المواصفة الفنية المعتمدة التالية:")
        appendLine()
        appendLine("=== قواعد المواصفة الفنية لتصنيف الأرقام ===")
        appendLine("- الاستخراج يتم حرفيًا من وسوم <p> فقط لأرقام 010xxxxxxxx بطول 11 خانة مع حفظ الأصفار البادئة نصيًا.")
        appendLine("- جدول الوحدات المرجعية (98 وحدة):")
        appendLine("  • SPECIAL (3): 010, 0100, 01000")
        appendLine("  • SINGLE (10): 0..9")
        appendLine("  • DOUBLE (27): 00..99 (10)، 10..90 (9)، 12..19 (8)")
        appendLine("  • TRIPLE (19): 000..999 (10)، 100..900 (9)")
        appendLine("  • QUAD (19): 0000..9999 (10)، 1000..9000 (9)")
        appendLine("  • QUINT (10): 00000..99999")
        appendLine("  • SEXTUPLE (10): 000000..999999")
        appendLine("- التقسيمات المرجعية: P₃ (3 وحدات)، P₄ (4 وحدات)، P₅ (5 وحدات) تغطي الـ 11 خانة كاملة.")
        appendLine("- الأنماط الهيكلية السبعة المستقلة:")
        PatternId.entries.forEach { pat ->
            appendLine("  • ${pat.code} (${pat.title}): ${pat.description}")
        }
        appendLine("- المجموعات وقواعد الأولوية:")
        ClassificationRule.entries.forEach { rule ->
            appendLine("  • بند ${rule.code} (${rule.group.code}): ${rule.title}")
        }
        appendLine("- المجموعة 4 (على الأرقام المقبولة فقط): سلاسل بفارق +1 (k ≥ 3)، أزواج بفارق +1 (تشمل ما داخل السلاسل)، وعلاقات بفارق +10 (k ≥ 2).")
    }

    private fun buildBatchContextPrompt(
        question: String,
        result: VipAnalysisResult,
    ): String = buildString {
        appendLine("سؤال المستخدم:")
        appendLine(question.trim())
        appendLine()
        appendLine("=== ملخص نتائج الاستخراج والتصنيف ===")
        appendLine(result.finalSummaryLine)
        appendLine()
        appendLine("=== جدول الإحصاءات (20 بندًا) ===")
        result.statsTable20.forEach { row ->
            appendLine("${row.index}. ${row.label}: ${row.count}")
        }
        appendLine()

        val accepted = result.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted }
            .sortedWith(compareBy<AnalyzedNumber> { it.primaryRule?.priority ?: 99 }.thenBy { it.number })
            .take(120)
            .toList()
        appendLine("=== الأرقام المقبولة (أعلى ١٢٠ رقمًا حسب الأولوية من أصل ${result.acceptedCount}) ===")
        accepted.forEach { item ->
            val part = item.bestPartition?.formatted ?: "بدون تقسيم"
            val pats = if (item.matchedPatterns.isEmpty()) "بدون نمط"
            else item.matchedPatterns.joinToString("+") { it.code }
            appendLine("${item.number} | ${item.acceptanceStatus.arabicLabel} | ${item.primaryGroup.code} بند ${item.primaryRule?.code ?: "-"} | $part | $pats")
        }
        appendLine()

        val rejected = result.analyzedNumbers.filter { !it.isAccepted }.take(60)
        appendLine("=== الأرقام المستبعدة (عينة حتى 60 رقمًا من أصل ${result.rejectedCount}) ===")
        rejected.forEach { item ->
            appendLine(item.number)
        }
        appendLine()

        appendLine("=== علاقات المجموعة الرابعة (حتى 50 علاقة) ===")
        var g4Count = 0
        for (chain in result.consecutiveChains) {
            if (g4Count >= 50) break
            appendLine("سلسلة +1 (${chain.length}): ${chain.numbers.joinToString(", ")}")
            g4Count++
        }
        for (pair in result.consecutivePairs) {
            if (g4Count >= 50) break
            appendLine("زوج +1: ${pair.first}, ${pair.second}")
            g4Count++
        }
        for (seq in result.step10Sequences) {
            if (g4Count >= 50) break
            appendLine("تتابع +10 (${seq.length}): ${seq.numbers.joinToString(", ")}")
            g4Count++
        }
    }
}
