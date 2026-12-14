package com.inkandfang.isle.game

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class GamePhase { TITLE, PLAYING, DEAD, VICTORY }

data class Wave(val number: Int, val total: Int, val spawned: Int, val nextSpawnIn: Float)

data class WorldState(
    val phase: GamePhase = GamePhase.TITLE,
    val player: PlayerState = PlayerState(),
    val beasts: List<Beast> = emptyList(),
    val pickups: List<Pickup> = emptyList(),
    val particles: List<Particle> = emptyList(),
    val splats: List<Splat> = emptyList(),
    val swing: Swing? = null,
    val wave: Wave = Wave(1, 4, 0, 1f),
    val nextId: Int = 1,
    val time: Float = 0f,
    val shake: Float = 0f,
    val killBanner: String? = null,
    val killBannerTimer: Float = 0f,
    val rngSeed: Int = 1234
)

class GameEngine {
    var state = WorldState()
        private set

    private var rng = Random(state.rngSeed)
    private val W = WorldMap.W
    private val H = WorldMap.H

    fun start() {
        rng = Random(state.rngSeed)
        state = WorldState(
            phase = GamePhase.PLAYING,
            player = PlayerState(),
            wave = Wave(1, 4 + 2 * 1, 0, 0.5f)
        )
    }

    fun movePlayer(dx: Float, dy: Float, dt: Float) {
        if (state.phase != GamePhase.PLAYING) return
        val p = state.player
        if (!p.alive) return
        val move = Vec(dx, dy)
        val len = move.length()
        if (len < 0.05f) {
            state = state.copy(player = p.copy(isMoving = false))
            return
        }
        val dir = move.normalized()
        val speed = 190f
        val step = dir * (speed * dt)
        var np = p.pos
        if (!WorldMap.isBlocked(np + Vec(step.x, 0f), 16f)) np = np + Vec(step.x, 0f)
        if (!WorldMap.isBlocked(np + Vec(0f, step.y), 16f)) np = np + Vec(0f, step.y)
        np = WorldMap.clampToIsland(np, 18f)
        val facing = atan2(dy, dx)
        state = state.copy(player = p.copy(
            pos = np, facing = facing, isMoving = true,
            walkPhase = p.walkPhase + dt * 9f
        ))
    }

    fun attack() {
        if (state.phase != GamePhase.PLAYING) return
        val p = state.player
        if (!p.alive || !p.canSwing()) return
        val (np, swing) = Combat.startSwing(p)
        state = state.copy(player = np, swing = swing)
    }

    fun update(dtRaw: Float) {
        if (state.phase != GamePhase.PLAYING) return
        val dt = dtRaw.coerceAtMost(0.05f)
        var p = state.player
        var beasts = state.beasts
        var pickups = state.pickups
        var particles = state.particles
        var splats = state.splats
        var swing = state.swing
        var wave = state.wave
        var shake = (state.shake - dt * 3f).coerceAtLeast(0f)
        var banner = state.killBanner
        var bannerT = (state.killBannerTimer - dt).coerceAtLeast(0f)
        if (bannerT <= 0f) banner = null

        // --- player timers ---
        p = p.copy(
            swingCooldown = (p.swingCooldown - dt).coerceAtLeast(0f),
            swingTimer = (p.swingTimer - dt).coerceAtLeast(0f),
            invuln = (p.invuln - dt).coerceAtLeast(0f),
            hurtFlash = (p.hurtFlash - dt).coerceAtLeast(0f),
            regenDelay = (p.regenDelay - dt).coerceAtLeast(0f)
        )
        if (p.regenDelay <= 0f) {
            p = p.copy(
                stamina = (p.stamina + dt * 26f).coerceAtMost(p.maxStamina),
                hp = (p.hp + dt * 1.2f).coerceAtMost(p.maxHp.toFloat()).toInt()
            )
        }

        // --- swing resolution ---
        if (swing != null) {
            val ns = swing.copy(t = swing.t + dt)
            val hits = Combat.hitTest(ns, beasts)
            for (h in hits) ns.hitIds.add(h.id)
            // apply damage with combo falloff on multi-hits
            var hitMult = 1f
            for (h in hits) {
                val dmg = (ns.damage * hitMult).toInt().coerceAtLeast(1)
                hitMult = (hitMult - 0.25f).coerceAtLeast(0.5f)
                val idx = beasts.indexOfFirst { it.id == h.id }
                if (idx < 0) continue
                val b = beasts[idx]
                val nb = b.copy(hp = (b.hp - dmg).coerceAtLeast(0), hitFlash = 0.2f)
                beasts = beasts.toMutableList().also { it[idx] = nb }
                for (i in 0 until 7) {
                    val a = rng.nextFloat() * 6.2832f
                    val sp = 60f + rng.nextFloat() * 160f
                    particles = particles + Particle(
                        h.pos, Vec(cos(a) * sp, sin(a) * sp),
                        0.35f + rng.nextFloat() * 0.3f, 0.65f,
                        if (b.enraged) Palette.ember else Palette.blood, 3f + rng.nextFloat() * 3f
                    )
                }
                splats = (splats + Splat(h.pos + Vec(rng.nextFloat() * 14f - 7f, rng.nextFloat() * 14f - 7f),
                    Palette.blood, 10f + rng.nextFloat() * 12f, rng.nextInt())).takeLast(40)
            }
            if (ns.done()) swing = null else swing = ns
        }

        // --- beasts ---
        val pAlive = p.hp > 0
        val newBeasts = mutableListOf<Beast>()
        for (b in beasts) {
            if (!b.alive) continue
            var nb = b.copy(
                hitFlash = (b.hitFlash - dt).coerceAtLeast(0f),
                cooldown = (b.cooldown - dt).coerceAtLeast(0f),
                attackWindup = (b.attackWindup - dt).coerceAtLeast(0f)
            )
            if (nb.attackWindup <= 0f && nb.cooldown <= 0f) {
                val d = nb.pos.dist(p.pos)
                val aggro = 430f
                if (pAlive && d < aggro) {
                    nb = nb.copy(facing = atan2(p.pos.y - nb.pos.y, p.pos.x - nb.pos.x))
                    if (d < nb.kind.reach + 20f) {
                        // strike player
                        nb = nb.copy(attackWindup = 0.45f, cooldown = 1.25f)
                        if (p.invuln <= 0f) {
                            val dmg = nb.kind.damage
                            p = p.copy(hp = (p.hp - dmg).coerceAtLeast(0),
                                invuln = 0.8f, hurtFlash = 0.4f, regenDelay = 2.2f)
                            shake = 1f
                            for (i in 0 until 8) {
                                val a = rng.nextFloat() * 6.2832f
                                particles = particles + Particle(
                                    p.pos, Vec(cos(a) * 140f, sin(a) * 140f), 0.4f, 0.4f,
                                    Palette.blood, 3f)
                            }
                        }
                    } else {
                        val dir = (p.pos - nb.pos).normalized()
                        val step = dir * (nb.kind.speed * dt)
                        var np = nb.pos
                        if (!WorldMap.isBlocked(np + Vec(step.x, 0f), nb.radius * 0.6f)) np = np + Vec(step.x, 0f)
                        if (!WorldMap.isBlocked(np + Vec(0f, step.y), nb.radius * 0.6f)) np = np + Vec(0f, step.y)
                        np = WorldMap.clampToIsland(np, nb.radius)
                        nb = nb.copy(pos = np, walk = nb.walk + dt * 7f)
                    }
                }
            }
            // enrage below 35%
            if (!nb.enraged && nb.hp < nb.kind.maxHp * 0.35f) {
                nb = nb.copy(enraged = true, cooldown = 0.4f)
                banner = "${nb.kind.displayName} is enraged!"
                bannerT = 1.6f
            }
            // player body collision push-out
            if (pAlive && nb.pos.dist(p.pos) < nb.radius + 12f) {
                val push = (nb.pos - p.pos).normalized() * (nb.radius + 12f - nb.pos.dist(p.pos))
                nb = nb.copy(pos = WorldMap.clampToIsland(nb.pos + push, nb.radius))
            }
            if (nb.alive) newBeasts.add(nb) else {
                // death drops
                val gold = nb.kind.gold.random(rng)
                pickups = pickups + Pickup(nb.pos + Vec(6f, 4f), PickupKind.GOLD, gold)
                val pot = nb.kind.potion.random(rng)
                if (pot > 0) pickups = pickups + Pickup(nb.pos + Vec(-10f, -6f), PickupKind.POTION, pot * 25)
                p = p.copy(score = p.score + nb.kind.score, kills = p.kills + 1)
                banner = "${nb.kind.displayName} slain"
                bannerT = 1.2f
                splats = (splats + Splat(nb.pos, Palette.bloodDark, nb.radius * 1.4f, rng.nextInt())).takeLast(40)
            }
        }

        // --- pickups ---
        val kept = mutableListOf<Pickup>()
        for (pk in pickups) {
            var npk = pk.copy(bob = pk.bob + dt)
            if (pAlive && npk.pos.dist(p.pos) < 30f) {
                when (npk.kind) {
                    PickupKind.GOLD -> p = p.copy(score = p.score + npk.value)
                    PickupKind.POTION -> p = p.copy(hp = (p.hp + npk.value).coerceAtMost(p.maxHp))
                }
                for (i in 0 until 5) {
                    particles = particles + Particle(npk.pos, Vec(0f, -80f - rng.nextFloat() * 60f),
                        0.5f, 0.5f, if (npk.kind == PickupKind.GOLD) Palette.gold else Palette.ember, 3f)
                }
            } else kept.add(npk)
        }
        pickups = kept

        // --- particles / splats ---
        particles = particles.map {
            it.copy(pos = it.pos + it.vel * dt,
                vel = if (it.gravity) it.vel.copy(y = it.vel.y + 300f * dt) else it.vel * 0.94f,
                life = it.life - dt)
        }.filter { it.life > 0f }.takeLast(260)
        splats = splats.map { it.copy(alpha = it.alpha - dt * 0.05f) }.filter { it.alpha > 0f }

        // --- waves ---
        if (newBeasts.isEmpty() || wave.spawned < wave.total) {
            val spawnIn = wave.nextSpawnIn - dt
            if (wave.spawned < wave.total && spawnIn <= 0f) {
                val types = when (wave.number) {
                    1 -> listOf(BeastKind.CRAWLER, BeastKind.CRAWLER, BeastKind.BRISTLEBOAR)
                    2 -> listOf(BeastKind.CRAWLER, BeastKind.BRISTLEBOAR, BeastKind.SHRIEKER)
                    3 -> listOf(BeastKind.BRISTLEBOAR, BeastKind.SHRIEKER, BeastKind.BRUTE)
                    else -> listOf(BeastKind.SHRIEKER, BeastKind.BRUTE, BeastKind.WYRM)
                }
                val kind = types[rng.nextInt(types.size)]
                // spawn on ring 420..650 around player, on land
                var pos = WorldMap.center
                var tries = 0
                while (tries < 24) {
                    val a = rng.nextFloat() * 6.2832f
                    val r = 420f + rng.nextFloat() * 230f
                    val cand = Vec(p.pos.x + cos(a) * r, p.pos.y + sin(a) * r)
                    if (WorldMap.onIsland(cand) && !WorldMap.isBlocked(cand, 30f) && cand.dist(p.pos) > 300f) {
                        pos = cand; break
                    }
                    tries++
                }
                newBeasts.add(Beast(state.nextId + wave.spawned, kind, pos, seed = rng.nextInt()))
                wave = wave.copy(spawned = wave.spawned + 1, nextSpawnIn = 0.7f + rng.nextFloat() * 0.8f)
            } else if (wave.spawned >= wave.total && newBeasts.isEmpty()) {
                // next wave
                val n = wave.number + 1
                wave = Wave(n, 4 + n * 2, 0, 2.2f)
                banner = "Wave $n"
                bannerT = 1.8f
                if (n % 2 == 0) {
                    // reward: upgrade weapon
                    val w = WeaponTier.entries.getOrElse(
                        WeaponTier.entries.indexOf(p.weapon) + 1) { WeaponTier.EMBER_AXE }
                    p = p.copy(weapon = w, hp = (p.hp + 25).coerceAtMost(p.maxHp))
                    banner = "Wave $n: ${w.displayName} found!"
                    bannerT = 2.2f
                }
            } else {
                wave = wave.copy(nextSpawnIn = spawnIn)
            }
        }

        val phase = if (!p.alive) GamePhase.DEAD else state.phase
        state = state.copy(
            phase = phase,
            player = p,
            beasts = newBeasts,
            pickups = pickups,
            particles = particles,
            splats = splats,
            swing = swing,
            wave = wave,
            time = state.time + dt,
            shake = shake,
            killBanner = banner,
            killBannerTimer = bannerT,
            nextId = state.nextId + wave.spawned
        )
    }
}
