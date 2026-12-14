package com.inkandfang.isle.game

// Palette: everything is drawn like an oil painting: warm parchment sea,
// layered brush-stroke islands, lantern-lit monsters.
object Palette {
    val parchment = 0xFFF2E8D5.toInt()
    val seaDeep = 0xFF2E4A4F.toInt()
    val seaMid = 0xFF3F6267.toInt()
    val seaLight = 0xFF5D8586.toInt()
    val shore = 0xFFD9C69B.toInt()
    val sand = 0xFFE3D3A8.toInt()
    val grass = 0xFF6E7F43.toInt()
    val grassDark = 0xFF4F5F31.toInt()
    val moss = 0xFF8A9A55.toInt()
    val rock = 0xFF6B6257.toInt()
    val rockDark = 0xFF4A433B.toInt()
    val trunk = 0xFF5E4630.toInt()
    val leaves = 0xFF3E5C43.toInt()
    val ink = 0xFF1E1A17.toInt()
    val ember = 0xFFE07A3F.toInt()
    val emberDeep = 0xFFB4472B.toInt()
    val gold = 0xFFE8C468.toInt()
    val blood = 0xFF8E2F2F.toInt()
    val bloodDark = 0xFF5C1F1F.toInt()
    val bone = 0xFFEFE6D0.toInt()
    val mist = 0x33F2E8D5.toInt()
    val hpBack = 0xFF2A2420.toInt()
    val hpFill = 0xFFB4472B.toInt()
    val stamina = 0xFF7A8F4E.toInt()
    val playerCoat = 0xFF33424C.toInt()
    val playerHat = 0xFF2A2420.toInt()
    val lantern = 0xFFFFD98A.toInt()
}

// Deterministic hash noise so brush texture is stable across frames.
fun noise2(x: Int, y: Int, seed: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1442695041
    h = (h xor (h shr 13)) * 1274126177
    h = h xor (h shr 16)
    return ((h and 0xFFFF).toFloat() / 65535f)
}
