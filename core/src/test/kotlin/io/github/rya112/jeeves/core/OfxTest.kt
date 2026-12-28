package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.charset.Charset

/** All the files here are made up. */
class OfxTest {
    private fun movement(
        amount: String,
        id: String = "1",
        memo: String = "MERCADO",
        date: String = "20261205120000[-3:BRT]",
        type: String = "OTHER",
    ) = "<STMTTRN>\n<TRNTYPE>$type\n<DTPOSTED>$date\n<TRNAMT>$amount\n<FITID>$id\n<MEMO>$memo\n</STMTTRN>\n"

    private fun file(
        vararg movements: String,
        account: String = "00998877",
        currency: String = "BRL",
    ) = "OFXHEADER:100\nDATA:OFXSGML\nENCODING:USASCII\nCHARSET:1252\n\n<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS>\n<CURDEF>$currency\n" +
        "<BANKACCTFROM><BANKID>999<ACCTID>$account<ACCTTYPE>CHECKING</BANKACCTFROM>\n<BANKTRANLIST>\n<DTSTART>20261201\n" +
        movements.joinToString("") +
        "</BANKTRANLIST>\n<LEDGERBAL><BALAMT>10.00<DTASOF>20261231</LEDGERBAL></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>"

    private fun read(text: String) = parseStatement(text.toByteArray())

    private fun line(text: String) = read(text).lines.single()

    private fun problemOf(text: String) = assertThrows(StatementError::class.java) { read(text) }.problem

    @Test
    fun `reads the version without closing tags`() {
        val lines = read(file(movement("-45.90"), movement("1500.00", "2", "PIX RECEBIDO", "20261207"))).lines
        assertEquals(listOf(day("2026-12-05"), day("2026-12-07")), lines.map { it.day })
        assertEquals(listOf(4_590L to EntryKind.EXPENSE, 150_000L to EntryKind.INCOME), lines.map { it.cents to it.kind })
        assertEquals(listOf("MERCADO", "PIX RECEBIDO"), lines.map { it.description })
    }

    @Test
    fun `reads the XML version as the same movements`() {
        val xml =
            """<?xml version="1.0" encoding="UTF-8"?><?OFX OFXHEADER="200"?><OFX><STMTRS><CURDEF>BRL</CURDEF><BANKACCTFROM>""" +
                """<BANKID>999</BANKID><ACCTID>00998877</ACCTID></BANKACCTFROM><BANKTRANLIST><STMTTRN><TRNTYPE>OTHER</TRNTYPE>""" +
                """<DTPOSTED>20261205</DTPOSTED><TRNAMT>-45.90</TRNAMT><FITID>1</FITID><NAME>MERCADO</NAME></STMTTRN></BANKTRANLIST></STMTRS></OFX>"""
        assertEquals(line(file(movement("-45.90"))), line(xml))
    }

    @Test
    fun `reads both usual encodings, whatever the header says`() {
        val text = file(movement("-1.00", memo = "PÃO & CAFÉ &amp; CIA"))
        for (charset in listOf(Charsets.UTF_8, Charset.forName("windows-1252"))) {
            assertEquals("PÃO & CAFÉ & CIA", parseStatement(text.toByteArray(charset)).lines.single().description)
        }
    }

    @Test
    fun `amounts, also as some banks write them, but never by guessing`() {
        val expected =
            mapOf(
                "-1234.56" to -123_456L,
                "+10" to 1_000L,
                "-0,5" to -50L,
                ".07" to 7L,
                "-1.234,56" to -123_456L,
                "1,234,567.89" to 123_456_789L,
                " 0.00 " to 0L,
            )
        for ((text, cents) in expected) assertEquals(cents, centsOf(text), text)
        for (text in listOf(
            "",
            "-",
            "1.234",
            "1.23.45",
            "12a",
            "--1",
            "1e5",
            "99999999999999999999",
            "1.2345",
        )) {
            assertNull(centsOf(text), text)
        }
        assertEquals(EntryKind.EXPENSE, line(file(movement("45.90", type = "DEBIT"))).kind)
    }

    @Test
    fun `the id comes from the content, as C6 makes new FITIDs in every export`() {
        val one = line(file(movement("-45.90")))
        assertEquals(one.id, read(file(movement("-1.00", "9"), movement("-45.90", "another"))).lines.last().id)
        assertEquals(one.id, line(file(movement("-45.90", memo = " Mercado "))).id)
        val others =
            listOf(
                file(movement("-45.90"), account = "00998878"),
                file(movement("-45.90", memo = "FEIRA")),
                file(movement("-45.91")),
                file(movement("45.90")),
                file(movement("-45.90", date = "20261206")),
            )
        for (other in others) assertNotEquals(one.id, line(other).id, other)
        // Two equal movements on a day are two, also when the first export had only one.
        val twice = read(file(movement("-45.90"), movement("-45.90", "2"))).lines.map { it.id }
        assertEquals(one.id, twice.first())
        assertEquals(2, twice.distinct().size)
        // What was cut from a long description still counts.
        val long = "x".repeat(80)
        assertEquals(
            2,
            read(file(movement("-1.00", memo = long + "A"), movement("-1.00", memo = long + "B"))).lines.distinctBy { it.id }.size,
        )
    }

    @Test
    fun `an account and a card in the same file`() {
        val card =
            "<CCSTMTRS><CURDEF>BRL<CCACCTFROM><ACCTID>5555XXXXXXXX0000</CCACCTFROM><BANKTRANLIST>" + movement("-9.00") +
                "</BANKTRANLIST></CCSTMTRS>"
        val both = read(file(movement("-45.90")).replace("</OFX>", "$card</OFX>")).lines
        assertEquals(listOf(false, true), both.map { it.card })
        assertEquals(line("<OFX>$card</OFX>").id, both.last().id)
    }

    @Test
    fun `nothing of the account's number is left`() {
        val result = read(file(movement("-1.00", memo = "TED DA CONTA 00998877 PARA ANA"), movement("-2.00", "2")))
        assertFalse(result.toString().contains("998877"), result.toString())
        assertEquals("TED DA CONTA PARA ANA", result.lines.first().description)
    }

    @Test
    fun `joins name and memo without repeating, on one short line`() {
        fun description(fields: String) = line("<OFX><STMTTRN><DTPOSTED>20261205<TRNAMT>-1.00<FITID>1$fields</STMTTRN></OFX>").description
        assertEquals("PIX ENVIADO Ana", description("<NAME>PIX ENVIADO<MEMO>Ana"))
        assertEquals("Pix enviado para Ana", description("<NAME>PIX ENVIADO<MEMO>Pix  enviado\n para Ana"))
        assertEquals("PIX ENVIADO ANA", description("<NAME>PIX ENVIADO ANA<MEMO>Pix enviado"))
        assertEquals("PIX RECEBIDO", description("<NAME>PIX RECEBIDO<MEMO>PIX RECEBIDO"))
        assertEquals("LOJA A & B", description("<PAYEE><NAME>LOJA A &amp; B</PAYEE>"))
        assertEquals("", description(""))
        assertEquals(60, description("<MEMO>" + "x".repeat(500)).length)
        assertEquals("A < B", description("<MEMO>A < B"))
        // The other account of a transfer does not replace anything.
        assertEquals("TED", description("<MEMO>TED<BANKACCTTO><BANKID>1<ACCTID>5</BANKACCTTO>"))
    }

    @Test
    fun `counts what it could not read, and leaves out what has no amount`() {
        val result = read(file(movement("-1.00"), movement("abc", "2"), movement("-1.00", "3", date = "20261340"), movement("0.00", "4")))
        assertEquals(1 to 2, result.lines.size to result.unreadable)
    }

    @Test
    fun `refuses what is not a statement in reais`() {
        assertEquals(StatementProblem.NOT_KNOWN, problemOf(""))
        assertEquals(StatementProblem.NOT_KNOWN, problemOf("Data;Valor\n05/12/2026;-45,90"))
        assertEquals(StatementProblem.NOT_KNOWN, problemOf(file(movement("abc"))))
        assertEquals(StatementProblem.EMPTY, problemOf(file()))
        assertEquals(StatementProblem.OTHER_CURRENCY, problemOf(file(movement("-1.00"), currency = "USD")))
        assertEquals(StatementProblem.TOO_BIG, problemOf(file(*Array(5_001) { movement("-1.00", "$it") })))
        assertEquals(
            StatementProblem.TOO_BIG,
            assertThrows(StatementError::class.java) {
                readStatement(ByteArray(5_000_001).inputStream())
            }.problem,
        )
    }

    @Test
    fun `any damage ends in a statement or in a refusal`() {
        val good = file(movement("-45.90"), movement("10.00", "2")).toByteArray()
        for (size in good.indices) {
            try {
                assertTrue(parseStatement(good.copyOf(size)).lines.isNotEmpty())
            } catch (_: StatementError) {
                // Refused, as it should be.
            }
        }
        assertEquals(StatementProblem.NOT_KNOWN, problemOf("<".repeat(100_000)))
    }
}
