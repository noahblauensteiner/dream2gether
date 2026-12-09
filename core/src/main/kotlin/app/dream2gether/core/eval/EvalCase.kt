package app.dream2gether.core.eval

import app.dream2gether.core.model.Member
import app.dream2gether.core.model.Space
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One eval case: a pretend chat's settings and what a good model gets out of it (eval/README.md). */
@Serializable
data class EvalCase(
    val name: String,
    val at: String,
    val by: String,
    val question: String? = null,
    val members: List<EvalMember>,
    @SerialName("glossary_people") val glossaryPeople: List<String> = emptyList(),
    @SerialName("glossary_places") val glossaryPlaces: List<String> = emptyList(),
    val moments: List<ExpectedMoment> = emptyList(),
    @SerialName("max_moments") val maxMoments: Int,
    val avoid: List<String> = emptyList(),
    val dreams: List<ExpectedDream> = emptyList(),
) {
    fun space(timezone: String = "Europe/Vienna") = Space(
        name = "Eval",
        members = members.map { Member(it.id, it.name) },
        timezone = timezone,
        glossaryPeople = glossaryPeople,
        glossaryPlaces = glossaryPlaces,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = false }

        fun parse(text: String): EvalCase = json.decodeFromString(text)
    }
}

@Serializable
data class EvalMember(val id: String, val name: String)

@Serializable
data class ExpectedMoment(
    /** Every word must appear in the found moment's title or story. */
    val about: List<String>,
    val date: String? = null,
    @SerialName("categories_any") val categoriesAny: List<String> = emptyList(),
    val who: String? = null,
    @SerialName("first_time") val firstTime: Boolean? = null,
    @SerialName("people_any") val peopleAny: List<String> = emptyList(),
)

@Serializable
data class ExpectedDream(val about: List<String>)
