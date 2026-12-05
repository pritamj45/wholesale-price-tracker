package com.ratebook.app.licensing

import android.content.Context

class LicenseStore(context: Context) {
    private val prefs = context.getSharedPreferences("ratebook_licence", Context.MODE_PRIVATE)

    fun getSavedToken(): String? = prefs.getString(KEY_SIGNED_TOKEN, null)

    fun saveToken(token: String) {
        prefs.edit().putString(KEY_SIGNED_TOKEN, token.trim()).apply()
    }

    companion object {
        private const val KEY_SIGNED_TOKEN = "signed_entitlement_token"
    }
}
