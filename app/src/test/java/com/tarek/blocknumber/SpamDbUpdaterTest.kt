package com.tarek.blocknumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamDbUpdaterTest {

    @Test
    fun parseCsv_parsesValidEntriesAndIgnoresCommentsAndHeader() {
        val csv = """
            # Sample spam DB
            number,category,negative,positive,neutral,name
            +963 944 000 111,Telemarketing,12,2,1,Ads Company
            00966501234567,Bank,0,9,3,Trusted Bank
            
            badline
        """.trimIndent()

        val entries = SpamDbUpdater.parseCsv(csv)
        assertEquals(2, entries.size)
        assertEquals("+963944000111", entries[0].number)
        assertEquals("Telemarketing", entries[0].category)
        assertEquals(12, entries[0].negative)
        assertEquals("Ads Company", entries[0].name)
        assertTrue(entries[0].isNegative)

        assertEquals("+966501234567", entries[1].number)
        assertFalse(entries[1].isNegative)
    }
}
