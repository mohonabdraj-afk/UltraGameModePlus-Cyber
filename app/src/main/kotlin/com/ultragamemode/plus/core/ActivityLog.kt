/*
 * Ultra Game Mode+ Ultimate — Thread-Safe Ring-Buffer Activity Log
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-memory ring-buffer activity log for clean Diagnostics & Audit visibility. */
object ActivityLog {
    private const val MAX_ENTRIES = 120
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lock = Any()

    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    fun add(tag: String, message: String) {
        synchronized(lock) {
            val line = "${fmt.format(Date())} [$tag] $message"
            val cur = _entries.value
            _entries.value = if (cur.size >= MAX_ENTRIES) {
                cur.drop(cur.size - MAX_ENTRIES + 1) + line
            } else {
                cur + line
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            _entries.value = emptyList()
        }
    }
}
