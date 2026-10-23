package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

/** 409 VERSION_CREATE_CONFLICT. 버전 생성 내부 재시도(최대 3회)가 모두 경합으로 실패했을 때. */
public class VersionCreateConflictException extends ApiException {

    public VersionCreateConflictException(String message) {
        super(HttpStatus.CONFLICT, "VERSION_CREATE_CONFLICT", message);
    }
}
