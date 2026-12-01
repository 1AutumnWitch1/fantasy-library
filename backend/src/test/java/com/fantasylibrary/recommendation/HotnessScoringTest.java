package com.fantasylibrary.recommendation;

import com.fantasylibrary.catalog.model.Catalog.WorkType;
import com.fantasylibrary.persistence.mapper.RecommendationMapper.WorkMetrics;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.fantasylibrary.catalog.model.Catalog.WorkType.ANIME;
import static com.fantasylibrary.catalog.model.Catalog.WorkType.GAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HotnessScoringTest {
    private final HotnessScoring scoring = new HotnessScoring(0.40, 0.25, 0.35, 0.35, 0.35, 0.30);

    @Test
    void appliesIndependentTypesAndOnlyTheSpecifiedMetrics() {
        var ranked = scoring.rank(List.of(
                metrics(1, ANIME, 0, 99, 0, 10, 500),
                metrics(2, ANIME, 0, 0, 5, 0, 0),
                metrics(3, ANIME, 3, 0, 0, 0, 0),
                metrics(4, GAME, 0, 0, 99, 10_000, 10),
                metrics(5, GAME, 8, 0, 0, 0, 0),
                metrics(6, GAME, 0, 3, 0, 0, 0),
                metrics(7, ANIME, 0, 0, 0, 0, 0)));

        assertThat(ranked).extracting(work -> work.heat().workId())
                .containsExactly(1L, 5L, 4L, 3L, 6L, 2L, 7L);
        assertThat(ranked).extracting(work -> work.heat().score())
                .containsExactly(400L, 350L, 350L, 350L, 300L, 250L, 0L);
    }

    @Test
    void normalizesWithLog1pBeforeApplyingWeights() {
        var ranked = scoring.rank(List.of(metrics(1, ANIME, 4, 0, 8, 99, 0),
                metrics(2, ANIME, 2, 0, 2, 9, 0)));
        assertThat(ranked.getFirst().normalizedScore()).isCloseTo(1.0, within(1e-12));
        double expected = 0.40 * Math.log(10) / Math.log(100)
                + 0.25 * Math.log(3) / Math.log(9) + 0.35 * Math.log(3) / Math.log(5);
        assertThat(ranked.getLast().normalizedScore()).isCloseTo(expected, within(1e-12));
    }

    private static WorkMetrics metrics(long id, WorkType type, long favorites, long wishlist, long comments,
                                       long plays, long downloads) {
        return new WorkMetrics(id, type, favorites, wishlist, comments, 100_000, 100_000, plays, downloads);
    }
}
