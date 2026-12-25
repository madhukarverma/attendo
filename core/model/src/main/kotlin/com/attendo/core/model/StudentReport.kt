package com.attendo.core.model

/** Why a student is reported. [key] is what's stored on the server. */
enum class ReportReason(val key: String, val label: String) {
    CONTENT("content", "Offensive name or subject names"),
    HARASSMENT("harassment", "Harassment or bullying"),
    IMPERSONATION("impersonation", "Pretending to be someone else"),
    SPAM("spam", "Spam or unwanted requests"),
    OTHER("other", "Something else"),
}

/**
 * One student reporting another to the developer, from the Friends screens. [name] is the reported
 * student's name as the reporter saw it, because they can change it before the report is reviewed.
 * Firestore keeps the same limits (`firebase/firestore.rules`, `validReport`).
 */
data class StudentReport(val uid: String, val name: String, val reason: ReportReason, val details: String = "") {
    /** "Something else" says nothing by itself, so it needs a few words. */
    val isComplete: Boolean get() = reason != ReportReason.OTHER || details.trim().length >= MIN_DETAILS

    companion object {
        const val MIN_DETAILS = 10
        const val MAX_DETAILS = 500
    }
}
