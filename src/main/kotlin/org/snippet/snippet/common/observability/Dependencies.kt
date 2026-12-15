package org.snippet.snippet.common.observability

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.actuate.endpoint.annotation.Endpoint
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse
import org.springframework.boot.actuate.health.HealthEndpoint
import org.springframework.boot.actuate.health.Status
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

/**
 * Is each thing this service needs working? `true` means up. Separate from `/health`, which is the
 * container's health check: if a dependency being down made `/health` fail, Swarm would kill and
 * roll back a service that is itself fine.
 */
fun interface DependencyChecks {
    fun results(): Map<String, Boolean>
}

/**
 * `GET /dependencies`: the database, Redis, the Permission Service, the Runner and the Asset Service.
 * Public, so it only says `UP` or `DOWN` (503); which one is down goes to the log.
 */
@Component
@Endpoint(id = "dependencies")
class DependenciesEndpoint(
    private val checks: DependencyChecks,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @ReadOperation
    fun status(): WebEndpointResponse<Map<String, String>> {
        val down = checks.results().filterValues { !it }.keys
        if (down.isEmpty()) return WebEndpointResponse(mapOf("status" to "UP"), 200)
        log.warn("Dependencies down: {}", down.joinToString())
        return WebEndpointResponse(mapOf("status" to "DOWN"), 503)
    }
}

/** A service we call: up if it answers (with [anyAnswerIsUp], any HTTP status counts; otherwise it has to be a 2xx). */
class UpstreamProbe(
    val name: String,
    private val client: RestClient,
    private val path: String,
    private val anyAnswerIsUp: Boolean = false,
) {
    fun isUp(): Boolean =
        try {
            client
                .get()
                .uri(path)
                .retrieve()
                .toBodilessEntity()
            true
        } catch (e: RestClientResponseException) {
            anyAnswerIsUp
        } catch (e: RestClientException) {
            false
        }
}

/** The database and Redis from Spring's own health components, and the services from their probes. */
@Component
class ActuatorDependencyChecks(
    private val health: HealthEndpoint,
    private val probes: List<UpstreamProbe>,
) : DependencyChecks {
    override fun results(): Map<String, Boolean> {
        // A component that isn't there (Redis health switched off in tests) isn't checked
        val own =
            listOf("db", "redis").mapNotNull { name ->
                health.healthForPath(name)?.let { name to (it.status == Status.UP) }
            }
        return (own + probes.map { it.name to it.isUp() }).toMap()
    }
}

@Configuration
class DependencyProbes {
    @Bean
    fun permissionProbe(
        builder: RestClient.Builder,
        @Value("\${services.permission.url}") url: String,
    ) = UpstreamProbe("permission-service", builder.baseUrl(url).build(), "/health")

    @Bean
    fun runnerProbe(
        builder: RestClient.Builder,
        @Value("\${services.runner.url}") url: String,
    ) = UpstreamProbe("printscript-runner", builder.baseUrl(url).build(), "/health")

    // The course's Asset Service has no health endpoint we know of: any answer means it's there
    @Bean
    fun assetProbe(
        builder: RestClient.Builder,
        @Value("\${services.asset.url}") url: String,
    ) = UpstreamProbe("asset-service", builder.baseUrl(url).build(), "/", anyAnswerIsUp = true)
}
