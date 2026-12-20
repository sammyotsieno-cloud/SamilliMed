package org.samillimed.app.data.facility

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Who is signed in, readable from any screen. Screens update by themselves if the role changes. */
object CurrentUser {
    var role by mutableStateOf("")
        private set
    var name by mutableStateOf("")
        private set

    val isAdmin: Boolean get() = role == UserRole.OWNER || role == UserRole.ADMIN
    val isOwner: Boolean get() = role == UserRole.OWNER

    fun update(profile: UserProfile) {
        role = profile.role
        name = profile.name
    }

    /** The person's own name; falls back to the part of their email before the @. */
    fun displayName(email: String?): String =
        name.trim().ifEmpty { email?.substringBefore('@').orEmpty().ifEmpty { "you" } }

    fun roleLabel(): String = when (role) {
        UserRole.OWNER -> "Owner"
        UserRole.ADMIN -> "Admin"
        else -> "Staff"
    }
}
