package com.inkandfang.isle.game

data class Vec(val x: Float, val y: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec(x * s, y * s)
    fun length() = kotlin.math.sqrt(x * x + y * y)
    fun normalized(): Vec {
        val l = length()
        return if (l < 0.0001f) Vec(0f, 0f) else Vec(x / l, y / l)
    }
    fun dist(o: Vec) = (this - o).length()
}
