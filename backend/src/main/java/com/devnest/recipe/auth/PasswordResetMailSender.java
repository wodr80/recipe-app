package com.devnest.recipe.auth;

/**
 * 비밀번호 재설정 메일 발송 경계. 운영 발송 경로는 devnest.co.kr 스마트워크(SMTP)로
 * 확정돼 있으나(prod 프로필 구현), 이 VM에서는 실제 SMTP 발송을 검증하지 않는다.
 * 기본(dev/test) 구현은 실제 발송 대신 스텁으로 대체한다.
 * 토큰 원문은 이 경계를 통해서만 메일 본문으로 나가며, 로그에 남기지 않는다.
 */
public interface PasswordResetMailSender {

    /**
     * @param toEmail  수신 이메일(정규화된 가입 이메일)
     * @param rawToken 재설정 토큰 원문 (DB에는 해시만 저장된다)
     */
    void sendPasswordResetMail(String toEmail, String rawToken);
}
