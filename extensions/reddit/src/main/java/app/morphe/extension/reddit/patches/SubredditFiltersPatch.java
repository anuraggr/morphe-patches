/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import androidx.annotation.Nullable;

import com.reddit.domain.model.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.reddit.utils.RegexFilters;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

/**
 * Hides feed posts from subreddits whose names match a regular expression.
 * <p>
 * Old feeds are lists of {@link Link}. Modern feeds are lists of feed elements, and the
 * community of a post is shown by child elements that are created before the feed list is
 * processed. The feed elements are filtered by those child elements. The link of a post is
 * also saved, because some feeds do not show a community element, and because the post that
 * is opened comes from a list of links.
 */
@SuppressWarnings("unused")
public final class SubredditFiltersPatch {
    /**
     * Added to Reddit's feed element base class during patching. The class already has this method.
     */
    public interface FeedElement {
        String getLinkId();
    }

    /**
     * Added to Reddit's post feed element during patching.
     */
    public interface PostElement {
        @Nullable
        List<?> patch_getCommunityChildren();
    }

    /**
     * Added to Reddit's metadata header element during patching.
     */
    public interface CommunityElement {
        @Nullable
        String patch_getAuthorName();

        @Nullable
        String patch_getDetails();
    }

    /**
     * Added to Reddit's classic view post element during patching.
     */
    public interface ClassicPostElement {
        @Nullable
        String patch_getSubredditName();
    }

    private static final String POST_ID_PREFIX = "t3_";

    /**
     * Number of posts to keep the communities of. More than the posts of a feed that are kept loaded.
     */
    private static final int MAX_POSTS = 1000;

    private static final class Post {
        @Nullable
        String community;
        /**
         * If a modern feed shows the post.
         */
        boolean shown;
    }

    /**
     * The most recently created feed posts, by link id.
     */
    private static final Map<String, Post> POSTS = Utils.createSizeRestrictedMap(MAX_POSTS, true);

    private static final RegexFilters REGEX_FILTERS =
            new RegexFilters(Settings.SUBREDDIT_FILTERS, "subreddit filter");

    private SubredditFiltersPatch() {
    }

    /**
     * @return If this patch was included during patching.
     */
    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false;  // Modified during patching.
    }

    private static boolean matches(List<Pattern> patterns, @Nullable String community) {
        if (community == null) return false;

        String name = stripBulletDetails(community);
        if (name.isEmpty()) return false;

        // Allow filters to include, or omit, the r/ prefix.
        String bareName = removeCommunityPrefix(name);
        if (bareName.isEmpty()) return false;

        if (RegexFilters.matchesAny(patterns, name)) return true;
        if (!bareName.equals(name) && RegexFilters.matchesAny(patterns, bareName)) return true;

        // Do not test the same prefixed name twice.
        if (!name.regionMatches(true, 0, "r/", 0, 2)
                && RegexFilters.matchesAny(patterns, "r/" + bareName)) {
            return true;
        }
        return !name.regionMatches(true, 0, "/r/", 0, 3)
                && RegexFilters.matchesAny(patterns, "/r/" + bareName);
    }

    private static String getFullId(String linkId) {
        return linkId.startsWith(POST_ID_PREFIX) ? linkId : POST_ID_PREFIX + linkId;
    }

    @Nullable
    private static String getCommunity(Link link) {
        String community = link.getSubreddit();
        return community == null || community.isEmpty() || isUserCommunity(community)
                ? null
                : community;
    }

    @Nullable
    private static String getCommunity(ClassicPostElement classicPost) {
        String community = classicPost.patch_getSubredditName();
        return community == null || community.isEmpty() || isUserCommunity(community)
                ? null
                : community;
    }

    private static void setCommunity(@Nullable String linkId, @Nullable String community) {
        if (linkId == null || community == null || community.isEmpty()) return;

        synchronized (POSTS) {
            getPost(getFullId(linkId)).community = community;
        }
    }

    private static Post getPost(String linkId) {
        Post post = POSTS.get(linkId);
        if (post == null) {
            post = new Post();
            POSTS.put(linkId, post);
        }
        return post;
    }

    @Nullable
    private static String getCommunity(@Nullable String linkId) {
        if (linkId == null) return null;

        synchronized (POSTS) {
            Post post = POSTS.get(getFullId(linkId));
            return post == null ? null : post.community;
        }
    }

    private static boolean isShown(@Nullable String linkId) {
        if (linkId == null) return false;

        synchronized (POSTS) {
            Post post = POSTS.get(getFullId(linkId));
            return post != null && post.shown;
        }
    }

    private static void setShown(@Nullable String linkId) {
        if (linkId == null) return;

        synchronized (POSTS) {
            getPost(getFullId(linkId)).shown = true;
        }
    }

    private static void markShown(List<?> elements) {
        for (Object element : elements) {
            if (element instanceof FeedElement feedElement) {
                setShown(feedElement.getLinkId());
            }
        }
    }

    /**
     * Old feeds do not include the feed type. A list where every post belongs to the same
     * community is a community page, so its posts must not all be hidden.
     */
    private static boolean areAllFromSameCommunity(List<?> links) {
        String community = null;
        for (Object item : links) {
            if (!(item instanceof Link link) || link.getPromoted()) continue;

            String linkCommunity = getCommunity(link);
            if (linkCommunity == null) continue;

            if (community == null) {
                community = linkCommunity;
            } else if (!community.equalsIgnoreCase(linkCommunity)) {
                return false;
            }
        }
        return community != null;
    }

    /**
     * Injection point. Called when Reddit creates a post model.
     */
    public static void setLink(Link link) {
        try {
            if (REGEX_FILTERS.getPatterns().isEmpty()) return;

            setCommunity(link.getKindWithId(), getCommunity(link));
        } catch (Exception ex) {
            Logger.printException(() -> "setLink failure", ex);
        }
    }

    /**
     * Injection point. Filters the posts of old feeds.
     */
    public static List<?> filterLinks(List<?> links) {
        try {
            List<Pattern> patterns = REGEX_FILTERS.getPatterns();
            if (patterns.isEmpty()) return links;

            // A single post is the post that is opened, such as from a link or a notification.
            if (links.size() <= 1) return links;

            // Old feeds do not include the feed type. A page where every post is from the same
            // community is a community page, and hiding all of its posts would leave it empty.
            if (areAllFromSameCommunity(links)) return links;

            List<Object> filtered = new ArrayList<>(links.size());
            for (Object item : links) {
                if (item instanceof Link link
                        && !isShown(link.getKindWithId())
                        && matches(patterns, getCommunity(link))) {
                    Logger.printDebug(() -> "Hiding post: " + link.getKindWithId());
                    continue;
                }
                filtered.add(item);
            }
            return filtered.size() == links.size() ? links : filtered;
        } catch (Exception ex) {
            Logger.printException(() -> "filterLinks failure", ex);
            return links;
        }
    }

    /**
     * Injection point. Filters each page of the modern feeds.
     *
     * @param feedType Reddit's FeedType enum.
     * @param elements Feed elements of the page.
     */
    public static List<?> filterFeedElements(@Nullable Object feedType, List<?> elements) {
        try {
            List<Pattern> patterns = REGEX_FILTERS.getPatterns();
            if (patterns.isEmpty()) return elements;

            // Do not hide posts while viewing a community or personal list, but keep shown state
            // in sync so secondary link fetches do not remove those posts.
            if (!isFilteredFeed(feedType)) {
                markShown(elements);
                return elements;
            }

            List<Object> filtered = new ArrayList<>(elements.size());
            for (Object element : elements) {
                if (isPostFiltered(patterns, element)) {
                    if (element instanceof FeedElement feedElement) {
                        String linkId = feedElement.getLinkId();
                        Logger.printDebug(() -> "Hiding post: " + linkId);
                    }
                    continue;
                }
                if (element instanceof FeedElement feedElement) {
                    setShown(feedElement.getLinkId());
                }
                filtered.add(element);
            }
            return filtered.size() == elements.size() ? elements : filtered;
        } catch (Exception ex) {
            Logger.printException(() -> "filterFeedElements failure", ex);
            return elements;
        }
    }

    private static boolean isFilteredFeed(@Nullable Object feedType) {
        if (!(feedType instanceof Enum<?> type)) return false;

        return switch (type.name()) {
            // A community page only shows posts of that community. Hiding all of them would
            // leave the page empty, and the user is already browsing that community.
            case "SUBREDDIT", "ENTITY_DETAIL", "ENTITY_CATEGORY", "ARTICLE",
                 // Post details, such as a post opened from a notification.
                 "PDP", "POST_PERSPECTIVES",
                 // Personal and moderation lists, where hiding posts would make them inaccessible.
                 "QUEUE", "SAVED_POSTS", "HISTORY", "SUBMITTED_POSTS" -> false;
            default -> true;
        };
    }

    private static boolean isPostFiltered(List<Pattern> patterns, Object element) {
        if (element instanceof ClassicPostElement classicPost
                && matches(patterns, getCommunity(classicPost))) {
            return true;
        }

        if (element instanceof PostElement post) {
            String community = getCommunity(post);
            if (matches(patterns, community)) {
                return true;
            }
        }

        if (element instanceof FeedElement feedElement) {
            return matches(patterns, getCommunity(feedElement.getLinkId()));
        }
        return false;
    }

    @Nullable
    private static String getCommunity(PostElement post) {
        List<?> children = post.patch_getCommunityChildren();
        if (children == null) return null;

        for (Object child : children) {
            if (child instanceof ClassicPostElement classicPost) {
                String community = getCommunity(classicPost);
                if (community != null) {
                    return community;
                }
            } else if (child instanceof CommunityElement header) {
                String community = getCommunity(header);
                if (community != null && !community.isEmpty()) {
                    return community;
                }
            }
        }
        return null;
    }

    @Nullable
    private static String getCommunity(CommunityElement header) {
        String details = header.patch_getDetails();
        String authorName = header.patch_getAuthorName();

        if (details != null) {
            details = stripBulletDetails(details);
            if (isUserCommunity(details)) {
                // The header shows the author instead of the community, such as in a subreddit feed.
                return null;
            }
            if (isCommunityDetails(details)) {
                return details;
            }
            // A header without a prefix shows the author in some feeds. It is a community only
            // when it differs from the author name.
            if (!details.isEmpty() && (authorName == null
                    || !removeIdentityPrefix(details).equalsIgnoreCase(
                            removeIdentityPrefix(stripBulletDetails(authorName))))) {
                return details;
            }
        }

        if (authorName != null) {
            authorName = stripBulletDetails(authorName);
            if (isCommunityDetails(authorName)) {
                return authorName;
            }
        }
        return null;
    }

    private static String stripBulletDetails(String value) {
        value = value.trim();
        int detailsStart = value.indexOf(" • ");
        return detailsStart >= 0 ? value.substring(0, detailsStart).trim() : value;
    }

    private static boolean isCommunityDetails(String value) {
        return value.regionMatches(true, 0, "r/", 0, 2)
                || value.regionMatches(true, 0, "/r/", 0, 3);
    }

    private static boolean isUserCommunity(@Nullable String value) {
        if (value == null) return false;

        value = value.trim();
        return value.regionMatches(true, 0, "u/", 0, 2)
                || value.regionMatches(true, 0, "/u/", 0, 3)
                || value.regionMatches(true, 0, "u_", 0, 2);
    }

    private static String removeCommunityPrefix(String value) {
        value = value.trim();
        if (value.startsWith("/")) {
            value = value.substring(1);
        }
        if (value.regionMatches(true, 0, "r/", 0, 2)) {
            return value.substring(2);
        }
        return value;
    }

    private static String removeIdentityPrefix(String value) {
        value = removeCommunityPrefix(value);
        if (value.regionMatches(true, 0, "u/", 0, 2)) {
            return value.substring(2);
        }
        return value;
    }
}
