package com.devforge.common.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Chooses the email sender: SMTP when {@code SMTP_HOST} is set, otherwise the logging fallback.
 * Mail is sent on a small executor after the transaction commits, so SMTP latency never slows a
 * request.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
public class MailConfig {

    public static final String EXECUTOR = "mailExecutor";
    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

    @Bean
    @ConditionalOnMissingBean(EmailSender.class)
    EmailSender emailSender(ObjectProvider<JavaMailSender> javaMailSender, MailProperties properties) {
        JavaMailSender smtp = javaMailSender.getIfAvailable();
        // Boot creates a sender whenever spring.mail.host is present, even when SMTP_HOST is empty.
        if (smtp instanceof JavaMailSenderImpl impl && impl.getHost() != null && !impl.getHost().isBlank()) {
            return new SmtpEmailSender(smtp, properties.from());
        }
        log.warn("SMTP is not configured (SMTP_HOST); verification and password-reset emails will {}",
                properties.logLinks() ? "be written to the log (development mode)" : "not be sent");
        return new LoggingEmailSender(properties.logLinks());
    }

    @Bean(name = EXECUTOR)
    ThreadPoolTaskExecutor mailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("mail-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
