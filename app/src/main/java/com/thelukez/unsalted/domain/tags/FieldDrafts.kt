package com.thelukez.unsalted.domain.tags

/**
 * One field of the tag editor. [initial] is the shared value (null when absent or when
 * [multipleValues]); [text] is what the user sees; [touched] is set once the user edits the field.
 */
data class FieldDraft(
    val initial: String?,
    val multipleValues: Boolean,
    val text: String,
    val touched: Boolean,
)

/** Prefills a field from the songs being edited: equal values show that value, differing values show empty. */
fun draftFor(field: TagField, tagsOfEach: List<AudioTags>): FieldDraft {
    val values = tagsOfEach.map { it.values[field] }.distinct()
    return if (values.size > 1) {
        FieldDraft(initial = null, multipleValues = true, text = "", touched = false)
    } else {
        val value = values.firstOrNull()
        FieldDraft(initial = value, multipleValues = false, text = value.orEmpty(), touched = false)
    }
}

fun FieldDraft.toChange(): FieldChange {
    if (!touched) return FieldChange.Keep
    val trimmed = text.trim()
    if (trimmed.isEmpty()) {
        return if (initial == null && !multipleValues) FieldChange.Keep else FieldChange.Clear
    }
    if (!multipleValues && trimmed == initial) return FieldChange.Keep
    return FieldChange.Set(trimmed)
}
