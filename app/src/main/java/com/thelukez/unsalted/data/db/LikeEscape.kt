package com.thelukez.unsalted.data.db

/** Escapes `\`, `%` and `_` for a SQL LIKE pattern used with `ESCAPE '\'`. */
fun escapeLike(s: String): String = buildString(s.length) {
    for (c in s) {
        if (c == '\\' || c == '%' || c == '_') append('\\')
        append(c)
    }
}
