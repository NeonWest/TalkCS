package com.talkcs.backend.service;

import com.resend.Resend;
import com.resend.services.emails.model.CreateEmailOptions;
import com.talkcs.backend.model.Notification;
import com.talkcs.backend.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailServiceTests {

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService();
        ReflectionTestUtils.setField(emailService, "apiKey", "test-key");
        ReflectionTestUtils.setField(emailService, "from", "test@test.com");
        ReflectionTestUtils.setField(emailService, "baseUrl", "http://localhost:5173");
    }

    @Test
    void buildNotificationHtml_includesMessageAndLink() {
        String html = emailService.buildNotificationHtml("Hello world", "/post/1");
        assertThat(html).contains("Hello world");
        assertThat(html).contains("http://localhost:5173/post/1");
    }

    @Test
    void buildNotificationHtml_handlesNullLink() {
        String html = emailService.buildNotificationHtml("msg", null);
        assertThat(html).contains("http://localhost:5173");
    }

    @Test
    void buildDigestHtml_listsAllNotifications() {
        Notification n1 = Notification.builder().message("m1").link("/p/1").build();
        Notification n2 = Notification.builder().message("m2").link("/p/2").build();
        String html = emailService.buildDigestHtml(List.of(n1, n2));
        assertThat(html).contains("m1").contains("m2");
        assertThat(html).contains("2 unread");
    }

    @Test
    void buildNotificationHtml_escapesMessageAndLink() {
        String html = emailService.buildNotificationHtml(
            "<img src=x onerror=alert(1)> & \"quotes\"", "/post/1'><script>alert(1)</script>");
        assertThat(html).doesNotContain("<img").doesNotContain("<script>");
        assertThat(html).contains("&lt;img src=x onerror=alert(1)&gt; &amp; &quot;quotes&quot;");
        // the single quote must not break out of the href='...' attribute
        assertThat(html).contains("href='http://localhost:5173/post/1&#39;&gt;&lt;script&gt;");
    }

    @Test
    void buildDigestHtml_escapesMessagesAndLinks() {
        Notification n = Notification.builder()
            .message("<b>evil</b> mentioned you").link("/p/1' onclick='x").build();
        String html = emailService.buildDigestHtml(List.of(n));
        assertThat(html).doesNotContain("<b>evil</b>").contains("&lt;b&gt;evil&lt;/b&gt; mentioned you");
        assertThat(html).doesNotContain("' onclick='").contains("/p/1&#39; onclick=&#39;x");
    }

    @Test
    void buildDigestHtml_handlesNullMessage() {
        Notification n = Notification.builder().link("/p/1").build();
        assertThat(emailService.buildDigestHtml(List.of(n))).doesNotContain("null");
    }

    @Test
    void sendNotificationEmail_skipsOptedOutRecipient() throws Exception {
        Resend resend = mock(Resend.class, RETURNS_DEEP_STUBS);
        ReflectionTestUtils.setField(emailService, "resend", resend);
        User u = User.builder().email("u@t.com").emailNotificationsEnabled(false).build();

        emailService.sendNotificationEmail(u, "subj", "<p/>");

        verify(resend.emails(), never()).send(any(CreateEmailOptions.class));
    }

    @Test
    void sendTransactionalEmail_ignoresOptOut() throws Exception {
        Resend resend = mock(Resend.class, RETURNS_DEEP_STUBS);
        ReflectionTestUtils.setField(emailService, "resend", resend);
        User u = User.builder().email("u@t.com").emailNotificationsEnabled(false).build();

        emailService.sendTransactionalEmail(u, "Reset", "<p/>");

        verify(resend.emails()).send(any(CreateEmailOptions.class));
    }

    @Test
    void sendNotificationEmail_respectsOptOut() {
        // No exception even when API key invalid because emailNotificationsEnabled=false skips send
        User u = User.builder().email("u@t.com").emailNotificationsEnabled(false).build();
        emailService = new EmailService();
        ReflectionTestUtils.setField(emailService, "apiKey", "k");
        ReflectionTestUtils.setField(emailService, "from", "f@t.com");
        ReflectionTestUtils.setField(emailService, "baseUrl", "http://x");

        // Should not throw — internal try/catch + opt-out guard
        emailService.sendNotificationEmail(u, "subj", "<body/>");
    }
}
