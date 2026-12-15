package org.snippet.snippet.common.observability

import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DependenciesTest {
    @Test
    fun `everything up is a 200 UP`() {
        val response = DependenciesEndpoint { mapOf("db" to true, "runner" to true) }.status()

        assertEquals(200, response.status)
        assertEquals(mapOf("status" to "UP"), response.body)
    }

    @Test
    fun `any dependency down is a 503 DOWN, without saying which`() {
        val response = DependenciesEndpoint { mapOf("db" to true, "printscript-runner" to false) }.status()

        assertEquals(503, response.status)
        assertEquals(mapOf("status" to "DOWN"), response.body)
    }

    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()

    private fun probe(anyAnswerIsUp: Boolean = false) =
        UpstreamProbe("runner", builder.baseUrl("http://runner").build(), "/health", anyAnswerIsUp)

    @Test
    fun `a probe is up when the service answers 2xx`() {
        server.expect(requestTo("http://runner/health")).andExpect(method(HttpMethod.GET)).andRespond(withSuccess())

        assertTrue(probe().isUp())
    }

    @Test
    fun `a probe is down when the service answers an error`() {
        server.expect(requestTo("http://runner/health")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE))

        assertFalse(probe().isUp())
    }

    @Test
    fun `a probe that takes any answer is up on a 404, because the service is there`() {
        server.expect(requestTo("http://runner/health")).andRespond(withStatus(HttpStatus.NOT_FOUND))

        assertTrue(probe(anyAnswerIsUp = true).isUp())
    }

    @Test
    fun `a probe is down when the service can't be reached`() {
        server
            .expect(requestTo("http://runner/health"))
            .andRespond { throw java.net.ConnectException("refused") }

        assertFalse(probe(anyAnswerIsUp = true).isUp())
    }
}
