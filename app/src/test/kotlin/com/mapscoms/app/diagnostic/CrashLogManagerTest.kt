package com.mapscoms.app.diagnostic

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogManagerTest {

    @Test
    fun `buildCrashReport includes exception class, message, thread, and stacktrace`() {
        val report = CrashLogManager.buildCrashReport(
            threadName = "main",
            throwable = IllegalStateException("Boom on startup"),
            appVersion = "1.0 (1)",
            deviceInfo = "Samsung SM-S906E (SDK 36)",
            timestampIso = "2026-11-17T13:40:00Z"
        )

        assertTrue(report.contains("MapsCOMS Crash Report"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("Samsung SM-S906E (SDK 36)"))
        assertTrue(report.contains("java.lang.IllegalStateException: Boom on startup"))
    }
}
