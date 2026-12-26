package com.example.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.data.ops.OperationLog
import java.io.File

data class DatabaseColumnInfo(
    val name: String,
    val type: String,
    val notNull: Boolean,
    val defaultValue: String?,
    val isPrimaryKey: Boolean
)

data class DatabaseTableInfo(
    val tableName: String,
    val rowCount: Long,
    val columns: List<String>,
    val columnDetails: List<DatabaseColumnInfo> = emptyList(),
    val createSql: String = "",
    val objectType: String = "table" // table | view
)

data class DatabaseQueryResult(
    val columns: List<String>,
    val rows: List<List<String>>,
    val rowIds: List<Long?> = emptyList(),
    val isError: Boolean = false,
    val message: String = "",
    val durationMs: Long = 0L
)

data class DatabaseComparisonResult(
    val dbNameA: String,
    val dbNameB: String,
    val addedTables: List<String>,
    val removedTables: List<String>,
    val modifiedTables: List<String>
)

/**
 * Full read/write SQLite inspector and editor engine.
 * Uses parameterized ContentValues and selectionArgs for all cell/row mutations to avoid SQL injection.
 */
object SqliteDatabaseTools {

    private fun quoteIdent(identifier: String): String =
        "\"" + identifier.replace("\"", "\"\"") + "\""

    fun inspectDatabase(file: File): List<DatabaseTableInfo> {
        val tables = mutableListOf<DatabaseTableInfo>()
        if (!file.exists() || !file.canRead()) return tables
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT name, type, sql FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY type, name",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0) ?: continue
                        val type = cursor.getString(1) ?: "table"
                        val createSql = cursor.getString(2).orEmpty()
                        var count = 0L
                        runCatching {
                            db.rawQuery("SELECT COUNT(*) FROM ${quoteIdent(name)}", null).use { c ->
                                if (c.moveToFirst()) count = c.getLong(0)
                            }
                        }
                        val colDetails = mutableListOf<DatabaseColumnInfo>()
                        runCatching {
                            db.rawQuery("PRAGMA table_info(${quoteIdent(name)})", null).use { c ->
                                while (c.moveToNext()) {
                                    colDetails.add(
                                        DatabaseColumnInfo(
                                            name = c.getString(1).orEmpty(),
                                            type = c.getString(2).orEmpty().ifBlank { "ANY" },
                                            notNull = c.getInt(3) != 0,
                                            defaultValue = if (c.isNull(4)) null else c.getString(4),
                                            isPrimaryKey = c.getInt(5) > 0
                                        )
                                    )
                                }
                            }
                        }
                        tables.add(
                            DatabaseTableInfo(
                                tableName = name,
                                rowCount = count,
                                columns = colDetails.map { it.name },
                                columnDetails = colDetails,
                                createSql = createSql,
                                objectType = type
                            )
                        )
                    }
                }
            }
        }
        return tables
    }

    fun browseTable(
        file: File,
        tableName: String,
        limit: Int = 100,
        offset: Int = 0,
        filterText: String = "",
        sortColumn: String? = null,
        ascending: Boolean = true
    ): DatabaseQueryResult {
        val start = System.currentTimeMillis()
        if (!file.exists() || !file.canRead()) {
            return DatabaseQueryResult(emptyList(), emptyList(), isError = true, message = "Database file is not readable.")
        }
        return try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val cols = mutableListOf<String>()
                db.rawQuery("PRAGMA table_info(${quoteIdent(tableName)})", null).use { c ->
                    while (c.moveToNext()) cols.add(c.getString(1).orEmpty())
                }
                val hasRowId = runCatching {
                    db.rawQuery("SELECT rowid FROM ${quoteIdent(tableName)} LIMIT 1", null).use { true }
                }.getOrDefault(false)

                val selectCols = if (hasRowId) "rowid AS _pv_rowid, *" else "*"
                val args = mutableListOf<String>()
                val where = if (filterText.isNotBlank() && cols.isNotEmpty()) {
                    val clauses = cols.map { col ->
                        args.add("%$filterText%")
                        "CAST(${quoteIdent(col)} AS TEXT) LIKE ?"
                    }
                    " WHERE " + clauses.joinToString(" OR ")
                } else ""

                val order = if (!sortColumn.isNullOrBlank() && sortColumn in cols) {
                    " ORDER BY ${quoteIdent(sortColumn)} ${if (ascending) "ASC" else "DESC"}"
                } else ""

                val sql = "SELECT $selectCols FROM ${quoteIdent(tableName)}$where$order LIMIT ? OFFSET ?"
                args.add(limit.toString())
                args.add(offset.toString())

                val outCols = mutableListOf<String>()
                val rows = mutableListOf<List<String>>()
                val rowIds = mutableListOf<Long?>()
                db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                    val startIdx = if (hasRowId && cursor.columnCount > 0 && cursor.getColumnName(0) == "_pv_rowid") 1 else 0
                    for (i in startIdx until cursor.columnCount) {
                        outCols.add(cursor.getColumnName(i))
                    }
                    while (cursor.moveToNext()) {
                        rowIds.add(if (startIdx == 1 && !cursor.isNull(0)) cursor.getLong(0) else null)
                        val row = mutableListOf<String>()
                        for (i in startIdx until cursor.columnCount) {
                            row.add(
                                when {
                                    cursor.isNull(i) -> "NULL"
                                    else -> runCatching { cursor.getString(i) }.getOrElse { "<BLOB>" }
                                }
                            )
                        }
                        rows.add(row)
                    }
                }
                DatabaseQueryResult(
                    columns = outCols,
                    rows = rows,
                    rowIds = rowIds,
                    message = "${rows.size} row(s)",
                    durationMs = System.currentTimeMillis() - start
                )
            }
        } catch (e: Exception) {
            DatabaseQueryResult(listOf("Error"), listOf(listOf(e.message ?: "Browse failed")), isError = true, message = e.message.orEmpty())
        }
    }

    fun executeQuery(file: File, query: String): Pair<List<String>, List<List<String>>> {
        val res = executeQueryDetailed(file, query, allowWrite = false)
        return res.columns to res.rows
    }

    fun executeQueryDetailed(
        file: File,
        query: String,
        allowWrite: Boolean = true
    ): DatabaseQueryResult {
        val start = System.currentTimeMillis()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return DatabaseQueryResult(emptyList(), emptyList(), isError = true, message = "Enter a SQL statement.")
        }
        val stripped = trimmed.replaceFirst(Regex("""^(--[^\n]*\n|/\*[\s\S]*?\*/|\s+)+"""), "")
        val firstWord = stripped.substringBefore(' ').substringBefore('\n').substringBefore('\t').uppercase()
        val isRead = firstWord in setOf("SELECT", "PRAGMA", "EXPLAIN", "WITH", "VALUES")

        return try {
            val flags = if (isRead || !allowWrite) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.OPEN_READWRITE
            SQLiteDatabase.openDatabase(file.absolutePath, null, flags).use { db ->
                if (isRead || !allowWrite) {
                    val cols = mutableListOf<String>()
                    val rows = mutableListOf<List<String>>()
                    db.rawQuery(trimmed, null).use { cursor ->
                        cols.addAll(cursor.columnNames.toList())
                        var count = 0
                        while (cursor.moveToNext() && count < 1000) {
                            val row = mutableListOf<String>()
                            for (i in 0 until cursor.columnCount) {
                                row.add(
                                    if (cursor.isNull(i)) "NULL"
                                    else runCatching { cursor.getString(i) }.getOrElse { "<BLOB>" }
                                )
                            }
                            rows.add(row)
                            count++
                        }
                    }
                    DatabaseQueryResult(
                        columns = cols,
                        rows = rows,
                        message = "${rows.size} row(s) returned",
                        durationMs = System.currentTimeMillis() - start
                    )
                } else {
                    db.execSQL(trimmed)
                    DatabaseQueryResult(
                        columns = listOf("Status"),
                        rows = listOf(listOf("Executed successfully")),
                        message = "Statement executed",
                        durationMs = System.currentTimeMillis() - start
                    )
                }
            }
        } catch (e: Exception) {
            OperationLog.error("SQLite", "Query failed on ${file.name}", e, detail = trimmed.take(180))
            DatabaseQueryResult(
                columns = listOf("Error"),
                rows = listOf(listOf(e.message ?: "Query failed")),
                isError = true,
                message = e.message ?: "Query failed",
                durationMs = System.currentTimeMillis() - start
            )
        }
    }

    fun updateCell(
        file: File,
        tableName: String,
        rowId: Long,
        columnName: String,
        newValue: String?
    ): Result<Unit> = runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val values = ContentValues()
            if (newValue == null) values.putNull(columnName)
            else values.put(columnName, newValue)
            val updated = db.update(quoteIdent(tableName), values, "rowid = ?", arrayOf(rowId.toString()))
            require(updated > 0) { "Row #$rowId not found or table is read-only." }
        }
        OperationLog.action("SQLite", "Updated cell", target = "${file.name}:$tableName.$columnName", detail = "rowid=$rowId")
    }.onFailure { err ->
        OperationLog.error("SQLite", "Update cell failed on ${file.name}:$tableName", err)
    }

    fun insertRow(
        file: File,
        tableName: String,
        columnValues: Map<String, String?>
    ): Result<Long> = runCatching {
        val id = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val values = ContentValues()
            columnValues.forEach { (col, v) ->
                when {
                    v == null || v.equals("NULL", ignoreCase = true) -> values.putNull(col)
                    else -> values.put(col, v)
                }
            }
            db.insertOrThrow(quoteIdent(tableName), null, values)
        }
        OperationLog.action("SQLite", "Inserted row #$id", target = "${file.name}:$tableName")
        id
    }.onFailure { err ->
        OperationLog.error("SQLite", "Insert row failed on ${file.name}:$tableName", err)
    }

    fun deleteRow(file: File, tableName: String, rowId: Long): Result<Unit> = runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val count = db.delete(quoteIdent(tableName), "rowid = ?", arrayOf(rowId.toString()))
            require(count > 0) { "Row #$rowId could not be deleted." }
        }
        OperationLog.action("SQLite", "Deleted row #$rowId", target = "${file.name}:$tableName")
    }.onFailure { err ->
        OperationLog.error("SQLite", "Delete row failed on ${file.name}:$tableName", err)
    }

    fun exportTableToCsv(file: File, tableName: String, outputFile: File): Result<Int> = runCatching {
        val data = browseTable(file, tableName, limit = 50_000, offset = 0)
        if (data.isError) error(data.message)
        val esc: (String) -> String = { cell ->
            if (cell.contains(',') || cell.contains('"') || cell.contains('\n')) {
                "\"" + cell.replace("\"", "\"\"") + "\""
            } else cell
        }
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.appendLine(data.columns.joinToString(",", transform = esc))
            data.rows.forEach { row ->
                writer.appendLine(row.joinToString(",", transform = esc))
            }
        }
        OperationLog.action("SQLite", "Exported ${data.rows.size} row(s) to CSV", target = outputFile.name, detail = "table=$tableName")
        data.rows.size
    }.onFailure { err ->
        OperationLog.error("SQLite", "CSV export failed for $tableName", err)
    }

    fun compareDatabases(fileA: File, fileB: File): DatabaseComparisonResult {
        val tablesA = inspectDatabase(fileA).associateBy { it.tableName }
        val tablesB = inspectDatabase(fileB).associateBy { it.tableName }

        val setA = tablesA.keys
        val setB = tablesB.keys

        val added = (setB - setA).toList()
        val removed = (setA - setB).toList()
        val common = setA.intersect(setB)
        val modified = mutableListOf<String>()

        for (table in common) {
            val ta = tablesA[table]
            val tb = tablesB[table]
            if (ta != null && tb != null) {
                if (ta.rowCount != tb.rowCount || ta.columns != tb.columns) {
                    modified.add(table)
                }
            }
        }

        return DatabaseComparisonResult(fileA.name, fileB.name, added, removed, modified)
    }
}
