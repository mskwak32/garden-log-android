package com.mskwak.gardendailylog.agesignals

sealed interface AgeSignalsOutcome {
    /** 연령 정보 공유가 의무인 지역이 아님 */
    data object NotRegulated : AgeSignalsOutcome

    /** 사용자가 연령 정보를 공유함. ageUpper가 null이면 18세 이상 */
    data class Shared(val ageUpper: Int?) : AgeSignalsOutcome

    /** 공유 거부, 인증 필요, 오류 등으로 판정하지 못함 */
    data object Undetermined : AgeSignalsOutcome
}

object AgeSignalsDecision {
    private const val CHILD_AGE_LIMIT = 13

    /** [current]는 이전에 판정해 둔 13세 미만 여부 */
    fun next(current: Boolean, outcome: AgeSignalsOutcome): Boolean = when (outcome) {
        AgeSignalsOutcome.NotRegulated -> false
        is AgeSignalsOutcome.Shared -> outcome.ageUpper != null && outcome.ageUpper < CHILD_AGE_LIMIT
        // 아동으로 확인된 사용자가 일시 오류 한 번으로 다시 수집 대상이 되지 않도록 기존 값을 유지한다
        AgeSignalsOutcome.Undetermined -> current
    }
}
