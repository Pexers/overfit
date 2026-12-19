package com.pexers.overfit.core

const val IMAGES_PER_EXERCISE = 2

data class Category(val id: String, val label: String)

data class ExerciseFrame(val label: String, val file: String) {
    fun toMap(): Map<String, Any?> = mapOf("label" to label, "file" to file)
}

data class Exercise(
    val id: String,
    val name: String,
    val category: String,
    val equipment: String,
    val frames: List<ExerciseFrame>,
    val weighted: Boolean = true,
    val group: String = "",
    val groupOrder: Int = 0,
) {
    init {
        require(frames.size == IMAGES_PER_EXERCISE) {
            "Exercise '$id' must have exactly $IMAGES_PER_EXERCISE frames to show movement (found ${frames.size})."
        }
    }

    fun toMap(): Map<String, Any?> = buildMap {
        put("id", id)
        put("name", name)
        put("category", category)
        put("equipment", equipment)
        put("weighted", weighted)
        put("frames", frames.map { it.toMap() })
        if (group.isNotEmpty()) {
            put("group", group)
            put("groupOrder", groupOrder)
        }
    }
}

/**
 * A picker group of related exercises (e.g. bench angles of the same lift) cycled with left/right arrows
 * before adding, or a single standalone exercise when ungrouped.
 */
data class ExerciseGroup(
    val id: String,
    val exercises: List<Exercise>,
) {
    init {
        require(exercises.isNotEmpty()) { "ExerciseGroup '$id' must contain at least one exercise." }
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "exercises" to exercises.map { it.toMap() },
    )
}

val CATEGORIES: List<Category> = listOf(
    Category("arms", "Arms"),
    Category("back", "Back"),
    Category("chest", "Chest"),
    Category("core", "Core"),
    Category("legs", "Legs"),
    Category("shoulders", "Shoulders"),
)

private val CATEGORY_MAP: Map<String, Category> = CATEGORIES.associateBy { it.id }

// Lazy index built once regardless of catalog size (O(1) lookups even with 1,000+ exercises).
private val EXERCISE_MAP: Map<String, Exercise> by lazy { EXERCISES.associateBy { it.id } }

fun exerciseById(id: String): Exercise? = EXERCISE_MAP[id]

/**
 * Resolves an exercise ID (migrating legacy combined `dumbbell-bench-press` + optional `variant` entries
 * to their standalone angle exercise IDs so previously saved local/Drive data loads seamlessly).
 */
fun resolveExercise(rawExerciseId: String, legacyVariant: String? = null): Exercise? {
    val cleanId = rawExerciseId.trim()
    EXERCISE_MAP[cleanId]?.let { return it }
    if (cleanId == "dumbbell-bench-press") {
        val v = legacyVariant?.trim()?.lowercase().orEmpty().ifEmpty { "flat" }
        return EXERCISE_MAP["$v-dumbbell-bench-press"] ?: EXERCISE_MAP["flat-dumbbell-bench-press"]
    }
    return null
}

fun exercisesByCategory(category: String? = null): List<Exercise> =
    if (category.isNullOrBlank() || category == "all") EXERCISES else EXERCISES.filter { it.category == category }

/**
 * Searches exercises by exercise name and category label only (equipment is intentionally excluded).
 */
fun searchExercises(query: String, category: String? = null): List<Exercise> {
    val base = exercisesByCategory(category)
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return base
    return base.filter { ex ->
        val haystack = buildString {
            append(ex.name.lowercase())
            append(' ')
            append(categoryLabel(ex.category).lowercase())
            if (ex.group.isNotEmpty()) {
                append(' ')
                append(ex.group.replace('-', ' '))
            }
        }
        terms.all { it in haystack }
    }
}

/**
 * Searches exercises and collapses matching exercises sharing a non-empty [Exercise.group] into a single
 * [ExerciseGroup] ordered by [Exercise.groupOrder] for arrow-based selection in the Add Exercise picker.
 * Groups are sorted alphabetically by category label first, then alphabetically by their lead exercise name.
 */
fun searchExerciseGroups(query: String, category: String? = null): List<ExerciseGroup> {
    val matches = searchExercises(query, category)
    val buckets = LinkedHashMap<String, MutableList<Exercise>>()
    for (ex in matches) {
        val key = ex.group.ifEmpty { ex.id }
        buckets.getOrPut(key) { ArrayList() }.add(ex)
    }
    return buckets.entries
        .map { (key, list) ->
            ExerciseGroup(
                id = key,
                exercises = list.sortedWith(compareBy<Exercise> { it.groupOrder }.thenBy { it.name.lowercase() }),
            )
        }
        .sortedWith(
            compareBy<ExerciseGroup>(
                { categoryLabel(it.exercises.first().category).lowercase() },
                { it.exercises.first().name.lowercase() },
            ),
        )
}

fun categoryLabel(id: String): String = CATEGORY_MAP[id]?.label ?: id
