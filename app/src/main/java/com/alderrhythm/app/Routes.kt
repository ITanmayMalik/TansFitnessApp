package com.alderrhythm.app

object Routes {
    const val ONBOARDING = "onboarding"
    const val PLAN = "plan"
    const val CHECK_IN = "check-in/{day}"
    const val WORKOUT = "workout"
    const val HISTORY = "history"
    const val PROFILE = "profile"

    fun checkIn(day: Int) = "check-in/$day"
}
