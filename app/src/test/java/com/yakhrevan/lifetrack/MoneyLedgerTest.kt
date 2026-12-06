package com.yakhrevan.lifetrack

import org.junit.Assert.*
import org.junit.Test

class MoneyLedgerTest {
    private fun row(kind: String, amount: String, person: String = "Example", date: String = "2026-12-01", share: String = "", id: String = java.util.UUID.randomUUID().toString(), link: String = "") =
        LogEntry(MoneyLedger.direction(kind), kind, amount, date, "", id, "Other", kind, person, share, link)
    @Test fun multipleAdvancesAndPartialRepayment() {
        val rows = listOf("75","150","158","105").map { row(MoneyLedger.PAID, it) } + row(MoneyLedger.RECEIVED,"310",date="2026-12-06")
        val state = MoneyLedger.snapshot(rows)
        assertEquals(17800L, state.receivable)
        assertTrue(state.issues.isEmpty())
        assertTrue(MoneyLedger.personalEntries(rows).isEmpty())
        assertEquals(5, MoneyLedger.cashEntries(rows).size)
    }
    @Test fun splitBorrowAndRepayRemainSeparate() {
        val rows = listOf(row(MoneyLedger.SPLIT,"500",share="200"), row(MoneyLedger.BORROWED,"1000"), row(MoneyLedger.REPAID,"400"), row(MoneyLedger.RECEIVED,"300"))
        assertEquals(0L,MoneyLedger.snapshot(rows).receivable)
        assertEquals(60000L,MoneyLedger.snapshot(rows).payable)
        assertEquals("200.00",MoneyLedger.personalEntries(rows).single().amount)
    }
    @Test fun rejectExcessAndOrphanRepaymentAndDeletingFundedAdvance() {
        val advance = row(MoneyLedger.PAID,"100")
        val paid = row(MoneyLedger.RECEIVED,"60")
        assertNotNull(MoneyLedger.changeError(listOf(advance,paid),row(MoneyLedger.RECEIVED,"41")))
        assertNotNull(MoneyLedger.changeError(emptyList(),paid))
        assertNotNull(MoneyLedger.deleteError(listOf(advance,paid),advance))
        assertNull(MoneyLedger.deleteError(listOf(advance,paid),paid))
    }
    @Test fun refundRestatesOriginalPurchaseAndTransferDoesNotCount() {
        val purchase = LogEntry("Expense","Food","100","2026-11-01","",moneyCategory="Food")
        val refund = row(MoneyLedger.REFUND,"25",date="2026-12-01",link=purchase.id)
        val transfer = row(MoneyLedger.TRANSFER,"1000")
        val rows = listOf(purchase,refund,transfer)
        val personal = MoneyLedger.personalEntries(rows).single()
        assertEquals("75.00",personal.amount)
        assertEquals("2026-11-01",personal.date)
        assertEquals(2,MoneyLedger.cashEntries(rows).size)
        assertNotNull(MoneyLedger.changeError(rows,row(MoneyLedger.REFUND,"76",link=purchase.id)))
    }
    @Test fun legacyRowsStayUnchangedAndNewFieldsRoundTrip() {
        val legacy = LogEntry("Income","Salary","25000","2026-12-01","")
        val advance = row(MoneyLedger.PAID,"488")
        val repayment = row(MoneyLedger.RECEIVED,"310",date="2026-12-06")
        val rows = listOf(legacy,advance,repayment)
        assertEquals(rows,EntryCodec.decode(EntryCodec.encode(rows)).entries)
        assertEquals(listOf(legacy),MoneyLedger.personalEntries(rows))
        assertEquals(17800L,MoneyLedger.snapshot(rows).receivable)
        assertNull(MoneyLedger.cents("1.001"))
    }
}
