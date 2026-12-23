package com.loomy.yiqu.game.xiangqi

/** 中国象棋中文记谱：如 “炮二平五”“马8进7”“前车进三”。 */
object XiangqiNotation {
    private val CN = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    private val CN_PIECE_RED = arrayOf("帅", "仕", "相", "马", "车", "炮", "兵")
    private val CN_PIECE_BLACK = arrayOf("将", "士", "象", "马", "车", "炮", "卒")

    private fun num(n: Int, red: Boolean): String = if (red) CN[n] else n.toString()

    /** 红方从右往左数一到九（屏幕 col 8 为一），黑方从左往右数 1 到 9（屏幕 col 0 为 1）。 */
    private fun fileNum(col: Int, side: Int): Int = if (side == XiangqiRules.RED) 9 - col else col + 1

    fun moveToChinese(boardBefore: IntArray, move: Int): String {
        val from = XiangqiRules.fromOf(move)
        val to = XiangqiRules.toOf(move)
        val code = boardBefore[from]
        if (code == 0) return ""
        val side = XiangqiRules.sideOf(code)
        val kind = XiangqiRules.kindOf(code)
        val red = side == XiangqiRules.RED
        val rF = from / 9; val cF = from % 9
        val rT = to / 9; val cT = to % 9
        val name = if (red) CN_PIECE_RED[kind] else CN_PIECE_BLACK[kind]

        // 同列同兵种：用 前/后（或 前/中/后）区分
        val sameCol = ArrayList<Int>()
        for (r in 0..9) {
            val idx = r * 9 + cF
            if (boardBefore[idx] == code) sameCol.add(idx)
        }
        val prefix: String
        val useFile: Boolean
        if (sameCol.size >= 2 && kind != XiangqiRules.KING) {
            // 从“前”到“后”排序：红方行号小在前，黑方行号大在前
            sameCol.sortBy { if (red) it / 9 else -(it / 9) }
            val pos = sameCol.indexOf(from)
            prefix = when {
                sameCol.size == 2 -> if (pos == 0) "前" else "后"
                sameCol.size == 3 -> when (pos) { 0 -> "前"; 1 -> "中"; else -> "后" }
                else -> when (pos) {
                    0 -> "前"
                    sameCol.size - 1 -> "后"
                    else -> num(pos, red)
                }
            }
            useFile = false
        } else {
            prefix = ""
            useFile = true
        }

        val sb = StringBuilder()
        sb.append(prefix).append(name)
        if (useFile) sb.append(num(fileNum(cF, side), red))

        if (rT == rF) {
            sb.append("平").append(num(fileNum(cT, side), red))
        } else {
            val forward = if (red) rT < rF else rT > rF
            sb.append(if (forward) "进" else "退")
            val straight = kind == XiangqiRules.KING || kind == XiangqiRules.ROOK ||
                kind == XiangqiRules.CANNON || kind == XiangqiRules.PAWN
            if (straight) {
                sb.append(num(kotlin.math.abs(rT - rF), red))
            } else {
                sb.append(num(fileNum(cT, side), red))
            }
        }
        return sb.toString()
    }
}