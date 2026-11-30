package com.talkcs.backend.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChatConversationTests {

    private final User alice = User.builder().id(1L).username("alice").build();
    private final User bob = User.builder().id(2L).username("bob").build();
    private final ChatConversation conversation = ChatConversation.builder().userA(alice).userB(bob).build();

    @Test
    void getOtherUser_forUserA_returnsUserB() {
        assertThat(conversation.getOtherUser(alice)).isSameAs(bob);
    }

    @Test
    void getOtherUser_forUserB_returnsUserA() {
        assertThat(conversation.getOtherUser(User.builder().id(2L).build())).isSameAs(alice);
    }
}
