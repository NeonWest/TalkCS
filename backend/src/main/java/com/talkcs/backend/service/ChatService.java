package com.talkcs.backend.service;

import com.talkcs.backend.dto.ChatConversationResponse;
import com.talkcs.backend.dto.ChatMessageResponse;
import com.talkcs.backend.model.ChatConversation;
import com.talkcs.backend.model.ChatMessage;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.ChatConversationRepository;
import com.talkcs.backend.repository.ChatMessageRepository;
import com.talkcs.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ChatConversationRepository convRepo;
    private final ChatMessageRepository msgRepo;
    private final SimpMessagingTemplate messagingTemplate;
    private final UserRepository userRepository;

    public List<ChatConversationResponse> getConversationsForCurrentUser() {
        return getConversations(currentUser());
    }

    /** Opens (or creates) the conversation of the current user with another user. */
    public ChatConversationResponse openConversation(String username) {
        User me = currentUser();
        User other = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));
        ChatConversation conv = getOrCreate(me, other);
        return toConvResponse(conv, me);
    }

    /** Messages of a conversation of the current user; opening it marks them as read. */
    public List<ChatMessageResponse> readMessages(Long conversationId) {
        User me = currentUser();
        ChatConversation conv = convRepo.findById(conversationId)
                .orElseThrow(() -> new RuntimeException("Conversation not found"));
        if (!isParticipant(conv, me)) throw new AccessDeniedException("Not a participant");
        List<ChatMessageResponse> messages = getMessages(conversationId);
        markRead(conversationId, me);
        return messages;
    }

    public long getUnreadCountForCurrentUser() {
        return getUnreadCount(currentUser());
    }

    /** Sends a message over STOMP; the sender is identified by the e-mail of the principal. */
    public void sendMessage(Long conversationId, String senderEmail, String content) {
        User sender = userRepository.findByEmail(senderEmail)
                .orElseThrow(() -> new RuntimeException("User not found"));
        sendMessage(conversationId, sender, content);
    }

    public ChatConversation getOrCreate(User me, User other) {
        User a = me.getId() < other.getId() ? me : other;
        User b = me.getId() < other.getId() ? other : me;
        return convRepo.findByUserAAndUserB(a, b)
                .orElseGet(() -> convRepo.save(ChatConversation.builder()
                        .userA(a).userB(b).lastMessageAt(LocalDateTime.now()).build()));
    }

    public List<ChatConversationResponse> getConversations(User me) {
        return convRepo.findByUserAOrUserBOrderByLastMessageAtDesc(me, me).stream()
                .map(c -> toConvResponse(c, me))
                .toList();
    }

    public List<ChatMessageResponse> getMessages(Long conversationId) {
        return msgRepo.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .map(this::toMsgResponse)
                .toList();
    }

    public void markRead(Long conversationId, User reader) {
        msgRepo.markReadForConversation(conversationId, reader.getId());
    }

    public long getUnreadCount(User me) {
        return msgRepo.countByRecipientIdAndIsReadFalse(me.getId());
    }

    public void sendMessage(Long conversationId, User sender, String content) {
        ChatConversation conv = convRepo.findById(conversationId)
                .orElseThrow(() -> new RuntimeException("Conversation not found"));

        if (!isParticipant(conv, sender)) throw new AccessDeniedException("Not a participant");

        User recipient = conv.getUserA().getId().equals(sender.getId())
                ? conv.getUserB() : conv.getUserA();

        ChatMessage msg = msgRepo.save(ChatMessage.builder()
                .conversation(conv).sender(sender).recipient(recipient)
                .content(content).sentAt(LocalDateTime.now()).build());

        conv.setLastMessageAt(msg.getSentAt());
        convRepo.save(conv);

        ChatMessageResponse response = toMsgResponse(msg);
        messagingTemplate.convertAndSend("/topic/user/" + recipient.getId() + "/messages", response);
        messagingTemplate.convertAndSend("/topic/user/" + sender.getId() + "/messages", response);
    }

    private boolean isParticipant(ChatConversation conv, User user) {
        return conv.getUserA().getId().equals(user.getId())
                || conv.getUserB().getId().equals(user.getId());
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
    }

    private ChatConversationResponse toConvResponse(ChatConversation c, User me) {
        User other = c.getOtherUser(me);
        List<ChatMessage> msgs = msgRepo.findByConversationIdOrderBySentAtAsc(c.getId());
        String lastMsg = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1).getContent();
        long unread = msgRepo.countByConversationIdAndRecipientIdAndIsReadFalse(c.getId(), me.getId());
        return ChatConversationResponse.builder()
                .id(c.getId()).otherUsername(other.getUsername())
                .lastMessage(lastMsg).lastMessageAt(c.getLastMessageAt())
                .unreadCount(unread).build();
    }

    private ChatMessageResponse toMsgResponse(ChatMessage m) {
        return ChatMessageResponse.builder()
                .id(m.getId()).conversationId(m.getConversation().getId())
                .senderUsername(m.getSender().getUsername())
                .content(m.getContent()).sentAt(m.getSentAt()).isRead(m.isRead()).build();
    }
}
