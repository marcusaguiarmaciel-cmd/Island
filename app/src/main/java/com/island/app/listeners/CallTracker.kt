package com.island.app.listeners

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.StatusBarNotification
import com.island.app.core.coordinator.IslandCoordinator
import com.island.app.core.model.IslandActivity

/**
 * Event-driven call detector that reads Notification.CATEGORY_CALL and Notification.CallStyle
 * notifications (Samsung Dialer, Google Phone, WhatsApp, Telegram, Meet, Discord, etc.)
 * without requiring intrusive telephony permissions.
 */
class CallTracker(
    private val context: Context,
    private val coordinator: IslandCoordinator
) {
    private val activeCallKeys = mutableSetOf<String>()

    fun onNotificationPosted(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification ?: return false
        if (!isCallNotification(notification)) return false

        val extras = notification.extras
        val callerName = extractCallerName(notification, sbn.packageName)
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val appLabel = resolveAppLabel(sbn.packageName)

        val actions = extractCallActions(notification)
        val isOngoingChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) &&
            notification.`when` > 0L

        val isIncoming = when {
            actions.answerIntent != null -> true
            notification.fullScreenIntent != null && !isOngoingChronometer -> true
            isOngoingChronometer -> false
            rawText.contains("recebida", ignoreCase = true) ||
                rawText.contains("incoming", ignoreCase = true) ||
                rawText.contains("chamando", ignoreCase = true) ||
                rawText.contains("ringing", ignoreCase = true) -> true
            else -> false
        }

        val subtitle = when {
            rawText.isNotBlank() -> rawText
            isIncoming -> "Chamada recebida • $appLabel"
            else -> "Em chamada • $appLabel"
        }

        val startTimeMs = when {
            notification.`when` > 0L -> notification.`when`
            else -> sbn.postTime
        }

        val avatar = extractAvatar(notification)
        val activityId = callActivityId(sbn.key)
        activeCallKeys.add(sbn.key)

        val callActivity = IslandActivity.Call(
            id = activityId,
            callerName = callerName,
            subtitle = subtitle,
            avatar = avatar,
            isIncoming = isIncoming,
            startTimeMs = startTimeMs,
            answerIntent = actions.answerIntent,
            declineOrHangupIntent = actions.declineOrHangupIntent,
            secondaryActionIntent = actions.secondaryIntent,
            secondaryActionLabel = actions.secondaryLabel,
            contentIntent = notification.contentIntent,
            isSimulated = false,
            priority = if (isIncoming) 100 else 90,
            packageName = sbn.packageName,
            accentColorArgb = 0xFF30D158
        )

        coordinator.upsertActivity(callActivity)
        if (isIncoming) {
            coordinator.expandForIncomingCall()
        }
        return true
    }

    fun onNotificationRemoved(sbn: StatusBarNotification): Boolean {
        if (!activeCallKeys.remove(sbn.key)) return false
        coordinator.removeActivity(callActivityId(sbn.key))
        return true
    }

    fun clearAll() {
        activeCallKeys.forEach { key ->
            coordinator.removeActivity(callActivityId(key))
        }
        activeCallKeys.clear()
    }

    private fun isCallNotification(notification: Notification): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        val template = notification.extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        return template.contains("CallStyle", ignoreCase = true)
    }

    private fun extractCallerName(notification: Notification, packageName: String): String {
        val extras = notification.extras
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val person = extras.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)
            val personName = person?.name?.toString()?.takeIf { it.isNotBlank() }
            if (personName != null) return personName
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() }
        if (title != null) return title

        return resolveAppLabel(packageName)
    }

    private data class CallActions(
        val answerIntent: PendingIntent? = null,
        val declineOrHangupIntent: PendingIntent? = null,
        val secondaryIntent: PendingIntent? = null,
        val secondaryLabel: String? = null
    )

    private fun extractCallActions(notification: Notification): CallActions {
        val extras = notification.extras
        var answer: PendingIntent? = null
        var declineOrHangup: PendingIntent? = null
        var secondary: PendingIntent? = null
        var secondaryLabel: String? = null

        // API 31+ CallStyle explicit PendingIntent extras
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            answer = extras.getParcelable(Notification.EXTRA_ANSWER_INTENT)
            @Suppress("DEPRECATION")
            declineOrHangup = extras.getParcelable<PendingIntent>(Notification.EXTRA_DECLINE_INTENT)
                ?: extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT)
        }

        // Fallback & extra actions from Notification.actions (works across all OEMs & VoIP apps)
        val actions = notification.actions.orEmpty()
        for (action in actions) {
            val title = action.title?.toString().orEmpty()
            val intent = action.actionIntent ?: continue

            when {
                answer == null && matchesKeywords(title, ANSWER_KEYWORDS) -> {
                    answer = intent
                }
                declineOrHangup == null && matchesKeywords(title, DECLINE_OR_HANGUP_KEYWORDS) -> {
                    declineOrHangup = intent
                }
                secondary == null && matchesKeywords(title, SECONDARY_KEYWORDS) -> {
                    secondary = intent
                    secondaryLabel = title
                }
            }
        }

        return CallActions(
            answerIntent = answer,
            declineOrHangupIntent = declineOrHangup,
            secondaryIntent = secondary,
            secondaryLabel = secondaryLabel
        )
    }

    private fun extractAvatar(notification: Notification): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val person = notification.extras.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)
            val personBitmap = iconToBitmap(person?.icon)
            if (personBitmap != null) return personBitmap
        }
        return iconToBitmap(notification.getLargeIcon())
    }

    private fun iconToBitmap(icon: Icon?): Bitmap? {
        if (icon == null) return null
        val drawable = runCatching { icon.loadDrawable(context) }.getOrNull() ?: return null
        return drawableToScaledBitmap(drawable, MAX_AVATAR_SIZE_PX)
    }

    private fun drawableToScaledBitmap(drawable: Drawable, maxSizePx: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= maxSizePx && src.height <= maxSizePx) return src
            return runCatching {
                Bitmap.createScaledBitmap(src, maxSizePx, maxSizePx, true)
            }.getOrDefault(src)
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxSizePx) ?: maxSizePx
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxSizePx) ?: maxSizePx
        return runCatching {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
    }

    private fun matchesKeywords(text: String, keywords: List<String>): Boolean {
        val normalized = text.lowercase()
        return keywords.any { normalized.contains(it) }
    }

    private fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault("Telefone")
    }

    private fun callActivityId(notificationKey: String): String = "call:$notificationKey"

    companion object {
        private const val MAX_AVATAR_SIZE_PX = 128

        private val ANSWER_KEYWORDS = listOf(
            "atender", "aceitar", "responder", "answer", "accept", "join"
        )
        private val DECLINE_OR_HANGUP_KEYWORDS = listOf(
            "recusar", "rejeitar", "desligar", "encerrar", "finalizar", "sair",
            "decline", "reject", "hang up", "end", "dismiss", "leave"
        )
        private val SECONDARY_KEYWORDS = listOf(
            "mudo", "silenciar", "alto-falante", "viva-voz", "mute", "speaker"
        )
    }
}
