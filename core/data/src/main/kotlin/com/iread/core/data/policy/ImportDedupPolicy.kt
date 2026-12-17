package com.iread.core.data.policy

import com.iread.core.model.Book
import com.iread.core.model.SourceState

sealed interface ImportDecision {

    data class OpenExisting(val bookId: String, val reason: Reason) : ImportDecision {
        enum class Reason { SAME_URI, SAME_URI_PERMISSION_LOST }
    }

    data class SkipDuplicate(val bookId: String) : ImportDecision

    data object ImportNew : ImportDecision
}

object ImportDedupPolicy {

    fun decide(
        sameUriBook: Book?,
        hashMatchBook: Book?,
        incomingSize: Long,
        hashComputed: Boolean,
    ): ImportDecision {
        if (sameUriBook != null) {
            val reason = if (sameUriBook.sourceState == SourceState.OK) {
                ImportDecision.OpenExisting.Reason.SAME_URI
            } else {
                ImportDecision.OpenExisting.Reason.SAME_URI_PERMISSION_LOST
            }
            return ImportDecision.OpenExisting(sameUriBook.id, reason)
        }
        if (hashComputed && hashMatchBook != null && hashMatchBook.fileSize == incomingSize) {
            return ImportDecision.SkipDuplicate(hashMatchBook.id)
        }
        return ImportDecision.ImportNew
    }
}
