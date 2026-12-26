package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DatabaseQueryResult
import com.example.data.DatabaseTableInfo
import com.example.data.SqliteDatabaseTools
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@Composable
fun SqliteDatabaseBrowserSheet(
    file: File,
    embedded: Boolean = false,
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val mono = LocalPaneVaultStyle.current.monoFontFamily

    var refreshTick by remember { mutableIntStateOf(0) }
    val tables = remember(file, refreshTick) { SqliteDatabaseTools.inspectDatabase(file) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Browse & Edit, 1=Schema, 2=SQL Console
    var selectedTable by remember { mutableStateOf<String?>(null) }
    var filterText by remember { mutableStateOf("") }
    var pageOffset by remember { mutableIntStateOf(0) }
    val pageSize = 50
    var statusMsg by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    var browseResult by remember { mutableStateOf(DatabaseQueryResult(emptyList(), emptyList())) }
    var sqlQuery by remember { mutableStateOf("") }
    var sqlResult by remember { mutableStateOf(DatabaseQueryResult(emptyList(), emptyList())) }

    // Editing dialogs
    var editCellState by remember { mutableStateOf<Triple<Long, String, String>?>(null) } // rowId, colName, curValue
    var showAddRowDialog by remember { mutableStateOf(false) }
    var deleteRowConfirm by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(tables) {
        if (tables.isNotEmpty() && selectedTable == null) {
            selectedTable = tables.first().tableName
            sqlQuery = "SELECT * FROM \"${tables.first().tableName}\" LIMIT 100;"
        }
    }

    LaunchedEffect(selectedTable, filterText, pageOffset, refreshTick) {
        selectedTable?.let { tbl ->
            browseResult = SqliteDatabaseTools.browseTable(
                file = file,
                tableName = tbl,
                limit = pageSize,
                offset = pageOffset,
                filterText = filterText
            )
        }
    }

    val currentTableInfo: DatabaseTableInfo? = tables.firstOrNull { it.tableName == selectedTable }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!embedded) Modifier.windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars) else Modifier)
        ) {
            if (!embedded) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SQLite Browser & Editor", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("${file.name} • ${tables.size} table(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { refreshTick++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh database")
                        }
                    }
                }
            }

            statusMsg?.let { (msg, isErr) ->
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { statusMsg = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Tables Selector Strip
            if (tables.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tables.forEach { tbl ->
                        FilterChip(
                            selected = selectedTable == tbl.tableName,
                            onClick = {
                                selectedTable = tbl.tableName
                                pageOffset = 0
                                sqlQuery = "SELECT * FROM \"${tbl.tableName}\" LIMIT 100;"
                            },
                            label = { Text("${tbl.tableName} (${tbl.rowCount})") }
                        )
                    }
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                listOf("Browse & Edit", "Schema", "SQL Console").forEachIndexed { idx, label ->
                    Tab(selected = activeTab == idx, onClick = { activeTab = idx }, text = { Text(label) })
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
                when (activeTab) {
                    0 -> { // Browse & Edit
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = filterText,
                                    onValueChange = { filterText = it; pageOffset = 0 },
                                    placeholder = { Text("Filter rows...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (currentTableInfo?.objectType == "table") {
                                    FilledTonalIconButton(onClick = { showAddRowDialog = true }, modifier = Modifier.testTag("sqlite_add_row_btn")) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Insert row")
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            val tbl = selectedTable ?: return@FilledTonalIconButton
                                            val out = File(file.parentFile, "${file.nameWithoutExtension}_${tbl}.csv")
                                            SqliteDatabaseTools.exportTableToCsv(file, tbl, out).fold(
                                                onSuccess = { cnt -> statusMsg = "Exported $cnt rows to ${out.name}" to false },
                                                onFailure = { statusMsg = (it.message ?: "Export failed") to true }
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Export CSV")
                                    }
                                }
                            }

                            val horizScroll = rememberScrollState()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Tap any cell to edit • ${browseResult.rows.size} rows (${browseResult.durationMs}ms)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(enabled = pageOffset >= pageSize, onClick = { pageOffset = (pageOffset - pageSize).coerceAtLeast(0) }) { Text("Prev") }
                                            TextButton(enabled = browseResult.rows.size == pageSize, onClick = { pageOffset += pageSize }) { Text("Next") }
                                        }
                                    }
                                    LazyColumn(modifier = Modifier.weight(1f).horizontalScroll(horizScroll)) {
                                        item {
                                            Row(
                                                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp)).padding(vertical = 8.dp, horizontal = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text("#", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), modifier = Modifier.width(36.dp))
                                                browseResult.columns.forEach { col ->
                                                    Text(col, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), modifier = Modifier.width(128.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                if (currentTableInfo?.objectType == "table") {
                                                    Text("Del", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(48.dp))
                                                }
                                            }
                                        }
                                        itemsIndexed(browseResult.rows) { rIdx, row ->
                                            val rowId = browseResult.rowIds.getOrNull(rIdx)
                                            Row(
                                                modifier = Modifier
                                                    .background(if (rIdx % 2 == 0) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.4f))
                                                    .padding(vertical = 4.dp, horizontal = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(rowId?.toString() ?: "${rIdx + 1}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp))
                                                row.forEachIndexed { cIdx, cell ->
                                                    val colName = browseResult.columns.getOrNull(cIdx).orEmpty()
                                                    Text(
                                                        text = cell,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.5.sp),
                                                        color = if (cell == "NULL") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .width(128.dp)
                                                            .clickable(enabled = rowId != null && currentTableInfo?.objectType == "table") {
                                                                rowId?.let { id -> editCellState = Triple(id, colName, cell) }
                                                            }
                                                            .padding(vertical = 6.dp)
                                                    )
                                                }
                                                if (currentTableInfo?.objectType == "table" && rowId != null) {
                                                    IconButton(onClick = { deleteRowConfirm = rowId }) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete row", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> { // Schema
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            currentTableInfo?.let { info ->
                                item {
                                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("${info.tableName} (${info.objectType.uppercase()})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                            info.columnDetails.forEach { col ->
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(
                                                        text = (if (col.isPrimaryKey) "PK " else "") + col.name,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontWeight = if (col.isPrimaryKey) FontWeight.Bold else FontWeight.Normal)
                                                    )
                                                    Text(
                                                        text = col.type + (if (col.notNull) " NOT NULL" else ""),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (info.createSql.isNotBlank()) {
                                    item {
                                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("DDL Statement", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                Text(info.createSql, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> { // SQL Console
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = sqlQuery,
                                onValueChange = { sqlQuery = it },
                                label = { Text("SQL Statement (SELECT / INSERT / UPDATE / DELETE / ALTER)") },
                                minLines = 3,
                                maxLines = 6,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                modifier = Modifier.fillMaxWidth().testTag("sqlite_query_input")
                            )
                            Button(
                                onClick = {
                                    sqlResult = SqliteDatabaseTools.executeQueryDetailed(file, sqlQuery, allowWrite = true)
                                    if (!sqlResult.isError) refreshTick++
                                },
                                modifier = Modifier.align(Alignment.End).testTag("sqlite_exec_btn")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run SQL")
                            }
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val hScroll = rememberScrollState()
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        "${sqlResult.message} (${sqlResult.durationMs}ms)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (sqlResult.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    LazyColumn(modifier = Modifier.weight(1f).horizontalScroll(hScroll)) {
                                        if (sqlResult.columns.isNotEmpty()) {
                                            item {
                                                Row(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    sqlResult.columns.forEach { col ->
                                                        Text(col, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), modifier = Modifier.width(128.dp))
                                                    }
                                                }
                                            }
                                        }
                                        itemsIndexed(sqlResult.rows) { _, row ->
                                            Row(modifier = Modifier.padding(vertical = 4.dp, horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                row.forEach { cell ->
                                                    Text(cell, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.5.sp), modifier = Modifier.width(128.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Inline Cell Edit Dialog
    editCellState?.let { (rowId, colName, initialVal) ->
        var value by remember(rowId, colName) { mutableStateOf(if (initialVal == "NULL") "" else initialVal) }
        var isNull by remember(rowId, colName) { mutableStateOf(initialVal == "NULL") }
        AlertDialog(
            onDismissRequest = { editCellState = null },
            title = { Text("Edit $colName (row #$rowId)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isNull, onCheckedChange = { isNull = it })
                        Text("Set to NULL")
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it; isNull = false },
                        enabled = !isNull,
                        label = { Text("Value") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val tbl = selectedTable ?: return@Button
                    SqliteDatabaseTools.updateCell(file, tbl, rowId, colName, if (isNull) null else value).fold(
                        onSuccess = { statusMsg = "Updated row #$rowId" to false; refreshTick++ },
                        onFailure = { statusMsg = (it.message ?: "Update failed") to true }
                    )
                    editCellState = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editCellState = null }) { Text("Cancel") } }
        )
    }

    // Insert Row Dialog
    if (showAddRowDialog && currentTableInfo != null) {
        val values = remember(currentTableInfo.tableName) {
            mutableStateMapOf<String, String>().apply {
                currentTableInfo.columns.forEach { put(it, "") }
            }
        }
        AlertDialog(
            onDismissRequest = { showAddRowDialog = false },
            title = { Text("Insert Row into ${currentTableInfo.tableName}") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(currentTableInfo.columns) { _, col ->
                        OutlinedTextField(
                            value = values[col].orEmpty(),
                            onValueChange = { values[col] = it },
                            label = { Text(col) },
                            placeholder = { Text("NULL if empty") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val mapped = values.mapValues { (_, v) -> v.ifEmpty { null } }
                    SqliteDatabaseTools.insertRow(file, currentTableInfo.tableName, mapped).fold(
                        onSuccess = { id -> statusMsg = "Inserted row #$id" to false; refreshTick++ },
                        onFailure = { statusMsg = (it.message ?: "Insert failed") to true }
                    )
                    showAddRowDialog = false
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { showAddRowDialog = false }) { Text("Cancel") } }
        )
    }

    deleteRowConfirm?.let { rowId ->
        AlertDialog(
            onDismissRequest = { deleteRowConfirm = null },
            title = { Text("Delete row #$rowId?") },
            text = { Text("This action immediately removes the row from ${selectedTable.orEmpty()}.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val tbl = selectedTable ?: return@Button
                        SqliteDatabaseTools.deleteRow(file, tbl, rowId).fold(
                            onSuccess = { statusMsg = "Deleted row #$rowId" to false; refreshTick++ },
                            onFailure = { statusMsg = (it.message ?: "Delete failed") to true }
                        )
                        deleteRowConfirm = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteRowConfirm = null }) { Text("Cancel") } }
        )
    }
}
