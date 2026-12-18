package org.umn.booth.data.repository

import org.umn.booth.data.network.MerchantAccountInfo
import org.umn.booth.data.network.SupabaseClient

class AuthRepository {
    fun isAuthenticated(): Boolean = SupabaseClient.isAuthenticated()

    fun signOut() = SupabaseClient.signOut()

    val lastAuthError: String?
        get() = SupabaseClient.lastAuthError

    suspend fun signIn(email: String, password: String): Boolean =
        SupabaseClient.signIn(email, password)

    suspend fun signUp(email: String, password: String, name: String, phone: String): Boolean =
        SupabaseClient.signUp(email, password, name, phone)

    suspend fun getMerchantAccount(): MerchantAccountInfo? =
        SupabaseClient.getLinkedMerchantAccount()

    suspend fun createMerchantVenue(name: String, businessType: String): String? =
        SupabaseClient.createMerchantVenue(name, businessType)
}
