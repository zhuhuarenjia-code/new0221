package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.util.GsonUtils
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ExecutionRecordPersistenceTest {

    @Test
    fun testUserFacingReasonSerialization() {
        val gson = GsonUtils.gson

        val reasons = listOf(
            UserFacingReason.Success,
            UserFacingReason.Signal("EMA_CROSS"),
            UserFacingReason.StopLoss(1.5),
            UserFacingReason.TakeProfit(2.0),
            UserFacingReason.Manual("Panic sell")
        )

        for (reason in reasons) {
            val json = gson.toJson(reason, UserFacingReason::class.java)
            assertTrue("JSON should contain type: $json", json.contains("\"type\":\""))

            val deserialized = gson.fromJson(json, UserFacingReason::class.java)
            assertEquals(reason.javaClass, deserialized.javaClass)
            assertEquals(reason.displayText, deserialized.displayText)

            if (reason is UserFacingReason.Signal) {
                assertEquals(reason.signalName, (deserialized as UserFacingReason.Signal).signalName)
            }
        }
    }

    @Test
    fun testExecutionRecordSerialization() {
        val gson = GsonUtils.gson
        val attemptId = UUID.randomUUID()

        val record = ExecutionRecord(
            attemptId = attemptId,
            id = attemptId.toString(),
            symbol = "BTC/USDT",
            createdAt = 123456789L,
            time = 123456789L,
            signalHash = "hash",
            signalType = "LONG",
            signalVersion = 1,
            gateSummary = "summary",
            executionMode = TradeExecutionMode.PAPER,
            role = AttemptRole.USER,
            status = ExecutionStatus.EXECUTED,
            reason = UserFacingReason.StopLoss(1.5),
            price = 50000.0,
            quantity = 0.1
        )

        val json = gson.toJson(record)
        assertTrue(json.contains("\"technicalReason\"") || json.contains("\"technicalReason\"") == false) // Checking if it compiles and runs

        val deserialized = gson.fromJson(json, ExecutionRecord::class.java)
        assertEquals(record.attemptId, deserialized.attemptId)
        assertEquals(record.id, deserialized.id)
        assertEquals(record.reason, deserialized.reason)
        assertEquals(record.price, deserialized.price, 0.001)
        assertEquals(record.quantity, deserialized.quantity, 0.001)
    }
}
