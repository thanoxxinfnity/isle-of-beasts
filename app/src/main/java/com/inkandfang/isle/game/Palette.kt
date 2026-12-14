package com.inkandfang.isle.game

// Palette: everything is drawn like an oil painting: warm parchment sea,
// layered brush-stroke islands, lantern-lit monsters.
object Palette {
    val parchment = 0xFFF2E8D5
    val seaDeep = 0xFF2E4A4F
    val seaMid = 0xFF3F6267
    val seaLight = 0xFF5D8586
    val shore = 0xFFD9C69B
    val sand = 0xFFE3D3A8
    val grass = 0xFF6E7F43
    val grassDark = 0xFF4F5F31
    val moss = 0xFF8A9A55
    val rock = 0xFF6B6257
    val rockDark = 0xFF4A433B
    val trunk = 0xFF5E4630
    val leaves = 0xFF3E5C43
    val ink = 0xFF1E1A17
    val ember = 0xFFE07A3F
    val emberDeep = 0xFFB4472B
    val gold = 0xFFE8C468
    val blood = 0xFF8E2F2F
    val bloodDark = 0xFF5C1F1F
    val bone = 0xFFEFE6D0
    val mist = 0x33F2E8D5
    val hpBack = 0xFF2A2420
    val hpFill = 0xFFB4472B
    val stamina = 0xFF7A8F4E
    val playerCoat = 0xFF33424C
    val playerHat = 0xFF2A2420
    val lantern = 0xFFFFD98A
}

// Deterministic hash noise so brush texture is stable across frames.
fun noise2(x: Int, y: Int, seed: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1442695041
    h = (h xor (h shr 13)) * 1274126177
    h = h xor (h shr 16)
    return ((h and 0xFFFF).toFloat() / 65535f)
}
