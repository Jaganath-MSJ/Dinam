package com.dinam.app

import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.dinam.app.data.settingsReset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** F-DAT-06: a damaged settings file is reset, with the one-time steps marked done so they don't run on old data. */
class SettingsResetTest {
    @Test fun aDamagedSettingsFileIsReset() = runBlocking {
        val p = settingsReset.handleCorruption(CorruptionException("bad"))
        listOf("no_sample", "v6_upgraded", "welcome_done").forEach { assertEquals(it, true, p[booleanPreferencesKey(it)]) }
        assertEquals("nothing else", 3, p.asMap().size)
    }
}
