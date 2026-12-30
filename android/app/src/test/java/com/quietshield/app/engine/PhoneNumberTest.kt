package com.quietshield.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Number parsing is where spam filters quietly break: "+91 98765 43210" and
 * "098765 43210" have to be recognised as the same line. These cases pin that
 * behaviour down.
 */
class PhoneNumberTest {

    @Test
    fun `digits strips formatting`() {
        assertEquals("918045219201", PhoneNumber.digits("+91 80452-19201"))
    }

    @Test
    fun `digits of an empty or textual handle is empty`() {
        assertEquals("", PhoneNumber.digits(null))
        assertEquals("", PhoneNumber.digits("Restricted"))
    }

    @Test
    fun `canonical keeps the international plus`() {
        assertEquals("+919876543210", PhoneNumber.canonical("+91 98765 43210"))
    }

    @Test
    fun `canonical expands the 00 international prefix`() {
        assertEquals("+919876543210", PhoneNumber.canonical("0091 98765 43210"))
    }

    @Test
    fun `canonical leaves a local number alone`() {
        assertEquals("9876543210", PhoneNumber.canonical("98765 43210"))
    }

    @Test
    fun `national significant number is the last ten digits`() {
        assertEquals("2025550143", PhoneNumber.nationalSignificant("+12025550143"))
        assertEquals("9876543210", PhoneNumber.nationalSignificant("9876543210"))
    }

    @Test
    fun `country code is everything before the last ten digits`() {
        assertEquals("91", PhoneNumber.countryCode("+919876543210"))
        assertEquals("1", PhoneNumber.countryCode("+12025550143"))
        assertEquals("", PhoneNumber.countryCode("9876543210"))
    }

    @Test
    fun `matches compares across country codes`() {
        assertTrue(PhoneNumber.matches("+919876543210", "9876543210"))
        assertTrue(PhoneNumber.matches("9876543210", "9876543210"))
        assertFalse(PhoneNumber.matches("+919876543210", "9876500000"))
        assertFalse(PhoneNumber.matches("", "9876543210"))
    }

    @Test
    fun `shares prefix detects neighbour spoofing`() {
        assertTrue(PhoneNumber.sharesPrefix("+919876543210", "+919876599999", 5))
        assertFalse(PhoneNumber.sharesPrefix("+919876543210", "+919812300000", 5))
        assertFalse(PhoneNumber.sharesPrefix("1234", "1234", 5))
    }

    @Test
    fun `plausibility bounds are seven to fifteen digits`() {
        assertFalse(PhoneNumber.isPlausible("12345"))
        assertTrue(PhoneNumber.isPlausible("+919876543210"))
        assertTrue(PhoneNumber.isPlausible("123456789012345"))
        assertFalse(PhoneNumber.isPlausible("1234567890123456"))
    }

    @Test
    fun `longest repeat run finds machine dialled numbers`() {
        assertEquals(5, PhoneNumber.longestRepeatRun("+919999988888"))
        assertEquals(2, PhoneNumber.longestRepeatRun("9812345566"))
        assertEquals(0, PhoneNumber.longestRepeatRun(null))
    }

    @Test
    fun `sequences are detected in both directions`() {
        assertTrue(PhoneNumber.hasSequence("1234567890"))
        assertTrue(PhoneNumber.hasSequence("9876543210"))
        assertTrue(PhoneNumber.hasSequence("9812345681"))
        assertFalse(PhoneNumber.hasSequence("9822556611"))
    }

    @Test
    fun `international detection needs both country codes`() {
        assertTrue(PhoneNumber.isInternational("+12025550143", "+919876543210"))
        assertFalse(PhoneNumber.isInternational("9876543210", "+919876543210"))
        assertFalse(PhoneNumber.isInternational("+919876543210", ""))
    }

    @Test
    fun `display groups the national number`() {
        assertEquals("+91 98765 43210", PhoneNumber.display("+919876543210"))
        assertEquals("98765 43210", PhoneNumber.display("9876543210"))
        assertEquals("", PhoneNumber.display(""))
    }

    @Test
    fun `quiet hours wrap around midnight`() {
        assertTrue(SpamEngine.isWithinQuietHours(hour = 23, startHour = 22, endHour = 7))
        assertTrue(SpamEngine.isWithinQuietHours(hour = 3, startHour = 22, endHour = 7))
        assertFalse(SpamEngine.isWithinQuietHours(hour = 12, startHour = 22, endHour = 7))
        assertTrue(SpamEngine.isWithinQuietHours(hour = 10, startHour = 9, endHour = 17))
        assertFalse(SpamEngine.isWithinQuietHours(hour = 9, startHour = 9, endHour = 9))
    }
}
