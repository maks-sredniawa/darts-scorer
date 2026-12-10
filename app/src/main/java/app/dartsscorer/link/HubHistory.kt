package app.dartsscorer.link

/** What a Hub keeps of its Visits (ADR-0010, decision 7); its Room half is `data/VisitStore.kt`. */
interface HubHistory {
    /**
     * The Visit's row, before its `VISIT` is sent, so a correction that answers it finds it. False when
     * this id is already held, its `VISIT_PUSH` having come first, and that copy stays.
     */
    suspend fun read(visit: Frame.Visit): Boolean

    /**
     * A `TAKE`'s later `VISIT`: while the Remote has not corrected the Visit, it moves to the Photo that
     * now scores, its reading as revision 0. True when it moved.
     */
    suspend fun rescore(visit: Frame.Visit): Boolean

    /**
     * Each Photo's files then its row, once the `VISIT` has gone: [jpegs] in [visit]'s Photo order, null
     * for a Photo not to keep, already kept or never sent.
     */
    suspend fun keepPhotos(
        visit: Frame.Visit,
        jpegs: List<ByteArray?>,
    )

    /** The revision held after [edit], or [UNKNOWN_REVISION] for a Visit this Hub does not hold. */
    suspend fun edit(edit: Frame.VisitEdit): Int

    /** A Visit read on the Remote: stored once however often it is pushed, a higher revision replacing its Darts. The revision held. */
    suspend fun push(push: Frame.VisitPush): Int

    /** Newest first, read before [before] in epoch ms. */
    suspend fun page(
        before: Long,
        limit: Int,
    ): List<HistoryVisit>

    /** The Photo's JPEG or its thumbnail's, null once its files are gone. */
    suspend fun photo(
        photoId: String,
        thumbnail: Boolean,
    ): ByteArray?

    /** The Visit's Photos' files, then its rows. */
    suspend fun delete(visitId: String)
}

/** A Remote's Visits read while its Hub was away (ADR-0010, decision 9), sent as `VISIT_PUSH` when it is back. */
interface VisitOutbox {
    suspend fun waiting(): List<Frame.VisitPush>

    /** The Hub's `ACK` named [visitId]: that waiting Visit, and only that one, is deleted here. */
    suspend fun delivered(visitId: String)
}
