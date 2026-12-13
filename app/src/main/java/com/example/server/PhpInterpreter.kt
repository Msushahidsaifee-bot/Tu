package com.example.server

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.random.Random

data class PhpExecutionResult(
    val body: String,
    val statusCode: Int = 200,
    val headers: Map<String, String> = mapOf("Content-Type" to "text/html; charset=UTF-8")
)

class PhpInterpreter(
    private val projectRoot: File,
    private val getParams: Map<String, String>,
    private val postParams: Map<String, String>,
    private val serverMeta: Map<String, String>
) {
    private val output = StringBuilder()
    private val headers = linkedMapOf("Content-Type" to "text/html; charset=UTF-8")
    private var statusCode = 200
    private val variables = linkedMapOf<String, Any?>()
    private val functions = linkedMapOf<String, PhpFunction>()
    private val includedFiles = mutableSetOf<String>()

    private data class PhpFunction(
        val params: List<Pair<String, Any?>>,
        val body: String
    )

    private class ReturnSignal(val value: Any?) : RuntimeException()
    private class BreakSignal : RuntimeException()
    private class ContinueSignal : RuntimeException()

    private class PdoConnection(val dbFile: File) {
        fun query(sql: String, args: List<Any?> = emptyList()): PdoStatement {
            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            return db.use {
                val strArgs = args.map { it?.toString() ?: "" }.toTypedArray()
                val cursor = it.rawQuery(sql, strArgs)
                val rows = mutableListOf<Map<String, Any?>>()
                cursor.use { c ->
                    val cols = c.columnNames
                    while (c.moveToNext()) {
                        val row = linkedMapOf<String, Any?>()
                        cols.forEachIndexed { i, col ->
                            row[col] = when (c.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                android.database.Cursor.FIELD_TYPE_NULL -> null
                                else -> c.getString(i)
                            }
                        }
                        rows.add(row)
                    }
                }
                PdoStatement(rows)
            }
        }

        fun exec(sql: String, args: List<Any?> = emptyList()): Int {
            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            return db.use {
                if (args.isEmpty()) {
                    it.execSQL(sql)
                } else {
                    it.execSQL(sql, args.toTypedArray())
                }
                1
            }
        }
    }

    private class PdoStatement(
        private val rows: List<Map<String, Any?>> = emptyList(),
        private val connection: PdoConnection? = null,
        private val sqlTemplate: String? = null
    ) {
        private var cursorIndex = 0
        private var executedRows: List<Map<String, Any?>> = rows

        fun execute(params: List<Any?> = emptyList()): Boolean {
            if (connection != null && sqlTemplate != null) {
                val trimmed = sqlTemplate.trim()
                if (trimmed.startsWith("SELECT", ignoreCase = true) ||
                    trimmed.startsWith("PRAGMA", ignoreCase = true)
                ) {
                    executedRows = connection.query(trimmed, params).executedRows
                } else {
                    connection.exec(trimmed, params)
                    executedRows = emptyList()
                }
                cursorIndex = 0
            }
            return true
        }

        fun fetchAll(): List<Map<String, Any?>> = executedRows

        fun fetch(): Map<String, Any?>? {
            if (cursorIndex >= executedRows.size) return null
            return executedRows[cursorIndex++]
        }
    }

    init {
        variables["_GET"] = getParams.toMutableMap()
        variables["_POST"] = postParams.toMutableMap()
        variables["_REQUEST"] = (getParams + postParams).toMutableMap()
        variables["_SERVER"] = serverMeta.toMutableMap()
        variables["_COOKIE"] = mutableMapOf<String, Any?>()
        variables["_SESSION"] = mutableMapOf<String, Any?>()
    }

    fun executeFile(phpFile: File): PhpExecutionResult {
        return try {
            val content = phpFile.readText()
            processTemplate(content, phpFile.parentFile ?: projectRoot)
            PhpExecutionResult(output.toString(), statusCode, headers)
        } catch (t: Throwable) {
            output.append(
                "<pre style='background:#3b0d15;color:#fecdd3;padding:12px;border-radius:8px;'>" +
                    "PHP Error: ${escapeHtml(t.message ?: t.javaClass.simpleName)}</pre>"
            )
            PhpExecutionResult(output.toString(), 500, headers)
        }
    }

    private fun processTemplate(content: String, currentDir: File) {
        var idx = 0
        while (idx < content.length) {
            val openPhp = content.indexOf("<?php", idx)
            val openShort = content.indexOf("<?=", idx)
            val nextStart = listOf(openPhp, openShort).filter { it >= 0 }.minOrNull()
            if (nextStart == null) {
                output.append(content.substring(idx))
                break
            }
            if (nextStart > idx) {
                output.append(content.substring(idx, nextStart))
            }
            val isEchoTag = nextStart == openShort
            val codeStart = nextStart + if (isEchoTag) 3 else 5
            val closeTag = findClosingPhpTag(content, codeStart)
            val code = if (closeTag >= 0) {
                content.substring(codeStart, closeTag)
            } else {
                content.substring(codeStart)
            }
            if (isEchoTag) {
                val valResult = evalExpression(code.trim(), currentDir)
                output.append(phpToString(valResult))
            } else {
                executeBlock(code, currentDir)
            }
            idx = if (closeTag >= 0) closeTag + 2 else content.length
        }
    }

    private fun findClosingPhpTag(src: String, from: Int): Int {
        var i = from
        var inSingle = false
        var inDouble = false
        while (i < src.length - 1) {
            val c = src[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble && c == '?' && src[i + 1] == '>') {
                return i
            }
            i++
        }
        return -1
    }

    private fun executeBlock(code: String, currentDir: File) {
        val statements = splitStatements(code)
        for (stmt in statements) {
            executeStatement(stmt, currentDir)
        }
    }

    private fun executeStatement(raw: String, currentDir: File) {
        val stmt = stripComments(raw).trim()
        if (stmt.isEmpty()) return

        when {
            stmt.startsWith("if") && isControlKeyword(stmt, "if") -> executeIfChain(stmt, currentDir)
            stmt.startsWith("while") && isControlKeyword(stmt, "while") -> executeWhile(stmt, currentDir)
            stmt.startsWith("for") && isControlKeyword(stmt, "for") -> executeFor(stmt, currentDir)
            stmt.startsWith("foreach") && isControlKeyword(stmt, "foreach") -> executeForeach(stmt, currentDir)
            stmt.startsWith("function ") -> parseFunctionDef(stmt)
            stmt == "break" || stmt == "break;" -> throw BreakSignal()
            stmt == "continue" || stmt == "continue;" -> throw ContinueSignal()
            stmt.startsWith("return") && (stmt.length == 6 || stmt[6].isWhitespace() || stmt[6] == ';') -> {
                val expr = stmt.removePrefix("return").trim().removeSuffix(";").trim()
                val value = if (expr.isEmpty()) null else evalExpression(expr, currentDir)
                throw ReturnSignal(value)
            }
            stmt.startsWith("echo") && (stmt.length == 4 || stmt[4].isWhitespace()) -> {
                val exprList = splitTopLevel(stmt.removePrefix("echo").trim(), ',')
                exprList.forEach { part -> output.append(phpToString(evalExpression(part.trim(), currentDir))) }
            }
            stmt.startsWith("print ") -> {
                output.append(phpToString(evalExpression(stmt.removePrefix("print").trim(), currentDir)))
            }
            stmt.startsWith("include_once") || stmt.startsWith("require_once") ||
                stmt.startsWith("include") || stmt.startsWith("require") -> {
                handleInclude(stmt, currentDir)
            }
            else -> evalExpression(stmt, currentDir)
        }
    }

    private fun handleInclude(stmt: String, currentDir: File) {
        val once = stmt.contains("_once")
        val pathExpr = stmt.substringAfter(" ").trim().removePrefix("(").removeSuffix(")").trim()
        val relPath = phpToString(evalExpression(pathExpr, currentDir))
        val target = File(currentDir, relPath)
        val canonical = target.canonicalPath
        if (once && canonical in includedFiles) return
        if (target.exists() && target.isFile) {
            includedFiles.add(canonical)
            processTemplate(target.readText(), target.parentFile ?: currentDir)
        }
    }

    private fun isControlKeyword(stmt: String, kw: String): Boolean {
        if (!stmt.startsWith(kw)) return false
        val next = stmt.getOrNull(kw.length) ?: return false
        return next == '(' || next.isWhitespace()
    }

    private fun executeIfChain(stmt: String, currentDir: File) {
        var rest = stmt.trim()
        var matched = false
        while (rest.isNotEmpty()) {
            when {
                rest.startsWith("if") || rest.startsWith("elseif") -> {
                    val parenStart = rest.indexOf('(')
                    val parenEnd = findMatchingParen(rest, parenStart)
                    val cond = rest.substring(parenStart + 1, parenEnd)
                    val afterCond = rest.substring(parenEnd + 1).trim()
                    val (body, remaining) = extractBodyAndRest(afterCond)
                    if (!matched && isTruthy(evalExpression(cond, currentDir))) {
                        executeBlock(body, currentDir)
                        matched = true
                    }
                    rest = remaining.trim()
                }
                rest.startsWith("else") -> {
                    val afterElse = rest.removePrefix("else").trim()
                    if (afterElse.startsWith("if")) {
                        rest = afterElse
                        continue
                    }
                    val (body, _) = extractBodyAndRest(afterElse)
                    if (!matched) executeBlock(body, currentDir)
                    rest = ""
                }
                else -> rest = ""
            }
        }
    }

    private fun executeWhile(stmt: String, currentDir: File) {
        val pStart = stmt.indexOf('(')
        val pEnd = findMatchingParen(stmt, pStart)
        val cond = stmt.substring(pStart + 1, pEnd)
        val (body, _) = extractBodyAndRest(stmt.substring(pEnd + 1).trim())
        var guard = 0
        while (isTruthy(evalExpression(cond, currentDir)) && guard++ < 5000) {
            try {
                executeBlock(body, currentDir)
            } catch (_: ContinueSignal) {
                continue
            } catch (_: BreakSignal) {
                break
            }
        }
    }

    private fun executeFor(stmt: String, currentDir: File) {
        val pStart = stmt.indexOf('(')
        val pEnd = findMatchingParen(stmt, pStart)
        val header = splitTopLevel(stmt.substring(pStart + 1, pEnd), ';')
        val (body, _) = extractBodyAndRest(stmt.substring(pEnd + 1).trim())
        if (header.size == 3) {
            if (header[0].isNotBlank()) evalExpression(header[0].trim(), currentDir)
            var guard = 0
            while ((header[1].isBlank() || isTruthy(evalExpression(header[1].trim(), currentDir))) && guard++ < 5000) {
                try {
                    executeBlock(body, currentDir)
                } catch (_: ContinueSignal) {
                } catch (_: BreakSignal) {
                    break
                }
                if (header[2].isNotBlank()) evalExpression(header[2].trim(), currentDir)
            }
        }
    }

    private fun executeForeach(stmt: String, currentDir: File) {
        val pStart = stmt.indexOf('(')
        val pEnd = findMatchingParen(stmt, pStart)
        val header = stmt.substring(pStart + 1, pEnd)
        val (body, _) = extractBodyAndRest(stmt.substring(pEnd + 1).trim())
        val asIdx = header.indexOf(" as ")
        if (asIdx < 0) return
        val iterableVal = evalExpression(header.substring(0, asIdx).trim(), currentDir)
        val targetPart = header.substring(asIdx + 4).trim()
        val keyVar: String?
        val valVar: String
        if (targetPart.contains("=>")) {
            keyVar = targetPart.substringBefore("=>").trim().removePrefix("$")
            valVar = targetPart.substringAfter("=>").trim().removePrefix("$")
        } else {
            keyVar = null
            valVar = targetPart.removePrefix("$")
        }
        val entries: List<Pair<Any?, Any?>> = when (iterableVal) {
            is Map<*, *> -> iterableVal.entries.map { it.key to it.value }
            is List<*> -> iterableVal.mapIndexed { idx, v -> idx to v }
            else -> emptyList()
        }
        for ((k, v) in entries) {
            if (keyVar != null) variables[keyVar] = k
            variables[valVar] = v
            try {
                executeBlock(body, currentDir)
            } catch (_: ContinueSignal) {
                continue
            } catch (_: BreakSignal) {
                break
            }
        }
    }

    private fun parseFunctionDef(stmt: String) {
        val pStart = stmt.indexOf('(')
        val pEnd = findMatchingParen(stmt, pStart)
        val name = stmt.substring("function ".length, pStart).trim()
        val params = splitTopLevel(stmt.substring(pStart + 1, pEnd), ',')
            .filter { it.isNotBlank() }
            .map { p ->
                if (p.contains("=")) {
                    val vName = p.substringBefore("=").trim().removePrefix("$")
                    val defVal = evalExpression(p.substringAfter("=").trim(), projectRoot)
                    vName to defVal
                } else {
                    p.trim().removePrefix("$") to null
                }
            }
        val (body, _) = extractBodyAndRest(stmt.substring(pEnd + 1).trim())
        functions[name] = PhpFunction(params, body)
    }

    private fun evalExpression(rawExpr: String, currentDir: File): Any? {
        val expr = rawExpr.trim()
        if (expr.isEmpty()) return null

        // Parenthesized expression
        if (expr.startsWith("(") && findMatchingParen(expr, 0) == expr.length - 1) {
            return evalExpression(expr.substring(1, expr.length - 1), currentDir)
        }

        // Assignment operators (=, .=, +=, -=)
        val assignIdx = findAssignmentIndex(expr)
        if (assignIdx > 0) {
            val op = when {
                expr.substring(assignIdx).startsWith(".=") -> ".="
                expr.substring(assignIdx).startsWith("+=") -> "+="
                expr.substring(assignIdx).startsWith("-=") -> "-="
                else -> "="
            }
            val lhs = expr.substring(0, assignIdx).trim()
            val rhsVal = evalExpression(expr.substring(assignIdx + op.length), currentDir)
            return assignTarget(lhs, rhsVal, op, currentDir)
        }

        // Null coalescing ??
        val coalIdx = findTopLevelOp(expr, "??")
        if (coalIdx > 0) {
            val left = evalExpression(expr.substring(0, coalIdx), currentDir)
            return left ?: evalExpression(expr.substring(coalIdx + 2), currentDir)
        }

        // Ternary ? :
        val qIdx = findTopLevelChar(expr, '?')
        if (qIdx > 0 && expr.getOrNull(qIdx + 1) != '?') {
            val cIdx = findTopLevelChar(expr, ':', qIdx + 1)
            if (cIdx > qIdx) {
                val cond = isTruthy(evalExpression(expr.substring(0, qIdx), currentDir))
                return if (cond) {
                    evalExpression(expr.substring(qIdx + 1, cIdx), currentDir)
                } else {
                    evalExpression(expr.substring(cIdx + 1), currentDir)
                }
            }
        }

        // Logical OR / AND
        findTopLevelOp(expr, "||").takeIf { it > 0 }?.let { idx ->
            return isTruthy(evalExpression(expr.substring(0, idx), currentDir)) ||
                isTruthy(evalExpression(expr.substring(idx + 2), currentDir))
        }
        findTopLevelOp(expr, "&&").takeIf { it > 0 }?.let { idx ->
            return isTruthy(evalExpression(expr.substring(0, idx), currentDir)) &&
                isTruthy(evalExpression(expr.substring(idx + 2), currentDir))
        }

        // Comparisons
        for (op in listOf("===", "!==", "==", "!=", "<=", ">=", "<", ">")) {
            val idx = findTopLevelOp(expr, op)
            if (idx > 0) {
                val l = evalExpression(expr.substring(0, idx), currentDir)
                val r = evalExpression(expr.substring(idx + op.length), currentDir)
                return compareValues(l, r, op)
            }
        }

        // String concatenation . and + / -
        val addOps = findTopLevelAny(expr, listOf("+", "-", "."))
        if (addOps != null) {
            val (idx, op) = addOps
            val l = evalExpression(expr.substring(0, idx), currentDir)
            val r = evalExpression(expr.substring(idx + 1), currentDir)
            return when (op) {
                "." -> phpToString(l) + phpToString(r)
                "+" -> toNumber(l) + toNumber(r)
                else -> toNumber(l) - toNumber(r)
            }
        }

        // * / %
        val mulOps = findTopLevelAny(expr, listOf("*", "/", "%"))
        if (mulOps != null) {
            val (idx, op) = mulOps
            val l = toNumber(evalExpression(expr.substring(0, idx), currentDir))
            val r = toNumber(evalExpression(expr.substring(idx + 1), currentDir))
            return when (op) {
                "*" -> l * r
                "/" -> if (r == 0.0) 0.0 else l / r
                else -> if (r == 0.0) 0.0 else l % r
            }
        }

        // Unary ! or ++/--
        if (expr.startsWith("!")) {
            return !isTruthy(evalExpression(expr.substring(1), currentDir))
        }
        if (expr.endsWith("++") && expr.startsWith("$")) {
            val name = expr.removeSuffix("++").removePrefix("$")
            val cur = toNumber(variables[name])
            variables[name] = cur + 1
            return cur
        }
        if (expr.endsWith("--") && expr.startsWith("$")) {
            val name = expr.removeSuffix("--").removePrefix("$")
            val cur = toNumber(variables[name])
            variables[name] = cur - 1
            return cur
        }

        // new PDO(...)
        if (expr.startsWith("new ")) {
            val rest = expr.removePrefix("new ").trim()
            if (rest.startsWith("PDO")) {
                val pStart = rest.indexOf('(')
                val pEnd = findMatchingParen(rest, pStart)
                val args = splitTopLevel(rest.substring(pStart + 1, pEnd), ',')
                    .map { evalExpression(it, currentDir) }
                val dsn = phpToString(args.firstOrNull())
                val path = dsn.removePrefix("sqlite:").trim()
                val dbFile = File(projectRoot, path).apply { parentFile?.mkdirs() }
                return PdoConnection(dbFile)
            }
        }

        // Method call $obj->method(...)
        val arrowIdx = findTopLevelOp(expr, "->")
        if (arrowIdx > 0) {
            val target = evalExpression(expr.substring(0, arrowIdx), currentDir)
            val callPart = expr.substring(arrowIdx + 2).trim()
            val pStart = callPart.indexOf('(')
            if (pStart > 0) {
                val methodName = callPart.substring(0, pStart).trim()
                val pEnd = findMatchingParen(callPart, pStart)
                val args = splitTopLevel(callPart.substring(pStart + 1, pEnd), ',')
                    .filter { it.isNotBlank() }
                    .map { evalExpression(it, currentDir) }
                return invokeMethod(target, methodName, args)
            }
        }

        // Array literal [...] or array(...)
        if (expr.startsWith("[") && expr.endsWith("]")) {
            return parseArrayLiteral(expr.substring(1, expr.length - 1), currentDir)
        }
        if (expr.startsWith("array(") && expr.endsWith(")")) {
            return parseArrayLiteral(expr.substring(6, expr.length - 1), currentDir)
        }

        // String literal
        if ((expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2) ||
            (expr.startsWith("'") && expr.endsWith("'") && expr.length >= 2)
        ) {
            val inner = expr.substring(1, expr.length - 1)
            return if (expr.startsWith("\"")) interpolateString(inner, currentDir) else inner
        }

        // Literals
        when (expr.lowercase()) {
            "true" -> return true
            "false" -> return false
            "null" -> return null
        }
        expr.toLongOrNull()?.let { return it }
        expr.toDoubleOrNull()?.let { return it }

        // Function call
        val fnParen = expr.indexOf('(')
        if (fnParen > 0 && expr.endsWith(")") && findMatchingParen(expr, fnParen) == expr.length - 1) {
            val fnName = expr.substring(0, fnParen).trim()
            val argStr = expr.substring(fnParen + 1, expr.length - 1)
            val args = if (argStr.isBlank()) emptyList()
            else splitTopLevel(argStr, ',').map { evalExpression(it, currentDir) }
            return invokeFunction(fnName, args, currentDir)
        }

        // Array access $arr['key']
        if (expr.startsWith("$") && expr.contains("[") && expr.endsWith("]")) {
            val bStart = expr.indexOf('[')
            val varName = expr.substring(1, bStart)
            var current: Any? = variables[varName]
            var rest = expr.substring(bStart)
            while (rest.startsWith("[")) {
                val close = rest.indexOf(']')
                if (close < 0) break
                val key = evalExpression(rest.substring(1, close), currentDir)
                current = when (current) {
                    is Map<*, *> -> current[key] ?: current[key?.toString()]
                    is List<*> -> {
                        val idx = (key as? Number)?.toInt() ?: key?.toString()?.toIntOrNull() ?: -1
                        current.getOrNull(idx)
                    }
                    else -> null
                }
                rest = rest.substring(close + 1)
            }
            return current
        }

        // Simple variable
        if (expr.startsWith("$")) {
            return variables[expr.substring(1)]
        }

        return expr
    }

    private fun invokeMethod(target: Any?, method: String, args: List<Any?>): Any? {
        return when (target) {
            is PdoConnection -> when (method) {
                "query" -> target.query(phpToString(args.firstOrNull()))
                "exec" -> target.exec(phpToString(args.firstOrNull()))
                "prepare" -> PdoStatement(
                    connection = target,
                    sqlTemplate = phpToString(args.firstOrNull())
                )
                else -> null
            }
            is PdoStatement -> when (method) {
                "execute" -> {
                    val argList = when (val first = args.firstOrNull()) {
                        is List<*> -> first
                        is Map<*, *> -> first.values.toList()
                        else -> emptyList()
                    }
                    target.execute(argList)
                }
                "fetchAll" -> target.fetchAll()
                "fetch" -> target.fetch()
                else -> null
            }
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun invokeFunction(name: String, args: List<Any?>, currentDir: File): Any? {
        functions[name]?.let { fn ->
            val savedVars = variables.toMap()
            fn.params.forEachIndexed { idx, (pName, def) ->
                variables[pName] = if (idx < args.size) args[idx] else def
            }
            var ret: Any? = null
            try {
                executeBlock(fn.body, currentDir)
            } catch (r: ReturnSignal) {
                ret = r.value
            } finally {
                variables.clear()
                variables.putAll(savedVars)
            }
            return ret
        }

        return when (name.lowercase()) {
            "phpversion" -> "8.3-WebForge"
            "date" -> {
                val fmt = phpToString(args.firstOrNull()).ifBlank { "Y-m-d H:i:s" }
                val javaFmt = fmt.replace("Y", "yyyy").replace("m", "MM")
                    .replace("d", "dd").replace("H", "HH")
                    .replace("i", "mm").replace("s", "ss")
                val ts = (args.getOrNull(1) as? Number)?.toLong()?.times(1000L) ?: System.currentTimeMillis()
                runCatching { SimpleDateFormat(javaFmt, Locale.getDefault()).format(Date(ts)) }
                    .getOrElse { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ts)) }
            }
            "time" -> System.currentTimeMillis() / 1000L
            "htmlspecialchars" -> escapeHtml(phpToString(args.firstOrNull()))
            "urlencode" -> URLEncoder.encode(phpToString(args.firstOrNull()), "UTF-8")
            "urldecode" -> URLDecoder.decode(phpToString(args.firstOrNull()), "UTF-8")
            "strlen" -> phpToString(args.firstOrNull()).length
            "strtoupper" -> phpToString(args.firstOrNull()).uppercase()
            "strtolower" -> phpToString(args.firstOrNull()).lowercase()
            "trim" -> phpToString(args.firstOrNull()).trim()
            "str_replace" -> phpToString(args.getOrNull(2))
                .replace(phpToString(args.getOrNull(0)), phpToString(args.getOrNull(1)))
            "explode" -> phpToString(args.getOrNull(1)).split(phpToString(args.getOrNull(0)))
            "implode", "join" -> {
                val sep = phpToString(args.getOrNull(0))
                val items = args.getOrNull(1)
                when (items) {
                    is List<*> -> items.joinToString(sep) { phpToString(it) }
                    is Map<*, *> -> items.values.joinToString(sep) { phpToString(it) }
                    else -> ""
                }
            }
            "substr" -> {
                val s = phpToString(args.getOrNull(0))
                val start = toNumber(args.getOrNull(1)).toInt().coerceIn(0, s.length)
                val len = args.getOrNull(2)?.let { toNumber(it).toInt() }
                if (len == null) s.substring(start) else s.substring(start, (start + len).coerceAtMost(s.length))
            }
            "strpos" -> {
                val idx = phpToString(args.getOrNull(0)).indexOf(phpToString(args.getOrNull(1)))
                if (idx >= 0) idx else false
            }
            "str_contains" -> phpToString(args.getOrNull(0)).contains(phpToString(args.getOrNull(1)))
            "count", "sizeof" -> when (val v = args.firstOrNull()) {
                is List<*> -> v.size
                is Map<*, *> -> v.size
                else -> 0
            }
            "array_push" -> {
                val list = args.firstOrNull() as? MutableList<Any?>
                if (list != null) {
                    args.drop(1).forEach { list.add(it) }
                    list.size
                } else 0
            }
            "array_keys" -> (args.firstOrNull() as? Map<*, *>)?.keys?.toList() ?: emptyList<Any?>()
            "array_values" -> (args.firstOrNull() as? Map<*, *>)?.values?.toList() ?: emptyList<Any?>()
            "in_array" -> when (val col = args.getOrNull(1)) {
                is List<*> -> col.contains(args.getOrNull(0))
                is Map<*, *> -> col.values.contains(args.getOrNull(0))
                else -> false
            }
            "json_encode" -> toJson(args.firstOrNull())
            "json_decode" -> parseSimpleJson(phpToString(args.firstOrNull()))
            "isset" -> args.all { it != null }
            "empty" -> !isTruthy(args.firstOrNull())
            "is_array" -> args.firstOrNull() is List<*> || args.firstOrNull() is Map<*, *>
            "is_numeric" -> args.firstOrNull() is Number || phpToString(args.firstOrNull()).toDoubleOrNull() != null
            "intval" -> toNumber(args.firstOrNull()).toLong()
            "floatval" -> toNumber(args.firstOrNull())
            "rand", "mt_rand" -> {
                val min = (args.getOrNull(0) as? Number)?.toInt() ?: 0
                val max = (args.getOrNull(1) as? Number)?.toInt() ?: Int.MAX_VALUE
                if (max >= min) Random.nextInt(min, max.coerceAtMost(Int.MAX_VALUE - 1) + 1) else min
            }
            "round" -> toNumber(args.firstOrNull()).roundToLong()
            "floor" -> floor(toNumber(args.firstOrNull()))
            "ceil" -> ceil(toNumber(args.firstOrNull()))
            "abs" -> abs(toNumber(args.firstOrNull()))
            "max" -> args.maxOfOrNull { toNumber(it) } ?: 0
            "min" -> args.minOfOrNull { toNumber(it) } ?: 0
            "md5" -> hashDigest("MD5", phpToString(args.firstOrNull()))
            "sha1" -> hashDigest("SHA-1", phpToString(args.firstOrNull()))
            "print_r", "var_dump" -> {
                val formatted = formatDump(args.firstOrNull())
                if (args.getOrNull(1) == true) formatted else {
                    output.append(formatted)
                    true
                }
            }
            "header" -> {
                val h = phpToString(args.firstOrNull())
                if (h.contains(":")) {
                    val k = h.substringBefore(":").trim()
                    val v = h.substringAfter(":").trim()
                    headers[k] = v
                }
                null
            }
            "http_response_code" -> {
                args.firstOrNull()?.let { statusCode = toNumber(it).toInt() }
                statusCode
            }
            "file_exists" -> File(currentDir, phpToString(args.firstOrNull())).exists()
            "file_get_contents" -> {
                val f = File(currentDir, phpToString(args.firstOrNull()))
                if (f.exists() && f.isFile) f.readText() else false
            }
            "file_put_contents" -> {
                val f = File(currentDir, phpToString(args.getOrNull(0)))
                val text = phpToString(args.getOrNull(1))
                f.parentFile?.mkdirs()
                f.writeText(text)
                text.length
            }
            "session_start" -> true
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun assignTarget(lhs: String, rhs: Any?, op: String, currentDir: File): Any? {
        if (lhs.startsWith("$") && lhs.contains("[")) {
            val bStart = lhs.indexOf('[')
            val varName = lhs.substring(1, bStart)
            val keyExpr = lhs.substring(bStart + 1, lhs.lastIndexOf(']')).trim()
            val map = (variables[varName] as? MutableMap<Any?, Any?>) ?: linkedMapOf<Any?, Any?>().also {
                variables[varName] = it
            }
            val key = if (keyExpr.isEmpty()) map.size else evalExpression(keyExpr, currentDir)
            map[key] = rhs
            return rhs
        }
        val name = lhs.removePrefix("$")
        val nextVal = when (op) {
            ".=" -> phpToString(variables[name]) + phpToString(rhs)
            "+=" -> toNumber(variables[name]) + toNumber(rhs)
            "-=" -> toNumber(variables[name]) - toNumber(rhs)
            else -> rhs
        }
        variables[name] = nextVal
        return nextVal
    }

    private fun parseArrayLiteral(inner: String, currentDir: File): Any {
        if (inner.isBlank()) return mutableListOf<Any?>()
        val items = splitTopLevel(inner, ',').filter { it.isNotBlank() }
        val isAssoc = items.any { findTopLevelOp(it, "=>") > 0 }
        return if (isAssoc) {
            val map = linkedMapOf<Any?, Any?>()
            items.forEachIndexed { idx, entry ->
                val arrow = findTopLevelOp(entry, "=>")
                if (arrow > 0) {
                    val k = evalExpression(entry.substring(0, arrow), currentDir)
                    val v = evalExpression(entry.substring(arrow + 2), currentDir)
                    map[k] = v
                } else {
                    map[idx] = evalExpression(entry, currentDir)
                }
            }
            map
        } else {
            items.map { evalExpression(it, currentDir) }.toMutableList()
        }
    }

    private fun interpolateString(raw: String, currentDir: File): String {
        val unescaped = raw
            .replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\\"", "\"")
            .replace("\\$", "\u0001")
        val replaced = Regex("\\{\\$([^}]+)\\}|\\$([A-Za-z_][A-Za-z0-9_]*)").replace(unescaped) { m ->
            val braced = m.groups[1]?.value
            val simple = m.groups[2]?.value
            val expr = if (braced != null) "\$$braced" else "\$$simple"
            phpToString(evalExpression(expr, currentDir))
        }
        return replaced.replace("\u0001", "$")
    }

    private fun phpToString(v: Any?): String = when (v) {
        null -> ""
        is Boolean -> if (v) "1" else ""
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        is List<*> -> "Array"
        is Map<*, *> -> "Array"
        else -> v.toString()
    }

    private fun toNumber(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty() && v != "0"
        is Collection<*> -> v.isNotEmpty()
        is Map<*, *> -> v.isNotEmpty()
        else -> true
    }

    private fun compareValues(l: Any?, r: Any?, op: String): Boolean = when (op) {
        "===" -> l == r
        "!==" -> l != r
        "==" -> phpToString(l) == phpToString(r) || (l is Number && r is Number && l.toDouble() == r.toDouble())
        "!=" -> !compareValues(l, r, "==")
        "<" -> toNumber(l) < toNumber(r)
        ">" -> toNumber(l) > toNumber(r)
        "<=" -> toNumber(l) <= toNumber(r)
        ">=" -> toNumber(l) >= toNumber(r)
        else -> false
    }

    private fun formatDump(v: Any?): String = when (v) {
        is List<*> -> v.mapIndexed { i, item -> "[$i] => ${formatDump(item)}" }.joinToString(", ", "[", "]")
        is Map<*, *> -> v.entries.joinToString(", ", "{", "}") { "${it.key} => ${formatDump(it.value)}" }
        else -> v?.toString() ?: "null"
    }

    private fun toJson(v: Any?): String = when (v) {
        null -> "null"
        is Boolean, is Number -> v.toString()
        is List<*> -> v.joinToString(",", "[", "]") { toJson(it) }
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") {
            "\"${escapeJson(it.key.toString())}\":${toJson(it.value)}"
        }
        else -> "\"${escapeJson(v.toString())}\""
    }

    private fun parseSimpleJson(raw: String): Any? = runCatching {
        val t = raw.trim()
        when {
            t.startsWith("{") -> org.json.JSONObject(t).let { obj ->
                val map = linkedMapOf<String, Any?>()
                obj.keys().forEach { k -> map[k] = obj.get(k) }
                map
            }
            t.startsWith("[") -> org.json.JSONArray(t).let { arr ->
                (0 until arr.length()).map { arr.get(it) }
            }
            else -> raw
        }
    }.getOrNull()

    private fun hashDigest(algo: String, text: String): String =
        MessageDigest.getInstance(algo).digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun escapeJson(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")

    private fun stripComments(src: String): String {
        val sb = StringBuilder()
        var i = 0
        var inSingle = false
        var inDouble = false
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && (inSingle || inDouble) && i + 1 < src.length) {
                sb.append(c).append(src[i + 1])
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == '/' && src.getOrNull(i + 1) == '/') {
                    while (i < src.length && src[i] != '\n') i++
                    continue
                }
                if (c == '/' && src.getOrNull(i + 1) == '*') {
                    val end = src.indexOf("*/", i + 2)
                    i = if (end >= 0) end + 2 else src.length
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun splitStatements(code: String): List<String> {
        val result = mutableListOf<String>()
        var depthParen = 0
        var depthBrace = 0
        var inSingle = false
        var inDouble = false
        var start = 0
        var i = 0
        while (i < code.length) {
            val c = code[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> depthParen++
                    ')' -> depthParen = (depthParen - 1).coerceAtLeast(0)
                    '{' -> depthBrace++
                    '}' -> {
                        depthBrace = (depthBrace - 1).coerceAtLeast(0)
                        if (depthBrace == 0 && depthParen == 0) {
                            val peek = code.substring(i + 1).trimStart()
                            if (!peek.startsWith("else") && !peek.startsWith("elseif")) {
                                result.add(code.substring(start, i + 1))
                                start = i + 1
                            }
                        }
                    }
                    ';' -> if (depthParen == 0 && depthBrace == 0) {
                        result.add(code.substring(start, i))
                        start = i + 1
                    }
                }
            }
            i++
        }
        if (start < code.length) {
            val tail = code.substring(start).trim()
            if (tail.isNotEmpty()) result.add(tail)
        }
        return result
    }

    private fun extractBodyAndRest(src: String): Pair<String, String> {
        if (!src.startsWith("{")) return "" to ""
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        return src.substring(1, i) to src.substring(i + 1)
                    }
                }
            }
            i++
        }
        return src.substring(1) to ""
    }

    private fun findMatchingParen(src: String, openIdx: Int): Int {
        if (openIdx < 0) return -1
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = openIdx
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == '(') depth++
                else if (c == ')') {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun splitTopLevel(src: String, delimiter: Char): List<String> {
        val parts = mutableListOf<String>()
        var paren = 0
        var bracket = 0
        var brace = 0
        var inSingle = false
        var inDouble = false
        var start = 0
        var i = 0
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    '{' -> brace++
                    '}' -> brace--
                    delimiter -> if (paren == 0 && bracket == 0 && brace == 0) {
                        parts.add(src.substring(start, i))
                        start = i + 1
                    }
                }
            }
            i++
        }
        if (start <= src.length) parts.add(src.substring(start))
        return parts
    }

    private fun findAssignmentIndex(expr: String): Int {
        var paren = 0
        var bracket = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    '.', '+', '-' -> if (paren == 0 && bracket == 0 && expr.getOrNull(i + 1) == '=') return i
                    '=' -> if (paren == 0 && bracket == 0) {
                        val prev = expr.getOrNull(i - 1)
                        val next = expr.getOrNull(i + 1)
                        if (prev !in listOf('=', '!', '<', '>') && next != '=' && next != '>') {
                            return i
                        }
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun findTopLevelOp(expr: String, op: String): Int {
        var paren = 0
        var bracket = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i <= expr.length - op.length) {
            val c = expr[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    else -> if (paren == 0 && bracket == 0 && expr.startsWith(op, i)) return i
                }
            }
            i++
        }
        return -1
    }

    private fun findTopLevelChar(expr: String, ch: Char, from: Int = 0): Int {
        var paren = 0
        var bracket = 0
        var inSingle = false
        var inDouble = false
        var i = from
        while (i < expr.length) {
            val c = expr[i]
            if (c == '\\' && (inSingle || inDouble)) {
                i += 2
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(' -> paren++
                    ')' -> paren--
                    '[' -> bracket++
                    ']' -> bracket--
                    ch -> if (paren == 0 && bracket == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun findTopLevelAny(expr: String, ops: List<String>): Pair<Int, String>? {
        var paren = 0
        var bracket = 0
        var inSingle = false
        var inDouble = false
        var i = expr.length - 1
        while (i >= 1) {
            val c = expr[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    ')' -> paren++
                    '(' -> paren--
                    ']' -> bracket++
                    '[' -> bracket--
                    else -> if (paren == 0 && bracket == 0) {
                        val match = ops.firstOrNull { it == c.toString() }
                        if (match != null) {
                            val prev = expr.getOrNull(i - 1)
                            if (prev !in listOf('(', '[', ',', '=', '>', '<', '+', '-', '*', '/')) {
                                return i to match
                            }
                        }
                    }
                }
            }
            i--
        }
        return null
    }
}
