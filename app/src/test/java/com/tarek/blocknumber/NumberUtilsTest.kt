package com.tarek.blocknumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberUtilsTest {

    @Test
    fun normalize_stripsWhitespaceAndConverts00AndArabicDigits() {
        assertEquals("+963944111222", NumberUtils.normalize("+963 944-111 (222)"))
        assertEquals("+963944111222", NumberUtils.normalize("00963 944 111 222"))
        assertEquals("0944111222", NumberUtils.normalize("٠٩٤٤١١١٢٢٢"))
        assertEquals("+963944111222", NumberUtils.normalize("\u200E+963 944 111 222\u200F"))
    }

    @Test
    fun suffixKey_extractsLast9DigitsWhenEnoughDigits() {
        assertEquals("944111222", NumberUtils.suffixKey("+963944111222"))
        assertEquals("944111222", NumberUtils.suffixKey("0944111222"))
        assertEquals("944111222", NumberUtils.suffixKey("00963944111222"))
        assertEquals("", NumberUtils.suffixKey("12345"))
    }

    @Test
    fun lookupCandidates_includesCommonForms() {
        val c = NumberUtils.lookupCandidates("+963944111222")
        assertTrue(c.contains("+963944111222"))
        assertTrue(c.contains("963944111222"))
        assertTrue(c.contains("00963944111222"))
    }

    @Test
    fun wildcardMatches_supportsExactLocalIntlAndWildcards() {
        // Exact match across local & international
        assertTrue(NumberUtils.wildcardMatches("+963944123456", "0944123456"))
        assertTrue(NumberUtils.wildcardMatches("0944123456", "00963944123456"))
        assertFalse(NumberUtils.wildcardMatches("+963944123456", "+963944123457"))

        // Wildcard patterns
        assertTrue(NumberUtils.wildcardMatches("+9665*", "+966501234567"))
        assertTrue(NumberUtils.wildcardMatches("+9665*", "00966501234567"))
        assertFalse(NumberUtils.wildcardMatches("+9665*", "+963944123456"))
        assertTrue(NumberUtils.wildcardMatches("01122##", "0112233"))
        assertFalse(NumberUtils.wildcardMatches("01122##", "011223"))
    }
}
