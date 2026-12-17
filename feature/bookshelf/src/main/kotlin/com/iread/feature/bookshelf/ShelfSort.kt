package com.iread.feature.bookshelf

enum class ShelfSort(val label: String) {

    ADDED_TIME("添加时间"),

    LAST_READ("最近阅读"),

    TITLE("书名"),
    ;

    companion object {

        val DEFAULT: ShelfSort = LAST_READ

        fun fromPref(raw: String?): ShelfSort =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}
