package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.Person
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class RelationTest {
    private val text = "Lan 50k, Huy giống Lan."
    private val people = listOf(Person("lan","Lan",createdAtMillis = 0),Person("huy","Huy",createdAtMillis = 0))
    private val redactor = PiiRedactor()
    private val payload = redactor.redact(text, people)!!
    private val lines = VietnameseTextParser().parse(text, people).lines
    private val answer = """{"target":"P2","relation":"same_amount","source":"P1","needs_review":true}"""
    private val validator = StrictLlmRelationValidator()

    @Test fun redact() {
        assertEquals("P1 A1, P2 giống P1.", payload.sanitizedText)
        assertEquals(50000L, payload.amountCodeToVnd["A1"])
        assertEquals("lan", payload.personCodeToIdOrName["P1"])
    }

    @Test fun rejectPrivateContent() {
        for (suffix in listOf(" 0912 345 678"," 12345678"," lan@bank.vn"," OTP"," Số dư"," Balance"," SD"," Nam"," P1"))
            assertNull(redactor.redact(text + suffix, people))
    }

    @Test fun localResolution() {
        assertEquals(50000L,validator.validate(answer,payload,lines)!!.amountVnd)
        assertNull(validator.validate(answer.replace("same_amount","unknown"),payload,lines)!!.amountVnd)
    }

    @Test fun invalidRelation() {
        for (bad in listOf(answer.dropLast(1) + ""","amount":123}""",answer.replace("same_amount","pay"),
            answer.replace("P1","P2"),answer.replace("P2","P3"),answer.replace("true","\"true\""),
            answer.replace(",\"needs_review\":true",""), "broken"))
            assertNull(validator.validate(bad,payload,lines))
        assertNull(validator.validate(answer,payload,lines + lines.first()))
        assertNull(validator.validate(answer,payload,lines,mapOf("P1" to "P2")))
    }

    @Test fun schemaAndSanitizedOnly() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":${JsonPrimitive(answer)}}}]}"""))
            val client = GroqRelationClient(server.url("/v1").toString())
            assertNull(client.requestRelation(payload.copy(sanitizedText = text)))
            assertEquals(answer,client.requestRelation(payload))
            val request = server.takeRequest()
            assertEquals("/v1/chat/completions", request.path)
            val raw = request.body.readUtf8()
            assertFalse(raw.contains("Lan") || raw.contains("Huy") || raw.contains("50000"))
            val body = Json.parseToJsonElement(raw).jsonObject
            assertEquals(payload.sanitizedText,body["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonPrimitive.content)
            val format = body["response_format"]!!.jsonObject
            assertEquals("json_schema",format["type"]!!.jsonPrimitive.content)
            val definition = format["json_schema"]!!.jsonObject
            assertTrue(definition["strict"]!!.jsonPrimitive.boolean)
            val schema = definition["schema"]!!.jsonObject
            assertFalse(schema["additionalProperties"]!!.jsonPrimitive.boolean)
            assertEquals(listOf("target","relation","source","needs_review"),
                schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
        }
    }

    @Test fun noRetry() = runBlocking {
        MockWebServer().use { server ->
            val client = GroqRelationClient(server.url("/proxy").toString())
            for (code in listOf(429,500,503)) {
                server.enqueue(MockResponse().setResponseCode(code).setHeader("Retry-After", "0"))
                assertNull(client.requestRelation(payload))
            }
            assertEquals(3,server.requestCount)
        }
    }

    @Test fun timeout() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("{}").setBodyDelay(5,TimeUnit.SECONDS))
            val client = GroqRelationClient(server.url("/proxy").toString())
            val start = System.nanoTime()
            assertNull(client.requestRelation(payload))
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start) in 2600..4500)
            assertEquals(1,server.requestCount)
        }
    }
}
