package com.devnest.recipe.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * 운영(prod) 발송 구현: devnest.co.kr 스마트워크 SMTP로 재설정 안내 메일을 보낸다.
 * SMTP 접속 정보는 spring.mail.*(환경변수 MAIL_HOST/MAIL_USERNAME/MAIL_PASSWORD)로 주입한다.
 * 주의: 이 VM에서는 실제 SMTP 발송을 검증하지 않았다 — 운영 배포 시 실발송 확인이 필요하다.
 * 메일 템플릿 문구는 상세 설계에서 미확정이라 최소 본문으로 두고, 확정 시 이 클래스만 고친다.
 */
@Component
@Profile("prod")
public class SmtpPasswordResetMailSender implements PasswordResetMailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final String baseUrl;
    private final long ttlMinutes;

    public SmtpPasswordResetMailSender(JavaMailSender mailSender,
                                       @Value("${app.mail.from}") String from,
                                       @Value("${app.mail.password-reset-base-url}") String baseUrl,
                                       @Value("${app.auth.password-reset-ttl-minutes:30}") long ttlMinutes) {
        this.mailSender = mailSender;
        this.from = from;
        this.baseUrl = baseUrl;
        this.ttlMinutes = ttlMinutes;
    }

    @Override
    public void sendPasswordResetMail(String toEmail, String rawToken) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toEmail);
        message.setSubject("[레시피 저장 앱] 비밀번호 재설정 안내");
        message.setText("""
                비밀번호 재설정을 요청하셨습니다.
                아래 링크에서 %d분 안에 새 비밀번호를 설정하세요.

                %s/password-reset?token=%s

                요청한 적이 없다면 이 메일을 무시하세요.
                """.formatted(ttlMinutes, baseUrl, rawToken));
        mailSender.send(message);
    }
}
