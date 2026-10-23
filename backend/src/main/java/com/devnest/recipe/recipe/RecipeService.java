package com.devnest.recipe.recipe;

import org.springframework.stereotype.Service;

/**
 * 빈 껍데기 (스켈레톤). 책임: 레시피 CRUD, 상태 전이(URL_ONLY/DRAFT/READY),
 * 버전 생성과 current 포인터 교체(결정 5: Recipe 단일 트랜잭션, 충돌 시 새 트랜잭션 최대 3회 재시도),
 * 소유자 검증 진입점. 맛 계산과 조리 기록 저장은 하지 않는다.
 */
@Service
public class RecipeService {
    // TODO: 상세 설계 2단계 API 명세 확정 후 구현
}
