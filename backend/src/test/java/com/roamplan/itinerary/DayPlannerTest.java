package com.roamplan.itinerary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roamplan.catalog.Place;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class DayPlannerTest {

    private static Place place(String id, String circuit, String duration) {
        return new Place(id, "coorg", id, "area", circuit, List.of(), null, duration, null, null, null,
                null, null, null, id + " query", null, List.of(), List.of(), null, null, null);
    }

    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final LocalTime SIX = LocalTime.of(18, 0);

    @Test
    void parsesFreeTextDurations() {
        assertThat(DayPlanner.visitMinutes("60–90 min")).isEqualTo(75);
        assertThat(DayPlanner.visitMinutes("2–3 hours")).isEqualTo(150);
        assertThat(DayPlanner.visitMinutes("15–30 min")).isEqualTo(30); // 22.5 rounds to nearest quarter
        assertThat(DayPlanner.visitMinutes("1.5–2.5 hours")).isEqualTo(120);
        assertThat(DayPlanner.visitMinutes("45 min")).isEqualTo(45);
        assertThat(DayPlanner.visitMinutes("Half day")).isEqualTo(240);
        assertThat(DayPlanner.visitMinutes("Plan around a safari slot")).isEqualTo(180);
        assertThat(DayPlanner.visitMinutes(null)).isEqualTo(90);
    }

    @Test
    void keepsCircuitsTogetherAndSpreadsOverDays() {
        var picks = List.of(
                place("a1", "A", "2 hours"), place("b1", "B", "2 hours"),
                place("a2", "A", "2 hours"), place("b2", "B", "2 hours"));

        var result = DayPlanner.plan(picks, 2, NINE, SIX, false);

        assertThat(result.days()).hasSize(2);
        assertThat(result.days().get(0).stops()).extracting(ItineraryStop::placeId).containsExactly("a1", "a2");
        assertThat(result.days().get(1).stops()).extracting(ItineraryStop::placeId).containsExactly("b1", "b2");
        assertThat(result.days().get(0).title()).isEqualTo("A");
        assertThat(result.days().get(0).stops().get(0).startTime()).isEqualTo("09:00");
        assertThat(result.days().get(0).stops().get(1).startTime()).isEqualTo("11:30"); // 2h visit + 30 min travel
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void insertsLunchAroundMidday() {
        var picks = List.of(place("a1", "A", "3 hours"), place("a2", "A", "2 hours"));

        var stops = DayPlanner.plan(picks, 1, NINE, SIX, true).days().getFirst().stops();

        assertThat(stops).extracting(ItineraryStop::name).containsExactly("a1", "Lunch break", "a2");
        assertThat(stops.get(1).startTime()).isEqualTo("12:00");
        assertThat(stops.get(2).startTime()).isEqualTo("13:30");
    }

    @Test
    void warnsWhenTheLastDayOverflowsAndPadsFreeDays() {
        var many = List.of(place("x1", "X", "4 hours"), place("x2", "X", "4 hours"), place("x3", "X", "4 hours"));

        var overflow = DayPlanner.plan(many, 1, NINE, SIX, false);
        assertThat(overflow.days().getFirst().stops()).hasSize(3);
        assertThat(overflow.warnings()).isNotEmpty();

        var roomy = DayPlanner.plan(List.of(place("y", "Y", "1 hour")), 3, NINE, SIX, false);
        assertThat(roomy.days()).extracting(ItineraryDay::title).containsExactly("Y", "Free day", "Free day");
    }

    @Test
    void rejectsInvalidInput() {
        assertThatThrownBy(() -> DayPlanner.plan(List.of(), 0, NINE, SIX, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DayPlanner.plan(List.of(), 1, NINE, LocalTime.of(10, 0), false)).isInstanceOf(IllegalArgumentException.class);
    }
}
