package com.kidstory.backend.controller;

import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.security.AppUser;
import com.kidstory.backend.service.BillingContactService;
import com.kidstory.backend.service.BillingService;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.StoryService;
import com.kidstory.backend.service.payment.CheckoutService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Kredi paketleri, satın alma ve satın alma geçmişi (web). */
@Controller
@RequestMapping("/app/credits")
@RequiredArgsConstructor
public class CreditPageController {

    private final CheckoutService checkout;
    private final PaymentOrderService orders;
    private final BillingService billing;
    private final BillingContactService contacts;
    private final StoryService stories;

    @GetMapping
    String page(@AuthenticationPrincipal AppUser user, @RequestParam(required = false) String cocuk, Model model) {
        int childLimit = billing.childLimit(user.id());
        model.addAttribute("childLimit", childLimit);
        if (cocuk != null) { // "Yeni çocuk ekle" düğmesinden gelindi
            model.addAttribute("limitProblem", "Planınızda en çok " + childLimit + " çocuk profili olabilir. Daha fazlası için bir kredi paketi seçebilirsiniz.");
        }
        model.addAttribute("user", user);
        billing.plan(user.id()).ifPresent(plan -> model.addAttribute("planUntil", plan.untilText()));
        billing.planNotice(user.id()).ifPresent(notice -> model.addAttribute("planNotice", notice));
        model.addAttribute("wallet", billing.wallet(user.id()).orElse(null));
        model.addAttribute("available", checkout.available());
        model.addAttribute("packages", checkout.packages());
        model.addAttribute("emailVerified", stories.emailVerified(user.id()));
        model.addAttribute("hasContact", contacts.find(user.id()).isPresent());
        model.addAttribute("orders", orders.history(user.id()));
        return "app/credits";
    }

    /** Siparişi açar ve ebeveyni iyzico'nun ödeme sayfasına gönderir. */
    @PostMapping
    String buy(@AuthenticationPrincipal AppUser user, @RequestParam String packageCode, HttpServletRequest request,
               RedirectAttributes redirect) {
        try {
            return "redirect:" + checkout.start(user.id(), packageCode, request.getRemoteAddr(), false).paymentPageUrl();
        } catch (ConflictException | NotFoundException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        } catch (PaymentGatewayException e) {
            redirect.addFlashAttribute("problem", PaymentGatewayException.USER_MESSAGE);
        }
        return "redirect:/app/credits";
    }
}
