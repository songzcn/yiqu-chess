package com.loomy.yiqu

import com.loomy.yiqu.game.battleship.BattleshipAI
import com.loomy.yiqu.game.battleship.BattleshipGame
import com.loomy.yiqu.game.battleship.BsRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BattleshipEngineTest {

    @Test
    fun randomFleetIsValid() {
        val g = BattleshipGame(seed = 1L)
        repeat(60) {
            val fleet = g.randomFleet()
            assertEquals(5, fleet.ships.size)
            val used = BooleanArray(100)
            for ((i, s) in fleet.ships.withIndex()) {
                assertEquals(BsRules.SHIP_SIZES[i], s.size)
                for (c in s.cells) {
                    assertTrue("cell in bounds", c in 0..99)
                    assertTrue("no overlap", !used[c])
                    used[c] = true
                }
                // 直线
                val r0 = s.cells[0] / 10; val c0 = s.cells[0] % 10
                val rowsSame = s.cells.all { it / 10 == r0 }
                val colsSame = s.cells.all { it % 10 == c0 }
                assertTrue(rowsSame || colsSame)
            }
        }
    }

    @Test
    fun fireHitSunkAndWin() {
        val g = BattleshipGame(seed = 7L)
        // 找出敌方一艘舰船（驱逐舰=2 或任意），把它全部击沉
        val ship = g.enemyFleet.ships[4] // 驱逐舰（size 2）
        val first = ship.cells[0]
        val r1 = g.playerFire(first)
        assertEquals(BsRules.HIT, r1.code)
        // 重复射击无效
        assertEquals(0, g.playerFire(first).code)
        val r2 = g.playerFire(ship.cells[1])
        assertEquals(BsRules.SUNK, r2.code)
        assertTrue(ship.sunk)
        assertEquals(BsRules.SUNK, g.playerShots[ship.cells[0]].let { if (it == 3) 3 else 0 })
        // 找一个海格（没有船）→ miss
        val empty = (0 until 100).first { g.enemyFleet.at[it] < 0 }
        assertEquals(BsRules.MISS, g.playerFire(empty).code)
        // 击沉其余所有舰船 → 玩家胜
        for (s in g.enemyFleet.ships) {
            if (!s.sunk) for (c in s.cells) g.playerFire(c)
        }
        assertEquals(0, g.winner)
    }

    @Test
    fun enemyFireMarksPlayerFleet() {
        val g = BattleshipGame(seed = 9L)
        val ship = g.playerFleet.ships[0]
        val res = g.enemyFire(ship.cells[0])
        assertEquals(BsRules.HIT, res.code)
        for (c in ship.cells.drop(1)) g.enemyFire(c)
        assertEquals(BsRules.SUNK, g.enemyShots[ship.cells[0]])
        assertTrue(ship.sunk)
    }

    @Test
    fun aiTargetsNeighborsAndLine() {
        val ai = BattleshipAI(4, seed = 3L)
        // 单个命中格 (4,4) → 应选其上下左右之一
        val grid = IntArray(100)
        grid[44] = BsRules.HIT
        val t = ai.chooseTarget(grid, listOf(5, 4, 3, 3, 2))
        assertTrue("should target neighbor, got $t", t == 34 || t == 54 || t == 43 || t == 45)

        // 两个共线命中格 (4,4)(4,5) → 应延长线的两端之一 (4,3) 或 (4,6)
        val grid2 = IntArray(100)
        grid2[44] = BsRules.HIT
        grid2[45] = BsRules.HIT
        val t2 = ai.chooseTarget(grid2, listOf(5, 4, 3, 3, 2))
        assertTrue("should extend line, got $t2", t2 == 43 || t2 == 46)

        // 没有命中时：返回未知格，且不是未中格
        val grid3 = IntArray(100)
        for (i in 0 until 60) grid3[i] = BsRules.MISS
        val t3 = ai.chooseTarget(grid3, listOf(3, 2))
        assertTrue(t3 >= 60)
    }

    @Test
    fun aiBeatsRandomPlayer() {
        val g = BattleshipGame(seed = 21L)
        val ai = BattleshipAI(4, seed = 22L)
        val remaining = BsRules.SHIP_SIZES.toMutableList()
        val rnd = Random(23)
        var guard = 0
        while (g.winner == -1 && guard < 400) {
            // 玩家随机开火
            val unknowns = (0 until 100).filter { g.playerShots[it] == 0 }
            g.playerFire(unknowns[rnd.nextInt(unknowns.size)])
            if (g.winner != -1) break
            // AI 开火
            val target = ai.chooseTarget(g.enemyShots, remaining)
            val res = g.enemyFire(target)
            assertTrue(res.code != 0)
            if (res.code == BsRules.SUNK) {
                remaining.remove(res.ship!!.size)
            }
            guard++
        }
        println("battleship sim: winner=${g.winner} playerShots=${g.playerShotCount} enemyShots=${g.enemyShotCount}")
        assertTrue(g.winner != -1)
        // AI（密度法）应当比随机玩家用更少的炮弹
        assertTrue("ai should be efficient", g.enemyShotCount <= g.playerShotCount)
    }
}
