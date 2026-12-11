package com.roamplan.itinerary;

import com.roamplan.catalog.Place;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Distributes selected places over trip days.
 *
 * <p>Places are grouped by circuit (a cluster of nearby sights) so a day stays in one area where
 * possible, then packed into days with a balanced time budget. Visit length is estimated from the
 * catalogue's free-text duration; travel between stops is a rough allowance (shorter within a
 * circuit). These are planning estimates, not routing.
 */
public final class DayPlanner {

    static final int SAME_CIRCUIT_TRAVEL = 30;
    static final int CROSS_CIRCUIT_TRAVEL = 60;
    static final int LUNCH_MINUTES = 60;
    static final LocalTime LUNCH_FROM = LocalTime.of(12, 30);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private static final Pattern RANGE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[–—-]\\s*(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h\\b|min)");
    private static final Pattern SINGLE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h\\b|min)");

    public record Result(List<ItineraryDay> days, List<String> warnings) {
    }

    private DayPlanner() {
    }

    public static Result plan(List<Place> selected, int dayCount, LocalTime dayStart, LocalTime dayEnd, boolean lunch) {
        if (dayCount < 1) {
            throw new IllegalArgumentException("dayCount must be at least 1");
        }
        if (!dayEnd.isAfter(dayStart.plusHours(2))) {
            throw new IllegalArgumentException("The day must be at least 2 hours long");
        }
        List<String> warnings = new ArrayList<>();

        // 1. keep circuits together, in the order the traveller first picked them
        Map<String, List<Place>> byCircuit = new LinkedHashMap<>();
        for (Place p : new LinkedHashSet<>(selected)) {
            byCircuit.computeIfAbsent(String.valueOf(p.circuit()), k -> new ArrayList<>()).add(p);
        }
        List<Place> ordered = byCircuit.values().stream().flatMap(List::stream).toList();

        // 2. balanced per-day target
        int budget = (int) Duration.between(dayStart, dayEnd).toMinutes() - (lunch ? LUNCH_MINUTES : 0);
        int total = 0;
        for (int i = 0; i < ordered.size(); i++) {
            total += visitMinutes(ordered.get(i).duration());
            if (i > 0) {
                total += travel(ordered.get(i - 1), ordered.get(i));
            }
        }
        int target = Math.min(budget, (int) Math.ceil((double) total / dayCount) + 30);

        // 3. pack
        List<List<ItineraryStop>> days = new ArrayList<>();
        List<LinkedHashSet<String>> circuitsPerDay = new ArrayList<>();
        days.add(new ArrayList<>());
        circuitsPerDay.add(new LinkedHashSet<>());
        LocalTime clock = dayStart;
        int load = 0;
        boolean lunchDone = false;
        Place previous = null;

        for (Place p : ordered) {
            int visit = visitMinutes(p.duration());
            int move = previous == null || days.getLast().isEmpty() ? 0 : travel(previous, p);
            boolean daysLeft = days.size() < dayCount;
            boolean circuitChange = previous != null && !String.valueOf(previous.circuit()).equals(String.valueOf(p.circuit()));
            boolean overTarget = load + move + visit > target;
            boolean overDay = minutesBetween(clock, dayEnd) < move + visit;
            boolean goodBreak = circuitChange && load >= target * 0.6;

            if (!days.getLast().isEmpty() && daysLeft && (overTarget || overDay || goodBreak)) {
                days.add(new ArrayList<>());
                circuitsPerDay.add(new LinkedHashSet<>());
                clock = dayStart;
                load = 0;
                move = 0;
                lunchDone = false;
            }

            if (lunch && !lunchDone && !clock.plusMinutes(move).isBefore(LUNCH_FROM)) {
                days.getLast().add(new ItineraryStop(null, "Lunch break", fmt(clock), LUNCH_MINUTES,
                        "Find a place to eat nearby.", null, false));
                clock = clock.plusMinutes(LUNCH_MINUTES);
                lunchDone = true;
            }

            LocalTime start = roundUpToQuarter(clock.plusMinutes(move));
            days.getLast().add(new ItineraryStop(p.id(), p.name(), fmt(start), visit, null, p.mapQuery(), false));
            circuitsPerDay.getLast().add(String.valueOf(p.circuit()));
            LocalTime finish = start.plusMinutes(visit);
            if (finish.isBefore(start) || finish.isAfter(dayEnd)) {
                warnings.add("Day " + days.size() + " runs past " + fmt(dayEnd) + " — consider adding a day or removing a stop.");
            }
            clock = finish.isBefore(start) ? LocalTime.MAX : finish;
            load += move + visit;
            previous = p;
        }

        List<ItineraryDay> result = new ArrayList<>();
        for (int i = 0; i < dayCount; i++) {
            if (i < days.size()) {
                result.add(new ItineraryDay(i + 1, String.join(" · ", circuitsPerDay.get(i)), days.get(i)));
            } else {
                result.add(new ItineraryDay(i + 1, "Free day", List.of()));
            }
        }
        return new Result(result, warnings.stream().distinct().toList());
    }

    /** Estimate a visit length (minutes) from text such as "60–90 min", "2–3 hours" or "Half day". */
    static int visitMinutes(String duration) {
        if (duration == null || duration.isBlank()) {
            return 90;
        }
        String d = duration.toLowerCase(Locale.ROOT);
        if (d.contains("full day")) {
            return 420;
        }
        if (d.contains("half day") || d.contains("half-day")) {
            return 240;
        }
        Matcher m = RANGE.matcher(d);
        if (m.find()) {
            double avg = (Double.parseDouble(m.group(1)) + Double.parseDouble(m.group(2))) / 2;
            return roundToQuarter(m.group(3).startsWith("min") ? avg : avg * 60);
        }
        m = SINGLE.matcher(d);
        if (m.find()) {
            double v = Double.parseDouble(m.group(1));
            return roundToQuarter(m.group(2).startsWith("min") ? v : v * 60);
        }
        if (d.contains("safari")) {
            return 180;
        }
        return 90;
    }

    private static int travel(Place from, Place to) {
        return String.valueOf(from.circuit()).equals(String.valueOf(to.circuit())) ? SAME_CIRCUIT_TRAVEL : CROSS_CIRCUIT_TRAVEL;
    }

    private static int roundToQuarter(double minutes) {
        return Math.max(15, (int) (Math.round(minutes / 15.0) * 15));
    }

    private static LocalTime roundUpToQuarter(LocalTime t) {
        int extra = (15 - t.getMinute() % 15) % 15;
        LocalTime r = t.withSecond(0).withNano(0).plusMinutes(extra);
        return r.isBefore(t.withSecond(0).withNano(0)) ? LocalTime.of(23, 45) : r;
    }

    private static long minutesBetween(LocalTime a, LocalTime b) {
        return b.isAfter(a) ? Duration.between(a, b).toMinutes() : 0;
    }

    private static String fmt(LocalTime t) {
        return t.format(HH_MM);
    }
}
