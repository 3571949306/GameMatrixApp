package com.gamecenter.app.home

import android.content.Context

/**
 * 首页布局自定义偏好（SharedPreferences 持久化，参考 BottomNavigationPreferences）。
 *
 * 支持自定义：
 * - 网格列数（0=自动，或固定 2 / 3 / 4 列）
 * - 是否显示分区标题（如“全部游戏”“最近游玩”）
 * - 是否显示紧凑卡片说明/副标题
 */
class HomeLayoutPreferences(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun gridColumns(): Int = normalizeColumns(preferences.getInt(KEY_GRID_COLUMNS, COLUMNS_AUTO))

    fun setGridColumns(columns: Int) {
        preferences.edit().putInt(KEY_GRID_COLUMNS, normalizeColumns(columns)).apply()
    }

    fun showSectionHeaders(): Boolean = preferences.getBoolean(KEY_SHOW_SECTION_HEADERS, true)

    fun setShowSectionHeaders(show: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_SECTION_HEADERS, show).apply()
    }

    fun showDescriptions(): Boolean = preferences.getBoolean(KEY_SHOW_DESCRIPTIONS, true)

    fun setShowDescriptions(show: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_DESCRIPTIONS, show).apply()
    }

    fun resolveSpanCount(autoSpanCount: Int): Int =
        resolveSpanCount(gridColumns(), autoSpanCount)

    fun reset() {
        preferences.edit()
            .remove(KEY_GRID_COLUMNS)
            .remove(KEY_SHOW_SECTION_HEADERS)
            .remove(KEY_SHOW_DESCRIPTIONS)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "home_layout_prefs"
        const val KEY_GRID_COLUMNS = "grid_columns"
        const val KEY_SHOW_SECTION_HEADERS = "show_section_headers"
        const val KEY_SHOW_DESCRIPTIONS = "show_descriptions"

        const val COLUMNS_AUTO = 0
        const val MIN_FIXED_COLUMNS = 2
        const val MAX_FIXED_COLUMNS = 4

        @JvmStatic
        fun normalizeColumns(columns: Int): Int = when (columns) {
            2, 3, 4 -> columns
            else -> COLUMNS_AUTO
        }

        @JvmStatic
        fun resolveSpanCount(preferredColumns: Int, autoSpanCount: Int): Int {
            val normalized = normalizeColumns(preferredColumns)
            return if (normalized in MIN_FIXED_COLUMNS..MAX_FIXED_COLUMNS) {
                normalized
            } else {
                autoSpanCount.coerceAtLeast(1)
            }
        }
    }
}
