package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The header is the one C6 writes; the rest is made up. */
class CardBillTest {
    private val header =
        "Data de Compra;Nome no Cartão;Final do Cartão;Categoria;Descrição;Parcela;Valor (em US$);Cotação (em R$);Valor (em R$)"

    private fun row(
        day: String,
        description: String,
        amount: String,
        installment: String = "Única",
        category: String = "-",
        card: String = "1111",
    ) = "$day;TITULAR EXEMPLO;$card;$category;$description;$installment;0;0;$amount"

    private fun file(vararg rows: String) = "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") + "\r\n"

    private fun read(vararg rows: String) = parseStatement(file(*rows).toByteArray())

    private fun problemOf(text: String) = assertThrows(StatementError::class.java) { parseStatement(text.toByteArray()) }.problem

    private fun Finances.importing(statement: Statement): Finances {
        val preview = previewOf(statement, this)
        return withImport(preview, preview.filter { it.chosen }.map { it.line.id }.toSet(), day("2026-10-28"))
    }

    private val market =
        row("05/10/2026", "MERCADO EXEMPLO", "312.45", category = "Supermercados / Mercearia / Padarias / Lojas de Conveniência")
    private val payment = row("15/10/2026", "PAGAMENTO RECEBIDO", "-2345.67")

    @Test
    fun `reads purchases, payments and refunds`() {
        val bill =
            read(
                market,
                payment,
                row("20/10/2026", "ESTORNO LOJA EXEMPLO", "-59.90", category = "Departamento / Desconto"),
                row("22/10/2026", "\"HOTEL \"\"X\"\";  CENTRO\"", "1450.00", category = "Recreativo"),
                row("31/02/2026", "DIA IMPOSSIVEL", "10.00"),
                row("22/10/2026", "SEM VALOR", ""),
                row("22/10/2026", "ZERO", "0"),
                "",
            )
        assertEquals(2, bill.unreadable)
        assertEquals(listOf(31_245L, 234_567L, 5_990L, 145_000L), bill.lines.map { it.cents })
        assertEquals(listOf("groceries", null, "shopping", "leisure"), bill.lines.map { it.category })
        assertEquals(EntryKind.INCOME, bill.lines[2].kind)
        assertEquals("HOTEL \"X\"; CENTRO", bill.lines[3].description)
        assertTrue(bill.lines.all { it.card })
        val lines = previewOf(bill, Finances())
        assertEquals(
            "shopping" to EntryType.REFUND,
            lines.single { it.line.kind == EntryKind.INCOME && it.chosen }.let {
                it.category to
                    it.type
            },
        )
        val preview = lines.associate { it.line.description to it.chosen }
        assertEquals(false, preview["PAGAMENTO RECEBIDO"])
        assertEquals(3, preview.values.count { it })
    }

    @Test
    fun `an installment counts in the period of the bill`() {
        fun installment(
            number: String,
            last: String,
        ) = read(row("08/07/2026", "LOJA EXEMPLO", "199.90", number), row(last, "CAFE", "9.50")).lines.first()
        val third = installment("03/10", "22/10/2026")
        assertEquals(day("2026-10-08"), third.day)
        assertEquals("LOJA EXEMPLO 3/10", third.description)
        assertEquals("Parcela da compra de 08/07/2026, contada no período desta fatura.", third.note)
        assertEquals(day("2026-11-08"), installment("4/10", "22/11/2026").day)
        assertEquals(day("2026-09-08"), installment("3/10", "05/10/2026").day)
        // The bank already gave it a day of this bill.
        assertNull(read(row("08/10/2026", "LOJA", "1.00", "3/10"), market).lines.first().note)
        // Another number is another installment; the same one in a bill that grew is the same.
        assertEquals(third.id, installment("3/10", "25/10/2026").id)
        assertFalse(third.id == installment("4/10", "22/10/2026").id)
        assertEquals(day("2026-07-08"), read(row("08/07/2026", "ANTIGA", "1.00"), market).lines.first().day)
    }

    @Test
    fun `the same bill twice adds nothing, and equal purchases are both kept`() {
        val coffee = row("22/10/2026", "CAFE EXEMPLO", "9.50")
        val once = Finances().importing(read(coffee, market, payment))
        val closed = read(market, payment, coffee, coffee)
        assertEquals(2, once.entries.size)
        assertEquals(once, once.importing(read(market, coffee, payment)))
        assertEquals(3, once.importing(closed).entries.size)
        assertEquals(once, once.importing(closed).withoutLastImport())
    }

    @Test
    fun `keeps nothing of the card or its holder`() {
        val one = read(market)
        val other = parseStatement(file(market).replace("TITULAR EXEMPLO;1111", "ADICIONAL;2222").toByteArray())
        assertEquals(one, other)
        assertFalse("TITULAR" in one.toString() || "1111" in one.toString())
    }

    @Test
    fun `the category last used comes before the one of the bank, also in the next installment`() {
        val shop = "Departamento / Desconto"
        val first = Finances().importing(read(row("08/10/2026", "LOJA", "50.00", "1/3", shop)))
        assertEquals("shopping", first.entries.single().category)
        val changed = first.with(first.entries.single().copy(category = "home"))
        assertEquals("home", previewOf(read(row("08/11/2026", "LOJA", "50.00", "2/3", shop)), changed).single().category)
    }

    @Test
    fun `does not count the purchases and the payment of the bill`() {
        fun paid(
            day: String,
            text: String = "PGTO FAT CARTAO C6",
        ) = StatementLine("ofx-$day", day(day), 31_245, EntryKind.EXPENSE, text)

        fun Finances.preview(line: StatementLine) = previewOf(Statement(listOf(line), 0), this).single()
        val bill = read(market)
        val purchases = Finances().importing(bill)
        assertEquals(LineStatus.TRANSFER, purchases.preview(paid("2026-10-20")).status)
        assertEquals(LineStatus.NEW, purchases.preview(paid("2026-12-20")).status)
        assertEquals(LineStatus.NEW, Finances().preview(paid("2026-10-20")).status)
        // The bill of the phone is still an expense, with a warning.
        val phone = purchases.preview(paid("2026-10-20", "FATURA TELEFONE"))
        assertTrue(phone.chosen && phone.note != null)

        // The other way around: the payment came first.
        val payments = Finances().importing(Statement(listOf(paid("2026-09-14"), paid("2026-10-20")), 0))
        assertEquals("ofx-2026-10-20", paymentOf(bill, payments)?.id)
        assertNull(paymentOf(bill, payments.withoutEntry("ofx-2026-10-20")))
        assertNull(paymentOf(Statement(listOf(paid("2026-10-21")), 0), payments))
    }

    @Test
    fun `a purchase with the card is not a movement of the account`() {
        val debit = StatementLine("ofx-1", day("2026-10-05"), 31_245, EntryKind.EXPENSE, "PIX")
        val account = Finances().importing(Statement(listOf(debit), 0))
        assertEquals(LineStatus.NEW, previewOf(read(market), account).single().status)
        assertEquals(LineStatus.NEW, previewOf(Statement(listOf(debit), 0), Finances().importing(read(market))).single().status)
        // The bank can change the text of a purchase, too.
        val renamed = read(row("05/10/2026", "MERCADO NOVO", "312.45"))
        assertEquals(LineStatus.SIMILAR, previewOf(renamed, Finances().importing(read(market))).single().status)
    }

    @Test
    fun `refuses what is not a bill`() {
        assertEquals(StatementProblem.NOT_KNOWN, problemOf("Data;Descrição;Valor\n05/10/2026;A;1.00"))
        assertEquals(StatementProblem.EMPTY, problemOf(header))
        assertEquals(StatementProblem.NOT_KNOWN, problemOf(file("x;y")))
        assertEquals(StatementProblem.TOO_BIG, problemOf(file(*Array(5_001) { market })))
        // A quote that never closes hides the rest, which is not taken as read.
        assertEquals(1, read(market, row("06/10/2026", "\"ABERTA", "1.00"), market).unreadable)
        assertEquals(1, parseStatement(file(market).drop(1).toByteArray(charset("windows-1252"))).lines.size)
    }
}
