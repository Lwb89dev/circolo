package io.github.lwb89dev.circolo.table

import io.github.lwb89dev.circolo.engine.SplitMix64

/**
 * Who sits at a table against the computer: common given names of the countries of the European Union, China, Japan
 * and Russia, a hundred for each (`names/people.txt`).
 */
object People {
    private const val FILE = "names/people.txt"

    /** The names of each country, men and women together, by its code. */
    val byCountry: Map<String, List<String>> by lazy {
        val stream = requireNotNull(People::class.java.classLoader?.getResourceAsStream(FILE)) { FILE }
        stream.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .map { it.split(' ') }
                .groupBy({ it[0] }, { it.drop(2) })
                .mapValues { (_, lists) -> lists.flatten() }
        }
    }

    /** [count] different names, from countries drawn at random; the same [seed] draws the same ones. */
    fun draw(count: Int, seed: Long): List<String> {
        // Not the sequence the cards are shuffled with.
        val random = SplitMix64(seed xor 0x4E414D4553L)
        val countries = byCountry.keys.sorted()
        val drawn = LinkedHashSet<String>()
        while (drawn.size < count) {
            val names = byCountry.getValue(countries[random.below(countries.size)])
            drawn.add(names[random.below(names.size)])
        }
        return drawn.toList()
    }

    /** The seats of a game against the computer: the player's own first, then a name for each of the others. */
    fun seats(players: Int, seed: Long): List<String?> = listOf<String?>(null) + draw(players - 1, seed)
}
