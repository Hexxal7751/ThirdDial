package com.thirddial.app.data

import android.content.ContentProviderOperation
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import java.io.ByteArrayOutputStream

fun <T> Context.query(
    uri: Uri,
    columns: Array<String>,
    selection: String? = null,
    args: Array<String>? = null,
    sort: String? = null,
    map: (Cursor) -> T,
): List<T> = runCatching {
    contentResolver.query(uri, columns, selection, args, sort)?.use { cursor ->
        buildList { while (cursor.moveToNext()) add(map(cursor)) }
    }
}.getOrNull() ?: emptyList()

data class Contact(val id: Long, val lookup: String, val name: String, val photo: String?, val numbers: List<String>)
data class Entry(val id: Long?, val value: String)
data class ContactData(
    val id: Long = 0,
    val lookup: String = "",
    val rawId: Long = 0,
    val photo: String? = null,
    val name: Entry = Entry(null, ""),
    val phones: List<Entry> = listOf(Entry(null, "")),
    val emails: List<Entry> = emptyList(),
    val org: Entry = Entry(null, ""),
    val note: Entry = Entry(null, ""),
)

private data class DataRow(val id: Long, val mime: String, val value: String, val rawId: Long)

object ContactsRepo {
    fun all(c: Context): List<Contact> {
        val numbers = c.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER)) {
            it.getLong(0) to (it.getString(1) ?: "")
        }.groupBy({ it.first }, { it.second })
        val columns = arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)
        return c.query(Contacts.CONTENT_URI, columns, sort = "${Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED") {
            val id = it.getLong(0)
            Contact(id, it.getString(1) ?: "", it.getString(2) ?: "", it.getString(3), numbers[id].orEmpty().distinct())
        }.filter { it.name.isNotBlank() }
    }

    fun lookup(c: Context, number: String): Contact? {
        if (number.isBlank()) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val columns = arrayOf(
            ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY,
            ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI,
        )
        return c.query(uri, columns) {
            Contact(it.getLong(0), it.getString(1) ?: "", it.getString(2) ?: number, it.getString(3), listOf(number))
        }.firstOrNull()
    }

    fun detail(c: Context, id: Long): ContactData? {
        val headColumns = arrayOf(Contacts.LOOKUP_KEY, Contacts.PHOTO_URI, Contacts.NAME_RAW_CONTACT_ID)
        val head = c.query(Contacts.CONTENT_URI, headColumns, "${Contacts._ID}=?", arrayOf("$id")) {
            Triple(it.getString(0) ?: "", it.getString(1), it.getLong(2))
        }.firstOrNull() ?: return null
        val columns = arrayOf(Data._ID, Data.MIMETYPE, Data.DATA1, Data.RAW_CONTACT_ID)
        val rows = c.query(Data.CONTENT_URI, columns, "${Data.CONTACT_ID}=?", arrayOf("$id")) {
            DataRow(it.getLong(0), it.getString(1) ?: "", it.getString(2) ?: "", it.getLong(3))
        }
        fun of(mime: String) = rows.filter { it.mime == mime && it.value.isNotBlank() }.map { Entry(it.id, it.value) }
        val names = rows.filter { it.mime == StructuredName.CONTENT_ITEM_TYPE }
        val name = names.firstOrNull { it.rawId == head.third } ?: names.firstOrNull()
        return ContactData(
            id = id, lookup = head.first, rawId = head.third, photo = head.second,
            name = Entry(name?.id, name?.value ?: ""),
            phones = of(Phone.CONTENT_ITEM_TYPE),
            emails = of(Email.CONTENT_ITEM_TYPE),
            org = of(Organization.CONTENT_ITEM_TYPE).firstOrNull() ?: Entry(null, ""),
            note = of(Note.CONTENT_ITEM_TYPE).firstOrNull() ?: Entry(null, ""),
        )
    }

    fun save(c: Context, old: ContactData?, new: ContactData, photo: ByteArray?): Boolean = runCatching {
        val ops = ArrayList<ContentProviderOperation>()
        if (old == null) {
            ops.add(
                ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                    .withValue(RawContacts.ACCOUNT_TYPE, null)
                    .withValue(RawContacts.ACCOUNT_NAME, null).build()
            )
        }
        fun insert(mime: String, values: Map<String, Any?>) {
            val op = ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, mime)
            if (old == null) op.withValueBackReference(Data.RAW_CONTACT_ID, 0)
            else op.withValue(Data.RAW_CONTACT_ID, old.rawId)
            values.forEach { (key, value) -> op.withValue(key, value) }
            ops.add(op.build())
        }
        fun sync(mime: String, before: List<Entry>, after: List<Entry>, extra: Map<String, Any?> = emptyMap()) {
            val kept = after.filter { it.value.isNotBlank() }
            before.filter { b -> b.id != null && kept.none { it.id == b.id } }.forEach {
                ops.add(
                    ContentProviderOperation.newDelete(Data.CONTENT_URI)
                        .withSelection("${Data._ID}=?", arrayOf("${it.id}")).build()
                )
            }
            kept.forEach { entry ->
                if (entry.id == null) {
                    insert(mime, mapOf<String, Any?>(Data.DATA1 to entry.value.trim()) + extra)
                } else if (before.none { it.id == entry.id && it.value == entry.value }) {
                    ops.add(
                        ContentProviderOperation.newUpdate(Data.CONTENT_URI)
                            .withSelection("${Data._ID}=?", arrayOf("${entry.id}"))
                            .withValue(Data.DATA1, entry.value.trim()).build()
                    )
                }
            }
        }
        val name = new.name.value.trim()
        if (name.isNotEmpty() && name != old?.name?.value) {
            val nameId = old?.name?.id
            if (nameId == null) {
                insert(StructuredName.CONTENT_ITEM_TYPE, mapOf(StructuredName.DISPLAY_NAME to name))
            } else {
                val op = ContentProviderOperation.newUpdate(Data.CONTENT_URI)
                    .withSelection("${Data._ID}=?", arrayOf("$nameId"))
                    .withValue(StructuredName.DISPLAY_NAME, name)
                listOf(
                    StructuredName.GIVEN_NAME, StructuredName.FAMILY_NAME, StructuredName.MIDDLE_NAME,
                    StructuredName.PREFIX, StructuredName.SUFFIX,
                ).forEach { op.withValue(it, null) }
                ops.add(op.build())
            }
        }
        sync(Phone.CONTENT_ITEM_TYPE, old?.phones.orEmpty(), new.phones, mapOf(Phone.TYPE to Phone.TYPE_MOBILE))
        sync(Email.CONTENT_ITEM_TYPE, old?.emails.orEmpty(), new.emails, mapOf(Email.TYPE to Email.TYPE_HOME))
        sync(Organization.CONTENT_ITEM_TYPE, listOfNotNull(old?.org), listOf(new.org))
        sync(Note.CONTENT_ITEM_TYPE, listOfNotNull(old?.note), listOf(new.note))
        if (photo != null) {
            if (old != null) {
                ops.add(
                    ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection(
                        "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
                        arrayOf("${old.rawId}", Photo.CONTENT_ITEM_TYPE),
                    ).build()
                )
            }
            insert(Photo.CONTENT_ITEM_TYPE, mapOf(Photo.PHOTO to photo))
        }
        c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }.isSuccess

    fun delete(c: Context, id: Long, lookup: String): Boolean = runCatching {
        c.contentResolver.delete(Contacts.getLookupUri(id, lookup)!!, null, null) > 0
    }.getOrDefault(false)

    fun groups(c: Context): Map<String, Set<Long>> {
        val titles = c.query(
            ContactsContract.Groups.CONTENT_URI,
            arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE),
            "${ContactsContract.Groups.DELETED}=0",
        ) { it.getLong(0) to (it.getString(1) ?: "") }.toMap()
        return c.query(
            Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.DATA1),
            "${Data.MIMETYPE}=?", arrayOf(GroupMembership.CONTENT_ITEM_TYPE),
        ) { (titles[it.getLong(1)] ?: "") to it.getLong(0) }
            .filter { it.first.isNotBlank() }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }
    }

    fun photoBytes(c: Context, uri: Uri): ByteArray? = runCatching {
        val source = ImageDecoder.createSource(c.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val sample = maxOf(info.size.width, info.size.height) / 720
            if (sample > 1) decoder.setTargetSampleSize(sample)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }.getOrNull()
}