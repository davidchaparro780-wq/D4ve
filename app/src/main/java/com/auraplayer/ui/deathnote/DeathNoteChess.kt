package com.auraplayer.ui.deathnote

import com.auraplayer.data.repository.ListeningHistoryItem

/** Bando en la partida Kira (blancas) vs L (negras). */
enum class ChessSide { KIRA_WHITE, L_BLACK }

enum class ChessPieceType(val letter: String) {
    KING("K"), QUEEN("Q"), ROOK("R"), BISHOP("B"), KNIGHT("N"), PAWN("P")
}

data class ChessPiece(val side: ChessSide, val type: ChessPieceType) {
    val glyph: String
        get() = when (side) {
            ChessSide.KIRA_WHITE -> when (type) {
                ChessPieceType.KING -> "♔"
                ChessPieceType.QUEEN -> "♕"
                ChessPieceType.ROOK -> "♖"
                ChessPieceType.BISHOP -> "♗"
                ChessPieceType.KNIGHT -> "♘"
                ChessPieceType.PAWN -> "♙"
            }
            ChessSide.L_BLACK -> when (type) {
                ChessPieceType.KING -> "♚"
                ChessPieceType.QUEEN -> "♛"
                ChessPieceType.ROOK -> "♜"
                ChessPieceType.BISHOP -> "♝"
                ChessPieceType.KNIGHT -> "♞"
                ChessPieceType.PAWN -> "♟"
            }
        }
}

data class ChessMove(
    val ply: Int,
    val side: ChessSide,
    val san: String,
    val from: String,
    val to: String
)

data class ChessGameState(
    /** Tablero 8x8: fila 0 = rank 8, fila 7 = rank 1; columna 0 = archivo a. */
    val board: List<List<ChessPiece?>>,
    val moves: List<ChessMove>,
    val notation: List<String>,
    val tracksListened: Int,
    val lastMove: ChessMove?,
    val lastTrack: ListeningHistoryItem?,
    val isCheckmate: Boolean,
    val statusText: String,
    val nextSide: ChessSide
)

/**
 * Partida mínima Kira (blancas) vs L (negras) derivada del historial de escucha.
 * Cada pista escuchada avanza exactamente una jugada; la secuencia es la partida
 * del pastor (mate académico) con notación algebraica:
 *   1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6 4. Qxf7#
 */
object DeathNoteChess {
    const val CHECKMATE_TEXT = "JAQUE MATE"
    const val EMPTY_TEXT = "PARTIDA EN ESPERA // ESCUCHA UNA PISTA"

    private data class ScriptMove(val from: String, val to: String, val san: String)

    private val SCRIPT = listOf(
        ScriptMove("e2", "e4", "e4"),        // 1. Kira (blancas)
        ScriptMove("e7", "e5", "e5"),        // 1... L (negras)
        ScriptMove("f1", "c4", "Bc4"),       // 2. Kira
        ScriptMove("b8", "c6", "Nc6"),       // 2... L
        ScriptMove("d1", "h5", "Qh5"),       // 3. Kira
        ScriptMove("g8", "f6", "Nf6"),       // 3... L
        ScriptMove("h5", "f7", "Qxf7#")      // 4. Kira: jaque mate
    )

    val totalPlies: Int get() = SCRIPT.size

    fun initialBoard(): List<List<ChessPiece?>> {
        val white = ChessSide.KIRA_WHITE
        val black = ChessSide.L_BLACK
        val backRank = listOf(
            ChessPieceType.ROOK, ChessPieceType.KNIGHT, ChessPieceType.BISHOP, ChessPieceType.QUEEN,
            ChessPieceType.KING, ChessPieceType.BISHOP, ChessPieceType.KNIGHT, ChessPieceType.ROOK
        )
        return List(8) { row ->
            when (row) {
                0 -> backRank.map { ChessPiece(black, it) }
                1 -> List(8) { ChessPiece(black, ChessPieceType.PAWN) }
                6 -> List(8) { ChessPiece(white, ChessPieceType.PAWN) }
                7 -> backRank.map { ChessPiece(white, it) }
                else -> List(8) { null }
            }
        }
    }

    private fun colOf(square: String): Int = square[0] - 'a'
    private fun rowOf(square: String): Int = 8 - (square[1] - '0')

    private fun applyMove(board: List<List<ChessPiece?>>, move: ScriptMove): List<List<ChessPiece?>> {
        val mutable = board.map { it.toMutableList() }.toMutableList()
        val fromRow = rowOf(move.from)
        val fromCol = colOf(move.from)
        val toRow = rowOf(move.to)
        val toCol = colOf(move.to)
        if (fromRow in 0..7 && fromCol in 0..7 && toRow in 0..7 && toCol in 0..7) {
            val piece = mutable[fromRow][fromCol]
            mutable[fromRow][fromCol] = null
            mutable[toRow][toCol] = piece
        }
        return mutable.map { it.toList() }
    }

    fun derive(history: List<ListeningHistoryItem>): ChessGameState {
        val chronological = history.sortedBy { it.playedAt }
        val playedCount = chronological.size
        val plies = playedCount.coerceAtMost(SCRIPT.size)

        var board = initialBoard()
        val moves = mutableListOf<ChessMove>()
        for (i in 0 until plies) {
            val scriptMove = SCRIPT[i]
            board = applyMove(board, scriptMove)
            moves += ChessMove(
                ply = i + 1,
                side = if (i % 2 == 0) ChessSide.KIRA_WHITE else ChessSide.L_BLACK,
                san = scriptMove.san,
                from = scriptMove.from,
                to = scriptMove.to
            )
        }

        val isCheckmate = plies >= SCRIPT.size
        val nextSide = if (plies % 2 == 0) ChessSide.KIRA_WHITE else ChessSide.L_BLACK
        val statusText = when {
            playedCount == 0 -> EMPTY_TEXT
            isCheckmate -> "$CHECKMATE_TEXT // KIRA GANA EN 4 JUGADAS"
            nextSide == ChessSide.KIRA_WHITE -> "TURNO DE KIRA (BLANCAS)"
            else -> "TURNO DE L (NEGRAS)"
        }
        return ChessGameState(
            board = board,
            moves = moves,
            notation = formatNotation(moves),
            tracksListened = playedCount,
            lastMove = moves.lastOrNull(),
            lastTrack = chronological.lastOrNull(),
            isCheckmate = isCheckmate,
            statusText = statusText,
            nextSide = nextSide
        )
    }

    fun formatNotation(moves: List<ChessMove>): List<String> {
        val lines = mutableListOf<String>()
        var index = 0
        while (index < moves.size) {
            val number = index / 2 + 1
            val white = moves[index]
            val black = moves.getOrNull(index + 1)
            val prefix = when (white.side) {
                ChessSide.KIRA_WHITE -> "$number. ${white.san}"
                ChessSide.L_BLACK -> "$number... ${white.san}"
            }
            lines += if (black != null) "$prefix ${black.san}" else prefix
            index += 2
        }
        return lines
    }
}
