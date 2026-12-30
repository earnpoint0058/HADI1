package com.example.proxystore

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class PaymentNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName.orEmpty()
        val extras = sbn.notification?.extras ?: return
        val combined = listOf(
            extras.getCharSequence("android.title")?.toString().orEmpty(),
            extras.getCharSequence("android.text")?.toString().orEmpty(),
            extras.getCharSequence("android.bigText")?.toString().orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" ")
        val parsed = PaymentParser.parse(combined, pkg) ?: return
        FirebaseSmsUploader.pushPayment(applicationContext, parsed) { _, _ -> }
    }
}
