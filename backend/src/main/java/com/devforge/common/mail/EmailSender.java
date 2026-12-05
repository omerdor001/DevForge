package com.devforge.common.mail;

/**
 * Sends one plain-text email. Implementations: {@link SmtpEmailSender} when SMTP is configured,
 * otherwise {@link LoggingEmailSender}. Tests replace it with a capturing sender.
 */
public interface EmailSender {

    record EmailMessage(String to, String subject, String text) {
    }

    void send(EmailMessage message);
}
