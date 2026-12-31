package com.example

import com.example.data.repository.CustomerCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CustomerCodeGeneratorTest {

    @Test
    fun generatesEasyFourDigitCodeUniqueAcrossEntireDatabase() {
        val existing = mutableSetOf("cl-1042", "CL-2509", "CLI-9999")
        val rng = Random(42)

        repeat(100) {
            val code = CustomerCodeGenerator.generateUniqueCode(existing, rng)
            assertTrue("Expected easy CL-XXXX format, got $code", code.matches(Regex("^CL-\\d{4}$")))
            assertFalse("Code must be globally unique (case-insensitive)", existing.any { it.equals(code, ignoreCase = true) })
            existing.add(code)
        }
    }

    @Test
    fun deterministicallyFallsBackAndExpandsWhenFourDigitSpaceIsFull() {
        val allFourDigitCodes = (1000..9999).map { "CL-$it" }
        val expanded = CustomerCodeGenerator.generateUniqueCode(allFourDigitCodes, Random(7))
        assertEquals("CL-10000", expanded)

        val almostFull = (1000..9999).filter { it != 4567 }.map { "CL-$it" }
        val remaining = CustomerCodeGenerator.generateUniqueCode(almostFull, Random(7))
        assertEquals("CL-4567", remaining)
    }
}
