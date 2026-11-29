package com.jarvis.ai

import android.content.Context

// Text la parse karto. null = command samajli nahi
fun jarvisParseMini(text: String): String? {
    val t = text.trim().lowercase()
    return if (t.isEmpty()) null else t
}

// Parse kelele command run karto
fun jarvisRunMini(context: Context, command: String) {
    // TODO: ithe actual logic yeil
}
