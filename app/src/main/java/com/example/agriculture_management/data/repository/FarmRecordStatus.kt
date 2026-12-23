package com.example.agriculture_management.data.repository

object FarmRecordStatus {
    const val POSTED = "POSTED"
    const val VOID = "VOID"
    const val PENDING = "PENDING"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val IN_REVIEW = "IN_REVIEW"
    const val DONE = "DONE"
    const val CANCELLED = "CANCELLED"

    fun normalizeFinancial(status: String?): String = when (status?.trim()?.uppercase()) {
        VOID, "VOIDED" -> VOID
        else -> POSTED
    }

    fun normalizeReminder(status: String?): String = when (status?.trim()?.uppercase()) {
        DONE, "COMPLETED" -> DONE
        IN_PROGRESS -> IN_PROGRESS
        IN_REVIEW -> IN_REVIEW
        CANCELLED -> CANCELLED
        else -> PENDING
    }

    fun isOpenReminder(status: String): Boolean = status in setOf(PENDING, IN_PROGRESS, IN_REVIEW)
}
