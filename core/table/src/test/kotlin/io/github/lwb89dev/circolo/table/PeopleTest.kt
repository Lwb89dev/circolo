package io.github.lwb89dev.circolo.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {

    @Test
    fun `thirty countries with a hundred names each, in Latin letters`() {
        assertEquals(30, People.byCountry.size)
        People.byCountry.forEach { (country, names) ->
            assertEquals(country, 100, names.size)
            names.forEach { name ->
                assertTrue("$country $name", name.isNotEmpty() && name.length <= 14)
                assertTrue(
                    "$country $name",
                    name.all { it == '-' || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN },
                )
            }
        }
    }

    @Test
    fun `a game draws different people, the same ones when taken up again`() {
        val seats = People.seats(7, 42L)

        assertNull(seats.first())
        assertEquals(6, seats.drop(1).toSet().size)
        assertEquals(seats, People.seats(7, 42L))
        assertNotEquals(seats, People.seats(7, 43L))
    }
}
