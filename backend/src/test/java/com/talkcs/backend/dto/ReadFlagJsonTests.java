package com.talkcs.backend.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The frontend reads the unread flag as "isRead". */
class ReadFlagJsonTests {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void notificationResponse_serialisesIsRead() {
        JsonNode json = mapper.valueToTree(NotificationResponse.builder().id(1L).message("m").isRead(true).build());
        assertThat(json.has("isRead")).isTrue();
        assertThat(json.get("isRead").asBoolean()).isTrue();
        assertThat(json.has("read")).isFalse();
    }

    @Test
    void chatMessageResponse_serialisesIsRead() {
        JsonNode json = mapper.valueToTree(ChatMessageResponse.builder().id(1L).content("c").isRead(true).build());
        assertThat(json.has("isRead")).isTrue();
        assertThat(json.get("isRead").asBoolean()).isTrue();
        assertThat(json.has("read")).isFalse();
    }
}
