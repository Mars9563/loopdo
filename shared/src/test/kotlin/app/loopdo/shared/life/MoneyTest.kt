package app.loopdo.shared.life

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MoneyTest {
    @Test fun aBillIsSplitAlikeAndWhatIsLeftOverStaysWithMe() {
        assertEquals(300_00, evenShare(900_00, 2, 100))
        assertEquals(333_00, evenShare(1000_00, 2, 100)) // I have 334
        assertEquals(3_33, evenShare(10_00, 2, 1)) // dollars: 3.33, 3.33 and my 3.34
        assertEquals(66, evenShare(2_00, 2, 100)) // too little for whole rupees
        assertEquals(500_00, evenShare(500_00, 0, 100))
        for (bill in listOf(1L, 99L, 100L, 12_345L, 99_999_99L)) for (n in 1..9) { val f = evenShare(bill, n, 100); check(bill - f * n >= f) { "$bill among $n" } }
    }

    @Test fun onlyWhoPaidAndWhoAteAreMoved() {
        val aman = "a"; val riya = "r"
        assertEquals(300, billMoves(null, aman, mine = 300, theirs = 300)) // I paid: they owe me their share
        assertEquals(-300, billMoves(aman, aman, mine = 300, theirs = 300)) // they paid: I owe them mine
        assertEquals(0, billMoves(aman, riya, mine = 300, theirs = 300)) // between the two of them
    }

    @Test fun aShareHasOneRowPerFriendAndBill() {
        val bill = UUID(0, 1); val friend = UUID(0, 2)
        assertEquals(shareId(bill, friend), shareId(bill, friend)); assertNotEquals(shareId(bill, friend), shareId(friend, bill))
    }
}
