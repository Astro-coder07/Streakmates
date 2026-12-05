package com.sanchit.streakmates.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object AiPlannerRepo {
    private const val TAG = "AiPlannerRepo"
    private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
    private const val FALLBACK_MODEL = "gemini-3.8-flash"

    private val jsonConfig = generationConfig {
        responseMimeType = "application/json"
        temperature = 0.4f
    }

    private val primaryModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel(
                modelName = PRIMARY_MODEL,
                generationConfig = jsonConfig
            )
    }

    private val fallbackModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel(
                modelName = FALLBACK_MODEL,
                generationConfig = jsonConfig
            )
    }

    private suspend fun askGemini(prompt: String): String {
        return try {
            primaryModel.generateContent(prompt).text.orEmpty()
        } catch (primaryErr: Exception) {
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) failed, retrying fallback", primaryErr)
            fallbackModel.generateContent(prompt).text.orEmpty()
        }
    }

    private fun parseTasks(rawText: String): List<String> {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (cleaned.isEmpty()) return emptyList()

        // 1. Parse {"tasks": ["..."]} or {"tasks": [{"task": "..."}]}
        if (cleaned.startsWith("{")) {
            try {
                val arr = JSONObject(cleaned).optJSONArray("tasks")
                if (arr != null) {
                    return extractFromJsonArray(arr)
                }
            } catch (_: Exception) {
            }
        }

        // 2. Parse ["...", "..."]
        if (cleaned.startsWith("[")) {
            try {
                return extractFromJsonArray(JSONArray(cleaned))
            } catch (_: Exception) {
            }
        }

        // 3. Fallback line-by-line parser
        val prefixRegex = Regex("""^(day\s*\d+\s*[:\-]\s*|\d+[\.\):\-]\s*|[-*•]\s*)""", RegexOption.IGNORE_CASE)
        return cleaned
            .lines()
            .map { it.trim().replace(prefixRegex, "").trim() }
            .filter { it.isNotEmpty() }
    }

    private fun extractFromJsonArray(arr: JSONArray): List<String> {
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val text = when (item) {
                    is JSONObject -> item.optString("task", "").trim()
                    is String -> item.trim()
                    else -> item?.toString()?.trim().orEmpty()
                }
                if (text.isNotEmpty()) add(text)
            }
        }
    }

    suspend fun generatePlan(goalPrompt: String): List<String> = withContext(Dispatchers.IO) {
        val cleanGoal = goalPrompt.trim()
        if (cleanGoal.isEmpty()) return@withContext emptyList()

        try {
            val prompt = """
                Create a concise, actionable daily study/task plan for: "$cleanGoal".
                Return 5 to 7 short tasks (no day prefixes, no emojis) in this exact JSON format:
                {"tasks": ["Task 1", "Task 2"]}
            """.trimIndent()

            parseTasks(askGemini(prompt))
        } catch (e: Exception) {
            Log.e(TAG, "generatePlan failed", e)
            emptyList()
        }
    }

    suspend fun generatePlan(
        goalPrompt: String,
        days: Int,
        minutesPerDay: Int = 60
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanGoal = goalPrompt.trim()
        if (cleanGoal.isEmpty()) return@withContext emptyList()
        val safeDays = days.coerceIn(1, 30)
        val safeMins = minutesPerDay.coerceIn(10, 480)

        try {
            val prompt = """
                Create a concise, actionable $safeDays-day study/task plan for "$cleanGoal" at $safeMins minutes per day.
                Return $safeDays short tasks (one per day, no day prefixes, no emojis) in this exact JSON format:
                {"tasks": ["Task 1", "Task 2"]}
            """.trimIndent()

            val parsed = parseTasks(askGemini(prompt)).take(safeDays)
            if (parsed.isEmpty()) return@withContext emptyList()
            if (parsed.size >= safeDays) return@withContext parsed

            parsed + List(safeDays - parsed.size) { idx ->
                "Practice & review: $cleanGoal (Session ${parsed.size + idx + 1})"
            }
        } catch (e: Exception) {
            Log.e(TAG, "generatePlan($safeDays days) failed", e)
            emptyList()
        }
    }

    suspend fun rebalancePlan(
        goal: String,
        remainingTasks: List<String>,
        minutesPerDay: Int = 60
    ): List<String> = withContext(Dispatchers.IO) {
        if (remainingTasks.isEmpty()) return@withContext emptyList()
        val count = remainingTasks.size

        try {
            val prompt = """
                Rebalance these remaining study tasks across $count days for "$goal" ($minutesPerDay minutes/day):
                ${remainingTasks.joinToString("; ")}
                Return $count short tasks (one per day, no day prefixes, no emojis) in this exact JSON format:
                {"tasks": ["Task 1", "Task 2"]}
            """.trimIndent()

            val parsed = parseTasks(askGemini(prompt)).take(count)
            if (parsed.size == count) parsed else remainingTasks
        } catch (e: Exception) {
            Log.e(TAG, "rebalancePlan failed", e)
            remainingTasks
        }
    }
}