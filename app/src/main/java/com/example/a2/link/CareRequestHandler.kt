package com.example.a2.link

import com.example.a2.care.CareRepository

/**
 * What the phone does with a skin-care or supplements request from the desktop: the desktop's earlier record is folded in first (once,
 * when the two are joined), then its changes are made — each one only if the phone hasn't changed the same thing since the moment the
 * desktop made it ([LinkCareRequest.madeAtMillis]) — and the answer is the record as the phone now holds it. A plain function of the
 * repository, so it is unit-tested; the Desktop link host just calls it.
 */
fun handleCareRequest(repository: CareRepository, request: LinkCareRequest): LinkEditReply {
    request.mergeCare?.let { repository.mergeIn(it) }
    if (request.commands.isNotEmpty()) repository.apply(request.commands, request.madeAtMillis)
    return LinkEditReply(ok = true, care = repository.wire())
}
