package com.kidstory.backend.controller;

import com.kidstory.backend.dto.ReelResponse;
import com.kidstory.backend.service.ReelService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/** Reels: ebeveynlerin paylaştığı, yöneticinin onayladığı masallar. Yalnızca kredi paketi almış ebeveynler görür (diğerlerine 409 PLAN_REQUIRED). */
@ApiController
@RequestMapping("/api/v1/reels")
@RequiredArgsConstructor
public class ReelController {

    private final ReelService reels;

    @GetMapping
    List<ReelResponse> feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        return reels.feed(parentId(jwt), page);
    }

    @PutMapping("/{id}/like")
    Map<String, Object> like(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return Map.of("liked", true, "likes", reels.like(parentId(jwt), id, true));
    }

    @DeleteMapping("/{id}/like")
    Map<String, Object> unlike(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return Map.of("liked", false, "likes", reels.like(parentId(jwt), id, false));
    }

    @GetMapping("/{id}/scenes/{number}/image")
    ResponseEntity<Resource> image(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable int number) {
        ReelService.MediaFile file = reels.image(parentId(jwt), id, number);
        return StoryController.media(file.resource(), file.mimeType());
    }

    @GetMapping("/{id}/scenes/{number}/audio")
    ResponseEntity<Resource> audio(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable int number) {
        ReelService.MediaFile file = reels.audio(parentId(jwt), id, number);
        return StoryController.media(file.resource(), file.mimeType());
    }

    private Long parentId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
