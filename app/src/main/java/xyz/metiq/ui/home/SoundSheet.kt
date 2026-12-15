package xyz.metiq.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

private val SHEET_HEADER_PADDING: Dp = 20.dp
private val SHEET_CONTENT_PADDING: Dp = 20.dp
private val SHEET_DIVIDER_TOP_PADDING: Dp = 24.dp
private val SHEET_LIST_TOP_PADDING: Dp = 20.dp
private val SHEET_ROW_SPACING: Dp = 12.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SoundSheet(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    notice: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Keep tall sheets below the status bar: otherwise M3 shrinks the top inset padding as the
        // sheet is dragged, the sheet height changes every frame and it jitters on swipe-to-dismiss.
        modifier = Modifier.statusBarsPadding(),
        sheetState = sheetState,
        containerColor = tokens.foreground,
        scrimColor = tokens.scrim.copy(alpha = 0.6f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.textPrimary.copy(alpha = 0.8f)) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SHEET_HEADER_PADDING, end = SHEET_HEADER_PADDING, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = tokens.textPrimary,
                    style = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        color = tokens.textSecondary,
                        style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.5.dp, tokens.subtleFill, RoundedCornerShape(12.dp))
                    .clickable {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) onDismiss()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.sheet_close_cd),
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (notice != null) {
                Box(
                    modifier = Modifier
                        .padding(start = SHEET_CONTENT_PADDING, end = SHEET_CONTENT_PADDING, top = 24.dp),
                ) {
                    notice()
                }
            }
            HorizontalDivider(
                color = tokens.divider,
                modifier = Modifier.padding(top = SHEET_DIVIDER_TOP_PADDING),
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = SHEET_CONTENT_PADDING,
                        end = SHEET_CONTENT_PADDING,
                        top = SHEET_LIST_TOP_PADDING,
                        bottom = 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(SHEET_ROW_SPACING),
                content = content,
            )
            footer?.invoke()
        }
    }
}

@Composable
internal fun SheetNotice(
    icon: ImageVector,
    text: String,
) {
    val tokens = LocalMetiqColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.cellBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            color = tokens.textSecondary,
            style = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 18.sp),
        )
    }
}
