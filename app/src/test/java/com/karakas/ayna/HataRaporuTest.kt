package com.karakas.ayna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HataRaporuTest {

    @Test
    fun motorKaydindanHataMesajlariAtilir() {
        val kayit = """
            === CRASH LOG ===
            Timestamp: Sun Dec 13 23:53:53 GMT+03:00 2026
            Crash Type: JavaException
            Package: com.ornek.app
            Error: Invalid token abc123 for user ali@example.com
            Recovered: true
            === STACK TRACE ===
            java.lang.IllegalStateException: Invalid token abc123 for user ali@example.com
            	at com.ornek.app.Login.check(Login.java:42)
            Caused by: java.io.IOException: password=hunter2
            	at com.ornek.app.Net.get(Net.java:7)
            === END ===
        """.trimIndent()

        val temiz = HataRaporu.motorKaydiniTemizle(kayit)

        listOf("abc123", "ali@example.com", "hunter2").forEach { assertFalse("sızdı: $it", temiz.contains(it)) }
        assertEquals(
            listOf(
                "Timestamp: Sun Dec 13 23:53:53 GMT+03:00 2026",
                "Crash Type: JavaException",
                "Package: com.ornek.app",
                "java.lang.IllegalStateException",
                "    at com.ornek.app.Login.check(Login.java:42)",
                "Caused by: java.io.IOException",
                "    at com.ornek.app.Net.get(Net.java:7)"
            ),
            temiz.lines()
        )
    }
}
