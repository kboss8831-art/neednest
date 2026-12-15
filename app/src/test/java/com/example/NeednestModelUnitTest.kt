package com.example

import com.example.data.model.*
import org.junit.Assert.*
import org.junit.Test

class NeednestModelUnitTest {

    @Test
    fun `safeEnum falls back gracefully on unknown raw strings`() {
        assertEquals(UserRole.DONOR, safeEnum("UNKNOWN_ROLE", UserRole.DONOR))
        assertEquals(UserRole.DONOR, safeEnum("RECIPIENT", UserRole.DONOR))
        assertEquals(DeliveryStatus.AWAITING_VOLUNTEER, safeEnum("LEGACY_STATUS", DeliveryStatus.AWAITING_VOLUNTEER))
        assertEquals(DonationCondition.BRAND_NEW, safeEnum("BRAND_NEW", DonationCondition.GOOD_CONDITION))
    }

    @Test
    fun `userRole contains only donor, volunteer, and organization`() {
        assertEquals(
            setOf(UserRole.DONOR, UserRole.VOLUNTEER, UserRole.ORGANIZATION),
            UserRole.entries.toSet()
        )
    }

    @Test
    fun `default categories include all 12 welfare categories`() {
        assertEquals(12, DEFAULT_NEEDNEST_CATEGORIES.size)
        assertTrue(DEFAULT_NEEDNEST_CATEGORIES.contains("Food and Groceries"))
        assertTrue(DEFAULT_NEEDNEST_CATEGORIES.contains("Medicines and Medical Supplies"))
        assertTrue(DEFAULT_NEEDNEST_CATEGORIES.contains("Other"))
    }

    @Test
    fun `donation displayCategory uses customCategory when category is Other`() {
        val item = DonationItem(category = "Other", customCategory = "Wheelchairs")
        assertEquals("Wheelchairs", item.displayCategory)

        val standard = DonationItem(category = "Clothing", customCategory = "Ignored")
        assertEquals("Clothing", standard.displayCategory)
    }

    @Test
    fun `userProfile generalArea excludes completeAddress PII`() {
        val profile = UserProfile(
            area = "Indiranagar",
            city = "Bengaluru",
            pinCode = "560038",
            completeAddress = "42 Secret Street Apt 3B"
        )
        assertEquals("Indiranagar, Bengaluru, 560038", profile.generalArea)
        assertFalse(profile.generalArea.contains("Secret Street"))
    }
}
