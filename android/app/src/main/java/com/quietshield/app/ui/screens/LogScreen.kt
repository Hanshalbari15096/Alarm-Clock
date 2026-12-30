package com.quietshield.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.ui.components.CallerRow
import com.quietshield.app.ui.components.TopBarDark
import com.quietshield.app.ui.theme.InkSoft

@Composable
fun LogScreen(
    app: QuietShieldApplication,
    onBack: () -> Unit,
    onOpenReport: (String) -> Unit
) {
    val entries by app.callLog.entries.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopBarDark(
            title = stringResource(R.string.home_recent_title),
            onBack = onBack
        )
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.home_empty_title),
                        color = InkSoft,
                        fontSize = 15.sp
                    )
                    Text(
                        text = stringResource(R.string.home_empty_body),
                        color = InkSoft,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    CallerRow(entry = entry, onClick = { onOpenReport(entry.id) })
                }
            }
        }
    }
}
