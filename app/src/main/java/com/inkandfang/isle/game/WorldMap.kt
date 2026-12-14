package com.inkandfang.isle.game

// The island: a hand-authored landmass with a sandy shore, painted
// elevation rings, forests, rocks and a central clearing.
object WorldMap {
    const val W = 3200f
    const val H = 1800f

    // Land polygon (irregular island outline), counter-clockwise-ish.
    val outline: List<Vec> = listOf(
        Vec(520f, 900f), Vec(420f, 760f), Vec(500f, 600f), Vec(720f, 470f),
        Vec(980f, 430f), Vec(1150f, 320f), Vec(1420f, 360f), Vec(1650f, 280f),
        Vec(1900f, 350f), Vec(2150f, 300f), Vec(2400f, 420f), Vec(2620f, 520f),
        Vec(2780f, 700f), Vec(2700f, 880f), Vec(2790f, 1050f), Vec(2680f, 1230f),
        Vec(2470f, 1330f), Vec(2240f, 1420f), Vec(1980f, 1380f), Vec(1760f, 1470f),
        Vec(1500f, 1430f), Vec(1250f, 1490f), Vec(1010f, 1400f), Vec(800f, 1300f),
        Vec(620f, 1150f), Vec(560f, 1000f)
    )

    fun pointInPolygon(p: Vec, poly: List<Vec>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val pi = poly[i]; val pj = poly[j]
            if ((pi.y > p.y) != (pj.y > p.y) &&
                p.x < (pj.x - pi.x) * (p.y - pi.y) / (pj.y - pi.y) + pi.x
            ) inside = !inside
            j = i
        }
        return inside
    }

    fun onIsland(p: Vec): Boolean = pointInPolygon(p, outline)

    // Forest clusters: (x, y, radius, count)
    data class Grove(val x: Float, val y: Float, val r: Float, val count: Int)

    val groves = listOf(
        Grove(760f, 900f, 170f, 14), Grove(1050f, 560f, 150f, 12),
        Grove(1500f, 1150f, 200f, 16), Grove(2050f, 600f, 180f, 14),
        Grove(2450f, 1000f, 160f, 12), Grove(1300f, 820f, 120f, 8),
        Grove(900f, 1200f, 140f, 10), Grove(2350f, 1250f, 130f, 10)
    )

    data class Tree(val pos: Vec, val size: Float, val seed: Int)

    val trees: List<Tree> = run {
        val out = mutableListOf<Tree>()
        var seed = 1
        for (g in groves) {
            repeat(g.count) {
                val a = noise2(seed, 1) * 6.2831f
                val d = kotlin.math.sqrt(noise2(seed, 2)) * g.r
                val p = Vec(g.x + kotlin.math.cos(a) * d, g.y + kotlin.math.sin(a) * d)
                if (onIsland(p) && p.dist(center) > 420f) {
                    out.add(Tree(p, 0.75f + noise2(seed, 3) * 0.6f, seed))
                }
                seed++
            }
        }
        out
    }

    data class Rock(val pos: Vec, val size: Float, val seed: Int)

    val rocks: List<Rock> = run {
        val out = mutableListOf<Rock>()
        var seed = 101
        repeat(70) {
            val p = Vec(600f + noise2(seed, 4) * 2100f, 380f + noise2(seed, 5) * 1000f)
            if (onIsland(p) && p.dist(center) > 260f) {
                out.add(Rock(p, 8f + noise2(seed, 6) * 16f, seed))
            }
            seed++
        }
        out
    }

    val center = Vec(1600f, 900f)

    // Player's starting position, south shore of the clearing.
    val spawn = Vec(1600f, 1080f)

    fun clampToIsland(p: Vec, radius: Float): Vec {
        var q = Vec(p.x.coerceIn(radius, W - radius), p.y.coerceIn(radius, H - radius))
        if (!onIsland(q)) {
            // slide back toward the island center until inside
            val toCenter = (center - q).normalized()
            var t = 0f
            while (!onIsland(q) && t < 1200f) {
                t += 8f
                q = q + toCenter * 8f
            }
        }
        return q
    }

    // Blocks circle-entity movement: land edge and large trees/rocks.
    fun isBlocked(p: Vec, radius: Float): Boolean {
        if (!onIsland(p)) return true
        for (t in trees) {
            if (p.dist(t.pos) < 14f * t.size + radius) return true
        }
        for (r in rocks) {
            if (p.dist(r.pos) < r.size * 0.8f + radius) return true
        }
        return false
    }
}
