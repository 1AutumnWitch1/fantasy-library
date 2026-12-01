package com.fantasylibrary.persistence.mapper;

import com.fantasylibrary.account.AccountModels.SavedWork;
import com.fantasylibrary.catalog.model.Catalog.WorkType;
import com.fantasylibrary.persistence.mapper.CatalogMapper.WorkTag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface RecommendationMapper {
    List<WorkMetrics> metrics();

    List<Long> newest(@Param("type") WorkType type, @Param("excludeUser") Long excludeUser,
                      @Param("limit") int limit);

    List<Long> editorial(@Param("type") WorkType type, @Param("excludeUser") Long excludeUser,
                         @Param("limit") int limit);

    List<WorkTag> savedTags(@Param("userId") long userId);

    List<SavedWork> watchedWorks(@Param("userId") long userId);

    List<CandidateTrait> candidateTraits();

    List<Intake> intakeDates(@Param("ids") List<Long> ids);

    record CandidateTrait(long workId, WorkType type, Long tagId) {
    }

    record WorkMetrics(long workId, WorkType type, long favoriteCount, long wishlistCount,
                       long commentCount, long likeCount, long viewCount, long playCount, long downloadCount) {
    }

    record Intake(long workId, String addedAt) {
    }
}
