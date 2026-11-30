package com.talkcs.backend.dto;

import com.talkcs.backend.model.Notification.NotificationType;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;
import java.time.LocalDateTime;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class NotificationResponse {
    private Long id;
    private NotificationType type;
    private String message;
    private String link;
    // Lombok names the getter isRead(), which Jackson would expose as "read".
    @JsonProperty("isRead")
    @Getter(onMethod_ = @JsonProperty("isRead"))
    private boolean isRead;
    private LocalDateTime createdAt;
}
