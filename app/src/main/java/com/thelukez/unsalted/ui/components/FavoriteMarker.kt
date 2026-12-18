package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R

/** Gap between a row's text column and its [FavoriteMarker]. */
fun Modifier.favoriteMarkerSpacing(): Modifier = padding(start = 8.dp)

/** Small filled heart that marks a favorite song in a list row. Rows show it only for favorites. */
@Composable
fun FavoriteMarker(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_favorite),
        contentDescription = stringResource(R.string.favorite_marker),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(16.dp),
    )
}
