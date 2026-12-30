package com.bjendaik.smartkey.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bjendaik.smartkey.data.ActivityLogEntry
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    logs: List<ActivityLogEntry>,
    onExportText: () -> String,
    onClearLogs: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var selectedCategory by remember { mutableStateOf<LogCategory?>(null) }
    var showConfirmClear by remember { mutableStateOf(false) }

    val filtered = remember(logs, selectedCategory) {
        if (selectedCategory == null) logs else logs.filter { it.category == selectedCategory }
    }
    val fmt = remember { SimpleDateFormat("HH:mm:ss dd/MM", Locale.US) }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text("Xóa nhật ký hoạt động?") },
            text = { Text("Các bản ghi kỹ thuật cục bộ sẽ bị xóa.") },
            confirmButton = {
                TextButton(onClick = { onClearLogs(); showConfirmClear = false }) {
                    Text("Xóa", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) { Text("Hủy") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${filtered.size} sự kiện (đã lọc bí mật)", color = colors.onSurfaceVariant, fontSize = 12.sp)
            Row {
                IconButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, onExportText())
                    }
                    context.startActivity(Intent.createChooser(share, "Xuất nhật ký My Smartkey"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Xuất nhật ký", tint = colors.secondary)
                }
                IconButton(onClick = { showConfirmClear = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa nhật ký", tint = colors.error)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("Tất cả") }
            )
            LogCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat.displayName) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { entry ->
                val accent = when (entry.level) {
                    LogLevel.SUCCESS -> colors.primary
                    LogLevel.WARNING -> colors.tertiary
                    LogLevel.ERROR -> colors.error
                    LogLevel.INFO -> colors.secondary
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(entry.title, color = colors.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(fmt.format(Date(entry.timestampMs)), color = colors.onSurfaceVariant, fontSize = 10.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(entry.details, color = colors.onSurfaceVariant, fontSize = 12.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(entry.category.displayName, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
