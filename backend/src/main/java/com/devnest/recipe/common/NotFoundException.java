package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

/** 404 NOT_FOUND. 남의 리소스·삭제된 리소스도 존재 은닉을 위해 동일하게 이 예외를 쓴다. */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static NotFoundException recipe(Long id) {
        return new NotFoundException("레시피를 찾을 수 없습니다. id=" + id);
    }
}
