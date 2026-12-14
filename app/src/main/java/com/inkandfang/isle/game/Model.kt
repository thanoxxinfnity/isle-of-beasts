package com.inkandfang.isle.game

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class WeaponTier(
    val displayName: String,
    val damage: Int,
    val reach: Float,
    val arcDeg: Float,
    val staminaCost: Int,
    val swingTime: Float
) {
    RUSTED_BLADE("Rusted Blade", 14, 62f, 70f, 10, 0.24f),
    HUNTER_SWORD("Hunter's Sword", 20, 70f, 80f, 12, 0.26f),
    IRON_CLEAVER("Iron Cleaver", 28, 78f, 95f, 16, 0.34f),
    EMBER_AXE("Ember Axe", 40, 86f, 110f, 22, 0.42f)
}

data class PlayerState(
    val pos: Vec = WorldMap.spawn,
    val facing: Float = -1.5708f,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val stamina: Float = 100f,
    val maxStamina: Float = 100f,
    val weapon: WeaponTier = WeaponTier.HUNTER_SWORD,
    val score: Int = 0,
    val kills: Int = 0,
    val swingTimer: Float = 0f,
    val swingCooldown: Float = 0f,
    val swingAngle: Float = 0f,
    val hurtFlash: Float = 0f,
    val invuln: Float = 0f,
    val regenDelay: Float = 0f,
    val walkPhase: Float = 0f,
    val isMoving: Boolean = false
) {
    val alive: Boolean get() = hp > 0
    fun canSwing() = swingCooldown <= 0f && stamina >= weapon.staminaCost
}

data class Swing(val origin: Vec, val angle: Float, val reach: Float, val arcRad: Float,
                 val damage: Int, val t: Float, val duration: Float, val hitIds: MutableSet<Int>) {
    fun done() = t >= duration
}

enum class BeastKind(
    val displayName: String, val maxHp: Int, val damage: Int, val reach: Float, val speed: Float,
    val radius: Float, val score: Int, val body: Int, val accent: Int, val eye: Int,
    val gold: IntRange, val potion: IntRange
) {
    CRAWLER("Mire Crawler", 45, 12, 46f, 96f, 17f, 30, Palette.moss, Palette.grassDark, Palette.blood, 2..6, 0..0),
    BRISTLEBOAR("Bristle Boar", 80, 20, 54f, 70f, 26f, 55, Palette.sand, Palette.trunk, Palette.blood, 4..9, 0..1),
    SHRIEKER("Shrieker", 60, 16, 44f, 118f, 15f, 40, Palette.rock, Palette.rockDark, Palette.ember, 3..7, 0..0),
    BRUTE("Blood Brute", 140, 28, 64f, 52f, 34f, 80, Palette.bloodDark, Palette.blood, Palette.ember, 6..14, 1..1),
    WYRM("Ember Wyrm", 220, 36, 72f, 40f, 42f, 130, 0xFF7A4A32.toInt(), Palette.emberDeep, Palette.ember, 12..25, 1..2)
}

data class Beast(
    val id: Int,
    val kind: BeastKind,
    val pos: Vec,
    val hp: Int = kind.maxHp,
    val facing: Float = 0f,
    val walk: Float = 0f,
    val hitFlash: Float = 0f,
    val attackWindup: Float = 0f,
    val cooldown: Float = 0f,
    val enraged: Boolean = false,
    val dead: Boolean = false,
    val fade: Float = 0f,
    val seed: Int = id * 7
) {
    val alive: Boolean get() = !dead && hp > 0
    val radius: Float get() = kind.radius
}

enum class PickupKind { GOLD, POTION }

data class Pickup(val pos: Vec, val kind: PickupKind, val value: Int, val bob: Float = 0f)

data class Particle(val pos: Vec, val vel: Vec, val life: Float, val maxLife: Float,
                    val color: Int, val size: Float, val gravity: Boolean = false)

data class Splat(val pos: Vec, val color: Int, val size: Float, val seed: Int, var alpha: Float = 1f)

// ---- pure game logic ----

object Combat {
    fun angleDiff(a: Float, b: Float): Float {
        var d = a - b
        while (d > Math.PI.toFloat()) d -= (2 * Math.PI).toFloat()
        while (d < -Math.PI.toFloat()) d += (2 * Math.PI).toFloat()
        return kotlin.math.abs(d)
    }

    fun startSwing(p: PlayerState): Pair<PlayerState, Swing> {
        val np = p.copy(
            swingTimer = p.weapon.swingTime,
            swingCooldown = p.weapon.swingTime + 0.12f,
            swingAngle = p.facing,
            stamina = (p.stamina - p.weapon.staminaCost).coerceAtLeast(0f),
            regenDelay = 0.9f
        )
        val s = Swing(p.pos, p.facing, p.weapon.reach,
            Math.toRadians(p.weapon.arcDeg.toDouble()).toFloat(),
            p.weapon.damage, 0f, p.weapon.swingTime, mutableSetOf())
        return np to s
    }

    fun hitTest(swing: Swing, beasts: List<Beast>): List<Beast> {
        val out = mutableListOf<Beast>()
        for (b in beasts) {
            if (!b.alive || swing.hitIds.contains(b.id)) continue
            val d = swing.origin.dist(b.pos)
            if (d > swing.reach + b.radius) continue
            val ang = atan2(b.pos.y - swing.origin.y, b.pos.x - swing.origin.x)
            if (angleDiff(ang, swing.angle) <= swing.arcRad / 2f + 0.25f) out.add(b)
        }
        return out
    }
}
