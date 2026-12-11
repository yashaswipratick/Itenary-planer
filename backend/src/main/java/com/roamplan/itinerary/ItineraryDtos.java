package com.roamplan.itinerary;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ItineraryDtos {
    private ItineraryDtos() {
    }

    /** Create / replace an itinerary. */
    public record ItineraryRequest(
            @NotBlank @Size(max = 120) String title,
            @NotBlank @Size(max = 80) String destinationId,
            LocalDate startDate,
            @Min(1) @Max(50) Integer travellers,
            @Size(max = 4000) String notes,
            @Valid @NotEmpty @Size(max = 14) List<ItineraryDay> days) {
    }

    /** What clients see. The owner id is never returned; {@code editable} says whether the caller owns it. */
    public record ItineraryResponse(
            UUID id, String destinationId, String title, LocalDate startDate, Integer travellers, String notes,
            List<ItineraryDay> days, Instant createdAt, Instant updatedAt, boolean editable) {

        static ItineraryResponse of(Itinerary i, String callerId) {
            return new ItineraryResponse(i.id(), i.destinationId(), i.title(), i.startDate(), i.travellers(),
                    i.notes(), i.days(), i.createdAt(), i.updatedAt(),
                    callerId != null && callerId.equals(i.ownerId()));
        }
    }

    public record ItineraryListItem(UUID id, String title, String destinationId, LocalDate startDate,
                                    int dayCount, int stopCount, Instant updatedAt) {
        static ItineraryListItem of(ItinerarySummary s) {
            return new ItineraryListItem(s.id(), s.title(), s.destinationId(), s.startDate(),
                    s.dayCount() == null ? 0 : s.dayCount(), s.stopCount() == null ? 0 : s.stopCount(), s.updatedAt());
        }
    }

    /** Ask the server to distribute selected places over days. Nothing is saved. */
    public record PlanRequest(
            @NotBlank String destinationId,
            @NotEmpty @Size(max = 60) List<@NotBlank String> placeIds,
            @Min(1) @Max(14) int dayCount,
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String dayStart,
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String dayEnd,
            Boolean includeLunch) {
    }

    public record PlanResponse(List<ItineraryDay> days, List<String> warnings) {
    }
}
