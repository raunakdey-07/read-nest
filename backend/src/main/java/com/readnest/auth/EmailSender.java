package com.readnest.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends emails through SMTP when spring.mail.host is set (Gmail app password, Brevo, Amazon SES ...).
 * Without SMTP settings it prints the email in the backend console instead, so you can test on localhost.
 */
@Component
public class EmailSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final ObjectProvider<JavaMailSender> mail;
    private final String host;
    private final String from;

    public EmailSender(ObjectProvider<JavaMailSender> mail, @Value("${spring.mail.host:}") String host,
                       @Value("${app.mail.from:ReadNest <no-reply@readnest.local>}") String from) {
        this.mail = mail;
        this.host = host;
        this.from = from;
    }

    /** true when real emails go out; false = codes are printed in the console (development). */
    public boolean configured() {
        return !host.isBlank() && mail.getIfAvailable() != null;
    }

    public void send(String to, String subject, String text) {
        if (!configured()) {
            log.warn("\n==================== EMAIL (not sent: no SMTP configured) ====================\n"
                    + "To: {}\nSubject: {}\n\n{}\n==============================================================================", to, subject, text);
            return;
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        mail.getObject().send(m);
    }
}
