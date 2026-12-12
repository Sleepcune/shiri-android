package com.hubra.core

import java.time.LocalDate
import kotlin.test.*

class PaymentReviewTest {
    private val today = LocalDate.parse("2026-12-12")
    private val notice = PaymentDraft("a", "2026-12-12", 1800, "微信支付")
    private val bill = notice.copy(id = "b", note = "午饭", account = "bank")
    private val saved = Transaction("manual", accountId = "campus", amountCents = 1800,
        date = "2026-12-12", createdAt = "", modifiedAt = "")

    @Test fun identicalIdsCollapseButTwoPossiblePurchasesCanStillBeReviewed() {
        val review = PaymentReview(emptyList(), listOf(notice, notice, bill))
        assertEquals(listOf(notice, bill), review.pending)
        assertTrue(review.needsReview(notice))
        assertFalse(review.canBatch(bill, "bank", today))
        assertEquals(2, review.nightlyCount(today))
    }

    @Test fun matchingSavedPaymentBlocksBatchButNotDifferentTypeOrDate() {
        val income = bill.copy(id = "c", type = "income")
        val later = bill.copy(id = "d", date = "2026-12-13")
        val review = PaymentReview(listOf(saved), listOf(bill, income, later))
        assertEquals(listOf(saved), review.matches(bill))
        assertFalse(review.canBatch(bill, "bank", today))
        assertTrue(review.canBatch(income, "bank", today))
        assertFalse(review.canBatch(income, "", today))
        assertFalse(review.canBatch(later, "bank", today))
        assertEquals(2, review.nightlyCount(today))
    }

    @Test fun removedIdsStayExcludedAndRefundNeedsIndividualReview() {
        val refund = bill.copy(type = "refund")
        val review = PaymentReview(listOf(saved.copy(id = notice.id, deleted = true)), listOf(notice, refund))
        assertEquals(listOf(refund), review.pending)
        assertFalse(review.canBatch(refund, "bank", today))
        assertEquals(0, PaymentReview(listOf(saved.copy(id = notice.id)), listOf(notice)).nightlyCount(today))
    }

    @Test fun screenshotDateMustBeUnambiguousValidAndNotInFuture() {
        assertEquals(today, PaymentDrafts.screenshotDay("交易时间 2026年12月12日 14:00", today))
        assertEquals(today.minusDays(10), PaymentDrafts.screenshotDay("2026/12/2 2026-12-02", today))
        for (text in listOf("支付成功", "2026-12-12 2026-12-01", "2026年13月1日", "2026-12-13", "120261212")) {
            assertNull(PaymentDrafts.screenshotDay(text, today))
        }
    }
}
