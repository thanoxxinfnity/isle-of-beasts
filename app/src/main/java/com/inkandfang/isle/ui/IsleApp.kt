package com.inkandfang.isle.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.inkandfang.isle.game.Beast
import com.inkandfang.isle.game.BeastKind
import com.inkandfang.isle.game.GameEngine
import com.inkandfang.isle.game.GamePhase
import com.inkandfang.isle.game.Palette
import com.inkandfang.isle.game.Particle
import com.inkandfang.isle.game.Pickup
import com.inkandfang.isle.game.PickupKind
import com.inkandfang.isle.game.PlayerState
import com.inkandfang.isle.game.Splat
import com.inkandfang.isle.game.Swing
import com.inkandfang.isle.game.Vec
import com.inkandfang.isle.game.WorldMap
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

// Joystick input, mutated by pointer handlers, read by the game loop.
class Joystick {
    var dx = 0f
    var dy = 0f
}

private fun withAlpha(color: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
    return (color and 0x00FFFFFF.toInt()) or (a shl 24)
}

@Composable
fun IsleApp() {
    val engine = remember { GameEngine() }
    val joystick = remember { Joystick() }
    val tm = rememberTextMeasurer()

    // Game loop: fixed-ish timestep, drives engine and reads the joystick.
    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        while (true) {
            val now = System.nanoTime()
            val dt = min((now - last) / 1_000_000_000f, 0.05f)
            last = now
            engine.movePlayer(joystick.dx, joystick.dy, dt)
            engine.update(dt)
            delay(16L)
        }
    }

    Box(Modifier.fillMaxSize().background(Color(Palette.parchment))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (offset.x > size.width * 0.55f) engine.attack()
                        },
                        onDrag = { change, _ ->
                            val w = size.width
                            val h = size.height
                            if (change.position.x < w * 0.55f) {
                                val cx = w * 0.22f
                                val cy = h * 0.78f
                                val jx = change.position.x - cx
                                val jy = change.position.y - cy
                                val len = sqrt(jx * jx + jy * jy)
                                val maxR = h * 0.12f
                                if (len > 4f) {
                                    val clamp = if (len > maxR) maxR / len else 1f
                                    joystick.dx = jx * clamp / maxR
                                    joystick.dy = jy * clamp / maxR
                                }
                            } else {
                                engine.attack()
                            }
                        },
                        onDragEnd = { joystick.dx = 0f; joystick.dy = 0f },
                        onDragCancel = { joystick.dx = 0f; joystick.dy = 0f }
                    )
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                            val phase = engine.state.phase
                            if (phase != GamePhase.PLAYING) engine.start()
                        }
                    }
                }
        ) {
            val s = engine.state
            val w = size.width
            val h = size.height

            when (s.phase) {
                GamePhase.TITLE, GamePhase.VICTORY -> drawOverlayScreen(
                    if (s.phase == GamePhase.TITLE) "ISLE OF BEASTS" else "ISLAND CLEARED",
                    w, h, if (s.phase == GamePhase.TITLE) "Tap to begin the hunt" else "Tap to hunt again",
                    tm
                )
                GamePhase.DEAD -> {
                    drawWorld(s, w, h)
                    drawOverlayScreen("THE HUNT ENDS", w, h,
                        "Wave ${s.wave.number}  |  ${s.player.kills} slain  |  Score ${s.player.score}  |  Tap to rise again",
                        tm
                    )
                }
                GamePhase.PLAYING -> {
                    drawWorld(s, w, h)
                    drawHUD(s, w, h, tm)
                    drawJoystick(w, h)
                    drawAttackButton(w, h)
                    drawKillBanner(s, w, h, tm)
                }
            }
        }
    }
}

// ─── WORLD ────────────────────────────────────────────────────────────────────

fun DrawScope.drawWorld(s: com.inkandfang.isle.game.WorldState, w: Float, h: Float) {
    val camX = (s.player.pos.x - w / 2f).coerceIn(0f, WorldMap.W - w)
    val camY = (s.player.pos.y - h / 2f).coerceIn(0f, WorldMap.H - h)
    val shakeX = (Math.random().toFloat() - 0.5f) * s.shake * 10f
    val shakeY = (Math.random().toFloat() - 0.5f) * s.shake * 10f
    val sx = -camX + shakeX
    val sy = -camY + shakeY

    drawSea(sx, sy, w, h)
    drawIsland(sx, sy)
    drawSplats(s.splats, sx, sy)
    drawPickups(s.pickups, s.time, sx, sy)
    drawBeasts(s.beasts, sx, sy)
    drawSwing(s.swing, sx, sy)
    drawParticles(s.particles, sx, sy)
    drawPlayer(s.player, sx, sy)
}

fun DrawScope.drawSea(sx: Float, sy: Float, w: Float, h: Float) {
    drawRect(Color(Palette.seaDeep), topLeft = Offset.Zero, size = Size(w, h))
    // Brush-stroke waves, drifting with the camera.
    val cells = 24f
    var y = -40f
    var row = 0
    while (y < h + 40f) {
        var x = -40f
        var col = 0
        while (x < w + 40f) {
            val n = com.inkandfang.isle.game.noise2(
                (col + (sx / cells).toInt()), (row + (sy / cells).toInt())
            )
            val col2 = if (n > 0.6f) Palette.seaLight else Palette.seaMid
            rotate(0f, Offset(x, y)) {
                drawOval(
                    Color(withAlpha(col2, 0.35f)),
                    topLeft = Offset(x, y),
                    size = Size(70f + n * 40f, 10f + n * 6f),
                    style = Fill
                )
            }
            x += 90f
            col++
        }
        y += 34f
        row++
    }
}

fun DrawScope.drawIsland(sx: Float, sy: Float) {
    val pts = WorldMap.outline

    // Sandy shore: outline expanded outward.
    val shorePath = Path()
    pts.forEachIndexed { i, v ->
        val mid = Vec(WorldMap.center.x, WorldMap.center.y)
        val out = (v - mid).normalized() * 34f
        val p = v + out
        if (i == 0) shorePath.moveTo(sx + p.x, sy + p.y) else shorePath.lineTo(sx + p.x, sy + p.y)
    }
    shorePath.close()
    drawPath(shorePath, Color(Palette.shore), style = Fill)

    // Land base.
    val landPath = Path()
    pts.forEachIndexed { i, v ->
        if (i == 0) landPath.moveTo(sx + v.x, sy + v.y) else landPath.lineTo(sx + v.x, sy + v.y)
    }
    landPath.close()
    drawPath(landPath, Color(Palette.sand), style = Fill)

    // Painted elevation rings, shrinking toward the island centre.
    val rings = listOf(
        Triple(0.93f, Palette.grass, 0.55f),
        Triple(0.84f, Palette.moss, 0.5f),
        Triple(0.72f, Palette.grassDark, 0.45f),
        Triple(0.58f, Palette.leaves, 0.4f)
    )
    for ((frac, col, alpha) in rings) {
        val path = Path()
        pts.forEachIndexed { i, v ->
            val p = Vec(
                WorldMap.center.x + (v.x - WorldMap.center.x) * frac,
                WorldMap.center.y + (v.y - WorldMap.center.y) * frac
            )
            if (i == 0) path.moveTo(sx + p.x, sy + p.y) else path.lineTo(sx + p.x, sy + p.y)
        }
        path.close()
        drawPath(path, Color(withAlpha(col, alpha)), style = Fill)
    }

    // Trees: trunk then layered canopy.
    for (t in WorldMap.trees) {
        val s = t.size
        drawCircle(Color(Palette.trunk), radius = 4f * s, center = Offset(sx + t.pos.x, sy + t.pos.y))
        drawCircle(Color(withAlpha(Palette.leaves, 0.9f)), radius = 16f * s,
            center = Offset(sx + t.pos.x, sy + t.pos.y - 4f * s))
        drawCircle(Color(withAlpha(Palette.grassDark, 0.7f)), radius = 10f * s,
            center = Offset(sx + t.pos.x - 4f * s, sy + t.pos.y - 8f * s))
        drawCircle(Color(withAlpha(Palette.grass, 0.6f)), radius = 7f * s,
            center = Offset(sx + t.pos.x + 4f * s, sy + t.pos.y - 10f * s))
    }

    // Rocks.
    for (r in WorldMap.rocks) {
        drawOval(Color(Palette.rock), topLeft = Offset(sx + r.pos.x - r.size, sy + r.pos.y - r.size * 0.6f),
            size = Size(r.size * 2f, r.size * 1.2f))
        drawOval(Color(withAlpha(Palette.rockDark, 0.8f)),
            topLeft = Offset(sx + r.pos.x - r.size * 0.5f, sy + r.pos.y - r.size * 0.2f),
            size = Size(r.size * 1.1f, r.size * 0.6f))
    }
}

fun DrawScope.drawSplats(splats: List<Splat>, sx: Float, sy: Float) {
    for (sp in splats) {
        drawOval(Color(withAlpha(sp.color, sp.alpha * 0.5f)),
            topLeft = Offset(sx + sp.pos.x - sp.size, sy + sp.pos.y - sp.size * 0.6f),
            size = Size(sp.size * 2f, sp.size * 1.2f))
    }
}

fun DrawScope.drawPickups(pickups: List<Pickup>, time: Float, sx: Float, sy: Float) {
    for (pk in pickups) {
        val bob = sin(time * 3.5f + pk.pos.x * 0.01f) * 4f
        val x = sx + pk.pos.x
        val y = sy + pk.pos.y + bob
        when (pk.kind) {
            PickupKind.GOLD -> {
                drawCircle(Color(Palette.gold), radius = 10f, center = Offset(x, y))
                drawCircle(Color(0xFFFFE7A8.toInt()), radius = 5f, center = Offset(x, y))
            }
            PickupKind.POTION -> {
                drawCircle(Color(Palette.ember), radius = 10f, center = Offset(x, y))
                drawCircle(Color(0xFFFFF3D6.toInt()), radius = 4f, center = Offset(x, y - 2f))
            }
        }
    }
}

// ─── BEASTS ──────────────────────────────────────────────────────────────────

fun DrawScope.drawBeasts(beasts: List<Beast>, sx: Float, sy: Float) {
    for (b in beasts.sortedBy { it.pos.y }) {
        if (!b.alive) continue
        val k = b.kind
        val r = b.radius
        val flash = b.hitFlash > 0f
        val px = sx + b.pos.x
        val py = sy + b.pos.y

        // Shadow.
        drawOval(Color(0x33000000.toInt()), topLeft = Offset(px - r, py + r * 0.6f),
            size = Size(r * 2f, r * 0.7f))

        when (k) {
            BeastKind.CRAWLER -> {
                val body = if (flash) Palette.ember else Palette.moss
                for (i in 3 downTo 0) {
                    val a = b.facing + (i - 1.5f) * 0.45f + sin(b.walk + i) * 0.18f
                    val d = r * (0.25f + i * 0.18f)
                    drawCircle(Color(withAlpha(body, 0.9f - i * 0.12f)),
                        radius = r * (0.55f - i * 0.07f),
                        center = Offset(px + cos(a) * d, py + sin(a) * d))
                }
                drawCircle(Color(if (flash) Palette.ember else Palette.grassDark),
                    radius = r * 0.55f, center = Offset(px, py))
                drawCircle(Color(Palette.blood), radius = 3.5f,
                    center = Offset(px + cos(b.facing) * r * 0.7f, py + sin(b.facing) * r * 0.7f))
            }
            BeastKind.BRISTLEBOAR -> {
                val body = if (flash) Palette.ember else Palette.sand
                rotate(b.facing * 57.3f, Offset(px, py)) {
                    drawOval(Color(withAlpha(body, 0.95f)),
                        topLeft = Offset(px - r * 1.2f, py - r * 0.75f),
                        size = Size(r * 2.4f, r * 1.5f))
                    // Bristles.
                    for (i in -3..3) {
                        drawLine(Color(Palette.trunk),
                            start = Offset(px + i * r * 0.3f, py - r * 0.6f),
                            end = Offset(px + i * r * 0.3f, py - r * 1.1f),
                            strokeWidth = 3f)
                    }
                    drawCircle(Color(Palette.trunk), radius = r * 0.35f,
                        center = Offset(px + r * 1.15f, py))
                    // Tusk.
                    drawArc(Color(Palette.bone), startAngle = 40f, sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(px + r * 1.0f, py + r * 0.1f),
                        size = Size(r * 0.5f, r * 0.5f),
                        style = Stroke(width = 2.5f))
                }
                if (b.enraged) {
                    drawCircle(Color(withAlpha(Palette.ember, 0.28f)), radius = r * 1.6f,
                        center = Offset(px, py))
                }
            }
            BeastKind.SHRIEKER -> {
                val body = if (flash) Palette.ember else Palette.rock
                val flap = sin(b.walk * 2f) * 0.4f + 0.6f
                rotate(b.facing * 57.3f, Offset(px, py)) {
                    drawOval(Color(withAlpha(body, 0.6f)),
                        topLeft = Offset(px - r * 1.8f, py - r * 0.4f - flap * r),
                        size = Size(r * 1.8f, r * 0.9f))
                    drawOval(Color(withAlpha(body, 0.6f)),
                        topLeft = Offset(px - r * 1.8f, py + r * 0.4f),
                        size = Size(r * 1.8f, r * 0.9f))
                    drawCircle(Color(body), radius = r * 0.8f, center = Offset(px, py))
                    drawCircle(Color(Palette.ember), radius = 3.5f,
                        center = Offset(px + r * 0.5f, py - r * 0.25f))
                    drawCircle(Color(Palette.ember), radius = 3.5f,
                        center = Offset(px + r * 0.5f, py + r * 0.25f))
                }
            }
            BeastKind.BRUTE -> {
                val body = if (flash) Palette.ember else Palette.bloodDark
                drawCircle(Color(withAlpha(body, 0.95f)), radius = r, center = Offset(px, py))
                drawCircle(Color(withAlpha(Palette.blood, 0.8f)), radius = r * 0.7f,
                    center = Offset(px, py))
                // Horns.
                drawArc(Color(Palette.bone), startAngle = 200f, sweepAngle = 140f, useCenter = true,
                    topLeft = Offset(px - r * 1.1f, py - r * 1.4f),
                    size = Size(r * 0.9f, r * 0.9f))
                drawArc(Color(Palette.bone), startAngle = 200f, sweepAngle = 140f, useCenter = true,
                    topLeft = Offset(px + r * 0.2f, py - r * 1.4f),
                    size = Size(r * 0.9f, r * 0.9f))
                drawCircle(Color(Palette.ember), radius = 4.5f,
                    center = Offset(px + cos(b.facing) * r * 0.5f - r * 0.25f,
                        py + sin(b.facing) * r * 0.5f - r * 0.2f))
                drawCircle(Color(Palette.ember), radius = 4.5f,
                    center = Offset(px + cos(b.facing) * r * 0.5f + r * 0.25f,
                        py + sin(b.facing) * r * 0.5f - r * 0.2f))
            }
            BeastKind.WYRM -> {
                val body = if (flash) Palette.ember else Palette.emberDeep
                // Segmented serpentine body.
                for (i in 5 downTo 0) {
                    val ang = b.facing + i * 0.32f
                    val wobble = sin(b.walk * 1.5f + i * 0.7f) * r * 0.25f
                    drawCircle(
                        Color(withAlpha(if (i % 2 == 0) body else Palette.ember, 0.95f - i * 0.1f)),
                        radius = r * (0.5f - i * 0.05f),
                        center = Offset(
                            px + cos(ang) * i * r * 0.35f + wobble * cos(ang + 1.57f),
                            py + sin(ang) * i * r * 0.35f + wobble * sin(ang + 1.57f)
                        )
                    )
                }
                // Wings.
                val flap = sin(b.walk * 2.2f) * 0.35f + 0.65f
                rotate(b.facing * 57.3f, Offset(px, py)) {
                    drawOval(Color(withAlpha(Palette.emberDeep, 0.55f)),
                        topLeft = Offset(px - r * 1.6f, py - r * 1.6f * flap),
                        size = Size(r * 2.0f, r * 1.1f * flap))
                    drawOval(Color(withAlpha(Palette.emberDeep, 0.55f)),
                        topLeft = Offset(px - r * 1.6f, py + r * 0.5f),
                        size = Size(r * 2.0f, r * 1.1f * flap))
                    // Head.
                    drawCircle(Color(body), radius = r * 0.55f,
                        center = Offset(px + r * 0.9f, py))
                    drawCircle(Color(Palette.ember), radius = 4.5f,
                        center = Offset(px + r * 1.1f, py - r * 0.2f))
                    drawCircle(Color(Palette.ember), radius = 4.5f,
                        center = Offset(px + r * 1.1f, py + r * 0.2f))
                }
                if (b.enraged) {
                    drawCircle(Color(withAlpha(Palette.ember, 0.2f)), radius = r * 2f,
                        center = Offset(px, py))
                    drawCircle(Color(withAlpha(Palette.ember, 0.12f)), radius = r * 2.6f,
                        center = Offset(px, py))
                }
            }
        }

        // HP bar above wounded beasts.
        if (b.hp < k.maxHp) {
            val bw = r * 2.4f
            drawRect(Color(Palette.hpBack), topLeft = Offset(px - bw / 2, py - r - 14f),
                size = Size(bw, 5f))
            drawRect(Color(Palette.hpFill), topLeft = Offset(px - bw / 2, py - r - 14f),
                size = Size(bw * b.hp / k.maxHp, 5f))
        }
    }
}

// ─── SWING, PARTICLES, PLAYER ────────────────────────────────────────────────

fun DrawScope.drawSwing(swing: Swing?, sx: Float, sy: Float) {
    if (swing == null) return
    val progress = (swing.t / swing.duration).coerceIn(0f, 1f)
    val arcDeg = Math.toDegrees(swing.arcRad.toDouble()).toFloat()
    val start = Math.toDegrees(swing.angle.toDouble()).toFloat() - arcDeg * progress / 2f
    val center = Offset(sx + swing.origin.x, sy + swing.origin.y)

    // Filled wedge.
    val wedge = Path()
    wedge.moveTo(center.x, center.y)
    wedge.arcTo(
        androidx.compose.ui.geometry.Rect(center, swing.reach),
        start, arcDeg * progress, false
    )
    wedge.close()
    drawPath(wedge, Color(withAlpha(Palette.lantern, 0.35f * (1f - progress) + 0.15f)), style = Fill)

    // Bright edge.
    drawArc(Color(withAlpha(Palette.lantern, 0.9f)),
        startAngle = start, sweepAngle = arcDeg * progress, useCenter = false,
        topLeft = Offset(center.x - swing.reach, center.y - swing.reach),
        size = Size(swing.reach * 2, swing.reach * 2),
        style = Stroke(width = 3f))
}

fun DrawScope.drawParticles(particles: List<Particle>, sx: Float, sy: Float) {
    for (p in particles) {
        val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
        drawCircle(Color(withAlpha(p.color, alpha)), radius = p.size * alpha,
            center = Offset(sx + p.pos.x, sy + p.pos.y))
    }
}

fun DrawScope.drawPlayer(p: PlayerState, sx: Float, sy: Float) {
    val px = sx + p.pos.x
    val py = sy + p.pos.y

    if (p.hurtFlash > 0f) {
        drawCircle(Color(withAlpha(Palette.blood, p.hurtFlash)), radius = 26f,
            center = Offset(px, py))
    }
    // Shadow.
    drawOval(Color(0x22000000.toInt()), topLeft = Offset(px - 14f, py + 12f), size = Size(28f, 9f))
    // Coat.
    val bob = if (p.isMoving) sin(p.walkPhase) * 2f else 0f
    drawCircle(Color(Palette.playerCoat), radius = 17f, center = Offset(px, py + bob))
    // Hat.
    drawCircle(Color(Palette.playerHat), radius = 12f, center = Offset(px, py - 9f + bob))
    drawOval(Color(Palette.playerHat), topLeft = Offset(px - 17f, py - 17f + bob),
        size = Size(34f, 10f))
    // Lantern in facing direction.
    val lx = px + cos(p.facing) * 24f
    val ly = py + sin(p.facing) * 24f + bob
    drawCircle(Color(withAlpha(Palette.lantern, 0.5f)), radius = 9f, center = Offset(lx, ly))
    drawCircle(Color(Palette.lantern), radius = 5f, center = Offset(lx, ly))
    drawCircle(Color(0xFFFFF3D6.toInt()), radius = 2.5f, center = Offset(lx, ly))

    // Weapon arc while swinging.
    if (p.swingTimer > 0f) {
        val progress = 1f - p.swingTimer / p.weapon.swingTime
        val arc = Math.toRadians(p.weapon.arcDeg.toDouble()).toFloat() * progress
        val start = Math.toDegrees(p.facing.toDouble()).toFloat() -
            Math.toDegrees(arc.toDouble()).toFloat() / 2f
        drawArc(Color(withAlpha(Palette.gold, 0.8f)),
            startAngle = start, sweepAngle = Math.toDegrees(arc.toDouble()).toFloat(),
            useCenter = false,
            topLeft = Offset(px - p.weapon.reach, py + bob - p.weapon.reach),
            size = Size(p.weapon.reach * 2, p.weapon.reach * 2),
            style = Stroke(width = 4f))
    }
}

// ─── HUD ─────────────────────────────────────────────────────────────────────

fun DrawScope.drawHUD(s: com.inkandfang.isle.game.WorldState, w: Float, h: Float, tm: TextMeasurer) {
    val p = s.player

    // HP + stamina bars.
    val barW = w * 0.2f
    val barH = h * 0.035f
    val bx = w * 0.03f
    val by = h * 0.05f
    drawRoundRect(Color(Palette.hpBack), topLeft = Offset(bx, by), size = Size(barW, barH),
        cornerRadius = CornerRadius(4f, 4f))
    drawRoundRect(Color(if (p.hp < p.maxHp / 4) 0xFFCC3333.toInt() else Palette.hpFill),
        topLeft = Offset(bx, by), size = Size(barW * p.hp / p.maxHp, barH),
        cornerRadius = CornerRadius(4f, 4f))
    val sy2 = by + barH + 4f
    drawRoundRect(Color(Palette.hpBack), topLeft = Offset(bx, sy2),
        size = Size(barW, barH * 0.55f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(Color(Palette.stamina), topLeft = Offset(bx, sy2),
        size = Size(barW * p.stamina / p.maxStamina, barH * 0.55f),
        cornerRadius = CornerRadius(3f, 3f))

    val small = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        color = Color(Palette.parchment))
    drawText(tm, "${p.hp}/${p.maxHp}", style = small,
        topLeft = Offset(bx + barW + 8f, by - 2f))

    // Wave + score plate (top right).
    val plateW = w * 0.3f
    val plateH = h * 0.12f
    val px = w - plateW - w * 0.03f
    val py = h * 0.04f
    drawRoundRect(Color(withAlpha(Palette.hpBack, 0.55f)), topLeft = Offset(px, py),
        size = Size(plateW, plateH), cornerRadius = CornerRadius(8f, 8f))
    drawCircle(Color(Palette.gold), radius = 7f, center = Offset(px + 16f, py + 18f))
    drawText(tm, "Wave ${s.wave.number}", style = small, topLeft = Offset(px + 32f, py + 8f))
    drawText(tm, "${p.kills} slain  ·  ${p.score} pts", style = small,
        topLeft = Offset(px + 12f, py + plateH - 22f))

    // Weapon name (bottom left of the attack button).
    val wpn = TextStyle(fontSize = 10.sp, color = Color(withAlpha(Palette.parchment, 0.85f)))
    drawText(tm, p.weapon.displayName, style = wpn,
        topLeft = Offset(w * 0.72f, h * 0.9f))

    // Weapon cooldown (bottom right).
    if (p.swingCooldown > 0f) {
        val cd = p.swingCooldown / (p.weapon.swingTime + 0.12f)
        val cw = w * 0.1f
        val ch = h * 0.03f
        drawRoundRect(Color(0x442A2420.toInt()), topLeft = Offset(w * 0.72f, h * 0.86f),
            size = Size(cw, ch), cornerRadius = CornerRadius(3f, 3f))
        drawRoundRect(Color(Palette.ember), topLeft = Offset(w * 0.72f, h * 0.86f),
            size = Size(cw * (1f - cd), ch), cornerRadius = CornerRadius(3f, 3f))
    }
}

fun DrawScope.drawKillBanner(s: com.inkandfang.isle.game.WorldState, w: Float, h: Float,
                            tm: TextMeasurer) {
    val banner = s.killBanner ?: return
    if (s.killBannerTimer <= 0f) return
    val alpha = s.killBannerTimer.coerceIn(0f, 1f)
    val style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold,
        color = Color(withAlpha(Palette.parchment, alpha)))
    val layout = tm.measure(banner, style)
    val bw = layout.size.width + 40f
    val bh = layout.size.height + 16f
    val bx = w / 2 - bw / 2
    val by = h * 0.3f
    drawRoundRect(Color(withAlpha(Palette.hpBack, 0.7f * alpha)), topLeft = Offset(bx, by),
        size = Size(bw, bh), cornerRadius = CornerRadius(6f, 6f))
    drawRoundRect(Color(withAlpha(Palette.gold, 0.8f * alpha)),
        topLeft = Offset(bx, by + bh - 3f), size = Size(bw, 3f),
        cornerRadius = CornerRadius(2f, 2f))
    drawText(tm, banner, style = style, topLeft = Offset(bx + 20f, by + 8f))
}

fun DrawScope.drawJoystick(w: Float, h: Float) {
    val jx = w * 0.22f
    val jy = h * 0.78f
    val jr = h * 0.1f
    drawCircle(Color(0x22F2E8D5.toInt()), radius = jr * 1.15f, center = Offset(jx, jy),
        style = Stroke(width = 2f))
    drawCircle(Color(0x22F2E8D5.toInt()), radius = jr * 0.5f, center = Offset(jx, jy))
}

fun DrawScope.drawAttackButton(w: Float, h: Float) {
    val bx = w * 0.83f
    val by = h * 0.76f
    val br = h * 0.085f
    drawCircle(Color(withAlpha(Palette.ember, 0.25f)), radius = br * 1.3f, center = Offset(bx, by))
    drawCircle(Color(Palette.ember), radius = br, center = Offset(bx, by))
    drawCircle(Color(Palette.lantern), radius = br * 0.55f, center = Offset(bx, by))
}

// ─── OVERLAY SCREENS ─────────────────────────────────────────────────────────

fun DrawScope.drawOverlayScreen(title: String, w: Float, h: Float, subtitle: String,
                                tm: TextMeasurer) {
    // Sea backdrop.
    drawRect(Color(Palette.seaMid), topLeft = Offset.Zero, size = Size(w, h))
    for (i in 0 until 14) {
        val n = com.inkandfang.isle.game.noise2(i, 7)
        drawOval(Color(withAlpha(Palette.seaLight, 0.3f)),
            topLeft = Offset(n * w, (i * 53f) % h),
            size = Size(90f + n * 60f, 12f))
    }
    // Island silhouette.
    val path = Path()
    WorldMap.outline.forEachIndexed { i, v ->
        val x = w * 0.15f + v.x / WorldMap.W * w * 0.7f
        val y = h * 0.12f + v.y / WorldMap.H * h * 0.65f
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, Color(withAlpha(Palette.grass, 0.8f)), style = Fill)

    // Parchment band.
    val bandY = h * 0.68f
    drawRect(Color(withAlpha(Palette.parchment, 0.92f)), topLeft = Offset(0f, bandY),
        size = Size(w, h * 0.32f))

    // Title.
    val titleStyle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold,
        color = Color(Palette.ink))
    val titleLayout = tm.measure(title, titleStyle)
    drawRoundRect(Color(Palette.hpBack), topLeft = Offset(w * 0.2f, bandY + h * 0.03f),
        size = Size(w * 0.6f, h * 0.09f), cornerRadius = CornerRadius(10f, 10f))
    drawText(tm, title, style = titleStyle,
        topLeft = Offset(w / 2 - titleLayout.size.width / 2, bandY + h * 0.045f))

    // Subtitle.
    val subStyle = TextStyle(fontSize = 14.sp, color = Color(withAlpha(Palette.ink, 0.75f)))
    val subLayout = tm.measure(subtitle, subStyle)
    drawText(tm, subtitle, style = subStyle,
        topLeft = Offset(w / 2 - subLayout.size.width / 2, bandY + h * 0.16f))

    // Small decorative beasts on the band.
    drawCircle(Color(Palette.ember), radius = h * 0.02f, center = Offset(w * 0.16f, bandY + h * 0.1f))
    drawCircle(Color(Palette.bloodDark), radius = h * 0.02f, center = Offset(w * 0.84f, bandY + h * 0.1f))
}