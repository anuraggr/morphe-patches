/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.reddit.layout.subredditfilter

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.fieldAccess
import app.morphe.patches.reddit.shared.PostElementConstructorFingerprint
import app.morphe.patches.reddit.shared.feedElementFieldFilters
import app.morphe.patches.reddit.shared.feedElementGetLinkIdFingerprint
import app.morphe.patches.reddit.shared.feedElementToStringFingerprint
import com.android.tools.smali.dexlib2.Opcode

/**
 * The public link id method of the base class of all feed elements,
 * which is the superclass of [PostElementConstructorFingerprint].
 */
internal val FeedElementGetLinkIdFingerprint =
    feedElementGetLinkIdFingerprint(PostElementConstructorFingerprint)

/**
 * Main constructor of the post metadata header. The header holds the author name and the
 * details, which are the subreddit name prefixed with r/ in the Home and Popular feeds.
 */
internal object MetadataHeaderElementConstructorFingerprint : Fingerprint(
    classFingerprint = feedElementToStringFingerprint("MetadataHeaderElement"),
    name = "<init>",
    filters = feedElementFieldFilters() + listOf(
        // Created at.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        ),
        // Created at accessibility label.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        ),
        // Author name.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        ),
        // Should show author.
        fieldAccess(
            opcode = Opcode.IPUT_BOOLEAN,
            definingClass = "this",
            location = MatchAfterWithin(3)
        ),
        // Details, which contain the community name prefixed with r/ in the Home and Popular feeds.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        )
    )
)

/**
 * Post of the classic feed layout, which has its own subreddit name field.
 */
internal object ClassicPostElementSubredditNameFingerprint : Fingerprint(
    classFingerprint = feedElementToStringFingerprint("ClassicPostElement"),
    name = "<init>",
    filters = feedElementFieldFilters() + listOf(
        // Icon path.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        ),
        // Color.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            location = MatchAfterWithin(3)
        ),
        // Subreddit name.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
            location = MatchAfterWithin(3)
        )
    )
)
