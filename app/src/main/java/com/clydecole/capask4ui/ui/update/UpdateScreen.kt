package com.clydecole.capask4ui.ui.update

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CircleButtonSize
import com.clydecole.capask4ui.ui.LocalCapAskColors

/** Same top inset as 設定 / 日誌: the floating back circle lives above the content. */
private val UpdateBackInset = 16.dp + CircleButtonSize + 16.dp

/**
 * `更新` panel: a full-screen sibling of 設定, opened from the settings entry and rendered by
 * `MainActivity` with the same floating 返回 circle. The body is a placeholder for now.
 */
@Composable
fun UpdateScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    CapAskTheme {
        val colors = LocalCapAskColors.current
        Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = UpdateBackInset,
                            bottom = 16.dp,
                        ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.update_page_title),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
    }
}
