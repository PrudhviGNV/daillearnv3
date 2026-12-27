package com.diallearn.app

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * Displays a gentle, non-touchable floating countdown pill (⏰ 10s..1s) over a locked app
 * during the last 10 seconds before re-locking, giving a 4-year-old calm transition notice.
 */
object CountdownOverlayManager {

    private var pillView: View? = null
    private var pillText: TextView? = null

    fun showOrUpdate(context: Context, secondsLeft: Long) {
        if (!Settings.canDrawOverlays(context)) return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return

        if (pillView == null) {
            try {
                val view = LayoutInflater.from(context).inflate(R.layout.view_countdown_pill, null)
                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = 24
                    y = 96
                }
                wm.addView(view, params)
                pillView = view
                pillText = view.findViewById(R.id.tvCountdownPill)
            } catch (_: Exception) {
                pillView = null
                pillText = null
            }
        }
        pillText?.text = "⏰ ${secondsLeft}s"
    }

    fun hide(context: Context) {
        val view = pillView ?: return
        pillView = null
        pillText = null
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeView(view)
        } catch (_: Exception) {
        }
    }
}
