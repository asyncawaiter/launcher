package de.mm20.launcher2.contacts.providers

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.ktx.LikeEscapeSupport
import de.mm20.launcher2.ktx.distinctByEquality
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.contact.ContactInfoType
import de.mm20.launcher2.search.contact.CustomContactAction
import de.mm20.launcher2.search.contact.EmailAddress
import de.mm20.launcher2.search.contact.PhoneNumber
import de.mm20.launcher2.search.contact.PostalAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A contact provider that uses the Android ContactsContract API to search for contacts.
 *
 * A search costs three queries no matter how many contacts match: names, then details (phone,
 * email, organization, nickname), then one load for every contact that made the cut.
 */
internal class AndroidContactProvider(
    private val context: Context,
) : ContactProvider {
    override suspend fun search(
        query: String,
        allowNetwork: Boolean
    ): List<Contact> {
        val words = query.trim().split(Whitespace).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val matches = LinkedHashMap<Long, ContactRef>()
            matchNames(words, matches)
            matchDetails(words.joinToString(" "), matches)
            val best = matches.values
                .sortedWith(
                    compareBy<ContactRef> { it.rank }
                        .thenByDescending { it.starred }
                        .thenBy { it.name.lowercase() }
                )
                .take(MaxResults)
            load(best)
        }
    }

    /**
     * Get a contact by its id, or null if it doesn't exist.
     */
    suspend fun get(id: Long): Contact? = withContext(Dispatchers.IO) {
        val ref = context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ),
            "${ContactsContract.Contacts._ID} = ?",
            arrayOf(id.toString()),
            null
        )?.use { c ->
            if (!c.moveToNext()) return@use null
            val name = c.getStringOrNull(1)?.takeIf { it.isNotBlank() } ?: return@use null
            ContactRef(id, c.getStringOrNull(0).orEmpty(), name, starred = false, rank = 0)
        } ?: return@withContext null
        load(listOf(ref)).firstOrNull()
    }

    /** Contacts whose name contains every word of the query, in any order. */
    private fun matchNames(words: List<String>, into: MutableMap<Long, ContactRef>) {
        val nameColumns = listOf(
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.DISPLAY_NAME_ALTERNATIVE,
            ContactsContract.Contacts.PHONETIC_NAME,
            ContactsContract.Contacts.SORT_KEY_PRIMARY,
        )
        val first = words.first().lowercase()
        likeSupport.cursor { escape ->
            val args = mutableListOf<String>()
            val selection = words.joinToString(" AND ") { word ->
                nameColumns.joinToString(" OR ", "(", ")") { column ->
                    args += LikeEscapeSupport.contains(word, escape)
                    "$column ${LikeEscapeSupport.like(escape)}"
                }
            }
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.LOOKUP_KEY,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Contacts.STARRED,
                ),
                selection, args.toTypedArray(), null
            )
        }?.use { c ->
            while (c.moveToNext()) {
                val name = c.getStringOrNull(2)?.takeIf { it.isNotBlank() } ?: continue
                val lower = name.lowercase()
                val rank = when {
                    lower.startsWith(first) -> RankNameStart
                    lower.split(Whitespace).any { it.startsWith(first) } -> RankWordStart
                    else -> RankNameContains
                }
                val id = c.getLong(0)
                into[id] = ContactRef(id, c.getStringOrNull(1).orEmpty(), name, c.getInt(3) != 0, rank)
            }
        }
    }

    /** Contacts found by a phone number, email address, company, job title or nickname. */
    private fun matchDetails(query: String, into: MutableMap<Long, ContactRef>) {
        val mimeType = ContactsContract.Data.MIMETYPE
        val digits = query.filter { it.isDigit() }
        val byPhone = digits.length >= MinPhoneDigits && query.none { it.isLetter() }

        likeSupport.cursor { escape ->
            val args = mutableListOf<String>()
            fun ofType(type: String, vararg columns: Pair<String, String>): String {
                args += type
                val anyColumn = columns.joinToString(" OR ") { (column, text) ->
                    args += LikeEscapeSupport.contains(text, escape)
                    "$column ${LikeEscapeSupport.like(escape)}"
                }
                return "($mimeType = ? AND ($anyColumn))"
            }

            val clauses = mutableListOf(
                ofType(
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Email.ADDRESS to query,
                ),
                ofType(
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Organization.COMPANY to query,
                    ContactsContract.CommonDataKinds.Organization.TITLE to query,
                ),
                ofType(
                    ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Nickname.NAME to query,
                ),
            )
            if (byPhone) {
                clauses += ofType(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Phone.NUMBER to query,
                    // Stored without spaces or punctuation, so "98765 43" still finds the number.
                    ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER to digits,
                )
            }

            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.Data.LOOKUP_KEY,
                    ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Data.STARRED,
                ),
                clauses.joinToString(" OR "), args.toTypedArray(), null
            )
        }?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLongOrNull(0) ?: continue
                if (id in into) continue
                val name = c.getStringOrNull(2)?.takeIf { it.isNotBlank() } ?: continue
                into[id] = ContactRef(id, c.getStringOrNull(1).orEmpty(), name, c.getInt(3) != 0, RankDetail)
            }
        }
    }

    /** Loads the details of all [refs] with a single query, keeping their order. */
    private fun load(refs: List<ContactRef>): List<Contact> {
        if (refs.isEmpty()) return emptyList()
        val details = refs.associate { it.id to Details() }
        val selection =
            "${ContactsContract.Data.CONTACT_ID} IN (${refs.joinToString(", ") { it.id.toString() }})"
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            null, selection, null, null
        )?.use { dc ->
            val contactIdColumn = dc.getColumnIndex(ContactsContract.Data.CONTACT_ID)
            val mimeTypeColumn = dc.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val typeColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.Contactables.TYPE)
            val emailAddressColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            val numberColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val addressColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
            val companyColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.Organization.COMPANY)
            val jobTitleColumn =
                dc.getColumnIndex(ContactsContract.CommonDataKinds.Organization.TITLE)
            val accountTypeColumn =
                dc.getColumnIndex(ContactsContract.Data.ACCOUNT_TYPE_AND_DATA_SET)
                    .takeIf { it >= 0 }
                    ?: dc.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

            val data3Column = dc.getColumnIndex(ContactsContract.Data.DATA3)
            val idColumn = dc.getColumnIndex(ContactsContract.Data._ID)
            fun safeString(col: Int): String? = if (col >= 0) dc.getStringOrNull(col) else null
            fun safeInt(col: Int): Int = if (col >= 0 && !dc.isNull(col)) dc.getInt(col) else 0
            fun safeLong(col: Int): Long? = if (col >= 0) dc.getLongOrNull(col) else null
            while (dc.moveToNext()) {
                val contact = details[safeLong(contactIdColumn)] ?: continue
                when (safeString(mimeTypeColumn)) {
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                        safeString(emailAddressColumn)?.let {
                            contact.emailAddresses += EmailAddress(
                                it,
                                when (safeInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Email.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Email.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Email.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                        safeString(numberColumn)?.let { phone ->
                            contact.phoneNumbers += PhoneNumber(
                                phone,
                                when (safeInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE ->
                        safeString(addressColumn)?.let {
                            contact.postalAddresses += PostalAddress(
                                it,
                                when (safeInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK -> ContactInfoType.Work
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE ->
                        if (contact.organization == null) {
                            contact.organization = listOfNotNull(
                                safeString(jobTitleColumn)?.takeIf { it.isNotBlank() },
                                safeString(companyColumn)?.takeIf { it.isNotBlank() },
                            ).joinToString(", ").takeIf { it.isNotEmpty() }
                        }

                    // The name comes from the aggregated contact.
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> Unit

                    else -> {
                        contact.customActions += CustomContactAction(
                            label = safeString(data3Column) ?: continue,
                            packageName = safeString(accountTypeColumn) ?: continue,
                            mimeType = safeString(mimeTypeColumn) ?: continue,
                            uri = ContentUris.withAppendedId(
                                ContactsContract.Data.CONTENT_URI,
                                safeLong(idColumn) ?: continue
                            ),
                        )
                    }
                }
            }
        } ?: return emptyList()

        val defaultCountryIso = context.resources.configuration.locales[0].country
        return refs.map { ref ->
            val contact = details.getValue(ref.id)
            AndroidContact(
                id = ref.id,
                name = ref.name,
                phoneNumbers = contact.phoneNumbers.sortedByDescending {
                    it.number.count { !PhoneNumberUtils.isReallyDialable(it) }
                }.map {
                    val formattedNumber =
                        PhoneNumberUtils.formatNumber(it.number, defaultCountryIso)
                            ?: return@map it
                    it.copy(number = formattedNumber)
                }.distinctByEquality { a, b ->
                    if (Build.VERSION.SDK_INT < 31) {
                        PhoneNumberUtils.compare(context, a.number, b.number)
                    } else {
                        PhoneNumberUtils.areSamePhoneNumber(a.number, b.number, defaultCountryIso)
                    }
                },
                emailAddresses = contact.emailAddresses.distinct(),
                postalAddresses = contact.postalAddresses.distinct(),
                customActions = contact.customActions.distinct(),
                lookupKey = ref.lookupKey,
                organization = contact.organization,
            )
        }
    }

    private class ContactRef(
        val id: Long,
        val lookupKey: String,
        val name: String,
        val starred: Boolean,
        val rank: Int,
    )

    private class Details {
        val phoneNumbers = mutableListOf<PhoneNumber>()
        val emailAddresses = mutableListOf<EmailAddress>()
        val postalAddresses = mutableListOf<PostalAddress>()
        val customActions = mutableListOf<CustomContactAction>()
        var organization: String? = null
    }

    private companion object {
        const val MaxResults = 16
        const val MinPhoneDigits = 3

        const val RankNameStart = 0
        const val RankWordStart = 1
        const val RankNameContains = 2
        const val RankDetail = 3

        val Whitespace = Regex("\\s+")

        /** Whether this device's contacts provider accepts ESCAPE. Shared by every search. */
        val likeSupport = LikeEscapeSupport()
    }
}
