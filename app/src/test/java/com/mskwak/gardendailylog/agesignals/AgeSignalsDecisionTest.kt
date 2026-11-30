package com.mskwak.gardendailylog.agesignals

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeSignalsDecisionTest {
    @Test
    fun 규제_지역이_아니면_기존_값과_상관없이_false다() {
        assertFalse(AgeSignalsDecision.next(true, AgeSignalsOutcome.NotRegulated))
    }

    @Test
    fun 공유된_연령_상한이_13_미만일_때만_true다() {
        assertTrue(AgeSignalsDecision.next(false, AgeSignalsOutcome.Shared(12)))
        assertFalse(AgeSignalsDecision.next(true, AgeSignalsOutcome.Shared(15)))
        assertFalse(AgeSignalsDecision.next(true, AgeSignalsOutcome.Shared(null)))
    }

    @Test
    fun 판정하지_못하면_기존_값을_유지한다() {
        assertTrue(AgeSignalsDecision.next(true, AgeSignalsOutcome.Undetermined))
        assertFalse(AgeSignalsDecision.next(false, AgeSignalsOutcome.Undetermined))
    }
}
