package com.talkcs.backend.service;

import com.resend.Resend;
import com.resend.services.emails.model.CreateEmailOptions;
import com.talkcs.backend.model.Notification;
import com.talkcs.backend.model.User;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.util.List;

@Slf4j
@Service
public class EmailService {

    @Value("${resend.api-key}")
    private String apiKey;

    @Value("${app.mail.from}")
    private String from;

    @Value("${app.base-url}")
    private String baseUrl;

    private Resend resend;

    @PostConstruct
    void init() {
        resend = new Resend(apiKey);
    }

    /** Optional notification email: skipped when the recipient turned email notifications off. */
    public void sendNotificationEmail(User recipient, String subject, String htmlBody) {
        if (!recipient.isEmailNotificationsEnabled()) return;
        send(recipient.getEmail(), subject, htmlBody);
    }

    /**
     * Transactional email (e.g. password reset): always sent, regardless of the recipient's
     * notification preference, because the user explicitly asked for it.
     */
    public void sendTransactionalEmail(User recipient, String subject, String htmlBody) {
        send(recipient.getEmail(), subject, htmlBody);
    }

    /** Transactional email to an address that has no account yet (registration confirmation). */
    public void sendTransactionalEmailTo(String address, String subject, String htmlBody) {
        send(address, subject, htmlBody);
    }

    private void send(String address, String subject, String htmlBody) {
        CreateEmailOptions options = CreateEmailOptions.builder()
                .from("TalkCS <" + from + ">")
                .to(address)
                .subject(subject)
                .html(htmlBody)
                .build();
        try {
            resend.emails().send(options);
        } catch (Exception e) {
            log.warn("Failed to send email to {}: {}", address, e.getMessage());
        }
    }

    public String buildNotificationHtml(String message, String link) {
        return "<div style='font-family:sans-serif;max-width:600px'>"
                + "<h2 style='color:#ea580c'>TalkCS</h2>"
                + "<p>" + escape(message) + "</p>"
                + "<a href='" + escape(fullLink(link)) + "' style='color:#ea580c'>View on TalkCS →</a>"
                + "</div>";
    }

    public String buildDigestHtml(List<Notification> notifications) {
        StringBuilder sb = new StringBuilder(
                "<div style='font-family:sans-serif;max-width:600px'>"
                + "<h2 style='color:#ea580c'>TalkCS — Your Daily Digest</h2>"
                + "<p>You have " + notifications.size() + " unread notification(s):</p><ul>");
        for (Notification n : notifications) {
            sb.append("<li><a href='").append(escape(fullLink(n.getLink()))).append("' style='color:#ea580c'>")
              .append(escape(n.getMessage())).append("</a></li>");
        }
        sb.append("</ul></div>");
        return sb.toString();
    }

    private String fullLink(String link) {
        return link != null ? baseUrl + link : baseUrl;
    }

    private static String escape(String text) {
        return text == null ? "" : HtmlUtils.htmlEscape(text);
    }
}
