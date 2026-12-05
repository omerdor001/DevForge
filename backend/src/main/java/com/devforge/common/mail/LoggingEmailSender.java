package com.devforge.common.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback when no SMTP server is configured. By default it records only that a message was
 * dropped. With {@code devforge.mail.log-links=true} (local development) it logs the whole
 * message so verification and reset links can be followed from the console.
 */
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    private final boolean logContent;

    public LoggingEmailSender(boolean logContent) {
        this.logContent = logContent;
    }

    @Override
    public void send(EmailMessage message) {
        if (logContent) {
            log.info("Email (SMTP not configured, development only) to={} subject={}\n{}", message.to(),
                    message.subject(), message.text());
        } else {
            log.warn("Email not sent: SMTP is not configured (subject={})", message.subject());
        }
    }
}
