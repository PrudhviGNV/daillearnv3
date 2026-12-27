package com.diallearn.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

class QuickToggleWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_SECRET_TAP = "com.diallearn.app.ACTION_WIDGET_SECRET_TAP"
        const val ACTION_BODY_TAP = "com.diallearn.app.ACTION_WIDGET_BODY_TAP"

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, QuickToggleWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, mgr, id)
            }
        }

        private fun updateSingleWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = PrefsManager(context)
            val enabled = prefs.isProtectionEnabled
            val mode = prefs.widgetToggleMode

            val views = RemoteViews(context.packageName, R.layout.widget_quick_toggle)
            views.setTextViewText(R.id.widgetLabel, if (enabled) "DL · ON" else "DL · OFF")
            views.setTextColor(
                R.id.widgetStatusDot,
                ContextCompat.getColor(
                    context,
                    if (enabled) R.color.widget_dot_on else R.color.widget_dot_off
                )
            )
            views.setTextViewText(
                R.id.widgetCornerHint,
                if (mode == PrefsManager.WIDGET_SECRET_CORNER) "·" else ""
            )

            views.setOnClickPendingIntent(R.id.widgetSecretCorner, makeBroadcastPending(context, ACTION_SECRET_TAP, 101))
            views.setOnClickPendingIntent(R.id.widgetBodyZone, makeBroadcastPending(context, ACTION_BODY_TAP, 102))
            mgr.updateAppWidget(widgetId, views)
        }

        private fun makeBroadcastPending(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, QuickToggleWidget::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun performToggleNow(context: Context) {
            val prefs = PrefsManager(context)
            val newState = !prefs.isProtectionEnabled
            prefs.isProtectionEnabled = newState
            if (!newState) {
                CountdownOverlayManager.hide(context)
                AudioSilenceManager.restoreMediaAudio(context)
            } else {
                prefs.forceRelockNow()
            }
            buzzConfirm(context, newState)
            updateAllWidgets(context)
        }

        private fun buzzConfirm(context: Context, turnedOn: Boolean) {
            val ms = if (turnedOn) 45L else 25L
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vib?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(ms)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateSingleWidget(context, appWidgetManager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val mode = PrefsManager(context).widgetToggleMode
        when (intent.action) {
            ACTION_SECRET_TAP -> {
                if (mode == PrefsManager.WIDGET_BIOMETRIC) launchBiometricToggle(context)
                else performToggleNow(context)
            }
            ACTION_BODY_TAP -> {
                when (mode) {
                    PrefsManager.WIDGET_SECRET_CORNER -> Unit
                    PrefsManager.WIDGET_BIOMETRIC -> launchBiometricToggle(context)
                    PrefsManager.WIDGET_DIRECT -> performToggleNow(context)
                }
            }
        }
    }

    private fun launchBiometricToggle(context: Context) {
        val authIntent = Intent(context, WidgetAuthActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(authIntent)
    }
}
