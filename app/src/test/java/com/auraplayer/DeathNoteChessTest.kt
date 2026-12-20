package com.auraplayer

import com.auraplayer.data.repository.ListeningHistoryItem
import com.auraplayer.ui.deathnote.ChessPieceType
import com.auraplayer.ui.deathnote.ChessSide
import com.auraplayer.ui.deathnote.DeathNoteChess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeathNoteChessTest {

    private fun item(id: String, playedAt: Long, title: String = "Tema $id") = ListeningHistoryItem(
        trackId = id, title = title, artist = "Artista", source = "Audius", playedAt = playedAt, listenedMs = 30_000L
    )

    @Test
    fun `empty history yields initial position waiting for first track`() {
        val state = DeathNoteChess.derive(emptyList())
        assertTrue(state.moves.isEmpty())
        assertTrue(state.notation.isEmpty())
        assertFalse(state.isCheckmate)
        assertEquals(DeathNoteChess.EMPTY_TEXT, state.statusText)
        assertEquals(ChessSide.KIRA_WHITE, state.nextSide)
        assertEquals(32, state.board.flatten().count { it != null })
    }

    @Test
    fun `each listened track advances exactly one ply alternating sides`() {
        val history = listOf(item("a", 100L), item("b", 200L), item("c", 300L))
        val state = DeathNoteChess.derive(history)
        assertEquals(3, state.moves.size)
        assertEquals(3, state.tracksListened)
        assertEquals(listOf(ChessSide.KIRA_WHITE, ChessSide.L_BLACK, ChessSide.KIRA_WHITE), state.moves.map { it.side })
        assertEquals(listOf("e4", "e5", "Bc4"), state.moves.map { it.san })
        assertEquals(ChessSide.L_BLACK, state.nextSide)
        assertEquals("Tema c", state.lastTrack?.title)
        assertEquals("c", state.lastTrack?.trackId)
        assertEquals(3, state.lastMove?.ply)
    }

    @Test
    fun `history is ordered chronologically for the game derivation`() {
        val unsorted = listOf(item("late", 300L), item("early", 100L), item("mid", 200L))
        val state = DeathNoteChess.derive(unsorted)
        assertEquals(listOf("e4", "e5", "Bc4"), state.moves.map { it.san })
        assertEquals("late", state.lastTrack?.trackId)
    }

    @Test
    fun `scholars mate produces algebraic notation and checkmate at seven plies`() {
        val history = (1..7).map { item("t$it", it * 1000L) }
        val state = DeathNoteChess.derive(history)
        assertEquals(
            listOf("1. e4 e5", "2. Bc4 Nc6", "3. Qh5 Nf6", "4. Qxf7#"),
            state.notation
        )
        assertTrue(state.isCheckmate)
        assertTrue(state.statusText.contains("JAQUE MATE"))
        assertEquals(ChessSide.L_BLACK, state.nextSide)
        // f7 (fila 1, columna 5) ahora tiene la dama blanca de Kira
        val f7 = state.board[1][5]
        assertNotNull(f7)
        assertEquals(ChessSide.KIRA_WHITE, f7?.side)
        assertEquals(ChessPieceType.QUEEN, f7?.type)
        // e4 tiene peón blanco; e5 peón negro
        assertEquals(ChessSide.KIRA_WHITE, state.board[4][4]?.side)
        assertEquals(ChessSide.L_BLACK, state.board[3][4]?.side)
        assertNull(state.board[6][4])
        assertNull(state.board[0][6])
        assertEquals(ChessSide.L_BLACK, state.board[2][5]?.side)
        assertEquals(ChessPieceType.KNIGHT, state.board[2][5]?.type)
    }

    @Test
    fun `extra history beyond checkmate keeps board stable and tracks total count`() {
        val history = (1..12).map { item("t$it", it * 1000L) }
        val state = DeathNoteChess.derive(history)
        assertEquals(7, state.moves.size)
        assertEquals(12, state.tracksListened)
        assertTrue(state.isCheckmate)
        assertEquals("t12", state.lastTrack?.trackId)
    }
}
