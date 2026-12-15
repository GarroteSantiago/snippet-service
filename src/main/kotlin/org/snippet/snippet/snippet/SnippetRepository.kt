package org.snippet.snippet.snippet

import org.springframework.data.jpa.domain.Specification
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import java.util.UUID

interface SnippetRepository :
    JpaRepository<Snippet, UUID>,
    JpaSpecificationExecutor<Snippet> {
    fun findAllByOwnerId(ownerId: String): List<Snippet>
}

/** Filters of the listing (US-05). Null means "don't filter". */
data class SnippetFilter(
    val name: String? = null,
    val language: String? = null,
    val compliance: Compliance? = null,
)

object SnippetSpecs {
    /** Snippets among [ids] that match [filter]; the name matches if it contains the text, ignoring case. */
    fun accessible(
        ids: Collection<UUID>,
        filter: SnippetFilter,
    ): Specification<Snippet> =
        Specification { root, _, cb ->
            val predicates =
                buildList {
                    add(root.get<UUID>("id").`in`(ids))
                    filter.name?.takeIf { it.isNotBlank() }?.let {
                        add(cb.like(cb.lower(root.get("name")), "%${escapeLike(it.lowercase())}%", '\\'))
                    }
                    filter.language?.let { add(cb.equal(root.get<String>("language"), it)) }
                    filter.compliance?.let { add(withCompliance(it, root, cb)) }
                }
            cb.and(*predicates.toTypedArray())
        }

    // `pending` and `failed` are the state of the job; the others are the result, valid only when no job is running
    private fun withCompliance(
        compliance: Compliance,
        root: jakarta.persistence.criteria.Root<Snippet>,
        cb: jakarta.persistence.criteria.CriteriaBuilder,
    ) = if (compliance.isLintResult) {
        cb.and(
            cb.equal(root.get<Processing>("processing"), Processing.IDLE),
            cb.equal(root.get<Compliance>("lintResult"), compliance),
        )
    } else {
        cb.equal(root.get<Processing>("processing"), Processing.of(compliance))
    }

    // So `%` and `_` typed by the user are matched literally
    private fun escapeLike(text: String): String =
        text
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
}
