package dev.yashgarg.qbit.notifications

import android.content.Context
import androidx.core.content.edit
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint

internal fun validVapidKey(key: String): Boolean =
    key.length == 87 &&
        runCatching {
                val bytes = Base64.getUrlDecoder().decode(key)
                bytes.size == 65 &&
                    bytes.first() == 4.toByte() &&
                    Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) == key
            }
            .getOrDefault(false)

internal enum class PushStatus {
    OFF,
    REGISTERING,
    READY,
    UNAVAILABLE,
    FAILED,
    VAPID_REQUIRED,
}

internal data class PushState(
    val distributor: String? = null,
    val status: PushStatus = PushStatus.OFF,
)

/** One device-local subscription. Never include credentials in the server settings backup. */
internal class PushRegistration(private val context: Context) {
    private val prefs = context.getSharedPreferences("unified_push", Context.MODE_PRIVATE)
    private val current =
        MutableStateFlow(
            PushState(
                prefs.getString("distributor", null),
                PushStatus.valueOf(prefs.getString("status", null) ?: PushStatus.OFF.name),
            ),
        )
    val state = current.asStateFlow()
    private val instance
        get() = prefs.getString("instance", null)

    @Synchronized
    fun connect(distributor: String, vapid: String?) {
        require(vapid == null || validVapidKey(vapid))
        if (instance != null) return
        val id = UUID.randomUUID().toString()
        prefs.edit {
            putString("instance", id)
            putString("distributor", distributor)
            putString("vapid", vapid)
            putString("status", PushStatus.REGISTERING.name)
        }
        current.value = PushState(distributor, PushStatus.REGISTERING)
        refresh()
    }

    @Synchronized
    fun refresh() {
        val id = instance ?: return
        val distributor = current.value.distributor ?: return
        runCatching {
            check(distributor in UnifiedPush.getDistributors(context))
            if (UnifiedPush.getSavedDistributor(context) != distributor) {
                UnifiedPush.saveDistributor(context, distributor)
            }
            UnifiedPush.register(context, id, vapid = prefs.getString("vapid", null))
        }
            .onFailure { update(id, PushStatus.FAILED) }
    }

    @Synchronized
    fun disconnect() {
        val id = instance ?: return
        // Invalidate callbacks before unregistering. A later registration uses a fresh instance.
        clear(id)
        UnifiedPush.unregister(context, id)
    }

    @Synchronized
    fun clear(id: String) {
        if (instance != id) return
        prefs.edit { clear() }
        current.value = PushState()
    }

    @Synchronized
    fun update(id: String, status: PushStatus, subscription: String? = null) {
        if (instance != id) return
        prefs.edit {
            putString("status", status.name)
            putString("subscription", subscription)
        }
        current.value = current.value.copy(status = status)
    }

    fun endpoint(id: String, endpoint: PushEndpoint) {
        val keys = endpoint.pubKeySet
        if (keys == null || !endpoint.url.startsWith("https://", ignoreCase = true)) {
            update(id, PushStatus.FAILED)
            return
        }
        val subscription =
            JSONObject()
                .put("endpoint", endpoint.url)
                .put("keys", JSONObject().put("p256dh", keys.pubKey).put("auth", keys.auth))
        update(id, PushStatus.READY, subscription.toString())
    }

    fun subscription(): String? = prefs.getString("subscription", null)

    fun accepts(id: String) = instance == id && current.value.status == PushStatus.READY
}
