package com.example.data

import android.database.sqlite.SQLiteDatabase
import java.io.File

data class DatabaseTableInfo(
    val tableName: String,
    val rowCount: Long,
    val columns: List<String>
)

data class DatabaseComparisonResult(
    val dbNameA: String,
    val dbNameB: String,
    val addedTables: List<String>,
    val removedTables: List<String>,
    val modifiedTables: List<String>
)

object SqliteDatabaseTools {

    fun inspectDatabase(file: File): List<DatabaseTableInfo> {
        val tables = mutableListOf<DatabaseTableInfo>()
        if (!file.exists() || !file.canRead()) return tables
        try {
            val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'", null)
            val tableNameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                val name = if (tableNameIdx >= 0) cursor.getString(tableNameIdx) else cursor.getString(0)
                var count = 0L
                try {
                    val countCursor = db.rawQuery("SELECT COUNT(*) FROM \"$name\"", null)
                    if (countCursor.moveToFirst()) {
                        count = countCursor.getLong(0)
                    }
                    countCursor.close()
                } catch (e: Exception) {}

                val cols = mutableListOf<String>()
                try {
                    val colCursor = db.rawQuery("PRAGMA table_info(\"$name\")", null)
                    val colNameIdx = colCursor.getColumnIndex("name")
                    while (colCursor.moveToNext()) {
                        val cName = if (colNameIdx >= 0) colCursor.getString(colNameIdx) else colCursor.getString(1)
                        cols.add(cName)
                    }
                    colCursor.close()
                } catch (e: Exception) {}

                tables.add(DatabaseTableInfo(name, count, cols))
            }
            cursor.close()
            db.close()
        } catch (e: Exception) {}
        return tables
    }

    fun executeQuery(file: File, query: String): Pair<List<String>, List<List<String>>> {
        val columns = mutableListOf<String>()
        val rows = mutableListOf<List<String>>()
        try {
            val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val cursor = db.rawQuery(query, null)
            columns.addAll(cursor.columnNames.toList())
            while (cursor.moveToNext()) {
                val row = mutableListOf<String>()
                for (i in 0 until cursor.columnCount) {
                    row.add(cursor.getString(i) ?: "NULL")
                }
                rows.add(row)
            }
            cursor.close()
            db.close()
        } catch (e: Exception) {
            columns.add("Error")
            rows.add(listOf(e.message ?: "Query failed"))
        }
        return Pair(columns, rows)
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
