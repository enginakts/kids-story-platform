package com.kidstory.backend.controller;

import com.kidstory.backend.dto.GoogleRequests;
import com.kidstory.backend.entity.Role;
import com.kidstory.backend.exception.GoogleSignInException;
import com.kidstory.backend.exception.GoogleSignInException.Reason;
import com.kidstory.backend.security.AccountActivityService;
import com.kidstory.backend.security.AppUser;
import com.kidstory.backend.security.SecureTokens;
import com.kidstory.backend.service.GoogleClient;
import com.kidstory.backend.service.GoogleSignInService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.Serializable;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Google ile giriş ve kayıt. Web'de tarayıcı oturumu açılır; uygulamadan gelindiyse (app parametresi) tarayıcıda oturum
 * açılmaz, uygulamaya tek kullanımlık kodla dönülür.
 */
@Controller
@RequestMapping("/auth/google")
@RequiredArgsConstructor
public class GoogleSignInController {

    private static final String ATTEMPT = "google.attempt";
    private static final String PENDING = "google.pending";

    private final GoogleClient google;
    private final GoogleSignInService signIn;
    private final AccountActivityService activity;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    /** Google'a gidip gelen deneme. state ve nonce, dönüşün bu tarayıcıda başlatılan denemeye ait olduğunu kanıtlar. */
    private record Attempt(String state, String nonce, String verifier, String app) implements Serializable {
    }

    /** Google kimliği doğrulandı, hesabı yok: ebeveyn onayı bekleniyor. */
    private record Pending(GoogleClient.Identity identity, String app) implements Serializable {
    }

    @GetMapping
    void start(@RequestParam(required = false) String app, HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!google.enabled()) {
            response.sendRedirect(request.getContextPath() + "/login?google=" + Reason.UNAVAILABLE.code());
            return;
        }
        Attempt attempt = new Attempt(SecureTokens.generate(), SecureTokens.generate(), SecureTokens.generate(), app);
        request.getSession().setAttribute(ATTEMPT, attempt);
        response.sendRedirect(google.authorizationUrl(attempt.state(), attempt.nonce(), attempt.verifier()).toString());
    }

    @GetMapping("/callback")
    String callback(@RequestParam(required = false) String state, @RequestParam(required = false) String code,
                    @RequestParam(required = false) String error, HttpServletRequest request, HttpServletResponse response,
                    Model model, RedirectAttributes redirect) {
        Attempt attempt = take(request, ATTEMPT, Attempt.class);
        if (attempt == null || !attempt.state().equals(state)) {
            return failed(Reason.FAILED, null, model);
        }
        if (code == null) {
            return failed("access_denied".equals(error) ? Reason.CANCELLED : Reason.FAILED, attempt.app(), model);
        }
        try {
            GoogleClient.Identity identity = google.exchange(code, attempt.nonce(), attempt.verifier());
            Optional<GoogleSignInService.Account> account = signIn.signIn(identity);
            if (account.isEmpty()) {
                request.getSession().setAttribute(PENDING, new Pending(identity, attempt.app()));
                return "redirect:/auth/google/consent";
            }
            return finish(account.get(), attempt.app(), request, response, model, redirect);
        } catch (GoogleSignInException e) {
            return failed(e.reason(), attempt.app(), model);
        }
    }

    @GetMapping("/consent")
    String consentForm(HttpServletRequest request, Model model) {
        Pending pending = pending(request);
        if (pending == null) {
            return "redirect:/login";
        }
        model.addAttribute("form", new GoogleRequests.Consent(pending.identity().firstName(), pending.identity().lastName(), false));
        return consentPage(pending, model);
    }

    @PostMapping("/consent")
    String consent(@Valid @ModelAttribute("form") GoogleRequests.Consent form, BindingResult result, HttpServletRequest request,
                   HttpServletResponse response, Model model, RedirectAttributes redirect) {
        Pending pending = pending(request);
        if (pending == null) {
            return "redirect:/login?expired";
        }
        if (result.hasErrors()) {
            return consentPage(pending, model);
        }
        request.getSession().removeAttribute(PENDING);
        try {
            GoogleSignInService.Account account = signIn.register(pending.identity(), form.firstName(), form.lastName(), request.getRemoteAddr());
            return finish(account, pending.app(), request, response, model, redirect);
        } catch (GoogleSignInException e) {
            return failed(e.reason(), pending.app(), model);
        }
    }

    private static String consentPage(Pending pending, Model model) {
        model.addAttribute("email", pending.identity().email());
        return "auth/google-consent";
    }

    private String finish(GoogleSignInService.Account account, String app, HttpServletRequest request, HttpServletResponse response,
                          Model model, RedirectAttributes redirect) {
        if (app != null) {
            model.addAttribute("code", signIn.completeApp(app, account.id()));
            model.addAttribute("passwordClosed", account.passwordClosed());
            return "auth/google-app";
        }
        Integer session = activity.activeParentSession(account.id());
        if (session == null) {
            throw new GoogleSignInException(Reason.SUSPENDED);
        }
        AppUser user = new AppUser(account.id(), account.email(), account.firstName(), "", Role.PARENT, true, session);
        request.getSession();
        request.changeSessionId(); // girişten önce bilinen oturum kimliği işe yaramasın
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        if (account.passwordClosed()) {
            redirect.addFlashAttribute("passwordClosed", true);
        }
        return "redirect:/app/children";
    }

    /** Uygulamadan gelindiyse giriş sayfası yerine "Uygulamaya dön" sayfası gösterilir. */
    private static String failed(Reason reason, String app, Model model) {
        if (app != null) {
            model.addAttribute("problem", reason.message());
            return "auth/google-app";
        }
        return "redirect:/login?google=" + reason.code();
    }

    private static Pending pending(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(PENDING) instanceof Pending p ? p : null;
    }

    private static <T> T take(HttpServletRequest request, String name, Class<T> type) {
        HttpSession session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute(name);
        if (value != null) {
            session.removeAttribute(name);
        }
        return type.isInstance(value) ? type.cast(value) : null;
    }
}
