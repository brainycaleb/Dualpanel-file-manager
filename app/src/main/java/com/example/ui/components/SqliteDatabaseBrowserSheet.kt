package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SqliteDatabaseTools
import com.example.data.DatabaseTableInfo
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@Composable
fun SqliteDatabaseBrowserSheet(
    file: File,
    onDismiss: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val tables = remember(file) { SqliteDatabaseTools.inspectDatabase(file) }
    var selectedTable by remember { mutableStateOf<String?>(null) }
    var queryText by remember { mutableStateOf("") }
    var queryResult by remember { mutableStateOf<Pair<List<String>, List<List<String>>>>(Pair(emptyList(), emptyList())) }

    LaunchedEffect(tables) {
        if (tables.isNotEmpty() && selectedTable == null) {
            selectedTable = tables.first().tableName
            queryText = "SELECT * FROM \"${tables.first().tableName}\" LIMIT 100;"
            queryResult = SqliteDatabaseTools.executeQuery(file, queryText)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("SQLite Database Explorer", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Tables Selector Chips
            if (tables.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tables.forEach { table ->
                        FilterChip(
                            selected = selectedTable == table.tableName,
                            onClick = {
                                selectedTable = table.tableName
                                queryText = "SELECT * FROM \"${table.tableName}\" LIMIT 100;"
                                queryResult = SqliteDatabaseTools.executeQuery(file, queryText)
                            },
                            label = { Text("${table.tableName} (${table.rowCount})") }
                        )
                    }
                }
            }

            // Query Input Bar
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = { queryText = it },
                        label = { Text("SQL Query") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                    )
                    Button(
                        onClick = {
                            queryResult = SqliteDatabaseTools.executeQuery(file, queryText)
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Execute Query")
                    }
                }
            }

            // Query Results Table View
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                val scrollState = rememberScrollState()
                Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    Text("Results (${queryResult.second.size} rows)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().horizontalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Header
                        item {
                            Row(
                                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp)).padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                queryResult.first.forEach { col ->
                                    Text(col, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), modifier = Modifier.width(120.dp))
                                }
                            }
                        }
                        // Rows
                        items(queryResult.second) { row ->
                            Row(
                                modifier = Modifier.padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                row.forEach { cell ->
                                    Text(cell, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 12.sp), modifier = Modifier.width(120.dp), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
