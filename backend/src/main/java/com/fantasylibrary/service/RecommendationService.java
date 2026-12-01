package com.fantasylibrary.service;

import com.fantasylibrary.account.AccountModels.SavedWork;
import com.fantasylibrary.catalog.model.Catalog.WorkType;
import com.fantasylibrary.catalog.model.CatalogProblem;
import com.fantasylibrary.persistence.mapper.CommunityMapper;
import com.fantasylibrary.persistence.mapper.RecommendationMapper;
import com.fantasylibrary.persistence.mapper.RecommendationMapper.CandidateTrait;
import com.fantasylibrary.recommendation.HotnessScoring;
import com.fantasylibrary.recommendation.HotnessScoring.ScoredWork;
import com.fantasylibrary.recommendation.PreferenceScoring;
import com.fantasylibrary.recommendation.PreferenceScoring.Match;
import com.fantasylibrary.recommendation.RecommendationModels.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class RecommendationService {
    private static final int PICKS = 4;
    private static final int RANKS = 5;

    private final ObjectProvider<RecommendationMapper> recommendations;
    private final ObjectProvider<CommunityMapper> forums;
    private final CatalogService catalog;
    private final CollectionService collections;
    private final HotnessScoring hotness;
    private final long cacheNanos;
    private Snapshot cached;

    public RecommendationService(ObjectProvider<RecommendationMapper> recommendations, ObjectProvider<CommunityMapper> forums,
                                 CatalogService catalog, CollectionService collections, HotnessScoring hotness,
                                 @Value("${library.recommendations.cache-seconds:60}") long cacheSeconds) {
        this.recommendations = recommendations;
        this.forums = forums;
        this.catalog = catalog;
        this.collections = collections;
        this.hotness = hotness;
        this.cacheNanos = Duration.ofSeconds(cacheSeconds).toNanos();
    }

    public Feed feed(WorkType type, Long userId) {
        var mapper = recommendations.getIfAvailable();
        var community = forums.getIfAvailable();
        if (mapper == null || community == null) {
            throw new CatalogProblem(CatalogProblem.Reason.DATABASE_UNAVAILABLE);
        }

        var snapshot = snapshot(mapper);
        var ranked = snapshot.ranking().stream()
                .filter(item -> (type == null || item.type() == type) && item.normalizedScore() > 0)
                .toList();
        var popular = ranked.stream().limit(RANKS).map(ScoredWork::heat).toList();
        var newest = mapper.newest(type, null, PICKS);
        var history = new ArrayList<SavedWork>();
        if (userId != null) {
            history.addAll(collections.list(userId));
            history.addAll(mapper.watchedWorks(userId));
        }
        var matches = new ArrayList<Match>();
        if (PreferenceScoring.hasHistory(history)) {
            var candidates = type == null ? snapshot.traits() : snapshot.traits().stream()
                    .filter(trait -> trait.type() == type).toList();
            matches.addAll(PreferenceScoring.top(history, mapper.savedTags(userId), candidates, snapshot.scores(), PICKS));
        }

        Mode mode = matches.isEmpty() ? Mode.POPULAR : Mode.PERSONALIZED;
        var excluded = history.stream().map(SavedWork::workId).collect(Collectors.toSet());
        matches.forEach(match -> excluded.add(match.workId()));
        ranked.stream().filter(item -> !excluded.contains(item.heat().workId())).limit(PICKS - matches.size())
                .map(item -> new Match(item.heat().workId(), item.heat().score(), item.type() == WorkType.ANIME
                        ? "按有效播放、评论和追番人数综合上榜" : "按完成下载、收藏和愿望单人数综合上榜"))
                .forEach(matches::add);
        if (matches.isEmpty()) {
            var editorial = mapper.editorial(type, userId, PICKS);
            if (editorial.isEmpty()) {
                var recentPicks = userId == null ? newest : mapper.newest(type, userId, PICKS);
                recentPicks.stream().map(id -> new Match(id, 0, "新近入库的作品")).forEach(matches::add);
            } else {
                editorial.stream().map(id -> new Match(id, 0, "由馆员选入荐读目录")).forEach(matches::add);
            }
            mode = matches.isEmpty() ? Mode.EMPTY : Mode.EDITORIAL;
        }

        var ids = new LinkedHashSet<Long>();
        matches.forEach(match -> ids.add(match.workId()));
        popular.forEach(heat -> ids.add(heat.workId()));
        ids.addAll(newest);
        var works = catalog.summaries(List.copyOf(ids));
        var dates = ids.isEmpty() ? List.<RecommendationMapper.Intake>of() : mapper.intakeDates(List.copyOf(ids));
        var entries = dates.stream().filter(date -> works.containsKey(date.workId()))
                .collect(Collectors.toMap(RecommendationMapper.Intake::workId, date -> {
                    var work = works.get(date.workId());
                    return new WorkEntry(work.work(), work.tags(), date.addedAt());
                }));

        var picks = matches.stream().filter(match -> entries.containsKey(match.workId()))
                .map(match -> new Recommendation(entries.get(match.workId()), match.reason())).toList();
        var ranking = popular.stream().filter(heat -> entries.containsKey(heat.workId()))
                .map(heat -> new RankedWork(entries.get(heat.workId()), heat)).toList();
        var recent = newest.stream().map(entries::get).filter(Objects::nonNull).toList();
        return new Feed(picks.isEmpty() ? Mode.EMPTY : mode, picks, ranking, recent,
                community.activePosts(type, PICKS));
    }

    private synchronized Snapshot snapshot(RecommendationMapper mapper) {
        if (cached == null || System.nanoTime() - cached.refreshedAt() >= cacheNanos) {
            var ranking = hotness.rank(mapper.metrics());
            var scores = ranking.stream().collect(Collectors.toUnmodifiableMap(
                    item -> item.heat().workId(), ScoredWork::normalizedScore));
            cached = new Snapshot(System.nanoTime(), ranking, scores, List.copyOf(mapper.candidateTraits()));
        }
        return cached;
    }

    private record Snapshot(long refreshedAt, List<ScoredWork> ranking, Map<Long, Double> scores,
                            List<CandidateTrait> traits) {}
}
