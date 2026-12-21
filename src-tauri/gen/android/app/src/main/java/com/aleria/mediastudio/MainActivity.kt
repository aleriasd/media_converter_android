package com.aleria.mediastudio

import android.content.Intent
import android.os.Bundle

object SharedIntentBridge {
    private val urlPattern = Regex("""https?://\S+""")

    @Volatile
    private var pendingUrl: String? = null

    fun ingest(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            val found = urlPattern.find(shared)?.value?.trimEnd('.', ',', ')') ?: return
            pendingUrl = found
        }
    }

    fun consume(): String? {
        val current = pendingUrl
        pendingUrl = null
        return current
    }
}

class MainActivity : TauriActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SharedIntentBridge.ingest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SharedIntentBridge.ingest(intent)
    }
}