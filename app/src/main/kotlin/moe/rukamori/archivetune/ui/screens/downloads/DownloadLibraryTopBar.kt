/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.downloads

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.viewmodels.DownloadLibrarySort
import moe.rukamori.archivetune.viewmodels.DownloadLibrarySortField
import moe.rukamori.archivetune.viewmodels.DownloadLibrarySortOrder

@Composable
internal fun DownloadLibraryActions(
    sort: DownloadLibrarySort,
    onSelectSortField: (DownloadLibrarySortField) -> Unit,
    onSelectSortOrder: (DownloadLibrarySortOrder) -> Unit,
    onActivateSearch: () -> Unit,
) {
    DownloadSortMenu(
        sortField = sort.field,
        sortOrder = sort.order,
        onSortFieldSelected = onSelectSortField,
        onSortOrderSelected = onSelectSortOrder,
    )
    IconButton(onClick = onActivateSearch) {
        Icon(
            painter = painterResource(R.drawable.search),
            contentDescription = stringResource(R.string.search),
        )
    }
}

@Composable
internal fun DownloadSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onSubmitSearch() },
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text(stringResource(R.string.search_downloads)) },
                leadingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer(scaleX = -1f),
                        )
                    }
                },
                trailingIcon =
                    if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = onClearQuery) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(R.string.close),
                                )
                            }
                        }
                    } else {
                        null
                    },
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
            .padding(top = 8.dp, bottom = 4.dp),
    ) {}
}
