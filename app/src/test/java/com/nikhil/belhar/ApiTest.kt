package com.nikhil.belhar

import org.junit.Assert.assertEquals
import org.junit.Test

class ApiTest {

    @Test
    fun `formatId converts numeric strings and scientific notation correctly`() {
        assertEquals("12345", Api.formatId("12345"))
        assertEquals("12345", Api.formatId("12345.0"))
        assertEquals("12345", Api.formatId("12345.00"))
        assertEquals("26100401", Api.formatId("2.6100401E7"))
        assertEquals("", Api.formatId(null))
        assertEquals("", Api.formatId(""))
    }
}
