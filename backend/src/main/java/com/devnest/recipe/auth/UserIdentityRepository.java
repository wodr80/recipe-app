package com.devnest.recipe.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

    /** provider+subject(LOCAL이면 정규화 이메일)로 로그인 수단을 찾는다. */
    Optional<UserIdentity> findByProviderAndProviderSubject(String provider, String providerSubject);

    boolean existsByProviderAndProviderSubject(String provider, String providerSubject);

    Optional<UserIdentity> findByUser_IdAndProvider(Long userId, String provider);
}
