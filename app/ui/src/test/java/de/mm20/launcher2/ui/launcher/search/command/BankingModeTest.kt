package de.mm20.launcher2.ui.launcher.search.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankingModeTest {
    private val dev = "development_settings_enabled"
    private val usb = "adb_enabled"
    private val wifi = "adb_wifi_enabled"

    private class FakePhone(vararg on: String) : BankingMode.Phone {
        val on = on.toMutableSet()
        override var remembered: Set<String>? = null
        override fun isOn(setting: String) = setting in on
        override fun write(setting: String, on: Boolean) {
            if (on) this.on += setting else this.on -= setting
        }
    }

    @Test
    fun turnsEverythingOffAndBackOn() {
        val phone = FakePhone(dev, usb, wifi)
        BankingMode(phone).set(true)
        assertTrue(phone.on.isEmpty())
        // A new object, as after a restart
        assertTrue(BankingMode(phone).isOn)
        BankingMode(phone).set(false)
        assertEquals(setOf(dev, usb, wifi), phone.on)
        assertFalse(BankingMode(phone).isOn)
    }

    @Test
    fun whatWasOffBeforeStaysOff() {
        val phone = FakePhone(dev, usb)
        BankingMode(phone).set(true)
        BankingMode(phone).set(false)
        assertEquals(setOf(dev, usb), phone.on)
    }

    @Test
    fun usbComesBackEvenIfSomethingElseWasTurnedOnInBetween() {
        val phone = FakePhone(dev, usb)
        BankingMode(phone).set(true)
        phone.on += dev
        assertFalse(BankingMode(phone).isOn)
        BankingMode(phone).set(true)
        assertTrue(BankingMode(phone).isOn)
        BankingMode(phone).set(false)
        assertEquals(setOf(dev, usb), phone.on)
    }

    @Test
    fun turningItOffWithoutUsingItChangesNothing() {
        val phone = FakePhone(dev)
        BankingMode(phone).set(false)
        assertEquals(setOf(dev), phone.on)
    }
}
