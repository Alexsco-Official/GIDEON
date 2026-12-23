package com.gideon.bridge

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Single entry point for every structured tool call Gideon can run.
 * Backend sends action_trigger as JSON:
 *   {"tool": "sms", "params": {"number": "...", "message": "..."}}
 *
 * Same shape as OfflineCommandHandler: one object, one dispatcher,
 * private functions per command. Nine tools used to live in nine
 * separate files, each with its own copy of the permission-request
 * boilerplate. Consolidated here for the same reason
 * OfflineCommandHandler is one file, easier to scan and edit as one
 * piece on a single device, and the permission helper is now shared
 * instead of duplicated nine times.
 *
 * Called from GideonClient.executeActionTrigger() once it confirms
 * action_trigger parses as JSON with a "tool" field.
 */
object CommandToolHandler {

    private const val TAG = "CommandToolHandler"
    private const val CALENDAR_EVENT_DURATION_MS = 60 * 60 * 1000L
    private const val FILESEARCH_MAX_RESULTS = 10

    /**
     * Routes to the matching command. Returns true if a tool with this
     * name was found and dispatched (regardless of whether execution
     * itself succeeded), false if unrecognized, so the caller knows to
     * fall back to phrase matching instead.
     */
    fun dispatch(context: Context, toolName: String, params: JSONObject): Boolean {
        try {
            when (toolName.lowercase()) {
                "sms" -> handleSms(context, params)
                "calendar" -> handleCalendar(context, params)
                "email" -> handleEmail(context, params)
                "clipboard" -> handleClipboard(context, params)
                "navigate" -> handleNavigate(context, params)
                "location" -> handleLocation(context)
                "whatsapp" -> handleWhatsApp(context, params)
                "contact" -> handleContact(context, params)
                "filesearch" -> handleFileSearch(context, params)
                else -> {
                    Log.w(TAG, "No tool registered for name: $toolName")
                    return false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tool '$toolName' threw during execute: ${e.message}")
        }
        return true
    }

    // ── SMS ──────────────────────────────────────────────────
    private fun handleSms(context: Context, params: JSONObject) {
        val number = params.optString("number", "").trim()
        val message = params.optString("message", "").trim()

        if (number.isBlank() || message.isBlank()) {
            Log.w(TAG, "sms: missing number or message: $params")
            return
        }
        if (!hasPermission(context, Manifest.permission.SEND_SMS)) {
            requestPermission(context, "sms")
            return
        }

        val smsManager = context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        if (message.length > 160) {
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(number, null, parts, null, null)
        } else {
            smsManager.sendTextMessage(number, null, message, null, null)
        }
        Log.d(TAG, "sms: sent to $number")
    }

    // ── CALENDAR ─────────────────────────────────────────────
    private fun handleCalendar(context: Context, params: JSONObject) {
        val title = params.optString("title", "").trim()
        val dateStr = params.optString("date", "").trim()
        val timeStr = params.optString("time", "").trim()

        if (title.isBlank() || dateStr.isBlank() || timeStr.isBlank()) {
            Log.w(TAG, "calendar: missing title, date, or time: $params")
            return
        }

        val startMillis = try {
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            format.timeZone = TimeZone.getDefault()
            format.parse("$dateStr $timeStr")?.time
        } catch (e: Exception) {
            null
        }
        if (startMillis == null) {
            Log.w(TAG, "calendar: could not parse date/time: $dateStr $timeStr")
            return
        }

        if (!hasPermission(context, Manifest.permission.WRITE_CALENDAR) ||
            !hasPermission(context, Manifest.permission.READ_CALENDAR)) {
            requestPermission(context, "calendar")
            return
        }

        val calendarId = findWritableCalendarId(context)
        if (calendarId == null) {
            Log.e(TAG, "calendar: no writable calendar found on this device")
            return
        }

        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, startMillis + CALENDAR_EVENT_DURATION_MS)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        if (uri != null) {
            Log.d(TAG, "calendar: event created '$title' at $dateStr $timeStr (id ${ContentUris.parseId(uri)})")
        } else {
            Log.e(TAG, "calendar: insert returned null uri")
        }
    }

    private fun findWritableCalendarId(context: Context): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection, null, null, null
        )?.use { cursor ->
            var fallbackId: Long? = null
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val accessLevel = cursor.getInt(1)
                val isPrimary = cursor.getInt(2)
                if (accessLevel >= CalendarContract.Calendars.CAL_ACCESS_OWNER) {
                    if (isPrimary == 1) return id
                    if (fallbackId == null) fallbackId = id
                }
            }
            return fallbackId
        }
        return null
    }

    // ── EMAIL ────────────────────────────────────────────────
    private fun handleEmail(context: Context, params: JSONObject) {
        val to = params.optString("to", "").trim()
        val subject = params.optString("subject", "")
        val body = params.optString("body", "")

        if (to.isBlank()) {
            Log.w(TAG, "email: missing 'to': $params")
            return
        }

        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Log.d(TAG, "email: mail app opened, draft to $to")
    }

    // ── CLIPBOARD ────────────────────────────────────────────
    private fun handleClipboard(context: Context, params: JSONObject) {
        val text = params.optString("text", "").trim()
        if (text.isBlank()) {
            Log.w(TAG, "clipboard: missing 'text': $params")
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Gideon", text))
        Log.d(TAG, "clipboard: copied text")
    }

    // ── NAVIGATE ─────────────────────────────────────────────
    private fun handleNavigate(context: Context, params: JSONObject) {
        val destination = params.optString("destination", "").trim()
        if (destination.isBlank()) {
            Log.w(TAG, "navigate: missing 'destination': $params")
            return
        }
        val encoded = Uri.encode(destination)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Log.d(TAG, "navigate: launched to $destination")
    }

    // ── LOCATION ─────────────────────────────────────────────
    // Read action, loops the result back through GideonClient.sendCommand()
    // so the model can respond with it. NOTE: the reply still needs your
    // chat UI wired in to actually display it, same gap as before.
    private fun handleLocation(context: Context) {
        if (!hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            !hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            requestPermission(context, "location")
            return
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        var bestLocation: android.location.Location? = null
        for (provider in providers) {
            try {
                if (!locationManager.isProviderEnabled(provider)) continue
                val loc = locationManager.getLastKnownLocation(provider) ?: continue
                if (bestLocation == null || loc.accuracy < bestLocation!!.accuracy) {
                    bestLocation = loc
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "location: permission denied at read time: ${e.message}")
            }
        }

        if (bestLocation == null) {
            Log.w(TAG, "location: no last known location from any provider")
            return
        }

        val lat = bestLocation.latitude
        val lng = bestLocation.longitude
        val addressText = try {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.getDefault())
                .getFromLocation(lat, lng, 1)?.firstOrNull()?.getAddressLine(0)
        } catch (e: Exception) {
            Log.w(TAG, "location: reverse geocoding failed: ${e.message}")
            null
        }

        val description = addressText ?: "coordinates $lat, $lng"
        Log.d(TAG, "location: resolved $description")

        GideonClient.sendCommand(
            action = "location_result",
            data = "My current location is $description."
        ) { reply ->
            if (reply.isNotBlank()) {
                Log.d(TAG, "location: model replied: $reply")
                GideonClient.deliverChatReply(reply)
            }
        }
    }

    // ── WHATSAPP ─────────────────────────────────────────────
    private fun handleWhatsApp(context: Context, params: JSONObject) {
        val number = params.optString("number", "").trim().replace(Regex("[\\s\\-()]"), "")
        val message = params.optString("message", "")

        if (number.isBlank()) {
            Log.w(TAG, "whatsapp: missing 'number': $params")
            return
        }
        val encodedMessage = Uri.encode(message)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://wa.me/$number?text=$encodedMessage")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Log.d(TAG, "whatsapp: opened for $number")
    }

    // ── CONTACT ──────────────────────────────────────────────
    private fun handleContact(context: Context, params: JSONObject) {
        val contactName = params.optString("name", "").trim()
        val phone = params.optString("phone", "").trim()

        if (contactName.isBlank() || phone.isBlank()) {
            Log.w(TAG, "contact: missing name or phone: $params")
            return
        }
        if (!hasPermission(context, Manifest.permission.WRITE_CONTACTS)) {
            requestPermission(context, "contact")
            return
        }

        val rcValues = ContentValues().apply {
            put(ContactsContract.RawContacts.ACCOUNT_TYPE, null as String?)
            put(ContactsContract.RawContacts.ACCOUNT_NAME, null as String?)
        }
        val rawContactUri = context.contentResolver.insert(
            ContactsContract.RawContacts.CONTENT_URI, rcValues
        )
        val rawContactId = rawContactUri?.let { ContentUris.parseId(it) }
        if (rawContactId == null) {
            Log.e(TAG, "contact: could not create raw contact")
            return
        }

        val nameValues = ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
            put(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
            )
            put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, contactName)
        }
        context.contentResolver.insert(ContactsContract.Data.CONTENT_URI, nameValues)

        val phoneValues = ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
            put(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
            )
            put(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
            put(
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
            )
        }
        context.contentResolver.insert(ContactsContract.Data.CONTENT_URI, phoneValues)
        Log.d(TAG, "contact: created $contactName, $phone")
    }

    // ── FILESEARCH ───────────────────────────────────────────
    // Read action, same loop-back pattern as location.
    // LIMITATION: generic documents may return incomplete results
    // without Storage Access Framework, media types are reliable.
    private fun handleFileSearch(context: Context, params: JSONObject) {
        val query = params.optString("query", "").trim()
        if (query.isBlank()) {
            Log.w(TAG, "filesearch: missing 'query': $params")
            return
        }

        val hasStoragePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            hasPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (!hasStoragePermission) {
            requestPermission(context, "filesearch")
            return
        }

        val fileNames = mutableListOf<String>()
        try {
            val projection = arrayOf(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("%$query%")
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection, selection, selectionArgs,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                while (cursor.moveToNext() && fileNames.size < FILESEARCH_MAX_RESULTS) {
                    fileNames.add(cursor.getString(nameCol))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "filesearch: query error: ${e.message}")
        }

        val description = if (fileNames.isEmpty()) {
            "I searched for files matching \"$query\" and found nothing."
        } else {
            "I found these files matching \"$query\": ${fileNames.joinToString(", ")}"
        }
        Log.d(TAG, description)

        GideonClient.sendCommand(action = "filesearch_result", data = description) { reply ->
            if (reply.isNotBlank()) {
                Log.d(TAG, "filesearch: model replied: $reply")
                GideonClient.deliverChatReply(reply)
            }
        }
    }

    // ── SHARED HELPERS ───────────────────────────────────────
    private fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermission(context: Context, forTool: String) {
        try {
            val permissions = when (forTool) {
                "sms" -> arrayOf(Manifest.permission.SEND_SMS)
                "calendar" -> arrayOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR
                )
                "location" -> arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
                "contact" -> arrayOf(Manifest.permission.WRITE_CONTACTS)
                "filesearch" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_AUDIO
                    )
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                else -> emptyArray()
            }
            if (permissions.isEmpty()) return
            Log.w(TAG, "$forTool: requesting only its required permission(s)")
            PermissionActivity.requestForFeature(context, forTool, permissions)
        } catch (e: Exception) {
            Log.e(TAG, "Could not open PermissionActivity: ${e.message}")
        }
    }
}
