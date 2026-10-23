package com.devnest.recipe.my;

import com.devnest.recipe.auth.CurrentUserProvider;
import com.devnest.recipe.my.MeDtos.DeleteRequestResponse;
import com.devnest.recipe.my.MeDtos.MeResponse;
import com.devnest.recipe.my.MeDtos.SummaryResponse;
import com.devnest.recipe.my.MeDtos.UpdateMeRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** My/계정 API (상세 설계 2단계 13쪽). 전부 인증 필수다. */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final MeService meService;
    private final CurrentUserProvider currentUserProvider;

    public MeController(MeService meService, CurrentUserProvider currentUserProvider) {
        this.meService = meService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public ResponseEntity<MeResponse> getMe() {
        return ResponseEntity.ok(meService.getMe(currentUserProvider.currentUserId()));
    }

    @PatchMapping
    public ResponseEntity<MeResponse> updateMe(@Valid @RequestBody UpdateMeRequest req) {
        return ResponseEntity.ok(meService.updateMe(currentUserProvider.currentUserId(), req.displayName()));
    }

    @GetMapping("/summary")
    public ResponseEntity<SummaryResponse> summary() {
        return ResponseEntity.ok(meService.summary(currentUserProvider.currentUserId()));
    }

    @PostMapping("/delete-request")
    public ResponseEntity<DeleteRequestResponse> deleteRequest() {
        return ResponseEntity.ok(meService.deleteRequest(currentUserProvider.currentUserId()));
    }

    /** 예약 엔드포인트: MVP에서는 501로 답한다. */
    @GetMapping("/export")
    public ResponseEntity<Void> export() {
        meService.export();
        return ResponseEntity.ok().build();
    }
}
