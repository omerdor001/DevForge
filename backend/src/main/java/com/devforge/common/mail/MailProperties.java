package com.devforge.common.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code devforge.mail.*}.
 *
 * @param from     sender address for outgoing mail
 * @param baseUrl  public URL of the app, used to build links in emails
 * @param logLinks without SMTP, log the full message (including links) so local development works;
 *                 never enable this in production
 */
@ConfigurationProperties(prefix = "devforge.mail")
public record MailProperties(
        @DefaultValue("DevForge <no-reply@localhost>") String from,
        @DefaultValue("http://localhost:3000") String baseUrl,
        @DefaultValue("false") boolean logLinks) {
}
