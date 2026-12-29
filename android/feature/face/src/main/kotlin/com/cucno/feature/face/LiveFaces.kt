package com.cucno.feature.face

import com.cucno.core.domain.model.DetectedFaceBox
import com.cucno.core.domain.model.FaceRecognitionConfig
import com.cucno.core.domain.model.FaceSuggestion
import com.cucno.core.domain.model.FaceSuggestionStatus
import com.cucno.core.domain.model.NormalizedRect
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Follows faces from one camera frame to the next and decides who they are. A wrong name is worse than asking.
 * Everything here lives in memory only and is gone with the screen. Called from the camera thread and the screen.
 */
class LiveFaces(private val config: FaceRecognitionConfig = FaceRecognitionConfig()) {
    enum class State { LOOKING, KNOWN, STRANGER }

    /** A face in the picture now. [name] is set for [State.KNOWN] only, [clear] is its last sharp view. */
    data class Seen(val id: Int, val box: NormalizedRect, val state: State, val name: String?, val clear: DetectedFaceBox? = null)

    private class Track(val id: Int, var box: NormalizedRect, var seen: Long) {
        var name: String? = null
        var byHand = false
        var candidate: String? = null
        var hits = 0
        /** Clear frames since the name, or the lack of one, was last borne out. */
        var unsure = 0
        var checked = 0L
        var stranger = false
        var ignored = false
        var clear: DetectedFaceBox? = null
    }

    private var tracks = emptyList<Track>()
    private var next = 0
    private var framed = 0L
    private val atTable = LinkedHashSet<String>()
    private val takenOut = HashSet<String>()
    private val learn = LinkedHashMap<String, DetectedFaceBox>()

    /** Everybody seen or picked, until taken out by hand. */
    @get:Synchronized val table: List<String> get() = atTable.toList()

    /** Faces the user named that are sharp enough to be remembered, if they agree. */
    @get:Synchronized val learnable: Map<String, DetectedFaceBox> get() = learn.filterKeys { it in atTable }

    /** Whether the slow vector is worth making for the face at [box]. While it is open who [first] is, the others wait; it is also checked more often. */
    @Synchronized fun wants(box: NormalizedRect, now: Long, first: Int? = null): Boolean {
        val t = tracks.filter { near(it.box, box) > 0f }.maxByOrNull { near(it.box, box) }
        if (t?.id != first && tracks.any { it.id == first && it.name == null && !it.stranger && !it.ignored && it.seen == framed }) return false
        if (t == null) return true
        return when {
            // Gone for a frame or moved a lot: the phone may have swung to the next person.
            t.seen < framed || near(t.box, box) < MOVED -> true
            t.stranger -> now - t.checked >= ASK_AGAIN_MS
            !t.byHand && !t.ignored && (t.unsure > 0 || t.name == null) -> true
            else -> now - t.checked >= if (t.id == first) ASK_AGAIN_MS else CONFIRM_MS
        }
    }

    /** One frame: [suggestions] is what [FaceMatcher.match] said about [faces], in the same order. */
    @Synchronized fun update(faces: List<DetectedFaceBox>, suggestions: List<FaceSuggestion>, now: Long) {
        drop(now)
        framed = now
        val free = tracks.toMutableList()
        val taken = HashMap<Int, Track>()
        faces.indices.flatMap { i -> free.map { Triple(i, it, near(it.box, faces[i].box)) } }.filter { it.third > 0f }
            .sortedByDescending { it.third }.forEach { (i, t, _) -> if (i !in taken && free.remove(t)) taken[i] = t }
        faces.forEachIndexed { i, face ->
            val before = taken[i]?.takeIf { t -> !(clear(face, suggestions[i]) && t.clear?.embedding?.let { FaceMath.cosineSimilarity(it, face.embedding!!) < OTHER } == true) }
            // Somebody else where a face just was: they must not inherit its name.
            if (before == null) tracks = tracks - setOfNotNull(taken[i])
            val t = before ?: Track(next++, face.box, now).also { tracks = tracks + it }
            t.box = face.box
            t.seen = now
            read(t, face, suggestions[i], now)
        }
    }

    private fun clear(face: DetectedFaceBox, suggestion: FaceSuggestion) =
        face.embedding != null && suggestion.status != FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY && face.blurScore >= config.minBlurScore

    private fun read(t: Track, face: DetectedFaceBox, suggestion: FaceSuggestion, now: Long) {
        val vector = face.embedding ?: return
        if (suggestion.status == FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY) return
        if (clear(face, suggestion)) t.clear = face
        t.checked = now
        if (t.byHand || t.ignored) return
        // Somebody named by hand a moment ago and lost since is found again, without anything being saved.
        val name = suggestion.suggestedPersonName ?: learn.entries.firstOrNull { (_, known) ->
            FaceMath.cosineSimilarity(vector, known.embedding!!) >= SAME_AGAIN
        }?.key
        if (name != null && name == t.name) { t.unsure = 0; t.hits = 0; return }
        t.unsure++
        if (name != null && tracks.none { it !== t && it.name == name }) {
            if (name == t.candidate) t.hits++ else { t.candidate = name; t.hits = 1 }
            if (t.hits >= FRAMES_TO_KNOW) {
                t.name = name; t.stranger = false; t.unsure = 0; t.hits = 0
                if (name !in takenOut) atTable += name
                return
            }
        }
        if (t.unsure >= FRAMES_TO_ASK) { t.name = null; t.stranger = true; t.unsure = 0; t.hits = 0; t.candidate = null }
    }

    @Synchronized fun shown(): List<Seen> = tracks.map { t ->
        val seated = t.name?.takeIf { it in atTable }
        Seen(t.id, t.box, when {
            seated != null -> State.KNOWN
            t.stranger && t.name == null && !t.ignored -> State.STRANGER
            else -> State.LOOKING
        }, seated, t.clear)
    }

    /** Drops tracks nobody has seen for a while, also when no frame arrives. */
    @Synchronized fun forget(now: Long) = drop(now)

    /** Gone means missing from the frames for a while: working on one frame can itself take seconds on a phone. */
    private fun drop(now: Long) { tracks = tracks.filter { framed - it.seen <= GAP_MS && now - it.seen <= STALL_MS } }

    /** The user says who [face] is; it may have left the picture while they were typing. */
    @Synchronized fun name(face: Seen, name: String) {
        add(name)
        val existing = tracks.firstOrNull { it.id == face.id }
        val old = existing?.name ?: face.name
        if (old != null && old != name) {
            atTable -= old
            learn -= old
        }
        (existing?.clear ?: face.clear)?.takeIf { it.confidence >= config.minConfidence }?.let { learn[name] = it }
        val t = existing ?: return
        tracks.filter { it !== t && it.name == name }.forEach { it.name = null; it.byHand = false }
        t.name = name; t.byHand = true; t.stranger = false; t.ignored = false; t.unsure = 0
    }

    /** The user does not care who this is. */
    @Synchronized fun ignore(id: Int) { tracks.firstOrNull { it.id == id }?.ignored = true }

    @Synchronized fun add(name: String) { takenOut -= name; atTable += name }

    @Synchronized fun remove(name: String) { takenOut += name; atTable -= name; learn -= name }

    /** How surely two boxes are the same face: their overlap, or else how close the centres are. Zero: not the same. */
    private fun near(a: NormalizedRect, b: NormalizedRect): Float {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        if (w > 0 && h > 0) {
            val both = w * h
            return 1f + both / ((a.right - a.left) * (a.bottom - a.top) + (b.right - b.left) * (b.bottom - b.top) - both)
        }
        val apart = hypot(abs(a.left + a.right - b.left - b.right) / 2, abs(a.top + a.bottom - b.top - b.bottom) / 2)
        return (1f - apart / maxOf(a.right - a.left, b.right - b.left, 1e-6f)).coerceAtLeast(0f)
    }

    private companion object {
        const val FRAMES_TO_KNOW = 3
        const val FRAMES_TO_ASK = 8
        const val GAP_MS = 1_000L
        const val STALL_MS = 4_000L
        const val CONFIRM_MS = 2_000L
        const val ASK_AGAIN_MS = 500L
        /** Stricter than recognising a saved person: nobody confirms this one. */
        const val SAME_AGAIN = 0.55f
        /** Below this it is another person. On LFW 1 in 50,000 pairs of two people gets above it, 1 in 100 photos of one person below. */
        const val OTHER = 0.30f
        /** Overlap (see [near]) of a face in two frames, under which it is worth another look. */
        const val MOVED = 1.5f
    }
}
