package com.diallearn.app

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class WidgetAuthActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = PrefsManager(this)
        val nextAction = if (prefs.isProtectionEnabled) "Turn Child Lock OFF" else "Turn Child Lock ON"
        ParentGateHelper.authenticate(
            activity = this,
            title = "DialLearn Quick Toggle",
            subtitle = nextAction,
            onSuccess = {
                QuickToggleWidget.performToggleNow(this)
                val status = if (prefs.isProtectionEnabled) "ON" else "OFF"
                Toast.makeText(this, "DialLearn: $status", Toast.LENGTH_SHORT).show()
                finish()
            },
            onCancel = { finish() }
        )
    }
}
