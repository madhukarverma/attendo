package com.attendo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudentReportTest {

    @Test
    fun aReasonIsEnoughExceptForSomethingElse() {
        ReportReason.entries.forEach { reason ->
            assertEquals(reason != ReportReason.OTHER, StudentReport("uid", "Bob", reason).isComplete)
        }
        assertFalse(StudentReport("uid", "Bob", ReportReason.OTHER, "  rude    ").isComplete)
        assertTrue(StudentReport("uid", "Bob", ReportReason.OTHER, "Shares my marks").isComplete)
    }

    /** The server refuses any other reason: `validReport` in firebase/firestore.rules lists these. */
    @Test
    fun reasonsAreTheOnesTheServerAccepts() {
        assertEquals(listOf("content", "harassment", "impersonation", "spam", "other"), ReportReason.entries.map { it.key })
    }
}
