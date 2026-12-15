package com.github.toober77.smartreminder.ui

sealed interface Route {
    data object Home : Route
    /** id = 0 表示新增 */
    data class Edit(val id: Long) : Route
    data class ScheduleEdit(val id: Long) : Route
    data object Settings : Route
}
