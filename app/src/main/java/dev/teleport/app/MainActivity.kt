package dev.teleport.app

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Teleport ${BuildConfig.VERSION_NAME}"
            textSize = 24f
            setPadding(48, 160, 48, 48)
        })
    }
}
