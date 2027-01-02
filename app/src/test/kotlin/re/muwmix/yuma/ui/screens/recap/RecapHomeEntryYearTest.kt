// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.recap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.LocalDate

@RunWith(JUnit4::class)
class RecapHomeEntryYearTest {

    @Test
    fun resolveHomeEntryYear_januaryFirst_returnsPreviousYear() {
        assertEquals(2026, RecapRepository.resolveHomeEntryYear(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun resolveHomeEntryYear_februaryFirst_returnsNull() {
        assertNull(RecapRepository.resolveHomeEntryYear(LocalDate.of(2027, 2, 1)))
    }

    @Test
    fun resolveHomeEntryYear_novemberThirtieth_returnsNull() {
        assertNull(RecapRepository.resolveHomeEntryYear(LocalDate.of(2027, 11, 30)))
    }

    @Test
    fun resolveHomeEntryYear_decemberFirst_returnsCurrentYear() {
        assertEquals(2027, RecapRepository.resolveHomeEntryYear(LocalDate.of(2027, 12, 1)))
    }
}
