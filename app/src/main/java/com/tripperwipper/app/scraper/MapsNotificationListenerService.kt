package com.tripperwipper.app.scraper

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.service.SessionStateBus

class MapsNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != MAPS_PACKAGE) return
        val notification = sbn.notification ?: return
        if (!isNavigationNotification(notification)) return

        val extras = notification.extras ?: return
        var title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        var text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        var subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        if (title.isBlank() && text.isBlank()) {
            val remoteStrings = extractRemoteViewsTexts(notification)
            if (remoteStrings.isNotEmpty()) {
                title = remoteStrings.getOrNull(0).orEmpty()
                text = remoteStrings.getOrNull(1).orEmpty()
                if (subText.isBlank()) {
                    subText = remoteStrings.drop(2).joinToString(" · ")
                }
            }
        }
        if (title.isBlank() && text.isBlank()) return

        val bitmap = extractLargeIconBitmap(notification)
        val dHash = bitmap?.let { BitmapPerceptualHasher.computeDHash(it) }
        val prefs = SessionStateBus.displayPrefs.value

        val result = MapsNotificationParser.parse(
            title = title,
            text = text,
            subText = subText,
            bitmapDHash = dHash,
            handedness = prefs.trafficHandedness,
            customHashMappings = SessionStateBus.customHashMappings.value
        )

        if (result.wasUnmatched) {
            SessionStateBus.recordUnmatchedManeuver(
                UnmatchedManeuverEntry(
                    timestampMs = System.currentTimeMillis(),
                    rawTitle = title,
                    rawText = text,
                    rawSubText = subText,
                    dHashHex = dHash?.let { "0x%016X".format(it) } ?: "NONE"
                )
            )
        }
        SessionStateBus.updateNavState(result.navState)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == MAPS_PACKAGE) {
            SessionStateBus.updateNavState(NavState.Inactive)
        }
    }

    private fun isNavigationNotification(notification: Notification): Boolean {
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isNavCategory = notification.category == Notification.CATEGORY_NAVIGATION
        return isNavCategory || isOngoing
    }

    private fun extractLargeIconBitmap(notification: Notification): Bitmap? {
        val largeIcon: Icon? = notification.getLargeIcon()
        val drawable = largeIcon?.loadDrawable(this) ?: return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.coerceAtLeast(32)
        val height = drawable.intrinsicHeight.coerceAtLeast(32)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun extractRemoteViewsTexts(notification: Notification): List<String> {
        @Suppress("DEPRECATION")
        val rv = notification.bigContentView ?: notification.contentView ?: return emptyList()
        return runCatching {
            val container = FrameLayout(this)
            val inflated = rv.apply(this, container)
            val out = mutableListOf<String>()
            collectTextViews(inflated, out)
            out
        }.getOrDefault(emptyList())
    }

    private fun collectTextViews(view: View, out: MutableList<String>) {
        if (view is TextView) {
            val s = view.text?.toString()?.trim().orEmpty()
            if (s.isNotBlank()) out.add(s)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }

    companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"
    }
}
