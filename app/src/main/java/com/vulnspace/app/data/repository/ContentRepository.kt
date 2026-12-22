package com.vulnspace.app.data.repository

import com.vulnspace.app.data.supabase.SupabaseApi
import com.vulnspace.app.data.ai.PublicPagePolicy
import com.vulnspace.app.domain.model.ContentDraft
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*

class ContentRepository {
    suspend fun save(communityId: String, contentId: String, url: String, metadata: ContentDraft) {
        require(metadata.title.trim().isNotEmpty()) { "Enter a title." }
        require(metadata.category.isNotEmpty()) { "Choose a category." }
        require(metadata.mode in listOf("", "ONLINE", "OFFLINE")) { "Choose a valid mode." }
        require(url.isBlank() || runCatching { PublicPagePolicy.url(url.trim()) }.isSuccess) {
            "Enter a public HTTPS source URL."
        }
        if (metadata.isEvent) {
            require(metadata.eligibility.length <= 500) { "Use up to 500 characters for eligibility." }
            require(metadata.eventPlatform.length <= 150) { "Use up to 150 characters for the platform." }
            require(metadata.registrationUrl.isBlank() || runCatching {
                PublicPagePolicy.url(metadata.registrationUrl.trim()).host.last().isLetter()
            }.getOrDefault(false)) { "Enter a public HTTPS registration link." }
        }
        listOf(metadata.registrationDeadline, metadata.startDate, metadata.endDate).filter { it.isNotBlank() }.forEach {
            require(runCatching { java.time.OffsetDateTime.parse(it) }.isSuccess) { "Check the event dates." }
        }
        SupabaseApi.client.postgrest.rpc("save_content", buildJsonObject {
            put("p_community_id", communityId)
            put("p_content_id", contentId.ifBlank { null })
            put("p_fields", buildJsonObject {
                put("title", metadata.title.trim()); put("description", metadata.description)
                put("category", metadata.category); put("source_url", url.trim())
                put("organizer", metadata.organizer)
                put("location", metadata.location)
                if (metadata.isEvent) {
                    put("eligibility", metadata.eligibility.trim())
                    put("event_platform", metadata.eventPlatform.trim())
                    put("registration_url", metadata.registrationUrl.trim())
                }
                put("is_online", when (metadata.mode) { "ONLINE" -> JsonPrimitive(true); "OFFLINE" -> JsonPrimitive(false); else -> JsonNull })
                put("registration_deadline", metadata.registrationDeadline)
                put("start_at", metadata.startDate); put("end_at", metadata.endDate)
                put("tags", JsonArray(metadata.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { JsonPrimitive(it) }))
            })
        })
    }
    suspend fun remove(id: String) {
        SupabaseApi.client.postgrest.rpc("remove_content", buildJsonObject { put("p_content_id", id) })
    }
}
