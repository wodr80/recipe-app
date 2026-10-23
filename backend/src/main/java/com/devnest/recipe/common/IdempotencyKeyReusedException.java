package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

/** 409 IDEMPOTENCY_KEY_REUSED. 같은 Idempotency-Key로 다른 본문을 재요청했을 때 (상세 설계 2단계 10쪽 확정 규칙). */
public class IdempotencyKeyReusedException extends ApiException {

    public IdempotencyKeyReusedException() {
        super(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                "같은 Idempotency-Key가 다른 요청 본문과 함께 이미 사용됐습니다.");
    }
}
