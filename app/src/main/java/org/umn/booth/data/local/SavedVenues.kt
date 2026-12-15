package org.umn.booth.data.local

import android.content.Context
import android.content.SharedPreferences
import org.umn.booth.data.network.SupabaseClient

fun savedVenuesPrefs(context: Context): SharedPreferences =
    context.getSharedPreferences(
        "booth_saved_venues_${SupabaseClient.currentUserId() ?: "guest"}",
        Context.MODE_PRIVATE
    )
