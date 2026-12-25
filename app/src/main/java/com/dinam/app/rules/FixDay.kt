package com.dinam.app.rules

/**
 * A habit's value after Fix yesterday saves it ([on]: ticked in the sheet; [value]: its value that day). Ticked and
 * not done → the goal; unticked and done → 0; otherwise unchanged, so a partly done count habit (3 of 8) keeps its
 * partial credit. The sheet's "before → after" score and the save use this same rule (F-TOD-02).
 */
fun fixedHabitValue(on: Boolean, value: Int, goal: Int): Int = when {
    on -> maxOf(value, goal)
    value >= goal -> 0
    else -> value
}
