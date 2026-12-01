package com.fantasylibrary.recommendation;

import com.fantasylibrary.catalog.model.Catalog.WorkType;
import com.fantasylibrary.persistence.mapper.RecommendationMapper.WorkMetrics;
import com.fantasylibrary.recommendation.RecommendationModels.Heat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

@Component
public class HotnessScoring {
    public static final long MAX_SCORE = 1_000;

    private final Weights anime;
    private final Weights game;

    public HotnessScoring(
            @Value("${library.recommendations.anime.play:0.40}") double play,
            @Value("${library.recommendations.anime.comment:0.25}") double comment,
            @Value("${library.recommendations.anime.favorite:0.35}") double animeFavorite,
            @Value("${library.recommendations.game.download:0.35}") double download,
            @Value("${library.recommendations.game.favorite:0.35}") double gameFavorite,
            @Value("${library.recommendations.game.wishlist:0.30}") double wishlist) {
        anime = new Weights(play, animeFavorite, comment);
        game = new Weights(download, gameFavorite, wishlist);
    }

    public List<ScoredWork> rank(List<WorkMetrics> metrics) {
        var maxima = new EnumMap<WorkType, Signals>(WorkType.class);
        for (var work : metrics) {
            maxima.merge(work.type(), Signals.of(work), Signals::max);
        }
        return metrics.stream().map(work -> score(work, maxima.get(work.type())))
                .sorted(Comparator.comparingDouble(ScoredWork::normalizedScore)
                        .thenComparingLong(work -> work.heat().workId()).reversed())
                .toList();
    }

    private ScoredWork score(WorkMetrics work, Signals max) {
        var values = Signals.of(work);
        var weights = work.type() == WorkType.ANIME ? anime : game;
        double result = (weights.primary() * normalize(values.primary(), max.primary())
                + weights.favorite() * normalize(values.favorite(), max.favorite())
                + weights.secondary() * normalize(values.secondary(), max.secondary())) / weights.total();
        var heat = new Heat(work.workId(), Math.round(MAX_SCORE * result), work.favoriteCount(),
                work.wishlistCount(), work.commentCount(), work.likeCount(), work.viewCount(),
                work.playCount(), work.downloadCount());
        return new ScoredWork(work.type(), heat, result);
    }

    private static double normalize(long value, long max) {
        return max == 0 ? 0 : Math.log1p(value) / Math.log1p(max);
    }

    public record ScoredWork(WorkType type, Heat heat, double normalizedScore) {}

    private record Weights(double primary, double favorite, double secondary) {
        Weights {
            if (primary < 0 || favorite < 0 || secondary < 0 || !Double.isFinite(primary + favorite + secondary)
                    || primary + favorite + secondary <= 0) {
                throw new IllegalArgumentException("Recommendation weights must be non-negative with a finite positive sum");
            }
        }

        double total() {
            return primary + favorite + secondary;
        }
    }

    private record Signals(long primary, long favorite, long secondary) {
        static Signals of(WorkMetrics work) {
            return work.type() == WorkType.ANIME
                    ? new Signals(work.playCount(), work.favoriteCount(), work.commentCount())
                    : new Signals(work.downloadCount(), work.favoriteCount(), work.wishlistCount());
        }

        Signals max(Signals other) {
            return new Signals(Math.max(primary, other.primary), Math.max(favorite, other.favorite),
                    Math.max(secondary, other.secondary));
        }
    }
}
