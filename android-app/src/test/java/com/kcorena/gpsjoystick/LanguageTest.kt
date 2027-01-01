package com.kcorena.gpsjoystick

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageTest {
    @Test fun systemUsesFirstSupportedLanguageIncludingRegionalVariants() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, Language.SYSTEM.resolve(listOf(Locale.JAPAN, Locale.TAIWAN, Locale.US)))
        assertEquals(Locale.ENGLISH, Language.SYSTEM.resolve(listOf(Locale.UK, Locale.CHINA)))
        assertEquals(Locale.ENGLISH, Language.SYSTEM.resolve(listOf(Locale.FRANCE)))
        assertEquals(Locale.ENGLISH, Language.SYSTEM.resolve(emptyList()))
    }

    @Test fun explicitChoiceOverridesDeviceLanguages() {
        assertEquals(Locale.ENGLISH, Language.ENGLISH.resolve(listOf(Locale.CHINA)))
        assertEquals(Locale.SIMPLIFIED_CHINESE, Language.CHINESE.resolve(listOf(Locale.US)))
    }
}
