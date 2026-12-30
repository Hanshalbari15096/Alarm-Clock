package com.quietshield.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.quietshield.app.engine.PhoneNumber
import java.util.concurrent.ConcurrentHashMap

/**
 * Answers one question: is this number in the user's address book?
 *
 * A targeted PhoneLookup query takes a few milliseconds and the result is cached
 * per number, so the screening service stays well inside Android's 5 second
 * response budget. Without READ_CONTACTS this always returns false, which is why
 * "Always allow saved contacts" shows as unavailable in Settings.
 */
class ContactsResolver(private val context: Context) {

    private val cache = ConcurrentHashMap<String, Boolean>()

    fun isContact(rawNumber: String?): Boolean {
        val digits = PhoneNumber.digits(rawNumber)
        if (digits.length < MIN_LOOKUP_LENGTH) return false
        cache[digits]?.let { return it }

        val resolved = queryContact(digits)
        if (cache.size > MAX_CACHE_ENTRIES) cache.clear()
        cache[digits] = resolved
        return resolved
    }

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    /** Call after the user grants or revokes contact access. */
    fun invalidate() = cache.clear()

    private fun queryContact(digits: String): Boolean {
        if (!hasPermission()) return false
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(digits))
        return try {
            context.contentResolver
                .query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { cursor -> cursor.moveToFirst() }
                ?: false
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private const val MIN_LOOKUP_LENGTH = 6
        private const val MAX_CACHE_ENTRIES = 500
    }
}
