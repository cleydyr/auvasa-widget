package io.github.cleydyr.auvasa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CsvReaderTest {
    @Test
    fun parsesBomQuotesAndCrlf() {
        val csv = "\uFEFFstop_id,stop_name,stop_code\r\n" +
            "1,\"Plaza Zorrilla, 5\",101\r\n" +
            "2,\"Dice \"\"hola\"\"\",\r\n" +
            "\r\n" +
            "3,Sin salto final,103"
        val rows = mutableListOf<Triple<String?, String?, String?>>()
        val reader = CsvReader(csv.reader())
        assertEquals(listOf("stop_id", "stop_name", "stop_code"), reader.header)
        reader.forEachRow { rows += Triple(it["stop_id"], it["stop_name"], it["stop_code"]) }
        assertEquals(
            listOf(
                Triple("1", "Plaza Zorrilla, 5", "101"),
                Triple("2", "Dice \"hola\"", null),
                Triple("3", "Sin salto final", "103"),
            ),
            rows,
        )
    }

    @Test
    fun missingColumnIsNull() {
        val reader = CsvReader("a,b\n1,2\n".reader())
        reader.forEachRow { assertNull(it["c"]) }
    }
}
