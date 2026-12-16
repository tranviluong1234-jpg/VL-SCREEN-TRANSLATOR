package com.viluong.screentranslator

import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.DiagnosticSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticLoggerTest {

    @Test
    fun logger_enforcesRingBufferCapacityAndExportsChronologically() {
        val logger = DiagnosticLogger(maxEvents = 3)
        logger.info("Test", "Event 1")
        logger.warn("Test", "Event 2")
        logger.error("Test", "Event 3")
        logger.info("Test", "Event 4")

        val events = logger.events.value
        assertEquals(3, events.size)
        assertEquals("Event 4", events.first().message)
        assertEquals(DiagnosticSeverity.WARNING, events.last().severity)
        assertTrue(logger.exportAsText().contains("Event 4"))
    }
}
