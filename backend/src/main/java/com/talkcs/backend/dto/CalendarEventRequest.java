package com.talkcs.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.*;
import java.time.LocalDate;

@Data @NoArgsConstructor @AllArgsConstructor
public class CalendarEventRequest {
    @Size(max = 255)
    private String title;
    @Size(max = 255)
    private String description;
    private LocalDate startDate;
    private LocalDate endDate;
    private Long categoryId;
    private String eventType;
}
