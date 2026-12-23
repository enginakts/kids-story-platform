package com.kidstory.backend.controller;

import com.kidstory.backend.dto.AdminForm;
import com.kidstory.backend.entity.Role;
import com.kidstory.backend.entity.StoryModerationReview;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.security.AppUser;
import com.kidstory.backend.service.AdminService;
import com.kidstory.backend.service.AiUsageService;
import com.kidstory.backend.service.CloudflareUsageService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

/**
 * Yönetim paneli. Tüm yöneticiler genel bakış, masallar ve ebeveynler sayfalarını kullanır;
 * yapay zekâ sağlayıcıları ve yöneticiler yalnızca süper yöneticiye açıktır (SecurityConfig).
 */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminPageController {

    private final AdminService admin;
    private final AiUsageService usage;
    private final CloudflareUsageService cloudflareUsage;
    private final com.kidstory.backend.service.ApiKeyAdminService apiKeys;
    private final com.kidstory.backend.service.StoryReportService storyReports;
    private final com.kidstory.backend.service.AdminParentService parentAdmin;

    @ModelAttribute
    void common(@AuthenticationPrincipal AppUser user, Model model) {
        if (user != null) {
            model.addAttribute("user", user);
            model.addAttribute("superAdmin", Role.SUPER_ADMIN.equals(user.role()));
        }
    }

    @GetMapping("/login")
    String login() {
        return "admin/login";
    }

    @GetMapping
    String dashboard(Model model) {
        model.addAttribute("overview", admin.overview());
        return "admin/dashboard";
    }

    // ---------- Masallar ----------

    @GetMapping("/stories")
    String stories(@RequestParam(defaultValue = "all") String filter, Model model) {
        String f = AdminService.knownStoryFilter(filter) ? filter : "all";
        model.addAttribute("filter", f);
        model.addAttribute("stories", admin.stories(f, 100));
        return "admin/stories";
    }

    @GetMapping("/stories/{id}")
    String story(@PathVariable long id, Model model) {
        model.addAttribute("story", admin.story(id));
        model.addAttribute("scenes", admin.scenes(id));
        model.addAttribute("reports", storyReports.reports(id));
        model.addAttribute("share", admin.shareState(id));
        model.addAttribute("customStory", admin.customStory(id));
        return "admin/story";
    }

    @PostMapping("/stories/{id}/moderate")
    String moderate(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam StoryModerationReview.Decision decision,
                    @RequestParam(required = false) String reason, HttpServletRequest request, RedirectAttributes redirect) {
        admin.moderate(user.id(), id, decision, reason, request.getRemoteAddr());
        redirect.addFlashAttribute("notice", decision == StoryModerationReview.Decision.APPROVED ? "Masal onaylandı." : "Masal reddedildi.");
        return "redirect:/admin/stories/" + id;
    }

    // ---------- Ebeveynler ----------

    @GetMapping("/parents")
    String parents(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("parents", admin.parents(q));
        model.addAttribute("maxCredits", AdminService.MAX_CREDIT_GRANT);
        return "admin/parents";
    }

    @PostMapping("/parents/{id}/credits")
    String credits(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam int amount,
                   @RequestParam(required = false) String from, HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.grantCredits(user.id(), id, amount, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", amount + " masal kredisi eklendi.");
        } catch (FieldValidationException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return back(from, id);
    }

    @PostMapping("/parents/{id}/active")
    String parentActive(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam boolean active,
                        @RequestParam(required = false) String from, HttpServletRequest request, RedirectAttributes redirect) {
        admin.setParentActive(user.id(), id, active, request.getRemoteAddr());
        redirect.addFlashAttribute("notice", active ? "Hesap yeniden açıldı." : "Hesap askıya alındı; bu ebeveyn giriş yapamaz.");
        return back(from, id);
    }

    @GetMapping("/parents/{id}")
    String parent(@PathVariable long id, Model model) {
        model.addAttribute("p", parentAdmin.detail(id));
        model.addAttribute("children", parentAdmin.children(id));
        model.addAttribute("stories", parentAdmin.stories(id, 20));
        model.addAttribute("credits", parentAdmin.credits(id, 20));
        model.addAttribute("audits", parentAdmin.audits(id, 20));
        model.addAttribute("rejections", admin.customStoryRejections(id, 20));
        model.addAttribute("maxCredits", AdminService.MAX_CREDIT_GRANT);
        return "admin/parent";
    }

    @PostMapping("/parents/{id}/verify-email")
    String verifyEmail(@AuthenticationPrincipal AppUser user, @PathVariable long id, HttpServletRequest request, RedirectAttributes redirect) {
        return run(redirect, id, "E-posta doğrulandı; ebeveyn artık masal oluşturabilir.",
                () -> parentAdmin.verifyEmail(user.id(), id, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/resend-verification")
    String resendVerification(@AuthenticationPrincipal AppUser user, @PathVariable long id, HttpServletRequest request,
                              RedirectAttributes redirect) {
        return run(redirect, id, "Doğrulama bağlantısı yeniden gönderildi.",
                () -> parentAdmin.resendVerification(user.id(), id, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/password-reset")
    String passwordReset(@AuthenticationPrincipal AppUser user, @PathVariable long id, HttpServletRequest request,
                         RedirectAttributes redirect) {
        return run(redirect, id, "Parola sıfırlama bağlantısı gönderildi (1 saat geçerli).",
                () -> parentAdmin.sendPasswordReset(user.id(), id, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/unlock")
    String unlock(@AuthenticationPrincipal AppUser user, @PathVariable long id, HttpServletRequest request, RedirectAttributes redirect) {
        return run(redirect, id, "Giriş kilidi kaldırıldı.", () -> parentAdmin.unlockLogin(user.id(), id, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/sign-out")
    String signOut(@AuthenticationPrincipal AppUser user, @PathVariable long id, HttpServletRequest request, RedirectAttributes redirect) {
        return run(redirect, id, "Mobil oturumlar kapatıldı; ebeveyn yeniden giriş yapmalı.",
                () -> parentAdmin.signOutEverywhere(user.id(), id, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/credits/remove")
    String removeCredits(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam int amount,
                         @RequestParam(required = false) String reason, HttpServletRequest request, RedirectAttributes redirect) {
        return run(redirect, id, amount + " masal kredisi düşüldü.",
                () -> parentAdmin.removeCredits(user.id(), id, amount, reason, request.getRemoteAddr()));
    }

    @PostMapping("/parents/{id}/delete")
    String deleteParent(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam(required = false) String confirmEmail,
                        HttpServletRequest request, RedirectAttributes redirect) {
        try {
            parentAdmin.delete(user.id(), id, confirmEmail, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", "Hesap ve verileri kalıcı olarak silindi.");
            return "redirect:/admin/parents";
        } catch (FieldValidationException | ConflictException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
            return "redirect:/admin/parents/" + id;
        }
    }

    /** İşlemi yapar, sonucu bildirim olarak ebeveyn sayfasına taşır. */
    private static String run(RedirectAttributes redirect, long id, String notice, Runnable action) {
        try {
            action.run();
            redirect.addFlashAttribute("notice", notice);
        } catch (FieldValidationException | ConflictException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        } catch (com.kidstory.backend.exception.EmailDeliveryException e) {
            redirect.addFlashAttribute("problem", "E-posta gönderilemedi; e-posta ayarlarını kontrol edip yeniden deneyin.");
        }
        return "redirect:/admin/parents/" + id;
    }

    private static String back(String from, long id) {
        return "detail".equals(from) ? "redirect:/admin/parents/" + id : "redirect:/admin/parents";
    }

    // ---------- Yapay zekâ sağlayıcıları (süper yönetici) ----------

    @GetMapping("/ai")
    String providers(Model model) {
        model.addAttribute("providers", admin.providers());
        return "admin/ai";
    }

    @PostMapping("/ai/{id}")
    String updateProvider(@AuthenticationPrincipal AppUser user, @PathVariable long id,
                          @RequestParam(defaultValue = "false") boolean active, @RequestParam int priority,
                          HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.updateProvider(user.id(), id, active, priority, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", "Sağlayıcı güncellendi.");
        } catch (FieldValidationException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/ai";
    }

    // ---------- API anahtarları (süper yönetici, V22) ----------

    @GetMapping("/keys")
    String keys(Model model) {
        model.addAttribute("groups", apiKeys.overview());
        return "admin/keys";
    }

    @PostMapping("/keys/{service}/{slot}")
    String setKey(@AuthenticationPrincipal AppUser user, @PathVariable String service, @PathVariable int slot,
                  @RequestParam boolean enabled, HttpServletRequest request, RedirectAttributes redirect) {
        try {
            apiKeys.setEnabled(user.id(), service, slot, enabled, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", enabled ? "Anahtar açıldı; sıradaki çağrılarda yeniden kullanılır."
                    : "Anahtar kapatıldı; bu servis artık yedek anahtarla (yoksa sıradaki sağlayıcıyla) çalışır.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/keys#" + service;
    }

    // ---------- Kullanım ve maliyet raporu (süper yönetici, V14) ----------

    @GetMapping("/usage")
    String usage(Model model) {
        model.addAttribute("report", usage.report());
        model.addAttribute("cloudflare", cloudflareUsage.today());
        return "admin/usage";
    }

    @PostMapping("/usage/{id}")
    String updateLimits(@AuthenticationPrincipal AppUser user, @PathVariable long id,
                        @RequestParam(required = false) Integer dailyLimit, @RequestParam(required = false) Integer monthlyLimit,
                        @RequestParam(required = false) BigDecimal costPerCall,
                        @RequestParam(required = false) BigDecimal costPer1kTokens,
                        HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.updateProviderLimits(user.id(), id, dailyLimit, monthlyLimit, costPerCall, costPer1kTokens, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", "Limit ve ücretler güncellendi.");
        } catch (FieldValidationException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/usage";
    }

    // ---------- Yöneticiler (süper yönetici) ----------

    @GetMapping("/admins")
    String admins(Model model) {
        model.addAttribute("form", AdminForm.empty());
        return adminsPage(model);
    }

    @PostMapping("/admins")
    String createAdmin(@AuthenticationPrincipal AppUser user, @Valid @ModelAttribute("form") AdminForm form, BindingResult result,
                       HttpServletRequest request, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                admin.createAdmin(user.id(), new AdminService.NewAdmin(form.username(), form.email(), form.fullName(), form.password(), form.role()),
                        request.getRemoteAddr());
                redirect.addFlashAttribute("notice", form.username() + " yönetici olarak eklendi.");
                return "redirect:/admin/admins";
            } catch (FieldValidationException e) {
                result.rejectValue(e.getField(), "invalid", e.getMessage());
            }
        }
        return adminsPage(model);
    }

    @PostMapping("/admins/{id}/active")
    String adminActive(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam boolean active,
                       HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.setAdminActive(user.id(), id, active, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", active ? "Yönetici yeniden açıldı." : "Yönetici askıya alındı.");
        } catch (ConflictException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/admins";
    }

    @PostMapping("/admins/{id}/role")
    String adminRole(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam String role,
                     HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.setAdminRole(user.id(), id, role, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", "Rol güncellendi; yönetici bir sonraki isteğinde yeniden giriş yapacak.");
        } catch (FieldValidationException | ConflictException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/admins";
    }

    @PostMapping("/admins/{id}/password")
    String adminPassword(@AuthenticationPrincipal AppUser user, @PathVariable long id, @RequestParam String password,
                         HttpServletRequest request, RedirectAttributes redirect) {
        try {
            admin.resetAdminPassword(user.id(), id, password, request.getRemoteAddr());
            redirect.addFlashAttribute("notice", "Yöneticinin parolası yenilendi. Yeni parolayı güvenli bir yoldan iletin.");
        } catch (FieldValidationException | ConflictException e) {
            redirect.addFlashAttribute("problem", e.getMessage());
        }
        return "redirect:/admin/admins";
    }

    private String adminsPage(Model model) {
        model.addAttribute("admins", admin.admins());
        model.addAttribute("audits", admin.recentAudits(30));
        return "admin/admins";
    }
}
