package com.wspai.activitylogger

import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Explains what the app does with health data. Health Connect links to this screen. */
class PrivacyPolicyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (16 * resources.displayMetrics.density).toInt()
        val text = TextView(this).apply {
            setText(R.string.privacy_text)
            setPadding(padding, padding, padding, padding)
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }
}
