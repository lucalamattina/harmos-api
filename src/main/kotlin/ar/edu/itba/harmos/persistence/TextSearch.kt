package ar.edu.itba.harmos.persistence

import java.text.Normalizer
import javax.persistence.criteria.CriteriaBuilder
import javax.persistence.criteria.Expression
import javax.persistence.criteria.From
import javax.persistence.criteria.Predicate

private val COMBINING_MARKS = Regex("\\p{Mn}+")

internal fun String.withoutAccents() = Normalizer.normalize(this, Normalizer.Form.NFD).replace(COMBINING_MARKS, "")

/** Accented Latin letters (U+00C0 to U+017F) paired with their plain lowercase letter: á to a, Ñ to n. */
private val PLAIN_LETTERS: Map<Char, Char> = ('\u00C0'..'\u017F').mapNotNull { letter ->
    val plain = letter.toString().withoutAccents().lowercase()
    if (plain.length == 1 && plain[0] in 'a'..'z') letter to plain[0] else null
}.toMap()

private val TRANSLATE_FROM = PLAIN_LETTERS.keys.joinToString("")
private val TRANSLATE_TO = PLAIN_LETTERS.values.joinToString("")

/** True when the field contains the term, ignoring case and accents. */
fun CriteriaBuilder.containsText(field: Expression<String>, term: String): Predicate {
    val plainField = function("translate", String::class.java, field, literal(TRANSLATE_FROM), literal(TRANSLATE_TO))
    return like(lower(plainField), "%${term.withoutAccents().lowercase()}%")
}

/** True when every word of the search is in the person's first or last name. */
fun CriteriaBuilder.matchesFullName(person: From<*, *>, search: String): Predicate {
    val words = search.split(" ").filter { it.isNotBlank() }
    return and(*words.map { word ->
        or(containsText(person.get("firstName"), word), containsText(person.get("lastName"), word))
    }.toTypedArray())
}
