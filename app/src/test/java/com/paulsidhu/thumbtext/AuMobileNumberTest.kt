// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuMobileNumberTest {

    @Test
    fun acceptsTheCommonWaysPeopleWriteAMobile() {
        val accepted = listOf(
            "0412345678",
            "0412 345 678",
            "04-1234-5678",
            "04 1234 5678",
            "+61412345678",
            "+61 412 345 678",
            "61412345678",
            "  0412 345 678  ",
            "+61 (0)412 345 678",
            // typed with +61 and the leading zero kept
            "+61 0412 345 678",
            "+610412345678",
        )
        for (input in accepted) {
            assertEquals("input: $input", "+61412345678", AuMobileNumber.normalise(input))
        }
    }

    @Test
    fun rejectsLandlinesAndServiceNumbers() {
        val rejected = listOf(
            "0398765432", // Melbourne landline
            "+61398765432",
            "1300 123 456",
            "1800 123 456",
            "131 233",
            "000",
        )
        for (input in rejected) {
            assertNull("input: $input", AuMobileNumber.normalise(input))
        }
    }

    @Test
    fun rejectsOverseasNumbers() {
        assertNull(AuMobileNumber.normalise("+14155552671"))
        assertNull(AuMobileNumber.normalise("+64211234567"))
        assertNull(AuMobileNumber.normalise("+447911123456"))
    }

    @Test
    fun rejectsWrongLengths() {
        assertNull(AuMobileNumber.normalise("041234567")) // 9 digits
        assertNull(AuMobileNumber.normalise("04123456789")) // 11 digits
        assertNull(AuMobileNumber.normalise("+6141234567"))
        assertNull(AuMobileNumber.normalise("+614123456789"))
    }

    @Test
    fun rejectsJunk() {
        assertNull(AuMobileNumber.normalise(null))
        assertNull(AuMobileNumber.normalise(""))
        assertNull(AuMobileNumber.normalise("   "))
        assertNull(AuMobileNumber.normalise("abc"))
        assertNull(AuMobileNumber.normalise("0412345678x"))
        assertNull(AuMobileNumber.normalise("0412345678; DROP TABLE"))
        assertNull(AuMobileNumber.normalise("+0412345678"))
        assertNull(AuMobileNumber.normalise("04123+45678"))
        assertNull(AuMobileNumber.normalise("+61+412345678"))
        assertNull(AuMobileNumber.normalise("0412345678".repeat(5)))
    }

    @Test
    fun rejectsNonAsciiDigits() {
        // Arabic-Indic digits look like numbers but are not accepted.
        assertNull(AuMobileNumber.normalise("٠٤١٢٣٤٥٦٧٨"))
    }

    @Test
    fun endingShowsOnlyTheLastThreeDigits() {
        assertEquals("…678", AuMobileNumber.ending("+61412345678"))
    }
}
