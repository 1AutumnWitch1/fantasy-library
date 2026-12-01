package com.fantasylibrary.persistence.mapper;

import com.fantasylibrary.personal.PersonalModels.Notice;
import com.fantasylibrary.personal.PersonalModels.NoticeCategory;
import com.fantasylibrary.personal.PersonalModels.WatchEvent;
import com.fantasylibrary.community.CommunityModels.MentionLink;
import com.fantasylibrary.community.CommunityModels.MentionUser;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface PersonalMapper {
    @Select("SELECT id FROM fl_account WHERE id = #{userId} AND is_deleted = 0 FOR UPDATE")
    Long lockMember(long userId);

    @Select("SELECT COUNT(*) FROM fl_watch_history WHERE user_id = #{userId}")
    long countHistory(long userId);

    List<WatchEvent> history(@Param("userId") long userId, @Param("offset") long offset, @Param("size") int size);

    long countNotices(@Param("userId") long userId, @Param("unreadOnly") boolean unreadOnly,
                      @Param("category") NoticeCategory category);

    List<Notice> notices(@Param("userId") long userId, @Param("offset") long offset, @Param("size") int size,
                         @Param("category") NoticeCategory category);

    @Update("UPDATE fl_inbox_notice SET read_at = SYSTIMESTAMP WHERE recipient_id = #{userId} AND id = #{id} AND read_at IS NULL")
    void readNotice(@Param("userId") long userId, @Param("id") long id);

    @Update("UPDATE fl_inbox_notice SET read_at = SYSTIMESTAMP WHERE recipient_id = #{userId} AND read_at IS NULL")
    void readAll(long userId);

    void notifyComment(long commentId);

    void notifyLike(@Param("postId") long postId, @Param("actorId") long actorId);

    void notifyCommentLike(@Param("commentId") long commentId, @Param("actorId") long actorId);

    void notifyMentions(@Param("postId") long postId, @Param("commentId") Long commentId,
                        @Param("actorId") long actorId, @Param("recipients") List<Long> recipients);

    List<MentionUser> searchMentionUsers(@Param("viewer") long viewer, @Param("prefix") String prefix);

    List<MentionUser> activeMentionUsers(@Param("ids") List<Long> ids);

    List<MentionLink> postMentions(@Param("ids") List<Long> ids);

    List<MentionLink> commentMentions(@Param("ids") List<Long> ids);

    @Insert("INSERT INTO fl_post_mention (post_id, user_id, display_name) VALUES (#{id}, #{user.id}, #{user.displayName})")
    void addPostMention(@Param("id") long id, @Param("user") MentionUser user);

    @Delete("DELETE FROM fl_post_mention WHERE post_id = #{id} AND user_id = #{user}")
    void removePostMention(@Param("id") long id, @Param("user") long user);

    @Insert("INSERT INTO fl_comment_mention (comment_id, user_id, display_name) VALUES (#{id}, #{user.id}, #{user.displayName})")
    void addCommentMention(@Param("id") long id, @Param("user") MentionUser user);
}
