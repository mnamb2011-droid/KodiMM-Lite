package com.tmmdroid.ultimate.core.server

import com.tmmdroid.ultimate.core.model.ConsoleLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LiveConsoleLogger @Inject constructor() {
    private val _logs = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val logs: StateFlow<List<ConsoleLogEntry>> = _logs.asStateFlow()

    fun info(tag: String, message: String) = append("INFO", tag, message)
    fun warn(tag: String, message: String) = append("WARN", tag, message)
    fun error(tag: String, message: String) = append("ERROR", tag, message)

    private fun append(level: String, tag: String, message: String) {
        _logs.update { current ->
            (current + ConsoleLogEntry(level = level, tag = tag, message = message)).takeLast(500)
        }
    }

    fun clear() {
        _logs.value = emptyList()
    }
}
