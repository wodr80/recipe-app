package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

/** 409 VERSION_CONFLICT. 요청 lockVersion이 현재값과 다를 때 (사용자 입력 기반 충돌, 재시도 없음). */
public class VersionConflictException extends ApiException {

    public VersionConflictException(String message) {
        super(HttpStatus.CONFLICT, "VERSION_CONFLICT", message);
    }
}
