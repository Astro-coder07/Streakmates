package com.sanchit.streakmates.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CodingStats(
    val cfRating: Int? = null,
    val cfRank: String? = null,
    val lcSolved: Int? = null
)

object StatsRepo {

    suspend fun fetchStats(cf: String, lc: String): CodingStats = withContext(Dispatchers.IO) {
        val (rating, rank) = if (cf.isNotBlank()) fetchCodeforces(cf.trim()) else (null to null)
        val solved = if (lc.isNotBlank()) fetchLeetCode(lc.trim()) else null
        CodingStats(cfRating = rating, cfRank = rank, lcSolved = solved)
    }

    private fun fetchCodeforces(handle: String): Pair<Int?, String?> = try {
        val conn = (URL("https://codeforces.com/api/user.info?handles=$handle").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        if (conn.responseCode == 200) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            if (json.optString("status") == "OK") {
                val user = json.getJSONArray("result").getJSONObject(0)
                val rating = if (user.has("rating")) user.getInt("rating") else null
                val rank = user.optString("rank", "").ifEmpty { null }
                rating to rank
            } else null to null
        } else null to null
    } catch (_: Exception) {
        null to null
    }

    private fun fetchLeetCode(username: String): Int? = try {
        val conn = (URL("https://leetcode.com/graphql").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/json")
        }
        val query = """
            {"query":"query { matchedUser(username: \"$username\") { submitStats { acSubmissionNum { difficulty count } } } }"}
        """.trimIndent()

        conn.outputStream.use { it.write(query.toByteArray()) }

        if (conn.responseCode == 200) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val data = JSONObject(body).optJSONObject("data")?.optJSONObject("matchedUser")
            val arr = data?.optJSONObject("submitStats")?.optJSONArray("acSubmissionNum")
            if (arr != null && arr.length() > 0) {
                arr.getJSONObject(0).optInt("count", 0) // index 0 is "All"
            } else null
        } else null
    } catch (_: Exception) {
        null
    }
}