package com.loomy.yiqu.game.battleship

import kotlin.random.Random

/** 海战棋（Battleship）规则。10×10 海域，每方 5 艘舰船：航母5、战列舰4、巡洋舰3、潜艇3、驱逐舰2。 */
object BsRules {
    const val SIZE = 10
    const val N = 100
    val SHIP_SIZES = intArrayOf(5, 4, 3, 3, 2)
    val SHIP_NAMES = arrayOf("航母", "战列舰", "巡洋舰", "潜艇", "驱逐舰")

    // 格子状态
    const val UNKNOWN = 0
    const val MISS = 1
    const val HIT = 2
    const val SUNK = 3
}

class Ship(val size: Int, val name: String, val cells: IntArray) {
    var hits = 0
    val sunk: Boolean get() = hits >= size
}

class BattleFleet(val ships: List<Ship>) {
    /** 每格所属舰船编号（-1 为空） */
    val at = IntArray(BsRules.N) { -1 }
    init {
        ships.forEachIndexed { i, s -> for (c in s.cells) at[c] = i }
    }
    val allSunk: Boolean get() = ships.all { it.sunk }
}

/** 一次射击的结果：code 1 未命中、2 命中、3 击沉，0 表示无效（已打过/已结束）。 */
class ShotResult(val code: Int, val ship: Ship? = null)

/** 一局海战棋：双方随机布阵，轮流开火，先击沉对方全部舰船者胜。 */
class BattleshipGame(seed: Long = System.nanoTime()) {
    val rng = Random(seed)
    var playerFleet: BattleFleet = randomFleet()
        private set
    var enemyFleet: BattleFleet = randomFleet()
        private set

    /** 玩家射向敌方海域的记录（0 未知，1 未中，2 命中，3 已沉格） */
    val playerShots = IntArray(BsRules.N)

    /** 电脑射向我方海域的记录 */
    val enemyShots = IntArray(BsRules.N)

    var winner = -1
    var winReason = ""
    var playerShotCount = 0
    var enemyShotCount = 0

    fun randomFleet(): BattleFleet {
        val ships = ArrayList<Ship>()
        val used = BooleanArray(BsRules.N)
        for ((i, size) in BsRules.SHIP_SIZES.withIndex()) {
            while (true) {
                val horiz = rng.nextBoolean()
                val r0 = rng.nextInt(BsRules.SIZE)
                val c0 = rng.nextInt(BsRules.SIZE)
                val cells = IntArray(size)
                var ok = true
                for (k in 0 until size) {
                    val r = if (horiz) r0 else r0 + k
                    val c = if (horiz) c0 + k else c0
                    if (r !in 0 until BsRules.SIZE || c !in 0 until BsRules.SIZE) { ok = false; break }
                    val idx = r * BsRules.SIZE + c
                    if (used[idx]) { ok = false; break }
                    cells[k] = idx
                }
                if (ok) {
                    for (idx in cells) used[idx] = true
                    ships.add(Ship(size, BsRules.SHIP_NAMES[i], cells))
                    break
                }
            }
        }
        return BattleFleet(ships)
    }

    /** 重新随机布阵（仅在新开局/重开时调用；同时重置记录）。 */
    fun restart(rerollPlayerFleet: Boolean = true) {
        if (rerollPlayerFleet) playerFleet = randomFleet()
        enemyFleet = randomFleet()
        playerShots.fill(0)
        enemyShots.fill(0)
        winner = -1
        winReason = ""
        playerShotCount = 0
        enemyShotCount = 0
    }

    fun playerFire(cell: Int): ShotResult {
        if (winner != -1) return ShotResult(0)
        if (playerShots[cell] != 0) return ShotResult(0)
        playerShotCount++
        val si = enemyFleet.at[cell]
        if (si < 0) {
            playerShots[cell] = BsRules.MISS
            return ShotResult(BsRules.MISS)
        }
        val ship = enemyFleet.ships[si]
        ship.hits++
        playerShots[cell] = BsRules.HIT
        if (ship.sunk) {
            for (c in ship.cells) playerShots[c] = BsRules.SUNK
            if (enemyFleet.allSunk) {
                winner = 0
                winReason = "击沉敌方全部舰船"
            }
            return ShotResult(BsRules.SUNK, ship)
        }
        return ShotResult(BsRules.HIT, ship)
    }

    fun enemyFire(cell: Int): ShotResult {
        if (winner != -1) return ShotResult(0)
        if (enemyShots[cell] != 0) return ShotResult(0)
        enemyShotCount++
        val si = playerFleet.at[cell]
        if (si < 0) {
            enemyShots[cell] = BsRules.MISS
            return ShotResult(BsRules.MISS)
        }
        val ship = playerFleet.ships[si]
        ship.hits++
        enemyShots[cell] = BsRules.HIT
        if (ship.sunk) {
            for (c in ship.cells) enemyShots[c] = BsRules.SUNK
            if (playerFleet.allSunk) {
                winner = 1
                winReason = "我方舰船全部被击沉"
            }
            return ShotResult(BsRules.SUNK, ship)
        }
        return ShotResult(BsRules.HIT, ship)
    }
}

/**
 * 海战棋电脑：按已知信息（未中格、命中未沉的格、已沉舰船）推断目标。
 * 等级 1..5：入门随机；初级 命中后打邻格 + 棋盘格；中级起用“概率密度法”：
 * 枚举剩余舰船的所有合法摆放，统计每格被覆盖的次数，优先打概率最高的格子。
 */
class BattleshipAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    /** 选择要射击的格子；无格可选返回 -1。grid 为电脑视角的 10×10 视图。 */
    fun chooseTarget(grid: IntArray, remainingSizes: List<Int>): Int {
        val unknown = ArrayList<Int>()
        val pending = ArrayList<Int>()
        for (i in 0 until BsRules.N) {
            when (grid[i]) {
                BsRules.UNKNOWN -> unknown.add(i)
                BsRules.HIT -> pending.add(i)
            }
        }
        if (unknown.isEmpty()) return -1

        if (level == 1) {
            if (pending.isNotEmpty() && rng.nextDouble() < 0.45) {
                val cand = neighborCandidates(grid, pending)
                if (cand.isNotEmpty()) return cand[rng.nextInt(cand.size)]
            }
            // 偶尔也会直接打邻格
            return unknown[rng.nextInt(unknown.size)]
        }

        if (level == 2) {
            if (pending.isNotEmpty()) {
                val cand = neighborCandidates(grid, pending)
                if (cand.isNotEmpty()) return cand[rng.nextInt(cand.size)]
            }
            val parity = unknown.filter { ((it / 10) + (it % 10)) % 2 == 0 }
            val pool = if (parity.isNotEmpty()) parity else unknown
            return pool[rng.nextInt(pool.size)]
        }

        // 密度法（等级 3~5）
        val score = IntArray(BsRules.N)
        val hasPending = pending.isNotEmpty()
        for (size in remainingSizes) {
            for (r in 0..9) for (c in 0..9) for (orient in 0..1) {
                var ok = true
                var coversPending = false
                val cells = IntArray(size)
                for (k in 0 until size) {
                    val rr = r + (if (orient == 1) k else 0)
                    val cc = c + (if (orient == 0) k else 0)
                    if (rr !in 0..9 || cc !in 0..9) { ok = false; break }
                    val idx = rr * 10 + cc
                    val g = grid[idx]
                    if (g == BsRules.MISS || g == BsRules.SUNK) { ok = false; break }
                    if (g == BsRules.HIT) coversPending = true
                    cells[k] = idx
                }
                if (!ok) continue
                if (hasPending && !coversPending) continue
                for (k in 0 until size) {
                    val idx = cells[k]
                    if (grid[idx] == BsRules.UNKNOWN) score[idx]++
                }
            }
        }
        val scored = unknown.filter { score[it] > 0 }.sortedByDescending { score[it] }
        if (scored.isEmpty()) return unknown[rng.nextInt(unknown.size)]
        if (level == 3) {
            // 一定的随机性：在最高分附近随机挑
            val top = score[scored[0]]
            val pool = scored.filter { score[it] >= top - 2 }
            return pool[rng.nextInt(pool.size)]
        }
        val best = score[scored[0]]
        val pool = scored.filter { score[it] == best }
        return pool[rng.nextInt(pool.size)]
    }

    private fun neighborCandidates(grid: IntArray, pending: List<Int>): ArrayList<Int> {
        val out = ArrayList<Int>()
        // 若有两个以上共线的命中格，优先沿该线延长两端
        for (a in pending) {
            for (b in pending) {
                if (a == b) continue
                val ar = a / 10; val ac = a % 10
                val br = b / 10; val bc = b % 10
                val dr = br - ar; val dc = bc - ac
                if (dr == 0 || dc == 0) {
                    val sr = Integer.signum(dr); val sc = Integer.signum(dc)
                    // 找该方向上最远端的命中格，再往前一格
                    var cr = ar; var cc = ac
                    while (cr + sr in 0..9 && cc + sc in 0..9 && grid[(cr + sr) * 10 + cc + sc] == BsRules.HIT) { cr += sr; cc += sc }
                    val nr = cr + sr; val nc = cc + sc
                    if (nr in 0..9 && nc in 0..9) {
                        val idx = nr * 10 + nc
                        if (grid[idx] == BsRules.UNKNOWN && !out.contains(idx)) out.add(idx)
                    }
                }
            }
        }
        // 普通四邻
        for (p in pending) {
            val r = p / 10; val c = p % 10
            for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                val nr = r + dr; val nc = c + dc
                if (nr in 0..9 && nc in 0..9) {
                    val idx = nr * 10 + nc
                    if (grid[idx] == BsRules.UNKNOWN && !out.contains(idx)) out.add(idx)
                }
            }
        }
        return out
    }
}