package com.example.core

import java.util.Locale

object SpreadsheetEngine {
    fun colLabel(colIndex: Int): String = ('A' + colIndex).toString()

    fun cellKey(colIndex: Int, rowIndex: Int): String = "${colLabel(colIndex)}${rowIndex + 1}"

    fun evaluate(key: String, cells: Map<String, String>, depth: Int = 0): String {
        if (depth > 8) return "#REF!"
        val raw = cells[key].orEmpty().trim()
        if (!raw.startsWith("=")) return raw
        val expr = raw.drop(1).trim().uppercase(Locale.US)

        // Range functions: SUM(A1:A5), AVG(A1:A5), MIN(A1:A5), MAX(A1:A5)
        val fnMatch = Regex("^(SUM|AVG|AVERAGE|MIN|MAX)\\(([A-Z]+)(\\d+):([A-Z]+)(\\d+)\\)$").matchEntire(expr)
        if (fnMatch != null) {
            val fn = fnMatch.groupValues[1]
            val c1 = fnMatch.groupValues[2].first() - 'A'
            val r1 = fnMatch.groupValues[3].toInt() - 1
            val c2 = fnMatch.groupValues[4].first() - 'A'
            val r2 = fnMatch.groupValues[5].toInt() - 1
            val values = mutableListOf<Double>()
            for (c in minOf(c1, c2)..maxOf(c1, c2)) {
                for (r in minOf(r1, r2)..maxOf(r1, r2)) {
                    val v = evaluate(cellKey(c, r), cells, depth + 1).toDoubleOrNull()
                    if (v != null) values.add(v)
                }
            }
            if (values.isEmpty()) return "0"
            val result = when (fn) {
                "SUM" -> values.sum()
                "AVG", "AVERAGE" -> values.average()
                "MIN" -> values.minOrNull() ?: 0.0
                "MAX" -> values.maxOrNull() ?: 0.0
                else -> 0.0
            }
            return formatNum(result)
        }

        // Replace cell references like B2 with evaluated numeric values
        val substituted = Regex("\\b([A-Z])(\\d+)\\b").replace(expr) { match ->
            val refKey = match.value
            val resolved = evaluate(refKey, cells, depth + 1)
            resolved.toDoubleOrNull()?.toString() ?: "0"
        }
        return CalculatorEngine.evaluate(substituted)
    }

    private fun formatNum(value: Double): String {
        return if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e14) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun exportCsv(sheet: OsSheet): String {
        val sb = StringBuilder()
        for (r in 0 until sheet.rows) {
            val rowVals = (0 until sheet.cols).map { c ->
                val v = evaluate(cellKey(c, r), sheet.cells).replace("\"", "\"\"")
                if (v.contains(",") || v.contains("\"") || v.contains("\n")) "\"$v\"" else v
            }
            sb.appendLine(rowVals.joinToString(","))
        }
        return sb.toString()
    }
}
