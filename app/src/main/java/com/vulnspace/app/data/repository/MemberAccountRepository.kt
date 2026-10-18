package com.vulnspace.app.data.repository

import com.vulnspace.app.data.supabase.SupabaseApi
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.*
import java.util.Locale

class MemberAccountRepository {
    companion object {
        fun normalizedUsername(username: String) = username.trim().lowercase(Locale.ROOT)
        fun loginEmail(username: String) = "${normalizedUsername(username)}@members.vulnspace.invalid"
        fun validUsername(username: String) = Regex("^[a-zA-Z0-9_-]{3,24}$").matches(username.trim())
    }
    suspend fun join(code: String, username: String, password: String) {
        require(validUsername(username)) { "Use 3?24 letters, numbers, underscores or hyphens." }
        val auth = SupabaseApi.client.auth
        val needsCredentials = auth.currentUserOrNull()?.email.isNullOrBlank()
        if (needsCredentials) require(password.length in 12..128) { "Use a password with 12?128 characters." }
        if (auth.currentSessionOrNull() == null) auth.signInAnonymously()
        SupabaseApi.client.postgrest.rpc("join_community_atomic", buildJsonObject {
            put("p_code", code.trim()); put("p_username", normalizedUsername(username))
        })
        if (needsCredentials) secureAccount(username, password)
    }
    suspend fun secureAccount(username: String, password: String) {
        require(validUsername(username)) { "Use 3?24 letters, numbers, underscores or hyphens." }
        require(password.length in 12..128) { "Use a password with 12?128 characters." }
        val response = SupabaseApi.client.functions.invoke("configure-member-account", buildJsonObject {
            put("username", normalizedUsername(username)); put("password", password)
        })
        if (response.status.value !in 200..299) {
            val message = runCatching { Json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            throw IllegalStateException(message ?: "Could not secure your account. Please try again.")
        }
        SupabaseApi.client.auth.signInWith(Email) { email = loginEmail(username); this.password = password }
    }
    suspend fun leave(communityId: String) {
        SupabaseApi.client.postgrest.rpc("leave_community", buildJsonObject { put("p_community_id", communityId) })
    }
}

