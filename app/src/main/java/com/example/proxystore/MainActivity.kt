package com.example.proxystore

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.proxystore.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.etFirebaseUrl.setText(FirebaseSmsUploader.getFirebaseUrl(this))
        binding.etAuthToken.setText(FirebaseSmsUploader.getAuthToken(this))
        binding.btnSaveConfig.setOnClickListener {
            val url = binding.etFirebaseUrl.text.toString().trim()
            val auth = binding.etAuthToken.text.toString().trim()
            if (!url.startsWith("https://")) {
                Toast.makeText(this, "Enter valid https:// Firebase URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            FirebaseSmsUploader.saveConfig(this, url, auth)
            Toast.makeText(this, "Config saved!", Toast.LENGTH_SHORT).show()
            refreshUi()
        }
        binding.btnGrantAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        binding.btnTestSend.setOnClickListener {
            val parsed = PaymentParser.parse(binding.etTestSms.text.toString().trim())
            if (parsed == null) {
                Toast.makeText(this, "bKash/Nagad TrxID or Amount not found", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            FirebaseSmsUploader.pushPayment(this, parsed, skipDedup = true) { _, msg ->
                runOnUiThread {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    refreshUi()
                }
            }
        }
        binding.btnClearLogs.setOnClickListener {
            FirebaseSmsUploader.clearLogs(this)
            refreshUi()
        }
        refreshUi()
    }
    override fun onResume() { super.onResume(); refreshUi() }
    private fun isNotificationListenerEnabled(): Boolean {
        val cn = ComponentName(this, PaymentNotificationListener::class.java)
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(cn.flattenToString())
    }
    private fun refreshUi() {
        val active = isNotificationListenerEnabled()
        binding.tvStatusBadge.text = if (active) "ACTIVE" else "OFF"
        binding.tvStatusBadge.setBackgroundResource(if (active) R.drawable.bg_pill_active else R.drawable.bg_pill_off)
        binding.tvListenerStatus.text = if (active) {
            "bKash & Nagad auto-detect + auto-push enabled"
        } else {
            "Tap Enable Listener to allow bKash/Nagad notifications"
        }
        binding.tvPushedCount.text = "${FirebaseSmsUploader.getPushedCount(this)} Txn"
        binding.tvLastTxn.text = FirebaseSmsUploader.getLastTxn(this)
        binding.tvLogs.text = FirebaseSmsUploader.getLogs(this)
    }
}
