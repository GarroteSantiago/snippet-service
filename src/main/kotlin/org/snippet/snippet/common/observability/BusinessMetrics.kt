package org.snippet.snippet.common.observability

import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

/**
 * Metrics about what users see, which no technical metric shows: a service can answer 200 to every
 * request and still list nothing. They go out with the rest of the metrics (OTLP to New Relic).
 */
@Component
class BusinessMetrics(
    private val registry: MeterRegistry,
) {
    /**
     * One listing: how many snippets the user got. [filtered] is true when they asked for something specific
     * (a name, a language, a compliance, owned or shared): an empty result is expected then. An empty
     * listing with no filter is what a user reports as "my snippets disappeared".
     */
    fun listed(
        count: Long,
        filtered: Boolean,
    ) {
        registry.counter("snippets.listed", "empty", (count == 0L).toString(), "filtered", filtered.toString()).increment()
        registry.summary("snippets.listed.size", "filtered", filtered.toString()).record(count.toDouble())
    }
}
