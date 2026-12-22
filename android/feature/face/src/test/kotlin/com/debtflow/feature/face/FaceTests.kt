package com.debtflow.feature.face

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.repository.LedgerRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import kotlin.math.sqrt

private val RECT = NormalizedRect(0f, 0f, 1f, 1f)
private val people = mapOf("huy" to Person("huy", "Huy", createdAtMillis = 0), "minh" to Person("minh", "Minh", createdAtMillis = 0), "lan" to Person("lan", "Lan", createdAtMillis = 0))

/** Unit vector at angle whose cosine with (1,0) equals [cos]. */
private fun vec(cos: Float) = floatArrayOf(cos, sqrt(1 - cos * cos))
private fun tpl(id: String, e: FloatArray) = FaceTemplateRecord("t-$id-${e.contentHashCode()}", id, ModelManifest.SFACE_VERSION, e, 0)
private fun face(i: Int, e: FloatArray?, conf: Float = 0.9f, blur: Float = 100f) = DetectedFaceBox(i, RECT, conf, emptyList(), e, blur)

class FaceMathTest {
    @Test fun normalizeAndCosine() {
        assertArrayEquals(floatArrayOf(0.6f, 0.8f), FaceMath.l2Normalize(floatArrayOf(3f, 4f)), 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0f), FaceMath.l2Normalize(floatArrayOf(0f, 0f)), 0f)
        assertEquals(1f, FaceMath.cosineSimilarity(floatArrayOf(1f, 2f), floatArrayOf(2f, 4f)), 1e-6f)
        assertEquals(0f, FaceMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-6f)
        assertThrows(IllegalArgumentException::class.java) { FaceMath.cosineSimilarity(floatArrayOf(1f), floatArrayOf(1f, 2f)) }
        assertThrows(IllegalArgumentException::class.java) { FaceMath.cosineSimilarity(floatArrayOf(), floatArrayOf()) }
    }
}

class FaceMatcherTest {
    // Probe is (1,0); huy/minh templates are placed at the desired cosine to it.
    private fun run(faces: List<DetectedFaceBox>, vararg t: Pair<String, Float>, config: FaceRecognitionConfig = FaceRecognitionConfig()) =
        FaceMatcher.match(faces, t.map { tpl(it.first, vec(it.second)) }, people, config)

    private val probe = floatArrayOf(1f, 0f)

    @Test fun suggested() {
        val r = run(listOf(face(0, probe)), "huy" to 0.85f, "minh" to 0.70f).single()
        assertEquals(FaceSuggestionStatus.SUGGESTED, r.status)
        assertEquals("huy", r.suggestedPersonId); assertEquals("Huy", r.suggestedPersonName)
        assertEquals(listOf("huy", "minh"), r.topCandidates.map { it.personId })
    }

    @Test fun closeScoresAreAmbiguousAndNameBlank() {
        val r = run(listOf(face(0, probe)), "huy" to 0.74f, "minh" to 0.71f).single()
        assertEquals(FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES, r.status)
        assertNull(r.suggestedPersonId); assertNull(r.suggestedPersonName)
    }

    @Test fun belowThreshold() {
        assertEquals(FaceSuggestionStatus.BELOW_THRESHOLD, run(listOf(face(0, probe)), "huy" to 0.38f, "minh" to 0.20f).single().status)
    }

    @Test fun defaultThresholds() {
        assertEquals(FaceSuggestionStatus.SUGGESTED, run(listOf(face(0, probe)), "huy" to 0.42f, "minh" to 0.31f).single().status)
        assertEquals(FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES, run(listOf(face(0, probe)), "huy" to 0.42f, "minh" to 0.33f).single().status)
    }

    @Test fun insufficientProfiles() {
        assertEquals(FaceSuggestionStatus.INSUFFICIENT_PROFILES, run(listOf(face(0, probe)), "huy" to 0.9f).single().status)
        // Two templates of one person are still one profile.
        assertEquals(FaceSuggestionStatus.INSUFFICIENT_PROFILES, run(listOf(face(0, probe)), "huy" to 0.9f, "huy" to 0.8f).single().status)
        // Unknown persons are ignored.
        val r = FaceMatcher.match(listOf(face(0, probe)), listOf(tpl("huy", vec(.9f)), tpl("ghost", vec(.1f))), people)
        assertEquals(FaceSuggestionStatus.INSUFFICIENT_PROFILES, r.single().status)
    }

    @Test fun lowQuality() {
        val t = arrayOf("huy" to 0.9f, "minh" to 0.1f)
        assertEquals(FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY, run(listOf(face(0, probe, conf = 0.5f)), *t).single().status)
        assertEquals(FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY, run(listOf(face(0, null)), *t).single().status)
        assertEquals(FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY, run(listOf(face(0, probe, blur = 14f)), *t).single().status)
        assertEquals(FaceSuggestionStatus.SUGGESTED, run(listOf(face(0, probe, blur = 15f)), *t).single().status)
        assertEquals(FaceSuggestionStatus.SUGGESTED, run(listOf(face(0, probe, blur = 0f)), *t, config = FaceRecognitionConfig(minBlurScore = 0f)).single().status)
    }

    @Test fun maxScorePerPersonUsesBestTemplate() {
        val r = run(listOf(face(0, probe)), "huy" to 0.3f, "huy" to 0.9f, "minh" to 0.5f).single()
        assertEquals(0.9f, r.topCandidates.first().cosineScore, 1e-5f)
        assertEquals(FaceSuggestionStatus.SUGGESTED, r.status)
    }

    @Test fun twoFacesSamePersonBothAmbiguous() {
        val other = floatArrayOf(0f, 1f)
        val templates = listOf(tpl("huy", probe), tpl("minh", other))
        val r = FaceMatcher.match(listOf(face(0, probe), face(1, vec(0.99f)), face(2, other)), templates, people)
        assertEquals(FaceSuggestionStatus.AMBIGUOUS_DUPLICATE_IN_PHOTO, r[0].status)
        assertEquals(FaceSuggestionStatus.AMBIGUOUS_DUPLICATE_IN_PHOTO, r[1].status)
        assertNull(r[0].suggestedPersonId); assertNull(r[1].suggestedPersonName)
        assertEquals(FaceSuggestionStatus.SUGGESTED, r[2].status)
        assertEquals("minh", r[2].suggestedPersonId)
    }
}

class ModelManifestTest {
    @Test fun bundledAssetsMatchManifest() {
        for (m in ModelManifest.all) {
            val f = File("src/main/assets/${m.assetPath}")
            assertTrue("missing ${f.absolutePath}", f.isFile)
            assertEquals(m.expectedSizeBytes, f.length())
            assertEquals(m.sha256, ModelAssetLoader.sha256(f))
            assertTrue(ModelAssetLoader.verifySha256(f.readBytes(), m.sha256))
        }
        assertFalse(ModelAssetLoader.verifySha256(byteArrayOf(1, 2, 3), ModelManifest.yunet.sha256))
    }
}

private class FakeLedger : LedgerRepository by (Proxy.newProxyInstance(
    LedgerRepository::class.java.classLoader, arrayOf(LedgerRepository::class.java)
) { _, m, _ -> error("unexpected ${m.name}") } as LedgerRepository) {
    val saved = mutableListOf<Triple<String, String, FloatArray>>()
    val deleted = mutableListOf<String>()
    override suspend fun saveFaceTemplate(personId: String, modelVersion: String, embedding: FloatArray, createdAtMillis: Long): FaceTemplateRecord {
        saved += Triple(personId, modelVersion, embedding)
        return FaceTemplateRecord("t${saved.size}", personId, modelVersion, embedding, createdAtMillis)
    }
    override suspend fun deleteFaceTemplatesForPerson(personId: String): Int { deleted += personId; return 2 }
}

class FaceEnrollmentManagerTest {
    private val ledger = FakeLedger()
    private fun manager(vararg perUri: Pair<String, List<DetectedFaceBox>>) =
        FaceEnrollmentManager(object : FaceDetectorExtractor {
            override suspend fun detectAndExtract(imageUri: String) = perUri.toMap().getValue(imageUri)
        }, ledger)

    @Test fun rejectsZeroFacesAndLowConfidence() = runTest {
        val r = manager("a" to emptyList(), "b" to listOf(face(0, floatArrayOf(1f, 0f), conf = 0.3f))).let {
            listOf(it.enroll("p", listOf("a")), it.enroll("p", listOf("b")))
        }
        r.forEach { assertTrue(it is EnrollmentResult.Rejected) }
        assertTrue(ledger.saved.isEmpty())
    }

    @Test fun rejectsTwoFaces() = runTest {
        val r = manager("a" to listOf(face(0, floatArrayOf(1f, 0f)), face(1, floatArrayOf(0f, 1f)))).enroll("p", listOf("a"))
        assertTrue((r as EnrollmentResult.Rejected).message.contains("2 khuôn mặt"))
        assertTrue(ledger.saved.isEmpty())
    }

    @Test fun rejectsBlurryPhotoAndSavesNothing() = runTest {
        val m = manager("ok" to listOf(face(0, floatArrayOf(1f, 0f))), "blurry" to listOf(face(0, floatArrayOf(1f, 0f), blur = 14f)))
        val r = m.enroll("p", listOf("ok", "blurry"))
        assertTrue((r as EnrollmentResult.Rejected).message.startsWith("Ảnh 2: khuôn mặt bị mờ"))
        assertTrue(ledger.saved.isEmpty())
    }

    @Test fun rejectsBadPhotoCount() = runTest {
        assertTrue(manager().enroll("p", emptyList()) is EnrollmentResult.Rejected)
        assertTrue(manager().enroll("p", listOf("1", "2", "3", "4")) is EnrollmentResult.Rejected)
    }

    @Test fun successStoresNormalizedEmbeddingWithModelVersion() = runTest {
        val r = manager("a" to listOf(face(0, floatArrayOf(3f, 4f)))).enroll("p", listOf("a"))
        assertTrue(r is EnrollmentResult.Success)
        val (id, version, emb) = ledger.saved.single()
        assertEquals("p", id); assertEquals(ModelManifest.SFACE_VERSION, version)
        assertArrayEquals(floatArrayOf(0.6f, 0.8f), emb, 1e-6f)
    }

    @Test fun oneBadPhotoSavesNothing() = runTest {
        val m = manager("ok" to listOf(face(0, floatArrayOf(1f, 0f))), "bad" to emptyList())
        assertTrue(m.enroll("p", listOf("ok", "bad")) is EnrollmentResult.Rejected)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test fun deleteOnlyTouchesTemplates() = runTest {
        assertEquals(2, manager().deleteTemplates("p")); assertEquals(listOf("p"), ledger.deleted)
    }
}
