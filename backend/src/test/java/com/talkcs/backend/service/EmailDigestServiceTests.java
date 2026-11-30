package com.talkcs.backend.service;

import com.talkcs.backend.model.Notification;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.NotificationRepository;
import com.talkcs.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailDigestServiceTests {

    @Mock private UserRepository userRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private EmailService emailService;
    @InjectMocks private EmailDigestService emailDigestService;

    @Test
    void sendDailyDigests_skipsUsersWithoutNotifications() {
        User optIn = User.builder().id(1L).email("a@t.com").username("a").emailNotificationsEnabled(true).build();
        when(userRepository.findAll()).thenReturn(List.of(optIn));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());

        emailDigestService.sendDailyDigests();

        verify(emailService, never()).sendNotificationEmail(any(), any(), any());
    }

    @Test
    void sendDailyDigests_sendsForUsersWithRecentUnread() {
        User u = User.builder().id(1L).email("a@t.com").username("a").emailNotificationsEnabled(true).build();
        Notification n = Notification.builder().message("x").createdAt(LocalDateTime.now().minusHours(1))
            .recipient(u).build();
        when(userRepository.findAll()).thenReturn(List.of(u));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(n));
        when(emailService.buildDigestHtml(any())).thenReturn("<html/>");

        emailDigestService.sendDailyDigests();

        verify(emailService).sendNotificationEmail(eq(u), any(), eq("<html/>"));
    }

    @Test
    void sendDailyDigests_skipsOptedOut() {
        User u = User.builder().id(1L).emailNotificationsEnabled(false).build();
        when(userRepository.findAll()).thenReturn(List.of(u));

        emailDigestService.sendDailyDigests();
        verify(emailService, never()).sendNotificationEmail(any(), any(), any());
    }

    // 2026-11-30 is a Monday
    private static final LocalDateTime MONDAY_8AM = LocalDateTime.of(2026, 11, 30, 8, 0);
    private static final LocalDateTime TUESDAY_8AM = MONDAY_8AM.plusDays(1);
    private static final LocalDateTime SATURDAY_NOON = LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void windowStart_mondayCoversWeekendBackToFriday() {
        assertThat(EmailDigestService.windowStart(MONDAY_8AM)).isEqualTo(LocalDateTime.of(2026, 11, 27, 8, 0));
        assertThat(EmailDigestService.windowStart(TUESDAY_8AM)).isEqualTo(MONDAY_8AM);
    }

    @Test
    void sendDailyDigests_onMondayIncludesWeekendNotifications() {
        User u = User.builder().id(1L).email("a@t.com").username("a").emailNotificationsEnabled(true).build();
        Notification weekend = Notification.builder().message("sat").createdAt(SATURDAY_NOON).recipient(u).build();
        when(userRepository.findAll()).thenReturn(List.of(u));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(weekend));
        when(emailService.buildDigestHtml(List.of(weekend))).thenReturn("<html/>");

        emailDigestService.sendDailyDigests(MONDAY_8AM);

        verify(emailService).sendNotificationEmail(eq(u), any(), eq("<html/>"));
    }

    @Test
    void sendDailyDigests_onTuesdayExcludesOlderThan24h() {
        User u = User.builder().id(1L).email("a@t.com").username("a").emailNotificationsEnabled(true).build();
        Notification weekend = Notification.builder().message("sat").createdAt(SATURDAY_NOON).recipient(u).build();
        when(userRepository.findAll()).thenReturn(List.of(u));
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(weekend));

        emailDigestService.sendDailyDigests(TUESDAY_8AM);

        verify(emailService, never()).sendNotificationEmail(any(), any(), any());
    }
}
