package com.thelukez.unsalted.data.db

import org.junit.Assert.assertEquals
import org.junit.Test

class LikeEscapeTest {
    @Test fun likeEscape() = assertEquals("""Music/100\%\_Hits\\/""", escapeLike("""Music/100%_Hits\/"""))
}
