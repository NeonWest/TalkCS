package com.talkcs.backend.controller;

import com.talkcs.backend.dto.ChatConversationResponse;
import com.talkcs.backend.dto.ChatMessageResponse;
import com.talkcs.backend.dto.ChatSendRequest;
import com.talkcs.backend.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @GetMapping("/conversations")
    public ResponseEntity<List<ChatConversationResponse>> getConversations() {
        return ResponseEntity.ok(chatService.getConversationsForCurrentUser());
    }

    @PostMapping("/conversations/open/{username}")
    public ResponseEntity<ChatConversationResponse> openConversation(@PathVariable String username) {
        return ResponseEntity.ok(chatService.openConversation(username));
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<List<ChatMessageResponse>> getMessages(@PathVariable Long id) {
        return ResponseEntity.ok(chatService.readMessages(id));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> getUnreadCount() {
        return ResponseEntity.ok(Map.of("count", chatService.getUnreadCountForCurrentUser()));
    }

    @MessageMapping("/chat.send")
    public void send(@Payload ChatSendRequest req, Principal principal) {
        chatService.sendMessage(req.conversationId(), principal.getName(), req.content());
    }
}
