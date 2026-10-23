package com.devnest.recipe.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 기본(dev/test) 스텁: 실제 메일을 보내지 않는다.
 * 발송 사실만 로그에 남기고(토큰 원문은 로그에 남기지 않음), 보낸 메일을 메모리에 보관해
 * 통합 테스트가 재설정 흐름을 끝까지 검증할 수 있게 한다. prod 프로필에서는
 * SmtpPasswordResetMailSender가 이 자리를 대신한다 — 즉 이 스텁이 "실제 발송이 아닌 지점"이다.
 */
@Component
@Profile("!prod")
public class LoggingPasswordResetMailSender implements PasswordResetMailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetMailSender.class);

    /** 테스트 검증용 발송 기록. 운영 프로필에서는 이 빈 자체가 존재하지 않는다. */
    public record SentMail(String toEmail, String rawToken) {
    }

    private final List<SentMail> sentMails = new CopyOnWriteArrayList<>();

    @Override
    public void sendPasswordResetMail(String toEmail, String rawToken) {
        sentMails.add(new SentMail(toEmail, rawToken));
        log.info("비밀번호 재설정 메일 발송(스텁: 실제 발송 아님) to={}", toEmail);
    }

    public List<SentMail> sentMails() {
        return List.copyOf(sentMails);
    }

    public void clear() {
        sentMails.clear();
    }
}
