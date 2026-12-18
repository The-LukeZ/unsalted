package com.thelukez.unsalted.ui.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.PlaylistSortField
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import com.thelukez.unsalted.domain.sort.isDateField
import com.thelukez.unsalted.domain.sort.withField

@StringRes
fun SongSortField.label(): Int = when (this) {
    SongSortField.Title -> R.string.sort_title
    SongSortField.Artist -> R.string.sort_artist
    SongSortField.Album -> R.string.sort_album
    SongSortField.DateAdded -> R.string.sort_date_added
    SongSortField.Duration -> R.string.sort_duration
}

@StringRes
fun AlbumSortField.label(): Int = when (this) {
    AlbumSortField.Title -> R.string.sort_title
    AlbumSortField.Artist -> R.string.sort_artist
    AlbumSortField.Year -> R.string.sort_year
    AlbumSortField.DateAdded -> R.string.sort_date_added
}

@StringRes
fun ArtistSortField.label(): Int = when (this) {
    ArtistSortField.Name -> R.string.sort_name
    ArtistSortField.SongCount -> R.string.sort_song_count
    ArtistSortField.AlbumCount -> R.string.sort_album_count
}

@StringRes
fun PlaylistSortField.label(): Int = when (this) {
    PlaylistSortField.Name -> R.string.sort_name
    PlaylistSortField.DateCreated -> R.string.sort_date_created
}

/**
 * Top-bar button that opens a menu to pick the sort field (radio rows) and the direction (switch row).
 * Picking a field or flipping the direction reports the new order and closes the menu.
 */
@Composable
fun <F : Enum<F>> SortMenu(
    order: SortOrder<F>,
    fields: List<F>,
    labelOf: (F) -> Int,
    onChange: (SortOrder<F>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // The Box is the menu's anchor, so it opens under the sort button instead of the whole actions row.
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            fields.forEach { field ->
                val selected = field == order.field
                DropdownMenuItem(
                    text = { Text(stringResource(labelOf(field))) },
                    leadingIcon = { RadioButton(selected = selected, onClick = null) },
                    onClick = {
                        expanded = false
                        onChange(order.withField(field))
                    },
                    modifier = Modifier.semantics {
                        role = Role.RadioButton
                        this.selected = selected
                    },
                )
            }
            HorizontalDivider()
            // On a date field the switch reads "Oldest first" (checked = ascending); elsewhere it reads "Descending".
            val isDate = order.field.isDateField()
            val reversed = if (isDate) !order.descending else order.descending
            val directionState = stringResource(if (reversed) R.string.state_on else R.string.state_off)
            DropdownMenuItem(
                text = { Text(stringResource(if (isDate) R.string.sort_oldest_first else R.string.sort_descending)) },
                trailingIcon = { Switch(checked = reversed, onCheckedChange = null) },
                onClick = {
                    expanded = false
                    onChange(order.copy(descending = !order.descending))
                },
                modifier = Modifier.semantics {
                    role = Role.Switch
                    stateDescription = directionState
                },
            )
        }
    }
}
