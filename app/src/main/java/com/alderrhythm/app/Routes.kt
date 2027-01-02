package com.alderrhythm.app

object Routes {
    const val PLAN = "plan"
    const val TRACK = "track"
    const val ONBOARDING = "onboarding"
    const val CHECK_IN = "check-in/{day}"
    const val PREVIEW = "preview/{day}"
    const val WORKOUT = "workout"
    const val LIBRARY = "library"
    const val HISTORY = "history"
    const val PROFILE = "profile"
    const val MUSCLES = "muscles"
    const val CUSTOM = "custom?muscle={muscle}"

    fun custom(muscle: String? = null) = if (muscle == null) "custom" else "custom?muscle=$muscle"
    fun checkIn(day: Int) = "check-in/$day"
    fun preview(day: Int) = "preview/$day"
}
