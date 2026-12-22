package com.vulnspace.app.data.repository

import com.vulnspace.app.data.ai.PageFetchException
import com.vulnspace.app.data.ai.PublicPagePolicy
import com.vulnspace.app.data.supabase.SupabaseApi
import com.vulnspace.app.domain.model.ContentDraft
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

// Keep the claim even if AI fails so manual entry updates the same draft.
data class ScreenedDraft(
    val id: String,
    val sourceUrl: String,
    val finalUrl: String,
    val metadata: ContentDraft,
    val html: String
)

fun interface LinkSubmission {
    suspend fun prepare(communityId: String, url: String): ScreenedDraft
}

object LinkSubmissionRepository : LinkSubmission {
    override suspend fun prepare(communityId: String, url: String): ScreenedDraft = withContext(Dispatchers.IO) {
        val response = SupabaseApi.client.functions.invoke("submit-content-url", body = buildJsonObject {
            put("community_id", communityId)
            put("url", PublicPagePolicy.url(url).toString())
            put("include_evidence", true)
        })
        decode(response.bodyAsText(), url)
    }

    internal fun decode(body: String, url: String): ScreenedDraft {
        val result = Json.parseToJsonElement(body).jsonObject
        fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
        val status = result.text("status")
        when (status) {
            "BLOCKED" -> throw PageFetchException(blocked = true)
            "PROCESSING" -> throw PageFetchException(customMessage = "Still processing. Retry shortly.")
            "DUPLICATE" -> throw PageFetchException(customMessage = "This link is already in the community.")
            "RATE_LIMITED" -> throw PageFetchException(customMessage = "Submission limit reached. Try again later.")
            "READY", "FAILED" -> Unit
            else -> throw PageFetchException()
        }
        val id = result.text("content_id").takeIf { it.isNotBlank() } ?: throw PageFetchException()
        val meta = result["metadata"]?.jsonObject ?: JsonObject(emptyMap())
        val source = meta.text("source_url").ifBlank { PublicPagePolicy.url(url).toString() }
        val finalUrl = meta.text("final_url").ifBlank { source }
        PublicPagePolicy.url(source)
        PublicPagePolicy.url(finalUrl)
        val safety = meta.text("safety_status")
        if (safety == "BLOCKED") throw PageFetchException(blocked = true)
        return ScreenedDraft(id, source, finalUrl, ContentDraft(
            title = meta.text("title"), description = meta.text("description"),
            category = meta.text("category"), organizer = meta.text("organizer"), safetyStatus = safety
        ), if (status == "READY") result.text("html") else "")
    }
}
