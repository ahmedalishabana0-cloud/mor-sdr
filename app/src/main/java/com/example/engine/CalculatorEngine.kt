package com.example.engine

import java.util.Locale
import kotlin.math.*

enum class CalcAngleMode { DEG, RAD, GRAD }

object CalculatorEngine {

    fun evaluate(expression: String, angleMode: CalcAngleMode = CalcAngleMode.DEG): Double {
        val tokens = tokenize(expression)
        val parser = ExprParser(tokens, angleMode)
        val res = parser.parseExpression()
        if (parser.hasNext()) throw IllegalArgumentException("Unexpected token: ${parser.peek()}")
        return res
    }

    fun formatResult(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Math Error"
        if (abs(value - value.roundToLong()) < 1e-10 && abs(value) < 1e14) {
            return value.roundToLong().toString()
        }
        return String.format(Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
    }

    private fun toRadians(v: Double, mode: CalcAngleMode): Double = when (mode) {
        CalcAngleMode.DEG -> Math.toRadians(v)
        CalcAngleMode.RAD -> v
        CalcAngleMode.GRAD -> v * PI / 200.0
    }

    private fun fromRadians(rad: Double, mode: CalcAngleMode): Double = when (mode) {
        CalcAngleMode.DEG -> Math.toDegrees(rad)
        CalcAngleMode.RAD -> rad
        CalcAngleMode.GRAD -> rad * 200.0 / PI
    }

    private fun tokenize(expr: String): List<String> {
        val clean = expr
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", "pi")
            .replace("√", "sqrt")
        val out = mutableListOf<String>()
        var i = 0
        while (i < clean.length) {
            val c = clean[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val sb = StringBuilder()
                    while (i < clean.length && (clean[i].isDigit() || clean[i] == '.' || clean[i] == 'E' || clean[i] == 'e')) {
                        sb.append(clean[i])
                        i++
                    }
                    out.add(sb.toString())
                }
                c.isLetter() -> {
                    val sb = StringBuilder()
                    while (i < clean.length && (clean[i].isLetterOrDigit() || clean[i] == '_')) {
                        sb.append(clean[i])
                        i++
                    }
                    out.add(sb.toString().lowercase(Locale.US))
                }
                c in listOf('+', '-', '*', '/', '^', '(', ')', '!', '%') -> {
                    out.add(c.toString())
                    i++
                }
                else -> throw IllegalArgumentException("Invalid character '$c'")
            }
        }
        return out
    }

    private class ExprParser(private val tokens: List<String>, private val mode: CalcAngleMode) {
        private var pos = 0
        fun hasNext() = pos < tokens.size
        fun peek() = tokens.getOrNull(pos)
        private fun consume() = tokens[pos++]

        fun parseExpression(): Double {
            var left = parseTerm()
            while (peek() == "+" || peek() == "-") {
                val op = consume()
                val right = parseTerm()
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (peek() == "*" || peek() == "/" || peek() == "%") {
                val op = consume()
                val right = parsePower()
                left = when (op) {
                    "*" -> left * right
                    "/" -> {
                        if (abs(right) < 1e-15) throw ArithmeticException("Division by zero")
                        left / right
                    }
                    else -> left % right
                }
            }
            return left
        }

        private fun parsePower(): Double {
            var base = parseUnary()
            if (peek() == "^") {
                consume()
                val exp = parsePower()
                base = base.pow(exp)
            }
            return base
        }

        private fun parseUnary(): Double {
            if (peek() == "-") { consume(); return -parseUnary() }
            if (peek() == "+") { consume(); return parseUnary() }
            return parsePostfix()
        }

        private fun parsePostfix(): Double {
            var v = parsePrimary()
            while (peek() == "!") {
                consume()
                val n = v.roundToInt()
                if (n < 0 || n > 170) throw IllegalArgumentException("Factorial range 0..170")
                var f = 1.0
                for (k in 2..n) f *= k
                v = f
            }
            return v
        }

        private fun parsePrimary(): Double {
            val tok = peek() ?: throw IllegalArgumentException("Unexpected end of expression")
            tok.toDoubleOrNull()?.let { consume(); return it }
            return when (tok) {
                "pi" -> { consume(); PI }
                "e" -> { consume(); E }
                "(" -> {
                    consume()
                    val v = parseExpression()
                    if (peek() != ")") throw IllegalArgumentException("Missing ')'")
                    consume()
                    v
                }
                else -> {
                    consume()
                    if (peek() != "(") throw IllegalArgumentException("Expected '(' after $tok")
                    consume()
                    val arg = parseExpression()
                    if (peek() != ")") throw IllegalArgumentException("Missing ')' after $tok")
                    consume()
                    when (tok) {
                        "sin" -> sin(toRadians(arg, mode))
                        "cos" -> cos(toRadians(arg, mode))
                        "tan" -> tan(toRadians(arg, mode))
                        "asin" -> fromRadians(asin(arg), mode)
                        "acos" -> fromRadians(acos(arg), mode)
                        "atan" -> fromRadians(atan(arg), mode)
                        "log" -> log10(arg)
                        "ln" -> ln(arg)
                        "sqrt" -> sqrt(arg)
                        "cbrt" -> cbrt(arg)
                        "abs" -> abs(arg)
                        else -> throw IllegalArgumentException("Unknown function '$tok'")
                    }
                }
            }
        }
    }
}
