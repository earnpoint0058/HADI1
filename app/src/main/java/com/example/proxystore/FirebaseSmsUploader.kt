package com.example.proxystore

import android.content.Context
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FirebaseSmsUploader {
    private const val PREFS_NAME = "auto_deposit_prefs"
    private const val KEY_FB_URL = "firebase_url"
    private const val KEY_AUTH = "auth_token"
    private const val KEY_LOGS = "logs"
    private const val KEY_COUNT = "pushed_count"
    private const val KEY_LAST_TXN = "last_txn"
    private const val KEY_SEEN_TRX = "seen_trx"

    fun saveConfig(context: Context, firebaseUrl: String, authToken: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_FB_URL, firebaseUrl.trim().trimEnd('/'))
            .putString(KEY_AUTH, authToken.trim()).apply()
    }
    fun getFirebaseUrl(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FB_URL, "") ?: ""
    fun getAuthToken(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_AUTH, "") ?: ""
    fun getPushedCount(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_COUNT, 0)
    fun getLastTxn(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LAST_TXN, "None") ?: "None"
    fun clearLogs(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LOGS, "").apply()
    }
    fun appendLog(context: Context, line: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val prev = prefs.getString(KEY_LOGS, "") ?: ""
        val updated = ("[$ts] $line\n$prev").lines().take(50).joinToString("\n")
        prefs.edit().putString(KEY_LOGS, updated).apply()
    }
    fun getLogs(context: Context): String {
        val v = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LOGS, "") ?: ""
        return if (v.isBlank()) "Waiting for bKash / Nagad transactions..." else v
    }
    private fun isDuplicate(context: Context, trxId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN_TRX, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (seen.contains(trxId)) return true
        seen.add(trxId)
        if (seen.size > 300) seen.remove(seen.first())
        prefs.edit().putStringSet(KEY_SEEN_TRX, seen).apply()
        return false
    }
    fun pushPayment(context: Context, parsed: PaymentParser.ParsedPayment, skipDedup: Boolean = false, onResult: (Boolean, String) -> Unit) {
        val baseUrl = getFirebaseUrl(context)
        if (baseUrl.isBlank()) {
            appendLog(context, "ERR: Set Firebase URL first")
            onResult(false, "Set Firebase URL first")
            return
        }
        if (!skipDedup && isDuplicate(context, parsed.trxId)) {
            val msg = "Skipped duplicate ${parsed.trxId}"
            appendLog(context, "SKIP: $msg")
            onResult(true, msg)
            return
        }
        Thread {
            try {
                val auth = getAuthToken(context)
                val query = if (auth.isNotBlank()) "?auth=$auth" else ""
                val endpoint = "$baseUrl/incoming_sms/${parsed.trxId}.json$query"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"; connectTimeout = 10000; readTimeout = 10000; doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val payload = JSONObject().apply {
                    put("platform", parsed.platform); put("trx_id", parsed.trxId); put("amount", parsed.amount)
                    put("source", "AutoDepositBridge_v5"); put("timestamp", System.currentTimeMillis() / 1000)
                }.toString()
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
                val code = conn.responseCode; conn.disconnect()
                val ok = code in 200..299
                if (ok) {
                    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val nextCount = prefs.getInt(KEY_COUNT, 0) + 1
                    prefs.edit().putInt(KEY_COUNT, nextCount).putString(KEY_LAST_TXN, "${parsed.platform} ${parsed.trxId}").apply()
                }
                val msg = if (ok) "AUTO-PUSHED ${parsed.platform} ${parsed.trxId} (${parsed.amount} BDT)" else "HTTP $code"
                appendLog(context, if (ok) "OK: $msg" else "ERR: $msg")
                onResult(ok, msg)
            } catch (e: Exception) {
                val err = e.message ?: "Network error"
                appendLog(context, "ERR: $err"); onResult(false, err)
            }
        }.start()
    }
}
