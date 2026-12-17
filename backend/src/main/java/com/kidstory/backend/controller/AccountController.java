package com.kidstory.backend.controller;

import com.kidstory.backend.dto.AccountRequests;
import com.kidstory.backend.dto.AccountResponse;
import com.kidstory.backend.dto.AuthResponse;
import com.kidstory.backend.dto.BillingContactDto;
import com.kidstory.backend.entity.CreditWallet;
import com.kidstory.backend.entity.Role;
import com.kidstory.backend.security.JwtTokenProvider;
import com.kidstory.backend.service.AccountService;
import com.kidstory.backend.service.BillingContactService;
import com.kidstory.backend.service.BillingService;
import com.kidstory.backend.service.ProfileService;
import com.kidstory.backend.service.RefreshTokenService;
import com.kidstory.backend.service.StoryService;
import com.kidstory.backend.service.payment.CheckoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.Map;
import java.util.Optional;

/** Giriş yapmış ebeveynin hesap işlemleri (mobil). Web karşılığı: ProfilePageController. */
@ApiController
@RequestMapping("/api/v1/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accounts;
    private final ProfileService profile;
    private final StoryService stories;
    private final BillingService billing;
    private final BillingContactService contacts;
    private final CheckoutService checkout;
    private final RefreshTokenService refreshTokens;
    private final JwtTokenProvider tokens;

    @GetMapping
    AccountResponse get(@AuthenticationPrincipal Jwt jwt) {
        Long id = parentId(jwt);
        ProfileService.Overview o = profile.overview(id);
        Optional<CreditWallet> wallet = billing.wallet(id);
        return new AccountResponse(o.firstName(), o.lastName(), o.email(), stories.emailVerified(id), o.memberSince(),
                o.children(), o.stories(), wallet.map(CreditWallet::getStoryCreditBalance).orElse(0),
                wallet.map(CreditWallet::getInteractiveCreditBalance).orElse(0), checkout.mobileAvailable());
    }

    @PutMapping("/name")
    AccountResponse updateName(@AuthenticationPrincipal Jwt jwt, @RequestBody AccountRequests.Name request) {
        profile.updateName(parentId(jwt), request.firstName(), request.lastName());
        return get(jwt);
    }

    /** Ödeme ve fatura için telefon ve adres; kayıt yoksa 204. */
    @GetMapping("/billing-contact")
    ResponseEntity<BillingContactDto> billingContact(@AuthenticationPrincipal Jwt jwt) {
        return contacts.find(parentId(jwt)).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/billing-contact")
    BillingContactDto saveBillingContact(@AuthenticationPrincipal Jwt jwt, @RequestBody BillingContactDto request) {
        return contacts.save(parentId(jwt), request);
    }

    @DeleteMapping("/billing-contact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteBillingContact(@AuthenticationPrincipal Jwt jwt) {
        contacts.delete(parentId(jwt));
    }

    /** Parola değişince bütün mobil oturumlar kapanır; bu cihaz yanıttaki yeni token'larla oturumda kalır. */
    @PostMapping("/password")
    AuthResponse changePassword(@AuthenticationPrincipal Jwt jwt, @RequestBody AccountRequests.Password request) {
        Long id = parentId(jwt);
        profile.changePassword(id, request.currentPassword(), request.newPassword());
        return new AuthResponse(tokens.issue(id, Role.PARENT), "Bearer", tokens.expirationSeconds(), refreshTokens.issue(id));
    }

    /** KVKK: hesap verileri JSON olarak (görseller ve sesler dahil değil). */
    @GetMapping("/export")
    ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profile.export(parentId(jwt)));
    }

    /** Hesabı kalıcı olarak siler. Parola gövdede gittiği için DELETE yerine POST kullanılır. */
    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @RequestBody AccountRequests.Delete request) {
        profile.deleteAccount(parentId(jwt), request.confirmWord(), request.password());
    }

    @PostMapping("/verify-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resendVerification(@AuthenticationPrincipal Jwt jwt) {
        accounts.sendVerification(parentId(jwt));
    }

    private Long parentId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
