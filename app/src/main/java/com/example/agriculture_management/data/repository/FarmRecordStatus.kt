package com.example.agriculture_management.data.repository

object FarmRecordStatus {
    const val POSTED = "POSTED"
    const val VOID = "VOID"
    const val PENDING = "PENDING"
    const val DONE = "DONE"
    const val CANCELLED = "CANCELLED"

    fun normalizeFinancial(status: String?): String = when (status?.trim()?.uppercase()) {
        VOID, "VOIDED" -> VOID
        else -> POSTED
    }

    fun normalizeReminder(status: String?): String = when (status?.trim()?.uppercase()) {
        DONE, "COMPLETED" -> DONE
        CANCELLED -> CANCELLED
        else -> PENDING
    }
}
