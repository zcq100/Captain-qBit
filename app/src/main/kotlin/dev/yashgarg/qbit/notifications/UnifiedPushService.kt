package dev.yashgarg.qbit.notifications

import android.app.PendingIntent
import android.content.Intent
import dev.yashgarg.qbit.QbitApplication
import dev.yashgarg.qbit.common.R as CommonR
import dev.yashgarg.qbit.utils.LocalizedContext
import dev.yashgarg.qbit.utils.nowMinutesOfDay
import dev.yashgarg.qbit.utils.shouldSilenceEventAlert
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

@Serializable
internal data class PushEvent(val type: String, val name: String = "") {
    companion object {
        fun parse(content: ByteArray, decrypted: Boolean): PushEvent? {
            if (!decrypted || content.size !in 1..3993) return null
            return runCatching {
                Json.decodeFromString<PushEvent>(
                    content.decodeToString(throwOnInvalidSequence = true),
                )
            }
                .getOrNull()
                ?.takeIf {
                    it.type in setOf("completed", "added", "checked", "test") &&
                        it.name.length <= 512
                }
        }
    }
}

class UnifiedPushService : PushService() {
    private val app
        get() = application as QbitApplication

    private val registration
        get() = app.pushRegistration

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) =
        registration.endpoint(instance, endpoint)

    override fun onUnregistered(instance: String) = registration.clear(instance)

    override fun onTempUnavailable(instance: String) =
        registration.update(instance, PushStatus.UNAVAILABLE)

    override fun onRegistrationFailed(reason: FailedReason, instance: String) =
        registration.update(
            instance,
            if (reason == FailedReason.VAPID_REQUIRED) PushStatus.VAPID_REQUIRED
            else PushStatus.FAILED,
        )

    override fun onMessage(message: PushMessage, instance: String) {
        if (!registration.accepts(instance)) return
        val event = PushEvent.parse(message.content, message.decrypted) ?: return
        val context = LocalizedContext.of(this)
        val title =
            when (event.type) {
                "completed" -> CommonR.string.status_download_complete
                "added" -> CommonR.string.status_torrent_added
                "checked" -> CommonR.string.status_check_complete
                else -> CommonR.string.push_test
            }
        val prefs = runBlocking { app.appPrefsStore.data.first() }
        val id = "push:${event.type}:${event.name}".hashCode()
        val intent =
            Intent(this, EventNotificationOpenActivity::class.java)
                .putExtra(EventNotifications.EXTRA_NOTIFICATION_ID, id)
        EventNotifications.post(
            context,
            id,
            context.getString(title),
            event.name.takeUnless { prefs.appLockEnabled || it.isBlank() }
                ?: context.getString(CommonR.string.app_name),
            PendingIntent.getActivity(
                this,
                id,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
            quiet =
                shouldSilenceEventAlert(
                    prefs.eventAlertMode,
                    nowMinutesOfDay(),
                    prefs.quietHoursStartMinutes,
                    prefs.quietHoursEndMinutes,
                ),
        )
    }
}
