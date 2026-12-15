package org.snippet.snippet.snippet

import com.fasterxml.jackson.annotation.JsonValue
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Converter
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Transient
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

/** Snippet metadata. The content is in the Asset Service, under the snippet id. */
@Entity
@Table(name = "snippet")
class Snippet(
    @Id
    val id: UUID,
    var name: String,
    var description: String?,
    var language: String,
    var version: String,
    var extension: String,
    @Column(name = "owner_id")
    val ownerId: String,
    @Column(name = "owner_name")
    val ownerName: String,
    // Only to build it: what is stored is [lintResult] and [processing]
    compliance: Compliance = Compliance.PENDING,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "lint_violations")
    var lintViolations: MutableList<StoredViolation> = mutableListOf(),
    @Column(name = "created_at")
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at")
    var updatedAt: Instant = createdAt,
) {
    /** The result of the last lint: only `compliant` or `not-compliant`, null until there is one. */
    @Convert(converter = ComplianceConverter::class)
    @Column(name = "compliance")
    var lintResult: Compliance? = compliance.takeIf { it.isLintResult }

    /** The state of the job that computes it, apart from the result: it is transient. */
    @Convert(converter = ProcessingConverter::class)
    @Column(name = "processing_status")
    var processing: Processing = Processing.of(compliance)

    /**
     * What the API shows: `pending` or `failed` while the job says so, the lint result otherwise.
     * Setting it splits the value back into the two columns.
     */
    @get:Transient
    var compliance: Compliance
        get() =
            when (processing) {
                Processing.PENDING -> Compliance.PENDING
                Processing.FAILED -> Compliance.FAILED
                Processing.IDLE -> lintResult ?: Compliance.PENDING
            }
        set(value) {
            if (value.isLintResult) lintResult = value
            processing = Processing.of(value)
        }
}

/**
 * A lint violation as stored in `lint_violations`. Mutable with defaults so any
 * Jackson setup Hibernate uses can read it back.
 */
data class StoredViolation(
    var rule: String? = null,
    var message: String = "",
    var line: Int = 1,
    var column: Int = 1,
)

enum class Compliance(
    @get:JsonValue val value: String,
) {
    PENDING("pending"),
    FAILED("failed"),
    NOT_COMPLIANT("not-compliant"),
    COMPLIANT("compliant"),
    ;

    /** `compliant` and `not-compliant` are results of a lint; `pending` and `failed` are states of the job. */
    val isLintResult: Boolean get() = this == NOT_COMPLIANT || this == COMPLIANT

    companion object {
        fun fromValue(value: String): Compliance =
            entries.find { it.value == value } ?: throw IllegalArgumentException("Unknown compliance '$value'")
    }
}

/** Stores [Compliance] with its contract value (`not-compliant`), not the enum name. */
@Converter
class ComplianceConverter : AttributeConverter<Compliance?, String?> {
    override fun convertToDatabaseColumn(attribute: Compliance?): String? = attribute?.value

    override fun convertToEntityAttribute(dbData: String?): Compliance? = dbData?.let(Compliance::fromValue)
}

/** State of the job that lints a snippet (`processing_status`). It is not a property of the snippet. */
enum class Processing(
    val value: String,
) {
    IDLE("idle"),
    PENDING("pending"),
    FAILED("failed"),
    ;

    companion object {
        /** The state that goes with a [Compliance] shown by the API. */
        fun of(compliance: Compliance): Processing =
            when (compliance) {
                Compliance.PENDING -> PENDING
                Compliance.FAILED -> FAILED
                Compliance.COMPLIANT, Compliance.NOT_COMPLIANT -> IDLE
            }

        fun fromValue(value: String): Processing =
            entries.find { it.value == value } ?: throw IllegalArgumentException("Unknown processing status '$value'")
    }
}

@Converter
class ProcessingConverter : AttributeConverter<Processing, String> {
    override fun convertToDatabaseColumn(attribute: Processing): String = attribute.value

    override fun convertToEntityAttribute(dbData: String): Processing = Processing.fromValue(dbData)
}
