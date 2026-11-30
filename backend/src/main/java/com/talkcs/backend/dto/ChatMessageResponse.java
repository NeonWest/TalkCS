package com.talkcs.backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;
import java.time.LocalDateTime;

@Data @Builder
public class ChatMessageResponse {
    private Long id;
    private Long conversationId;
    private String senderUsername;
    private String content;
    private LocalDateTime sentAt;
    // Lombok names the getter isRead(), which Jackson would expose as "read".
    @JsonProperty("isRead")
    @Getter(onMethod_ = @JsonProperty("isRead"))
    private boolean isRead;
}
