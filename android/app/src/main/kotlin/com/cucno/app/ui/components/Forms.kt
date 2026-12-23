package com.cucno.app.ui.components

import com.cucno.core.domain.model.ME
import kotlin.random.Random

/** How a mouth is drawn. None of them ever smiles at anything in particular. */
enum class Mouth { Flat, Dot, Smile, Round, Wide, Cat, Beak, Peck, Muzzle }

/** One flat piece of a drawing: filled, or a line when it has a width. */
class Part(val color: Long, val path: String, val line: Float = 0f)

/**
 * What a person looks like. Everything is drawn in a box 100 wide and 100 tall with the feet at y = 0, then scaled to [wide] x [tall].
 * [gap] and [eyes] place the face as shares of the width and the height.
 */
class Form(
    val name: String, val wide: Float, val tall: Float, val gap: Float, val eyes: Float, val mouth: Mouth, val color: Long, val body: String,
    val behind: List<Part> = emptyList(), val front: List<Part> = emptyList(), val hair: Int = 0, val mouthDrop: Float = 1f,
    /** The details on top may reach outside the body. */
    val spill: Boolean = false, val sleepy: Boolean = false
)

/** Everybody is food or an animal. A person's look is stored by its place here, so only add at the end. */
val Forms = listOf(
    // Food
    Form("cái bánh chưng", 0.98f, 0.92f, 0.125f, 0.48f, Mouth.Flat, 0xFF86BC72,
        "M-39 -100h78q11 0 11 11v78q0 11 -11 11h-78q-11 0 -11 -11v-78q0 -11 11 -11Z",
        front = listOf(Part(0xFF9ACC86, "M-50 -86Q-50 -100 -39 -100H39Q50 -100 50 -86L-50 -58Z"), Part(0xFFF7EBC8, "M-25 -100V0M25 -100V0M-50 -76H50M-50 -20H50", 4.2f))),
    Form("củ cà rốt", 0.7f, 1.16f, 0.2f, 0.62f, Mouth.Dot, 0xFFFF9D57,
        "M-50 -68C-52 -86 -20 -88 0 -88C20 -88 52 -86 50 -68C48 -42 34 -6 18 -1Q0 2 -18 -1C-34 -6 -48 -42 -50 -68Z",
        behind = listOf(Part(0xFF6DB35C, "M-6 -82C-34 -88 -34 -98 -22 -100C-10 -100 -3 -93 0 -87C3 -93 12 -101 24 -99C34 -96 28 -87 6 -82Z")),
        front = listOf(Part(0xFFE8843C, "M-46 -50h16M28 -32h13M-32 -20h12", 3f))),
    Form("cái bánh bao", 1.06f, 0.8f, 0.17f, 0.36f, Mouth.Smile, 0xFFFFF4E0,
        "M-50 -26C-50 -62 -26 -84 -8 -94Q0 -103 8 -94C26 -84 50 -62 50 -26C50 -6 40 0 26 0H-26C-40 0 -50 -6 -50 -26Z",
        front = listOf(Part(0xFFE6CDA2, "M0 -94C-4 -84 -16 -76 -29 -71M0 -94C-1 -82 -6 -73 -11 -67M0 -94C1 -82 6 -73 11 -67M0 -94C4 -84 16 -76 29 -71", 2.6f))),
    Form("cái trứng ốp la", 1.34f, 0.54f, 0.12f, 0.62f, Mouth.Flat, 0xFFFFFFFF,
        "M-50 -16C-50 -32 -40 -36 -33 -40C-28 -52 -14 -50 0 -50C16 -50 26 -54 33 -42C42 -38 50 -30 50 -16C50 -2 38 -3 28 -1C18 1 8 -3 0 -2C-10 -1 -18 1 -28 -1C-38 -3 -50 -2 -50 -16Z",
        behind = listOf(Part(0xFFD5DFEC, "M-50 -12C-50 -30 50 -30 50 -12C50 3 38 1 28 3C18 5 8 1 0 2C-10 3 -18 5 -28 3C-38 1 -50 3 -50 -12Z")),
        front = listOf(Part(0xFFFFC23C, "M-29 -24C-29 -72 -18 -100 0 -100C18 -100 29 -72 29 -24C29 -14 16 -12 0 -12C-16 -12 -29 -14 -29 -24Z"), Part(0xFFFFDB7D, "M-15 -82a5 7 0 1 0 10 0a5 7 0 1 0 -10 0Z")), spill = true),
    Form("miếng bánh da lợn", 0.9f, 0.86f, 0.22f, 0.5f, Mouth.Round, 0xFF8ED08F,
        "M-41 -100h82q9 0 9 9v82q0 9 -9 9h-82q-9 0 -9 -9v-82q0 -9 9 -9Z",
        front = listOf(Part(0xFFFBE695, "M-50 -84H50V-68H-50ZM-50 -34H50V-18H-50Z"))),
    Form("trái cà tím", 0.74f, 1.14f, 0.18f, 0.4f, Mouth.Smile, 0xFFB197E6,
        "M-30 -78C-30 -90 30 -90 30 -78C34 -58 50 -44 50 -24C50 -6 34 0 0 0C-34 0 -50 -6 -50 -24C-50 -44 -34 -58 -30 -78Z",
        front = listOf(Part(0xFF6DB35C, "M-36 -70C-38 -88 -14 -91 -6 -91L-5 -98Q0 -102 6 -98L7 -91C16 -91 38 -88 36 -70L22 -79L11 -66L0 -79L-11 -66L-22 -79Z")), spill = true),
    Form("trái bơ", 0.86f, 1f, 0.125f, 0.6f, Mouth.Dot, 0xFF79B05A,
        "M0 -100C24 -100 27 -74 34 -58C44 -44 50 -36 50 -26C50 -8 28 0 0 0C-28 0 -50 -8 -50 -26C-50 -36 -44 -44 -34 -58C-27 -74 -24 -100 0 -100Z",
        front = listOf(Part(0xFFEAF1AE, "M0 -92C18 -92 21 -70 28 -55C37 -42 42 -34 42 -26C42 -12 24 -7 0 -7C-24 -7 -42 -12 -42 -26C-42 -34 -37 -42 -28 -55C-21 -70 -18 -92 0 -92Z"), Part(0xFFB27A47, "M-17 -25a17 14 0 1 0 34 0a17 14 0 1 0 -34 0Z"))),
    Form("củ khoai tây", 1.04f, 0.84f, 0.16f, 0.52f, Mouth.Flat, 0xFFDFB681,
        "M-48 -34C-54 -66 -34 -96 -6 -98C18 -102 26 -88 38 -78C52 -66 52 -40 48 -20C45 -4 28 0 4 0C-24 1 -44 -6 -48 -34Z",
        front = listOf(Part(0xFFBF9360, "M-31 -70a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM23.6 -70a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0 -4.8 0ZM31 -26a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM-36.6 -24a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0ZM1.4 -14a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0ZM-6 -86a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z")), sleepy = true),
    Form("ổ bánh mì", 1.36f, 0.52f, 0.13f, 0.36f, Mouth.Flat, 0xFFEBAF63,
        "M-50 -40C-50 -80 -36 -100 0 -100C36 -100 50 -80 50 -40C50 -10 42 0 30 0H-30C-42 0 -50 -10 -50 -40Z",
        front = listOf(Part(0xFFFCE8BF, "M-30 -86L-20 -62M-6 -92L4 -68M18 -90L28 -66", 5.5f))),
    // Animals
    Form("con capybara", 1.1f, 0.86f, 0.24f, 0.6f, Mouth.Muzzle, 0xFFBF9166,
        "M-50 -22C-50 -62 -44 -96 -12 -96H12C44 -96 50 -62 50 -22Q50 0 36 0H-36Q-50 0 -50 -22Z",
        behind = listOf(Part(0xFF9C7049, "M-42 -88a9 12 0 1 0 18 0a9 12 0 1 0 -18 0ZM24 -88a9 12 0 1 0 18 0a9 12 0 1 0 -18 0Z")), sleepy = true),
    Form("con vịt", 0.84f, 1f, 0.13f, 0.74f, Mouth.Beak, 0xFFFFE484,
        "M-28 -72C-28 -109 28 -109 28 -72C28 -60 26 -54 32 -48C46 -40 50 -28 50 -18C50 -4 36 0 0 0C-36 0 -50 -4 -50 -18C-50 -28 -46 -40 -32 -48C-26 -54 -28 -60 -28 -72Z",
        front = listOf(Part(0xFFEDC252, "M-42 -26Q-32 -10 -20 -24M42 -26Q32 -10 20 -24", 3.4f)), hair = 1),
    Form("con bạch tuộc", 1f, 0.92f, 0.17f, 0.5f, Mouth.Round, 0xFFF7A9C4,
        "M-40 -46C-46 -78 -26 -100 0 -100C26 -100 46 -78 40 -46C40 -28 50 -22 50 -10Q50 0 41 0Q33 0 31 -9Q29 0 20 0Q11 0 10 -9Q9 0 0 0Q-9 0 -10 -9Q-11 0 -20 0Q-29 0 -31 -9Q-33 0 -41 0Q-50 0 -50 -10C-50 -22 -40 -28 -40 -46Z",
        front = listOf(Part(0xFFEE8CAE, "M-26 -82a4 4 0 1 0 8 0a4 4 0 1 0 -8 0ZM-14.6 -90a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0ZM21 -78a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z"))),
    Form("con mèo", 1.2f, 0.74f, 0.15f, 0.5f, Mouth.Cat, 0xFFF8BE69,
        "M-50 -24C-50 -52 -46 -66 -42 -74L-39 -96Q-37 -101 -32 -97L-18 -84Q0 -88 18 -84L32 -97Q37 -101 39 -96L42 -74C46 -66 50 -52 50 -24Q50 0 34 0H-34Q-50 0 -50 -24Z",
        front = listOf(Part(0xFFE0993F, "M-9 -84V-71M0 -86V-68M9 -84V-71", 4.6f))),
    Form("con ếch", 1.02f, 0.78f, 0.285f, 0.83f, Mouth.Wide, 0xFF83C98F,
        "M-50 -24C-50 -46 -47 -62 -43 -72C-48 -92 -34 -100 -26 -100C-16 -100 -10 -92 -9 -84H9C10 -92 16 -100 26 -100C34 -100 48 -92 43 -72C47 -62 50 -46 50 -24Q50 0 32 0H-32Q-50 0 -50 -24Z",
        front = listOf(Part(0xFFD5EFCB, "M-30 -13a30 12 0 1 0 60 0a30 12 0 1 0 -60 0Z")), mouthDrop = 2.7f),
    Form("con chim cánh cụt", 0.8f, 1.04f, 0.17f, 0.66f, Mouth.Beak, 0xFF7484B5,
        "M-46 -40C-46 -80 -28 -100 0 -100C28 -100 46 -80 46 -40C46 -12 40 -3 24 -3H-24C-40 -3 -46 -12 -46 -40Z",
        behind = listOf(Part(0xFFFFB547, "M-31 -4a13 4 0 1 0 26 0a13 4 0 1 0 -26 0ZM5 -4a13 4 0 1 0 26 0a13 4 0 1 0 -26 0Z"), Part(0xFF5F6E9C, "M-42 -56C-54 -40 -52 -24 -46 -20ZM42 -56C54 -40 52 -24 46 -20Z")),
        front = listOf(Part(0xFFF8F9FD, "M-34 -64a19 18 0 1 0 38 0a19 18 0 1 0 -38 0ZM-4 -64a19 18 0 1 0 38 0a19 18 0 1 0 -38 0ZM-33 -34a33 30 0 1 0 66 0a33 30 0 1 0 -66 0Z"))),
    Form("con khủng long", 0.96f, 0.94f, 0.2f, 0.5f, Mouth.Flat, 0xFF93CE80,
        "M-48 -26C-48 -66 -30 -88 0 -88C30 -88 48 -66 48 -26C48 -6 38 0 24 0H-24C-38 0 -48 -6 -48 -26Z",
        behind = listOf(Part(0xFFF6BE58, "M-40 -66L-41 -86L-22 -80ZM-22 -80L-14 -100L-1 -86ZM1 -86L14 -100L22 -80ZM22 -80L41 -86L40 -66Z")),
        front = listOf(Part(0xFFC8E9B8, "M-26 -12a26 11 0 1 0 52 0a26 11 0 1 0 -52 0Z"))),
    Form("con cú", 0.88f, 0.96f, 0.2f, 0.62f, Mouth.Peck, 0xFFCDA277,
        "M-46 -98Q-45 -101 -41 -98L-26 -89C-10 -93 10 -93 26 -89L41 -98Q45 -101 46 -98C52 -70 50 -40 48 -24C44 -6 28 0 0 0C-28 0 -44 -6 -48 -24C-50 -40 -52 -70 -46 -98Z",
        front = listOf(Part(0xFFF5E4CA, "M-39 -62a20 19 0 1 0 40 0a20 19 0 1 0 -40 0ZM-1 -62a20 19 0 1 0 40 0a20 19 0 1 0 -40 0Z"), Part(0xFFA67C52, "M-18 -26q5 6 10 0M-5 -26q5 6 10 0M8 -26q5 6 10 0M-12 -14q5 6 10 0M2 -14q5 6 10 0", 2.6f)))
)

fun formOf(look: Int): Form = Forms[look % Forms.size]

private const val Cat = 12

/** The order looks are handed out in: food and animals take turns. */
internal val Queue = listOf(9, 2, 14, 0, 12, 7, 10, 1, 11, 3, 13, 5, 16, 8, 15, 6, 4)

/** The next look nobody in [taken] has; a group larger than the wardrobe gets the same forms again in another colour. */
fun freeLook(taken: Collection<Int>): Int {
    var shade = 0
    while (true) {
        Queue.firstOrNull { it + shade * Forms.size !in taken }?.let { return it + shade * Forms.size }
        shade++
    }
}

/** Everybody in [ids], in the order they were added, with the look they already have or a free one. */
fun dress(ids: List<String>, saved: Map<String, Int>): Map<String, Int> {
    val looks = ids.mapNotNull { id -> saved[id]?.takeIf { it >= 0 }?.let { id to it } }.toMap(LinkedHashMap())
    // The phone's owner is the cat, unless somebody else already is.
    if (ME in ids && ME !in looks && Cat !in looks.values) looks[ME] = Cat
    for (id in ids) if (id !in looks) looks[id] = freeLook(looks.values)
    return looks
}

/** Something else for a person who is [now], and not what anybody in [taken] is while there is a choice. */
fun anotherLook(now: Int, taken: Collection<Int>, dice: Random = Random.Default): Int =
    Forms.indices.filter { it !in taken }.ifEmpty { Forms.indices.filter { it != now } }.random(dice)
